import base64
import hashlib
import asyncio
import json
import logging
import smtplib
import os
import re
import secrets
import sqlite3
import time
import uuid
import urllib.request
from email.message import EmailMessage
from contextlib import contextmanager
from typing import Annotated

from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import RedirectResponse
from google.auth.transport.requests import Request as GoogleRequest
from google.oauth2 import id_token
from pydantic import BaseModel, Field
from fastapi.staticfiles import StaticFiles


APP_VERSION = "0.4.1"
BASE_PATH = "/tripper"
API_PATH = f"{BASE_PATH}/api/v1"
WEB_DIR = os.path.join(os.path.dirname(__file__), "web")
DATA_DIR = os.environ.get("DATA_DIR", "/app/data")
DATABASE_PATH = os.path.join(DATA_DIR, "tripplanner.sqlite3")
GOOGLE_WEB_CLIENT_ID = os.environ.get("GOOGLE_WEB_CLIENT_ID", "").strip()
SESSION_TTL_SECONDS = 30 * 24 * 60 * 60
MAX_SNAPSHOT_BYTES = 750_000
MAX_MEMBERS = 20
PASSWORD_ITERATIONS = 600_000
LOKI_PUSH_URL = os.environ.get("LOKI_PUSH_URL", "").strip()
SMTP_HOST = os.environ.get("SMTP_HOST", "").strip()
SMTP_PORT = int(os.environ.get("SMTP_PORT", "587"))
SMTP_USERNAME = os.environ.get("SMTP_USERNAME", "").strip()
SMTP_PASSWORD = os.environ.get("SMTP_PASSWORD", "")
SMTP_FROM = os.environ.get("SMTP_FROM", SMTP_USERNAME).strip()
PUBLIC_BASE_URL = os.environ.get("PUBLIC_BASE_URL", "https://pcapphantom.com").rstrip("/")
GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/efremandrei/TripPlanner/releases/latest"
logger = logging.getLogger("tripplanner.access")

os.makedirs(DATA_DIR, exist_ok=True)

app = FastAPI(
    title="Trip Planner collaboration API",
    version=APP_VERSION,
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
)


def push_access_log(event: dict):
    """Send sanitized request metadata to Loki without blocking the response."""
    line = json.dumps(event, separators=(",", ":"))
    logger.info(line)
    if not LOKI_PUSH_URL:
        return
    payload = json.dumps({
        "streams": [{
            "stream": {"dataset": "app_http", "service": "tripplanner-api"},
            "values": [[str(int(event["timestamp_ns"])), line]],
        }]
    }).encode("utf-8")
    request = urllib.request.Request(
        LOKI_PUSH_URL,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=1):
            pass
    except Exception:
        logger.warning("Could not push request log to Loki")


@app.middleware("http")
async def access_log(request, call_next):
    request_id = uuid.uuid4().hex[:12]
    request.state.request_id = request_id
    started = time.perf_counter()
    status = 500
    try:
        response = await call_next(request)
        status = response.status_code
        response.headers["X-Request-ID"] = request_id
        return response
    finally:
        duration_ms = round((time.perf_counter() - started) * 1000, 3)
        route = request.scope.get("route")
        client_ip = request.headers.get("cf-connecting-ip")
        if not client_ip:
            client_ip = request.client.host if request.client else ""
        event = {
            "timestamp_ns": time.time_ns(),
            "request_id": request_id,
            "host": request.headers.get("host", "").split(":", 1)[0],
            "method": request.method,
            "path": route.path if route else "/tripper/{unmatched}",
            "status": status,
            "duration_ms": duration_ms,
            "client_ip": client_ip,
            "country": request.headers.get("cf-ipcountry", ""),
        }
        asyncio.get_running_loop().create_task(asyncio.to_thread(push_access_log, event))


@contextmanager
def database():
    connection = sqlite3.connect(DATABASE_PATH, timeout=10)
    connection.row_factory = sqlite3.Row
    connection.execute("PRAGMA foreign_keys = ON")
    connection.execute("PRAGMA busy_timeout = 10000")
    try:
        yield connection
        connection.commit()
    except Exception:
        connection.rollback()
        raise
    finally:
        connection.close()


