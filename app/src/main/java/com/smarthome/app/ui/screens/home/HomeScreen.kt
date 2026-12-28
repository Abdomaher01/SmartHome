package com.smarthome.app.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.*
import com.smarthome.app.ui.screens.devices.relayIconVector
import com.smarthome.app.ui.theme.*

@Composable
fun HomeScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onOpenDevice: (DeviceType) -> Unit,
    onOpenConnectionWizard: () -> Unit,
    onToggleLight: (Boolean) -> Unit,
    onToggleFan: (Boolean) -> Unit,
    onToggleOled: (Boolean) -> Unit,
    onTestBuzzer: () -> Unit,
    onToggleBuzzerMute: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onSimulateLightWallSwitch: () -> Unit,
    onSimulateFanWallSwitch: () -> Unit,
    onSimulateMotion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vis = prefs.cardVisibility
    val conn = snapshot.connectionState
    val isConnected = conn.isConnected
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SmartRoom",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Updated ${formatRelativeTime(snapshot.lastUpdatedMillis)} • ${snapshot.dataSource.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConnectionStatusPill(
                        connectionState = conn,
                        dataSource = snapshot.dataSource,
                        onClick = onOpenConnectionWizard
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = primary
                        )
                    }
                }
            }
        }

        if (snapshot.dataSource == DataSource.MOCK) {
            item { MockModeBanner(onConfigure = onOpenConnectionWizard) }
        }

        snapshot.lastActionError?.let { err ->
            item { ErrorBanner(message = err, onDismiss = onDismissError) }
        }

        // Connection Telemetry Card
        if (vis.showConnectionDetails) {
            item {
                val accent = connectionColor(conn)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = accent,
                    glowing = conn is ConnectionState.Connected || conn is ConnectionState.Error,
                    onClick = onOpenConnectionWizard
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when (conn) {
                                        is ConnectionState.Connected -> Icons.Rounded.Wifi
                                        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> Icons.Rounded.WifiFind
                                        is ConnectionState.Error, ConnectionState.Disconnected -> Icons.Rounded.WifiOff
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column {
                                    Text(
                                        text = when (conn) {
                                            is ConnectionState.Connected -> conn.deviceName
                                            is ConnectionState.Connecting -> "Connecting to ${conn.host}…"
                                            is ConnectionState.Reconnecting -> "Reconnecting (#${conn.attempt})…"
                                            is ConnectionState.Error -> "ESP32 Connection Error"
                                            ConnectionState.Disconnected -> "ESP32 Disconnected"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = onSurface
                                    )
                                    Text(
                                        text = when (conn) {
                                            is ConnectionState.Connected -> "${conn.mode.label} • ${conn.host}"
                                            is ConnectionState.Error -> conn.message
                                            is ConnectionState.Reconnecting -> conn.lastError ?: "Retrying local WebSocket"
                                            is ConnectionState.Connecting -> conn.mode.label
                                            ConnectionState.Disconnected -> "Tap to configure Wi-Fi or ESP32 hotspot"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onSurfaceVariant
                                    )
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = onSurfaceVariant)
                        }

                        if (conn is ConnectionState.Connected) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricChip(label = "Mode", value = if (conn.mode == ConnectionMode.ESP32_AP) "AP" else "Router")
                                MetricChip(label = "Signal", value = conn.rssi?.let { "$it dBm" } ?: "--")
                                MetricChip(label = "Uptime", value = formatUptime(conn.uptimeSeconds))
                                MetricChip(label = "FW", value = conn.firmwareVersion)
                            }
                        }
                    }
                }
            }
        }

        // Environment Tiles (DHT11 Temperature & Humidity — single source of truth)
        if (vis.showTemperature || vis.showHumidity) {
            item {
                val dht = snapshot.dht11
                val dhtOk = isConnected && dht.status == SensorHealth.OK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (vis.showTemperature) {
                        val tempText = if (dhtOk) TemperatureFormatter.formatInteger(dht.temperatureC, prefs.temperatureUnit) else "--"
                        val overTemp = dhtOk && dht.temperatureC?.let { it > dht.highTempThresholdC } == true
                        TelemetryTile(
                            icon = Icons.Rounded.Thermostat,
                            title = "Temperature",
                            value = tempText,
                            subtitle = when {
                                !isConnected -> "Disconnected"
                                dht.status != SensorHealth.OK -> dht.status.label
                                overTemp -> "Above threshold"
                                else -> Dht11State.TEMP_SPEC_SHORT
                            },
                            accent = when {
                                !dhtOk -> StatusError
                                overTemp -> StatusWarning
                                else -> primary
                            },
                            glowing = overTemp,
                            onClick = { onOpenDevice(DeviceType.DHT11) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (vis.showHumidity) {
                        val humText = if (dhtOk) TemperatureFormatter.formatHumidity(dht.humidityPct) else "--"
                        val overHum = dhtOk && dht.humidityPct?.let { it > dht.highHumidityThresholdPct } == true
                        TelemetryTile(
                            icon = Icons.Rounded.WaterDrop,
                            title = "Humidity",
                            value = humText,
                            subtitle = when {
                                !isConnected -> "Disconnected"
                                dht.status != SensorHealth.OK -> dht.status.label
                                overHum -> "Above threshold"
                                else -> Dht11State.HUMIDITY_SPEC_SHORT
                            },
                            accent = when {
                                !dhtOk -> StatusError
                                overHum -> StatusWarning
                                else -> secondary
                            },
                            glowing = overHum,
                            onClick = { onOpenDevice(DeviceType.DHT11) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Light + Ceiling Fan row (Independent ON/OFF controls!)
        if (vis.showLight || vis.showFan) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (vis.showLight) {
                        val lightDisplay = DeviceDisplayState.resolve(isConnected, snapshot.light.isPending, snapshot.light.isOn)
                        val lightAccent by animateColorAsState(
                            when (lightDisplay) {
                                DeviceDisplayState.ON -> primary
                                DeviceDisplayState.PENDING -> StatusWarning
                                else -> StatusMuted
                            },
                            label = "lightAccent"
                        )
                        TelemetryTile(
                            icon = relayIconVector(prefs.lightIconKey),
                            title = prefs.lightName,
                            value = lightDisplay.label,
                            subtitle = if (isConnected) "By ${snapshot.light.source.label}" else "Offline",
                            accent = lightAccent,
                            glowing = lightDisplay == DeviceDisplayState.ON,
                            onClick = { onOpenDevice(DeviceType.LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (vis.showFan) {
                        val fanDisplay = DeviceDisplayState.resolve(isConnected, snapshot.fan.isPending, snapshot.fan.isOn)
                        val fanAccent by animateColorAsState(
                            when (fanDisplay) {
                                DeviceDisplayState.ON -> secondary
                                DeviceDisplayState.PENDING -> StatusWarning
                                else -> StatusMuted
                            },
                            label = "fanAccent"
                        )
                        TelemetryTile(
                            icon = relayIconVector(prefs.fanIconKey),
                            title = prefs.fanName,
                            value = fanDisplay.label,
                            subtitle = if (isConnected) "5-spd regulator • ${snapshot.fan.source.label}" else "Offline",
                            accent = fanAccent,
                            glowing = fanDisplay == DeviceDisplayState.ON,
                            onClick = { onOpenDevice(DeviceType.FAN) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // PIR + OLED + Buzzer row
        if (vis.showMotion || vis.showOled || vis.showBuzzer) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (vis.showMotion) {
                        val pirOk = isConnected && snapshot.pir.status == SensorHealth.OK
                        val motion = if (pirOk) snapshot.pir.motionDetected else null
                        TelemetryTile(
                            icon = Icons.Rounded.Sensors,
                            title = "PIR",
                            value = when {
                                !isConnected -> "OFFLINE"
                                motion == true -> "MOTION"
                                motion == false -> "CLEAR"
                                else -> "N/A"
                            },
                            subtitle = formatRelativeTime(snapshot.pir.lastMotionMillis),
                            accent = if (motion == true) StatusMotion else secondary,
                            glowing = motion == true,
                            compact = true,
                            onClick = { onOpenDevice(DeviceType.PIR) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (vis.showOled) {
                        val oledDisplay = DeviceDisplayState.resolve(isConnected, snapshot.oled.isPending, snapshot.oled.enabled)
                        TelemetryTile(
                            icon = Icons.Rounded.Tv,
                            title = "OLED",
                            value = oledDisplay.label,
                            subtitle = snapshot.oled.layout.label,
                            accent = if (oledDisplay == DeviceDisplayState.ON) tertiary else StatusMuted,
                            glowing = oledDisplay == DeviceDisplayState.ON,
                            compact = true,
                            onClick = { onOpenDevice(DeviceType.OLED) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (vis.showBuzzer) {
                        val buzzDisplay = when {
                            !isConnected -> "OFFLINE"
                            snapshot.buzzer.active -> "ACTIVE"
                            snapshot.buzzer.enabled == true -> "ARMED"
                            snapshot.buzzer.enabled == false -> "MUTED"
                            else -> "N/A"
                        }
                        TelemetryTile(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Buzzer",
                            value = buzzDisplay,
                            subtitle = snapshot.buzzer.pattern.label,
                            accent = when {
                                snapshot.buzzer.active -> StatusWarning
                                snapshot.buzzer.enabled == true -> primary
                                else -> StatusMuted
                            },
                            glowing = snapshot.buzzer.active,
                            compact = true,
                            onClick = { onOpenDevice(DeviceType.BUZZER) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Quick Controls (Light ON/OFF, Fan ON/OFF, OLED ON/OFF, Buzzer Test/Mute)
        if (vis.showQuickControls) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Quick Controls", style = MaterialTheme.typography.titleMedium, color = onSurface)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val lightOn = snapshot.light.isOn == true
                            FilledTonalButton(
                                onClick = { onToggleLight(!lightOn) },
                                enabled = isConnected && !snapshot.light.isPending,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isConnected && lightOn) primary.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isConnected && lightOn) primary else onSurface
                                )
                            ) {
                                Icon(relayIconVector(prefs.lightIconKey), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (lightOn && isConnected) "Light OFF" else "Light ON")
                            }

                            val fanOn = snapshot.fan.isOn == true
                            FilledTonalButton(
                                onClick = { onToggleFan(!fanOn) },
                                enabled = isConnected && !snapshot.fan.isPending,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isConnected && fanOn) secondary.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isConnected && fanOn) secondary else onSurface
                                )
                            ) {
                                Icon(relayIconVector(prefs.fanIconKey), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (fanOn && isConnected) "Fan OFF" else "Fan ON")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val oledOn = snapshot.oled.enabled == true
                            FilledTonalButton(
                                onClick = { onToggleOled(!oledOn) },
                                enabled = isConnected,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (oledOn && isConnected) "OLED OFF" else "OLED ON")
                            }

                            val buzzerEnabled = snapshot.buzzer.enabled == true
                            OutlinedButton(
                                onClick = { onToggleBuzzerMute(!buzzerEnabled) },
                                enabled = isConnected,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    if (buzzerEnabled) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                                    contentDescription = if (buzzerEnabled) "Mute Buzzer" else "Unmute Buzzer",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            OutlinedButton(
                                onClick = onTestBuzzer,
                                enabled = isConnected,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Test Buzzer", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (snapshot.dataSource == DataSource.MOCK) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Simulation Triggers (Mock Mode Only)", style = MaterialTheme.typography.labelMedium, color = tertiary)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onSimulateLightWallSwitch, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                                    Text("Light Switch", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(onClick = onSimulateFanWallSwitch, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                                    Text("Fan Switch", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(onClick = onSimulateMotion, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                                    Text("PIR Motion", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glowing: Boolean = false,
    compact: Boolean = false
) {
    GlassCard(
        modifier = modifier,
        accentColor = accent,
        glowing = glowing,
        contentPadding = if (compact) 12.dp else 16.dp,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(if (compact) 20.dp else 22.dp))
                Icon(Icons.Rounded.ArrowOutward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                value,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
