package com.example.ui.parent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ManagedAppEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleAndLimitsSheet(
    app: ManagedAppEntity,
    currentTimeMs: Long,
    onSave: (
        scheduleEnabled: Boolean,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int,
        dailyLimitMinutes: Int
    ) -> Unit,
    onGrantTempAccess: (minutes: Int) -> Unit,
    onRevokeTempAccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var scheduleEnabled by remember(app.packageName) { mutableStateOf(app.scheduleEnabled) }
    var startMinute by remember(app.packageName) { mutableIntStateOf(app.scheduleStartMinute) }
    var endMinute by remember(app.packageName) { mutableIntStateOf(app.scheduleEndMinute) }
    var daysMask by remember(app.packageName) { mutableIntStateOf(app.scheduleDaysMask) }
    var dailyLimitMinutes by remember(app.packageName) { mutableIntStateOf(app.dailyLimitMinutes) }

    val hasActiveTempGrant = app.tempUnlockUntilMs > currentTimeMs
    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "${app.appName} — Access Controls",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Temporary Access Controls
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text("Temporary Access Override", style = MaterialTheme.typography.titleMedium)
                    }
                    if (hasActiveTempGrant) {
                        val minsLeft = ((app.tempUnlockUntilMs - currentTimeMs) / 60_000L).coerceAtLeast(1L)
                        Text(
                            text = "Currently unlocked for $minsLeft more min.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        OutlinedButton(
                            onClick = {
                                onRevokeTempAccess()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("revoke_temp_access_button")
                        ) {
                            Text("Revoke Temporary Access Now")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 30, 60).forEach { mins ->
                                FilledTonalButton(
                                    onClick = {
                                        onGrantTempAccess(mins)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheet_grant_${mins}m_button")
                                ) {
                                    Text("${mins}m")
                                }
                            }
                        }
                    }
                }
            }

            // Schedule Window
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allowed Schedule Window", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (app.isRestricted) {
                                    "Unlocks restricted app only during this window"
                                } else {
                                    "Restricts approved app outside this window"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = scheduleEnabled,
                            onCheckedChange = { scheduleEnabled = it },
                            modifier = Modifier.testTag("schedule_enable_switch")
                        )
                    }

                    if (scheduleEnabled) {
                        TimeStepperRow(
                            label = "Start Time",
                            minutesFromMidnight = startMinute,
                            onChange = { startMinute = it },
                            tagPrefix = "schedule_start"
                        )
                        TimeStepperRow(
                            label = "End Time",
                            minutesFromMidnight = endMinute,
                            onChange = { endMinute = it },
                            tagPrefix = "schedule_end"
                        )
                        Text("Active Days", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            dayLabels.forEachIndexed { idx, label ->
                                val bit = 1 shl idx
                                val selected = (daysMask and bit) != 0
                                FilterChip(
                                    selected = selected,
                                    onClick = { daysMask = daysMask xor bit },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("schedule_day_$label")
                                )
                            }
                        }
                    }
                }
            }

            // Daily Limit
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Daily Time Limit", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (dailyLimitMinutes == 0) {
                            "No daily time cap configured (Used today: ${app.usedTodayMinutes}m)"
                        } else {
                            "Cap: $dailyLimitMinutes min/day (Used today: ${app.usedTodayMinutes}m)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Unlimited", 15 to "15m", 30 to "30m", 60 to "60m", 120 to "2h").forEach { (mins, text) ->
                            FilterChip(
                                selected = dailyLimitMinutes == mins,
                                onClick = { dailyLimitMinutes = mins },
                                label = { Text(text) },
                                modifier = Modifier.testTag("daily_limit_${mins}_chip")
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSave(scheduleEnabled, startMinute, endMinute, daysMask, dailyLimitMinutes)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_schedule_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save Schedule & Time Limit")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TimeStepperRow(
    label: String,
    minutesFromMidnight: Int,
    onChange: (Int) -> Unit,
    tagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onChange((minutesFromMidnight - 30 + 1440) % 1440) },
                modifier = Modifier.testTag("${tagPrefix}_minus")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = formatMinutesOfDay(minutesFromMidnight),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = { onChange((minutesFromMidnight + 30) % 1440) },
                modifier = Modifier.testTag("${tagPrefix}_plus")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase $label")
            }
        }
    }
}

fun formatMinutesOfDay(totalMinutes: Int): String {
    val safe = ((totalMinutes % 1440) + 1440) % 1440
    val h = safe / 60
    val m = safe % 60
    val amPm = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "%d:%02d %s".format(h12, m, amPm)
}
