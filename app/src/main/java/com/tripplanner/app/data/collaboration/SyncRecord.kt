package com.tripplanner.app.data.collaboration

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "trip_sync", primaryKeys = ["account", "localId"])
data class SyncRecord(
    val account: String, val localId: Long, val link: String? = null,
    val operation: String? = null, val checked: Long = 0
)

@Dao
interface SyncDao {
    @Query("SELECT * FROM trip_sync WHERE account=:account")
    fun observe(account: String): Flow<List<SyncRecord>>
    @Query("SELECT * FROM trip_sync WHERE account=:account")
    suspend fun all(account: String): List<SyncRecord>
    @Query("SELECT * FROM trip_sync WHERE account=:account AND localId=:id")
    suspend fun get(account: String, id: Long): SyncRecord?
    @Upsert suspend fun put(record: SyncRecord)
}
