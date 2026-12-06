package com.tripplanner.app.data.collaboration

import com.tripplanner.app.data.TripRepository
import com.tripplanner.app.data.backup.TripBackupRepository
import com.tripplanner.app.data.local.TripPlannerDatabase
import java.util.UUID

data class CloudSyncResult(
    val imported: Int = 0,
    val updated: Int = 0,
    val conflicts: Int = 0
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

    suspend fun shareTrip(localTripId: Long, inviteEmail: String? = null): CloudTrip {
        val token = requireToken()
        var link = linkStore.get(accountId, localTripId)
        if (link == null) {
            val editableTrip = repository.getEditableTrip(localTripId)
                ?: error("Trip could not be found")
            val localToCloudIds = editableTrip.objects.associate { it.id to UUID.randomUUID().toString() }
            val cloudToLocalIds = localToCloudIds.entries.associate { it.value to it.key }
            val snapshot = backupRepository.buildSharedTripSnapshot(localTripId, localToCloudIds)
                ?: error("Trip could not be found")
            val created = api.createTrip(token, editableTrip.trip.title, snapshot)
            link = LocalTripCloudLink(created.id, created.revision, created.role, cloudToLocalIds)
            linkStore.save(accountId, localTripId, link)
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

    suspend fun createJoinLink(localTripId: Long): String {
        val token = requireToken()
        val link = linkStore.get(accountId, localTripId) ?: run {
            shareTrip(localTripId)
            linkStore.get(accountId, localTripId) ?: error("Shared trip could not be loaded")
        }
        return api.createJoinLink(token, link.remoteId)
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
            ?: return null
        return try {
            val updated = api.updateTrip(
                token = token,
                tripId = link.remoteId,
                revision = link.revision,
                title = editableTrip.trip.title,
                snapshot = snapshot
            )
            linkStore.save(
                accountId,
                localTripId,
                link.copy(revision = updated.revision, role = updated.role, objectIds = cloudToLocalIds, pendingConflict = false)
            )
            updated
        } catch (error: TripCollaborationApiException) {
            if (error.statusCode == 409) {
                linkStore.save(accountId, localTripId, link.copy(objectIds = cloudToLocalIds, pendingConflict = true))
            }
            throw error
        }
    }

    suspend fun syncAll(): CloudSyncResult {
        val token = tokenStore.get() ?: return CloudSyncResult()
        return syncTrips(api.listTrips(token), includeUnlinked = false)
    }

    suspend fun downloadTrips(remoteTripIds: Set<String>): CloudSyncResult {
        if (remoteTripIds.isEmpty()) return CloudSyncResult()
        val token = requireToken()
        val selectedTrips = api.listTrips(token).filter { it.id in remoteTripIds }
        if (selectedTrips.size != remoteTripIds.size) error("One or more selected trips are no longer available")
        return syncTrips(selectedTrips, includeUnlinked = true)
    }

    private suspend fun syncTrips(remoteTrips: List<CloudTrip>, includeUnlinked: Boolean): CloudSyncResult {
        var imported = 0
        var updated = 0
        var conflicts = 0
        for (remote in remoteTrips) {
            val localTripId = linkStore.findLocalTripId(accountId, remote.id)
            if (localTripId == null) {
                if (!includeUnlinked) continue
                val result = backupRepository.applySharedTripSnapshot(
                    snapshot = remote.snapshot,
                    existingTripId = null,
                    localObjectIdsByCloudId = emptyMap()
                )
                linkStore.save(
                    accountId,
                    result.tripId,
                    LocalTripCloudLink(remote.id, remote.revision, remote.role, result.objectIds)
                )
                imported++
                continue
            }
            val link = linkStore.get(accountId, localTripId) ?: continue
            if (remote.revision <= link.revision) continue
            if (link.pendingConflict) {
                conflicts++
                continue
            }
            val result = backupRepository.applySharedTripSnapshot(
                snapshot = remote.snapshot,
                existingTripId = localTripId,
                localObjectIdsByCloudId = link.objectIds
            )
            linkStore.save(
                accountId,
                localTripId,
                link.copy(revision = remote.revision, role = remote.role, objectIds = result.objectIds)
            )
            updated++
        }
        return CloudSyncResult(imported, updated, conflicts)
    }

    suspend fun keepLocalVersion(localTripId: Long): CloudTrip {
        val token = requireToken()
        val link = linkStore.get(accountId, localTripId) ?: error("Trip is not shared")
        val remote = api.listTrips(token).firstOrNull { it.id == link.remoteId }
            ?: error("Shared trip could not be loaded")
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
