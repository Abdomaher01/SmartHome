package com.smarthome.app.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Connects directly to the ESP32 Access Point (Mode B) using Android's
 * WifiNetworkSpecifier API (Android 10+). Does not assume internet access.
 */
class Esp32ApWifiConnector(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun requestApConnection(ssid: String, password: String, onAvailable: () -> Unit) {
        if (ssid.isBlank()) {
            _statusMessage.value = "Enter the ESP32 hotspot SSID first."
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _statusMessage.value = "On Android 9 and lower, please join '$ssid' from Android Wi-Fi settings."
            return
        }

        release()
        _statusMessage.value = "Requesting connection to $ssid..."

        val specifierBuilder = WifiNetworkSpecifier.Builder().setSsid(ssid.trim())
        if (password.isNotEmpty()) {
            specifierBuilder.setWpa2Passphrase(password)
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            // Crucial: ESP32 SoftAP does NOT provide internet access
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifierBuilder.build())
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                connectivityManager.bindProcessToNetwork(network)
                _statusMessage.value = "Connected directly to $ssid (local AP, no internet)."
                onAvailable()
            }

            override fun onUnavailable() {
                _statusMessage.value = "Could not connect to $ssid. Ensure the ESP32 AP is powered on."
            }

            override fun onLost(network: Network) {
                connectivityManager.bindProcessToNetwork(null)
                _statusMessage.value = "Lost connection to $ssid."
            }
        }
        activeCallback = callback
        runCatching {
            connectivityManager.requestNetwork(request, callback)
        }.onFailure { ex ->
            _statusMessage.value = ex.message ?: "Wi-Fi request failed."
        }
    }

    fun release() {
        val cb = activeCallback ?: return
        activeCallback = null
        runCatching {
            connectivityManager.bindProcessToNetwork(null)
            connectivityManager.unregisterNetworkCallback(cb)
        }
    }
}
