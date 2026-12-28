package com.smarthome.app.ui.screens.sensors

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.*
import com.smarthome.app.ui.theme.*

@Composable
fun SensorsScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onOpenDevice: (DeviceType) -> Unit,
    onClearAlerts: () -> Unit,
    onSimulateTempSpike: () -> Unit,
    onSimulateTempSafeReturn: () -> Unit,
    onSimulateSensorFailure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dht = snapshot.dht11
    val pir = snapshot.pir
    val isConnected = snapshot.connectionState.isConnected
    val isStale = isConnected && snapshot.isSensorStale()
    val dhtOk = isConnected && dht.status == SensorHealth.OK
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var selectedRange by remember { mutableStateOf(ChartTimeRange.ALL) }
    val filteredHistory = remember(snapshot.sensorHistory, selectedRange) {
        selectedRange.filter(snapshot.sensorHistory)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sensors", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        "Updated ${formatRelativeTime(dht.lastUpdatedMillis)} • ${snapshot.dataSource.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                }
                StatusBadge(
                    text = when {
                        !isConnected -> "OFFLINE"
                        isStale -> "STALE"
                        dhtOk -> "DHT11 OK"
                        else -> dht.status.label.uppercase()
                    },
                    color = when {
                        !isConnected || dht.status == SensorHealth.ERROR -> StatusError
                        isStale -> StatusWarning
                        else -> StatusOnline
                    }
                )
            }
        }

        if (!isConnected || dht.status != SensorHealth.OK || isStale) {
            item {
                val msg = when {
                    !isConnected -> "ESP32 disconnected — live DHT11 readings unavailable. Never replaced with simulated values."
                    dht.status == SensorHealth.ERROR -> "DHT11 sensor fault reported — displaying '--' instead of fake readings."
                    isStale -> "Sensor reading is stale (>30s since last successful update)."
                    else -> "DHT11 sensor unavailable."
                }
                ErrorBanner(message = msg, onDismiss = {})
            }
        }

        // Synchronized Live Stats + Min/Max
        item {
            val filteredMinT = filteredHistory.mapNotNull { it.temperatureC }.minOrNull()
            val filteredMaxT = filteredHistory.mapNotNull { it.temperatureC }.maxOrNull()
            val filteredMinH = filteredHistory.mapNotNull { it.humidityPct }.minOrNull()
            val filteredMaxH = filteredHistory.mapNotNull { it.humidityPct }.maxOrNull()

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(
                    title = "Temperature",
                    live = if (dhtOk) TemperatureFormatter.formatInteger(dht.temperatureC, prefs.temperatureUnit) else "--",
                    minMax = "Min ${TemperatureFormatter.formatInteger(filteredMinT, prefs.temperatureUnit)} • Max ${TemperatureFormatter.formatInteger(filteredMaxT, prefs.temperatureUnit)}",
                    accuracy = Dht11State.TEMP_ACCURACY_LABEL,
                    accent = if (dhtOk) primary else StatusError,
                    onClick = { onOpenDevice(DeviceType.DHT11) },
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Humidity",
                    live = if (dhtOk) TemperatureFormatter.formatHumidity(dht.humidityPct) else "--",
                    minMax = "Min ${TemperatureFormatter.formatHumidity(filteredMinH)} • Max ${TemperatureFormatter.formatHumidity(filteredMaxH)}",
                    accuracy = Dht11State.HUMIDITY_ACCURACY_LABEL,
                    accent = if (dhtOk) secondary else StatusError,
                    onClick = { onOpenDevice(DeviceType.DHT11) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // PIR live card
        item {
            val pirOk = isConnected && pir.status == SensorHealth.OK
            val active = pirOk && pir.motionDetected == true
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = if (!pirOk) StatusError else if (active) StatusMotion else secondary,
                glowing = active,
                onClick = { onOpenDevice(DeviceType.PIR) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Sensors, contentDescription = null, tint = if (!pirOk) StatusError else if (active) StatusMotion else secondary)
                        Column {
                            Text(prefs.pirName, style = MaterialTheme.typography.titleMedium, color = onSurface)
                            Text("Last motion: ${formatRelativeTime(pir.lastMotionMillis)}", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                        }
                    }
                    StatusBadge(
                        text = when {
                            !isConnected -> "DISCONNECTED"
                            !pirOk -> pir.status.label.uppercase()
                            active -> "MOTION"
                            else -> "CLEAR"
                        },
                        color = if (!pirOk) StatusError else if (active) StatusMotion else StatusOnline
                    )
                }
            }
        }

        // Time range filter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("History Range", style = MaterialTheme.typography.labelLarge, color = onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ChartTimeRange.entries) { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            label = { Text(range.label) }
                        )
                    }
                }
            }
        }

        // Temperature Chart
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val tempSeries = filteredHistory.mapNotNull { pt ->
                    pt.temperatureC?.let { pt.timestampMillis to TemperatureFormatter.convert(it, prefs.temperatureUnit) }
                }
                InteractiveSensorChart(
                    title = "Temperature (${prefs.temperatureUnit.symbol})",
                    values = tempSeries,
                    unitSuffix = prefs.temperatureUnit.symbol,
                    accentColor = primary,
                    liveValue = if (dhtOk) dht.temperatureC?.let { TemperatureFormatter.convert(it, prefs.temperatureUnit) } else null,
                    threshold = TemperatureFormatter.convert(dht.highTempThresholdC, prefs.temperatureUnit),
                    errorMessage = if (!dhtOk) "Sensor offline or faulted" else null
                )
            }
        }

        // Humidity Chart
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val humSeries = filteredHistory.mapNotNull { pt ->
                    pt.humidityPct?.let { pt.timestampMillis to it }
                }
                InteractiveSensorChart(
                    title = "Humidity (%RH)",
                    values = humSeries,
                    unitSuffix = "%",
                    accentColor = secondary,
                    liveValue = if (dhtOk) dht.humidityPct else null,
                    threshold = dht.highHumidityThresholdPct,
                    errorMessage = if (!dhtOk) "Sensor offline or faulted" else null
                )
            }
        }

        // Mock-only sensor testing buttons
        if (snapshot.dataSource == DataSource.MOCK) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sensor Test Triggers (Mock Mode)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onSimulateTempSpike, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                                Text("Temp Spike", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = onSimulateTempSafeReturn, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                                Text("Safe Temp", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = onSimulateSensorFailure, modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                                Text("DHT Fault", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Alert History
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Alert History (${snapshot.alerts.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                if (snapshot.alerts.isNotEmpty()) {
                    TextButton(onClick = onClearAlerts) { Text("Clear") }
                }
            }
        }

        if (snapshot.alerts.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Rounded.NotificationsNone,
                        title = "No alerts recorded",
                        subtitle = "Threshold warnings, motion events, and connection alerts will appear here."
                    )
                }
            }
        } else {
            items(snapshot.alerts, key = { it.id }) { alert ->
                val color = when (alert.severity) {
                    AlertSeverity.CRITICAL -> StatusError
                    AlertSeverity.WARNING -> StatusWarning
                    AlertSeverity.INFO -> primary
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = color, contentPadding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatusBadge(text = alert.code, color = color)
                            Text(formatClockTime(alert.timestampMillis), style = MaterialTheme.typography.labelSmall, color = onSurfaceVariant)
                        }
                        Text(alert.message, style = MaterialTheme.typography.bodyMedium, color = onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    live: String,
    minMax: String,
    accuracy: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, accentColor = accent, glowing = true, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(live, style = MaterialTheme.typography.displaySmall, color = accent)
            Text(minMax, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(accuracy, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