def initialize_database():
    with database() as db:
        db.execute("PRAGMA journal_mode = WAL")
        db.executescript(
            """
            CREATE TABLE IF NOT EXISTS users (
                uid TEXT PRIMARY KEY,
                email TEXT NOT NULL UNIQUE COLLATE NOCASE,
                display_name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                account_name TEXT,
                password_salt TEXT,
                password_hash TEXT,
                google_sub TEXT
            );
            CREATE TABLE IF NOT EXISTS sessions (
                token_hash TEXT PRIMARY KEY,
                uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
                expires_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS sessions_uid_idx ON sessions(uid);
            CREATE TABLE IF NOT EXISTS trips (
                id TEXT PRIMARY KEY,
                owner_uid TEXT NOT NULL REFERENCES users(uid),
                title TEXT NOT NULL,
                snapshot TEXT NOT NULL,
                revision INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS trip_members (
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
                role TEXT NOT NULL CHECK(role IN ('owner', 'editor', 'viewer')),
                PRIMARY KEY(trip_id, uid)
            );
            CREATE TABLE IF NOT EXISTS trip_actions (
                id TEXT PRIMARY KEY,
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                serial_number TEXT NOT NULL,
                serial_value INTEGER NOT NULL,
                action_type TEXT NOT NULL,
                actor_uid TEXT NOT NULL REFERENCES users(uid),
                created_at INTEGER NOT NULL,
                UNIQUE(trip_id, serial_value)
            );
            CREATE INDEX IF NOT EXISTS trip_members_uid_idx ON trip_members(uid);
            CREATE TABLE IF NOT EXISTS trip_invites (
                id TEXT PRIMARY KEY,
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                invited_email TEXT NOT NULL COLLATE NOCASE,
                invited_uid TEXT REFERENCES users(uid) ON DELETE CASCADE,
                role TEXT NOT NULL DEFAULT 'editor' CHECK(role IN ('editor', 'viewer')),
                created_by_uid TEXT NOT NULL REFERENCES users(uid),
                created_at INTEGER NOT NULL,
                status TEXT NOT NULL CHECK(status IN ('pending', 'accepted', 'revoked')),
                UNIQUE(trip_id, invited_email, status)
            );
            CREATE INDEX IF NOT EXISTS trip_invites_email_idx ON trip_invites(invited_email, status);
            CREATE TABLE IF NOT EXISTS trip_join_links (
                id TEXT PRIMARY KEY,
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                token_hash TEXT NOT NULL UNIQUE,
                created_by_uid TEXT NOT NULL REFERENCES users(uid),
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                revoked_at INTEGER
            );
            CREATE INDEX IF NOT EXISTS trip_join_links_trip_idx ON trip_join_links(trip_id, revoked_at);
            """
        )
        db.execute("""CREATE TABLE IF NOT EXISTS trip_creations(
            uid TEXT NOT NULL, operation TEXT NOT NULL, trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
            PRIMARY KEY(uid, operation))""")
        user_columns = {row["name"] for row in db.execute("PRAGMA table_info(users)")}
        for column, definition in (
            ("account_name", "TEXT"),
            ("password_salt", "TEXT"),
            ("password_hash", "TEXT"),
            ("google_sub", "TEXT"),
        ):
            if column not in user_columns:
                db.execute(f"ALTER TABLE users ADD COLUMN {column} {definition}")
        invite_columns = {row["name"] for row in db.execute("PRAGMA table_info(trip_invites)")}
        if "invited_uid" not in invite_columns:
            db.execute("ALTER TABLE trip_invites ADD COLUMN invited_uid TEXT REFERENCES users(uid) ON DELETE CASCADE")
        if "role" not in invite_columns:
            db.execute("ALTER TABLE trip_invites ADD COLUMN role TEXT NOT NULL DEFAULT 'editor'")
        member_sql = db.execute("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'trip_members'").fetchone()["sql"]
        if "'viewer'" not in member_sql:
            db.execute("ALTER TABLE trip_members RENAME TO trip_members_old")
            db.execute("""CREATE TABLE trip_members (
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
                role TEXT NOT NULL CHECK(role IN ('owner', 'editor', 'viewer')),
                PRIMARY KEY(trip_id, uid))""")
            db.execute("INSERT INTO trip_members(trip_id, uid, role) SELECT trip_id, uid, role FROM trip_members_old")
            db.execute("DROP TABLE trip_members_old")
        db.execute("CREATE INDEX IF NOT EXISTS trip_members_uid_idx ON trip_members(uid)")
        db.execute("CREATE INDEX IF NOT EXISTS trip_actions_trip_idx ON trip_actions(trip_id, serial_value)")
        db.execute(
            """INSERT OR IGNORE INTO trip_actions(id, trip_id, serial_number, serial_value, action_type, actor_uid, created_at)
               SELECT lower(hex(randomblob(16))), id, upper(printf('%X', revision)), revision,
                      'existing_state', owner_uid, updated_at FROM trips"""
        )
        db.execute("CREATE UNIQUE INDEX IF NOT EXISTS users_account_name_idx ON users(account_name COLLATE NOCASE) WHERE account_name IS NOT NULL")
        db.execute("CREATE UNIQUE INDEX IF NOT EXISTS users_google_sub_idx ON users(google_sub) WHERE google_sub IS NOT NULL")
        db.execute("UPDATE users SET google_sub = uid WHERE account_name IS NULL AND google_sub IS NULL AND uid NOT LIKE 'local:%'")
        db.execute("CREATE INDEX IF NOT EXISTS trip_invites_uid_idx ON trip_invites(invited_uid, status)")


initialize_database()


class GoogleSessionRequest(BaseModel):
    id_token: str = Field(min_length=20, max_length=10_000)


class LocalAccountRequest(BaseModel):
    account_name: str = Field(min_length=3, max_length=32)
    password: str = Field(min_length=8, max_length=128)


class PermissionRequest(BaseModel):
    role: str = Field(pattern="^(viewer|editor)$")


class CreateTripRequest(BaseModel):
    operation_id: str | None = Field(default=None, min_length=1, max_length=80)
    snapshot: str = Field(min_length=2, max_length=MAX_SNAPSHOT_BYTES)
    title: str = Field(min_length=1, max_length=160)


class UpdateTripRequest(BaseModel):
    snapshot: str = Field(min_length=2, max_length=MAX_SNAPSHOT_BYTES)
    revision: int = Field(ge=1)
    serial_number: str | None = Field(default=None, min_length=1, max_length=16)
    title: str = Field(min_length=1, max_length=160)


