package com.smarthome.app.ui.screens.automation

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
import com.smarthome.app.domain.automation.AutomationEngine
import com.smarthome.app.domain.model.*
import com.smarthome.app.ui.components.EmptyStateView
import com.smarthome.app.ui.components.ErrorBanner
import com.smarthome.app.ui.components.GlassCard
import com.smarthome.app.ui.components.StatusBadge
import com.smarthome.app.ui.theme.StatusError
import com.smarthome.app.ui.theme.StatusWarning
import java.util.UUID

/**
 * Automation rule builder using a proper inner [Scaffold] with [floatingActionButton]
 * and generous bottom content padding so the New Rule button NEVER overlaps rule cards.
 */
@Composable
fun AutomationScreen(
    snapshot: SmartRoomSnapshot,
    prefs: AppPreferences,
    onUpsertRule: (AutomationRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onUpdateOverridePolicy: (ManualOverridePolicy) -> Unit,
    onClearOverride: (DeviceType) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingRule by remember { mutableStateOf<AutomationRule?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showPolicyDialog by remember { mutableStateOf(false) }

    val conflicts = remember(snapshot.automationRules) {
        AutomationEngine.detectPotentialConflicts(snapshot.automationRules)
    }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingRule = null
                    showEditor = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Rule") },
                containerColor = primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Extra bottom clearance so the last rule card scrolls fully above the FAB
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Automation", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        "Hardware rules execute locally on the ESP32. Phone notifications run on Android.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant
                    )
                }
            }

            // Manual Override Policy card
            item {
                val policy = prefs.manualOverridePolicy
                GlassCard(modifier = Modifier.fillMaxWidth(), onClick = { showPolicyDialog = true }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                                Text("Manual Override Policy", style = MaterialTheme.typography.titleMedium, color = onSurface)
                            }
                            Text("Configure", style = MaterialTheme.typography.labelLarge, color = primary)
                        }
                        Text(
                            "Pauses automation for ${policy.overrideDurationMinutes}m after manual app or wall-switch changes • ${policy.minSwitchIntervalSeconds}s anti-flap cooldown.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceVariant
                        )
                        val lightOverride = snapshot.isLightOverrideActive()
                        val fanOverride = snapshot.isFanOverrideActive()
                        if (lightOverride || fanOverride) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (lightOverride) {
                                    AssistChip(
                                        onClick = { onClearOverride(DeviceType.LIGHT) },
                                        label = { Text("Light override active (tap to clear)") }
                                    )
                                }
                                if (fanOverride) {
                                    AssistChip(
                                        onClick = { onClearOverride(DeviceType.FAN) },
                                        label = { Text("Fan override active (tap to clear)") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Conflict diagnostics banner
            if (conflicts.isNotEmpty()) {
                items(conflicts) { warning ->
                    ErrorBanner(message = warning, onDismiss = {})
                }
            }

            if (snapshot.automationRules.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyStateView(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No automation rules yet",
                            subtitle = "Create a rule like \"If motion detected → Turn Light ON\".",
                            actionLabel = "Create Rule",
                            onAction = {
                                editingRule = null
                                showEditor = true
                            }
                        )
                    }
                }
            } else {
                items(snapshot.automationRules, key = { it.id }) { rule ->
                    val accent = when (rule.execution) {
                        ExecutionLocation.ESP32 -> primary
                        ExecutionLocation.ANDROID_APP -> tertiary
                        ExecutionLocation.CLOUD -> StatusWarning
                    }
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = accent,
                        glowing = rule.enabled,
                        onClick = {
                            editingRule = rule
                            showEditor = true
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(rule.name, style = MaterialTheme.typography.titleMedium, color = onSurface)
                                    Text(rule.summary(prefs.temperatureUnit), style = MaterialTheme.typography.bodyMedium, color = onSurfaceVariant)
                                }
                                Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule.id, it) })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusBadge(text = rule.execution.badgeText, color = accent)
                                    StatusBadge(text = "P${rule.priority}", color = onSurfaceVariant)
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingRule = rule
                                            showEditor = true
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onDeleteRule(rule.id) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = StatusError, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AutomationRuleDialog(
            initial = editingRule,
            onDismiss = { showEditor = false },
            onSave = { rule ->
                onUpsertRule(rule)
                showEditor = false
            }
        )
    }

    if (showPolicyDialog) {
        OverridePolicyDialog(
            initial = prefs.manualOverridePolicy,
            onDismiss = { showPolicyDialog = false },
            onSave = { policy ->
                onUpdateOverridePolicy(policy)
                showPolicyDialog = false
            }
        )
    }
}

