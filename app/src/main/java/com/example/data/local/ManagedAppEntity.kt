package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "managed_apps")
data class ManagedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isRestricted: Boolean = false,
    val isSystemProtected: Boolean = false,
    val tempUnlockUntilMs: Long = 0L,
    val dailyLimitMinutes: Int = 0,
    val usedTodayMinutes: Int = 0,
    val usageDateKey: String = "",
    val scheduleEnabled: Boolean = false,
    val scheduleStartMinute: Int = 15 * 60,
    val scheduleEndMinute: Int = 19 * 60,
    val scheduleDaysMask: Int = 0b1111111,
    val updatedAtMs: Long = System.currentTimeMillis()
)