class InviteRequest(BaseModel):
    email: str = Field(min_length=3, max_length=254)
    role: str = "editor"


def token_hash(token: str) -> str:
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def require_user(authorization: Annotated[str | None, Header()] = None):
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Sign in to share trips")
    token = authorization[7:].strip()
    if not token:
        raise HTTPException(status_code=401, detail="Sign in to share trips")
    now = int(time.time())
    with database() as db:
        row = db.execute(
            """SELECT users.uid, users.email, users.display_name, users.account_name, users.google_sub
               FROM sessions JOIN users USING(uid)
               WHERE sessions.token_hash = ? AND sessions.expires_at > ?""",
            (token_hash(token), now),
        ).fetchone()
    if row is None:
        raise HTTPException(status_code=401, detail="Your Tripper session expired. Sign in again to continue.")
    return dict(row)


CurrentUser = Annotated[dict, Depends(require_user)]


def normalize_email(email: str) -> str:
    normalized = email.strip().lower()
    if "@" not in normalized or normalized.startswith("@") or normalized.endswith("@"):
        raise HTTPException(status_code=422, detail="Enter a valid Google account email")
    if normalized.rsplit("@", 1)[1] not in {"gmail.com", "googlemail.com"}:
        raise HTTPException(status_code=422, detail="Invitations require a Gmail address")
    return normalized


def require_google_account(user: dict):
    if not user.get("google_sub"):
        raise HTTPException(status_code=403, detail="Link and sign in with a Google account to share trips")


def send_invite_email(email: str, trip_title: str, inviter_name: str, role: str):
    if not SMTP_HOST or not SMTP_FROM:
        return False
    message = EmailMessage()
    message["Subject"] = f"{inviter_name} invited you to a Trip Planner trip"
    message["From"] = SMTP_FROM
    message["To"] = email
    message.set_content(
        f"{inviter_name} invited you to {trip_title} as a {'read-only viewer' if role == 'viewer' else 'trip editor'}.\n\n"
        f"Sign in with Google using {email} to accept: {PUBLIC_BASE_URL}/tripper/\n"
    )
    with smtplib.SMTP(SMTP_HOST, SMTP_PORT, timeout=15) as smtp:
        smtp.starttls()
        if SMTP_USERNAME:
            smtp.login(SMTP_USERNAME, SMTP_PASSWORD)
        smtp.send_message(message)
    return True


def normalize_account_name(account_name: str) -> str:
    normalized = account_name.strip().lower()
    if not re.fullmatch(r"[a-z0-9][a-z0-9_.-]{2,31}", normalized):
        raise HTTPException(status_code=422, detail="Use 3–32 letters, numbers, dots, dashes, or underscores for the account name")
    return normalized


def password_digest(password: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PASSWORD_ITERATIONS)


def issue_session(db: sqlite3.Connection, uid: str, now: int):
    token = secrets.token_urlsafe(48)
    db.execute("DELETE FROM sessions WHERE expires_at <= ?", (now,))
    db.execute(
        "INSERT INTO sessions(token_hash, uid, expires_at, created_at) VALUES(?, ?, ?, ?)",
        (token_hash(token), uid, now + SESSION_TTL_SECONDS, now),
    )
    user = db.execute("SELECT uid, email, display_name, account_name, google_sub FROM users WHERE uid = ?", (uid,)).fetchone()
    return {
        "token": token,
        "expiresAt": now + SESSION_TTL_SECONDS,
        "uid": user["uid"],
        "email": user["email"],
        "displayName": user["display_name"],
        "accountName": user["account_name"],
        "googleLinked": bool(user["google_sub"]),
    }


def trip_response(db: sqlite3.Connection, trip_id: str, uid: str):
    trip = db.execute(
        """SELECT trips.id, trips.owner_uid, trips.title, trips.snapshot,
                  trips.revision, trips.updated_at, trip_members.role
           FROM trips JOIN trip_members ON trip_members.trip_id = trips.id
           WHERE trips.id = ? AND trip_members.uid = ?""",
        (trip_id, uid),
    ).fetchone()
    if trip is None:
        raise HTTPException(status_code=404, detail="Shared trip not found")
    members = db.execute(
        """SELECT users.uid,
                  CASE WHEN users.account_name IS NOT NULL THEN users.account_name ELSE users.email END AS email,
                  users.display_name, trip_members.role
           FROM trip_members JOIN users USING(uid)
           WHERE trip_members.trip_id = ? ORDER BY trip_members.role, users.email""",
        (trip_id,),
    ).fetchall()
    invites = db.execute(
        """SELECT id, invited_email, role, created_at FROM trip_invites
           WHERE trip_id = ? AND status = 'pending' ORDER BY created_at""",
        (trip_id,),
    ).fetchall() if trip["owner_uid"] == uid else []
    return {
        "id": trip["id"],
        "ownerUid": trip["owner_uid"],
        "title": trip["title"],
        "snapshot": trip["snapshot"],
        "revision": trip["revision"],
        "serialNumber": format(trip["revision"], "X"),
        "updatedAt": trip["updated_at"],
        "role": trip["role"],
        "members": [dict(member) for member in members],
        "pendingInvites": [
            {"id": invite["id"], "email": invite["invited_email"], "role": invite["role"], "createdAt": invite["created_at"]}
            for invite in invites
        ],
    }


