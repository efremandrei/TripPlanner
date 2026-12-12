(() => {
  "use strict";

  const API = "/tripper/api/v1";
  const SESSION_KEY = "tripplanner.web.session";
  const root = document.getElementById("app");
  const startup = document.getElementById("startup");
  const toastBox = document.getElementById("toast");
  const state = {
    config: null,
    session: readSession(),
    authMode: "login",
    trips: [],
    invites: [],
    selectedId: null,
    draft: null,
    editTitle: "",
    view: "trips",
    createForm: false,
    editItemId: null,
    error: "",
    googleLinkStatus: "",
    saving: false
  };

  function readSession() {
    try { return JSON.parse(sessionStorage.getItem(SESSION_KEY) || "null"); }
    catch { return null; }
  }

  function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => ({
      "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[character]);
  }

  function initials(value) {
    return String(value || "?").trim().split(/[\s@._-]+/).filter(Boolean).slice(0, 2).map(part => part[0]).join("").toUpperCase();
  }

  function tripShareUrl(trip) {
    const url = new URL("/tripper/", window.location.origin);
    url.searchParams.set("trip", trip.id);
    return url.toString();
  }

  async function copyText(value) {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return;
    }
    const field = document.createElement("textarea");
    field.value = value;
    field.setAttribute("readonly", "");
    field.style.position = "fixed";
    field.style.opacity = "0";
    document.body.append(field);
    field.select();
    const copied = document.execCommand("copy");
    field.remove();
    if (!copied) throw new Error("The trip link could not be copied on this browser");
  }

  function toast(message) {
    toastBox.textContent = message;
    toastBox.classList.remove("hidden");
    window.clearTimeout(toast.timer);
    toast.timer = window.setTimeout(() => toastBox.classList.add("hidden"), 3200);
  }

  async function api(path, options = {}) {
    const headers = new Headers(options.headers || {});
    if (options.body) headers.set("Content-Type", "application/json");
    if (state.session?.token) headers.set("Authorization", `Bearer ${state.session.token}`);
    const response = await fetch(`${API}${path}`, { ...options, headers, cache: "no-store" });
    const body = response.status === 204 ? null : await response.json().catch(() => null);
    if (response.status === 401 && state.session) {
      state.session = null;
      sessionStorage.removeItem(SESSION_KEY);
      state.trips = [];
      state.invites = [];
      state.selectedId = null;
      paint();
      throw new Error("Your sign-in expired. Please sign in again.");
    }
    if (!response.ok) {
      const detail = body?.detail;
      const message = typeof detail === "string" ? detail : detail?.message || `Request failed (${response.status})`;
      const error = new Error(message);
      error.status = response.status;
      error.body = body;
      throw error;
    }
    return body;
  }

  function loadGoogleScript() {
    if (window.google?.accounts?.id) return Promise.resolve();
    return new Promise((resolve, reject) => {
      let script = document.querySelector("script[data-google-identity]");
      if (!script) {
        script = document.createElement("script");
        script.src = "https://accounts.google.com/gsi/client";
        script.async = true;
        script.defer = true;
        script.dataset.googleIdentity = "true";
        document.head.append(script);
      }
      script.addEventListener("load", resolve, { once: true });
      script.addEventListener("error", () => reject(new Error("Google sign-in could not load.")), { once: true });
    });
  }

  function paintAuth() {
    root.innerHTML = `
      <div class="shell">
        <header class="topbar"><a class="brand" href="/tripper/"><img src="/tripper/icon.svg" alt=""><span>Trip Planner</span></a></header>
        <main class="auth-grid">
          <section class="hero">
            <div class="eyebrow">A little planning. A lot of adventure.</div>
            <h1>Plan a trip together.</h1>
            <p>Keep the itinerary, places, and travel details in one shared space. Invite the people going with you and make the plan as you go.</p>
            <div class="hero-art" aria-hidden="true"><span class="bubble">✈️</span><span class="bubble">🗺️</span><span class="bubble">🍦</span><span class="bubble">🏕️</span></div>
          </section>
          <section class="card login-card">
            <div class="eyebrow">Your trip space</div>
            <h2>${state.authMode === "register" ? "Create your account" : "Sign in to continue"}</h2>
            <p>${state.authMode === "register" ? "Create a local Tripper account with an account name and password. Afterward, link the same Google account you use in the phone app." : "Use your Tripper account name and password, or continue with a verified Google account."}</p>
            <div class="tabs auth-tabs">
              <button class="tab ${state.authMode === "login" ? "active" : ""}" type="button" data-auth-mode="login">Log in</button>
              <button class="tab ${state.authMode === "register" ? "active" : ""}" type="button" data-auth-mode="register">Create account</button>
            </div>
            <form id="auth-form" class="auth-form">
              <label class="field">Account name<input name="accountName" autocomplete="username" minlength="3" maxlength="32" pattern="[A-Za-z0-9][A-Za-z0-9_.-]{2,31}" required></label>
              <label class="field">Password<input name="password" type="password" autocomplete="${state.authMode === "register" ? "new-password" : "current-password"}" minlength="8" maxlength="128" required><span class="hint">Use at least 8 characters.</span></label>
              <button class="btn" type="submit">${state.authMode === "register" ? "Create account" : "Log in"}</button>
            </form>
            <div class="auth-divider"><span>or</span></div>
            <div id="google-button" class="gsi-wrap"></div>
            <div id="auth-status" class="status" role="status">${escapeHtml(state.error)}</div>
            <div class="privacy"><span>🔒</span><span>Sharing requires a Google account. Invite a Gmail address and choose whether they can view or edit.</span></div>
            <a class="btn soft download-build" href="/tripper/download/latest">↓ Download latest Android build</a>
          </section>
        </main>
        <footer class="footer">Trip Planner · Plan together, wherever you go</footer>
      </div>`;
    const button = document.getElementById("google-button");
    if (!state.config?.googleClientId) return;
    loadGoogleScript().then(() => {
      if (!document.getElementById("google-button") || !window.google?.accounts?.id) return;
      window.google.accounts.id.initialize({
        client_id: state.config.googleClientId,
        callback: handleGoogleCredential,
        auto_select: false,
        cancel_on_tap_outside: true
      });
      window.google.accounts.id.renderButton(button, {
        type: "standard", theme: "outline", size: "large", shape: "pill",
        text: "continue_with", width: 290, logo_alignment: "left"
      });
    }).catch(error => {
      const status = document.getElementById("auth-status");
      if (status) status.textContent = error.message;
    });
  }

  async function handleGoogleCredential(response) {
    state.error = "";
    const status = document.getElementById("auth-status");
    if (status) status.textContent = "Signing you in…";
    try {
      const session = await api("/session", {
        method: "POST",
        body: JSON.stringify({ id_token: response.credential })
      });
      await finishSignIn(session);
    } catch (error) {
      state.error = error.message;
      paint();
    }
  }

  async function handleGoogleLinkCredential(response) {
    state.googleLinkStatus = "Verifying and linking your Google account…";
    paint();
    try {
      const session = await api("/accounts/link-google", {
        method: "POST",
        body: JSON.stringify({ id_token: response.credential })
      });
      state.session = session;
      state.googleLinkStatus = "";
      sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
      await loadPrivateData();
      toast("Google account linked to this Tripper account");
      paint();
    } catch (error) {
      state.googleLinkStatus = error.message;
      paint();
    }
  }

  async function submitLocalAccount(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const status = document.getElementById("auth-status");
    if (status) status.textContent = state.authMode === "register" ? "Creating your account…" : "Signing in…";
    try {
      const endpoint = state.authMode === "register" ? "/accounts/register" : "/accounts/login";
      const session = await api(endpoint, {
        method: "POST",
        body: JSON.stringify({ account_name: String(form.get("accountName") || "").trim(), password: String(form.get("password") || "") })
      });
      await finishSignIn(session);
    } catch (error) {
      state.error = error.message;
      paint();
    }
  }

  async function finishSignIn(session) {
    state.session = session;
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
    state.view = "trips";
    await loadPrivateData();
    await acceptRequestedJoin();
    openRequestedTrip();
    paint();
  }

  async function acceptRequestedJoin() {
    const params = new URLSearchParams(window.location.search);
    const token = params.get("join");
    if (!token || !state.session?.token) return;
    const joined = await api(`/join-links/${encodeURIComponent(token)}/accept`, { method: "POST" });
    await loadPrivateData();
    state.selectedId = joined.id;
    const trip = state.trips.find(item => item.id === joined.id);
    state.draft = trip ? parseSnapshot(trip) : null;
    state.editTitle = trip?.title || joined.title;
    params.delete("join");
    const query = params.toString();
    history.replaceState(null, "", `${window.location.pathname}${query ? `?${query}` : ""}`);
    toast("You joined the trip and can edit it now.");
  }

  function openRequestedTrip() {
    const requestedId = new URLSearchParams(window.location.search).get("trip");
    if (!requestedId) return;
    const trip = state.trips.find(item => item.id === requestedId);
    if (trip) {
      state.selectedId = trip.id;
      state.draft = parseSnapshot(trip);
      state.editTitle = trip.title;
      return;
    }
    if (state.invites.some(invite => invite.tripId === requestedId)) {
      state.view = "invites";
      return;
    }
    state.error = "This is a private trip link. Ask the organizer to invite your account, then sign in and open the link again.";
  }

  async function loadPrivateData() {
    if (!state.session?.token) return;
    const [tripData, inviteData] = await Promise.all([api("/trips"), api("/invites")]);
    state.trips = tripData.trips || [];
    state.invites = inviteData.invites || [];
    if (state.selectedId && !state.trips.some(trip => trip.id === state.selectedId)) {
      state.selectedId = null;
      state.draft = null;
    }
  }

  function parseSnapshot(trip) {
    try {
      const snapshot = JSON.parse(trip.snapshot);
      if (snapshot?.exportType === "tripplanner-shared-trip" && snapshot.trip && Array.isArray(snapshot.objects)) return snapshot;
    } catch { /* Replace invalid or unsupported snapshots with a safe editable shell. */ }
    return {
      formatVersion: 1,
      exportType: "tripplanner-shared-trip",
      trip: { title: trip.title, destination: "", startDate: "", endDate: "", isArchived: false },
      objects: []
    };
  }

  function dateRange(snapshot) {
    const start = snapshot.trip?.startDate || "";
    const end = snapshot.trip?.endDate || "";
    if (!start && !end) return "Dates not set";
    if (start && end) return `${start} – ${end}`;
    return start || end;
  }

  function memberStack(members = []) {
    const faces = members.slice(0, 5).map(member => `<span class="member-chip" title="${escapeHtml(member.display_name || member.email)}">${escapeHtml(initials(member.display_name || member.email))}</span>`).join("");
    return `<div class="member-stack">${faces}<span class="member-count">${members.length} ${members.length === 1 ? "traveler" : "travelers"}</span></div>`;
  }

  function paintHeader() {
    const name = state.session?.displayName || state.session?.email || "Traveler";
    return `<header class="topbar">
      <a class="brand" href="/tripper/"><img src="/tripper/icon.svg" alt=""><span>Trip Planner</span></a>
      <a class="btn soft small download-build" href="/tripper/download/latest">↓ Download app</a>
      <div class="account"><span class="avatar">${escapeHtml(initials(name))}</span><span class="account-name">${escapeHtml(name)}</span></div>
      <button class="btn ghost small" data-action="signout">Sign out</button>
    </header>`;
  }

  function paintGoogleLinkPanel() {
    if (state.session?.googleLinked) {
      return `<section class="card account-link-card connected"><div class="eyebrow">Phone app connection</div><strong>Google account linked</strong><p>Trip Planner on your phone and this Tripper account use the same Google identity.</p><span class="item-meta">${escapeHtml(state.session.email || "")}</span></section>`;
    }
    return `<section class="card account-link-card"><div class="eyebrow">Connect your phone app</div><h2>Link your Google account</h2><p>Use the same Google account you linked in Trip Planner on your phone. Your phone and Tripper will then use one trip account.</p>
      <div id="google-link-button" class="gsi-wrap"></div>
      <div id="google-link-status" class="status" role="status">${escapeHtml(state.googleLinkStatus || (state.config?.googleClientId ? "" : "Google linking is not configured on this server."))}</div>
    </section>`;
  }

  function renderGoogleLinkButton() {
    const button = document.getElementById("google-link-button");
    if (!button || !state.config?.googleClientId || !window.google?.accounts?.id) return;
    window.google.accounts.id.initialize({
      client_id: state.config.googleClientId,
      callback: handleGoogleLinkCredential,
      auto_select: false,
      cancel_on_tap_outside: true
    });
    window.google.accounts.id.renderButton(button, {
      type: "standard", theme: "outline", size: "large", shape: "pill",
      text: "continue_with", width: 290, logo_alignment: "left"
    });
  }

  function paintTripList() {
    const colors = ["#087f73", "#ff8a3d", "#6c63ff", "#e36d3c", "#4f7cac"];
    const tripCards = state.trips.map((trip, index) => {
      const snapshot = parseSnapshot(trip);
      const destination = snapshot.trip.destination || "Destination to be decided";
      return `<article class="card trip-card" role="button" tabindex="0" data-action="open-trip" data-id="${escapeHtml(trip.id)}" style="--trip-accent:${colors[index % colors.length]}">
        <span class="pill">${trip.role === "owner" ? "✦ Organizer" : trip.role === "viewer" ? "Read only" : "Can edit"}</span>
        <h3>${escapeHtml(trip.title)}</h3><div class="destination">${escapeHtml(destination)}</div>
        <div class="item-meta" style="margin-top:8px">${escapeHtml(dateRange(snapshot))} · ${(snapshot.objects || []).length} plan items</div>
        ${memberStack(trip.members || [])}
      </article>`;
    }).join("");
    const inviteCards = state.invites.map(invite => `<article class="card invite-card">
      <div><span class="pill">Trip invitation · ${invite.role === "viewer" ? "Read only" : "Read and write"}</span><h3>${escapeHtml(invite.title)}</h3><div class="item-meta">From ${escapeHtml(invite.ownerName)} · ${escapeHtml(invite.ownerEmail)}</div></div>
      <button class="btn orange" data-action="accept-invite" data-id="${escapeHtml(invite.id)}">Join trip</button>
    </article>`).join("");
    return `${paintHeader()}
      ${paintGoogleLinkPanel()}
      <div class="toolbar"><h1>Your adventures</h1><div class="tabs">
        <button class="tab ${state.view === "trips" ? "active" : ""}" data-action="view-trips">My trips (${state.trips.length})</button>
        <button class="tab ${state.view === "invites" ? "active" : ""}" data-action="view-invites">Invitations (${state.invites.length})</button>
      </div></div>
      <div id="page-status" class="status">${escapeHtml(state.error)}</div>
      ${state.view === "invites" ? `
        <div class="section-title"><h2>Invitations for you</h2></div>
        ${inviteCards || `<div class="empty"><div class="emoji">📬</div><p>No trip invitations right now.</p></div>`}
      ` : `
        <div class="section-title"><h2>Your shared trips</h2><span class="hint">Only invited travelers can see these.</span>${state.session?.googleLinked ? `<button class="btn orange small" data-action="new-trip">＋ New trip</button>` : ""}</div>
        ${state.createForm && state.session?.googleLinked ? paintCreateForm() : ""}
        <div class="trip-grid">${tripCards}</div>
        ${!state.trips.length && !state.createForm && state.session?.googleLinked ? `<div class="empty"><div class="emoji">🧳</div><h2>Your first adventure starts here</h2><p>Create a trip or accept an invitation to get planning.</p><button class="btn" data-action="new-trip">Create a trip</button></div>` : ""}
        ${!state.session?.googleLinked ? `<div class="empty"><div class="emoji">🔐</div><h2>Connect Google to share trips</h2><p>Link your Google account above to create trips, accept invitations, and collaborate.</p></div>` : ""}
      `}
      <footer class="footer">Shared trips are visible only to their members.</footer>`;
  }

  function paintCreateForm() {
    return `<section class="card" style="margin-bottom:16px">
      <div class="section-title" style="margin-top:0"><h2>Start a trip</h2></div>
      <form id="create-trip-form" class="field-grid">
        <label class="field">Trip name<input name="title" maxlength="160" placeholder="Summer in Rome" required></label>
        <label class="field">Destination<input name="destination" maxlength="160" placeholder="Rome, Italy" required></label>
        <label class="field">Start date<input name="startDate" type="date"></label>
        <label class="field">End date<input name="endDate" type="date"></label>
        <div class="field full save-row"><button type="button" class="btn ghost" data-action="cancel-create">Cancel</button><button class="btn" type="submit">Create trip</button></div>
      </form>
    </section>`;
  }

  function itemTypeLabel(type) {
    return ({ HOTEL: "Stay", FOOD_PLACE: "Food", TRANSPORTATION: "Travel", SHOP: "Shop", PAID_ATTRACTION: "Ticketed activity", FREE_ATTRACTION: "Activity", FAMILY_MEMBER: "Traveler" })[type] || type.replaceAll("_", " ").toLowerCase();
  }

  function itemFields(item) {
    const attrs = item.attributes || {};
    const location = attrs.ADDRESS || attrs.DEPARTURE_LOCATION || attrs.ARRIVAL_LOCATION || "";
    const when = attrs.PLANNED_VISIT_DATE_TIME || attrs.CHECK_IN || attrs.DEPARTURE_DATE_TIME || "";
    const note = attrs.NOTES || attrs.DESCRIPTION || "";
    return { location, when, note };
  }

  function paintItem(item, index) {
    const values = itemFields(item);
    const canEdit = selectedTrip()?.role !== "viewer";
    if (canEdit && state.editItemId === item.id) {
      return `<form class="card item-edit-form" data-item-id="${escapeHtml(item.id)}">
        <div class="field-grid">
          <label class="field">Item name<input name="name" maxlength="160" required value="${escapeHtml(item.name)}"></label>
          <label class="field">Date or time<input name="when" type="datetime-local" value="${escapeHtml(values.when)}"></label>
          <label class="field full">Location<input name="location" value="${escapeHtml(values.location)}"></label>
          <label class="field full">Notes<textarea name="note">${escapeHtml(values.note)}</textarea></label>
        </div>
        <div class="save-row"><button type="button" class="btn ghost small" data-action="cancel-item-edit">Cancel</button><button type="submit" class="btn small">Save item</button></div>
      </form>`;
    }
    return `<article class="item-row">
      <span class="item-icon">${({ HOTEL: "🛏️", FOOD_PLACE: "🍽️", TRANSPORTATION: "🚆", SHOP: "🛍️", PAID_ATTRACTION: "🎟️", FREE_ATTRACTION: "📍" })[item.type] || "📌"}</span>
      <div><h3>${index + 1}. ${escapeHtml(item.name)}</h3><div class="pill">${escapeHtml(itemTypeLabel(item.type))}</div>
        <div class="item-meta">${escapeHtml([values.when, values.location, values.note].filter(Boolean).join(" · "))}</div>
      </div>
      ${canEdit ? `<div><button class="btn ghost small" data-action="edit-item" data-id="${escapeHtml(item.id)}" aria-label="Edit ${escapeHtml(item.name)}">Edit</button>
      <button class="btn danger small" data-action="remove-item" data-id="${escapeHtml(item.id)}" aria-label="Remove ${escapeHtml(item.name)}">×</button></div>
      ` : ""}
    </article>`;
  }

  function paintTeam(trip) {
    const owner = trip.role === "owner";
    const members = (trip.members || []).map(member => `<div class="member-row">
      <span class="avatar">${escapeHtml(initials(member.display_name || member.email))}</span>
      <div class="member-info"><strong>${escapeHtml(member.display_name || member.email)}</strong><small>${escapeHtml(member.email)} · ${{ owner: "Organizer", editor: "Can edit", viewer: "Read only" }[member.role] || "Member"}</small></div>
      ${owner && member.role !== "owner" ? `<button class="btn danger small" data-action="remove-member" data-id="${escapeHtml(member.uid)}" aria-label="Remove ${escapeHtml(member.email)}">Remove</button>` : ""}
    </div>`).join("");
    const pending = (trip.pendingInvites || []).map(invite => `<div class="invite-row"><span>${escapeHtml(invite.email)} · ${invite.role === "viewer" ? "Read only" : "Read and write"}</span><button class="btn ghost small" data-action="revoke-invite" data-id="${escapeHtml(invite.id)}">Cancel invite</button></div>`).join("");
    return `<section class="card">
      <div class="section-title" style="margin-top:0"><h2>Travelers</h2><span class="hint">${(trip.members || []).length} of 20</span></div>
      <div class="members">${members}</div>
      <div class="share-actions">
        <button class="btn soft small" data-action="copy-trip-link">Copy private link</button>
        <button class="btn ghost small" data-action="share-trip-link">Share link…</button>
        ${owner ? `<button class="btn small" data-action="create-join-link">Create join link</button><button class="btn danger small" data-action="revoke-join-link">Revoke join link</button>` : ""}
      </div>
      <div class="item-meta">Invited travelers must sign in with the invited Google account before they can join. Email invitations are sent when email delivery is configured; otherwise they appear in their Tripper invitations.</div>
      ${owner ? `<form id="invite-form" class="invite-form"><input type="email" name="email" placeholder="theirname@gmail.com" required aria-label="Gmail address"><select name="role" aria-label="Access level"><option value="viewer">Read only</option><option value="editor">Read and write</option></select><button class="btn small" type="submit">Invite</button></form>
        <div class="eyebrow">Waiting for them</div>${pending || `<div class="item-meta" style="margin-top:8px">No pending invitations.</div>`}` : `<div class="privacy"><span>✦</span><span>The organizer can invite or remove travelers.</span></div>`}
    </section>`;
  }

  function paintTripDetail(trip) {
    if (!state.draft) {
      state.draft = parseSnapshot(trip);
      state.editTitle = trip.title;
    }
    const snapshot = state.draft;
    const items = (snapshot.objects || []).slice().sort((a, b) => (a.priorityOrder || 0) - (b.priorityOrder || 0));
    return `${paintHeader()}
      <button class="back" data-action="back-trips">← All trips</button>
      <div class="toolbar"><h1>${escapeHtml(state.editTitle || trip.title)}</h1><span class="pill">${trip.role === "owner" ? "Organizer" : trip.role === "viewer" ? "Read only" : "Can edit"}</span></div>
      <div id="page-status" class="status">${escapeHtml(state.error)}</div>
      <div class="detail-grid">
        <div>
          <section class="card">
            <div class="section-title" style="margin-top:0"><h2>Trip details</h2><span class="hint">Revision ${trip.revision}</span></div>
            <form id="trip-details-form">
              <div class="field-grid">
                <label class="field full">Trip name<input name="title" maxlength="160" required value="${escapeHtml(state.editTitle)}" ${trip.role === "viewer" ? "disabled" : ""}></label>
                <label class="field full">Destination<input name="destination" maxlength="160" required value="${escapeHtml(snapshot.trip.destination || "")}" ${trip.role === "viewer" ? "disabled" : ""}></label>
                <label class="field">Start date<input name="startDate" type="date" value="${escapeHtml(snapshot.trip.startDate || "")}" ${trip.role === "viewer" ? "disabled" : ""}></label>
                <label class="field">End date<input name="endDate" type="date" value="${escapeHtml(snapshot.trip.endDate || "")}" ${trip.role === "viewer" ? "disabled" : ""}></label>
              </div>
              ${trip.role !== "viewer" ? `<div class="save-row"><button class="btn" type="submit" ${state.saving ? "disabled" : ""}>${state.saving ? "Saving…" : "Save trip"}</button></div>` : ""}
            </form>
          </section>

          <div class="section-title"><h2>Plan items</h2><span class="hint">${items.length} on this trip</span></div>
          <div class="itinerary">${items.length ? items.map(paintItem).join("") : `<div class="empty"><div class="emoji">🗺️</div><p>Add a stay, a meal, a journey, or a place to visit.</p></div>`}</div>
          ${trip.role !== "viewer" ? paintAddItemForm() : ""}
        </div>
        ${paintTeam(trip)}
      </div>
      <footer class="footer">${trip.role === "viewer" ? "You have read-only access to this trip." : "Edits are shared with every traveler on this trip."}</footer>`;
  }

  function paintAddItemForm() {
    return `<form id="add-item-form" class="add-form">
      <div class="field full"><span class="eyebrow">Add to your plan</span></div>
      <label class="field">Kind<select name="type"><option value="FREE_ATTRACTION">Place to visit</option><option value="PAID_ATTRACTION">Ticketed activity</option><option value="HOTEL">Stay</option><option value="FOOD_PLACE">Food</option><option value="TRANSPORTATION">Journey</option><option value="SHOP">Shop</option></select></label>
      <label class="field">Name<input name="name" maxlength="160" placeholder="City museum" required></label>
      <label class="field">Date or time<input name="when" type="datetime-local"></label>
      <label class="field">Location<input name="location" placeholder="Address or area"></label>
      <label class="field full">Notes<textarea name="note" placeholder="Things to remember"></textarea></label>
      <div class="field full save-row"><button class="btn orange" type="submit">＋ Add plan item</button></div>
    </form>`;
  }

  function paint() {
    startup.classList.add("hidden");
    root.classList.remove("hidden");
    if (!state.session?.token) {
      paintAuth();
      bindEvents();
      return;
    }
    const trip = state.trips.find(item => item.id === state.selectedId);
    root.innerHTML = `<div class="shell">${trip ? paintTripDetail(trip) : paintTripList()}</div>`;
    bindEvents();
    if (!trip && !state.session.googleLinked && state.config?.googleClientId) {
      loadGoogleScript().then(renderGoogleLinkButton).catch(error => {
        state.googleLinkStatus = error.message;
        const status = document.getElementById("google-link-status");
        if (status) status.textContent = error.message;
      });
    }
  }

  function bindEvents() {
    root.querySelectorAll("[data-action]").forEach(element => {
      const action = element.dataset.action;
      const handler = event => handleAction(action, element.dataset.id, event);
      element.addEventListener("click", handler);
      if (action === "open-trip") {
        element.addEventListener("keydown", event => {
          if (event.key === "Enter" || event.key === " ") { event.preventDefault(); handler(event); }
        });
      }
    });
    document.getElementById("create-trip-form")?.addEventListener("submit", createTrip);
    document.getElementById("auth-form")?.addEventListener("submit", submitLocalAccount);
    root.querySelectorAll("[data-auth-mode]").forEach(button => button.addEventListener("click", () => {
      state.authMode = button.dataset.authMode;
      state.error = "";
      paint();
    }));
    document.getElementById("trip-details-form")?.addEventListener("submit", saveTripDetails);
    document.getElementById("add-item-form")?.addEventListener("submit", addItem);
    document.getElementById("invite-form")?.addEventListener("submit", invitePerson);
    root.querySelectorAll(".item-edit-form").forEach(form => form.addEventListener("submit", saveItemEdit));
  }

  async function handleAction(action, id, event) {
    state.error = "";
    try {
      if (action === "signout") return await signOut();
      if (action === "view-trips") { state.view = "trips"; state.createForm = false; }
      if (action === "view-invites") { state.view = "invites"; state.createForm = false; }
      if (action === "new-trip") state.createForm = true;
      if (action === "cancel-create") state.createForm = false;
      if (action === "open-trip") {
        state.selectedId = id;
        state.draft = null;
        state.editItemId = null;
      }
      if (action === "copy-trip-link") {
        const trip = selectedTrip();
        if (!trip) throw new Error("Open a trip to copy its private link");
        await copyText(tripShareUrl(trip));
        toast("Private trip link copied. Only invited travelers can open it.");
      }
      if (action === "share-trip-link") {
        const trip = selectedTrip();
        if (!trip) throw new Error("Open a trip to share its private link");
        const url = tripShareUrl(trip);
        if (navigator.share) {
          try {
            await navigator.share({ title: `Join my trip: ${trip.title}`, text: "Sign in with the account invited to this trip.", url });
          } catch (error) {
            if (error.name !== "AbortError") throw error;
          }
        } else {
          await copyText(url);
          toast("Private trip link copied. Only invited travelers can open it.");
        }
      }
      if (action === "create-join-link") {
        const trip = selectedTrip();
        const result = await api(`/trips/${encodeURIComponent(trip.id)}/join-link`, { method: "POST" });
        const url = new URL(result.url, window.location.origin).toString();
        if (navigator.share) {
          try { await navigator.share({ title: `Join my trip: ${trip.title}`, text: "Sign in or create an account to join and edit this trip.", url }); }
          catch (error) { if (error.name !== "AbortError") throw error; }
        } else {
          await copyText(url);
          toast("Join link copied. It expires in 30 days.");
        }
      }
      if (action === "revoke-join-link") {
        const trip = selectedTrip();
        await api(`/trips/${encodeURIComponent(trip.id)}/join-link`, { method: "DELETE" });
        toast("The trip join link was revoked.");
      }
      if (action === "back-trips") {
        state.selectedId = null;
        state.draft = null;
        state.editItemId = null;
        state.view = "trips";
      }
      if (action === "accept-invite") {
        const invite = state.invites.find(item => item.id === id);
        await api(`/invites/${encodeURIComponent(id)}/accept`, { method: "POST" });
        await loadPrivateData();
        const joined = state.trips.find(item => item.id === invite?.tripId);
        if (joined) {
          state.selectedId = joined.id;
          state.draft = parseSnapshot(joined);
          state.editTitle = joined.title;
        }
        toast("You joined the trip.");
      }
      if (action === "edit-item") state.editItemId = id;
      if (action === "cancel-item-edit") state.editItemId = null;
      if (action === "remove-item") {
        if (window.confirm("Remove this item from the trip?")) {
          state.draft.objects = state.draft.objects.filter(item => item.id !== id);
          await saveCurrentTrip();
        }
      }
      if (action === "remove-member") {
        if (window.confirm("Remove this traveler from the trip?")) {
          const trip = selectedTrip();
          await api(`/trips/${encodeURIComponent(trip.id)}/members/${encodeURIComponent(id)}`, { method: "DELETE" });
          await refreshSelectedTrip(trip.id);
          toast("Traveler removed.");
        }
      }
      if (action === "revoke-invite") {
        const trip = selectedTrip();
        await api(`/trips/${encodeURIComponent(trip.id)}/invites/${encodeURIComponent(id)}`, { method: "DELETE" });
        await refreshSelectedTrip(trip.id);
        toast("Invitation cancelled.");
      }
    } catch (error) {
      setError(error.message);
    }
    paint();
  }

  async function createTrip(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const title = String(form.get("title") || "").trim();
    const destination = String(form.get("destination") || "").trim();
    const snapshot = {
      formatVersion: 1,
      exportType: "tripplanner-shared-trip",
      trip: { title, destination, startDate: form.get("startDate") || "", endDate: form.get("endDate") || "", isArchived: false },
      objects: []
    };
    try {
      const created = await api("/trips", { method: "POST", body: JSON.stringify({ title, snapshot: JSON.stringify(snapshot) }) });
      state.trips.unshift(created);
      state.createForm = false;
      state.selectedId = created.id;
      state.draft = snapshot;
      state.editTitle = title;
      paint();
      toast("Trip created.");
    } catch (error) { setError(error.message); paint(); }
  }

  async function saveTripDetails(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    state.editTitle = String(form.get("title") || "").trim();
    state.draft.trip = {
      ...state.draft.trip,
      title: state.editTitle,
      destination: String(form.get("destination") || "").trim(),
      startDate: form.get("startDate") || "",
      endDate: form.get("endDate") || ""
    };
    await saveCurrentTrip();
  }

  function addObjectAttributes(type, values) {
    const attrs = {};
    const put = (key, value) => { if (value) attrs[key] = String(value); };
    if (type === "HOTEL") {
      put("ADDRESS", values.location); put("CHECK_IN", values.when); put("NOTES", values.note);
    } else if (type === "FOOD_PLACE") {
      put("ADDRESS", values.location); put("PLANNED_VISIT_DATE_TIME", values.when); put("NOTES", values.note);
    } else if (type === "TRANSPORTATION") {
      put("DEPARTURE_LOCATION", values.location); put("DEPARTURE_DATE_TIME", values.when); put("NOTES", values.note);
    } else if (type === "SHOP") {
      put("ADDRESS", values.location); put("PLANNED_VISIT_DATE_TIME", values.when); put("NOTES", values.note);
    } else {
      put("ADDRESS", values.location); put("PLANNED_VISIT_DATE_TIME", values.when);
      put(type === "PAID_ATTRACTION" ? "DESCRIPTION" : "DESCRIPTION", values.note);
    }
    return attrs;
  }

  async function addItem(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const type = String(form.get("type"));
    const item = {
      id: crypto.randomUUID(),
      type,
      name: String(form.get("name") || "").trim(),
      priorityOrder: (state.draft.objects || []).reduce((max, current) => Math.max(max, current.priorityOrder || 0), 0) + 1,
      attributes: addObjectAttributes(type, { location: form.get("location"), when: form.get("when"), note: form.get("note") }),
      relatedObjectIds: []
    };
    state.draft.objects.push(item);
    await saveCurrentTrip();
  }

  async function saveItemEdit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const id = event.currentTarget.dataset.itemId;
    const item = state.draft.objects.find(current => current.id === id);
    if (!item) return;
    item.name = String(form.get("name") || "").trim();
    const attrs = item.attributes || (item.attributes = {});
    const values = { location: String(form.get("location") || ""), when: String(form.get("when") || ""), note: String(form.get("note") || "") };
    const common = addObjectAttributes(item.type, values);
    const replaceKeys = new Set(["ADDRESS", "CHECK_IN", "PLANNED_VISIT_DATE_TIME", "DEPARTURE_DATE_TIME", "DEPARTURE_LOCATION", "NOTES", "DESCRIPTION"]);
    for (const key of replaceKeys) delete attrs[key];
    Object.assign(attrs, common);
    state.editItemId = null;
    await saveCurrentTrip();
  }

  async function saveCurrentTrip() {
    const trip = selectedTrip();
    if (!trip) return;
    state.saving = true;
    paint();
    try {
      const snapshot = { ...state.draft, trip: { ...state.draft.trip, title: state.editTitle } };
      const updated = await api(`/trips/${encodeURIComponent(trip.id)}`, {
        method: "PUT",
        body: JSON.stringify({ title: state.editTitle, revision: trip.revision, snapshot: JSON.stringify(snapshot) })
      });
      state.trips = state.trips.map(item => item.id === updated.id ? updated : item);
      state.draft = parseSnapshot(updated);
      state.editTitle = updated.title;
      toast("Trip saved and shared.");
    } catch (error) {
      if (error.status === 409) {
        await refreshSelectedTrip(trip.id);
        setError("A newer version was saved by another traveler. The latest copy is loaded; review it and apply your edit again.");
      } else setError(error.message);
    } finally {
      state.saving = false;
      paint();
    }
  }

  async function invitePerson(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const trip = selectedTrip();
    try {
      const invite = await api(`/trips/${encodeURIComponent(trip.id)}/invites`, {
        method: "POST", body: JSON.stringify({ email: String(form.get("email") || "").trim(), role: String(form.get("role") || "viewer") })
      });
      await refreshSelectedTrip(trip.id);
      toast(invite.emailSent ? "Invitation email sent." : "Invitation saved. Email delivery is not configured; it will appear in Tripper after Google sign-in.");
    } catch (error) { setError(error.message); paint(); }
  }

  async function refreshSelectedTrip(id) {
    await loadPrivateData();
    const fresh = state.trips.find(item => item.id === id);
    if (fresh && state.selectedId === id) {
      state.draft = parseSnapshot(fresh);
      state.editTitle = fresh.title;
    }
  }

  function selectedTrip() { return state.trips.find(trip => trip.id === state.selectedId); }

  function setError(message) {
    state.error = message;
    const element = document.getElementById("page-status");
    if (element) element.textContent = message;
  }

  async function signOut() {
    try { await api("/session", { method: "DELETE" }); }
    catch { /* Always clear this browser session even if revocation is offline. */ }
    state.session = null;
    state.trips = [];
    state.invites = [];
    state.selectedId = null;
    state.draft = null;
    sessionStorage.removeItem(SESSION_KEY);
    if (window.google?.accounts?.id) window.google.accounts.id.disableAutoSelect();
    paint();
  }

  async function start() {
    try { state.config = await fetch("/tripper/config", { cache: "no-store" }).then(response => response.json()); }
    catch { state.config = { googleClientId: "" }; }
    if (state.session?.token) {
      try {
        state.session = { ...state.session, ...await api("/session") };
        sessionStorage.setItem(SESSION_KEY, JSON.stringify(state.session));
        await loadPrivateData();
        await acceptRequestedJoin();
      }
      catch (error) { state.error = error.message; }
      openRequestedTrip();
    }
    paint();
  }

  start();
})();
