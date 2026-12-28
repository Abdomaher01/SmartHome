package com.smarthome.app.ui.screens.devices

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.theme.StatusWarning
import kotlin.math.roundToInt

@Composable
fun BuzzerDetailScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onUpdateBuzzer: (
        enabled: Boolean?,
        pattern: BuzzerPattern?,
        durationMs: Int?,
        volume: Int?,
        triggers: Set<BuzzerTrigger>?
    ) -> Unit,
    onTestBuzzer: () -> Unit
) {
    val buzzer = snapshot.buzzer
    val caps = snapshot.capabilities
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var enabled by remember(buzzer.enabled) { mutableStateOf(buzzer.enabled ?: false) }
    var pattern by remember(buzzer.pattern) { mutableStateOf(buzzer.pattern) }
    var durationMs by remember(buzzer.durationMs) { mutableStateOf(buzzer.durationMs.toFloat()) }
    var volume by remember(buzzer.volume) { mutableStateOf((buzzer.volume ?: 70).toFloat()) }
    var triggers by remember(buzzer.triggers) { mutableStateOf(buzzer.triggers) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface) }
                Text(prefs.buzzerName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = if (buzzer.active) StatusWarning else MaterialTheme.colorScheme.secondary,
                glowing = buzzer.active
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (enabled) "Buzzer Armed" else "Buzzer Muted", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Text(
                            if (buzzer.active) "Alert active now" else "${pattern.label} • ${durationMs.roundToInt()}ms",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = onTestBuzzer, enabled = snapshot.connectionState.isConnected) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test")
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Alert Pattern", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BuzzerPattern.entries) { p ->
                            FilterChip(selected = pattern == p, onClick = { pattern = p }, label = { Text(p.label) })
                        }
                    }

                    Column {
                        Text("Alert Duration: ${durationMs.roundToInt()} ms", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Slider(value = durationMs, onValueChange = { durationMs = it }, valueRange = 100f..3000f)
                    }

                    if (caps.buzzerVolume.isSupported) {
                        Column {
                            Text("Volume: ${volume.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..100f)
                        }
                    } else {
                        Text(
                            "Volume (PWM): ${caps.buzzerVolume.label} — hidden unless firmware reports PWM support.",
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Trigger Events", style = MaterialTheme.typography.titleMedium, color = onSurface)
                    BuzzerTrigger.entries.forEach { trigger ->
                        val checked = trigger in triggers
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(trigger.label, style = MaterialTheme.typography.bodyLarge, color = onSurface)
                            Switch(
                                checked = checked,
                                onCheckedChange = { isChecked -> triggers = if (isChecked) triggers + trigger else triggers - trigger }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onUpdateBuzzer(
                                enabled,
                                pattern,
                                durationMs.roundToInt(),
                                if (caps.buzzerVolume.isSupported) volume.roundToInt() else null,
                                triggers
                            )
                        },
                        enabled = snapshot.connectionState.isConnected,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Buzzer Configuration") }
                }
            }
        }
    }
}
