package com.smarthome.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.smarthome.app.domain.model.DeviceType

sealed class SmartRoomRoute(val route: String) {
    data object Home : SmartRoomRoute("home")
    data object Devices : SmartRoomRoute("devices")
    data object Sensors : SmartRoomRoute("sensors")
    data object Automation : SmartRoomRoute("automation")
    data object Settings : SmartRoomRoute("settings")
    data object ConnectionWizard : SmartRoomRoute("connection_wizard")
    data object DeviceDetail : SmartRoomRoute("device/{type}") {
        fun create(type: DeviceType): String = "device/${type.routeKey}"
    }
}

data class TopLevelTab(
    val route: SmartRoomRoute,
    val label: String,
    val icon: ImageVector
)

val SmartRoomTabs = listOf(
    TopLevelTab(SmartRoomRoute.Home, "Home", Icons.Rounded.SpaceDashboard),
    TopLevelTab(SmartRoomRoute.Devices, "Devices", Icons.Rounded.Memory),
    TopLevelTab(SmartRoomRoute.Sensors, "Sensors", Icons.Rounded.ShowChart),
    TopLevelTab(SmartRoomRoute.Automation, "Auto", Icons.Rounded.AutoAwesome),
    TopLevelTab(SmartRoomRoute.Settings, "Settings", Icons.Rounded.Tune)
)
