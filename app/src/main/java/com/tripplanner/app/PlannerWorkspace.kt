package com.tripplanner.app

import android.content.Intent
import androidx.navigation.compose.*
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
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

@Composable
internal fun ActionIcon(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
}

internal fun TripObjectType.icon(): ImageVector = when (this) {
    TripObjectType.FAMILY_MEMBER -> Icons.Outlined.People
    TripObjectType.HOTEL -> Icons.Outlined.Hotel
    TripObjectType.FOOD_PLACE -> Icons.Outlined.Restaurant
    TripObjectType.TRANSPORTATION -> Icons.Outlined.DirectionsTransit
    TripObjectType.SHOP -> Icons.Outlined.ShoppingBag
    TripObjectType.PAID_ATTRACTION -> Icons.Outlined.ConfirmationNumber
    TripObjectType.FREE_ATTRACTION -> Icons.Outlined.Park
}

internal fun TripObjectType.tint(): Color = when (this) {
    TripObjectType.FAMILY_MEMBER -> Color(0xFF2DD4BF)
    TripObjectType.HOTEL -> Color(0xFFA78BFA)
    TripObjectType.FOOD_PLACE -> Color(0xFFFB7185)
    TripObjectType.TRANSPORTATION -> Color(0xFF38BDF8)
    TripObjectType.SHOP -> Color(0xFFE879F9)
    TripObjectType.PAID_ATTRACTION -> Color(0xFFFB923C)
    TripObjectType.FREE_ATTRACTION -> Color(0xFF34D399)
}

@Composable
internal fun ItemSymbol(type: TripObjectType) {
    Box(Modifier.size(40.dp).background(type.tint().copy(alpha = .85f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center) {
        Icon(type.icon(), null, tint = Color(0xFF14223A), modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun SectionHeading(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        action?.invoke()
    }
}

@Composable
internal fun EmptyState(title: String, subtitle: String, icon: ImageVector = Icons.Outlined.Luggage) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private enum class HubTab(val label: String, val icon: ImageVector) {
    Home("Trips", Icons.Outlined.Luggage), Library("Saved", Icons.Outlined.Bookmarks),
    Inbox("Inbox", Icons.Outlined.Mail), Account("Settings", Icons.Outlined.Settings)
}

@Composable
internal fun PlannerHub(
    trips: List<TripEntity>, header: @Composable () -> Unit,
    onPlan: () -> Unit, onTravel: () -> Unit, onOpenTrip: (Long) -> Unit, onEditTrip: (Long) -> Unit,
    onShareTrip: (Long) -> Unit,
    library: @Composable () -> Unit, account: @Composable ColumnScope.() -> Unit
) {
    val sync = LocalSync.current ?: return
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    fun go(tab: HubTab) {
        nav.navigate(tab.name) {
            popUpTo(HubTab.Home.name) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Scaffold(topBar = { Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp)) { header() } },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                HubTab.entries.forEach { tab ->
                    NavigationBarItem(selected = entry?.destination?.route == tab.name, onClick = { go(tab) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant),
                        icon = { BadgedBox(badge = {
                            if (tab == HubTab.Inbox && sync.invites.isNotEmpty()) Badge { Text(sync.invites.size.toString()) }
                        }) { Icon(tab.icon, null) } }, label = { Text(tab.label) })
                }
            }
        }) { padding ->
        NavHost(nav, HubTab.Home.name, Modifier.padding(padding)) {
            composable(HubTab.Home.name) {
                TripHome(sync, trips, onPlan, onTravel, onOpenTrip, onShareTrip) { go(HubTab.Inbox) }
            }
            composable(HubTab.Library.name) { library() }
            composable(HubTab.Inbox.name) { InvitationInbox(sync, onOpenTrip) { go(HubTab.Account) } }
            composable(HubTab.Account.name) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp), content = account)
            }
        }
    }
}