@Composable
private fun OverridePolicyDialog(
    initial: ManualOverridePolicy,
    onDismiss: () -> Unit,
    onSave: (ManualOverridePolicy) -> Unit
) {
    var minutes by remember { mutableStateOf(initial.overrideDurationMinutes.toFloat()) }
    var antiFlap by remember { mutableStateOf(initial.minSwitchIntervalSeconds.toFloat()) }
    var respectApp by remember { mutableStateOf(initial.respectAppCommands) }
    var respectWall by remember { mutableStateOf(initial.respectWallSwitch) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Manual Override Policy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Prevents motion/timer rules from unexpectedly fighting your manual light or fan commands.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Override Duration: ${minutes.toInt()} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 0f..60f)
                Text("Anti-Flap Cooldown: ${antiFlap.toInt()}s", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                Slider(value = antiFlap, onValueChange = { antiFlap = it }, valueRange = 5f..60f)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Respect App Commands", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Switch(checked = respectApp, onCheckedChange = { respectApp = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Respect Wall Switch", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Switch(checked = respectWall, onCheckedChange = { respectWall = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    ManualOverridePolicy(
                        overrideDurationMinutes = minutes.toInt(),
                        respectAppCommands = respectApp,
                        respectWallSwitch = respectWall,
                        minSwitchIntervalSeconds = antiFlap.toInt()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AutomationRuleDialog(
    initial: AutomationRule?,
    onDismiss: () -> Unit,
    onSave: (AutomationRule) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var triggerType by remember { mutableStateOf(initial?.triggerType ?: AutomationTriggerType.MOTION_DETECTED) }
    var actionType by remember { mutableStateOf(initial?.actionType ?: AutomationActionType.LIGHT_ON) }
    var thresholdText by remember { mutableStateOf((initial?.thresholdValue ?: 32.0).toInt().toString()) }
    var hysteresisText by remember { mutableStateOf((initial?.hysteresisC ?: 2.0).toInt().toString()) }
    var durationText by remember { mutableStateOf((initial?.durationSeconds ?: 300).toString()) }
    var priorityText by remember { mutableStateOf((initial?.priority ?: 60).toString()) }

    val execution = if (actionType == AutomationActionType.PHONE_NOTIFICATION) {
        ExecutionLocation.ANDROID_APP
    } else {
        ExecutionLocation.ESP32
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text(if (initial == null) "Create Automation" else "Edit Automation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("When (Trigger)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AutomationTriggerType.entries) { t ->
                        FilterChip(
                            selected = triggerType == t,
                            onClick = { triggerType = t },
                            label = { Text(t.label, maxLines = 1) }
                        )
                    }
                }
                if (triggerType.needsThreshold) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text(if (triggerType == AutomationTriggerType.HUMIDITY_ABOVE) "%RH" else "Temp (°C)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (triggerType.needsHysteresis) {
                            OutlinedTextField(
                                value = hysteresisText,
                                onValueChange = { hysteresisText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Hys (°C)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (triggerType.needsDuration) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter(Char::isDigit) },
                        label = { Text("Duration (seconds)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Then (Action)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AutomationActionType.entries) { a ->
                        FilterChip(
                            selected = actionType == a,
                            onClick = { actionType = a },
                            label = { Text(a.label, maxLines = 1) }
                        )
                    }
                }
                OutlinedTextField(
                    value = priorityText,
                    onValueChange = { priorityText = it.filter(Char::isDigit) },
                    label = { Text("Priority (1–100, higher wins conflicts)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StatusBadge(
                    text = execution.label,
                    color = if (execution == ExecutionLocation.ESP32) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    AutomationRule(
                        id = initial?.id ?: "rule-${UUID.randomUUID().toString().take(8)}",
                        name = name.trim().ifEmpty { "${triggerType.label} → ${actionType.label}" },
                        enabled = initial?.enabled ?: true,
                        triggerType = triggerType,
                        thresholdValue = if (triggerType.needsThreshold) thresholdText.toDoubleOrNull() ?: 32.0 else null,
                        hysteresisC = if (triggerType.needsHysteresis) hysteresisText.toDoubleOrNull() ?: 2.0 else null,
                        durationSeconds = if (triggerType.needsDuration) durationText.toIntOrNull() ?: 300 else null,
                        actionType = actionType,
                        execution = execution,
                        priority = (priorityText.toIntOrNull() ?: 60).coerceIn(1, 100)
                    )
                )
            }) { Text("Save Rule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
