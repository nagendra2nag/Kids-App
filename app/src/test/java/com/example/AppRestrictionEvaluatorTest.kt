package com.example

import com.example.data.local.ManagedAppEntity
import com.example.domain.AccessDecision
import com.example.domain.AppRestrictionEvaluator
import com.example.domain.BlockReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AppRestrictionEvaluatorTest {

    private val selfPkg = "com.aistudio.kidsappguardian.vkpwmx"

    @Test
    fun `approved app is allowed when protection is active`() {
        val rule = ManagedAppEntity(packageName = "com.edu.app", appName = "EduApp", isRestricted = false)
        val decision = AppRestrictionEvaluator.evaluate(
            packageName = "com.edu.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = rule,
            oneTimeUnlockedPackage = null
        )
        assertTrue(decision is AccessDecision.AllowedApproved)
    }

    @Test
    fun `restricted app is blocked without active temporary grant or one-time unlock`() {
        val rule = ManagedAppEntity(packageName = "com.game.app", appName = "GameApp", isRestricted = true)
        val decision = AppRestrictionEvaluator.evaluate(
            packageName = "com.game.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = rule,
            oneTimeUnlockedPackage = null
        )
        assertTrue(decision is AccessDecision.Blocked)
        assertEquals(BlockReason.RESTRICTED_BY_PARENT, (decision as AccessDecision.Blocked).reason)
    }

    @Test
    fun `temporary access grant allows restricted app until expiry and re-blocks afterwards`() {
        val now = 1_700_000_000_000L
        val rule = ManagedAppEntity(
            packageName = "com.game.app",
            appName = "GameApp",
            isRestricted = true,
            tempUnlockUntilMs = now + 15 * 60_000L
        )
        val beforeExpiry = AppRestrictionEvaluator.evaluate(
            packageName = "com.game.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = rule,
            oneTimeUnlockedPackage = null,
            nowMs = now + 5 * 60_000L
        )
        assertTrue(beforeExpiry is AccessDecision.AllowedTempUnlock)

        val afterExpiry = AppRestrictionEvaluator.evaluate(
            packageName = "com.game.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = rule,
            oneTimeUnlockedPackage = null,
            nowMs = now + 16 * 60_000L
        )
        assertTrue(afterExpiry is AccessDecision.Blocked)
    }

    @Test
    fun `settings tamper protection blocks Android Settings unless temporarily unlocked`() {
        val decision = AppRestrictionEvaluator.evaluate(
            packageName = "com.android.settings",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = null,
            oneTimeUnlockedPackage = null
        )
        assertTrue(decision is AccessDecision.Blocked)
        assertEquals(BlockReason.SETTINGS_TAMPER_PROTECTION, (decision as AccessDecision.Blocked).reason)
    }

    @Test
    fun `schedule window allows restricted app inside window and blocks outside window`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.WEDNESDAY)
            set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 16)
            set(Calendar.MINUTE, 30)
        }
        val insideTimeMs = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 21)
        val outsideTimeMs = cal.timeInMillis

        val scheduledRule = ManagedAppEntity(
            packageName = "com.video.app",
            appName = "Video",
            isRestricted = true,
            scheduleEnabled = true,
            scheduleStartMinute = 15 * 60, // 3:00 PM
            scheduleEndMinute = 18 * 60,   // 6:00 PM
            scheduleDaysMask = 0b1111111
        )

        val insideDecision = AppRestrictionEvaluator.evaluate(
            packageName = "com.video.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = scheduledRule,
            oneTimeUnlockedPackage = null,
            nowMs = insideTimeMs
        )
        assertTrue(insideDecision is AccessDecision.AllowedApproved)

        val outsideDecision = AppRestrictionEvaluator.evaluate(
            packageName = "com.video.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = scheduledRule,
            oneTimeUnlockedPackage = null,
            nowMs = outsideTimeMs
        )
        assertTrue(outsideDecision is AccessDecision.Blocked)
        assertEquals(BlockReason.OUTSIDE_SCHEDULE, (outsideDecision as AccessDecision.Blocked).reason)
    }

    @Test
    fun `daily limit blocks app once limit is reached`() {
        val rule = ManagedAppEntity(
            packageName = "com.edu.app",
            appName = "EduApp",
            isRestricted = false,
            dailyLimitMinutes = 30,
            usedTodayMinutes = 30
        )
        val decision = AppRestrictionEvaluator.evaluate(
            packageName = "com.edu.app",
            selfPackageName = selfPkg,
            isProtectionEnabled = true,
            isParentRegistered = true,
            lockSettingsApp = true,
            appRule = rule,
            oneTimeUnlockedPackage = null
        )
        assertTrue(decision is AccessDecision.Blocked)
        assertEquals(BlockReason.DAILY_LIMIT_REACHED, (decision as AccessDecision.Blocked).reason)
    }
}
