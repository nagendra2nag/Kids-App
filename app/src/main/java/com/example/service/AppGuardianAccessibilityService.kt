package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.GuardianApplication
import com.example.domain.AccessDecision
import com.example.ui.lock.AppBlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AppGuardianAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastCheckedPackage: String? = null

    @Volatile
    private var lastCheckedAtMs: Long = 0L

    @Volatile
    private var lastLoggedBlockPackage: String? = null

    @Volatile
    private var lastLoggedBlockAtMs: Long = 0L

    private val ignoredPackages = setOf(
        "com.android.systemui",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin",
        "com.samsung.android.honeyboard"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as GuardianApplication
        serviceScope.launch {
            val config = app.repository.getSecurityConfig()
            if (config.isRegistered && config.isProtectionEnabled) {
                GuardianServiceHelper.startMonitorService(applicationContext)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (pkg == packageName || pkg in ignoredPackages) return

        val defaultHome = GuardianServiceHelper.getDefaultLauncherPackage(this)
        if (pkg == defaultHome) return

        val now = System.currentTimeMillis()
        if (pkg == lastCheckedPackage && (now - lastCheckedAtMs) < 350L) return
        lastCheckedPackage = pkg
        lastCheckedAtMs = now

        val app = application as GuardianApplication
        serviceScope.launch {
            val decision = app.repository.evaluateForegroundPackage(pkg)
            if (decision is AccessDecision.Blocked) {
                if (pkg != lastLoggedBlockPackage || (now - lastLoggedBlockAtMs) > 4_000L) {
                    lastLoggedBlockPackage = pkg
                    lastLoggedBlockAtMs = now
                    app.repository.logBlockedAttempt(
                        packageName = pkg,
                        appName = decision.appName,
                        detail = "Blocked launch (${decision.reason.name})"
                    )
                }
                val lockIntent = AppBlockActivity.createIntent(
                    context = applicationContext,
                    packageName = pkg,
                    appName = decision.appName,
                    reason = decision.reason
                )
                startActivity(lockIntent)
            }
        }
    }

    override fun onInterrupt() {
        // Required override; no-op
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