def canonical_id(value: str) -> str:
    """Build 20 encoded UUID hex path segments as unpadded URL-safe Base64."""
    if re.fullmatch(r"[A-Za-z0-9_-]{43}", value):
        raw = base64.urlsafe_b64decode(value + "=")
        if re.fullmatch(rb"[0-9a-f]{32}", raw) and base64.urlsafe_b64encode(raw)[:-1].decode() == value:
            return raw.decode("ascii")
    return value


def require_trip_owner(db: sqlite3.Connection, trip_id: str, uid: str):
    trip = db.execute("SELECT owner_uid FROM trips WHERE id = ?", (trip_id,)).fetchone()
    if trip is None:
        raise HTTPException(status_code=404, detail="Shared trip not found")
    if trip["owner_uid"] != uid:
        raise HTTPException(status_code=403, detail="Only the trip owner can manage invitations")


@app.get(f"{BASE_PATH}/healthz")
def health():
    return {"status": "ok", "app": "tripplanner-collaboration", "version": APP_VERSION}


@app.get(f"{BASE_PATH}/download/latest", include_in_schema=False)
def download_latest_build():
    request = urllib.request.Request(
        GITHUB_LATEST_RELEASE_API,
        headers={"Accept": "application/vnd.github+json", "User-Agent": "TripPlanner-website"},
    )
    try:
        with urllib.request.urlopen(request, timeout=8) as response:
            release = json.loads(response.read().decode("utf-8"))
        assets = release.get("assets", [])
        apk_assets = [
            asset for asset in assets
            if str(asset.get("name", "")).lower().endswith(".apk")
        ]
        asset = next(
            (item for item in apk_assets if "arm64" in str(item.get("name", "")).lower()),
            apk_assets[0] if apk_assets else None,
        )
        download_url = asset.get("browser_download_url", "") if asset else ""
        if not download_url.startswith("https://github.com/efremandrei/TripPlanner/releases/download/"):
            raise ValueError("Latest release has no valid APK asset")
    except Exception as error:
        logger.warning("latest_build_lookup_failed error_type=%s", type(error).__name__)
        raise HTTPException(status_code=503, detail="The latest Android download is temporarily unavailable") from error
    return RedirectResponse(download_url, status_code=302)


@app.get(f"{BASE_PATH}/config")
def public_config():
    return {"googleClientId": GOOGLE_WEB_CLIENT_ID}


def masked_email(email: str) -> str:
    local, separator, domain = email.partition("@")
    if not separator:
        return "<missing-or-invalid>"
    return f"{local[:1]}***@{domain}"


def verified_google_identity(request: GoogleSessionRequest, request_id: str = "unknown"):
    logger.info(
        "google_auth request_id=%s event=verification_started id_token_present=%s id_token_length=%s client_id_configured=%s",
        request_id,
        bool(request.id_token),
        len(request.id_token),
        bool(GOOGLE_WEB_CLIENT_ID),
    )
    if not GOOGLE_WEB_CLIENT_ID:
        logger.error("google_auth request_id=%s event=verification_failed reason=server_client_id_missing", request_id)
        raise HTTPException(status_code=503, detail="Trip sharing is not configured on the server")
    try:
        claims = id_token.verify_oauth2_token(
            request.id_token,
            GoogleRequest(),
            audience=GOOGLE_WEB_CLIENT_ID,
        )
    except Exception as error:
        safe_error = str(error).replace(request.id_token, "<redacted-id-token>")
        safe_error = safe_error.replace(GOOGLE_WEB_CLIENT_ID, "<configured-client-id>").replace("\n", " ")[:240]
        logger.warning(
            "google_auth request_id=%s event=verification_failed reason=google_token_rejected exception=%s detail=%s",
            request_id,
            type(error).__name__,
            safe_error or "<no-detail>",
        )
        raise HTTPException(status_code=401, detail="Google sign-in could not be verified")
    if claims.get("iss") not in ("accounts.google.com", "https://accounts.google.com"):
        logger.warning("google_auth request_id=%s event=verification_failed reason=invalid_issuer", request_id)
        raise HTTPException(status_code=401, detail="Google sign-in issuer is invalid")
    if claims.get("email_verified") is not True:
        logger.warning("google_auth request_id=%s event=verification_failed reason=email_not_verified", request_id)
        raise HTTPException(status_code=403, detail="Use a verified Google account to share trips")
    uid = str(claims.get("sub", "")).strip()
    email = normalize_email(str(claims.get("email", "")))
    display_name = str(claims.get("name") or email).strip()[:120]
    if not uid:
        logger.warning("google_auth request_id=%s event=verification_failed reason=subject_missing", request_id)
        raise HTTPException(status_code=401, detail="Google sign-in did not include an account ID")
    logger.info(
        "google_auth request_id=%s event=identity_verified issuer=%s email=%s email_verified=true subject_present=true",
        request_id,
        claims.get("iss"),
        masked_email(email),
    )
    return uid, email, display_name


