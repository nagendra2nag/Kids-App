package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GuardianDao {
    @Query("SELECT * FROM managed_apps ORDER BY appName COLLATE NOCASE ASC")
    fun observeManagedApps(): Flow<List<ManagedAppEntity>>

    @Query("SELECT * FROM managed_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getManagedApp(packageName: String): ManagedAppEntity?

    @Query("SELECT * FROM managed_apps")
    suspend fun getAllManagedAppsSync(): List<ManagedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManagedApp(app: ManagedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManagedApps(apps: List<ManagedAppEntity>)

    @Query("UPDATE managed_apps SET isRestricted = :restricted, updatedAtMs = :updatedAtMs WHERE packageName = :packageName")
    suspend fun setAppRestricted(packageName: String, restricted: Boolean, updatedAtMs: Long)

    @Query("UPDATE managed_apps SET tempUnlockUntilMs = :untilMs, updatedAtMs = :updatedAtMs WHERE packageName = :packageName")
    suspend fun setTempUnlock(packageName: String, untilMs: Long, updatedAtMs: Long)

    @Query("SELECT * FROM managed_apps WHERE tempUnlockUntilMs > 0 AND tempUnlockUntilMs <= :nowMs")
    suspend fun getExpiredTempUnlocks(nowMs: Long): List<ManagedAppEntity>

    @Query("UPDATE managed_apps SET tempUnlockUntilMs = 0, updatedAtMs = :nowMs WHERE tempUnlockUntilMs > 0 AND tempUnlockUntilMs <= :nowMs")
    suspend fun clearExpiredTempUnlocks(nowMs: Long): Int

    @Query("SELECT * FROM access_events ORDER BY timestampMs DESC LIMIT :limit")
    fun observeAccessEvents(limit: Int = 200): Flow<List<AccessEventEntity>>

    @Insert
    suspend fun insertAccessEvent(event: AccessEventEntity)

    @Query("DELETE FROM access_events")
    suspend fun clearAccessHistory()
}
