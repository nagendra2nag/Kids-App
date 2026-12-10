package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.GuardianApplication
import com.example.MainActivity
import com.example.R
import com.example.domain.AccessDecision
import com.example.ui.lock.AppBlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GuardianMonitorService : Service() {

    companion object {
        private const val CHANNEL_ID = "guardian_protection_channel"
        private const val NOTIFICATION_ID = 4101
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastKnownForegroundPkg: String? = null

    private val screenUnlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT || intent?.action == Intent.ACTION_SCREEN_ON) {
                scope.launch {
                    val app = application as GuardianApplication
                    app.repository.expireTempUnlocksIfNeeded()
                    checkCurrentForegroundViaUsageStats()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenUnlockReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenUnlockReceiver, filter)
        }
        startMonitorLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val app = application as GuardianApplication
            while (isActive) {
                val config = app.repository.getSecurityConfig()
                if (!config.isRegistered || !config.isProtectionEnabled) {
                    stopSelf()
                    break
                }

                // 1. Expire finished temporary grants and re-lock if child is still inside that app
                val expired = app.repository.expireTempUnlocksIfNeeded()
                val currentPkg = queryCurrentForegroundPackage() ?: lastKnownForegroundPkg
                if (expired.isNotEmpty() && currentPkg != null && expired.any { it.packageName == currentPkg }) {
                    val decision = app.repository.evaluateForegroundPackage(currentPkg)
                    if (decision is AccessDecision.Blocked) {
                        startActivity(
                            AppBlockActivity.createIntent(
                                context = applicationContext,
                                packageName = currentPkg,
                                appName = decision.appName,
                                reason = decision.reason
                            )
                        )
                    }
                }

                // 2. Fallback polling when UsageStats is granted and AccessibilityService is off
                if (!GuardianServiceHelper.isAccessibilityServiceEnabled(applicationContext)) {
                    checkCurrentForegroundViaUsageStats()
                }

                delay(1_000L)
            }
        }
    }

    private suspend fun checkCurrentForegroundViaUsageStats() {
        if (!GuardianServiceHelper.hasUsageStatsPermission(applicationContext)) return
        val pkg = queryCurrentForegroundPackage() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        val defaultHome = GuardianServiceHelper.getDefaultLauncherPackage(this)
        if (pkg == defaultHome) return

        val app = application as GuardianApplication
        val decision = app.repository.evaluateForegroundPackage(pkg)
        if (decision is AccessDecision.Blocked) {
            if (lastKnownForegroundPkg != pkg) {
                app.repository.logBlockedAttempt(
                    packageName = pkg,
                    appName = decision.appName,
                    detail = "Blocked via Usage Monitor (${decision.reason.name})"
                )
            }
            lastKnownForegroundPkg = pkg
            startActivity(
                AppBlockActivity.createIntent(
                    context = applicationContext,
                    packageName = pkg,
                    appName = decision.appName,
                    reason = decision.reason
                )
            )
        } else {
            lastKnownForegroundPkg = pkg
        }
    }

    private fun queryCurrentForegroundPackage(): String? {
        return try {
            if (!GuardianServiceHelper.hasUsageStatsPermission(applicationContext)) return null
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 10_000L, now)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForegroundEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                if (isForegroundEvent && event.timeStamp >= latestTime) {
                    latestTime = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            if (latestPkg != null) {
                lastKnownForegroundPkg = latestPkg
            }
            latestPkg
        } catch (_: Exception) {
            null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_guardian),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_guardian_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_guardian_active_title))
            .setContentText(getString(R.string.notification_guardian_active_body))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(screenUnlockReceiver) }
        monitorJob?.cancel()
        scope.cancel()
    }
}
