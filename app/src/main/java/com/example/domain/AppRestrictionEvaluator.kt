package com.example.domain

import com.example.data.local.ManagedAppEntity
import java.util.Calendar

enum class BlockReason {
    RESTRICTED_BY_PARENT,
    OUTSIDE_SCHEDULE,
    DAILY_LIMIT_REACHED,
    SETTINGS_TAMPER_PROTECTION
}

sealed class AccessDecision {
    data object AllowedApproved : AccessDecision()
    data object AllowedProtectionDisabled : AccessDecision()
    data object AllowedSelfApp : AccessDecision()
    data object AllowedOneTimeUnlock : AccessDecision()
    data class AllowedTempUnlock(val remainingMillis: Long) : AccessDecision()
    data class Blocked(val reason: BlockReason, val appName: String) : AccessDecision()
}

object AppRestrictionEvaluator {

    private val PROTECTED_SYSTEM_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller"
    )

    fun isTamperProtectedPackage(packageName: String): Boolean {
        return packageName in PROTECTED_SYSTEM_PACKAGES
    }

    fun evaluate(
        packageName: String,
        selfPackageName: String,
        isProtectionEnabled: Boolean,
        isParentRegistered: Boolean,
        lockSettingsApp: Boolean,
        appRule: ManagedAppEntity?,
        oneTimeUnlockedPackage: String?,
        nowMs: Long = System.currentTimeMillis()
    ): AccessDecision {
        if (packageName == selfPackageName) {
            return AccessDecision.AllowedSelfApp
        }
        if (!isParentRegistered || !isProtectionEnabled) {
            return AccessDecision.AllowedProtectionDisabled
        }
        if (oneTimeUnlockedPackage == packageName) {
            return AccessDecision.AllowedOneTimeUnlock
        }

        // Tamper resistance: protect Android Settings & Package Installer unless temporarily unlocked
        if (lockSettingsApp && isTamperProtectedPackage(packageName)) {
            val tempUntil = appRule?.tempUnlockUntilMs ?: 0L
            if (tempUntil > nowMs) {
                return AccessDecision.AllowedTempUnlock(tempUntil - nowMs)
            }
            return AccessDecision.Blocked(
                reason = BlockReason.SETTINGS_TAMPER_PROTECTION,
                appName = appRule?.appName ?: "Device Settings"
            )
        }

        val rule = appRule ?: return AccessDecision.AllowedApproved

        // Active temporary grant always permits access until expiry
        if (rule.tempUnlockUntilMs > nowMs) {
            return AccessDecision.AllowedTempUnlock(rule.tempUnlockUntilMs - nowMs)
        }

        // Daily time limit check applies if configured (> 0)
        if (rule.dailyLimitMinutes > 0 && rule.usedTodayMinutes >= rule.dailyLimitMinutes) {
            return AccessDecision.Blocked(
                reason = BlockReason.DAILY_LIMIT_REACHED,
                appName = rule.appName
            )
        }

        // Schedule evaluation
        if (rule.scheduleEnabled) {
            val withinSchedule = isWithinSchedule(
                nowMs = nowMs,
                startMinute = rule.scheduleStartMinute,
                endMinute = rule.scheduleEndMinute,
                daysMask = rule.scheduleDaysMask
            )
            if (rule.isRestricted) {
                // Restricted app with a schedule: unlocked ONLY during scheduled window
                return if (withinSchedule) {
                    AccessDecision.AllowedApproved
                } else {
                    AccessDecision.Blocked(
                        reason = BlockReason.OUTSIDE_SCHEDULE,
                        appName = rule.appName
                    )
                }
            } else {
                // Approved app with a schedule: allowed ONLY during scheduled window
                if (!withinSchedule) {
                    return AccessDecision.Blocked(
                        reason = BlockReason.OUTSIDE_SCHEDULE,
                        appName = rule.appName
                    )
                }
            }
        }

        return if (rule.isRestricted) {
            AccessDecision.Blocked(
                reason = BlockReason.RESTRICTED_BY_PARENT,
                appName = rule.appName
            )
        } else {
            AccessDecision.AllowedApproved
        }
    }

    fun isWithinSchedule(
        nowMs: Long,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayBit = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1 shl 0
            Calendar.TUESDAY -> 1 shl 1
            Calendar.WEDNESDAY -> 1 shl 2
            Calendar.THURSDAY -> 1 shl 3
            Calendar.FRIDAY -> 1 shl 4
            Calendar.SATURDAY -> 1 shl 5
            Calendar.SUNDAY -> 1 shl 6
            else -> 0
        }
        if ((daysMask and dayBit) == 0) return false

        val currentMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMinute <= endMinute) {
            currentMinute in startMinute..endMinute
        } else {
            // Overnight window (e.g., 20:00 to 07:00)
            currentMinute >= startMinute || currentMinute <= endMinute
        }
    }
}
