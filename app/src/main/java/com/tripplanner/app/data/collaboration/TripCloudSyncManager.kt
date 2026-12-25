package com.tripplanner.app.data.collaboration

import com.tripplanner.app.data.TripRepository
import com.tripplanner.app.data.backup.TripBackupRepository
import com.tripplanner.app.data.local.TripPlannerDatabase
import java.util.UUID
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException

data class CloudSyncResult(
    val imported: Int = 0,
    val updated: Int = 0,
    val conflicts: Int = 0, val catalog: List<CloudTrip> = emptyList(), val failures: Int = 0
)

class TripCloudSyncManager(
    private val accountId: String,
    private val database: TripPlannerDatabase,
    private val backupRepository: TripBackupRepository,
    private val tokenStore: TripCloudTokenStore,
    private val linkStore: TripCloudLinkStore,
    private val api: TripCollaborationApi = TripCollaborationApi()
) {
    private val repository = TripRepository(database, accountId)

    companion object {
        private val gate = Mutex()
        suspend fun <T> serialized(block: suspend () -> T): T = gate.withLock { block() }
    }
    private val dao = database.syncDao()
    suspend fun queue(id: Long) {
        val row = dao.get(accountId, id) ?: SyncRecord(accountId, id)
        check(linkStore.decode(row.link)?.role != "viewer") { "Read only" }
        if (linkStore.decode(row.link)?.pendingConflict != true)
            dao.put(row.copy(operation = row.operation ?: UUID.randomUUID().toString()))
    }

    suspend fun shareTrip(localTripId: Long): CloudTrip = serialized {
        linkStore.migrate(accountId)
        publish(localTripId)
    }

    private suspend fun publish(localTripId: Long, inviteEmail: String? = null): CloudTrip {
        val token = requireToken()
        var link = linkStore.get(accountId, localTripId)
        if (link == null) {
            val editableTrip = repository.getEditableTrip(localTripId)
                ?: error("Trip could not be found")
            queue(localTripId)
            val operation = requireNotNull(dao.get(accountId, localTripId)?.operation)
            val localToCloudIds = editableTrip.objects.associate { it.id to "$operation-${it.id}" }
            val cloudToLocalIds = localToCloudIds.entries.associate { it.value to it.key }
            val snapshot = backupRepository.buildSharedTripSnapshot(localTripId, localToCloudIds)
                ?: error("Trip could not be found")
            val created = api.createTrip(token, editableTrip.trip.title, snapshot, operation)
            link = LocalTripCloudLink(created.id, created.revision, created.role, cloudToLocalIds)
            linkStore.save(accountId, localTripId, link.copy(pendingConflict = created.snapshot != snapshot))
            return created
        }
        val remote = if (inviteEmail.isNullOrBlank()) {
            api.listTrips(token).firstOrNull { it.id == link.remoteId }
                ?: error("Shared trip could not be loaded")
        } else {
            api.invite(token, link.remoteId, inviteEmail)
            api.listTrips(token).firstOrNull { it.id == link.remoteId }
                ?: error("Shared trip could not be loaded")
        }
        return remote
    }

    suspend fun invite(localTripId: Long, email: String, role: String = "editor"): CloudTrip {
        val token = requireToken()
        var link = linkStore.get(accountId, localTripId)
        if (link == null) {
            shareTrip(localTripId)
            link = linkStore.get(accountId, localTripId) ?: error("Shared trip could not be loaded")
        }
        api.invite(token, link.remoteId, email, role)
        return api.listTrips(token).firstOrNull { it.id == link.remoteId }
            ?: error("Shared trip could not be loaded")
    }

    suspend fun syncTripAfterSave(localTripId: Long): CloudTrip? {
        val token = tokenStore.get() ?: return null
        val link = linkStore.get(accountId, localTripId) ?: return null
        if (link.role == "viewer") error("This trip is read-only for your Google account")
        val editableTrip = repository.getEditableTrip(localTripId) ?: return null
        val cloudToLocalIds = link.objectIds.toMutableMap()
        val localToCloudIds = cloudToLocalIds.entries.associate { it.value to it.key }.toMutableMap()
        editableTrip.objects.forEach { item ->
            if (item.id !in localToCloudIds) {
                val cloudId = UUID.randomUUID().toString()
                localToCloudIds[item.id] = cloudId
                cloudToLocalIds[cloudId] = item.id
            }
        }
        val snapshot = backupRepository.buildSharedTripSnapshot(localTripId, localToCloudIds)
            ?: error("Trip unavailable")
        return try {
            val updated = api.updateTrip(
                token = token,
                tripId = link.remoteId,
                revision = link.revision,
                title = editableTrip.trip.title,
                snapshot = snapshot
            )
            updated
        } catch (error: TripCollaborationApiException) {
            if (error.statusCode == 409) {
                val current = error.conflictTrip
                if (current != null && current.snapshot == snapshot && current.title == editableTrip.trip.title) {
                    linkStore.save(accountId, localTripId, link.copy(revision = current.revision, role = current.role, objectIds = cloudToLocalIds))
                    return current
                }
                linkStore.save(accountId, localTripId, link.copy(objectIds = cloudToLocalIds, pendingConflict = true))
            }
            throw error
        }
        .also { updated ->
            linkStore.save(
                accountId,
                localTripId,
                link.copy(revision = updated.revision, role = updated.role, objectIds = cloudToLocalIds, pendingConflict = false)
            )
        }
    }

    suspend fun syncAll(): CloudSyncResult = serialized {
        val token = requireToken()
        linkStore.migrate(accountId)
        var failures = 0
        for (row in dao.all(accountId).filter { it.operation != null }) {
            try {
                if (row.link == null) publish(row.localId) else syncTripAfterSave(row.localId)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                android.util.Log.w("TripSync", "Upload deferred: ${e.javaClass.simpleName}")
                failures++
            }
        }
        val catalog = api.catalog(token)
        val ids = catalog.map { it.id }.toSet()
        for (row in dao.all(accountId)) {
            val link = linkStore.decode(row.link) ?: continue
            if (link.remoteId !in ids && link.role != "viewer") {
                val pending = row.operation != null || link.pendingConflict
                linkStore.save(accountId, row.localId, link.copy(role = "viewer", pendingConflict = pending))
            }
        }
        var added = 0
        var updated = 0
        var conflicts = 0
        for (trip in catalog) {
            try {
                when (pull(token, trip, trip.role in setOf("viewer", "editor"))) {
                    1 -> added++
                    2 -> updated++
                    3 -> conflicts++
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                android.util.Log.w("TripSync", "Download deferred: ${e.javaClass.simpleName}")
                failures++
            }
        }
        CloudSyncResult(added, updated, conflicts, catalog, failures)
    }

    suspend fun downloadTrips(remoteTripIds: Set<String>): CloudSyncResult = serialized {
        val token = requireToken()
        linkStore.migrate(accountId)
        val trips = api.catalog(token).filter { it.id in remoteTripIds }
        check(trips.size == remoteTripIds.size) { "Trip no longer available" }
        val results = trips.map { pull(token, it, true) }
        CloudSyncResult(results.count { it == 1 }, results.count { it == 2 }, results.count { it == 3 })
    }

    private suspend fun pull(token: String, remote: CloudTrip, allowNew: Boolean): Int {
        val localId = linkStore.findLocalTripId(accountId, remote.id)
        val row = localId?.let { dao.get(accountId, it) }
        val link = linkStore.decode(row?.link)
        if (link == null && !allowNew) return 0
        if (link != null && localId != null) {
            if (link.role != remote.role) {
                linkStore.save(accountId, localId, link.copy(role = remote.role))
                if (row?.operation != null) queueAfterRoleChange(localId, row.operation, remote.role)
            }
            if (link.pendingConflict || row?.operation != null) return 3
            if (remote.revision <= link.revision) return 0
        }
        val full = api.full(token, remote)
        database.withTransaction {
            val result = backupRepository.applySharedTripSnapshot(full.snapshot, localId, link?.objectIds.orEmpty())
            linkStore.save(accountId, result.tripId, LocalTripCloudLink(full.id, full.revision, full.role, result.objectIds))
        }
        return if (link == null) 1 else 2
    }

    private suspend fun queueAfterRoleChange(id: Long, operation: String, role: String) {
        val row = requireNotNull(dao.get(accountId, id))
        if (role != "viewer") dao.put(row.copy(operation = operation))
        else linkStore.save(accountId, id, requireNotNull(linkStore.decode(row.link)).copy(pendingConflict = true))
    }

    suspend fun keepLocalVersion(localTripId: Long, expected: Long): CloudTrip {
        val token = requireToken()
        val link = linkStore.get(accountId, localTripId) ?: error("Trip is not shared")
        val remote = api.listTrips(token).firstOrNull { it.id == link.remoteId }
            ?: error("Shared trip could not be loaded")
        check(remote.revision == expected) { "The trip changed again. Reopen sharing." }
        val editableTrip = repository.getEditableTrip(localTripId) ?: error("Trip could not be found")
        val cloudToLocalIds = link.objectIds.toMutableMap()
        val localToCloudIds = cloudToLocalIds.entries.associate { it.value to it.key }.toMutableMap()
        editableTrip.objects.forEach { item ->
            if (item.id !in localToCloudIds) {
                val cloudId = UUID.randomUUID().toString()
                localToCloudIds[item.id] = cloudId
                cloudToLocalIds[cloudId] = item.id
            }
        }
        val snapshot = backupRepository.buildSharedTripSnapshot(localTripId, localToCloudIds)
            ?: error("Trip could not be found")
        val updated = api.updateTrip(token, link.remoteId, remote.revision, editableTrip.trip.title, snapshot)
        linkStore.save(
            accountId,
            localTripId,
            link.copy(revision = updated.revision, role = updated.role, objectIds = cloudToLocalIds, pendingConflict = false)
        )
        return updated
    }

    suspend fun useRemoteVersion(localTripId: Long): CloudTrip {
        val token = requireToken()
        val link = linkStore.get(accountId, localTripId) ?: error("Trip is not shared")
        val remote = api.listTrips(token).firstOrNull { it.id == link.remoteId }
            ?: error("Shared trip could not be loaded")
        val result = backupRepository.applySharedTripSnapshot(
            snapshot = remote.snapshot,
            existingTripId = localTripId,
            localObjectIdsByCloudId = link.objectIds
        )
        linkStore.save(
            accountId,
            localTripId,
            link.copy(revision = remote.revision, role = remote.role, objectIds = result.objectIds, pendingConflict = false)
        )
        return remote
    }

    suspend fun pendingInvites(): List<CloudInvite> = api.listInvites(requireToken())

    suspend fun acceptInvite(inviteId: String): CloudTrip = api.acceptInvite(requireToken(), inviteId)

    private fun requireToken(): String =
        tokenStore.get()?.takeIf(String::isNotBlank)
            ?: error("Link Google in Settings to share trips")
}
