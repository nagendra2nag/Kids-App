package com.example.ui.parent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ManagedAppEntity
import com.example.ui.AppFilterMode
import com.example.ui.GuardianUiState
import com.example.ui.components.AppIconBadge

private enum class ParentTab(val label: String) {
    OVERVIEW("Overview"),
    APPS("Apps"),
    HISTORY("History"),
    SECURITY("Security")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentDashboardScreen(
    uiState: GuardianUiState,
    getAppIcon: (String) -> ImageBitmap?,
    onExitToChildMode: () -> Unit,
    onToggleProtection: (Boolean) -> Unit,
    onAcceptAccessibilityDisclosure: () -> Unit,
    onRefreshApps: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterModeChange: (AppFilterMode) -> Unit,
    onTogglePackageSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkRestrict: (Boolean) -> Unit,
    onSetAppRestricted: (packageName: String, restricted: Boolean) -> Unit,
    onGrantTempAccess: (packageName: String, minutes: Int) -> Unit,
    onRevokeTempAccess: (packageName: String) -> Unit,
    onSaveScheduleAndLimit: (
        packageName: String,
        scheduleEnabled: Boolean,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int,
        dailyLimitMinutes: Int
    ) -> Unit,
    onClearHistory: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLockSettingsApp: (Boolean) -> Unit,
    onUpdatePin: (newPin: String, confirmPin: String, onSuccess: () -> Unit) -> Unit,
    onRecoverPin: (answer: String, newPin: String, confirmPin: String, onSuccess: () -> Unit) -> Unit,
    onClearAuthError: () -> Unit,
    onDismissBanner: () -> Unit
) {
    var currentTab by rememberSaveable { mutableStateOf(ParentTab.OVERVIEW) }
    var editingScheduleApp by remember { mutableStateOf<ManagedAppEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissBanner()
        }
    }

    // Pressing Back exits Parent Dashboard and locks the parent session immediately
    BackHandler(enabled = true) {
        onExitToChildMode()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Parent Dashboard", fontWeight = FontWeight.Bold)
                            Text(
                                text = currentTab.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onExitToChildMode,
                            modifier = Modifier.testTag("switch_to_child_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text("Child Mode")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        ParentTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { TabIcon(tab) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("parent_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        ParentTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { TabIcon(tab) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("parent_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (currentTab) {
                            ParentTab.OVERVIEW -> OverviewTab(
                                uiState = uiState,
                                onToggleProtection = onToggleProtection,
                                onAcceptAccessibilityDisclosure = onAcceptAccessibilityDisclosure,
                                onNavigateToApps = { currentTab = ParentTab.APPS }
                            )
                            ParentTab.APPS -> AppsManagementTab(
                                uiState = uiState,
                                getAppIcon = getAppIcon,
                                onRefreshApps = onRefreshApps,
                                onSearchQueryChange = onSearchQueryChange,
                                onFilterModeChange = onFilterModeChange,
                                onTogglePackageSelection = onTogglePackageSelection,
                                onClearSelection = onClearSelection,
                                onBulkRestrict = onBulkRestrict,
                                onSetAppRestricted = onSetAppRestricted,
                                onOpenScheduleSheet = { editingScheduleApp = it }
                            )
                            ParentTab.HISTORY -> AccessHistoryTab(
                                events = uiState.accessEvents,
                                onClearHistory = onClearHistory
                            )
                            ParentTab.SECURITY -> SecuritySettingsTab(
                                uiState = uiState,
                                onToggleBiometric = onToggleBiometric,
                                onToggleLockSettingsApp = onToggleLockSettingsApp,
                                onUpdatePin = onUpdatePin,
                                onRecoverPin = onRecoverPin,
                                onClearAuthError = onClearAuthError
                            )
                        }
                    }
                }
            }
        }
    }

    val scheduleApp = editingScheduleApp
    if (scheduleApp != null) {
        ScheduleAndLimitsSheet(
            app = scheduleApp,
            currentTimeMs = uiState.currentTimeMs,
            onSave = { enabled, startMin, endMin, daysMask, dailyLimit ->
                onSaveScheduleAndLimit(
                    scheduleApp.packageName,
                    enabled,
                    startMin,
                    endMin,
                    daysMask,
                    dailyLimit
                )
            },
            onGrantTempAccess = { mins -> onGrantTempAccess(scheduleApp.packageName, mins) },
            onRevokeTempAccess = { onRevokeTempAccess(scheduleApp.packageName) },
            onDismiss = { editingScheduleApp = null }
        )
    }
}

@Composable
private fun TabIcon(tab: ParentTab) {
    val icon = when (tab) {
        ParentTab.OVERVIEW -> Icons.Filled.Dashboard
        ParentTab.APPS -> Icons.Filled.Apps
        ParentTab.HISTORY -> Icons.Filled.History
        ParentTab.SECURITY -> Icons.Filled.Security
    }
    Icon(icon, contentDescription = tab.label)
}

