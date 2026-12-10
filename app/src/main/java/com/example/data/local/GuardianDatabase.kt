package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class GuardianTypeConverters {
    @TypeConverter
    fun fromEventType(value: AccessEventType): String = value.name

    @TypeConverter
    fun toEventType(value: String): AccessEventType =
        runCatching { AccessEventType.valueOf(value) }.getOrDefault(AccessEventType.BLOCKED)
}

@Database(
    entities = [ManagedAppEntity::class, AccessEventEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(GuardianTypeConverters::class)
abstract class GuardianDatabase : RoomDatabase() {
    abstract fun guardianDao(): GuardianDao

    companion object {
        @Volatile
        private var INSTANCE: GuardianDatabase? = null

        fun getInstance(context: Context): GuardianDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GuardianDatabase::class.java,
                    "kids_app_guardian.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
