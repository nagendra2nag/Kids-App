package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AccessEventType {
    BLOCKED,
    UNLOCKED_BIOMETRIC,
    UNLOCKED_PIN,
    TEMP_GRANT_STARTED,
    TEMP_GRANT_EXPIRED,
    SCHEDULE_BLOCKED,
    DAILY_LIMIT_BLOCKED,
    SETTINGS_CHANGED,
    PIN_FAILED
}

@Entity(tableName = "access_events")
data class AccessEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val eventType: AccessEventType,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)
