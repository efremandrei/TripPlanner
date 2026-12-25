package com.tripplanner.app

import android.content.Intent
import com.tripplanner.app.util.isOnline
import androidx.compose.foundation.lazy.itemsIndexed
import com.tripplanner.app.data.collaboration.*
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tripplanner.app.data.TripRepository
import com.tripplanner.app.data.local.entity.TripEntity
import com.tripplanner.app.data.local.entity.PoolItemEntity
import com.tripplanner.app.model.*
import com.tripplanner.app.util.GoogleMapsIntents
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter


private data class HomeTrip(val local: TripEntity?, val remote: CloudTrip?, val row: SyncRecord?, val link: LocalTripCloudLink?) {
    val title = local?.title ?: remote?.title.orEmpty()
    val start = local?.startDate ?: remote?.startDate.orEmpty()
    val end = local?.endDate ?: remote?.endDate.orEmpty()
    val role = remote?.role ?: link?.role ?: "owner"
}

internal fun accessLabel(role: String) = when (role) {
    "owner" -> "Organizer"
    "editor" -> "Can edit"
    else -> "Read only"
}

@Composable
internal fun TripHome(sync: TripSyncModel, trips: List<TripEntity>, manage: () -> Unit, create: () -> Unit,
                      open: (Long) -> Unit, share: (Long) -> Unit, inbox: () -> Unit) {
    val rows by sync.rows.collectAsState()
    val archived by remember(sync) { sync.engine.app.database.tripDao().observeArchivedTripsForAccount(sync.engine.id) }.collectAsState(emptyList())
    val links = rows.associate { it.localId to sync.engine.store.decode(it.link) }
    val linked = links.values.mapNotNull { it?.remoteId }.toSet()
    val catalog = sync.catalog.associateBy { it.id }
    var filter by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now().toString()
    val cards = ((trips + archived).map { trip ->
        val link = links[trip.id]
        HomeTrip(trip, catalog[link?.remoteId], rows.find { it.localId == trip.id }, link)
    } + sync.catalog.filter { it.id !in linked }.map { HomeTrip(null, it, null, null) })
        .filter { (it.local?.isArchived == true) == (filter == "Archived") &&
            (filter != "Mine" || it.role == "owner") && (filter != "Shared" || it.role != "owner" || (it.remote?.travelers ?: 0) > 1) &&
            (it.title.contains(query, true) || it.local?.destination?.contains(query, true) == true) }
        .sortedBy { if (it.end >= today && it.start.isNotBlank()) it.start else "9999" }
    val app = sync.engine.app
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SectionHeading("My trips", if (sync.lastCheck > 0) "Last synced " +
                    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(sync.lastCheck)) else "Your plans in one place") {
                    TextButton(onClick = sync::refresh, enabled = !sync.busy) { Text(if (sync.busy) "Syncing…" else "Refresh") }
                }
            }
            if (sync.invites.isNotEmpty()) item {
                FilledTonalButton(onClick = inbox, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Mail, null); Text("  Invitations (${sync.invites.size})  ·  View")
                }
            }
            if (sync.message.isNotBlank()) item { Text(sync.message) }
            item { SearchField(query, { query = it }, "Search trips") }
            item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Mine", "Shared", "Archived").forEach { name ->
                    FilterChip(filter == name, { filter = name }, { Text(name) })
                }
            } }
            if (sync.busy && cards.isEmpty()) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (!sync.busy && cards.isEmpty()) item { EmptyState("No trips here yet", "Create a trip or choose another filter.") }
            itemsIndexed(cards, key = { _, trip -> trip.local?.id?.toString() ?: "cloud-${trip.remote?.id}" }) { index, trip ->
                val featured = index == 0 && trip.end >= today && filter != "Archived"
                val id = trip.local?.id
                val remote = trip.remote
                val status = when {
                    remote != null && sync.downloading == remote.id -> "Downloading…"
                    id == null -> "Available online"
                    trip.link?.pendingConflict == true -> "Needs attention"
                    trip.row?.operation != null -> "Waiting to upload"
                    trip.link == null -> "On this phone"
                    sync.failed || !app.isOnline() -> "Offline copy"
                    remote == null -> if (sync.lastCheck > 0) "Check access" else "On device"
                    else -> "Synced"
                }
                Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = if (featured) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (featured) Text(if (trip.start <= today) "HAPPENING NOW" else "NEXT ADVENTURE", style = MaterialTheme.typography.labelMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Explore, null); Spacer(Modifier.width(10.dp))
                            Text(trip.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(readableDates(trip.start, trip.end))
                        Text(listOfNotNull(accessLabel(trip.role), remote?.let { "${it.travelers} traveler(s)" }, status).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (filter == "Archived" && id != null) {
                                Button(onClick = { scope.launch { app.database.tripDao().restoreTrip(id, System.currentTimeMillis()); filter = "All" } }) { Text("Restore") }
                            } else {
                                Button(enabled = id != null || sync.downloading == null, onClick = {
                                    if (id != null) open(id) else if (remote != null) sync.download(remote.id, open)
                                }) { Text(if (id != null) "Open trip" else if (trip.role == "owner") "Download & open" else "Retry download") }
                                if (trip.role == "owner" || trip.link?.pendingConflict == true) OutlinedButton(onClick = {
                                    if (id != null) share(id) else if (remote != null) sync.download(remote.id, share)
                                }) { Text(if (trip.link?.pendingConflict == true) "Resolve" else "Share") }
                            }
                        }
                    }
                }
            }
            item { OutlinedButton(onClick = manage, modifier = Modifier.fillMaxWidth()) { Text("Bulk download, import & manage") } }
        }
        Button(onClick = create, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 52.dp)) {
            Icon(Icons.Outlined.Add, null); Text(" Create trip")
        }
    }
}

