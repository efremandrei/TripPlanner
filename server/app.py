import hashlib
import os
import secrets
import sqlite3
import time
import uuid
from contextlib import contextmanager
from typing import Annotated

from fastapi import Depends, FastAPI, Header, HTTPException
from google.auth.transport.requests import Request as GoogleRequest
from google.oauth2 import id_token
from pydantic import BaseModel, Field


APP_VERSION = "0.1.0"
BASE_PATH = "/tripper"
API_PATH = f"{BASE_PATH}/api/v1"
DATA_DIR = os.environ.get("DATA_DIR", "/app/data")
DATABASE_PATH = os.path.join(DATA_DIR, "tripplanner.sqlite3")
GOOGLE_WEB_CLIENT_ID = os.environ.get("GOOGLE_WEB_CLIENT_ID", "").strip()
SESSION_TTL_SECONDS = 30 * 24 * 60 * 60
MAX_SNAPSHOT_BYTES = 750_000
MAX_MEMBERS = 20

os.makedirs(DATA_DIR, exist_ok=True)

app = FastAPI(
    title="Trip Planner collaboration API",
    version=APP_VERSION,
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
)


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
                created_at INTEGER NOT NULL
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
                role TEXT NOT NULL CHECK(role IN ('owner', 'editor')),
                PRIMARY KEY(trip_id, uid)
            );
            CREATE INDEX IF NOT EXISTS trip_members_uid_idx ON trip_members(uid);
            CREATE TABLE IF NOT EXISTS trip_invites (
                id TEXT PRIMARY KEY,
                trip_id TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
                invited_email TEXT NOT NULL COLLATE NOCASE,
                created_by_uid TEXT NOT NULL REFERENCES users(uid),
                created_at INTEGER NOT NULL,
                status TEXT NOT NULL CHECK(status IN ('pending', 'accepted', 'revoked')),
                UNIQUE(trip_id, invited_email, status)
            );
            CREATE INDEX IF NOT EXISTS trip_invites_email_idx ON trip_invites(invited_email, status);
            """
        )


initialize_database()


class GoogleSessionRequest(BaseModel):
    id_token: str = Field(min_length=20, max_length=10_000)


class CreateTripRequest(BaseModel):
    snapshot: str = Field(min_length=2, max_length=MAX_SNAPSHOT_BYTES)
    title: str = Field(min_length=1, max_length=160)


class UpdateTripRequest(BaseModel):
    snapshot: str = Field(min_length=2, max_length=MAX_SNAPSHOT_BYTES)
    revision: int = Field(ge=1)
    title: str = Field(min_length=1, max_length=160)


class InviteRequest(BaseModel):
    email: str = Field(min_length=3, max_length=254)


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
            """SELECT users.uid, users.email, users.display_name
               FROM sessions JOIN users USING(uid)
               WHERE sessions.token_hash = ? AND sessions.expires_at > ?""",
            (token_hash(token), now),
        ).fetchone()
    if row is None:
        raise HTTPException(status_code=401, detail="Sharing session expired; link Google again")
    return dict(row)


CurrentUser = Annotated[dict, Depends(require_user)]


def normalize_email(email: str) -> str:
    normalized = email.strip().lower()
    if "@" not in normalized or normalized.startswith("@") or normalized.endswith("@"):
        raise HTTPException(status_code=422, detail="Enter a valid Google account email")
    return normalized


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
        """SELECT users.uid, users.email, users.display_name, trip_members.role
           FROM trip_members JOIN users USING(uid)
           WHERE trip_members.trip_id = ? ORDER BY trip_members.role, users.email""",
        (trip_id,),
    ).fetchall()
    invites = db.execute(
        """SELECT id, invited_email, created_at FROM trip_invites
           WHERE trip_id = ? AND status = 'pending' ORDER BY created_at""",
        (trip_id,),
    ).fetchall() if trip["owner_uid"] == uid else []
    return {
        "id": trip["id"],
        "ownerUid": trip["owner_uid"],
        "title": trip["title"],
        "snapshot": trip["snapshot"],
        "revision": trip["revision"],
        "updatedAt": trip["updated_at"],
        "role": trip["role"],
        "members": [dict(member) for member in members],
        "pendingInvites": [
            {"id": invite["id"], "email": invite["invited_email"], "createdAt": invite["created_at"]}
            for invite in invites
        ],
    }


def require_trip_owner(db: sqlite3.Connection, trip_id: str, uid: str):
    trip = db.execute("SELECT owner_uid FROM trips WHERE id = ?", (trip_id,)).fetchone()
    if trip is None:
        raise HTTPException(status_code=404, detail="Shared trip not found")
    if trip["owner_uid"] != uid:
        raise HTTPException(status_code=403, detail="Only the trip owner can manage invitations")


@app.get(f"{BASE_PATH}/healthz")
def health():
    return {"status": "ok", "app": "tripplanner-collaboration", "version": APP_VERSION}


@app.post(f"{API_PATH}/session")
def create_session(request: GoogleSessionRequest):
    if not GOOGLE_WEB_CLIENT_ID:
        raise HTTPException(status_code=503, detail="Trip sharing is not configured on the server")
    try:
        claims = id_token.verify_oauth2_token(
            request.id_token,
            GoogleRequest(),
            audience=GOOGLE_WEB_CLIENT_ID,
        )
    except Exception:
        raise HTTPException(status_code=401, detail="Google sign-in could not be verified")
    if claims.get("iss") not in ("accounts.google.com", "https://accounts.google.com"):
        raise HTTPException(status_code=401, detail="Google sign-in issuer is invalid")
    if claims.get("email_verified") is not True:
        raise HTTPException(status_code=403, detail="Use a verified Google account to share trips")
    uid = str(claims.get("sub", "")).strip()
    email = normalize_email(str(claims.get("email", "")))
    display_name = str(claims.get("name") or email).strip()[:120]
    if not uid:
        raise HTTPException(status_code=401, detail="Google sign-in did not include an account ID")

    now = int(time.time())
    token = secrets.token_urlsafe(48)
    with database() as db:
        db.execute(
            """INSERT INTO users(uid, email, display_name, created_at) VALUES(?, ?, ?, ?)
               ON CONFLICT(uid) DO UPDATE SET email = excluded.email, display_name = excluded.display_name""",
            (uid, email, display_name, now),
        )
        db.execute("DELETE FROM sessions WHERE expires_at <= ?", (now,))
        db.execute(
            "INSERT INTO sessions(token_hash, uid, expires_at, created_at) VALUES(?, ?, ?, ?)",
            (token_hash(token), uid, now + SESSION_TTL_SECONDS, now),
        )
    return {
        "token": token,
        "expiresAt": now + SESSION_TTL_SECONDS,
        "uid": uid,
        "email": email,
        "displayName": display_name,
    }


@app.delete(f"{API_PATH}/session")
def revoke_session(user: CurrentUser, authorization: Annotated[str, Header()]):
    token = authorization[7:].strip()
    with database() as db:
        db.execute("DELETE FROM sessions WHERE token_hash = ?", (token_hash(token),))
    return {"ok": True}


@app.get(f"{API_PATH}/trips")
def list_trips(user: CurrentUser):
    with database() as db:
        rows = db.execute(
            "SELECT trip_id FROM trip_members WHERE uid = ? ORDER BY trip_id",
            (user["uid"],),
        ).fetchall()
        return {"trips": [trip_response(db, row["trip_id"], user["uid"]) for row in rows]}


@app.post(f"{API_PATH}/trips")
def create_trip(request: CreateTripRequest, user: CurrentUser):
    if len(request.snapshot.encode("utf-8")) > MAX_SNAPSHOT_BYTES:
        raise HTTPException(status_code=413, detail="Trip is too large to share")
    trip_id = uuid.uuid4().hex
    now = int(time.time() * 1000)
    with database() as db:
        db.execute(
            "INSERT INTO trips(id, owner_uid, title, snapshot, revision, updated_at) VALUES(?, ?, ?, ?, 1, ?)",
            (trip_id, user["uid"], request.title.strip(), request.snapshot, now),
        )
        db.execute(
            "INSERT INTO trip_members(trip_id, uid, role) VALUES(?, ?, 'owner')",
            (trip_id, user["uid"]),
        )
        return trip_response(db, trip_id, user["uid"])


@app.put(f"{API_PATH}/trips/{{trip_id}}")
def update_trip(trip_id: str, request: UpdateTripRequest, user: CurrentUser):
    if len(request.snapshot.encode("utf-8")) > MAX_SNAPSHOT_BYTES:
        raise HTTPException(status_code=413, detail="Trip is too large to share")
    now = int(time.time() * 1000)
    with database() as db:
        member = db.execute(
            "SELECT 1 FROM trip_members WHERE trip_id = ? AND uid = ?",
            (trip_id, user["uid"]),
        ).fetchone()
        if member is None:
            raise HTTPException(status_code=404, detail="Shared trip not found")
        updated = db.execute(
            """UPDATE trips SET snapshot = ?, title = ?, revision = revision + 1, updated_at = ?
               WHERE id = ? AND revision = ?""",
            (request.snapshot, request.title.strip(), now, trip_id, request.revision),
        )
        if updated.rowcount != 1:
            current = trip_response(db, trip_id, user["uid"])
            raise HTTPException(status_code=409, detail={"message": "A newer shared edit exists", "trip": current})
        return trip_response(db, trip_id, user["uid"])


@app.post(f"{API_PATH}/trips/{{trip_id}}/invites")
def create_invite(trip_id: str, request: InviteRequest, user: CurrentUser):
    email = normalize_email(request.email)
    now = int(time.time() * 1000)
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        if email == user["email"].lower():
            raise HTTPException(status_code=409, detail="You already own this trip")
        existing_member = db.execute(
            """SELECT 1 FROM trip_members JOIN users USING(uid)
               WHERE trip_members.trip_id = ? AND lower(users.email) = ?""",
            (trip_id, email),
        ).fetchone()
        if existing_member:
            raise HTTPException(status_code=409, detail="That person already has access")
        count = db.execute("SELECT COUNT(*) AS n FROM trip_members WHERE trip_id = ?", (trip_id,)).fetchone()["n"]
        if count >= MAX_MEMBERS:
            raise HTTPException(status_code=409, detail=f"A trip can have up to {MAX_MEMBERS} people")
        pending = db.execute(
            """SELECT id FROM trip_invites WHERE trip_id = ? AND invited_email = ? AND status = 'pending'""",
            (trip_id, email),
        ).fetchone()
        if pending:
            return {"id": pending["id"], "email": email, "status": "pending"}
        invite_id = uuid.uuid4().hex
        db.execute(
            """INSERT INTO trip_invites(id, trip_id, invited_email, created_by_uid, created_at, status)
               VALUES(?, ?, ?, ?, ?, 'pending')""",
            (invite_id, trip_id, email, user["uid"], now),
        )
        return {"id": invite_id, "email": email, "status": "pending"}


@app.get(f"{API_PATH}/trips/{{trip_id}}/invites")
def list_trip_invites(trip_id: str, user: CurrentUser):
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        rows = db.execute(
            """SELECT id, invited_email AS email, created_at AS createdAt
               FROM trip_invites WHERE trip_id = ? AND status = 'pending' ORDER BY created_at""",
            (trip_id,),
        ).fetchall()
        return {"invites": [dict(row) for row in rows]}


@app.delete(f"{API_PATH}/trips/{{trip_id}}/invites/{{invite_id}}")
def revoke_invite(trip_id: str, invite_id: str, user: CurrentUser):
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        db.execute(
            "UPDATE trip_invites SET status = 'revoked' WHERE id = ? AND trip_id = ? AND status = 'pending'",
            (invite_id, trip_id),
        )
    return {"ok": True}


@app.get(f"{API_PATH}/invites")
def list_my_invites(user: CurrentUser):
    with database() as db:
        rows = db.execute(
            """SELECT trip_invites.id, trip_invites.invited_email AS email,
                      trip_invites.created_at AS createdAt, trips.id AS tripId,
                      trips.title, users.display_name AS ownerName, users.email AS ownerEmail
               FROM trip_invites JOIN trips ON trips.id = trip_invites.trip_id
               JOIN users ON users.uid = trip_invites.created_by_uid
               WHERE trip_invites.invited_email = ? AND trip_invites.status = 'pending'
               ORDER BY trip_invites.created_at DESC""",
            (user["email"].lower(),),
        ).fetchall()
        return {"invites": [dict(row) for row in rows]}


@app.post(f"{API_PATH}/invites/{{invite_id}}/accept")
def accept_invite(invite_id: str, user: CurrentUser):
    with database() as db:
        invite = db.execute(
            """SELECT trip_id, invited_email FROM trip_invites
               WHERE id = ? AND status = 'pending'""",
            (invite_id,),
        ).fetchone()
        if invite is None:
            raise HTTPException(status_code=404, detail="Invitation is no longer available")
        if invite["invited_email"].lower() != user["email"].lower():
            raise HTTPException(status_code=403, detail="This invitation belongs to a different Google account")
        count = db.execute(
            "SELECT COUNT(*) AS n FROM trip_members WHERE trip_id = ?",
            (invite["trip_id"],),
        ).fetchone()["n"]
        if count >= MAX_MEMBERS:
            raise HTTPException(status_code=409, detail="This trip already has the maximum number of people")
        db.execute(
            "INSERT OR IGNORE INTO trip_members(trip_id, uid, role) VALUES(?, ?, 'editor')",
            (invite["trip_id"], user["uid"]),
        )
        db.execute("UPDATE trip_invites SET status = 'accepted' WHERE id = ?", (invite_id,))
        return trip_response(db, invite["trip_id"], user["uid"])


@app.delete(f"{API_PATH}/trips/{{trip_id}}/members/{{member_uid}}")
def remove_member(trip_id: str, member_uid: str, user: CurrentUser):
    with database() as db:
        require_trip_owner(db, trip_id, user["uid"])
        if member_uid == user["uid"]:
            raise HTTPException(status_code=409, detail="The owner cannot remove themselves")
        db.execute("DELETE FROM trip_members WHERE trip_id = ? AND uid = ?", (trip_id, member_uid))
    return {"ok": True}
