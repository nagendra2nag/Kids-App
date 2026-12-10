package com.example.data.repository

import android.app.usage.UsageStatsManager
import android.content.Context
import com.example.data.apps.InstalledAppsRepository
import com.example.data.local.AccessEventEntity
import com.example.data.local.AccessEventType
import com.example.data.local.GuardianDao
import com.example.data.local.ManagedAppEntity
import com.example.domain.AccessDecision
import com.example.domain.AppRestrictionEvaluator
import com.example.security.ParentSecurityConfig
import com.example.security.PinVerificationResult
import com.example.security.SecureParentPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class GuardianRepository(
    private val context: Context,
    private val dao: GuardianDao,
    private val prefs: SecureParentPrefs,
    private val appsRepo: InstalledAppsRepository
) {
    val securityConfigFlow: Flow<ParentSecurityConfig> = prefs.configFlow
    val managedAppsFlow: Flow<List<ManagedAppEntity>> = dao.observeManagedApps()
    val accessEventsFlow: Flow<List<AccessEventEntity>> = dao.observeAccessEvents(limit = 250)

    private val _oneTimeUnlockedPackage = MutableStateFlow<String?>(null)
    val oneTimeUnlockedPackage: StateFlow<String?> = _oneTimeUnlockedPackage.asStateFlow()

    private var lastForegroundPackage: String? = null

    suspend fun getSecurityConfig(): ParentSecurityConfig = prefs.getConfigSnapshot()

    suspend fun registerParent(
        parentName: String,
        pin: String,
        biometricEnabled: Boolean,
        recoveryQuestion: String,
        recoveryAnswer: String
    ) {
        prefs.registerParent(
            parentName = parentName,
            pin = pin,
            biometricEnabled = biometricEnabled,
            recoveryQuestion = recoveryQuestion,
            recoveryAnswer = recoveryAnswer
        )
        syncInstalledApps()
        logEvent(
            packageName = context.packageName,
            appName = "Kids App Guardian",
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = "Parent account configured and protection enabled"
        )
    }

    suspend fun verifyPin(pin: String): PinVerificationResult {
        val result = prefs.verifyPin(pin)
        if (result is PinVerificationResult.Failed || result is PinVerificationResult.LockedOut) {
            logEvent(
                packageName = context.packageName,
                appName = "Parent Auth",
                eventType = AccessEventType.PIN_FAILED,
                detail = if (result is PinVerificationResult.LockedOut) {
                    "PIN temporarily locked for ${result.remainingSeconds}s after repeated failures"
                } else {
                    "Incorrect parent PIN attempt"
                }
            )
        }
        return result
    }

    suspend fun verifyRecoveryAnswer(answer: String): Boolean = prefs.verifyRecoveryAnswer(answer)

    suspend fun updatePin(newPin: String) {
        prefs.updatePin(newPin)
        logEvent(
            packageName = context.packageName,
            appName = "Parent Auth",
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = "Parent PIN updated"
        )
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        prefs.setBiometricEnabled(enabled)
        logEvent(
            packageName = context.packageName,
            appName = "Settings",
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = if (enabled) "Biometric authentication enabled" else "Biometric authentication disabled"
        )
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        prefs.setProtectionEnabled(enabled)
        logEvent(
            packageName = context.packageName,
            appName = "Guardian Shield",
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = if (enabled) "App restriction enforcement enabled" else "App restriction enforcement paused"
        )
    }

    suspend fun setLockSettingsApp(enabled: Boolean) {
        prefs.setLockSettingsApp(enabled)
        val settingsApp = dao.getManagedApp("com.android.settings")
        if (settingsApp != null) {
            dao.upsertManagedApp(
                settingsApp.copy(
                    isRestricted = enabled,
                    isSystemProtected = true,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        prefs.setAccessibilityDisclosureAccepted(accepted)
    }

    suspend fun syncInstalledApps() {
        val discovered = appsRepo.discoverLaunchableApps()
        val existingMap = dao.getAllManagedAppsSync().associateBy { it.packageName }
        val config = prefs.getConfigSnapshot()
        val todayKey = currentDateKey()
        val usageMap = queryTodayUsageMinutes()

        val merged = discovered.map { app ->
            val existing = existingMap[app.packageName]
            val isSystemTamperTarget = AppRestrictionEvaluator.isTamperProtectedPackage(app.packageName)
            val usedMinutes = usageMap[app.packageName]
                ?: if (existing?.usageDateKey == todayKey) existing.usedTodayMinutes else 0

            if (existing != null) {
                existing.copy(
                    appName = app.appName,
                    isSystemProtected = isSystemTamperTarget,
                    usedTodayMinutes = usedMinutes,
                    usageDateKey = todayKey
                )
            } else {
                ManagedAppEntity(
                    packageName = app.packageName,
                    appName = app.appName,
                    isRestricted = isSystemTamperTarget && config.lockSettingsApp,
                    isSystemProtected = isSystemTamperTarget,
                    usedTodayMinutes = usedMinutes,
                    usageDateKey = todayKey
                )
            }
        }
        if (merged.isNotEmpty()) {
            dao.upsertManagedApps(merged)
        }
    }

    suspend fun setAppRestricted(packageName: String, restricted: Boolean) {
        val now = System.currentTimeMillis()
        val app = dao.getManagedApp(packageName) ?: return
        dao.upsertManagedApp(
            app.copy(
                isRestricted = restricted,
                tempUnlockUntilMs = if (restricted) 0L else app.tempUnlockUntilMs,
                updatedAtMs = now
            )
        )
        logEvent(
            packageName = packageName,
            appName = app.appName,
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = if (restricted) "Marked as Restricted" else "Marked as Approved"
        )
    }

    suspend fun setMultipleAppsRestricted(packageNames: List<String>, restricted: Boolean) {
        val now = System.currentTimeMillis()
        val updated = packageNames.mapNotNull { pkg ->
            dao.getManagedApp(pkg)?.copy(
                isRestricted = restricted,
                tempUnlockUntilMs = if (restricted) 0L else dao.getManagedApp(pkg)?.tempUnlockUntilMs ?: 0L,
                updatedAtMs = now
            )
        }
        if (updated.isNotEmpty()) {
            dao.upsertManagedApps(updated)
            logEvent(
                packageName = context.packageName,
                appName = "Bulk Rule Update",
                eventType = AccessEventType.SETTINGS_CHANGED,
                detail = "${updated.size} apps marked as ${if (restricted) "Restricted" else "Approved"}"
            )
        }
    }

    suspend fun updateAppScheduleAndLimit(
        packageName: String,
        scheduleEnabled: Boolean,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int,
        dailyLimitMinutes: Int
    ) {
        val app = dao.getManagedApp(packageName) ?: return
        dao.upsertManagedApp(
            app.copy(
                scheduleEnabled = scheduleEnabled,
                scheduleStartMinute = startMinute,
                scheduleEndMinute = endMinute,
                scheduleDaysMask = daysMask,
                dailyLimitMinutes = dailyLimitMinutes.coerceAtLeast(0),
                updatedAtMs = System.currentTimeMillis()
            )
        )
        logEvent(
            packageName = packageName,
            appName = app.appName,
            eventType = AccessEventType.SETTINGS_CHANGED,
            detail = buildString {
                if (scheduleEnabled) append("Schedule updated ")
                if (dailyLimitMinutes > 0) append("Daily limit ${dailyLimitMinutes}m")
                if (!scheduleEnabled && dailyLimitMinutes <= 0) append("Schedule & daily limit cleared")
            }.trim()
        )
    }

    suspend fun grantTemporaryAccess(
        packageName: String,
        durationMinutes: Int,
        method: AccessEventType = AccessEventType.UNLOCKED_BIOMETRIC
    ) {
        val now = System.currentTimeMillis()
        val app = dao.getManagedApp(packageName)
        val appName = app?.appName ?: packageName
        if (durationMinutes <= 0) {
            _oneTimeUnlockedPackage.value = packageName
            logEvent(
                packageName = packageName,
                appName = appName,
                eventType = method,
                detail = "Granted one-time parent access"
            )
        } else {
            val untilMs = now + durationMinutes * 60_000L
            dao.setTempUnlock(packageName, untilMs, now)
            _oneTimeUnlockedPackage.value = null
            logEvent(
                packageName = packageName,
                appName = appName,
                eventType = AccessEventType.TEMP_GRANT_STARTED,
                detail = "Temporary access granted for $durationMinutes min"
            )
        }
    }

    suspend fun revokeTemporaryAccess(packageName: String) {
        val now = System.currentTimeMillis()
        val app = dao.getManagedApp(packageName) ?: return
        dao.setTempUnlock(packageName, 0L, now)
        if (_oneTimeUnlockedPackage.value == packageName) {
            _oneTimeUnlockedPackage.value = null
        }
        logEvent(
            packageName = packageName,
            appName = app.appName,
            eventType = AccessEventType.TEMP_GRANT_EXPIRED,
            detail = "Temporary access revoked by parent"
        )
    }

    suspend fun expireTempUnlocksIfNeeded(nowMs: Long = System.currentTimeMillis()): List<ManagedAppEntity> {
        val expired = dao.getExpiredTempUnlocks(nowMs)
        if (expired.isNotEmpty()) {
            dao.clearExpiredTempUnlocks(nowMs)
            expired.forEach { app ->
                logEvent(
                    packageName = app.packageName,
                    appName = app.appName,
                    eventType = AccessEventType.TEMP_GRANT_EXPIRED,
                    detail = "Temporary access expired; restriction restored"
                )
            }
        }
        return expired
    }

    suspend fun evaluateForegroundPackage(packageName: String): AccessDecision {
        val now = System.currentTimeMillis()
        expireTempUnlocksIfNeeded(now)

        // Clear one-time unlock once the child leaves the unlocked package for another non-self package
        val currentOneTime = _oneTimeUnlockedPackage.value
        if (currentOneTime != null && packageName != currentOneTime && packageName != context.packageName) {
            _oneTimeUnlockedPackage.value = null
        }

        val config = prefs.getConfigSnapshot()
        val appRule = dao.getManagedApp(packageName)
        lastForegroundPackage = packageName

        return AppRestrictionEvaluator.evaluate(
            packageName = packageName,
            selfPackageName = context.packageName,
            isProtectionEnabled = config.isProtectionEnabled,
            isParentRegistered = config.isRegistered,
            lockSettingsApp = config.lockSettingsApp,
            appRule = appRule,
            oneTimeUnlockedPackage = _oneTimeUnlockedPackage.value,
            nowMs = now
        )
    }

    suspend fun logBlockedAttempt(packageName: String, appName: String, detail: String) {
        logEvent(
            packageName = packageName,
            appName = appName,
            eventType = AccessEventType.BLOCKED,
            detail = detail
        )
    }

    suspend fun logEvent(
        packageName: String,
        appName: String,
        eventType: AccessEventType,
        detail: String
    ) {
        dao.insertAccessEvent(
            AccessEventEntity(
                packageName = packageName,
                appName = appName,
                eventType = eventType,
                detail = detail,
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearAccessHistory() {
        dao.clearAccessHistory()
    }

    fun getAppIcon(packageName: String) = appsRepo.getAppIcon(packageName)

    fun launchApp(packageName: String): Boolean = appsRepo.launchApp(packageName)

    private fun currentDateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun queryTodayUsageMinutes(): Map<String, Int> {
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                cal.timeInMillis,
                System.currentTimeMillis()
            )
            stats.orEmpty().associate {
                it.packageName to (it.totalTimeInForeground / 60_000L).toInt()
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