@app.post(f"{API_PATH}/session")
def create_session(request: GoogleSessionRequest, http_request: Request):
    request_id = getattr(http_request.state, "request_id", "unknown")
    google_sub, email, display_name = verified_google_identity(request, request_id)

    def create_logged_session(db, uid: str, now: int, strategy: str):
        result = issue_session(db, uid, now)
        logger.info(
            "google_auth request_id=%s event=session_issued strategy=%s email=%s response_token_present=%s",
            request_id,
            strategy,
            masked_email(email),
            bool(result.get("token")),
        )
        return result

    now = int(time.time())
    with database() as db:
        linked = db.execute("SELECT uid FROM users WHERE google_sub = ?", (google_sub,)).fetchone()
        if linked:
            uid = linked["uid"]
            email_owner = db.execute(
                "SELECT uid FROM users WHERE email = ? COLLATE NOCASE AND uid != ?", (email, uid)
            ).fetchone()
            if email_owner:
                logger.warning(
                    "google_auth request_id=%s event=session_rejected reason=email_owned_by_another_account strategy=linked_identity email=%s",
                    request_id,
                    masked_email(email),
                )
                raise HTTPException(status_code=409, detail="This Google email is already used by another Tripper account")
            db.execute("UPDATE users SET email = ?, display_name = ? WHERE uid = ?", (email, display_name, uid))
            return create_logged_session(db, uid, now, "existing_google_identity")

        email_owner = db.execute(
            "SELECT uid, account_name, google_sub FROM users WHERE email = ? COLLATE NOCASE", (email,)
        ).fetchone()
        if email_owner:
            if email_owner["account_name"]:
                if email_owner["google_sub"] and email_owner["google_sub"] != google_sub:
                    logger.warning(
                        "google_auth request_id=%s event=session_rejected reason=google_identity_mismatch strategy=local_account email=%s",
                        request_id,
                        masked_email(email),
                    )
                    raise HTTPException(status_code=409, detail="This email is already connected to a different Google identity")
                db.execute(
                    "UPDATE users SET google_sub = ?, display_name = ? WHERE uid = ?",
                    (google_sub, display_name, email_owner["uid"]),
                )
                return create_logged_session(db, email_owner["uid"], now, "linked_existing_local_account")
            if email_owner["google_sub"] and email_owner["google_sub"] != google_sub:
                logger.warning(
                    "google_auth request_id=%s event=session_rejected reason=google_identity_mismatch strategy=existing_email email=%s",
                    request_id,
                    masked_email(email),
                )
                raise HTTPException(status_code=409, detail="This Google email is already connected to a different Google identity")
            uid = email_owner["uid"]
            db.execute("UPDATE users SET google_sub = ?, display_name = ? WHERE uid = ?", (google_sub, display_name, uid))
            return create_logged_session(db, uid, now, "existing_email_account")

        uid = google_sub
        db.execute(
            """INSERT INTO users(uid, email, display_name, created_at, google_sub)
               VALUES(?, ?, ?, ?, ?)""",
            (uid, email, display_name, now, google_sub),
        )
        return create_logged_session(db, uid, now, "new_google_account")


@app.post(f"{API_PATH}/accounts/link-google")
def link_google_account(request: GoogleSessionRequest, user: CurrentUser):
    if not user.get("account_name"):
        raise HTTPException(status_code=409, detail="Sign in with your Tripper account name and password before linking Google")
    google_sub, email, display_name = verified_google_identity(request)
    now = int(time.time())

    with database() as db:
        current = db.execute("SELECT uid, google_sub FROM users WHERE uid = ?", (user["uid"],)).fetchone()
        if current is None:
            raise HTTPException(status_code=401, detail="Sign in again before linking Google")
        if current["google_sub"] and current["google_sub"] != google_sub:
            raise HTTPException(status_code=409, detail="This Tripper account is already linked to a different Google account")

        source = db.execute("SELECT uid, account_name FROM users WHERE google_sub = ?", (google_sub,)).fetchone()
        source_uid = source["uid"] if source else None
        if source_uid and source_uid != user["uid"] and source["account_name"]:
            raise HTTPException(status_code=409, detail="This Google account is already linked to another Tripper account")
        email_owner = db.execute(
            "SELECT uid FROM users WHERE email = ? COLLATE NOCASE AND uid NOT IN (?, ?)",
            (email, user["uid"], source_uid or user["uid"]),
        ).fetchone()
        if email_owner:
            raise HTTPException(status_code=409, detail="This Google email is already used by another Tripper account")

        if source_uid and source_uid != user["uid"]:
            db.execute("UPDATE trips SET owner_uid = ? WHERE owner_uid = ?", (user["uid"], source_uid))
            db.execute(
                """INSERT OR IGNORE INTO trip_members(trip_id, uid, role)
                   SELECT trip_id, ?, role FROM trip_members WHERE uid = ?""",
                (user["uid"], source_uid),
            )
            db.execute("DELETE FROM trip_members WHERE uid = ?", (source_uid,))
            db.execute(
                """INSERT OR IGNORE INTO trip_members(trip_id, uid, role)
                   SELECT id, ?, 'owner' FROM trips WHERE owner_uid = ?""",
                (user["uid"], user["uid"]),
            )
            db.execute("UPDATE trip_members SET role = 'owner' WHERE uid = ? AND trip_id IN (SELECT id FROM trips WHERE owner_uid = ?)",
                       (user["uid"], user["uid"]))
            db.execute("UPDATE trip_invites SET invited_uid = ? WHERE invited_uid = ?", (user["uid"], source_uid))
            db.execute("UPDATE trip_invites SET created_by_uid = ? WHERE created_by_uid = ?", (user["uid"], source_uid))
            db.execute("UPDATE sessions SET uid = ? WHERE uid = ?", (user["uid"], source_uid))
            db.execute("UPDATE trip_actions SET actor_uid=? WHERE actor_uid=?", (user["uid"], source_uid))
            db.execute("UPDATE trip_creations SET uid=? WHERE uid=?", (user["uid"], source_uid))
            db.execute("UPDATE trip_join_links SET created_by_uid=? WHERE created_by_uid=?", (user["uid"], source_uid))
            db.execute("DELETE FROM users WHERE uid = ?", (source_uid,))

        db.execute(
            "UPDATE users SET email = ?, google_sub = ?, display_name = ? WHERE uid = ?",
            (email, google_sub, display_name, user["uid"]),
        )
        result = issue_session(db, user["uid"], now)
        return result


