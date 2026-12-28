package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.components.formatRelativeTime
import com.smarthome.app.ui.theme.*

@Composable
fun DevicesScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onOpenDevice: (DeviceType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = snapshot.connectionState.isConnected
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Devices", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "6 hardware modules • ${snapshot.dataSource.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Room Light
        item {
            val state = DeviceDisplayState.resolve(isConnected, snapshot.light.isPending, snapshot.light.isOn)
            DeviceListCard(
                icon = relayIconVector(prefs.lightIconKey),
                title = prefs.lightName,
                subtitle = "Last by ${snapshot.light.source.label} • ${formatRelativeTime(snapshot.light.lastChangedMillis)}",
                health = if (isConnected) "Online" else "Disconnected",
                badgeText = state.label,
                accent = when (state) {
                    DeviceDisplayState.ON -> primary
                    DeviceDisplayState.PENDING -> StatusWarning
                    DeviceDisplayState.DISCONNECTED -> StatusError
                    else -> StatusMuted
                },
                onClick = { onOpenDevice(DeviceType.LIGHT) }
            )
        }

        // 2. Ceiling Fan (Toshiba 5-speed rotary regulator + ON/OFF only)
        item {
            val state = DeviceDisplayState.resolve(isConnected, snapshot.fan.isPending, snapshot.fan.isOn)
            val relayCap = snapshot.capabilities.fanMotorRatedRelay
            DeviceListCard(
                icon = relayIconVector(prefs.fanIconKey),
                title = prefs.fanName,
                subtitle = "ON/OFF only (5-speed regulator) • ${formatRelativeTime(snapshot.fan.lastChangedMillis)}",
                health = if (!isConnected) "Disconnected" else "Motor relay: ${relayCap.label}",
                badgeText = state.label,
                accent = when (state) {
                    DeviceDisplayState.ON -> secondary
                    DeviceDisplayState.PENDING -> StatusWarning
                    DeviceDisplayState.DISCONNECTED -> StatusError
                    else -> StatusMuted
                },
                onClick = { onOpenDevice(DeviceType.FAN) }
            )
        }

        // 3. PIR Motion Sensor
        item {
            val pirOk = isConnected && snapshot.pir.status == SensorHealth.OK
            val badge = when {
                !isConnected -> "DISCONNECTED"
                !pirOk -> snapshot.pir.status.label.uppercase()
                snapshot.pir.motionDetected == true -> "MOTION"
                snapshot.pir.motionDetected == false -> "CLEAR"
                else -> "UNKNOWN"
            }
            DeviceListCard(
                icon = Icons.Rounded.Sensors,
                title = prefs.pirName,
                subtitle = "Cooldown ${snapshot.pir.cooldownSeconds}s • Last: ${formatRelativeTime(snapshot.pir.lastMotionMillis)}",
                health = if (isConnected) snapshot.pir.status.label else "Disconnected",
                badgeText = badge,
                accent = when {
                    !isConnected || !pirOk -> StatusError
                    snapshot.pir.motionDetected == true -> StatusMotion
                    else -> secondary
                },
                onClick = { onOpenDevice(DeviceType.PIR) }
            )
        }

        // 4. OLED Display
        item {
            val state = DeviceDisplayState.resolve(isConnected, snapshot.oled.isPending, snapshot.oled.enabled)
            DeviceListCard(
                icon = Icons.Rounded.Tv,
                title = prefs.oledName,
                subtitle = "Layout: ${snapshot.oled.layout.label} • Timeout ${snapshot.oled.timeoutSeconds}s",
                health = if (isConnected) formatRelativeTime(snapshot.oled.lastUpdatedMillis) else "Disconnected",
                badgeText = state.label,
                accent = if (state == DeviceDisplayState.ON) tertiary else if (!isConnected) StatusError else StatusMuted,
                onClick = { onOpenDevice(DeviceType.OLED) }
            )
        }

        // 5. DHT11 Climate Sensor
        item {
            val dhtOk = isConnected && snapshot.dht11.status == SensorHealth.OK
            val temp = if (dhtOk) TemperatureFormatter.formatInteger(snapshot.dht11.temperatureC, prefs.temperatureUnit) else "--"
            val hum = if (dhtOk) TemperatureFormatter.formatHumidity(snapshot.dht11.humidityPct) else "--"
            DeviceListCard(
                icon = Icons.Rounded.Thermostat,
                title = prefs.dht11Name,
                subtitle = "${Dht11State.TEMP_SPEC_SHORT} • ${formatRelativeTime(snapshot.dht11.lastUpdatedMillis)}",
                health = if (isConnected) snapshot.dht11.status.label else "Disconnected",
                badgeText = if (dhtOk) "$temp • $hum" else if (!isConnected) "DISCONNECTED" else "FAULT",
                accent = if (dhtOk) primary else StatusError,
                onClick = { onOpenDevice(DeviceType.DHT11) }
            )
        }

        // 6. Smart Buzzer
        item {
            val badge = when {
                !isConnected -> "DISCONNECTED"
                snapshot.buzzer.active -> "ACTIVE"
                snapshot.buzzer.enabled == true -> "ARMED"
                snapshot.buzzer.enabled == false -> "MUTED"
                else -> "UNKNOWN"
            }
            DeviceListCard(
                icon = Icons.Rounded.NotificationsActive,
                title = prefs.buzzerName,
                subtitle = "${snapshot.buzzer.pattern.label} • ${snapshot.buzzer.durationMs}ms",
                health = if (isConnected) formatRelativeTime(snapshot.buzzer.lastUpdatedMillis) else "Disconnected",
                badgeText = badge,
                accent = when {
                    !isConnected -> StatusError
                    snapshot.buzzer.active -> StatusWarning
                    snapshot.buzzer.enabled == true -> primary
                    else -> StatusMuted
                },
                onClick = { onOpenDevice(DeviceType.BUZZER) }
            )
        }
    }
}

@Composable
private fun DeviceListCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    health: String,
    badgeText: String,
    accent: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = accent,
        glowing = accent != StatusMuted && accent != StatusError,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(health, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge(text = badgeText, color = accent)
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Configure", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}
