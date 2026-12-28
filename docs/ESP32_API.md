# SmartRoom ESP32 Local Wi-Fi API Contract

**Version:** `1.1.0`  
**Transport:** Local Wi-Fi HTTP REST (`http://<host>:80`) + WebSocket (`ws://<host>:80/ws`)  
**Encoding:** UTF-8 JSON (`Content-Type: application/json`)  
**Source of Truth:** The **ESP32 firmware** is the authoritative source of truth for all hardware states (especially the **Room Light** and **Ceiling Fan** relays, which can also be toggled by physical wall switches).

---

## 0. Hardware Safety & Architecture Notes

Actual SmartRoom hardware:
- **1 × Room Light** (ESP32-controlled relay + physical wall switch)
- **1 × Toshiba Ceiling Fan** with existing **5-speed rotary regulator**
- **1 × ESP32** controller, **DHT11**, **PIR**, **OLED**, **Buzzer**

> **CRITICAL FAN LIMITATION:** The ESP32 controls the ceiling fan **ON/OFF only**. The existing **Toshiba 5-speed rotary regulator** MUST remain responsible for speed control. Do NOT add electronic/PWM fan speed dimming. The fan output MUST drive an appropriately rated **motor-compatible relay or contactor** — never assume a standard light relay is safe for an inductive ceiling-fan motor load. Report `"fanMotorRatedRelay": true` in `capabilities` ONLY after verifying the hardware!

---

## 1. Connection Modes

| Mode | Default Host | Notes |
| --- | --- | --- |
| **Mode A: Same Router (STA)** (preferred) | User-entered IP (e.g., `192.168.1.50`) or `smartroom.local` (mDNS) | Advertise `_http._tcp` with hostname `smartroom` and TXT record `app=smartroom`. |
| **Mode B: ESP32 Access Point (AP)** (fallback) | `192.168.4.1` | ESP32 runs SoftAP (e.g., SSID `SmartRoom-ESP32`). No internet access is assumed. |

### Recommended Timeouts
- HTTP Connect Timeout: `4000 ms`
- HTTP Read/Write Timeout: `5000 ms`
- WebSocket Ping Interval: `15 s`
- WebSocket Reconnect Backoff: `1 s -> 2 s -> 4 s -> 8 s -> 15 s (max)`

---

## 2. Error Response Format

All non-2xx HTTP responses MUST return JSON:

```json
{
  "ok": false,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Invalid autoOffSeconds: must be between 0 and 86400",
    "field": "autoOffSeconds"
  },
  "timestamp": 1735275600
}
```

Standard error codes:
- `VALIDATION_ERROR` (HTTP 400)
- `UNSUPPORTED_FEATURE` (HTTP 400/501)
- `HARDWARE_FAULT` (HTTP 503) — e.g., DHT11 checksum/read failure
- `BUSY` (HTTP 409)
- `NOT_FOUND` (HTTP 404)
- `INTERNAL_ERROR` (HTTP 500)

---

## 3. Tri-State Hardware Capabilities Object

Returned inside `GET /api/status`. **Omitted or `null` fields** are displayed by the Android app as **`Unknown / Not Reported`** — never assumed supported!

```json
{
  "oledBrightness": true,
  "oledCustomText": true,
  "buzzerVolume": false,
  "rtcTime": false,
  "relayAutoOffTimer": true,
  "localAutomation": true,
  "dht11Calibration": true,
  "fanMotorRatedRelay": true,
  "maxAutomationRules": 8
}
```

---

## 4. REST Endpoints

### 4.1 `GET /api/status`
Returns controller health, Wi-Fi info, uptime, capabilities, and firmware metadata.

### 4.2 `GET /api/sensors`
Returns latest live DHT11 & PIR readings.  
**DHT11 spec:** `0–50°C` (`±2°C` accuracy, `1°C` resolution), `20–90%RH` (`±5%RH` accuracy, `1%RH` resolution). On read failure, return `"dhtStatus": "error"` and `null` for `temperature` / `humidity` — NEVER return fake/cached normal numbers.

### 4.3 `GET /api/devices`
Returns the authoritative snapshot for **both** `relay` (Room Light) and `fan` (Ceiling Fan), plus `pir`, `oled`, `dht11`, `buzzer`, `overridePolicy`, and `automation`.

