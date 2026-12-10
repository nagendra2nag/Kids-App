package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GuardianApplication
import com.example.data.local.AccessEventEntity
import com.example.data.local.AccessEventType
import com.example.data.local.ManagedAppEntity
import com.example.domain.AccessDecision
import com.example.security.ParentSecurityConfig
import com.example.security.PinHasher
import com.example.security.PinVerificationResult
import com.example.service.GuardianServiceHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppFilterMode {
    ALL,
    APPROVED,
    RESTRICTED,
    TEMP_UNLOCKED
}

data class ServiceStatusState(
    val accessibilityEnabled: Boolean = false,
    val usageStatsGranted: Boolean = false
)

data class GuardianUiState(
    val isLoading: Boolean = true,
    val securityConfig: ParentSecurityConfig = ParentSecurityConfig(),
    val managedApps: List<ManagedAppEntity> = emptyList(),
    val accessEvents: List<AccessEventEntity> = emptyList(),
    val serviceStatus: ServiceStatusState = ServiceStatusState(),
    val isParentSessionUnlocked: Boolean = false,
    val searchQuery: String = "",
    val filterMode: AppFilterMode = AppFilterMode.ALL,
    val selectedPackages: Set<String> = emptySet(),
    val authError: String? = null,
    val statusBannerMessage: String? = null,
    val currentTimeMs: Long = System.currentTimeMillis()
)

private data class LocalUiControlState(
    val isLoading: Boolean = true,
    val serviceStatus: ServiceStatusState = ServiceStatusState(),
    val isParentSessionUnlocked: Boolean = false,
    val searchQuery: String = "",
    val filterMode: AppFilterMode = AppFilterMode.ALL,
    val selectedPackages: Set<String> = emptySet(),
    val authError: String? = null,
    val statusBannerMessage: String? = null,
    val currentTimeMs: Long = System.currentTimeMillis()
)

class GuardianViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as GuardianApplication).repository
    private val localControls = MutableStateFlow(LocalUiControlState())

    val uiState: StateFlow<GuardianUiState> = combine(
        repo.securityConfigFlow,
        repo.managedAppsFlow,
        repo.accessEventsFlow,
        localControls
    ) { config, apps, events, local ->
        GuardianUiState(
            isLoading = false,
            securityConfig = config,
            managedApps = apps,
            accessEvents = events,
            serviceStatus = local.serviceStatus,
            isParentSessionUnlocked = local.isParentSessionUnlocked,
            searchQuery = local.searchQuery,
            filterMode = local.filterMode,
            selectedPackages = local.selectedPackages,
            authError = local.authError,
            statusBannerMessage = local.statusBannerMessage,
            currentTimeMs = local.currentTimeMs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GuardianUiState()
    )

    init {
        refreshAppCatalogAndServices()
        startTickerForTempUnlocks()
    }

    private fun startTickerForTempUnlocks() {
        viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                repo.expireTempUnlocksIfNeeded()
                localControls.update { it.copy(currentTimeMs = System.currentTimeMillis()) }
            }
        }
    }

    fun refreshAppCatalogAndServices() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repo.expireTempUnlocksIfNeeded()
            repo.syncInstalledApps()
            val accessibility = GuardianServiceHelper.isAccessibilityServiceEnabled(ctx)
            val usageStats = GuardianServiceHelper.hasUsageStatsPermission(ctx)
            localControls.update {
                it.copy(
                    serviceStatus = ServiceStatusState(
                        accessibilityEnabled = accessibility,
                        usageStatsGranted = usageStats
                    ),
                    currentTimeMs = System.currentTimeMillis()
                )
            }
            val cfg = repo.getSecurityConfig()
            if (cfg.isRegistered && cfg.isProtectionEnabled) {
                GuardianServiceHelper.startMonitorService(ctx)
            }
        }
    }

    fun registerParent(
        parentName: String,
        pin: String,
        confirmPin: String,
        biometricEnabled: Boolean,
        recoveryQuestion: String,
        recoveryAnswer: String
    ) {
        if (parentName.isBlank()) {
            setAuthError("Please enter a parent name.")
            return
        }
        if (!PinHasher.isValidPinFormat(pin)) {
            setAuthError("PIN must be 4 to 8 digits.")
            return
        }
        if (pin != confirmPin) {
            setAuthError("PIN confirmation does not match.")
            return
        }
        if (recoveryQuestion.isBlank() || recoveryAnswer.isBlank()) {
            setAuthError("Please provide a recovery question and answer.")
            return
        }
        viewModelScope.launch {
            repo.registerParent(
                parentName = parentName,
                pin = pin,
                biometricEnabled = biometricEnabled,
                recoveryQuestion = recoveryQuestion,
                recoveryAnswer = recoveryAnswer
            )
            GuardianServiceHelper.startMonitorService(getApplication())
            localControls.update {
                it.copy(
                    isParentSessionUnlocked = true,
                    authError = null,
                    statusBannerMessage = "Parent profile created and Guardian Shield enabled."
                )
            }
        }
    }

    fun unlockParentSessionWithBiometric() {
        viewModelScope.launch {
            repo.logEvent(
                packageName = getApplication<Application>().packageName,
                appName = "Parent Dashboard",
                eventType = AccessEventType.UNLOCKED_BIOMETRIC,
                detail = "Parent Dashboard unlocked via biometrics"
            )
        }
        localControls.update { it.copy(isParentSessionUnlocked = true, authError = null) }
    }

    fun verifyPinForParentSession(pin: String) {
        viewModelScope.launch {
            when (val res = repo.verifyPin(pin)) {
                is PinVerificationResult.Success -> {
                    repo.logEvent(
                        packageName = getApplication<Application>().packageName,
                        appName = "Parent Dashboard",
                        eventType = AccessEventType.UNLOCKED_PIN,
                        detail = "Parent Dashboard unlocked via Parent PIN"
                    )
                    localControls.update { it.copy(isParentSessionUnlocked = true, authError = null) }
                }
                is PinVerificationResult.Failed -> {
                    setAuthError("Incorrect PIN. ${res.attemptsRemaining} attempts remaining before cooldown.")
                }
                is PinVerificationResult.LockedOut -> {
                    setAuthError("Too many failed attempts. Locked for ${res.remainingSeconds}s.")
                }
                PinVerificationResult.NotConfigured -> {
                    setAuthError("Parent PIN is not set up yet.")
                }
            }
        }
    }

    fun verifyPinForAppAction(pin: String, onVerified: () -> Unit) {
        viewModelScope.launch {
            when (val res = repo.verifyPin(pin)) {
                is PinVerificationResult.Success -> {
                    localControls.update { it.copy(authError = null) }
                    onVerified()
                }
                is PinVerificationResult.Failed -> {
                    setAuthError("Incorrect PIN. ${res.attemptsRemaining} attempts remaining before cooldown.")
                }
                is PinVerificationResult.LockedOut -> {
                    setAuthError("Too many failed attempts. Locked for ${res.remainingSeconds}s.")
                }
                PinVerificationResult.NotConfigured -> {
                    setAuthError("Parent PIN is not configured.")
                }
            }
        }
    }

    fun recoverPinWithAnswer(answer: String, newPin: String, confirmNewPin: String, onSuccess: () -> Unit) {
        if (!PinHasher.isValidPinFormat(newPin) || newPin != confirmNewPin) {
            setAuthError("New PIN must be 4–8 digits and match confirmation.")
            return
        }
        viewModelScope.launch {
            if (repo.verifyRecoveryAnswer(answer)) {
                repo.updatePin(newPin)
                localControls.update {
                    it.copy(
                        authError = null,
                        statusBannerMessage = "Parent PIN reset successfully."
                    )
                }
                onSuccess()
            } else {
                setAuthError("Recovery answer does not match.")
            }
        }
    }

    fun updatePin(newPin: String, confirmNewPin: String, onSuccess: () -> Unit) {
        if (!PinHasher.isValidPinFormat(newPin) || newPin != confirmNewPin) {
            setAuthError("New PIN must be 4–8 digits and match confirmation.")
            return
        }
        viewModelScope.launch {
            repo.updatePin(newPin)
            localControls.update {
                it.copy(
                    authError = null,
                    statusBannerMessage = "Parent PIN updated."
                )
            }
            onSuccess()
        }
    }

    fun lockParentSession() {
        localControls.update { it.copy(isParentSessionUnlocked = false, authError = null) }
    }

    fun clearAuthError() {
        localControls.update { it.copy(authError = null) }
    }

    fun clearBannerMessage() {
        localControls.update { it.copy(statusBannerMessage = null) }
    }

    private fun setAuthError(message: String) {
        localControls.update { it.copy(authError = message) }
    }

    fun updateSearchQuery(query: String) {
        localControls.update { it.copy(searchQuery = query) }
    }

    fun updateFilterMode(mode: AppFilterMode) {
        localControls.update { it.copy(filterMode = mode) }
    }

    fun togglePackageSelection(packageName: String) {
        localControls.update { state ->
            val updated = if (packageName in state.selectedPackages) {
                state.selectedPackages - packageName
            } else {
                state.selectedPackages + packageName
            }
            state.copy(selectedPackages = updated)
        }
    }

    fun clearPackageSelection() {
        localControls.update { it.copy(selectedPackages = emptySet()) }
    }

    fun setAppRestricted(packageName: String, restricted: Boolean) {
        viewModelScope.launch {
            repo.setAppRestricted(packageName, restricted)
        }
    }

    fun bulkSetRestricted(restricted: Boolean) {
        val packages = localControls.value.selectedPackages.toList()
        if (packages.isEmpty()) return
        viewModelScope.launch {
            repo.setMultipleAppsRestricted(packages, restricted)
            localControls.update {
                it.copy(
                    selectedPackages = emptySet(),
                    statusBannerMessage = "${packages.size} apps ${if (restricted) "restricted" else "approved"}."
                )
            }
        }
    }

    fun grantTemporaryAccess(
        packageName: String,
        durationMinutes: Int,
        method: AccessEventType = AccessEventType.UNLOCKED_BIOMETRIC,
        launchAfter: Boolean = false
    ) {
        viewModelScope.launch {
            repo.grantTemporaryAccess(packageName, durationMinutes, method)
            localControls.update {
                it.copy(
                    currentTimeMs = System.currentTimeMillis(),
                    statusBannerMessage = if (durationMinutes > 0) {
                        "Granted $durationMinutes min temporary access."
                    } else {
                        "Granted one-time access."
                    }
                )
            }
            if (launchAfter) {
                repo.launchApp(packageName)
            }
        }
    }

    fun revokeTemporaryAccess(packageName: String) {
        viewModelScope.launch {
            repo.revokeTemporaryAccess(packageName)
            localControls.update { it.copy(currentTimeMs = System.currentTimeMillis()) }
        }
    }

    fun updateScheduleAndLimit(
        packageName: String,
        scheduleEnabled: Boolean,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int,
        dailyLimitMinutes: Int
    ) {
        viewModelScope.launch {
            repo.updateAppScheduleAndLimit(
                packageName = packageName,
                scheduleEnabled = scheduleEnabled,
                startMinute = startMinute,
                endMinute = endMinute,
                daysMask = daysMask,
                dailyLimitMinutes = dailyLimitMinutes
            )
            localControls.update {
                it.copy(statusBannerMessage = "Schedule & time limits saved.")
            }
        }
    }

    fun setProtectionEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repo.setProtectionEnabled(enabled)
            if (enabled) {
                GuardianServiceHelper.startMonitorService(ctx)
            } else {
                GuardianServiceHelper.stopMonitorService(ctx)
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setBiometricEnabled(enabled) }
    }

    fun setLockSettingsApp(enabled: Boolean) {
        viewModelScope.launch { repo.setLockSettingsApp(enabled) }
    }

    fun acceptAccessibilityDisclosureAndOpenSettings() {
        viewModelScope.launch {
            repo.setAccessibilityDisclosureAccepted(true)
            GuardianServiceHelper.openAccessibilitySettings(getApplication())
        }
    }

    fun clearAccessHistory() {
        viewModelScope.launch {
            repo.clearAccessHistory()
            localControls.update { it.copy(statusBannerMessage = "Access history cleared.") }
        }
    }

    fun getAppIcon(packageName: String) = repo.getAppIcon(packageName)

    fun evaluateAndLaunchFromChildLauncher(
        app: ManagedAppEntity,
        onAllowed: () -> Unit,
        onRequiresParentAuth: (AccessDecision.Blocked) -> Unit
    ) {
        viewModelScope.launch {
            val decision = repo.evaluateForegroundPackage(app.packageName)
            if (decision is AccessDecision.Blocked) {
                repo.logBlockedAttempt(
                    packageName = app.packageName,
                    appName = app.appName,
                    detail = "Child Launcher tap blocked (${decision.reason.name})"
                )
                onRequiresParentAuth(decision)
            } else {
                repo.launchApp(app.packageName)
                onAllowed()
            }
        }
    }
}
