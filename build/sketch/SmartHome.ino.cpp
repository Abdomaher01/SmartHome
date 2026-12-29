#include <Arduino.h>
#line 1 "/home/abdo/Projects/SmartHome/SmartHome.ino"
/* SmartRoom ESP32 Arduino sketch.
   Hardware: DHT11 GPIO5, PIR GPIO15, buzzer GPIO26, OLED SDA GPIO18/SCL GPIO19,
   one light relay on GPIO21. No fan output or physical wall-switch inputs.
   GPIO5 and GPIO15 are ESP32 strapping pins; check reset-time levels from attached modules.
   Libraries: ArduinoJson 7, Adafruit DHT sensor, Adafruit GFX, Adafruit SSD1306,
   WebSockets by Markus Sattler. Select ESP32 Dev Module in Arduino IDE.
*/

#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <ArduinoJson.h>
#include <DHT.h>
#include <ESPmDNS.h>
#include <Preferences.h>
#include <WebServer.h>
#include <WebSocketsServer.h>
#include <WiFi.h>
#include <Wire.h>
#include <math.h>

// ---------------- Hardware configuration ----------------
// Light relay GPIO21; other user-specified pins are listed above.
// GPIO5 and GPIO15 are strapping pins; check sensor output levels during reset.
static constexpr uint8_t PIN_LIGHT = 21, PIN_PIR = 15, PIN_DHT = 5;
static constexpr uint8_t PIN_BUZZER = 26;
static constexpr uint8_t PIN_SDA = 18, PIN_SCL = 19;
static constexpr bool RELAY_ACTIVE_HIGH = true, BUZZER_ACTIVE_HIGH = true;
static constexpr uint8_t DHT_TYPE = DHT11;
static constexpr uint8_t OLED_ADDR = 0x3C;
static constexpr char API_TOKEN[] = "change-this-token";
static constexpr char DEFAULT_AP_SSID[] = "SmartRoom_ESP32";
static constexpr char DEFAULT_AP_PASS[] = "RoomSetup123";  // change; WPA2 requires >=8 chars
static constexpr uint32_t WIFI_TRY_MS = 15000, WIFI_RETRY_MS = 30000;
static constexpr size_t MAX_BODY = 1024;

WebServer http(80);
WebSocketsServer ws(81);
Preferences prefs;
DHT dht(PIN_DHT, DHT_TYPE);
Adafruit_SSD1306 oled(128, 64, &Wire, -1);

struct Settings {
  String ssid = "", password = "", apSsid = DEFAULT_AP_SSID, apPassword = DEFAULT_AP_PASS;
  String token = API_TOKEN, greeting = "WELCOME HOME";
  bool apFallback = true, staticIp = false, oledOn = true, pirOn = true, greetOn = true;
  bool alerts = true, tempAlert = true, humidityAlert = true, failureAlert = false;
  bool autoMotionLight = false, autoLightOff = false, motionLightEnabled = true;
  bool light = false, simulated = false, lightInvert = false;
  uint32_t sampleMs = 5000, greetMs = 5000, cooldownMs = 30000, beepMs = 180, silenceMs = 30000;
  uint32_t noMotionMs = 300000, overrideMs = 60000, displayTimeoutMs = 0;
  float tMin = 18, tMax = 30, hMin = 30, hMax = 70, hysteresis = 1;
  String staticAddress = "192.168.1.50", gateway = "192.168.1.1", subnet = "255.255.255.0",
         dns = "8.8.8.8";
} cfg;

bool oledReady = false, dhtValid = false, motion = false, buzzerOn = false, stationStarted = false,
     apStarted = false;
bool networkServicesStarted = false;
bool hasGreeting = false, manualBuzzerTest = false;
uint32_t lastSample = 0, lastDisplay = 0, lastGreeting = 0, lastBeep = 0;
uint32_t motionAt = 0, overrideLightUntil = 0, wifiAttemptAt = 0, lastWifiRetry = 0;
float temperature = NAN, humidity = NAN;
String wifiMode = "offline";
String greetingUntilText = "";

