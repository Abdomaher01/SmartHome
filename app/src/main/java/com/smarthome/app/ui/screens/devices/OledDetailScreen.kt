package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.theme.NeonCyan
import kotlin.math.roundToInt

@Composable
fun OledDetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onUpdateOled: (
        enabled: Boolean?,
        brightness: Int?,
        timeoutSeconds: Int?,
        layout: OledLayout?,
        showTemperature: Boolean?,
        showHumidity: Boolean?,
        showMotion: Boolean?,
        showWifi: Boolean?,
        showTime: Boolean?,
        customText: String?
    ) -> Unit
) {
    val oled = snapshot.oled
    val caps = snapshot.capabilities
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var enabled by remember(oled.enabled) { mutableStateOf(oled.enabled ?: false) }
    var brightness by remember(oled.brightness) { mutableStateOf(oled.brightness.toFloat()) }
    var timeoutSeconds by remember(oled.timeoutSeconds) { mutableStateOf(oled.timeoutSeconds) }
    var layout by remember(oled.layout) { mutableStateOf(oled.layout) }
    var showTemp by remember(oled.showTemperature) { mutableStateOf(oled.showTemperature) }
    var showHum by remember(oled.showHumidity) { mutableStateOf(oled.showHumidity) }
    var showMotion by remember(oled.showMotion) { mutableStateOf(oled.showMotion) }
    var showWifi by remember(oled.showWifi) { mutableStateOf(oled.showWifi) }
    var showTime by remember(oled.showTime) { mutableStateOf(oled.showTime) }
    var customText by remember(oled.customText) { mutableStateOf(oled.customText) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.oledName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = MaterialTheme.colorScheme.tertiary, glowing = enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("OLED Preview", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black)
                            .border(1.5.dp, if (enabled) NeonCyan.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .padding(14.dp)
                    ) {
                        if (!enabled) {
                            Text("DISPLAY OFF", style = MaterialTheme.typography.labelLarge, color = onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                        } else {
                            val line1 = when (layout) {
                                OledLayout.CUSTOM_TEXT -> customText.ifBlank { "SmartRoom" }
                                OledLayout.ENVIRONMENT -> "TEMP: ${TemperatureFormatter.formatInteger(snapshot.dht11.temperatureC, prefs.temperatureUnit)}"
                                OledLayout.STATUS -> "L:${if (snapshot.light.isOn == true) "ON" else "OFF"} F:${if (snapshot.fan.isOn == true) "ON" else "OFF"}"
                                OledLayout.SUMMARY -> buildList {
                                    if (showTemp) add(TemperatureFormatter.formatInteger(snapshot.dht11.temperatureC, prefs.temperatureUnit))
                                    if (showHum) add(TemperatureFormatter.formatHumidity(snapshot.dht11.humidityPct))
                                }.joinToString("  ")
                            }
                            val line2 = when (layout) {
                                OledLayout.ENVIRONMENT -> "HUM: ${TemperatureFormatter.formatHumidity(snapshot.dht11.humidityPct)}"
                                OledLayout.STATUS -> "WIFI: ${if (snapshot.connectionState.isConnected) "OK" else "--"}"
                                else -> buildList {
                                    if (showMotion) add(if (snapshot.pir.motionDetected == true) "PIR:!" else "PIR:OK")
                                    if (showWifi) add(if (snapshot.connectionState.isConnected) "WIFI:OK" else "WIFI:--")
                                    if (showTime && caps.rtcTime.isSupported) add("12:00")
                                }.joinToString(" ")
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(line1, color = NeonCyan, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                                Text(line2, color = Color(0xFFB3F6FF), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Display Enabled", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }

                    if (caps.oledBrightness.isSupported) {
                        Column {
                            Text("Brightness: ${brightness.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Slider(value = brightness, onValueChange = { brightness = it }, valueRange = 0f..100f)
                        }
                    } else {
                        Text("Brightness: ${caps.oledBrightness.label}", style = MaterialTheme.typography.labelSmall, color = onSurfaceVariant)
                    }

                    Text("Screen Timeout", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0, 15, 30, 60, 120)) { sec ->
                            FilterChip(
                                selected = timeoutSeconds == sec,
                                onClick = { timeoutSeconds = sec },
                                label = { Text(if (sec == 0) "Always On" else "${sec}s") }
                            )
                        }
                    }

                    Text("Layout Mode", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OledLayout.entries) { mode ->
                            FilterChip(
                                selected = layout == mode,
                                onClick = { layout = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Visible Fields", style = MaterialTheme.typography.labelMedium, color = onSurfaceVariant)
                    ToggleRow("Temperature", showTemp) { showTemp = it }
                    ToggleRow("Humidity", showHum) { showHum = it }
                    ToggleRow("Motion Status", showMotion) { showMotion = it }
                    ToggleRow("Wi-Fi Status", showWifi) { showWifi = it }
                    if (caps.rtcTime.isSupported) {
                        ToggleRow("Clock Time (RTC)", showTime) { showTime = it }
                    }

                    if (caps.oledCustomText.isSupported) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { if (it.length <= 32) customText = it },
                            label = { Text("Custom Text (max 32 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            onUpdateOled(
                                enabled,
                                if (caps.oledBrightness.isSupported) brightness.roundToInt() else null,
                                timeoutSeconds,
                                layout,
                                showTemp,
                                showHum,
                                showMotion,
                                showWifi,
                                if (caps.rtcTime.isSupported) showTime else null,
                                if (caps.oledCustomText.isSupported) customText.trim() else null
                            )
                        },
                        enabled = snapshot.connectionState.isConnected,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply to OLED Display") }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
