package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.InteractiveSensorChart
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.theme.StatusError
import com.smarthome.app.ui.theme.StatusOnline
import kotlin.math.roundToInt

@Composable
fun Dht11DetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSaveDht11: (
        highTempThresholdC: Double,
        highHumidityThresholdPct: Double,
        tempHysteresisC: Double,
        tempOffsetC: Double,
        humidityOffsetPct: Double,
        alertsEnabled: Boolean
    ) -> Unit,
    onSaveName: (String) -> Unit
) {
    val dht = snapshot.dht11
    val isConnected = snapshot.connectionState.isConnected
    val dhtOk = isConnected && dht.status == SensorHealth.OK
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    // Local threshold state is kept in the user's display unit (°C or °F); it is converted back
    // to °C only at the repository boundary, so the slider matches what the user sees.
    var tempThreshold by remember(dht.highTempThresholdC, prefs.temperatureUnit) {
        mutableStateOf(TemperatureFormatter.convert(dht.highTempThresholdC, prefs.temperatureUnit).toFloat())
    }
    val tempUnit = prefs.temperatureUnit
    var humThreshold by remember(dht.highHumidityThresholdPct) { mutableStateOf(dht.highHumidityThresholdPct.toFloat()) }
    // Hysteresis is a temperature *delta* (1–6 °C). We keep it in °C regardless of the display
    // unit — deltas and absolute temperatures use different conversions, and converting a small
    // delta to °F only produces confusing numbers (e.g. 2 °C → 3.6 °F).
    var hysteresis by remember(dht.tempHysteresisC) { mutableStateOf(dht.tempHysteresisC.toFloat()) }
    var tempOffset by remember(dht.tempOffsetC) { mutableStateOf(dht.tempOffsetC.toFloat()) }
    var humOffset by remember(dht.humidityOffsetPct) { mutableStateOf(dht.humidityOffsetPct.toFloat()) }
    var alertsEnabled by remember(dht.alertsEnabled) { mutableStateOf(dht.alertsEnabled) }
    var nameInput by remember(prefs.dht11Name) { mutableStateOf(prefs.dht11Name) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.dht11Name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = if (dhtOk) primary else StatusError, glowing = dhtOk) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Live DHT11 Readings", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        StatusBadge(
                            text = if (!isConnected) "Disconnected" else dht.status.label,
                            color = if (dhtOk) StatusOnline else StatusError
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (dhtOk) TemperatureFormatter.formatInteger(dht.temperatureC, prefs.temperatureUnit) else "--",
                                style = MaterialTheme.typography.displaySmall,
                                color = if (dhtOk) primary else StatusError
                            )
                            Text(Dht11State.TEMP_ACCURACY_LABEL, style = MaterialTheme.typography.labelSmall, color = onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (dhtOk) TemperatureFormatter.formatHumidity(dht.humidityPct) else "--",
                                style = MaterialTheme.typography.displaySmall,
                                color = if (dhtOk) secondary else StatusError
                            )
                            Text(Dht11State.HUMIDITY_ACCURACY_LABEL, style = MaterialTheme.typography.labelSmall, color = onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val tempSeries = snapshot.sensorHistory.mapNotNull { pt ->
                    pt.temperatureC?.let { pt.timestampMillis to TemperatureFormatter.convert(it, prefs.temperatureUnit) }
                }
                InteractiveSensorChart(
                    title = "Temperature History (${prefs.temperatureUnit.symbol})",
                    values = tempSeries,
                    unitSuffix = prefs.temperatureUnit.symbol,
                    accentColor = primary,
                    liveValue = if (dhtOk) dht.temperatureC?.let { TemperatureFormatter.convert(it, prefs.temperatureUnit) } else null,
                    threshold = tempThreshold.toDouble(),
                    errorMessage = if (!dhtOk) "DHT11 reading unavailable — no simulated values substituted." else null
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val humSeries = snapshot.sensorHistory.mapNotNull { pt ->
                    pt.humidityPct?.let { pt.timestampMillis to it }
                }
                InteractiveSensorChart(
                    title = "Humidity History (%RH)",
                    values = humSeries,
                    unitSuffix = "%",
                    accentColor = secondary,
                    liveValue = if (dhtOk) dht.humidityPct else null,
                    threshold = humThreshold.toDouble(),
                    errorMessage = if (!dhtOk) "DHT11 reading unavailable." else null
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Threshold Alerts", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Switch(checked = alertsEnabled, onCheckedChange = { alertsEnabled = it })
                    }
                    Column {
                        Text(
                            // State is already in the display unit, so a plain integer format is correct here.
                            "High Temp Threshold: ${tempThreshold.roundToInt()}${tempUnit.symbol}",
                            style = MaterialTheme.typography.labelLarge,
                            color = primary
                        )
                        val tempRangeMin = TemperatureFormatter.convert(15.0, tempUnit).toFloat()
                        val tempRangeMax = TemperatureFormatter.convert(50.0, tempUnit).toFloat()
                        Slider(value = tempThreshold, onValueChange = { tempThreshold = it }, valueRange = tempRangeMin..tempRangeMax)
                    }
                    Column {
                        val hysInDisplayUnit = TemperatureFormatter.convertDelta(hysteresis, tempUnit)
                        Text(
                            "Temp Hysteresis: ${hysInDisplayUnit.roundToInt()}${tempUnit.symbol} (clears at ${(tempThreshold - hysInDisplayUnit).roundToInt()}${tempUnit.symbol})",
                            style = MaterialTheme.typography.labelMedium,
                            color = onSurfaceVariant
                        )
                        // Hysteresis is an absolute temperature difference; we keep it in °C on
                        // the wire and just display it in the user's unit.
                        Slider(
                            value = hysteresis,
                            onValueChange = { hysteresis = it },
                            valueRange = 1f..6f,
                            steps = 4
                        )
                    }
                    Column {
                        Text("High Humidity Threshold: ${humThreshold.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = secondary)
                        Slider(value = humThreshold, onValueChange = { humThreshold = it }, valueRange = 30f..90f)
                    }

                    if (snapshot.capabilities.dht11Calibration.isSupported) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Calibration Offsets", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Column {
                            val offsetInDisplayUnit = TemperatureFormatter.convertDelta(tempOffset, tempUnit)
                            Text("Temp Offset: ${if (offsetInDisplayUnit >= 0) "+" else ""}${offsetInDisplayUnit.roundToInt()}${tempUnit.symbol}", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                            Slider(value = tempOffset, onValueChange = { tempOffset = it }, valueRange = -5f..5f, steps = 9)
                        }
                        Column {
                            Text("Humidity Offset: ${if (humOffset >= 0) "+" else ""}${humOffset.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                            Slider(value = humOffset, onValueChange = { humOffset = it }, valueRange = -10f..10f, steps = 19)
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Sensor Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            // State above is in the display unit; convert to the wire unit (°C) at
                            // the boundary so the ESP32 always receives Celsius.
                            onSaveDht11(
                                TemperatureFormatter.convertToCelsius(tempThreshold.toDouble(), tempUnit).roundToInt().toDouble(),
                                humThreshold.roundToInt().toDouble(),
                                hysteresis.roundToInt().toDouble(),
                                tempOffset.roundToInt().toDouble(),
                                humOffset.roundToInt().toDouble(),
                                alertsEnabled
                            )
                            onSaveName(nameInput.trim().ifEmpty { "DHT11 Climate" })
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Thresholds & Calibration") }
                }
            }
        }
    }
}