@Composable
internal fun TripEntry(
    trip: TripEntity,
    onClick: () -> Unit,
    isShared: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Card(onClick = onClick, shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Luggage, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(trip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text((if (isShared) "Shared trip  •  " else "") + readableDates(trip.startDate, trip.endDate), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            actions()
        }
    }
}

internal fun readableDates(start: String, end: String): String {
    fun pretty(value: String) = runCatching { LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrDefault(value)
    return if (start.isBlank() && end.isBlank()) "Dates not set" else pretty(start) + " - " + pretty(end)
}

@Composable
internal fun TripBrowser(trips: List<TripEntity>, archived: List<TripEntity>, header: @Composable () -> Unit,
    status: String?, onNew: () -> Unit, onImport: () -> Unit, onEdit: (Long) -> Unit,
    onExport: (Long) -> Unit, onArchive: (TripEntity) -> Unit,
    viewerIds: Set<Long> = emptySet(), sharedTripIds: Set<Long> = emptySet(), onShare: (Long) -> Unit = {}, onPullFromServer: () -> Unit = {}) {
    var showArchive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val source = if (showArchive) archived else trips
    val visible = source.filter { it.title.contains(query, true) || it.destination.contains(query, true) }
    Scaffold(topBar = header) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Button(onClick = onNew, modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(8.dp)) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("New Trip") } }
            item { Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(!showArchive, { showArchive = false }, { Text("Active (" + trips.size + ")") })
                Spacer(Modifier.width(8.dp))
                FilterChip(showArchive, { showArchive = true }, { Text("Archive (" + archived.size + ")") })
                Spacer(Modifier.weight(1f))
                ActionIcon("Import trip", Icons.Outlined.FileDownload, onClick = onImport)
            } }
            item {
                OutlinedButton(onClick = onPullFromServer, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pull saved trips from server")
                }
            }
            if (source.isNotEmpty()) item { SearchField(query, { query = it }, "Search trips") }
            status?.let { item { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) } }
            if (visible.isEmpty()) item { EmptyState(if (query.isBlank()) "No trips here yet" else "No matching trips",
                if (showArchive) "Archived trips will appear here." else "Create a trip or import a saved plan.") }
            items(visible, key = { it.id }) { trip ->
                TripEntry(trip, { if (trip.id !in viewerIds) onEdit(trip.id) }, isShared = trip.id in sharedTripIds) {
                    var menu by remember { mutableStateOf(false) }
                    if (!showArchive && trip.id !in viewerIds) {
                        TextButton(onClick = { onShare(trip.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.Share, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                    Box {
                        ActionIcon("More actions for " + trip.title, Icons.Outlined.MoreVert) { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Export trip") }, leadingIcon = { Icon(Icons.Outlined.FileUpload, null) },
                                onClick = { menu = false; onExport(trip.id) })
                            if (!showArchive && trip.id !in viewerIds) {
                                DropdownMenuItem(text = { Text("Share & invite") }, leadingIcon = { Icon(Icons.Outlined.GroupAdd, null) },
                                    onClick = { menu = false; onShare(trip.id) })
                            }
                            DropdownMenuItem(text = { Text(if (showArchive) "Restore trip" else "Archive trip") },
                                leadingIcon = { Icon(if (showArchive) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                                onClick = { menu = false; onArchive(trip) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchField(query: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text(placeholder) }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) ActionIcon("Clear search", Icons.Outlined.Close) { onChange("") } },
        shape = RoundedCornerShape(8.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceTabs(labels: List<String>, selected: String, onSelect: (String) -> Unit) {
    ScrollableTabRow(selectedTabIndex = labels.indexOf(selected).coerceAtLeast(0),
        edgePadding = 0.dp, containerColor = MaterialTheme.colorScheme.background) {
        labels.forEach { label -> Tab(selected == label, { onSelect(label) }, text = { Text(label, maxLines = 1) }) }
    }
}

@Composable
internal fun ItemTypePicker(selected: TripObjectType, onSelect: (TripObjectType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
            Icon(selected.icon(), null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(selected.displayName, Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, "Select item type")
        }
        DropdownMenu(expanded, { expanded = false }) {
            TripObjectType.entries.forEach { type ->
                DropdownMenuItem(text = { Text(type.displayName) }, leadingIcon = { Icon(type.icon(), null) },
                    onClick = { onSelect(type); expanded = false })
            }
        }
    }
}

@Composable
internal fun DateTimeInput(label: String, value: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val parsed = parseTripDateTime(value)
    val initial = parsed ?: java.time.LocalDateTime.now().withSecond(0).withNano(0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                android.app.DatePickerDialog(context, { _, year, month, date ->
                    val selectedDate = LocalDate.of(year, month + 1, date)
                    android.app.TimePickerDialog(context, { _, hour, minute ->
                        onChange(formatTripDateTime(selectedDate.atTime(hour, minute)))
                    }, initial.hour, initial.minute, true).show()
                }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
            }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (value.isBlank()) "Choose date & time" else value, maxLines = 2)
            }
            if (value.isNotBlank()) ActionIcon("Clear " + label, Icons.Outlined.Close) { onChange("") }
        }
    }
}

@Composable
internal fun TypeFilters(selected: TripObjectType?, onSelect: (TripObjectType?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected == null, { onSelect(null) }, { Text("All") })
        TripObjectType.entries.forEach { type ->
            FilterChip(selected == type, { onSelect(if (selected == type) null else type) },
                { Text(type.displayName) }, leadingIcon = { Icon(type.icon(), null, Modifier.size(18.dp)) })
        }
    }
}

@Composable
internal fun PoolPicker(trips: List<TripEntity>, selected: Long?, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Outlined.FolderOpen, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(trips.firstOrNull { it.id == selected }?.title ?: "General - all saved items", Modifier.weight(1f), maxLines = 2)
            Icon(Icons.Outlined.ExpandMore, "Choose item pool")
        }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text("General - all saved items") }, onClick = { onSelect(null); expanded = false })
            trips.forEach { trip -> DropdownMenuItem(text = { Text(trip.title) }, onClick = { onSelect(trip.id); expanded = false }) }
        }
    }
}

@Composable
internal fun GeneralLibrary(trips: List<TripEntity>, repository: TripRepository) {
    val context = LocalContext.current
    val database = (context.applicationContext as TripPlannerApplication).database
    var poolTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    var filter by rememberSaveable { mutableStateOf<TripObjectType?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var editor by remember { mutableStateOf<TripObjectDraft?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val account = LocalSync.current?.engine?.id.orEmpty()
    val allGeneral by database.poolItemDao().observeGeneralPoolItems(account).collectAsState(emptyList())
    val pool by remember(database, poolTripId) {
        poolTripId?.let { database.poolItemDao().observeTripPoolItems(it) }
            ?: database.poolItemDao().observeGeneralPoolItems(account)
    }.collectAsState(emptyList())
    BackHandler(editor != null) { if (!isSaving) showDiscard = true }
    if (editor != null) {
        Dialog(onDismissRequest = { if (!isSaving) showDiscard = true }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        LibraryEditor(editor!!, candidates = allGeneral, onCancel = { showDiscard = true }, onSave = { draft ->
            isSaving = true
            status = null
            scope.launch {
                runCatching { repository.saveGeneralItem(draft) }.onSuccess {
                    editor = null; status = draft.name + " saved to General"
                }.onFailure { status = it.message }
                isSaving = false
            }
        }, status = status, isSaving = isSaving)
        if (showDiscard) AlertDialog(onDismissRequest = { showDiscard = false },
            title = { Text("Discard item edits?") },
            confirmButton = { TextButton(onClick = { showDiscard = false; editor = null }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep editing") } })
        }
        }
        return
    }
    val visible = pool.filter { (filter == null || it.type == filter) && it.name.contains(query, true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionHeading("Saved items", pool.size.toString() + " items") }
        item { Button(onClick = {
                status = null; editor = TripObjectDraft(-1, TripObjectType.FREE_ATTRACTION, "", 0, emptyMap(), emptySet())
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("New item")
            } }
        item { PoolPicker(trips, poolTripId) { poolTripId = it } }
        item { SearchField(query, { query = it }, "Search saved items") }
        item { TypeFilters(filter) { filter = it } }
        status?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
        if (visible.isEmpty()) item { EmptyState("No items found", "Add an item or choose another pool.", Icons.Outlined.Bookmarks) }
        items(visible, key = { it.id }) { entry ->
            Row(Modifier.fillMaxWidth().clickable { scope.launch {
                    runCatching { repository.getPoolItemDraft(entry.id) }
                        .onSuccess { editor = it; status = null }.onFailure { status = it.message }
            } }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ItemSymbol(entry.type)
                Column(Modifier.weight(1f)) {
                    Text(entry.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(entry.type.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.ChevronRight, "Edit item", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun LibraryEditor(draft: TripObjectDraft, candidates: List<PoolItemEntity>, onCancel: () -> Unit,
    onSave: (TripObjectDraft) -> Unit, status: String?, isSaving: Boolean) {
    var name by remember(draft.id) { mutableStateOf(draft.name) }
    var type by remember(draft.id) { mutableStateOf(draft.type) }
    var priority by remember(draft.id) { mutableStateOf(draft.priorityOrder.takeIf { it > 0 }?.toString().orEmpty()) }
    var related by remember(draft.id) { mutableStateOf(draft.relatedObjectIds) }
    var linkedSearch by remember { mutableStateOf("") }
    val invalidPriority = priority.isNotBlank() && (priority.toIntOrNull() ?: 0) < 1
    val attributes = remember(draft.id) { mutableStateMapOf<TripObjectAttribute, String>().apply { putAll(draft.attributes) } }
    Scaffold(bottomBar = {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Button(onClick = { onSave(draft.copy(type = type, name = name,
                    priorityOrder = priority.toIntOrNull() ?: 0, relatedObjectIds = related,
                    attributes = type.attributes.associateWith { attributes[it].orEmpty().trim() }.filterValues { it.isNotBlank() })) },
                    enabled = name.isNotBlank() && !invalidPriority && !isSaving,
                    modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Outlined.Save, null); Spacer(Modifier.width(8.dp))
                    Text(if (isSaving) "Saving..." else "Save item")
                }
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionIcon("Back to saved items", Icons.AutoMirrored.Outlined.ArrowBack, !isSaving, onCancel)
                Text(if (draft.id > 0) "Edit item" else "New item", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            if (draft.id <= 0) ItemTypePicker(type) { type = it }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, enabled = !isSaving)
            AttributeSections(type, { attributes[it].orEmpty() }, { key, value -> attributes[key] = value }, includeNotes = true)
            ExpandableSection("Order") {
                OutlinedTextField(priority, { priority = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(),
                    label = { Text("Priority / order") }, placeholder = { Text("Automatic") }, isError = invalidPriority,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
            ExpandableSection("Linked items (" + related.size + ")") {
                SearchField(linkedSearch, { linkedSearch = it }, "Search linked items")
                candidates.filter { it.id != draft.id && it.name.contains(linkedSearch, true) }.forEach { candidate ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(candidate.id in related, { checked ->
                            related = if (checked) related + candidate.id else related - candidate.id
                        })
                        Text(candidate.name, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AttributeSections(type: TripObjectType, value: (TripObjectAttribute) -> String,
    onChange: (TripObjectAttribute, String) -> Unit, includeNotes: Boolean = false) {
    val advanced = setOf(TripObjectAttribute.LATITUDE, TripObjectAttribute.LONGITUDE,
        TripObjectAttribute.DEPARTURE_LATITUDE, TripObjectAttribute.DEPARTURE_LONGITUDE,
        TripObjectAttribute.ARRIVAL_LATITUDE, TripObjectAttribute.ARRIVAL_LONGITUDE,
        TripObjectAttribute.GOOGLE_PLACE_ID, TripObjectAttribute.GOOGLE_MAPS_URL,
        TripObjectAttribute.ICONIC_PICTURE, TripObjectAttribute.ROUTE_MAP, TripObjectAttribute.LOCATION_MAP_PICTURE)
    val contact = setOf(TripObjectAttribute.WEBSITE_URL, TripObjectAttribute.EMAIL_ADDRESS,
        TripObjectAttribute.PHONE_NUMBER, TripObjectAttribute.TICKET_URL, TripObjectAttribute.CHECK_IN_URL,
        TripObjectAttribute.SCHEDULE_URL, TripObjectAttribute.LIVE_STATUS_URL)
    val fields = type.attributes.filterNot { it == TripObjectAttribute.NOTES }
    val essential = setOf(TripObjectAttribute.ADDRESS, TripObjectAttribute.CHECK_IN, TripObjectAttribute.CHECK_OUT,
        TripObjectAttribute.PLANNED_VISIT_DATE_TIME, TripObjectAttribute.AGE, TripObjectAttribute.RELATION,
        TripObjectAttribute.TRANSPORTATION_MODE, TripObjectAttribute.DEPARTURE_LOCATION,
        TripObjectAttribute.DEPARTURE_DATE_TIME, TripObjectAttribute.ARRIVAL_LOCATION, TripObjectAttribute.ARRIVAL_DATE_TIME)
    fields.filter { it in essential }.forEach { field -> TripAttributeInput(field, value(field)) { onChange(field, it) } }
    val groups = listOf("More details" to fields.filterNot { it in essential || it in advanced || it in contact },
        "Contact & links" to fields.filter { it in contact }, "Photos & map details" to fields.filter { it in advanced })
    groups.filter { it.second.isNotEmpty() }.forEach { (title, entries) ->
        ExpandableSection(title) {
            entries.forEach { field -> TripAttributeInput(field, value(field)) { onChange(field, it) } }
        }
    }
    if (includeNotes) TripAttributeInput(TripObjectAttribute.NOTES, value(TripObjectAttribute.NOTES)) { onChange(TripObjectAttribute.NOTES, it) }
}

@Composable
internal fun ExpandableSection(title: String, initiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Collapse $title" else "Expand $title")
        }
        if (expanded) content()
        HorizontalDivider()
    }
}

@Composable
internal fun DayAgenda(items: List<TripObjectDraft>, start: String, end: String, onChange: ((List<TripObjectDraft>) -> Unit)? = null, onOpen: (TripObjectDraft) -> Unit) {
    var day by rememberSaveable { mutableStateOf("All") }
    val dates = agendaDates(start, end, items)
    val visible = orderedAgenda(items).filter {
        when (day) { "All" -> true; "Unscheduled" -> it.scheduledDateTime() == null
            else -> it.scheduledDateTime()?.toLocalDate()?.toString() == day }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Itinerary", visible.size.toString() + " stops")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(day == "All", { day = "All" }, { Text("All days") })
            dates.forEach { date -> FilterChip(day == date.toString(), { day = date.toString() },
                { Text(date.format(DateTimeFormatter.ofPattern("EEE d MMM"))) }) }
            FilterChip(day == "Unscheduled", { day = "Unscheduled" }, { Text("Unscheduled") })
        }
        if (visible.isEmpty()) EmptyState("No stops scheduled", "Your activities for this day will appear here.", Icons.Outlined.CalendarMonth)
        if (onChange != null) Text("Drag a handle to swap time slots within a day. Tap the calendar to move a stop.", style = MaterialTheme.typography.bodySmall)
        var previousDate: String? = null
        visible.forEach { entry ->
            val dateText = entry.scheduledDateTime()?.toLocalDate()?.format(DateTimeFormatter.ofPattern("EEEE, d MMM")) ?: "Unscheduled"
            if (day == "All" && previousDate != dateText) {
                Text(dateText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                previousDate = dateText
            }
            Row(Modifier.fillMaxWidth().clickable { onOpen(entry) }.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Text(entry.scheduledDateTime()?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "--:--",
                    Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge)
                ItemSymbol(entry.type)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.name, fontWeight = FontWeight.SemiBold)
                    Text(entry.attributes[TripObjectAttribute.ADDRESS] ?: entry.attributes[TripObjectAttribute.DEPARTURE_LOCATION] ?: entry.type.displayName,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    entry.attributes[TripObjectAttribute.NOTES]?.takeIf { it.isNotBlank() }?.let {
                        Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (onChange != null) key(entry.id) {
                    var expanded by remember { mutableStateOf(false) }
                    var offset by remember { mutableFloatStateOf(0f) }
                    val sameDay = visible.filter { it.scheduledDateTime()?.toLocalDate() == entry.scheduledDateTime()?.toLocalDate() }
                    Box {
                        ActionIcon("Move to another day", Icons.Outlined.DateRange) { expanded = true }
                        DropdownMenu(expanded, { expanded = false }) {
                            dates.forEach { date ->
                                DropdownMenuItem(text = { Text(date.toString()) }, onClick = {
                                    expanded = false
                                    val time = entry.scheduledDateTime()?.toLocalTime() ?: java.time.LocalTime.of(9, 0)
                                    onChange(items.map { if (it.id == entry.id) it.rescheduled(date.atTime(time)) else it })
                                })
                            }
                            if (dates.isEmpty()) DropdownMenuItem(text = { Text("Set trip dates first") }, onClick = { expanded = false })
                        }
                    }
                    if (sameDay.size > 1) Icon(Icons.Outlined.DragHandle, "Drag to swap time slots",
                        Modifier.size(44.dp).pointerInput(entry, sameDay, items.toList()) {
                            detectVerticalDragGestures(onDragStart = { offset = 0f }, onDragEnd = {
                                val index = sameDay.indexOf(entry)
                                val steps = (offset / 56.dp.toPx()).toInt()
                                val target = sameDay[(index + steps).coerceIn(sameDay.indices)]
                                if (target != entry) onChange(items.map {
                                    when (it.id) {
                                        entry.id -> it.rescheduled(target.scheduledDateTime()).copy(priorityOrder = target.priorityOrder)
                                        target.id -> it.rescheduled(entry.scheduledDateTime()).copy(priorityOrder = entry.priorityOrder)
                                        else -> it
                                    }
                                })
                                offset = 0f
                            }, onDragCancel = { offset = 0f }) { change, amount -> change.consume(); offset += amount }
                        }.padding(8.dp))
                } else Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
        }
    }
}

@Composable
internal fun EditableTripRow(item: TripObjectDraft, onEdit: () -> Unit, onUp: () -> Unit, onDown: () -> Unit,
    canUp: Boolean, canDown: Boolean, onRemove: () -> Unit) {
    var confirmRemoval by rememberSaveable(item.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemSymbol(item.type)
            Column(Modifier.weight(1f)) {
                Text("#" + item.priorityOrder + "  " + item.name, fontWeight = FontWeight.SemiBold)
                Text(item.type.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                ActionIcon("More actions for " + item.name, Icons.Outlined.MoreVert) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit item") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Move up") }, enabled = canUp, onClick = { menu = false; onUp() })
                    DropdownMenuItem(text = { Text("Move down") }, enabled = canDown, onClick = { menu = false; onDown() })
                    DropdownMenuItem(text = { Text("Remove from trip") }, onClick = { menu = false; confirmRemoval = true })
                }
            }
        }
        HorizontalDivider()
    }
    if (confirmRemoval) AlertDialog(onDismissRequest = { confirmRemoval = false },
        title = { Text("Remove from this trip?") }, text = { Text("Saved library items remain in the General pool.") },
        confirmButton = { TextButton(onClick = { confirmRemoval = false; onRemove() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemoval = false }) { Text("Cancel") } })
}

@Composable
internal fun ReadOnlyItem(item: TripObjectDraft, related: List<TripObjectDraft>, onBack: () -> Unit) {
    val context = LocalContext.current
    var actionError by remember { mutableStateOf<String?>(null) }
    fun open(intent: Intent) { runCatching { context.startActivity(intent) }.onFailure { actionError = "No app is available for this action." } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionIcon("Back to itinerary", Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack)
            ItemSymbol(item.type); Spacer(Modifier.width(12.dp))
            Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Row {
            ActionIcon("Open in Google Maps", Icons.Outlined.Map) {
                val intent = GoogleMapsIntents.openMapIntent(listOf(item))
                if (intent == null) actionError = "Add a Google Maps link, address, or coordinates first."
                else open(intent)
            }
            item.attributes[TripObjectAttribute.PHONE_NUMBER]?.let { number ->
                ActionIcon("Call", Icons.Outlined.Phone) { open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }
            }
            item.attributes[TripObjectAttribute.WEBSITE_URL]?.let { url ->
                ActionIcon("Open website", Icons.AutoMirrored.Outlined.OpenInNew) { open(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        }
        actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        item.attributes.filterValues { it.isNotBlank() }.forEach { (field, value) ->
            if (field != TripObjectAttribute.GOOGLE_PLACE_ID && field != TripObjectAttribute.ICONIC_PICTURE) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(field.displayName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
        ExpandableSection("Linked items (" + related.size + ")") { related.forEach { Text(it.name, style = MaterialTheme.typography.bodyMedium) } }
    }
}