#line 66 "/home/abdo/Projects/SmartHome/SmartHome.ino"
String ipString();
#line 70 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void event(JsonDocument& d);
#line 75 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void eventDevice(const char* name, bool state, const char* source);
#line 83 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setRelay(uint8_t pin, bool state, bool invert);
#line 86 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setLight(bool on, const char* source);
#line 93 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setBuzzer(bool on, const char* why);
#line 104 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool abnormalTemp();
#line 108 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool abnormalHumidity();
#line 111 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool sensorFailure();
#line 115 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void saveSettings();
#line 148 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void loadSettings();
#line 182 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void sendJson(int code, JsonDocument& d);
#line 188 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void error(int code, const char* msg);
#line 194 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool authorized();
#line 200 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool body(JsonDocument& d);
#line 206 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void authGate();
#line 242 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void statusRoute();
#line 267 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void sensorRoute();
#line 281 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void devicesRoute();
#line 290 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void settingsRoute();
#line 295 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void wifiRoute();
#line 303 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setBoolRoute(const char* device);
#line 331 "/home/abdo/Projects/SmartHome/SmartHome.ino"
bool applySettings(JsonDocument& d);
#line 380 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void settingsPost();
#line 395 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void wifiPost();
#line 427 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void automationPost();
#line 430 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void rootRoute();
#line 435 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setupRoutes();
#line 514 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void startAP();
#line 529 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void startNetworkServicesIfReady();
#line 538 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void wifiTick();
#line 584 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void drawDisplay();
#line 620 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void sensorTick();
#line 659 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void alertTick();
#line 683 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void motionTick();
#line 715 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void wsEvent(uint8_t n, WStype_t type, uint8_t* payload, size_t len);
#line 731 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void setup();
#line 756 "/home/abdo/Projects/SmartHome/SmartHome.ino"
void loop();
#line 66 "/home/abdo/Projects/SmartHome/SmartHome.ino"
String ipString() {
  return WiFi.isConnected() ? WiFi.localIP().toString()
                            : (apStarted ? WiFi.softAPIP().toString() : String("0.0.0.0"));
}
void event(JsonDocument& d) {
  String s;
  serializeJson(d, s);
  ws.broadcastTXT(s);
}
void eventDevice(const char* name, bool state, const char* source) {
  JsonDocument j;
  j["type"] = "device_state";
  j["device"] = name;
  j["state"] = state;
  j["source"] = source;
  event(j);
}
void setRelay(uint8_t pin, bool state, bool invert) {
  digitalWrite(pin, (state ^ invert) == RELAY_ACTIVE_HIGH ? HIGH : LOW);
}
void setLight(bool on, const char* source) {
  if (cfg.light == on)
    return;
  cfg.light = on;
  setRelay(PIN_LIGHT, on, cfg.lightInvert);
  eventDevice("light", on, source);
}
void setBuzzer(bool on, const char* why) {
  if (buzzerOn == on)
    return;
  buzzerOn = on;
  digitalWrite(PIN_BUZZER, (on == BUZZER_ACTIVE_HIGH) ? HIGH : LOW);
  JsonDocument j;
  j["type"] = "buzzer";
  j["active"] = on;
  j["reason"] = why;
  event(j);
}
bool abnormalTemp() {
  return dhtValid &&
         (temperature < cfg.tMin - cfg.hysteresis || temperature > cfg.tMax + cfg.hysteresis);
}
bool abnormalHumidity() {
  return dhtValid && (humidity < cfg.hMin - cfg.hysteresis || humidity > cfg.hMax + cfg.hysteresis);
}
bool sensorFailure() {
  return !dhtValid;
}

