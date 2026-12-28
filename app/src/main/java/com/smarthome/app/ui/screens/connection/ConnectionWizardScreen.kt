package com.smarthome.app.ui.screens.connection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.smarthome.app.domain.model.*
import com.smarthome.app.domain.validation.InputValidators
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.components.connectionColor
import com.smarthome.app.ui.theme.StatusError
import com.smarthome.app.ui.theme.StatusOnline
import com.smarthome.app.ui.theme.StatusWarning

@Composable
fun ConnectionWizardScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    discoveredDevices: List<DiscoveredDevice>,
    isDiscovering: Boolean,
    isTesting: Boolean,
    testResultMessage: String?,
    apStatusMessage: String?,
    onBack: () -> Unit,
    onConnect: (String, Int, ConnectionMode) -> Unit,
    onDisconnect: () -> Unit,
    onTestConnection: (String, Int) -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectAp: (String, String) -> Unit,
    onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    var selectedMode by remember(prefs.connectionMode) { mutableStateOf(prefs.connectionMode) }
    var hostInput by remember(prefs.esp32Host) { mutableStateOf(prefs.esp32Host) }
    var portInput by remember(prefs.esp32Port) { mutableStateOf(prefs.esp32Port.toString()) }
    var apSsid by remember(prefs.esp32ApSsid) { mutableStateOf(prefs.esp32ApSsid) }
    var apPass by remember(prefs.esp32ApPassword) { mutableStateOf(prefs.esp32ApPassword) }

    val hostError = InputValidators.validateHost(hostInput)
    val portInt = portInput.toIntOrNull() ?: 80
    val portError = InputValidators.validatePort(portInt)

    DisposableEffect(Unit) { onDispose { onStopDiscovery() } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = onSurface)
                }
                Column {
                    Text("Connection Wizard", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    Text("Local Wi-Fi • No cloud or broker required", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                }
            }
        }

        item {
            val accent = connectionColor(snapshot.connectionState)
            GlassCard(modifier = Modifier.fillMaxWidth(), accentColor = accent, glowing = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(snapshot.connectionState.statusLabel, style = MaterialTheme.typography.titleMedium, color = accent)
                        Text(
                            if (prefs.mockModeEnabled) "Mock Mode is ON — switch to Live Mode below to connect to ESP32"
                            else "Target: ${if (prefs.connectionMode == ConnectionMode.ESP32_AP) "192.168.4.1" else "${prefs.esp32Host}:${prefs.esp32Port}"} • API v1.1.0",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant
                        )
                    }
                    if (snapshot.connectionState.isConnected) {
                        OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live ESP32 Mode", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Text("Turn off Mock Mode to communicate with real hardware", style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                    }
                    Switch(
                        checked = !prefs.mockModeEnabled,
                        onCheckedChange = { live -> onUpdatePrefs { it.copy(mockModeEnabled = !live) } }
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ConnectionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(if (mode == ConnectionMode.SAME_ROUTER) "Router (Preferred)" else "ESP32 AP (Fallback)") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (selectedMode == ConnectionMode.SAME_ROUTER) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Mode A: Same Wi-Fi Router", style = MaterialTheme.typography.titleMedium, color = onSurface)
                        Text(
                            "1. Connect phone and ESP32 to the same Wi-Fi.\n2. Enter the ESP32 IP or smartroom.local (mDNS).\n3. Test and save.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("ESP32 IP or Hostname") },
                            placeholder = { Text("smartroom.local or 192.168.1.50") },
                            isError = hostError != null,
                            supportingText = hostError?.let { { Text(it) } },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter(Char::isDigit) },
                            label = { Text("HTTP/WS Port") },
                            isError = portError != null,
                            supportingText = portError?.let { { Text(it) } },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onTestConnection(hostInput, portInt) },
                                enabled = hostError == null && portError == null && !isTesting,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (isTesting) "Testing…" else "Test") }
                            Button(
                                onClick = { onConnect(hostInput, portInt, ConnectionMode.SAME_ROUTER) },
                                enabled = hostError == null && portError == null,
                                modifier = Modifier.weight(1f)
                            ) { Text("Connect & Save") }
                        }
                        testResultMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = if (msg.startsWith("✓")) StatusOnline else StatusError)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-Reconnect WebSocket", style = MaterialTheme.typography.bodyLarge, color = onSurface)
                            Switch(checked = prefs.autoReconnect, onCheckedChange = { enabled -> onUpdatePrefs { it.copy(autoReconnect = enabled) } })
                        }
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("mDNS Discovery (smartroom.local)", style = MaterialTheme.typography.titleMedium, color = onSurface)
                            FilledTonalButton(onClick = { if (isDiscovering) onStopDiscovery() else onStartDiscovery() }) {
                                Text(if (isDiscovering) "Stop" else "Scan")
                            }
                        }
                        if (discoveredDevices.isEmpty()) {
                            Text(
                                if (isDiscovering) "Scanning local network for _http._tcp…"
                                else "Tap Scan to search for SmartRoom ESP32 controllers on your LAN.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = onSurfaceVariant
                            )
                        } else {
                            discoveredDevices.forEach { dev ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(dev.serviceName, style = MaterialTheme.typography.bodyLarge, color = onSurface)
                                        Text("${dev.host}:${dev.port}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    }
                                    TextButton(onClick = {
                                        hostInput = dev.host
                                        portInput = dev.port.toString()
                                    }) { Text("Use") }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Mode B: ESP32 Hotspot", style = MaterialTheme.typography.titleMedium, color = onSurface)
                            StatusBadge(text = "No Internet", color = StatusWarning)
                        }
                        Text(
                            "Fallback direct mode when no home router is available.\nDefault ESP32 SoftAP gateway: 192.168.4.1.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant
                        )
                        OutlinedTextField(value = apSsid, onValueChange = { apSsid = it }, label = { Text("ESP32 AP SSID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = apPass,
                            onValueChange = { apPass = it },
                            label = { Text("Password (optional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = { onConnectAp(apSsid, apPass) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Connect to ESP32 Access Point")
                        }
                        apStatusMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
