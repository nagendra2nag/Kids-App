package com.example.ui.parent

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.auth.BiometricAuthenticator
import com.example.auth.BiometricAvailability
import com.example.data.local.AccessEventEntity
import com.example.data.local.AccessEventType
import com.example.service.GuardianServiceHelper
import com.example.ui.GuardianUiState
import com.example.ui.components.AccessibilityDisclosureDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OverviewTab(
    uiState: GuardianUiState,
    onToggleProtection: (Boolean) -> Unit,
    onAcceptAccessibilityDisclosure: () -> Unit,
    onNavigateToApps: () -> Unit
) {
    val context = LocalContext.current
    var showDisclosureDialog by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* handled silently; notification status reflects in OS */ }
    )

    val now = uiState.currentTimeMs
    val approvedCount = uiState.managedApps.count { !it.isRestricted && !it.isSystemProtected }
    val restrictedCount = uiState.managedApps.count { it.isRestricted && !it.isSystemProtected }
    val activeTempCount = uiState.managedApps.count { it.tempUnlockUntilMs > now }
    val blockedCount = uiState.accessEvents.count { it.eventType == AccessEventType.BLOCKED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Master Shield Switch
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (uiState.securityConfig.isProtectionEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
            ),
            shape = RoundedCornerShape(22.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = if (uiState.securityConfig.isProtectionEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.securityConfig.isProtectionEnabled) {
                            "Guardian Protection Active"
                        } else {
                            "Guardian Protection Paused"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Signed in as ${uiState.securityConfig.parentName.ifBlank { "Parent" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.securityConfig.isProtectionEnabled,
                    onCheckedChange = onToggleProtection,
                    modifier = Modifier.testTag("master_protection_switch")
                )
            }
        }

        // Metrics Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                label = "Approved",
                value = approvedCount.toString(),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                label = "Restricted",
                value = restrictedCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                label = "Temp Unlocked",
                value = activeTempCount.toString(),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                label = "Blocked Events",
                value = blockedCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        // System Enforcement Permissions
        Text(
            text = "Device Enforcement Setup",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccessibilityNew,
                        contentDescription = null,
                        tint = if (uiState.serviceStatus.accessibilityEnabled) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Real-Time App Lock (Accessibility)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (uiState.serviceStatus.accessibilityEnabled) {
                                "Enabled — instantly blocks restricted app launches."
                            } else {
                                "Required to intercept restricted apps outside Kids App Guardian."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = { showDisclosureDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enable_accessibility_button")
                ) {
                    Text(
                        if (uiState.serviceStatus.accessibilityEnabled) {
                            "Manage Accessibility Service"
                        } else {
                            "Enable Real-Time App Lock"
                        }
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.QueryStats,
                        contentDescription = null,
                        tint = if (uiState.serviceStatus.usageStatsGranted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Usage Stats & Daily Limits", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (uiState.serviceStatus.usageStatsGranted) {
                                "Granted — daily usage timers & fallback monitor active."
                            } else {
                                "Grant Usage Access to enforce daily app time limits."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { GuardianServiceHelper.openUsageAccessSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_usage_access_button")
                    ) {
                        Text(if (uiState.serviceStatus.usageStatsGranted) "Usage Settings" else "Grant Usage Access")
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("request_notifications_button")
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Alerts")
                        }
                    }
                }
            }
        }

        FilledTonalButton(
            onClick = onNavigateToApps,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("overview_manage_apps_button")
        ) {
            Text("Select Apps to Restrict or Approve")
        }
    }

    if (showDisclosureDialog) {
        AccessibilityDisclosureDialog(
            onAcceptAndOpenSettings = {
                showDisclosureDialog = false
                onAcceptAccessibilityDisclosure()
            },
            onDismiss = { showDisclosureDialog = false }
        )
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AccessHistoryTab(
    events: List<AccessEventEntity>,
    onClearHistory: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Access & Auth History (${events.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (events.isNotEmpty()) {
                TextButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.testTag("clear_history_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Clear")
                }
            }
        }

        if (events.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "No access events recorded yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(events, key = { it.id }) { event ->
                    val (icon, tint) = when (event.eventType) {
                        AccessEventType.BLOCKED,
                        AccessEventType.SCHEDULE_BLOCKED,
                        AccessEventType.DAILY_LIMIT_BLOCKED -> Icons.Filled.Block to MaterialTheme.colorScheme.error
                        AccessEventType.UNLOCKED_BIOMETRIC -> Icons.Filled.Fingerprint to MaterialTheme.colorScheme.secondary
                        AccessEventType.UNLOCKED_PIN -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.secondary
                        AccessEventType.TEMP_GRANT_STARTED -> Icons.Filled.Timer to MaterialTheme.colorScheme.tertiary
                        AccessEventType.TEMP_GRANT_EXPIRED -> Icons.Filled.Lock to MaterialTheme.colorScheme.primary
                        AccessEventType.PIN_FAILED -> Icons.Filled.Warning to MaterialTheme.colorScheme.error
                        AccessEventType.SETTINGS_CHANGED -> Icons.Filled.Settings to MaterialTheme.colorScheme.primary
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = tint.copy(alpha = 0.14f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.appName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = event.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = dateFormat.format(Date(event.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Access History?") },
            text = { Text("All recorded unlock attempts and rule changes will be removed from local storage.") },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SecuritySettingsTab(
    uiState: GuardianUiState,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLockSettingsApp: (Boolean) -> Unit,
    onUpdatePin: (newPin: String, confirmPin: String, onSuccess: () -> Unit) -> Unit,
    onRecoverPin: (answer: String, newPin: String, confirmPin: String, onSuccess: () -> Unit) -> Unit,
    onClearAuthError: () -> Unit
) {
    val context = LocalContext.current
    val biometricStatus = remember { BiometricAuthenticator.checkAvailability(context) }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Biometric Parent Auth", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (biometricStatus) {
                            BiometricAvailability.AVAILABLE -> "Uses Android BiometricPrompt; zero biometric data stored."
                            BiometricAvailability.NONE_ENROLLED -> "Enroll biometrics in Android Settings to enable."
                            BiometricAvailability.UNAVAILABLE -> "Biometric hardware unavailable on this device."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.securityConfig.biometricEnabled,
                    onCheckedChange = onToggleBiometric,
                    enabled = biometricStatus == BiometricAvailability.AVAILABLE,
                    modifier = Modifier.testTag("settings_biometric_switch")
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Protect Device Settings", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Requires parent unlock before opening Android Settings or Package Installer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.securityConfig.lockSettingsApp,
                    onCheckedChange = onToggleLockSettingsApp,
                    modifier = Modifier.testTag("settings_tamper_lock_switch")
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Password, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Parent PIN & Recovery", style = MaterialTheme.typography.titleMedium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            onClearAuthError()
                            showChangePinDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("change_pin_button")
                    ) {
                        Text("Change PIN")
                    }
                    OutlinedButton(
                        onClick = {
                            onClearAuthError()
                            showRecoveryDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_recovery_button")
                    ) {
                        Text("Reset via Recovery")
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Security Boundaries & Limitations", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "• Standard user-installed parental apps cannot block Android Safe Mode, ADB debugging, or hardware factory reset without Enterprise Device Owner provisioning.\n" +
                        "• If OEM battery savers terminate background services, re-enable Accessibility Service or exempt Kids App Guardian from battery optimization.\n" +
                        "• PIN hashes use PBKDF2-HMAC-SHA256 encrypted via Android Keystore AES-256-GCM.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showChangePinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Change Parent PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) newPin = it },
                        label = { Text("New PIN (4–8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) confirmPin = it },
                        label = { Text("Confirm New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    uiState.authError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePin(newPin, confirmPin) { showChangePinDialog = false }
                }) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRecoveryDialog) {
        var answer by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text("Recover Parent PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = uiState.securityConfig.recoveryQuestion.ifBlank { "Recovery Question" },
                        style = MaterialTheme.typography.labelLarge
                    )
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it },
                        label = { Text("Recovery Answer") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) newPin = it },
                        label = { Text("New PIN (4–8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) confirmPin = it },
                        label = { Text("Confirm New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    uiState.authError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRecoverPin(answer, newPin, confirmPin) { showRecoveryDialog = false }
                }) { Text("Reset PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryDialog = false }) { Text("Cancel") }
            }
        )
    }
}