@app.get(f"{API_PATH}/session")
def current_session(user: CurrentUser):
    return {
        "uid": user["uid"],
        "email": user["email"],
        "displayName": user["display_name"],
        "accountName": user["account_name"],
        "googleLinked": bool(user["google_sub"]),
    }


@app.post(f"{API_PATH}/accounts/register")
def register_account(request: LocalAccountRequest):
    account_name = normalize_account_name(request.account_name)
    now = int(time.time())
    salt = secrets.token_bytes(16)
    uid = f"local:{uuid.uuid4().hex}"
    synthetic_email = f"{account_name}@local.tripplanner.invalid"
    with database() as db:
        if db.execute("SELECT 1 FROM users WHERE account_name = ? COLLATE NOCASE", (account_name,)).fetchone():
            raise HTTPException(status_code=409, detail="That account name is already registered")
        db.execute(
            """INSERT INTO users(uid, email, display_name, created_at, account_name, password_salt, password_hash)
               VALUES(?, ?, ?, ?, ?, ?, ?)""",
            (uid, synthetic_email, request.account_name.strip(), now, account_name, salt.hex(), password_digest(request.password, salt).hex()),
        )
        return issue_session(db, uid, now)


@app.post(f"{API_PATH}/accounts/login")
def login_account(request: LocalAccountRequest):
    account_name = normalize_account_name(request.account_name)
    with database() as db:
        user = db.execute(
            "SELECT uid, password_salt, password_hash FROM users WHERE account_name = ? COLLATE NOCASE",
            (account_name,),
        ).fetchone()
        if user is None or not user["password_salt"] or not user["password_hash"]:
            raise HTTPException(status_code=401, detail="Account name or password is incorrect")
        actual = password_digest(request.password, bytes.fromhex(user["password_salt"]))
        if not secrets.compare_digest(actual.hex(), user["password_hash"]):
            raise HTTPException(status_code=401, detail="Account name or password is incorrect")
        return issue_session(db, user["uid"], int(time.time()))


@app.delete(f"{API_PATH}/session")
def revoke_session(user: CurrentUser, authorization: Annotated[str, Header()]):
    token = authorization[7:].strip()
    with database() as db:
        db.execute("DELETE FROM sessions WHERE token_hash = ?", (token_hash(token),))
    return {"ok": True}


@app.get(f"{API_PATH}/catalog")
def catalog(user: CurrentUser):
    require_google_account(user)
    with database() as db:
        rows = db.execute("""SELECT t.id, t.owner_uid AS ownerUid, t.title, t.revision,
            t.updated_at AS updatedAt, m.role,
            CASE WHEN json_valid(t.snapshot) THEN json_extract(t.snapshot, '$.trip.startDate') END AS startDate,
            CASE WHEN json_valid(t.snapshot) THEN json_extract(t.snapshot, '$.trip.endDate') END AS endDate,
            (SELECT count(*) FROM trip_members WHERE trip_id=t.id) AS travelers
            FROM trips t JOIN trip_members m ON t.id=m.trip_id WHERE m.uid=?""", (user["uid"],))
        return {"trips": [dict(row) for row in rows]}


@app.get(f"{API_PATH}/trips/{{trip_id}}")
def download_trip(trip_id: str, user: CurrentUser):
    require_google_account(user)
    with database() as db:
        return trip_response(db, trip_id, user["uid"])


@app.get(f"{API_PATH}/trips")
def list_trips(user: CurrentUser):
    if not user.get("google_sub"):
        return {"trips": []}
    with database() as db:
        rows = db.execute(
            "SELECT trip_id FROM trip_members WHERE uid = ? ORDER BY trip_id",
            (user["uid"],),
        ).fetchall()
        return {"trips": [trip_response(db, row["trip_id"], user["uid"]) for row in rows]}


