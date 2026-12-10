package com.oledmusicbridge.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oledmusicbridge.app.ui.theme.BridgeColors
import com.oledmusicbridge.app.ui.viewmodel.BridgeUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: BridgeUiState,
    onSelectBaudRate: (Int) -> Unit,
    onSelectUpdateInterval: (Long) -> Unit,
    onSelectMusicApp: (String?) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onToggleTestMode: (Boolean) -> Unit,
    onSelectSamplePreset: (com.oledmusicbridge.app.model.SampleTrackPreset) -> Unit
) {
    val baudOptions = listOf(9600, 19200, 38400, 57600, 115200)
    val intervalOptions = listOf(500L, 1000L, 1500L, 2000L)

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Test Mode & OLED Preview
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
            border = BorderStroke(1.dp, BridgeColors.BorderNavy)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sample Test Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = BridgeColors.TextPrimary
                        )
                        Text(
                            text = "Stream sample track packets to Arduino without a music app",
                            style = MaterialTheme.typography.bodySmall,
                            color = BridgeColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = uiState.testModeEnabled,
                        onCheckedChange = onToggleTestMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BridgeColors.VoidBlack,
                            checkedTrackColor = BridgeColors.CyanAccent
                        )
                    )
                }

                if (uiState.testModeEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.samplePresets.forEach { preset ->
                            val selected = uiState.nowPlaying.title == preset.title
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSamplePreset(preset) },
                                label = {
                                    Text(
                                        text = preset.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BridgeColors.ElectricBlue,
                                    selectedLabelColor = androidx.compose.ui.graphics.Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Serial & Cadence Settings
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
            border = BorderStroke(1.dp, BridgeColors.BorderNavy)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "USB Serial & Timing",
                    style = MaterialTheme.typography.titleMedium,
                    color = BridgeColors.TextPrimary
                )

                Text(
                    text = "Serial Baud Rate (must match Arduino Serial.begin)",
                    style = MaterialTheme.typography.bodySmall,
                    color = BridgeColors.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    baudOptions.forEach { baud ->
                        FilterChip(
                            selected = uiState.settings.baudRate == baud,
                            onClick = { onSelectBaudRate(baud) },
                            label = { Text("$baud") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BridgeColors.ElectricBlue,
                                selectedLabelColor = androidx.compose.ui.graphics.Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = BridgeColors.BorderNavy)

                Text(
                    text = "Update Interval",
                    style = MaterialTheme.typography.bodySmall,
                    color = BridgeColors.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    intervalOptions.forEach { interval ->
                        FilterChip(
                            selected = uiState.settings.updateIntervalMs == interval,
                            onClick = { onSelectUpdateInterval(interval) },
                            label = { Text("${interval / 1000.0}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BridgeColors.ElectricBlue,
                                selectedLabelColor = androidx.compose.ui.graphics.Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = BridgeColors.BorderNavy)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Automatic USB Connection",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BridgeColors.TextPrimary
                        )
                        Text(
                            text = "Auto-connect & reconnect when Arduino Uno R3 attaches",
                            style = MaterialTheme.typography.bodySmall,
                            color = BridgeColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = uiState.settings.autoConnectUsb,
                        onCheckedChange = onToggleAutoConnect,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BridgeColors.VoidBlack,
                            checkedTrackColor = BridgeColors.CyanAccent
                        )
                    )
                }
            }
        }

        // Detected Music Apps Picker
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
            border = BorderStroke(1.dp, BridgeColors.BorderNavy)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Detected Music Applications",
                    style = MaterialTheme.typography.titleMedium,
                    color = BridgeColors.TextPrimary
                )
                Text(
                    text = "Select a specific third-party player or keep Auto to follow whichever app is playing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BridgeColors.TextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMusicApp(null) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = uiState.settings.selectedAppPackage == null,
                        onClick = { onSelectMusicApp(null) },
                        colors = RadioButtonDefaults.colors(selectedColor = BridgeColors.CyanAccent)
                    )
                    Column {
                        Text(
                            text = "Auto (Any Active Player)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BridgeColors.TextPrimary
                        )
                        Text(
                            text = "Works with all third-party Android media notifications",
                            style = MaterialTheme.typography.bodySmall,
                            color = BridgeColors.TextMuted
                        )
                    }
                }

                if (uiState.detectedApps.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BridgeColors.DeepNavy,
                        border = BorderStroke(1.dp, BridgeColors.BorderNavy)
                    ) {
                        Text(
                            text = "No third-party music sessions detected yet. Play a track in any music app and it will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BridgeColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    uiState.detectedApps.forEach { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectMusicApp(app.packageName) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.settings.selectedAppPackage == app.packageName,
                                onClick = { onSelectMusicApp(app.packageName) },
                                colors = RadioButtonDefaults.colors(selectedColor = BridgeColors.CyanAccent)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (app.isPlaying) "${app.appName} (Playing)" else app.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BridgeColors.TextPrimary
                                )
                                Text(
                                    text = app.lastTrackSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BridgeColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Local Wire Packet Log
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
            border = BorderStroke(1.dp, BridgeColors.BorderNavy)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Local USB Serial Packets",
                    style = MaterialTheme.typography.titleMedium,
                    color = BridgeColors.TextPrimary
                )
                if (uiState.protocolLogs.isEmpty()) {
                    Text(
                        text = "Packets will appear here as track updates are serialized.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BridgeColors.TextMuted
                    )
                } else {
                    uiState.protocolLogs.take(6).forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BridgeColors.DeepNavy
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${entry.timestampFormatted} · ${if (entry.deliveredOverUsb) "SENT USB" else "PREVIEW ONLY"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (entry.deliveredOverUsb) BridgeColors.EmeraldActive else BridgeColors.TextMuted
                                )
                                Text(
                                    text = entry.payload,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = BridgeColors.CyanSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