void saveSettings() {
  prefs.begin("smartroom", false);
  prefs.putString("ssid", cfg.ssid);
  prefs.putString("pass", cfg.password);
  prefs.putString("apssid", cfg.apSsid);
  prefs.putString("appass", cfg.apPassword);
  prefs.putString("token", cfg.token);
  prefs.putString("greet", cfg.greeting);
  prefs.putBool("fallback", cfg.apFallback);
  prefs.putBool("oled", cfg.oledOn);
  prefs.putBool("pir", cfg.pirOn);
  prefs.putBool("greeton", cfg.greetOn);
  prefs.putBool("alerts", cfg.alerts);
  prefs.putBool("ta", cfg.tempAlert);
  prefs.putBool("ha", cfg.humidityAlert);
  prefs.putBool("fa", cfg.failureAlert);
  prefs.putBool("aml", cfg.autoMotionLight);
  prefs.putBool("alo", cfg.autoLightOff);
  prefs.putBool("sim", cfg.simulated);
  prefs.putBool("li", cfg.lightInvert);
  prefs.putUInt("sample", cfg.sampleMs);
  prefs.putUInt("greetms", cfg.greetMs);
  prefs.putUInt("cooldown", cfg.cooldownMs);
  prefs.putUInt("beep", cfg.beepMs);
  prefs.putUInt("silence", cfg.silenceMs);
  prefs.putUInt("nomotion", cfg.noMotionMs);
  prefs.putFloat("tmin", cfg.tMin);
  prefs.putFloat("tmax", cfg.tMax);
  prefs.putFloat("hmin", cfg.hMin);
  prefs.putFloat("hmax", cfg.hMax);
  prefs.putFloat("hyst", cfg.hysteresis);
  prefs.end();
}
void loadSettings() {
  prefs.begin("smartroom", true);
  cfg.ssid = prefs.getString("ssid", cfg.ssid);
  cfg.password = prefs.getString("pass", cfg.password);
  cfg.apSsid = prefs.getString("apssid", cfg.apSsid);
  cfg.apPassword = prefs.getString("appass", cfg.apPassword);
  cfg.token = prefs.getString("token", cfg.token);
  cfg.greeting = prefs.getString("greet", cfg.greeting);
  cfg.apFallback = prefs.getBool("fallback", cfg.apFallback);
  cfg.oledOn = prefs.getBool("oled", cfg.oledOn);
  cfg.pirOn = prefs.getBool("pir", cfg.pirOn);
  cfg.greetOn = prefs.getBool("greeton", cfg.greetOn);
  cfg.alerts = prefs.getBool("alerts", cfg.alerts);
  cfg.tempAlert = prefs.getBool("ta", cfg.tempAlert);
  cfg.humidityAlert = prefs.getBool("ha", cfg.humidityAlert);
  cfg.failureAlert = prefs.getBool("fa", cfg.failureAlert);
  cfg.autoMotionLight = prefs.getBool("aml", cfg.autoMotionLight);
  cfg.autoLightOff = prefs.getBool("alo", cfg.autoLightOff);
  cfg.simulated = prefs.getBool("sim", cfg.simulated);
  cfg.lightInvert = prefs.getBool("li", cfg.lightInvert);
  cfg.sampleMs = prefs.getUInt("sample", cfg.sampleMs);
  cfg.greetMs = prefs.getUInt("greetms", cfg.greetMs);
  cfg.cooldownMs = prefs.getUInt("cooldown", cfg.cooldownMs);
  cfg.beepMs = prefs.getUInt("beep", cfg.beepMs);
  cfg.silenceMs = prefs.getUInt("silence", cfg.silenceMs);
  cfg.noMotionMs = prefs.getUInt("nomotion", cfg.noMotionMs);
  cfg.tMin = prefs.getFloat("tmin", cfg.tMin);
  cfg.tMax = prefs.getFloat("tmax", cfg.tMax);
  cfg.hMin = prefs.getFloat("hmin", cfg.hMin);
  cfg.hMax = prefs.getFloat("hmax", cfg.hMax);
  cfg.hysteresis = prefs.getFloat("hyst", cfg.hysteresis);
  prefs.end();
}

