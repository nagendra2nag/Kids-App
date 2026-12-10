package com.example.ui.child

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccessEventType
import com.example.data.local.ManagedAppEntity
import com.example.domain.BlockReason
import com.example.ui.GuardianUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.PinPadOverlay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildLauncherScreen(
    uiState: GuardianUiState,
    biometricAvailable: Boolean,
    getAppIcon: (String) -> ImageBitmap?,
    onAppClicked: (
        app: ManagedAppEntity,
        onBlocked: (BlockReason) -> Unit
    ) -> Unit,
    onRequestBiometricForParentDashboard: (onSuccess: () -> Unit, onPinFallback: () -> Unit) -> Unit,
    onVerifyPinForParentDashboard: (String) -> Unit,
    onRequestBiometricForAppUnlock: (
        appName: String,
        onSuccess: () -> Unit,
        onPinFallback: () -> Unit
    ) -> Unit,
    onVerifyPinForAppUnlock: (String, onSuccess: () -> Unit) -> Unit,
    onGrantTempAccessAndLaunch: (packageName: String, durationMinutes: Int, method: AccessEventType) -> Unit,
    onClearAuthError: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showParentAuthSheet by remember { mutableStateOf(false) }
    var pendingBlockedApp by remember { mutableStateOf<Pair<ManagedAppEntity, BlockReason>?>(null) }
    var appUnlockVerifiedMethod by remember { mutableStateOf<AccessEventType?>(null) }
    var showAppPinPad by remember { mutableStateOf(false) }

    val now = uiState.currentTimeMs
    val visibleApps = remember(uiState.managedApps, searchQuery) {
        val filtered = if (searchQuery.isBlank()) {
            uiState.managedApps
        } else {
            uiState.managedApps.filter {
                it.appName.contains(searchQuery, ignoreCase = true)
            }
        }
        filtered.filterNot { it.isSystemProtected }
    }

    val approvedApps = remember(visibleApps, now) {
        visibleApps.filter { !it.isRestricted || it.tempUnlockUntilMs > now }
    }
    val restrictedApps = remember(visibleApps, now) {
        visibleApps.filter { it.isRestricted && it.tempUnlockUntilMs <= now }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                // Header card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (uiState.securityConfig.isProtectionEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Child Safe Launcher",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (uiState.securityConfig.isProtectionEnabled) {
                                    "${approvedApps.size} approved • ${restrictedApps.size} locked"
                                } else {
                                    "Protection paused by parent"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                onClearAuthError()
                                if (biometricAvailable && uiState.securityConfig.biometricEnabled) {
                                    onRequestBiometricForParentDashboard(
                                        { /* handled by caller unlocking parent session */ },
                                        { showParentAuthSheet = true }
                                    )
                                } else {
                                    showParentAuthSheet = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_parent_dashboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Parent")
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("child_search_input")
                )

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "Approved Apps (${approvedApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    if (approvedApps.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyAppsCard(
                                message = "No approved apps match your filter. Ask a parent to approve apps in the Parent Dashboard."
                            )
                        }
                    } else {
                        items(approvedApps, key = { "approved_${it.packageName}" }) { app ->
                            val isTemp = app.tempUnlockUntilMs > now
                            val remainingMin = if (isTemp) {
                                ((app.tempUnlockUntilMs - now) / 60_000L).coerceAtLeast(1L)
                            } else 0L

                            ChildAppTile(
                                app = app,
                                iconBitmap = remember(app.packageName) { getAppIcon(app.packageName) },
                                isTempUnlocked = isTemp,
                                tempRemainingMin = remainingMin,
                                onClick = {
                                    onAppClicked(app) { reason ->
                                        pendingBlockedApp = app to reason
                                        appUnlockVerifiedMethod = null
                                        showAppPinPad = false
                                        onClearAuthError()
                                    }
                                }
                            )
                        }
                    }

                    if (restrictedApps.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Restricted Apps (${restrictedApps.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        items(restrictedApps, key = { "restricted_${it.packageName}" }) { app ->
                            ChildAppTile(
                                app = app,
                                iconBitmap = remember(app.packageName) { getAppIcon(app.packageName) },
                                isTempUnlocked = false,
                                tempRemainingMin = 0L,
                                onClick = {
                                    onAppClicked(app) { reason ->
                                        pendingBlockedApp = app to reason
                                        appUnlockVerifiedMethod = null
                                        showAppPinPad = false
                                        onClearAuthError()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Parent Dashboard PIN Auth Sheet (never exposes PIN)
    if (showParentAuthSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showParentAuthSheet = false
                onClearAuthError()
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PinPadOverlay(
                    title = "Parent Dashboard Access",
                    subtitle = "Enter Parent PIN to manage rules & settings",
                    errorMessage = uiState.authError,
                    onSubmitPin = { entered ->
                        onVerifyPinForParentDashboard(entered)
                    }
                )
                if (biometricAvailable && uiState.securityConfig.biometricEnabled) {
                    TextButton(
                        onClick = {
                            showParentAuthSheet = false
                            onRequestBiometricForParentDashboard({}, { showParentAuthSheet = true })
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Use Biometrics Instead")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Restricted App Unlock Bottom Sheet
    val blockedPair = pendingBlockedApp
    if (blockedPair != null) {
        val (blockedApp, reason) = blockedPair
        ModalBottomSheet(
            onDismissRequest = {
                pendingBlockedApp = null
                appUnlockVerifiedMethod = null
                showAppPinPad = false
                onClearAuthError()
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppIconBadge(
                    appName = blockedApp.appName,
                    iconBitmap = remember(blockedApp.packageName) { getAppIcon(blockedApp.packageName) },
                    isRestricted = true,
                    isTempUnlocked = false,
                    sizeDp = 64
                )

                val verifiedMethod = appUnlockVerifiedMethod
                if (verifiedMethod != null) {
                    Text(
                        text = "Parent Verified for ${blockedApp.appName}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            onGrantTempAccessAndLaunch(blockedApp.packageName, 0, verifiedMethod)
                            pendingBlockedApp = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("child_unlock_once_button")
                    ) {
                        Text("Unlock Once & Open")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 60).forEach { mins ->
                            FilledTonalButton(
                                onClick = {
                                    onGrantTempAccessAndLaunch(blockedApp.packageName, mins, verifiedMethod)
                                    pendingBlockedApp = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("child_grant_${mins}m_button")
                            ) {
                                Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("${mins}m")
                            }
                        }
                    }
                } else if (showAppPinPad) {
                    PinPadOverlay(
                        title = "Unlock ${blockedApp.appName}",
                        subtitle = "Parent PIN required",
                        errorMessage = uiState.authError,
                        onSubmitPin = { enteredPin ->
                            onVerifyPinForAppUnlock(enteredPin) {
                                appUnlockVerifiedMethod = AccessEventType.UNLOCKED_PIN
                            }
                        }
                    )
                } else {
                    Text(
                        text = "${blockedApp.appName} is Locked",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (reason) {
                            BlockReason.OUTSIDE_SCHEDULE -> "Outside the parent-approved schedule."
                            BlockReason.DAILY_LIMIT_REACHED -> "Today's time limit has been reached."
                            else -> "Requires parent biometric or PIN approval."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (biometricAvailable && uiState.securityConfig.biometricEnabled) {
                        Button(
                            onClick = {
                                onRequestBiometricForAppUnlock(
                                    blockedApp.appName,
                                    { appUnlockVerifiedMethod = AccessEventType.UNLOCKED_BIOMETRIC },
                                    { showAppPinPad = true }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("child_unlock_biometric_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Authenticate with Biometrics")
                        }
                    }
                    OutlinedButton(
                        onClick = { showAppPinPad = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("child_unlock_pin_button")
                    ) {
                        Icon(Icons.Filled.Pin, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Use Parent PIN")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ChildAppTile(
    app: ManagedAppEntity,
    iconBitmap: ImageBitmap?,
    isTempUnlocked: Boolean,
    tempRemainingMin: Long,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("child_app_tile_${app.packageName}"),
        colors = CardDefaults.cardColors(
            containerColor = if (app.isRestricted && !isTempUnlocked) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (app.isRestricted) 0.dp else 2.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppIconBadge(
                appName = app.appName,
                iconBitmap = iconBitmap,
                isRestricted = app.isRestricted,
                isTempUnlocked = isTempUnlocked,
                sizeDp = 52
            )
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (isTempUnlocked) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "${tempRemainingMin}m left",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (app.dailyLimitMinutes > 0) {
                Text(
                    text = "${app.usedTodayMinutes}/${app.dailyLimitMinutes}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyAppsCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Apps,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
