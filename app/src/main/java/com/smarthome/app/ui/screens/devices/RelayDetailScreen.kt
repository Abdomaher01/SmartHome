package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PowerSettingsNew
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
import com.smarthome.app.ui.theme.StatusWarning

@Composable
fun RelayDetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSetLight: (Boolean, Int?) -> Unit,
    onClearOverride: () -> Unit,
    onSaveMeta: (String, String) -> Unit,
    onSimulateWallSwitch: () -> Unit
) {
    val light = snapshot.light
    val isConnected = snapshot.connectionState.isConnected
    val displayState = DeviceDisplayState.resolve(isConnected, light.isPending, light.isOn)
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var nameInput by remember(prefs.lightName) { mutableStateOf(prefs.lightName) }
    var selectedIcon by remember(prefs.lightIconKey) { mutableStateOf(prefs.lightIconKey) }
    var autoOffMinutes by remember(light.autoOffSeconds) { mutableStateOf(light.autoOffSeconds / 60) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.lightName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        light.lastError?.let { err ->
            item { ErrorBanner(message = err, onDismiss = {}) }
        }

        item {
            val isOn = displayState == DeviceDisplayState.ON
            val accent = when (displayState) {
                DeviceDisplayState.ON -> primary
                DeviceDisplayState.PENDING -> StatusWarning
                DeviceDisplayState.DISCONNECTED -> StatusError
                else -> StatusMuted
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent, glowing = isOn) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    StatusBadge(
                        text = "Last command: ${light.source.label}",
                        color = if (light.source == RelaySource.WALL_SWITCH) MaterialTheme.colorScheme.tertiary else primary
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledIconButton(
                        onClick = { onSetLight(!(light.isOn == true), autoOffMinutes * 60) },
                        enabled = !light.isPending && isConnected,
                        modifier = Modifier.size(96.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isOn) primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isOn) MaterialTheme.colorScheme.onPrimary else onSurface
                        )
                    ) {
                        if (light.isPending) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp, color = primary)
                        } else {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Toggle Room Light", modifier = Modifier.size(44.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "LIGHT: ${displayState.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Last updated ${formatRelativeTime(light.lastChangedMillis)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                    if (snapshot.isLightOverrideActive()) {
                        Spacer(Modifier.height(10.dp))
                        StatusBadge(text = "Manual override active — automation paused", color = StatusWarning)
                        TextButton(onClick = onClearOverride) { Text("Clear Override Now") }
                    }
                    if (snapshot.dataSource == DataSource.MOCK) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onSimulateWallSwitch) {
                            Text("Simulate Physical Wall Switch")
                        }
                    }
                }
            }
        }

        if (snapshot.capabilities.relayAutoOffTimer != CapabilityStatus.NOT_SUPPORTED) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Automatic Shutdown Timer", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Text(
                            if (autoOffMinutes == 0) "Disabled (stays on until turned off)"
                            else "Turns off automatically after $autoOffMinutes min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(0, 5, 15, 30, 60)) { min ->
                                FilterChip(
                                    selected = autoOffMinutes == min,
                                    onClick = { autoOffMinutes = min },
                                    label = { Text(if (min == 0) "Off" else "${min}m") }
                                )
                            }
                        }
                        if (light.remainingAutoOffSeconds > 0) {
                            Text(
                                "Active countdown: ${light.remainingAutoOffSeconds / 60}m ${light.remainingAutoOffSeconds % 60}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = primary
                            )
                        }
                        Button(
                            onClick = { onSetLight(light.isOn ?: false, autoOffMinutes * 60) },
                            enabled = isConnected
                        ) { Text("Apply Timer to ESP32") }
                    }
                }
            }
        }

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
                    Text("Icon", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DeviceIconOption.entries) { opt ->
                            FilterChip(
                                selected = selectedIcon == opt.key,
                                onClick = { selectedIcon = opt.key },
                                label = { Text(opt.label) },
                                leadingIcon = { Icon(relayIconVector(opt.key), contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                    Button(onClick = { onSaveMeta(nameInput.trim().ifEmpty { DeviceType.LIGHT.defaultName }, selectedIcon) }) {
                        Text("Save Appearance")
                    }
                }
            }
        }
    }
}