@app.post(f"{API_PATH}/trips")
def create_trip(request: CreateTripRequest, user: CurrentUser):
    require_google_account(user)
    if len(request.snapshot.encode("utf-8")) > MAX_SNAPSHOT_BYTES:
        raise HTTPException(status_code=413, detail="Trip is too large to share")
    trip_id = uuid.uuid4().hex
    now = int(time.time() * 1000)
    with database() as db:
        if request.operation_id:
            db.execute("BEGIN IMMEDIATE")
            previous = db.execute("SELECT trip_id FROM trip_creations WHERE uid=? AND operation=?",
                                  (user["uid"], request.operation_id)).fetchone()
            if previous:
                return trip_response(db, previous["trip_id"], user["uid"])
        db.execute(
            "INSERT INTO trips(id, owner_uid, title, snapshot, revision, updated_at) VALUES(?, ?, ?, ?, 1, ?)",
            (trip_id, user["uid"], request.title.strip(), request.snapshot, now),
        )
        db.execute(
            "INSERT INTO trip_actions(id, trip_id, serial_number, serial_value, action_type, actor_uid, created_at) VALUES(?, ?, '1', 1, 'trip_created', ?, ?)",
            (uuid.uuid4().hex, trip_id, user["uid"], now),
        )
        db.execute(
            "INSERT INTO trip_members(trip_id, uid, role) VALUES(?, ?, 'owner')",
            (trip_id, user["uid"]),
        )
        if request.operation_id:
            db.execute("INSERT INTO trip_creations VALUES(?,?,?)", (user["uid"], request.operation_id, trip_id))
        return trip_response(db, trip_id, user["uid"])


@app.put(f"{API_PATH}/trips/{{trip_id}}")
def update_trip(trip_id: str, request: UpdateTripRequest, user: CurrentUser):
    trip_id = canonical_id(trip_id)
    require_google_account(user)
    if len(request.snapshot.encode("utf-8")) > MAX_SNAPSHOT_BYTES:
        raise HTTPException(status_code=413, detail="Trip is too large to share")
    if request.serial_number is None:
        request.serial_number = format(request.revision + 1, "X")
    if not re.fullmatch(r"[0-9a-fA-F]+", request.serial_number):
        raise HTTPException(status_code=422, detail="Action serial number must be hexadecimal")
    serial_value = int(request.serial_number, 16)
    if serial_value != request.revision + 1:
        raise HTTPException(status_code=422, detail="Action serial number must increase by exactly one")
    now = int(time.time() * 1000)
    with database() as db:
        member = db.execute(
            "SELECT role FROM trip_members WHERE trip_id = ? AND uid = ?",
            (trip_id, user["uid"]),
        ).fetchone()
        if member is None:
            raise HTTPException(status_code=404, detail="Shared trip not found")
        if member["role"] == "viewer":
            raise HTTPException(status_code=403, detail="You have read-only access to this trip")
        updated = db.execute(
            """UPDATE trips SET snapshot = ?, title = ?, revision = ?, updated_at = ?
               WHERE id = ? AND revision = ?""",
            (request.snapshot, request.title.strip(), serial_value, now, trip_id, request.revision),
        )
        if updated.rowcount != 1:
            current = trip_response(db, trip_id, user["uid"])
            raise HTTPException(status_code=409, detail={"message": "A newer shared edit exists", "trip": current})
        db.execute(
            """INSERT INTO trip_actions(id, trip_id, serial_number, serial_value, action_type, actor_uid, created_at)
               VALUES(?, ?, ?, ?, 'trip_saved', ?, ?)""",
            (uuid.uuid4().hex, trip_id, format(serial_value, "X"), serial_value, user["uid"], now),
        )
        return trip_response(db, trip_id, user["uid"])


@app.post(f"{API_PATH}/trips/{{trip_id}}/invites")
def create_invite(trip_id: str, request: InviteRequest, user: CurrentUser):
    trip_id = canonical_id(trip_id)
    require_google_account(user)
    identifier = normalize_email(request.email)
    role = request.role.strip().lower()
    if role not in {"viewer", "editor"}:
        raise HTTPException(status_code=422, detail="Choose read-only or read-and-write access")
    now = int(time.time() * 1000)
    with database() as db:
        db.execute("BEGIN IMMEDIATE")
        require_trip_owner(db, trip_id, user["uid"])
        if identifier == user["email"].lower():
            raise HTTPException(status_code=409, detail="You already own this trip")
        existing_member = db.execute(
            """SELECT 1 FROM trip_members JOIN users USING(uid)
               WHERE trip_members.trip_id = ? AND lower(users.email) = ?""",
            (trip_id, identifier),
        ).fetchone()
        if existing_member:
            raise HTTPException(status_code=409, detail="That person already has access")
        count = db.execute("SELECT COUNT(*) AS n FROM trip_members WHERE trip_id = ?", (trip_id,)).fetchone()["n"]
        if count >= MAX_MEMBERS:
            raise HTTPException(status_code=409, detail=f"A trip can have up to {MAX_MEMBERS} people")
        pending = db.execute(
            """SELECT id FROM trip_invites WHERE trip_id = ? AND status = 'pending'
               AND invited_email = ? COLLATE NOCASE""",
            (trip_id, identifier),
        ).fetchone()
        if pending:
            db.execute("UPDATE trip_invites SET role = ? WHERE id = ?", (role, pending["id"]))
            invite_id = pending["id"]
        else:
            invite_id = uuid.uuid4().hex
            db.execute(
                """INSERT INTO trip_invites(id, trip_id, invited_email, invited_uid, role, created_by_uid, created_at, status)
                   VALUES(?, ?, ?, NULL, ?, ?, ?, 'pending')""",
                (invite_id, trip_id, identifier, role, user["uid"], now),
            )
        trip = db.execute("SELECT title FROM trips WHERE id = ?", (trip_id,)).fetchone()
    try:
        email_sent = send_invite_email(identifier, trip["title"], user["display_name"], role)
    except Exception:
        logger.exception("Could not send trip invitation email")
        email_sent = False
    return {"id": invite_id, "email": identifier, "role": role, "emailSent": email_sent, "status": "pending"}


