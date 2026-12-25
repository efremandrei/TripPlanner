package com.tripplanner.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.*
import com.tripplanner.app.data.auth.*
import com.tripplanner.app.data.backup.TripBackupRepository
import com.tripplanner.app.data.collaboration.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.TimeUnit

internal val LocalSync = staticCompositionLocalOf<TripSyncModel?> { null }

internal class SyncEngine(val app: TripPlannerApplication, val id: String) {
    val token = TripCloudTokenStore(app, id)
    val store = TripCloudLinkStore(app)
    val manager = TripCloudSyncManager(id, app.database, TripBackupRepository(app, app.database, id), token, store)
    suspend fun refresh(): CloudSyncResult {
        val result = manager.syncAll()
        if (result.imported + result.updated > 0) TripPlannerWidgetProvider.refresh(app)
        return result
    }
}

class TripWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = AuthRepository(applicationContext).currentSession() ?: return Result.success()
        if (!session.hasLinkedGoogleAccount) return Result.success()
        val engine = SyncEngine(applicationContext as TripPlannerApplication, session.accountId)
        if (engine.token.get() == null) return Result.success()
        return try {
            if (engine.refresh().failures > 0) Result.retry() else Result.success()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.retry() }
    }
}

internal fun scheduleTripSync(context: Context, periodic: Boolean = false) {
    val work = WorkManager.getInstance(context)
    val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    if (periodic) work.enqueueUniquePeriodicWork("trip-periodic", ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<TripWorker>(15, TimeUnit.MINUTES).setConstraints(online).build())
    else work.enqueueUniqueWork("trip-upload", ExistingWorkPolicy.APPEND_OR_REPLACE,
        OneTimeWorkRequestBuilder<TripWorker>().setConstraints(online).build())
}

internal class TripSyncModel(val engine: SyncEngine) : ViewModel() {
    val api = TripCollaborationApi()
    val rows = engine.app.database.syncDao().observe(engine.id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var catalog by mutableStateOf(emptyList<CloudTrip>())
    var invites by mutableStateOf(emptyList<CloudInvite>())
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
    var downloading by mutableStateOf<String?>(null)
    var lastCheck by mutableLongStateOf(0L)
    var failed by mutableStateOf(false)
    fun refresh() {
        if (busy) return
        if (engine.token.get() == null) {
            message = "Link Google in Settings to sync trips."
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                if (failed || message.startsWith("Link Google")) message = ""
                val result = engine.refresh()
                catalog = result.catalog
                failed = result.failures > 0
                if (failed) message = "Some trips need attention. Refresh to retry."
                else lastCheck = System.currentTimeMillis()
                invites = engine.manager.pendingInvites()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                failed = true
                message = if ((e as? TripCollaborationApiException)?.statusCode == 401)
                    "Sign in again with Google to sync." else "Couldn’t refresh. Check your connection and retry."
            } finally { busy = false }
        }
    }
    fun download(id: String, open: (Long) -> Unit, invitation: CloudInvite? = null) {
        if (downloading != null) return
        downloading = id
        viewModelScope.launch {
            var joined = false
            try {
                if (invitation != null) {
                    val accepted = engine.manager.acceptInvite(invitation.id)
                    joined = true
                    invites = invites.filterNot { it.id == invitation.id }
                    catalog = catalog.filterNot { it.id == id } + accepted
                }
                engine.manager.downloadTrips(setOf(id))
                val local = requireNotNull(engine.store.findLocalTripId(engine.id, id))
                TripPlannerWidgetProvider.refresh(engine.app)
                message = ""
                open(local)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = if (joined) "Joined. Retry download in Trips." else e.message ?: "Download failed. Try again."
                refresh()
            } finally { downloading = null }
        }
    }
}

@Composable
internal fun syncModel(app: TripPlannerApplication, session: AuthSession): TripSyncModel {
    val model = viewModel<TripSyncModel>(key = "sync-" + session.accountId) {
        TripSyncModel(SyncEngine(app, session.accountId))
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(session, lifecycle) {
        TripCloudSyncManager.serialized { model.engine.store.migrate(session.accountId) }
        if (!session.hasLinkedGoogleAccount) {
            model.catalog = emptyList()
            model.invites = emptyList()
            return@LaunchedEffect
        }
        model.engine.token.bindLegacy(session.accountId)
        scheduleTripSync(app, true)
        val connectivity = app.getSystemService(android.net.ConnectivityManager::class.java)
        val listener = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                androidx.core.content.ContextCompat.getMainExecutor(app).execute { model.refresh() }
            }
        }
        connectivity.registerDefaultNetworkCallback(listener)
        try {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) { model.refresh(); delay(20_000) }
        }
        } finally { connectivity.unregisterNetworkCallback(listener) }
    }
    return model
}
