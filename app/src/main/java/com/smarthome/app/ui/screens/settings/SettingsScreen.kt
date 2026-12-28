package com.smarthome.app.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.theme.StatusError
import com.smarthome.app.ui.theme.StatusOnline
import com.smarthome.app.ui.theme.StatusWarning

@Composable
fun SettingsScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
    onOpenConnectionWizard: () -> Unit,
    onSimulateConnectionError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingMockModeToggle by remember { mutableStateOf<Boolean?>(null) }
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("Saved locally using Jetpack DataStore", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
            }
        }

        // Data Source / Mock Mode (explicit confirmation required to switch)
        item {
            val isMock = prefs.mockModeEnabled
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = if (isMock) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                glowing = true
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Simulated Mock Mode", style = MaterialTheme.typography.titleMedium, color = onSurface)
                            Text(
                                if (isMock) "SIMULATED data only — not real ESP32 hardware."
                                else "LIVE ESP32 mode — missing readings are never fabricated.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = onSurfaceVariant
                            )
                        }
                        Switch(checked = isMock, onCheckedChange = { target -> pendingMockModeToggle = target })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onOpenConnectionWizard) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Connection Wizard")
                        }
                        if (isMock) {
                            OutlinedButton(onClick = onSimulateConnectionError) {
                                Text("Simulate Error")
                            }
                        }
                    }
                }
            }
        }

        // Connection Summary
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Connection Target", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    Text("Mode: ${prefs.connectionMode.label}", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                    Text(
                        "Address: ${if (prefs.connectionMode == ConnectionMode.ESP32_AP) "192.168.4.1" else "${prefs.esp32Host}:${prefs.esp32Port}"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Theme & Temperature Units
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance & Units", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    Text("Theme Style", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppThemeStyle.entries) { style ->
                            FilterChip(
                                selected = prefs.themeStyle == style,
                                onClick = { onUpdatePrefs { it.copy(themeStyle = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Text("Temperature Unit", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TemperatureUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = prefs.temperatureUnit == unit,
                                onClick = { onUpdatePrefs { it.copy(temperatureUnit = unit) } },
                                label = { Text(unit.label) }
                            )
                        }
                    }
                }
            }
        }

        // Notifications
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Notifications (Runs on Android)", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    SettingSwitch("Enable Notifications", prefs.notificationsEnabled) { v ->
                        onUpdatePrefs { it.copy(notificationsEnabled = v) }
                    }
                    SettingSwitch("Motion Alerts", prefs.motionNotificationsEnabled) { v ->
                        onUpdatePrefs { it.copy(motionNotificationsEnabled = v) }
                    }
                    SettingSwitch("Threshold Alerts", prefs.thresholdNotificationsEnabled) { v ->
                        onUpdatePrefs { it.copy(thresholdNotificationsEnabled = v) }
                    }
                    SettingSwitch("Connection Error Alerts", prefs.connectionErrorNotificationsEnabled) { v ->
                        onUpdatePrefs { it.copy(connectionErrorNotificationsEnabled = v) }
                    }
                }
            }
        }

        // Dashboard Card Visibility
        item {
            val vis = prefs.cardVisibility
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Dashboard Cards", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    SettingSwitch("Connection Details", vis.showConnectionDetails) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showConnectionDetails = v)) } }
                    SettingSwitch("Temperature", vis.showTemperature) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showTemperature = v)) } }
                    SettingSwitch("Humidity", vis.showHumidity) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showHumidity = v)) } }
                    SettingSwitch("Room Light", vis.showLight) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showLight = v)) } }
                    SettingSwitch("Ceiling Fan", vis.showFan) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showFan = v)) } }
                    SettingSwitch("PIR Motion", vis.showMotion) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showMotion = v)) } }
                    SettingSwitch("OLED Display", vis.showOled) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showOled = v)) } }
                    SettingSwitch("Buzzer Status", vis.showBuzzer) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showBuzzer = v)) } }
                    SettingSwitch("Quick Controls", vis.showQuickControls) { v -> onUpdatePrefs { it.copy(cardVisibility = vis.copy(showQuickControls = v)) } }
                }
            }
        }

        // Tri-State ESP32 Firmware Capabilities
        item {
            val caps = snapshot.capabilities
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (caps.isSimulated) "Simulated Capabilities" else "ESP32 Firmware Capabilities",
                            style = MaterialTheme.typography.titleMedium,
                            color = onSurface
                        )
                        StatusBadge(
                            text = if (caps.isSimulated) "MOCK" else if (snapshot.connectionState.isConnected) "LIVE" else "OFFLINE",
                            color = if (caps.isSimulated) MaterialTheme.colorScheme.tertiary else if (snapshot.connectionState.isConnected) StatusOnline else StatusWarning
                        )
                    }
                    if (caps.isSimulated) {
                        Text(
                            "These are simulated values for testing — NOT your actual ESP32 firmware report.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusWarning
                        )
                    }
                    CapabilityLine("OLED Brightness", caps.oledBrightness)
                    CapabilityLine("OLED Custom Text", caps.oledCustomText)
                    CapabilityLine("Buzzer Volume (PWM)", caps.buzzerVolume)
                    CapabilityLine("RTC Clock Time", caps.rtcTime)
                    CapabilityLine("Relay Auto-Off Timer", caps.relayAutoOffTimer)
                    CapabilityLine("Local Automation", caps.localAutomation)
                    CapabilityLine("DHT11 Calibration", caps.dht11Calibration)
                    CapabilityLine("Fan Motor-Rated Relay", caps.fanMotorRatedRelay)
                }
            }
        }
    }

    pendingMockModeToggle?.let { targetMock ->
        AlertDialog(
            onDismissRequest = { pendingMockModeToggle = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(if (targetMock) "Switch to Simulated Mock Mode?" else "Switch to Live ESP32 Mode?") },
            text = {
                Text(
                    if (targetMock) "App will disconnect from any real ESP32 and display clearly labeled simulated telemetry."
                    else "All simulated readings and capabilities will be cleared. Missing ESP32 data will show as Disconnected / Unknown."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePrefs { it.copy(mockModeEnabled = targetMock) }
                    pendingMockModeToggle = null
                }) { Text(if (targetMock) "Enable Mock" else "Switch to Live") }
            },
            dismissButton = {
                TextButton(onClick = { pendingMockModeToggle = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CapabilityLine(label: String, status: CapabilityStatus) {
    val color = when (status) {
        CapabilityStatus.SUPPORTED -> StatusOnline
        CapabilityStatus.NOT_SUPPORTED -> StatusError
        CapabilityStatus.UNKNOWN -> StatusWarning
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}
