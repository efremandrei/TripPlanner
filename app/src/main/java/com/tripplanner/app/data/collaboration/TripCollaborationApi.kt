package com.tripplanner.app.data.collaboration

import android.net.Uri
import android.util.Log
import com.tripplanner.app.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class CloudSession(
    val token: String,
    val uid: String,
    val email: String,
    val displayName: String,
    val expiresAt: Long
)

data class CloudMember(
    val uid: String,
    val email: String,
    val displayName: String,
    val role: String
)

data class CloudInvite(
    val id: String,
    val email: String,
    val role: String = "editor",
    val tripId: String = "",
    val title: String = "",
    val ownerName: String = "",
    val ownerEmail: String = ""
)

data class CloudTrip(
    val id: String,
    val ownerUid: String,
    val title: String,
    val snapshot: String,
    val revision: Long,
    val updatedAt: Long,
    val role: String,
    val members: List<CloudMember>,
    val pendingInvites: List<CloudInvite>,
    val startDate: String = "", val endDate: String = "", val travelers: Int = members.size,
    val serialNumber: String = revision.toString(16).uppercase()
)

class TripCollaborationApiException(
    val statusCode: Int,
    message: String,
    val conflictTrip: CloudTrip? = null,
    val serverRequestId: String? = null
) : Exception(message)

class TripCollaborationApi {
    private val baseUrl = BuildConfig.TRIP_API_BASE_URL.trimEnd('/')

    suspend fun createSession(googleIdToken: String): CloudSession = withContext(Dispatchers.IO) {
        require(googleIdToken.isNotBlank()) { "Google ID token is empty" }
        Log.i(TAG, "Google session request starting; endpoint=$baseUrl/api/v1/session, idTokenLength=${googleIdToken.length}")
        try {
            val response = request(
                method = "POST",
                path = "/api/v1/session",
                body = JSONObject().put("id_token", googleIdToken)
            )
            val session = CloudSession(
                token = response.getString("token"),
                uid = response.getString("uid"),
                email = response.getString("email"),
                displayName = response.optString("displayName"),
                expiresAt = response.getLong("expiresAt")
            )
            Log.i(TAG, "Google session response parsed; tokenPresent=${session.token.isNotBlank()}, uidPresent=${session.uid.isNotBlank()}, emailPresent=${session.email.isNotBlank()}")
            session
        } catch (error: Exception) {
            Log.e(TAG, "Google session request failed: ${error.javaClass.simpleName}: ${error.message}", error)
            throw error
        }
    }

    suspend fun revokeSession(token: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/session", token = token)
        Unit
    }

    suspend fun createTrip(token: String, title: String, snapshot: String, operation: String): CloudTrip = withContext(Dispatchers.IO) {
        parseTrip(request(
            "POST", "/api/v1/trips", token,
            JSONObject().put("operation_id", operation).put("title", title).put("snapshot", snapshot)
        ))
    }

    suspend fun catalog(token: String): List<CloudTrip> = withContext(Dispatchers.IO) {
        try {
            val rows = request("GET", "/api/v1/catalog", token).getJSONArray("trips")
            (0 until rows.length()).map { parseTrip(rows.getJSONObject(it)) }
        } catch (e: TripCollaborationApiException) {
            if (e.statusCode != 404) throw e
            listTrips(token)
        }
    }

    suspend fun full(token: String, trip: CloudTrip): CloudTrip = withContext(Dispatchers.IO) {
        if (trip.snapshot.isNotBlank()) trip
        else parseTrip(request("GET", "/api/v1/trips/${trip.id.urlPathPart()}", token))
    }

    suspend fun decline(token: String, id: String) = withContext(Dispatchers.IO) {
        request("POST", "/api/v1/invites/${id.urlPathPart()}/decline", token)
    }

    suspend fun permission(token: String, id: String, uid: String, role: String) = withContext(Dispatchers.IO) {
        request("PUT", "/api/v1/trips/${id.urlPathPart()}/members/${uid.urlPathPart()}", token, JSONObject().put("role", role))
    }

    suspend fun listTrips(token: String): List<CloudTrip> = withContext(Dispatchers.IO) {
        val response = request("GET", "/api/v1/trips", token = token)
        val trips = response.optJSONArray("trips") ?: JSONArray()
        (0 until trips.length()).map { parseTrip(trips.getJSONObject(it)) }
    }

    suspend fun updateTrip(
        token: String,
        tripId: String,
        revision: Long,
        title: String,
        snapshot: String
    ): CloudTrip = withContext(Dispatchers.IO) {
        parseTrip(request(
            "PUT", "/api/v1/trips/${tripId.urlPathPart()}", token,
            JSONObject().put("revision", revision)
                .put("serial_number", (revision + 1).toString(16).uppercase())
                .put("title", title).put("snapshot", snapshot)
        ))
    }