@Composable
internal fun InvitationInbox(sync: TripSyncModel, open: (Long) -> Unit, settings: () -> Unit) {
    if (remember(sync) { sync.engine.token.get() == null }) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionHeading("Invitations")
            EmptyState("Connect Google first", "Use the address your organizer invited to see and accept shared trips.", Icons.Outlined.Mail)
            Button(onClick = settings, modifier = Modifier.fillMaxWidth()) { Text("Open account settings") }
        }
        return
    }
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionHeading("Invitations", "Join with the Google account that was invited.") {
            TextButton(onClick = sync::refresh) { Text("Refresh") }
        } }
        if (sync.message.isNotBlank()) item { Text(sync.message) }
        if (sync.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (!sync.busy && !sync.failed && sync.lastCheck > 0 && sync.invites.isEmpty()) item { EmptyState("You’re all caught up", "New trip invitations appear here.", Icons.Outlined.Mail) }
        items(sync.invites, key = { it.id }) { invite ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(invite.title, style = MaterialTheme.typography.titleLarge)
                    Text("From " + invite.ownerName.ifBlank { invite.ownerEmail })
                    Text(accessLabel(invite.role))
                    Button(onClick = { sync.download(invite.tripId, open, invite) }, enabled = sync.downloading == null) {
                        Text(if (sync.downloading == invite.tripId) "Downloading…" else "Accept & download")
                    }
                    TextButton(enabled = sync.downloading == null, onClick = { scope.launch {
                        runCatching { sync.api.decline(requireNotNull(sync.engine.token.get()), invite.id) }
                            .onSuccess { sync.invites = sync.invites - invite }
                            .onFailure { sync.message = "Couldn’t decline. Refresh or check the server version." }
                    } }) { Text("Decline") }
                }
            }
        }
    }
}

@Composable
internal fun TripOverview(items: List<TripObjectDraft>, editable: Boolean, edit: () -> Unit, add: () -> Unit,
                          travelers: () -> Unit, open: (Long) -> Unit, tab: (String) -> Unit) {
    var category by rememberSaveable { mutableStateOf<TripObjectType?>(null) }
    val next = orderedAgenda(items).firstOrNull { it.scheduledDateTime()?.isBefore(java.time.LocalDateTime.now()) == false }
    next?.let { item ->
        Card(onClick = { open(item.id) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(18.dp)) {
                Text("NEXT UP", style = MaterialTheme.typography.labelMedium)
                Text(item.name, style = MaterialTheme.typography.titleLarge)
                Text(item.scheduledDateTime()!!.format(DateTimeFormatter.ofPattern("EEE d MMM · HH:mm")))
            }
        }
    }
    if (editable) Button(onClick = add, modifier = Modifier.fillMaxWidth()) { Text("+ Add item") }
    SectionHeading("Explore your trip", "${items.size} saved items")
    TripObjectType.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { type ->
                Card(onClick = { category = if (category == type) null else type }, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(
                        containerColor = type.tint().copy(alpha = if (category == type) .30f else .13f))) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ItemSymbol(type)
                        Text(type.displayName, fontWeight = FontWeight.SemiBold)
                        Text("${items.count { it.type == type }} saved")
                    }
                }
            }
        }
        category?.takeIf { it in pair }?.let { type ->
            val filtered = items.filter { it.type == type }
            if (filtered.isEmpty()) Text("Nothing saved here yet.")
            filtered.forEach { item -> TextButton(onClick = { open(item.id) }) { Text(item.name) } }
        }
    }
    OutlinedButton(onClick = travelers, modifier = Modifier.fillMaxWidth()) { Text("Travelers and sharing") }
    if (editable) OutlinedButton(onClick = edit, modifier = Modifier.fillMaxWidth()) { Text("Edit trip and items") }
    TextButton(onClick = { tab("Bookings") }) { Text("View bookings and transportation") }
}