void sendJson(int code, JsonDocument& d) {
  http.sendHeader("Access-Control-Allow-Origin", "*");
  String s;
  serializeJson(d, s);
  http.send(code, "application/json", s);
}
void error(int code, const char* msg) {
  JsonDocument d;
  d["ok"] = false;
  d["error"] = msg;
  sendJson(code, d);
}
bool authorized() {
  if (cfg.token.length() == 0)
    return true;
  String h = http.header("Authorization");
  return h == String("Bearer ") + cfg.token || http.arg("token") == cfg.token;
}
bool body(JsonDocument& d) {
  if (http.hasArg("plain") && http.arg("plain").length() <= MAX_BODY) {
    return deserializeJson(d, http.arg("plain")) == DeserializationError::Ok;
  }
  return false;
}
void authGate() {
  if (!authorized()) {
    error(401, "unauthorized");
    return;
  }
}
void settingsJson(JsonDocument& d, bool secrets = false) {
  d["wifiMode"] = wifiMode;
  d["wifiSsid"] = cfg.ssid;
  d["apSsid"] = cfg.apSsid;
  if (secrets)
    d["wifiPassword"] = cfg.password;
  d["sampleMs"] = cfg.sampleMs;
  d["temperatureMin"] = cfg.tMin;
  d["temperatureMax"] = cfg.tMax;
  d["humidityMin"] = cfg.hMin;
  d["humidityMax"] = cfg.hMax;
  d["hysteresis"] = cfg.hysteresis;
  d["alerts"] = cfg.alerts;
  d["temperatureAlert"] = cfg.tempAlert;
  d["humidityAlert"] = cfg.humidityAlert;
  d["sensorFailureAlert"] = cfg.failureAlert;
  d["pirEnabled"] = cfg.pirOn;
  d["greetingsEnabled"] = cfg.greetOn;
  d["greeting"] = cfg.greeting;
  d["greetingMs"] = cfg.greetMs;
  d["motionCooldownMs"] = cfg.cooldownMs;
  d["oledEnabled"] = cfg.oledOn;
  d["displayTimeoutMs"] = cfg.displayTimeoutMs;
  d["beepMs"] = cfg.beepMs;
  d["silenceMs"] = cfg.silenceMs;
  d["autoMotionLight"] = cfg.autoMotionLight;
  d["autoLightOff"] = cfg.autoLightOff;
  d["noMotionMs"] = cfg.noMotionMs;
  d["simulated"] = cfg.simulated;
}
void statusRoute() {
  JsonDocument d;
  d["ok"] = true;
  JsonObject w = d["wifi"].to<JsonObject>();
  w["connected"] = WiFi.isConnected() || apStarted;
  w["mode"] = wifiMode;
  w["ip"] = ipString();
  JsonObject dev = d["devices"].to<JsonObject>();
  dev["light"] = cfg.light;
  dev["pir"] = cfg.pirOn;
  dev["oled"] = cfg.oledOn;
  dev["buzzer"] = buzzerOn;
  JsonObject s = d["sensors"].to<JsonObject>();
  if (dhtValid) {
    s["temperature"] = temperature;
    s["humidity"] = humidity;
  } else {
    s["temperature"] = nullptr;
    s["humidity"] = nullptr;
  }
  s["valid"] = dhtValid;
  s["motion"] = motion;
  s["simulated"] = cfg.simulated;
  sendJson(200, d);
}
void sensorRoute() {
  JsonDocument d;
  if (dhtValid) {
    d["temperature"] = temperature;
    d["humidity"] = humidity;
  } else {
    d["temperature"] = nullptr;
    d["humidity"] = nullptr;
  }
  d["valid"] = dhtValid;
  d["motion"] = motion;
  d["simulated"] = cfg.simulated;
  sendJson(200, d);
}
void devicesRoute() {
  JsonDocument d;
  d["light"] = cfg.light;
  d["pir"] = cfg.pirOn;
  d["oled"] = cfg.oledOn;
  d["buzzer"] = buzzerOn;
  d["motion"] = motion;
  sendJson(200, d);
}
void settingsRoute() {
  JsonDocument d;
  settingsJson(d);
  sendJson(200, d);
}
void wifiRoute() {
  JsonDocument d;
  d["connected"] = WiFi.isConnected() || apStarted;
  d["mode"] = wifiMode;
  d["ip"] = ipString();
  d["ssid"] = WiFi.isConnected() ? WiFi.SSID() : cfg.apSsid;
  sendJson(200, d);
}
void setBoolRoute(const char* device) {
  JsonDocument d;
  if (!body(d) || !d["state"].is<bool>()) {
    error(400, "expected JSON boolean state");
    return;
  }
  bool value = d["state"];
  if (!strcmp(device, "light")) {
    setLight(value, "app");
    overrideLightUntil = millis() + cfg.overrideMs;
  } else if (!strcmp(device, "buzzer")) {
    manualBuzzerTest = value;
    if (value)
      lastBeep = millis();
    setBuzzer(value, "manual_test");
  } else if (!strcmp(device, "pir")) {
    cfg.pirOn = value;
    saveSettings();
  } else if (!strcmp(device, "oled")) {
    cfg.oledOn = value;
    saveSettings();
  }
  JsonDocument response;
  response["ok"] = true;
  response["device"] = device;
  response["state"] = value;
  sendJson(200, response);
}
bool applySettings(JsonDocument& d) {
  const float tMin = d["temperatureMin"].is<float>() ? d["temperatureMin"].as<float>() : cfg.tMin;
  const float tMax = d["temperatureMax"].is<float>() ? d["temperatureMax"].as<float>() : cfg.tMax;
  const float hMin = d["humidityMin"].is<float>() ? d["humidityMin"].as<float>() : cfg.hMin;
  const float hMax = d["humidityMax"].is<float>() ? d["humidityMax"].as<float>() : cfg.hMax;
  const float hysteresis =
      d["hysteresis"].is<float>() ? d["hysteresis"].as<float>() : cfg.hysteresis;
  if (!isfinite(tMin) || !isfinite(tMax) || !isfinite(hMin) || !isfinite(hMax) ||
      !isfinite(hysteresis) || tMin < -20 || tMax > 80 || tMin >= tMax || hMin < 0 || hMax > 100 ||
      hMin >= hMax || hysteresis < 0 || hysteresis > 10)
    return false;
  cfg.tMin = tMin;
  cfg.tMax = tMax;
  cfg.hMin = hMin;
  cfg.hMax = hMax;
  cfg.hysteresis = hysteresis;
  if (d["sampleMs"].is<uint32_t>())
    cfg.sampleMs = constrain(d["sampleMs"].as<uint32_t>(), 2000, 3600000);
  if (d["greetingMs"].is<uint32_t>())
    cfg.greetMs = constrain(d["greetingMs"].as<uint32_t>(), 500, 120000);
  if (d["motionCooldownMs"].is<uint32_t>())
    cfg.cooldownMs = constrain(d["motionCooldownMs"].as<uint32_t>(), 0, 3600000);
  if (d["beepMs"].is<uint32_t>())
    cfg.beepMs = constrain(d["beepMs"].as<uint32_t>(), 50, 2000);
  if (d["silenceMs"].is<uint32_t>())
    cfg.silenceMs = constrain(d["silenceMs"].as<uint32_t>(), 1000, 3600000);
  if (d["noMotionMs"].is<uint32_t>())
    cfg.noMotionMs = constrain(d["noMotionMs"].as<uint32_t>(), 1000, 86400000);
#define BOOL_SETTING(json, field) \
  if (d[json].is<bool>())         \
  cfg.field = d[json].as<bool>()
  BOOL_SETTING("alerts", alerts);
  BOOL_SETTING("temperatureAlert", tempAlert);
  BOOL_SETTING("humidityAlert", humidityAlert);
  BOOL_SETTING("sensorFailureAlert", failureAlert);
  BOOL_SETTING("pirEnabled", pirOn);
  BOOL_SETTING("greetingsEnabled", greetOn);
  BOOL_SETTING("oledEnabled", oledOn);
  BOOL_SETTING("autoMotionLight", autoMotionLight);
  BOOL_SETTING("autoLightOff", autoLightOff);
#undef BOOL_SETTING
  if (d["greeting"].is<const char*>()) {
    String x = d["greeting"].as<String>();
    if (x.length() <= 32)
      cfg.greeting = x;
  }
  saveSettings();
  return true;
}
void settingsPost() {
  JsonDocument d;
  if (!body(d)) {
    error(400, "invalid or oversized JSON body");
    return;
  }
  if (!applySettings(d)) {
    error(400, "invalid sensor threshold or hysteresis range");
    return;
  }
  JsonDocument r;
  r["ok"] = true;
  settingsJson(r);
  sendJson(200, r);
}
void wifiPost() {
  JsonDocument d;
  if (!body(d)) {
    error(400, "invalid JSON");
    return;
  }
  String ss = d["ssid"] | "", pw = d["password"] | "";
  if (ss.length() > 32 || pw.length() > 63 || (pw.length() > 0 && pw.length() < 8)) {
    error(400, "invalid SSID or password length");
    return;
  }
  cfg.ssid = ss;
  cfg.password = pw;
  if (d["apSsid"].is<const char*>())
    cfg.apSsid = d["apSsid"].as<String>();
  if (d["apPassword"].is<const char*>()) {
    String p = d["apPassword"].as<String>();
    if (p.length() < 8 || p.length() > 63) {
      error(400, "AP password must be 8-63 characters");
      return;
    }
    cfg.apPassword = p;
  }
  saveSettings();
  WiFi.disconnect();
  stationStarted = false;
  wifiAttemptAt = millis() - WIFI_TRY_MS;
  JsonDocument r;
  r["ok"] = true;
  r["reconnectScheduled"] = true;
  sendJson(202, r);
}
void automationPost() {
  settingsPost();
}
void rootRoute() {
  http.send(200, "text/plain",
            "SmartRoom ESP32. API: /api/status, /api/sensors, /api/devices, /api/settings, "
            "/api/wifi. WebSocket: ws://device:81/");
}
void setupRoutes() {
  const char* headers[] = {"Authorization"};
  http.collectHeaders(headers, 1);
  http.on("/", HTTP_GET, rootRoute);
  http.on("/api/status", HTTP_GET, [] {
    if (authorized())
      statusRoute();
    else
      error(401, "unauthorized");
  });
  http.on("/api/sensors", HTTP_GET, [] {
    if (authorized())
      sensorRoute();
    else
      error(401, "unauthorized");
  });
  http.on("/api/devices", HTTP_GET, [] {
    if (authorized())
      devicesRoute();
    else
      error(401, "unauthorized");
  });
  http.on("/api/settings", HTTP_GET, [] {
    if (authorized())
      settingsRoute();
    else
      error(401, "unauthorized");
  });
  http.on("/api/wifi", HTTP_GET, [] {
    if (authorized())
      wifiRoute();
    else
      error(401, "unauthorized");
  });
  http.on("/api/light", HTTP_POST, [] {
    if (authorized())
      setBoolRoute("light");
    else
      error(401, "unauthorized");
  });
  http.on("/api/pir", HTTP_POST, [] {
    if (authorized())
      setBoolRoute("pir");
    else
      error(401, "unauthorized");
  });
  http.on("/api/oled", HTTP_POST, [] {
    if (authorized())
      setBoolRoute("oled");
    else
      error(401, "unauthorized");
  });
  http.on("/api/buzzer", HTTP_POST, [] {
    if (authorized())
      setBoolRoute("buzzer");
    else
      error(401, "unauthorized");
  });
  http.on("/api/settings", HTTP_POST, [] {
    if (authorized())
      settingsPost();
    else
      error(401, "unauthorized");
  });
  http.on("/api/automation", HTTP_POST, [] {
    if (authorized())
      automationPost();
    else
      error(401, "unauthorized");
  });
  http.on("/api/wifi", HTTP_POST, [] {
    if (authorized())
      wifiPost();
    else
      error(401, "unauthorized");
  });
  http.onNotFound([]() { error(404, "not found"); });
}