    suspend fun invite(token: String, tripId: String, email: String, role: String = "editor"): CloudInvite = withContext(Dispatchers.IO) {
        val response = request(
            "POST", "/api/v1/trips/${tripId.urlPathPart()}/invites", token,
            JSONObject().put("email", email.trim()).put("role", role)
        )
        CloudInvite(response.getString("id"), response.getString("email"), response.optString("role", role))
    }

    suspend fun createJoinLink(token: String, tripId: String): String = withContext(Dispatchers.IO) {
        val response = request("POST", "/api/v1/trips/${tripId.urlPathPart()}/join-link", token)
        val relative = response.getString("url")
        URL(URL(baseUrl.trimEnd('/') + "/"), relative).toString()
    }

    suspend fun revokeInvite(token: String, tripId: String, inviteId: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/trips/${tripId.urlPathPart()}/invites/${inviteId.urlPathPart()}", token)
        Unit
    }

    suspend fun removeMember(token: String, tripId: String, memberUid: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/trips/${tripId.urlPathPart()}/members/${memberUid.urlPathPart()}", token)
        Unit
    }

    suspend fun listInvites(token: String): List<CloudInvite> = withContext(Dispatchers.IO) {
        val response = request("GET", "/api/v1/invites", token = token)
        val invites = response.optJSONArray("invites") ?: JSONArray()
        (0 until invites.length()).map { index ->
            val invite = invites.getJSONObject(index)
            CloudInvite(
                id = invite.getString("id"),
                email = invite.getString("email"),
                role = invite.optString("role", "editor"),
                tripId = invite.getString("tripId"),
                title = invite.optString("title"),
                ownerName = invite.optString("ownerName"),
                ownerEmail = invite.optString("ownerEmail")
            )
        }
    }

    suspend fun acceptInvite(token: String, inviteId: String): CloudTrip = withContext(Dispatchers.IO) {
        parseTrip(request("POST", "/api/v1/invites/${inviteId.urlPathPart()}/accept", token))
    }

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): JSONObject {
        if (baseUrl.isBlank()) throw IllegalStateException("Trip sharing API address is not configured")
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12_000
            connection.readTimeout = 18_000
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body.toString()) }
            }
            val status = connection.responseCode
            val serverRequestId = connection.getHeaderField("X-Request-ID")
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrDefault(JSONObject())
            if (path == "/api/v1/session") {
                Log.i(TAG, "Google session HTTP response status=$status serverRequestId=${serverRequestId ?: "missing"}")
            }
            if (status !in 200..299) {
                val detail = response.opt("detail")
                val message = when (detail) {
                    is String -> detail
                    is JSONObject -> detail.optString("message", "Request failed")
                    else -> "Request failed ($status)"
                }
                if (path == "/api/v1/session") {
                    Log.w(TAG, "Google session rejected; status=$status, serverRequestId=${serverRequestId ?: "missing"}, serverDetail=$message")
                }
                val conflict = if (status == 409 && detail is JSONObject) {
                    detail.optJSONObject("trip")?.let(::parseTrip)
                } else null
                throw TripCollaborationApiException(status, message, conflict, serverRequestId)
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun parseTrip(json: JSONObject): CloudTrip {
        val membersJson = json.optJSONArray("members") ?: JSONArray()
        val members = (0 until membersJson.length()).map { index ->
            val member = membersJson.getJSONObject(index)
            CloudMember(
                uid = member.getString("uid"),
                email = member.getString("email"),
                displayName = member.optString("display_name", member.optString("displayName")),
                role = member.getString("role")
            )
        }
        val pendingJson = json.optJSONArray("pendingInvites") ?: JSONArray()
        val pending = (0 until pendingJson.length()).map { index ->
            val invite = pendingJson.getJSONObject(index)
            CloudInvite(invite.getString("id"), invite.getString("email"), invite.optString("role", "editor"))
        }
        val dates = runCatching { JSONObject(json.optString("snapshot")).optJSONObject("trip") }.getOrNull()
        return CloudTrip(
            startDate = json.optString("startDate", dates?.optString("startDate").orEmpty()),
            endDate = json.optString("endDate", dates?.optString("endDate").orEmpty()),
            travelers = json.optInt("travelers", members.size),
            id = json.getString("id"),
            ownerUid = json.getString("ownerUid"),
            title = json.getString("title"),
            snapshot = json.optString("snapshot"),
            revision = json.getLong("revision"),
            updatedAt = json.getLong("updatedAt"),
            role = json.getString("role"),
            members = members,
            pendingInvites = pending,
            serialNumber = json.optString("serialNumber", json.getLong("revision").toString(16).uppercase())
        )
    }

    private fun String.urlPathPart(): String =
        Uri.encode(this)

    private companion object {
        const val TAG = "TripGoogleAuth"
    }
}
