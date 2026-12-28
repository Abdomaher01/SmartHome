package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.ErrorBanner
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.components.formatRelativeTime
import com.smarthome.app.ui.theme.StatusError
import com.smarthome.app.ui.theme.StatusMuted
import com.smarthome.app.ui.theme.StatusOnline
import com.smarthome.app.ui.theme.StatusWarning

/**
 * Independent ON/OFF control screen for the Toshiba ceiling fan.
 * IMPORTANT: No electronic speed slider is exposed. Speed remains controlled
 * exclusively by the existing 5-speed rotary regulator.
 */
@Composable
fun FanDetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSetFan: (Boolean, Int?) -> Unit,
    onClearOverride: () -> Unit,
    onSaveMeta: (String, String) -> Unit,
    onSimulateWallSwitch: () -> Unit
) {
    val fan = snapshot.fan
    val isConnected = snapshot.connectionState.isConnected
    val displayState = DeviceDisplayState.resolve(isConnected, fan.isPending, fan.isOn)
    val relayCap = snapshot.capabilities.fanMotorRatedRelay
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var nameInput by remember(prefs.fanName) { mutableStateOf(prefs.fanName) }
    var autoOffMinutes by remember(fan.autoOffSeconds) { mutableStateOf(fan.autoOffSeconds / 60) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.fanName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        // Critical hardware safety notice
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = StatusWarning, glowing = relayCap != CapabilityStatus.SUPPORTED) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Hardware Notice — ON/OFF Control Only", style = MaterialTheme.typography.titleSmall, color = StatusWarning)
                        Text(FanState.SPEED_REGULATOR_NOTE, style = MaterialTheme.typography.bodySmall, color = onSurface)
                        Text(FanState.MOTOR_RELAY_WARNING, style = MaterialTheme.typography.bodySmall, color = onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        StatusBadge(
                            text = "Motor-rated relay: ${relayCap.label}",
                            color = when (relayCap) {
                                CapabilityStatus.SUPPORTED -> StatusOnline
                                CapabilityStatus.NOT_SUPPORTED -> StatusError
                                CapabilityStatus.UNKNOWN -> StatusWarning
                            }
                        )
                    }
                }
            }
        }

        fan.lastError?.let { err ->
            item { ErrorBanner(message = err, onDismiss = {}) }
        }

        // Main ON/OFF control card
        item {
            val isOn = displayState == DeviceDisplayState.ON
            val accent = when (displayState) {
                DeviceDisplayState.ON -> secondary
                DeviceDisplayState.PENDING -> StatusWarning
                DeviceDisplayState.DISCONNECTED -> StatusError
                else -> StatusMuted
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent, glowing = isOn) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    StatusBadge(
                        text = "Last command: ${fan.source.label}",
                        color = if (fan.source == RelaySource.WALL_SWITCH) MaterialTheme.colorScheme.tertiary else secondary
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledIconButton(
                        onClick = { onSetFan(!(fan.isOn == true), autoOffMinutes * 60) },
                        enabled = !fan.isPending && isConnected,
                        modifier = Modifier.size(96.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isOn) secondary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isOn) MaterialTheme.colorScheme.onSecondary else onSurface
                        )
                    ) {
                        if (fan.isPending) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp, color = secondary)
                        } else {
                            Icon(Icons.Rounded.Air, contentDescription = "Toggle Ceiling Fan", modifier = Modifier.size(44.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "FAN: ${displayState.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Last updated ${formatRelativeTime(fan.lastChangedMillis)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                    if (snapshot.isFanOverrideActive()) {
                        Spacer(Modifier.height(10.dp))
                        StatusBadge(text = "Manual override active — automation paused", color = StatusWarning)
                        TextButton(onClick = onClearOverride) { Text("Clear Override Now") }
                    }
                    if (snapshot.dataSource == DataSource.MOCK) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onSimulateWallSwitch) {
                            Text("Simulate Fan Wall Switch")
                        }
                    }
                }
            }
        }

        // Auto-off timer
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Automatic Shutdown Timer", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    Text(
                        if (autoOffMinutes == 0) "Disabled"
                        else "Turns fan off after $autoOffMinutes min",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0, 15, 30, 60, 120)) { min ->
                            FilterChip(
                                selected = autoOffMinutes == min,
                                onClick = { autoOffMinutes = min },
                                label = { Text(if (min == 0) "Off" else "${min}m") }
                            )
                        }
                    }
                    Button(
                        onClick = { onSetFan(fan.isOn ?: false, autoOffMinutes * 60) },
                        enabled = isConnected
                    ) { Text("Apply Timer to ESP32") }
                }
            }
        }

        // Customize name
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Customize Device", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { onSaveMeta(nameInput.trim().ifEmpty { DeviceType.FAN.defaultName }, prefs.fanIconKey) }) {
                        Text("Save Name")
                    }
                }
            }
        }
    }
}