void startAP() {
  if (apStarted)
    return;
  WiFi.mode(WIFI_AP_STA);
  apStarted = WiFi.softAP(cfg.apSsid.c_str(), cfg.apPassword.c_str());
  if (apStarted) {
    wifiMode = WiFi.isConnected() ? "station+ap" : "ap";
    JsonDocument d;
    d["type"] = "wifi_state";
    d["mode"] = wifiMode;
    d["ip"] = ipString();
    if (networkServicesStarted)
      event(d);
  }
}
void startNetworkServicesIfReady() {
  if (networkServicesStarted || (!WiFi.isConnected() && !apStarted))
    return;
  http.begin();
  ws.begin();
  ws.onEvent(wsEvent);
  networkServicesStarted = true;
  Serial.println("Local HTTP and WebSocket servers started.");
}
void wifiTick() {
  uint32_t now = millis();
  if (cfg.ssid.length() == 0) {
    if (cfg.apFallback)
      startAP();
    return;
  }
  if (WiFi.isConnected()) {
    if (wifiMode != "station") {
      wifiMode = apStarted ? "station+ap" : "station";
      JsonDocument d;
      d["type"] = "wifi_state";
      d["mode"] = wifiMode;
      d["ip"] = ipString();
      if (networkServicesStarted)
        event(d);
      if (MDNS.begin("smartroom"))
        MDNS.addService("http", "tcp", 80);
    }
    return;
  }
  if (!stationStarted) {
    WiFi.mode(apStarted ? WIFI_AP_STA : WIFI_STA);
    if (cfg.staticIp) {
      IPAddress a, g, s, dnsip;
      a.fromString(cfg.staticAddress);
      g.fromString(cfg.gateway);
      s.fromString(cfg.subnet);
      dnsip.fromString(cfg.dns);
      WiFi.config(a, g, s, dnsip);
    }
    WiFi.begin(cfg.ssid.c_str(), cfg.password.c_str());
    stationStarted = true;
    wifiAttemptAt = now;
    lastWifiRetry = now;
    wifiMode = "connecting";
  }
  if (now - wifiAttemptAt > WIFI_TRY_MS && cfg.apFallback)
    startAP();
  if (now - lastWifiRetry > WIFI_RETRY_MS) {
    WiFi.disconnect();
    stationStarted = false;
    lastWifiRetry = now;
  }
}

