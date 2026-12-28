package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.AppPreferences
import com.smarthome.app.domain.model.DataSource
import com.smarthome.app.domain.model.SensorHealth
import com.smarthome.app.domain.model.SmartRoomSnapshot
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.components.formatClockTime
import com.smarthome.app.ui.components.formatRelativeTime
import com.smarthome.app.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun PirDetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSavePir: (cooldownSeconds: Int, automationEnabled: Boolean) -> Unit,
    onSavePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
    onSimulateMotion: () -> Unit
) {
    val pir = snapshot.pir
    val isConnected = snapshot.connectionState.isConnected
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var cooldown by remember(pir.cooldownSeconds) { mutableStateOf(pir.cooldownSeconds.toFloat()) }
    var automationEnabled by remember(pir.automationEnabled) { mutableStateOf(pir.automationEnabled) }
    var nameInput by remember(prefs.pirName) { mutableStateOf(prefs.pirName) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.pirName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        item {
            val active = isConnected && pir.status == SensorHealth.OK && pir.motionDetected == true
            val accent = when {
                !isConnected || pir.status != SensorHealth.OK -> StatusError
                active -> StatusMotion
                else -> MaterialTheme.colorScheme.secondary
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent, glowing = active) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp))
                    Text(
                        when {
                            !isConnected -> "DISCONNECTED"
                            pir.status != SensorHealth.OK -> pir.status.label.uppercase()
                            pir.motionDetected == true -> "MOTION DETECTED"
                            pir.motionDetected == false -> "ROOM CLEAR"
                            else -> "UNKNOWN"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent
                    )
                    StatusBadge(text = "Health: ${if (isConnected) pir.status.label else "Disconnected"}", color = if (isConnected && pir.status == SensorHealth.OK) StatusOnline else StatusError)
                    Text("Last motion: ${formatRelativeTime(pir.lastMotionMillis)}", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                    if (snapshot.dataSource == DataSource.MOCK) {
                        OutlinedButton(onClick = onSimulateMotion) { Text("Simulate Motion Event") }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Sensor Settings", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Motion Automation", style = MaterialTheme.typography.bodyLarge, color = onSurface)
                            Text("Allow ESP32 rules triggered by motion", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                        }
                        Switch(checked = automationEnabled, onCheckedChange = { automationEnabled = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Phone Notifications", style = MaterialTheme.typography.bodyLarge, color = onSurface)
                            Text("Runs on Android when app is available", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.motionNotificationsEnabled,
                            onCheckedChange = { enabled -> onSavePrefs { it.copy(motionNotificationsEnabled = enabled) } }
                        )
                    }
                    Column {
                        Text("Alert Cooldown: ${cooldown.roundToInt()}s", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Slider(value = cooldown, onValueChange = { cooldown = it }, valueRange = 5f..120f)
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Sensor Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        onSavePir(cooldown.roundToInt(), automationEnabled)
                        onSavePrefs { it.copy(pirName = nameInput.trim().ifEmpty { "PIR Motion" }) }
                    }) { Text("Save PIR Settings") }
                }
            }
        }

        item { Text("Recent Motion History", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground) }

        if (snapshot.motionHistory.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No motion events recorded yet.", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                }
            }
        } else {
            items(snapshot.motionHistory, key = { it.id }) { ev ->
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Motion detected", style = MaterialTheme.typography.bodyLarge, color = onSurface)
                        Text(formatClockTime(ev.timestampMillis), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