@Composable
internal fun TravelersScreen(sync: TripSyncModel, id: Long, trip: CloudTrip?, link: LocalTripCloudLink?,
                             status: String?, reload: () -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var email by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("viewer") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<Pair<String, suspend () -> Unit>?>(null) }
    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action(); reload(); sync.refresh() }
            catch (e: Exception) { note = e.message ?: "Please retry" }
            finally { busy = false }
        }
    }
    fun token() = requireNotNull(sync.engine.token.get()) { "Sign in with Google first" }
    fun invite(address: String, access: String) = perform {
        val updated = sync.engine.manager.invite(id, address, access)
        email = ""
        note = "Invitation saved in their inbox."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
            putExtra(Intent.EXTRA_SUBJECT, "Trip Planner · ${updated.title}")
            putExtra(Intent.EXTRA_TEXT, "Join ${updated.title} (${accessLabel(access)}). Sign in as $address and accept your invitation. https://pcapphantom.com/tripper/?trip=${updated.id}")
        }
        context.startActivity(Intent.createChooser(intent, "Share invitation"))
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading("Travelers", trip?.title) { TextButton(onClick = close) { Text("Done") } }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                status?.let { Text(it) }
                if (note.isNotEmpty()) Text(note)
                if (trip == null) OutlinedButton(onClick = reload) { Text("Retry") }
                if (link?.pendingConflict == true && trip != null) {
                    Text("Edits differ. Your phone started at #${link.revision.toString(16)}. Server version #${trip.serialNumber}.")
                    if (trip.role != "viewer") Button(onClick = {
                        confirmation = "Replace the server version with your edits?" to suspend {
                            TripCloudSyncManager.serialized { sync.engine.manager.keepLocalVersion(id, trip.revision) }; Unit
                        }
                    }) { Text("Keep mine") }
                    OutlinedButton(onClick = {
                        confirmation = "Discard your pending edits and use the latest server version?" to suspend {
                            TripCloudSyncManager.serialized { sync.engine.manager.useRemoteVersion(id) }; Unit
                        }
                    }) { Text("Use server version") }
                }
                if (trip?.role == "owner") {
                    OutlinedTextField(email, { email = it }, label = { Text("Invite by Gmail address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(role == "viewer", { role = "viewer" }, { Text("Read only") })
                        FilterChip(role == "editor", { role = "editor" }, { Text("Read and write") })
                    }
                    Button(onClick = { invite(email.trim(), role) }, enabled = !busy && email.isNotBlank()) { Text("Invite & share") }
                    Text("Only the invited Google account can accept the link.")
                    if (trip.pendingInvites.isNotEmpty()) SectionHeading("Waiting for a response")
                    trip.pendingInvites.forEach { pending ->
                        Text(pending.email + " · " + accessLabel(pending.role))
                        Row {
                            TextButton(onClick = { invite(pending.email, pending.role) }) { Text("Resend") }
                            TextButton(onClick = { perform { sync.api.revokeInvite(token(), trip.id, pending.id) } }) { Text("Cancel invitation") }
                        }
                    }
                }
                trip?.let { shared ->
                    SectionHeading("People with access", "Revision #${shared.serialNumber}")
                    shared.members.forEach { member ->
                        Text(member.displayName.ifBlank { member.email } + " · " + accessLabel(member.role))
                        if (shared.role == "owner" && member.role != "owner") {
                            val next = if (member.role == "viewer") "editor" else "viewer"
                            Row {
                                TextButton(onClick = {
                                    confirmation = "Change ${member.email} to ${accessLabel(next)}?" to suspend {
                                        sync.api.permission(token(), shared.id, member.uid, next); Unit
                                    }
                                }) { Text(if (next == "editor") "Allow editing" else "Make read only") }
                                TextButton(onClick = {
                                    confirmation = "Remove ${member.email} from this trip?" to suspend {
                                        sync.api.removeMember(token(), shared.id, member.uid)
                                    }
                                }) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        }
        confirmation?.let { (question, action) ->
            AlertDialog(onDismissRequest = { confirmation = null }, title = { Text(question) },
                confirmButton = { TextButton(onClick = { confirmation = null; perform(action) }) { Text("Confirm") } },
                dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } })
        }
    }
}