@Composable
private fun AppsManagementTab(
    uiState: GuardianUiState,
    getAppIcon: (String) -> ImageBitmap?,
    onRefreshApps: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterModeChange: (AppFilterMode) -> Unit,
    onTogglePackageSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkRestrict: (Boolean) -> Unit,
    onSetAppRestricted: (packageName: String, restricted: Boolean) -> Unit,
    onOpenScheduleSheet: (ManagedAppEntity) -> Unit
) {
    val now = uiState.currentTimeMs
    val filteredApps = remember(uiState.managedApps, uiState.searchQuery, uiState.filterMode, now) {
        uiState.managedApps.filter { app ->
            val matchesQuery = uiState.searchQuery.isBlank() ||
                app.appName.contains(uiState.searchQuery, ignoreCase = true) ||
                app.packageName.contains(uiState.searchQuery, ignoreCase = true)
            val matchesFilter = when (uiState.filterMode) {
                AppFilterMode.ALL -> true
                AppFilterMode.APPROVED -> !app.isRestricted
                AppFilterMode.RESTRICTED -> app.isRestricted
                AppFilterMode.TEMP_UNLOCKED -> app.tempUnlockUntilMs > now
            }
            matchesQuery && matchesFilter
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search installed apps") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("parent_app_search")
            )
            IconButton(
                onClick = onRefreshApps,
                modifier = Modifier.testTag("refresh_apps_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh installed apps")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.filterMode == AppFilterMode.ALL,
                onClick = { onFilterModeChange(AppFilterMode.ALL) },
                label = { Text("All (${uiState.managedApps.size})") }
            )
            FilterChip(
                selected = uiState.filterMode == AppFilterMode.APPROVED,
                onClick = { onFilterModeChange(AppFilterMode.APPROVED) },
                label = { Text("Approved") }
            )
            FilterChip(
                selected = uiState.filterMode == AppFilterMode.RESTRICTED,
                onClick = { onFilterModeChange(AppFilterMode.RESTRICTED) },
                label = { Text("Restricted") }
            )
            FilterChip(
                selected = uiState.filterMode == AppFilterMode.TEMP_UNLOCKED,
                onClick = { onFilterModeChange(AppFilterMode.TEMP_UNLOCKED) },
                label = { Text("Temp Unlocked") }
            )
        }

        if (uiState.selectedPackages.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${uiState.selectedPackages.size} selected",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { onBulkRestrict(true) },
                        modifier = Modifier.testTag("bulk_restrict_button")
                    ) { Text("Restrict") }
                    OutlinedButton(
                        onClick = { onBulkRestrict(false) },
                        modifier = Modifier.testTag("bulk_approve_button")
                    ) { Text("Approve") }
                    TextButton(onClick = onClearSelection) { Text("Clear") }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredApps, key = { it.packageName }) { app ->
                val isTemp = app.tempUnlockUntilMs > now
                val isSelected = app.packageName in uiState.selectedPackages

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenScheduleSheet(app) }
                        .testTag("parent_app_row_${app.packageName}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onTogglePackageSelection(app.packageName) },
                            modifier = Modifier.testTag("select_app_checkbox_${app.packageName}")
                        )
                        AppIconBadge(
                            appName = app.appName,
                            iconBitmap = remember(app.packageName) { getAppIcon(app.packageName) },
                            isRestricted = app.isRestricted,
                            isTempUnlocked = isTemp,
                            sizeDp = 46
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildStatusLine(app, isTemp, now),
                                style = MaterialTheme.typography.bodyMedium,
                                color = when {
                                    isTemp -> MaterialTheme.colorScheme.tertiary
                                    app.isRestricted -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.secondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onOpenScheduleSheet(app) },
                            modifier = Modifier.testTag("schedule_app_button_${app.packageName}")
                        ) {
                            Icon(
                                imageVector = if (isTemp) Icons.Filled.Timer else Icons.Filled.Schedule,
                                contentDescription = "Configure schedule and temporary access"
                            )
                        }
                        Switch(
                            checked = app.isRestricted,
                            onCheckedChange = { restricted ->
                                onSetAppRestricted(app.packageName, restricted)
                            },
                            modifier = Modifier.testTag("restrict_switch_${app.packageName}")
                        )
                    }
                }
            }
        }
    }
}

private fun buildStatusLine(app: ManagedAppEntity, isTemp: Boolean, nowMs: Long): String {
    if (isTemp) {
        val minsLeft = ((app.tempUnlockUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)
        return "Temp unlocked • ${minsLeft}m left"
    }
    val parts = mutableListOf<String>()
    parts.add(if (app.isRestricted) "Restricted" else "Approved")
    if (app.scheduleEnabled) {
        parts.add("${formatMinutesOfDay(app.scheduleStartMinute)}–${formatMinutesOfDay(app.scheduleEndMinute)}")
    }
    if (app.dailyLimitMinutes > 0) {
        parts.add("Limit ${app.dailyLimitMinutes}m")
    }
    return parts.joinToString(" • ")
}
