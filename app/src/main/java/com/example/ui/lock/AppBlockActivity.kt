package com.example.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GuardianApplication
import com.example.R
import com.example.auth.BiometricAuthenticator
import com.example.auth.BiometricAvailability
import com.example.data.local.AccessEventType
import com.example.domain.AppRestrictionEvaluator
import com.example.domain.BlockReason
import com.example.security.PinVerificationResult
import com.example.service.GuardianServiceHelper
import com.example.ui.components.PinPadOverlay
import com.example.ui.theme.KidsAppGuardianTheme
import kotlinx.coroutines.launch

class AppBlockActivity : FragmentActivity() {

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_REASON = "extra_reason"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            reason: BlockReason
        ): Intent {
            return Intent(context, AppBlockActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_REASON, reason.name)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val targetAppName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank { targetPackage }
        val reason = runCatching {
            BlockReason.valueOf(intent.getStringExtra(EXTRA_REASON).orEmpty())
        }.getOrDefault(BlockReason.RESTRICTED_BY_PARENT)

        val app = application as GuardianApplication
        val repo = app.repository

        setContent {
            KidsAppGuardianTheme {
                val config by repo.securityConfigFlow.collectAsStateWithLifecycle(
                    initialValue = com.example.security.ParentSecurityConfig()
                )
                val scope = rememberCoroutineScope()
                var showPinFallback by remember { mutableStateOf(false) }
                var pinError by remember { mutableStateOf<String?>(null) }
                var isParentVerified by remember { mutableStateOf(false) }
                var authMethod by remember { mutableStateOf(AccessEventType.UNLOCKED_BIOMETRIC) }
                var biometricMessage by remember { mutableStateOf<String?>(null) }

                val biometricAvailable = remember {
                    BiometricAuthenticator.checkAvailability(this) == BiometricAvailability.AVAILABLE
                }

                fun launchBiometricPrompt() {
                    if (!biometricAvailable || !config.biometricEnabled) {
                        showPinFallback = true
                        return
                    }
                    BiometricAuthenticator.authenticateParent(
                        activity = this@AppBlockActivity,
                        title = getString(R.string.biometric_prompt_parent_title),
                        subtitle = getString(R.string.biometric_prompt_unlock_subtitle, targetAppName),
                        negativeButtonText = getString(R.string.biometric_prompt_negative_pin),
                        onSuccess = {
                            authMethod = AccessEventType.UNLOCKED_BIOMETRIC
                            isParentVerified = true
                        },
                        onUsePinFallback = {
                            showPinFallback = true
                        },
                        onError = { msg ->
                            biometricMessage = msg
                            showPinFallback = true
                        }
                    )
                }

                LaunchedEffect(targetPackage, config.isRegistered) {
                    if (config.isRegistered && config.biometricEnabled && biometricAvailable && !isParentVerified) {
                        launchBiometricPrompt()
                    }
                }

                // Prevent child from pressing Back to bypass lock screen into the restricted app
                BackHandler(enabled = true) {
                    GuardianServiceHelper.launchDeviceHome(this@AppBlockActivity)
                    finish()
                }

                AppBlockScreen(
                    targetPackage = targetPackage,
                    targetAppName = targetAppName,
                    reason = reason,
                    appIcon = remember(targetPackage) { repo.getAppIcon(targetPackage) },
                    biometricAvailable = biometricAvailable && config.biometricEnabled,
                    showPinFallback = showPinFallback,
                    pinError = pinError,
                    biometricMessage = biometricMessage,
                    isParentVerified = isParentVerified,
                    isTamperTarget = AppRestrictionEvaluator.isTamperProtectedPackage(targetPackage),
                    onRequestBiometric = {
                        showPinFallback = false
                        launchBiometricPrompt()
                    },
                    onShowPin = { showPinFallback = true },
                    onVerifyPin = { enteredPin ->
                        scope.launch {
                            when (val result = repo.verifyPin(enteredPin)) {
                                is PinVerificationResult.Success -> {
                                    pinError = null
                                    authMethod = AccessEventType.UNLOCKED_PIN
                                    isParentVerified = true
                                }
                                is PinVerificationResult.Failed -> {
                                    pinError = "Incorrect PIN. ${result.attemptsRemaining} attempts before cooldown."
                                }
                                is PinVerificationResult.LockedOut -> {
                                    pinError = "Too many attempts. Try again in ${result.remainingSeconds}s."
                                }
                                PinVerificationResult.NotConfigured -> {
                                    pinError = "Parent PIN not configured."
                                }
                            }
                        }
                    },
                    onGrantDuration = { minutes ->
                        scope.launch {
                            repo.grantTemporaryAccess(targetPackage, minutes, authMethod)
                            repo.launchApp(targetPackage)
                            finish()
                        }
                    },
                    onApprovePermanently = {
                        scope.launch {
                            repo.setAppRestricted(targetPackage, false)
                            repo.grantTemporaryAccess(targetPackage, 0, authMethod)
                            repo.launchApp(targetPackage)
                            finish()
                        }
                    },
                    onReturnHome = {
                        GuardianServiceHelper.launchDeviceHome(this@AppBlockActivity)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun AppBlockScreen(
    targetPackage: String,
    targetAppName: String,
    reason: BlockReason,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    biometricAvailable: Boolean,
    showPinFallback: Boolean,
    pinError: String?,
    biometricMessage: String?,
    isParentVerified: Boolean,
    isTamperTarget: Boolean,
    onRequestBiometric: () -> Unit,
    onShowPin: () -> Unit,
    onVerifyPin: (String) -> Unit,
    onGrantDuration: (Int) -> Unit,
    onApprovePermanently: () -> Unit,
    onReturnHome: () -> Unit
) {
    val subtitle = when (reason) {
        BlockReason.RESTRICTED_BY_PARENT -> "This app requires parent authorization before opening."
        BlockReason.OUTSIDE_SCHEDULE -> "Outside the parent-approved schedule window."
        BlockReason.DAILY_LIMIT_REACHED -> "Today's time limit for this app has been reached."
        BlockReason.SETTINGS_TAMPER_PROTECTION -> "Device settings are protected to prevent changing parental controls."
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(innerPadding)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Surface(
                        modifier = Modifier.size(88.dp),
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (appIcon != null) {
                                Image(
                                    bitmap = appIcon,
                                    contentDescription = targetAppName,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = targetAppName,
                                    modifier = Modifier.size(44.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = if (isParentVerified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isParentVerified) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Text(
                    text = if (isParentVerified) "Parent Verified" else "$targetAppName is Locked",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isParentVerified) "Choose how long to allow access to $targetAppName:" else subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (biometricMessage != null && !isParentVerified) {
                    Text(
                        text = biometricMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                if (isParentVerified) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onGrantDuration(0) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("grant_once_button")
                            ) {
                                Text("Unlock Once (Current Session)")
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(15, 30, 60).forEach { mins ->
                                    FilledTonalButton(
                                        onClick = { onGrantDuration(mins) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("grant_${mins}m_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Timer,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text("${mins}m")
                                    }
                                }
                            }
                            if (!isTamperTarget) {
                                OutlinedButton(
                                    onClick = onApprovePermanently,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("approve_permanent_button")
                                ) {
                                    Text("Approve App Permanently")
                                }
                            }
                        }
                    }
                } else if (showPinFallback) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PinPadOverlay(
                                title = "Enter Parent PIN",
                                errorMessage = pinError,
                                onSubmitPin = onVerifyPin
                            )
                            if (biometricAvailable) {
                                FilledTonalButton(
                                    onClick = onRequestBiometric,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("switch_to_biometric_button")
                                ) {
                                    Icon(Icons.Filled.Fingerprint, contentDescription = null)
                                    Spacer(Modifier.size(8.dp))
                                    Text("Use Biometric Verification")
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (biometricAvailable) {
                            Button(
                                onClick = onRequestBiometric,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("unlock_biometric_button")
                            ) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text("Unlock with Parent Biometrics")
                            }
                        }
                        FilledTonalButton(
                            onClick = onShowPin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("unlock_pin_button")
                        ) {
                            Icon(Icons.Filled.Pin, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Use Parent PIN")
                        }
                    }
                }

                OutlinedButton(
                    onClick = onReturnHome,
                    colors = ButtonDefaults.outlinedButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("return_home_button")
                ) {
                    Icon(Icons.Filled.Home, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Return to Home")
                }
            }
        }
    }
}