@app.get(f"{API_PATH}/trips/{{trip_id}}/invites")
def list_trip_invites(trip_id: str, user: CurrentUser):
    require_google_account(user)
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        rows = db.execute(
            """SELECT id, invited_email AS email, role, created_at AS createdAt
               FROM trip_invites WHERE trip_id = ? AND status = 'pending' ORDER BY created_at""",
            (trip_id,),
        ).fetchall()
        return {"invites": [dict(row) for row in rows]}


@app.delete(f"{API_PATH}/trips/{{trip_id}}/invites/{{invite_id}}")
def revoke_invite(trip_id: str, invite_id: str, user: CurrentUser):
    trip_id = canonical_id(trip_id)
    invite_id = canonical_id(invite_id)
    require_google_account(user)
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        db.execute(
            "UPDATE OR REPLACE trip_invites SET status = 'revoked' WHERE id = ? AND trip_id = ? AND status = 'pending'",
            (invite_id, trip_id),
        )
    return {"ok": True}


@app.get(f"{API_PATH}/invites")
def list_my_invites(user: CurrentUser):
    if not user.get("google_sub"):
        return {"invites": []}
    with database() as db:
        rows = db.execute(
            """SELECT trip_invites.id, trip_invites.invited_email AS email,
                      trip_invites.created_at AS createdAt, trips.id AS tripId,
                      trips.title, trip_invites.role, users.display_name AS ownerName,
                      CASE WHEN users.account_name IS NOT NULL THEN users.account_name ELSE users.email END AS ownerEmail
               FROM trip_invites JOIN trips ON trips.id = trip_invites.trip_id
               JOIN users ON users.uid = trip_invites.created_by_uid
               WHERE (trip_invites.invited_email = ? COLLATE NOCASE OR trip_invites.invited_uid = ?)
                 AND trip_invites.status = 'pending'
               ORDER BY trip_invites.created_at DESC""",
            (user["email"].lower(), user["uid"]),
        ).fetchall()
        return {"invites": [dict(row) for row in rows]}


@app.post(f"{API_PATH}/invites/{{invite_id}}/accept")
def accept_invite(invite_id: str, user: CurrentUser):
    invite_id = canonical_id(invite_id)
    require_google_account(user)
    with database() as db:
        db.execute("BEGIN IMMEDIATE")
        invite = db.execute(
            """SELECT trip_id, invited_email, invited_uid, role FROM trip_invites
               WHERE id = ? AND status = 'pending'""",
            (invite_id,),
        ).fetchone()
        if invite is None:
            raise HTTPException(status_code=404, detail="Invitation is no longer available")
        if invite["invited_uid"]:
            if invite["invited_uid"] != user["uid"]:
                raise HTTPException(status_code=403, detail="This invitation belongs to a different Trip Planner account")
        elif invite["invited_email"].lower() != user["email"].lower():
            raise HTTPException(status_code=403, detail="This invitation belongs to a different Google account")
        count = db.execute(
            "SELECT COUNT(*) AS n FROM trip_members WHERE trip_id = ?",
            (invite["trip_id"],),
        ).fetchone()["n"]
        if count >= MAX_MEMBERS:
            raise HTTPException(status_code=409, detail="This trip already has the maximum number of people")
        db.execute(
            "INSERT OR IGNORE INTO trip_members(trip_id, uid, role) VALUES(?, ?, ?)",
            (invite["trip_id"], user["uid"], invite["role"]),
        )
        db.execute("UPDATE OR REPLACE trip_invites SET status = 'accepted' WHERE id = ?", (invite_id,))
        return trip_response(db, invite["trip_id"], user["uid"])


@app.post(f"{API_PATH}/invites/{{invite_id}}/decline")
def decline_invite(invite_id: str, user: CurrentUser):
    require_google_account(user)
    with database() as db:
        changed = db.execute("""UPDATE OR REPLACE trip_invites SET status='revoked' WHERE id=? AND status='pending'
            AND (invited_uid=? OR (invited_uid IS NULL AND invited_email=? COLLATE NOCASE))""",
            (invite_id, user["uid"], user["email"]))
        if not changed.rowcount:
            raise HTTPException(404, "Invitation unavailable")
    return {"ok": True}


@app.put(f"{API_PATH}/trips/{{trip_id}}/members/{{member_uid}}")
def set_permission(trip_id: str, member_uid: str, request: PermissionRequest, user: CurrentUser):
    require_google_account(user)
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        changed = db.execute("UPDATE trip_members SET role=? WHERE trip_id=? AND uid=? AND role!='owner'",
                             (request.role, trip_id, member_uid))
        if not changed.rowcount:
            raise HTTPException(404, "Traveler unavailable")
    return {"ok": True}


@app.delete(f"{API_PATH}/trips/{{trip_id}}/members/{{member_uid}}")
def remove_member(trip_id: str, member_uid: str, user: CurrentUser):
    require_google_account(user)
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        if member_uid == user["uid"]:
            raise HTTPException(status_code=409, detail="The owner cannot remove themselves")
        db.execute("DELETE FROM trip_members WHERE trip_id = ? AND uid = ?", (trip_id, member_uid))
    return {"ok": True}


app.mount(BASE_PATH, StaticFiles(directory=WEB_DIR, html=True), name="tripplanner-web")
