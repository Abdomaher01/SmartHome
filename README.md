# SmartRoom – ESP32 Smart Room Controller

**SmartRoom** is a futuristic native Android application built with **Kotlin, Jetpack Compose, Material 3, MVVM, OkHttp REST + WebSocket, DataStore, and Navigation Compose** to monitor and control an ESP32-powered smart room directly over local Wi-Fi — **no cloud, no Firebase, no external MQTT broker**.

## Features

- **Home Dashboard**: Live ESP32 connection status (`Connected`, `Connecting`, `Disconnected`, `Reconnecting`, `Error`), Wi-Fi SSID/RSSI/uptime, temperature & humidity, PIR motion, relay, OLED, buzzer, quick controls, and last-update timestamp.
- **Device Control Pages**:
  - **Relay**: ON/OFF with ESP32 confirmation (no fake optimistic state), physical wall-switch synchronization, optional auto-off timer, custom name & icon.
  - **PIR Motion Sensor**: Live motion state, event history, cooldown slider, automation toggle, phone notification toggle, custom name.
  - **OLED Display**: Live pixel preview, enable/disable, brightness (capability-gated), timeout, layout selector, field toggles, custom text.
  - **DHT11 Climate**: Live integer readings clearly labeled with DHT11 accuracy (`±2°C`, `±5%RH`), interactive touch charts, thresholds, calibration offsets.
  - **Buzzer**: Enable/disable, test beep, alert patterns, duration, trigger checkboxes, volume hidden unless reported supported by firmware.
- **Sensors Dashboard**: Real-time readouts, min/max tracking, interactive Compose Canvas charts with threshold lines, and alert history.
- **Visual Automation Builder**: Create, edit, toggle, and delete rules; clearly separates **ESP32-executed local rules** from **Android phone notifications**.
- **Connection Wizard**:
  - **Mode A (Same Router)**: Manual IP, `smartroom.local` mDNS scan (`NsdManager`), connection test, saved host, WebSocket auto-reconnect.
  - **Mode B (ESP32 Hotspot)**: Direct AP connection using Android `WifiNetworkSpecifier` without requiring internet access.
- **Mock Mode**: Clearly labeled simulated telemetry, physical wall-switch flips, motion bursts, and connection-error simulation. In Live mode, missing ESP32 data is never fabricated.
- **Persistent Settings**: Saved automatically with Jetpack DataStore (device names/icons, units °C/°F, theme style, notifications, dashboard card visibility, connection preferences).
- **Responsive Layout**: Bottom navigation bar on phones, navigation rail on wide/tablet screens (`>= 700dp`).

## Architecture

```
com.smarthome.app/
├── domain/        # Pure models, HardwareCapabilities, InputValidators, SmartRoomRepository interface
├── data/          # ESP32 DTOs & JSON codec, OkHttp REST/WS clients, mDNS, AP connector, DataStore, Mock source, StateSyncReducer
└── ui/            # Futuristic dark themes, glassmorphism cards, interactive charts, ViewModel, Navigation & Screens
```

## ESP32 API Contract

The full HTTP REST & WebSocket contract shared between the Android app and the ESP32 firmware is documented in [docs/ESP32_API.md](docs/ESP32_API.md).

Endpoints: `GET /api/status`, `GET /api/sensors`, `GET /api/devices`, `POST /api/relay`, `POST /api/oled`, `POST /api/buzzer`, `POST /api/settings`, `POST /api/automation`, and WebSocket `ws://<host>:80/ws`.

## Required Android Permissions

- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — Local Wi-Fi REST/WebSocket, mDNS discovery, and direct ESP32 AP binding.
- `NEARBY_WIFI_DEVICES` (`neverForLocation`, Android 13+) and `ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION` (`maxSdkVersion="32"`) — Required for ESP32 SoftAP connection.
- `POST_NOTIFICATIONS` (Android 13+) — Motion, threshold, and connection error notifications.

## Build, Test & Install

```powershell
# Run unit tests (JSON serialization, state sync, validation, formatting)
.\gradlew testDebugUnitTest

# Assemble debug APK
.\gradlew assembleDebug

# Install onto a connected device or emulator
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
