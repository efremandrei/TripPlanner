package com.tripplanner.app.data.collaboration

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

class TripCloudTokenStore(context: Context, private val account: String? = null) {
    private val preferences = context.applicationContext.getSharedPreferences("trip_cloud_session", Context.MODE_PRIVATE)

    @Synchronized
    fun get(): String? {
        if (account != null && preferences.getString("account", null) != account) return null
        val encoded = preferences.getString(KEY_TOKEN, null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLength = payload.first().toInt()
            require(ivLength in 12..16 && payload.size > ivLength + 1)
            val iv = payload.copyOfRange(1, 1 + ivLength)
            val encrypted = payload.copyOfRange(1 + ivLength, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, loadOrCreateKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    fun save(token: String, owner: String) {
        require(token.isNotBlank())
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, loadOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val payload = byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + encrypted
        preferences.edit().putString("account", owner).putString(KEY_TOKEN, Base64.encodeToString(payload, Base64.NO_WRAP)).commit()
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove("account").remove(KEY_TOKEN).commit()
    }

    fun bindLegacy(owner: String) {
        if (preferences.contains(KEY_TOKEN) && !preferences.contains("account")) preferences.edit().putString("account", owner).commit()
    }

    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val KEY_ALIAS = "tripplanner.collaboration.session"
        const val KEY_TOKEN = "encrypted_token"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

data class LocalTripCloudLink(
    val remoteId: String,
    val revision: Long,
    val role: String,
    val objectIds: Map<String, Long>,
    val pendingConflict: Boolean = false
)

class TripCloudLinkStore(context: Context) {
    private val dao = (context.applicationContext as com.tripplanner.app.TripPlannerApplication).database.syncDao()
    private val preferences = context.applicationContext.getSharedPreferences("trip_cloud_links", Context.MODE_PRIVATE)

    suspend fun get(accountId: String, localTripId: Long): LocalTripCloudLink? =
        dao.get(accountId, localTripId)?.let { decode(it.link) } ?: read(accountId, localTripId)

    suspend fun save(accountId: String, localTripId: Long, link: LocalTripCloudLink) {
        val objectIds = JSONObject()
        link.objectIds.forEach { (cloudId, localId) -> objectIds.put(cloudId, localId) }
        val encoded = JSONObject()
            .put("remoteId", link.remoteId)
            .put("revision", link.revision)
            .put("role", link.role)
            .put("pendingConflict", link.pendingConflict)
            .put("objectIds", objectIds)
            .toString()
        dao.put(SyncRecord(accountId, localTripId, encoded, checked = System.currentTimeMillis()))
    }

    suspend fun migrate(accountId: String) {
        links(accountId).forEach { (id, link) ->
            if (dao.get(accountId, id) == null) save(accountId, id, link)
            remove(accountId, id)
        }
    }

    private fun links(accountId: String): List<Pair<Long, LocalTripCloudLink>> =
        preferences.all.keys.asSequence()
            .filter { it.startsWith(prefix(accountId)) }
            .mapNotNull { key ->
                val localId = key.substringAfterLast(':').toLongOrNull() ?: return@mapNotNull null
                read(accountId, localId)?.let { localId to it }
            }
            .toList()

    suspend fun findLocalTripId(accountId: String, remoteId: String): Long? =
        dao.all(accountId).firstOrNull { decode(it.link)?.remoteId == remoteId }?.localId

    fun remove(accountId: String, localTripId: Long) {
        preferences.edit().remove(key(accountId, localTripId)).apply()
    }

    private fun read(accountId: String, localTripId: Long): LocalTripCloudLink? {
        val value = preferences.getString(key(accountId, localTripId), null) ?: return null
        return decode(value)
    }

    fun decode(value: String?): LocalTripCloudLink? {
        if (value == null) return null
        return runCatching {
            val json = JSONObject(value)
            val objectJson = json.optJSONObject("objectIds") ?: JSONObject()
            LocalTripCloudLink(
                remoteId = json.getString("remoteId"),
                revision = json.optLong("revision"),
                role = json.optString("role", "editor"),
                pendingConflict = json.optBoolean("pendingConflict", false),
                objectIds = objectJson.keys().asSequence().associateWith { objectJson.getLong(it) }
            )
        }.getOrNull()
    }

    private fun key(accountId: String, tripId: Long) = "${prefix(accountId)}$tripId"
    private fun prefix(accountId: String) = "${Base64.encodeToString(accountId.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)}:"
}