```json
{
  "ok": true,
  "timestamp": 1735275600,
  "relay": {
    "state": true,
    "source": "wall_switch",
    "autoOffSeconds": 0,
    "remainingAutoOffSeconds": 0,
    "lastChangedTimestamp": 1735275520,
    "manualOverrideUntilTimestamp": 1735276420
  },
  "fan": {
    "state": false,
    "source": "app",
    "autoOffSeconds": 0,
    "remainingAutoOffSeconds": 0,
    "lastChangedTimestamp": 1735275400,
    "manualOverrideUntilTimestamp": null
  },
  "pir": { "motion": false, "enabled": true, "status": "ok", "cooldownSeconds": 15, "automationEnabled": true, "lastMotionTimestamp": 1735275410 },
  "oled": { "enabled": true, "brightness": 80, "timeoutSeconds": 60, "layout": "summary", "showTemperature": true, "showHumidity": true, "showMotion": true, "showWifi": true, "showTime": false, "customText": "" },
  "dht11": { "enabled": true, "status": "ok", "temperature": 25.0, "humidity": 49.0, "highTempThresholdC": 32.0, "highHumidityThresholdPct": 75.0, "tempHysteresisC": 2.0, "tempOffsetC": 0.0, "humidityOffsetPct": 0.0, "alertsEnabled": true, "lastUpdatedTimestamp": 1735275600 },
  "buzzer": { "enabled": true, "active": false, "tempAlertActive": false, "pattern": "double_beep", "durationMs": 500, "volume": null, "triggers": ["high_temp"] },
  "overridePolicy": {
    "overrideDurationMinutes": 15,
    "respectAppCommands": true,
    "respectWallSwitch": true,
    "minSwitchIntervalSeconds": 10
  },
  "automation": [
    {
      "id": "rule-motion-light-on",
      "name": "Motion Turns Light On",
      "enabled": true,
      "triggerType": "motion_detected",
      "actionType": "light_on",
      "execution": "esp32",
      "priority": 70
    },
    {
      "id": "rule-no-motion-light-off",
      "name": "No Motion Turns Light Off",
      "enabled": true,
      "triggerType": "no_motion_duration",
      "durationSeconds": 300,
      "actionType": "light_off",
      "execution": "esp32",
      "priority": 60
    },
    {
      "id": "rule-high-temp-buzzer",
      "name": "High Temp Buzzer Alert",
      "enabled": true,
      "triggerType": "temperature_above",
      "thresholdValue": 32.0,
      "hysteresisC": 2.0,
      "actionType": "buzzer_alert",
      "execution": "esp32",
      "priority": 90
    },
    {
      "id": "rule-safe-temp-stop",
      "name": "Safe Temp Stops Alert",
      "enabled": true,
      "triggerType": "temperature_below_safe",
      "thresholdValue": 32.0,
      "hysteresisC": 2.0,
      "actionType": "buzzer_stop",
      "execution": "esp32",
      "priority": 85
    }
  ]
}
```

### 4.4 `POST /api/relay` (Room Light)
```json
{ "device": "light", "state": true, "autoOffSeconds": 0, "commandId": "cmd-8f12a" }
```
(Firmware should accept both `"light"` and `"relay"` for backward compatibility.)

### 4.5 `POST /api/fan` (Ceiling Fan — ON/OFF ONLY)
```json
{ "device": "fan", "state": true, "autoOffSeconds": 0, "commandId": "cmd-9b33c" }
```
Returns the confirmed `fan` state (`ok`, `state`, `source`, `lastChangedTimestamp`, `manualOverrideUntilTimestamp`, `commandId`).

### 4.6 `POST /api/oled`, `POST /api/buzzer`, `POST /api/settings`, `POST /api/automation`
- `POST /api/settings` supports `tempHysteresisC` and `overridePolicy`.
- `POST /api/automation` receives **only** `execution: "esp32"` rules plus `overridePolicy`. Android-only phone notification rules remain on the Android device.

---

## 5. Manual Override & Conflict Resolution Rules (Firmware Requirements)

1. **Manual Override Window:** Whenever a user toggles Light or Fan manually via the app (`source: "app"`) or physical wall switch (`source: "wall_switch"`), set `manualOverrideUntilTimestamp = now + overrideDurationMinutes * 60`. While active, automation rules MUST NOT override that device.
2. **Temperature Hysteresis:** Activate the temp buzzer alert when `temp > highTempThresholdC`. Stop it only when `temp <= (highTempThresholdC - tempHysteresisC)`.
3. **Rule Priority & Anti-Flap:** Execute higher `priority` rules first. If two enabled rules tie with opposite actions, preserve the current state. Enforce `minSwitchIntervalSeconds` between consecutive automated toggles of the same relay.

---

## 6. WebSocket Protocol (`/ws`)

Events:
- `device_state` with `"device": "light"` (or `"relay"`), `"fan"`, `"oled"`, or `"buzzer"`, plus `"source"` and optional `"manualOverrideUntilTimestamp"`.
- `sensor_update` with `temperature`, `humidity`, `motion`, `dhtStatus`, `pirStatus`, `timestamp`.
- `alert`, `status`, `automation_triggered`.
