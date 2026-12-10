package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun PinPadOverlay(
    title: String,
    subtitle: String? = null,
    errorMessage: String? = null,
    minLength: Int = 4,
    maxLength: Int = 8,
    onSubmitPin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        // Masked dot display — never reveals PIN digits
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            val dotSlots = maxOf(minLength, pin.length).coerceAtMost(maxLength)
            repeat(dotSlots) { index ->
                val filled = index < pin.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("pin_error_text")
            )
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        )
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { digit ->
                    FilledTonalButton(
                        onClick = {
                            if (pin.length < maxLength) pin += digit
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("pin_digit_$digit"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = digit,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = { pin = "" },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("pin_clear_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Clear")
            }
            FilledTonalButton(
                onClick = { if (pin.length < maxLength) pin += "0" },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("pin_digit_0"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "0",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            OutlinedButton(
                onClick = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("pin_backspace_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace"
                )
            }
        }

        Button(
            onClick = {
                val submitted = pin
                pin = ""
                onSubmitPin(submitted)
            },
            enabled = pin.length >= minLength,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("pin_submit_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Verify PIN")
        }
    }
}

@Composable
fun AppIconBadge(
    appName: String,
    iconBitmap: ImageBitmap?,
    isRestricted: Boolean,
    isTempUnlocked: Boolean,
    modifier: Modifier = Modifier,
    sizeDp: Int = 52
) {
    Box(modifier = modifier, contentAlignment = Alignment.BottomEnd) {
        Surface(
            modifier = Modifier.size(sizeDp.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = stringResource(R.string.cd_app_icon, appName),
                        modifier = Modifier
                            .size((sizeDp - 8).dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Apps,
                        contentDescription = stringResource(R.string.cd_app_icon, appName),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size((sizeDp / 2).dp)
                    )
                }
            }
        }

        val badgeColor = when {
            isTempUnlocked -> MaterialTheme.colorScheme.tertiary
            isRestricted -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.secondary
        }
        val badgeIcon = when {
            isTempUnlocked -> Icons.Filled.Timer
            isRestricted -> Icons.Filled.Lock
            else -> Icons.Filled.CheckCircle
        }
        val badgeDesc = when {
            isTempUnlocked -> stringResource(R.string.cd_temp_unlock_badge)
            isRestricted -> stringResource(R.string.cd_locked_badge)
            else -> stringResource(R.string.cd_approved_badge)
        }
        Surface(
            modifier = Modifier.size(20.dp),
            shape = CircleShape,
            color = badgeColor
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = badgeDesc,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onAcceptAndOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Accessibility Service Disclosure",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kids App Guardian uses Android's AccessibilityService API solely to detect when a restricted app moves to the foreground so the parent lock screen can be shown.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Privacy guarantee:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "• Window content retrieval is strictly disabled.\n" +
                        "• No keystrokes, passwords, messages, or screen text are read.\n" +
                        "• All package checks run locally on this device and are never uploaded.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAcceptAndOpenSettings,
                modifier = Modifier.testTag("accept_accessibility_disclosure_button")
            ) {
                Text("Agree & Open Settings")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("decline_accessibility_disclosure_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
