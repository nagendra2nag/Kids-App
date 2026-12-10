package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.auth.BiometricAuthenticator
import com.example.auth.BiometricAvailability
import com.example.ui.GuardianViewModel
import com.example.ui.child.ChildLauncherScreen
import com.example.ui.onboarding.ParentOnboardingScreen
import com.example.ui.parent.ParentDashboardScreen
import com.example.ui.theme.KidsAppGuardianTheme
import kotlinx.serialization.Serializable

@Serializable
object OnboardingRoute

@Serializable
object ChildLauncherRoute

@Serializable
object ParentDashboardRoute

class MainActivity : FragmentActivity() {

    private val viewModel: GuardianViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            KidsAppGuardianTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val navController = rememberNavController()
                val lifecycleOwner = LocalLifecycleOwner.current

                val biometricAvailable = remember {
                    BiometricAuthenticator.checkAvailability(this@MainActivity) == BiometricAvailability.AVAILABLE
                }

                // Auto-refresh permissions/apps on resume; auto-lock parent session on background stop
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> viewModel.refreshAppCatalogAndServices()
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    viewModel.lockParentSession()
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                // Route safely based on registration & parent session state
                LaunchedEffect(
                    uiState.isLoading,
                    uiState.securityConfig.isRegistered,
                    uiState.isParentSessionUnlocked
                ) {
                    if (uiState.isLoading) return@LaunchedEffect
                    val target = when {
                        !uiState.securityConfig.isRegistered -> OnboardingRoute
                        uiState.isParentSessionUnlocked -> ParentDashboardRoute
                        else -> ChildLauncherRoute
                    }
                    val currentRoute = navController.currentDestination?.route
                    val targetRouteName = target::class.qualifiedName
                    if (currentRoute != targetRouteName) {
                        navController.navigate(target) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ChildLauncherRoute
                ) {
                    composable<OnboardingRoute> {
                        ParentOnboardingScreen(
                            authError = uiState.authError,
                            onRegisterParent = { name, pin, confirmPin, bio, question, answer ->
                                viewModel.registerParent(name, pin, confirmPin, bio, question, answer)
                            }
                        )
                    }

                    composable<ChildLauncherRoute> {
                        ChildLauncherScreen(
                            uiState = uiState,
                            biometricAvailable = biometricAvailable,
                            getAppIcon = viewModel::getAppIcon,
                            onAppClicked = { app, onBlocked ->
                                viewModel.evaluateAndLaunchFromChildLauncher(
                                    app = app,
                                    onAllowed = { },
                                    onRequiresParentAuth = { decision -> onBlocked(decision.reason) }
                                )
                            },
                            onRequestBiometricForParentDashboard = { _, onPinFallback ->
                                BiometricAuthenticator.authenticateParent(
                                    activity = this@MainActivity,
                                    title = getString(R.string.biometric_prompt_parent_title),
                                    subtitle = getString(R.string.biometric_prompt_parent_subtitle),
                                    negativeButtonText = getString(R.string.biometric_prompt_negative_pin),
                                    onSuccess = { viewModel.unlockParentSessionWithBiometric() },
                                    onUsePinFallback = onPinFallback,
                                    onError = { onPinFallback() }
                                )
                            },
                            onVerifyPinForParentDashboard = { pin ->
                                viewModel.verifyPinForParentSession(pin)
                            },
                            onRequestBiometricForAppUnlock = { appName, onSuccess, onPinFallback ->
                                BiometricAuthenticator.authenticateParent(
                                    activity = this@MainActivity,
                                    title = getString(R.string.biometric_prompt_parent_title),
                                    subtitle = getString(R.string.biometric_prompt_unlock_subtitle, appName),
                                    negativeButtonText = getString(R.string.biometric_prompt_negative_pin),
                                    onSuccess = onSuccess,
                                    onUsePinFallback = onPinFallback,
                                    onError = { onPinFallback() }
                                )
                            },
                            onVerifyPinForAppUnlock = { pin, onSuccess ->
                                viewModel.verifyPinForAppAction(pin, onSuccess)
                            },
                            onGrantTempAccessAndLaunch = { pkg, mins, method ->
                                viewModel.grantTemporaryAccess(
                                    packageName = pkg,
                                    durationMinutes = mins,
                                    method = method,
                                    launchAfter = true
                                )
                            },
                            onClearAuthError = viewModel::clearAuthError
                        )
                    }

                    composable<ParentDashboardRoute> {
                        ParentDashboardScreen(
                            uiState = uiState,
                            getAppIcon = viewModel::getAppIcon,
                            onExitToChildMode = viewModel::lockParentSession,
                            onToggleProtection = viewModel::setProtectionEnabled,
                            onAcceptAccessibilityDisclosure = viewModel::acceptAccessibilityDisclosureAndOpenSettings,
                            onRefreshApps = viewModel::refreshAppCatalogAndServices,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onFilterModeChange = viewModel::updateFilterMode,
                            onTogglePackageSelection = viewModel::togglePackageSelection,
                            onClearSelection = viewModel::clearPackageSelection,
                            onBulkRestrict = viewModel::bulkSetRestricted,
                            onSetAppRestricted = viewModel::setAppRestricted,
                            onGrantTempAccess = { pkg, mins ->
                                viewModel.grantTemporaryAccess(pkg, mins)
                            },
                            onRevokeTempAccess = viewModel::revokeTemporaryAccess,
                            onSaveScheduleAndLimit = viewModel::updateScheduleAndLimit,
                            onClearHistory = viewModel::clearAccessHistory,
                            onToggleBiometric = viewModel::setBiometricEnabled,
                            onToggleLockSettingsApp = viewModel::setLockSettingsApp,
                            onUpdatePin = viewModel::updatePin,
                            onRecoverPin = viewModel::recoverPinWithAnswer,
                            onClearAuthError = viewModel::clearAuthError,
                            onDismissBanner = viewModel::clearBannerMessage
                        )
                    }
                }
            }
        }
    }
}
