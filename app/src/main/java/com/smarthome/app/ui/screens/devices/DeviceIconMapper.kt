package com.smarthome.app.ui.screens.devices

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.smarthome.app.domain.model.DeviceIconOption

fun relayIconVector(iconKey: String): ImageVector = when (DeviceIconOption.fromKey(iconKey)) {
    DeviceIconOption.POWER -> Icons.Rounded.PowerSettingsNew
    DeviceIconOption.LIGHT -> Icons.Rounded.Lightbulb
    DeviceIconOption.FAN -> Icons.Rounded.Air
    DeviceIconOption.OUTLET -> Icons.Rounded.ElectricalServices
    DeviceIconOption.BED -> Icons.Rounded.Bed
    DeviceIconOption.BOLT -> Icons.Rounded.Bolt
}
