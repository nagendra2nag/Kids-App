package com.example

import android.app.Application
import com.example.data.apps.InstalledAppsRepository
import com.example.data.local.GuardianDatabase
import com.example.data.repository.GuardianRepository
import com.example.security.SecureParentPrefs

class GuardianApplication : Application() {

    val database: GuardianDatabase by lazy { GuardianDatabase.getInstance(this) }
    val securePrefs: SecureParentPrefs by lazy { SecureParentPrefs(this) }
    val installedAppsRepo: InstalledAppsRepository by lazy { InstalledAppsRepository(this) }
    val repository: GuardianRepository by lazy {
        GuardianRepository(
            context = this,
            dao = database.guardianDao(),
            prefs = securePrefs,
            appsRepo = installedAppsRepo
        )
    }
}
