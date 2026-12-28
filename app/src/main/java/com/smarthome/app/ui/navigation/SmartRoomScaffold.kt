package com.smarthome.app.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.smarthome.app.domain.model.DeviceType
import com.smarthome.app.ui.screens.automation.AutomationScreen
import com.smarthome.app.ui.screens.connection.ConnectionWizardScreen
import com.smarthome.app.ui.screens.devices.*
import com.smarthome.app.ui.screens.home.HomeScreen
import com.smarthome.app.ui.screens.sensors.SensorsScreen
import com.smarthome.app.ui.screens.settings.SettingsScreen
import com.smarthome.app.ui.viewmodel.SmartRoomViewModel

@Composable
fun SmartRoomRoot(viewModel: SmartRoomViewModel) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val testResult by viewModel.testResultMessage.collectAsStateWithLifecycle()
    val apStatus by viewModel.apStatusMessage.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showChrome = SmartRoomTabs.any { it.route.route == currentRoute }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val useRail = screenWidthDp >= 700

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snapshot.lastActionMessage) {
        snapshot.lastActionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearMessages()
        }
    }

    val navigateTab: (SmartRoomRoute) -> Unit = { route ->
        navController.navigate(route.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            )
    ) {
        // CRITICAL: Explicitly set contentColor = onBackground when containerColor = Transparent,
        // otherwise Compose defaults LocalContentColor to Color.Black!
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChrome && !useRail) {
                    SmartRoomBottomBar(currentRoute = currentRoute, onSelect = navigateTab)
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Spacer(Modifier.height(12.dp))
                        SmartRoomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = SmartRoomRoute.Home.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(SmartRoomRoute.Home.route) {
                        HomeScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            onOpenDevice = { navController.navigate(SmartRoomRoute.DeviceDetail.create(it)) },
                            onOpenConnectionWizard = { navController.navigate(SmartRoomRoute.ConnectionWizard.route) },
                            onToggleLight = { viewModel.setLightState(it) },
                            onToggleFan = { viewModel.setFanState(it) },
                            onToggleOled = { viewModel.updateOled(enabled = it) },
                            onTestBuzzer = { viewModel.testBuzzer() },
                            onToggleBuzzerMute = { viewModel.updateBuzzer(enabled = it) },
                            onRefresh = { viewModel.refreshAll() },
                            onDismissError = { viewModel.clearMessages() },
                            onSimulateLightWallSwitch = { viewModel.simulateLightWallSwitch() },
                            onSimulateFanWallSwitch = { viewModel.simulateFanWallSwitch() },
                            onSimulateMotion = { viewModel.simulateMotionBurst() }
                        )
                    }

                    composable(SmartRoomRoute.Devices.route) {
                        DevicesScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            onOpenDevice = { navController.navigate(SmartRoomRoute.DeviceDetail.create(it)) }
                        )
                    }

                    composable(SmartRoomRoute.Sensors.route) {
                        SensorsScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            onOpenDevice = { navController.navigate(SmartRoomRoute.DeviceDetail.create(it)) },
                            onClearAlerts = { viewModel.clearAlerts() },
                            onSimulateTempSpike = { viewModel.simulateTempSpike() },
                            onSimulateTempSafeReturn = { viewModel.simulateTempSafeReturn() },
                            onSimulateSensorFailure = { viewModel.simulateSensorFailure() }
                        )
                    }

                    composable(SmartRoomRoute.Automation.route) {
                        AutomationScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            onUpsertRule = { viewModel.upsertAutomationRule(it) },
                            onDeleteRule = { viewModel.deleteAutomationRule(it) },
                            onToggleRule = { id, on -> viewModel.toggleAutomationRule(id, on) },
                            onUpdateOverridePolicy = { viewModel.updateManualOverridePolicy(it) },
                            onClearOverride = { viewModel.clearManualOverride(it) }
                        )
                    }

                    composable(SmartRoomRoute.Settings.route) {
                        SettingsScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            onUpdatePrefs = { viewModel.updatePreferences(it) },
                            onOpenConnectionWizard = { navController.navigate(SmartRoomRoute.ConnectionWizard.route) },
                            onSimulateConnectionError = { viewModel.simulateConnectionError() }
                        )
                    }

                    composable(SmartRoomRoute.ConnectionWizard.route) {
                        ConnectionWizardScreen(
                            snapshot = snapshot,
                            prefs = prefs,
                            discoveredDevices = discovered,
                            isDiscovering = isDiscovering,
                            isTesting = isTesting,
                            testResultMessage = testResult,
                            apStatusMessage = apStatus,
                            onBack = { navController.popBackStack() },
                            onConnect = { host, port, mode -> viewModel.connect(host, port, mode) },
                            onDisconnect = { viewModel.disconnect() },
                            onTestConnection = { host, port -> viewModel.testConnection(host, port) },
                            onStartDiscovery = { viewModel.startMdnsDiscovery() },
                            onStopDiscovery = { viewModel.stopMdnsDiscovery() },
                            onConnectAp = { ssid, pass -> viewModel.connectToEsp32Ap(ssid, pass) },
                            onUpdatePrefs = { viewModel.updatePreferences(it) }
                        )
                    }

                    composable(
                        route = SmartRoomRoute.DeviceDetail.route,
                        arguments = listOf(navArgument("type") { type = NavType.StringType })
                    ) { entry ->
                        val type = DeviceType.fromRouteKey(entry.arguments?.getString("type"))
                        Crossfade(targetState = type, label = "deviceDetail") { target ->
                            when (target) {
                                DeviceType.LIGHT -> RelayDetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onSetLight = { on, timer -> viewModel.setLightState(on, timer) },
                                    onClearOverride = { viewModel.clearManualOverride(DeviceType.LIGHT) },
                                    onSaveMeta = { name, icon ->
                                        viewModel.updatePreferences { it.copy(lightName = name, lightIconKey = icon) }
                                    },
                                    onSimulateWallSwitch = { viewModel.simulateLightWallSwitch() }
                                )
                                DeviceType.FAN -> FanDetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onSetFan = { on, timer -> viewModel.setFanState(on, timer) },
                                    onClearOverride = { viewModel.clearManualOverride(DeviceType.FAN) },
                                    onSaveMeta = { name, icon ->
                                        viewModel.updatePreferences { it.copy(fanName = name, fanIconKey = icon) }
                                    },
                                    onSimulateWallSwitch = { viewModel.simulateFanWallSwitch() }
                                )
                                DeviceType.PIR -> PirDetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onSavePir = { cd, auto -> viewModel.updatePirSettings(cd, auto) },
                                    onSavePrefs = { viewModel.updatePreferences(it) },
                                    onSimulateMotion = { viewModel.simulateMotionBurst() }
                                )
                                DeviceType.OLED -> OledDetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onUpdateOled = { en, br, to, lay, st, sh, sm, sw, stm, txt ->
                                        viewModel.updateOled(en, br, to, lay, st, sh, sm, sw, stm, txt)
                                    }
                                )
                                DeviceType.DHT11 -> Dht11DetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onSaveDht11 = { tt, ht, hys, to, ho, al ->
                                        viewModel.updateDht11Settings(tt, ht, hys, to, ho, al)
                                    },
                                    onSaveName = { n -> viewModel.updatePreferences { it.copy(dht11Name = n) } }
                                )
                                DeviceType.BUZZER -> BuzzerDetailScreen(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    onBack = { navController.popBackStack() },
                                    onUpdateBuzzer = { en, pat, dur, vol, trig ->
                                        viewModel.updateBuzzer(en, pat, dur, vol, trig)
                                    },
                                    onTestBuzzer = { viewModel.testBuzzer() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartRoomBottomBar(
    currentRoute: String?,
    onSelect: (SmartRoomRoute) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        SmartRoomTabs.forEach { tab ->
            val selected = currentRoute == tab.route.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                )
            )
        }
    }
}