void drawDisplay() {
  if (!oledReady || !cfg.oledOn)
    return;
  oled.clearDisplay();
  oled.setTextColor(SSD1306_WHITE);
  oled.setTextSize(1);
  oled.setCursor(0, 0);
  if (hasGreeting && cfg.greetOn && millis() - lastGreeting < cfg.greetMs) {
    oled.setTextSize(2);
    oled.println("HELLO!");
    oled.setTextSize(1);
    oled.println(cfg.greeting);
  } else {
    oled.printf("T: ");
    if (dhtValid)
      oled.printf("%.1f C", temperature);
    else
      oled.print("--");
    oled.setCursor(68, 0);
    oled.printf("H: ");
    if (dhtValid)
      oled.printf("%.0f%%", humidity);
    else
      oled.print("--");
    oled.setCursor(0, 18);
    oled.printf("Motion: %s", motion ? "YES" : "no");
    oled.setCursor(0, 30);
    oled.printf("WiFi: %s", wifiMode.c_str());
    oled.setCursor(0, 42);
    oled.printf("IP: %s", ipString().c_str());
    oled.setCursor(0, 54);
    oled.printf("Light: %s", cfg.light ? "ON" : "OFF");
  }
  oled.display();
  lastDisplay = millis();
}
void sensorTick() {
  uint32_t now = millis();
  if (now - lastSample < cfg.sampleMs)
    return;
  lastSample = now;
  float t = NAN, h = NAN;
  if (cfg.simulated) {
    static uint32_t phase = 0;
    phase++;
    t = 25 + ((phase % 20 < 10) ? 0 : 8);
    h = 48;
  } else {
    h = dht.readHumidity();
    t = dht.readTemperature();
  }
  bool valid = isfinite(t) && isfinite(h) && t >= -40 && t <= 80 && h >= 0 && h <= 100;
  bool changed =
      valid != dhtValid || (valid && (fabs(t - temperature) >= 0.2 || fabs(h - humidity) >= 1));
  dhtValid = valid;
  if (valid) {
    temperature = t;
    humidity = h;
  }
  if (changed) {
    JsonDocument j;
    j["type"] = "sensor_update";
    if (valid) {
      j["temperature"] = temperature;
      j["humidity"] = humidity;
    } else {
      j["temperature"] = nullptr;
      j["humidity"] = nullptr;
    }
    j["valid"] = valid;
    j["motion"] = motion;
    j["simulated"] = cfg.simulated;
    event(j);
  }
}
void alertTick() {
  bool active = cfg.alerts &&
                ((cfg.tempAlert && abnormalTemp()) || (cfg.humidityAlert && abnormalHumidity()) ||
                 (cfg.failureAlert && sensorFailure()));
  uint32_t now = millis();
  if (manualBuzzerTest) {
    if (buzzerOn && now - lastBeep >= cfg.beepMs) {
      setBuzzer(false, "manual_test_complete");
      manualBuzzerTest = false;
    }
    return;
  }
  if (!active) {
    setBuzzer(false, "normal");
    return;
  }
  if (!buzzerOn && now - lastBeep >= cfg.silenceMs) {
    setBuzzer(true,
              sensorFailure() ? "sensor_failure" : (abnormalTemp() ? "temperature" : "humidity"));
    lastBeep = now;
  }
  if (buzzerOn && now - lastBeep >= cfg.beepMs)
    setBuzzer(false, "interval");
}
void motionTick() {
  bool m = cfg.simulated ? motion : (cfg.pirOn && digitalRead(PIN_PIR));
  if (!cfg.pirOn)
    m = false;
  if (m && !motion) {
    motion = true;
    motionAt = millis();
    JsonDocument j;
    j["type"] = "motion";
    j["active"] = true;
    j["source"] = "pir";
    event(j);
    if (millis() - lastGreeting >= cfg.cooldownMs) {
      lastGreeting = millis();
      hasGreeting = true;
    }
    if (cfg.autoMotionLight && millis() > overrideLightUntil)
      setLight(true, "automation");
  } else if (!m && motion) {
    motion = false;
    JsonDocument j;
    j["type"] = "motion";
    j["active"] = false;
    j["source"] = "pir";
    event(j);
  }
  if (m)
    motionAt = millis();
  if (cfg.autoLightOff && !motion && cfg.light && millis() - motionAt >= cfg.noMotionMs &&
      millis() > overrideLightUntil)
    setLight(false, "automation");
}
void wsEvent(uint8_t n, WStype_t type, uint8_t* payload, size_t len) {
  if (type == WStype_CONNECTED) {
    JsonDocument d;
    d["type"] = "hello";
    d["status"]["ip"] = ipString();
    d["status"]["mode"] = wifiMode;
    event(d);
  } else if (type == WStype_TEXT) {
    JsonDocument d;
    if (deserializeJson(d, payload, len) == DeserializationError::Ok) {
      const char* dev = d["device"] | "";
      if (!strcmp(dev, "light") && d["state"].is<bool>())
        setLight(d["state"], "app");
    }
  }
}
void setup() {
  Serial.begin(115200);
  loadSettings();
  pinMode(PIN_LIGHT, OUTPUT);
  pinMode(PIN_BUZZER, OUTPUT);
  setRelay(PIN_LIGHT, false, cfg.lightInvert);
  digitalWrite(PIN_BUZZER, BUZZER_ACTIVE_HIGH ? LOW : HIGH);
  cfg.light = false;
  lastGreeting = millis() - cfg.cooldownMs;
  pinMode(PIN_PIR, INPUT);
  dht.begin();
  Wire.begin(PIN_SDA, PIN_SCL);
  oledReady = oled.begin(SSD1306_SWITCHCAPVCC, OLED_ADDR);
  if (oledReady) {
    oled.clearDisplay();
    oled.display();
  }
  setupRoutes();
  wifiAttemptAt = millis();
  if (cfg.ssid.length())
    wifiTick();
  else if (cfg.apFallback)
    startAP();
  Serial.println("SmartRoom ready; local control is active.");
}
void loop() {
  wifiTick();
  startNetworkServicesIfReady();
  if (networkServicesStarted) {
    http.handleClient();
    ws.loop();
  }
  sensorTick();
  motionTick();
  alertTick();
  if (millis() - lastDisplay > 250)
    drawDisplay();
  yield();
}

