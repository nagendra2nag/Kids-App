package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.GuardianApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GuardianBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext as GuardianApplication
        CoroutineScope(Dispatchers.Default).launch {
            try {
                app.repository.expireTempUnlocksIfNeeded()
                val config = app.repository.getSecurityConfig()
                if (config.isRegistered && config.isProtectionEnabled) {
                    GuardianServiceHelper.startMonitorService(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
