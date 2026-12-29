// SmartHome relay test for ESP32 Dev Module.
// GPIO21 controls the light relay. Set RELAY_ACTIVE_HIGH to false for an
// active-low relay module. Use a suitable isolated relay driver.
// Never connect mains voltage to an ESP32 GPIO.

#include <Arduino.h>

constexpr uint8_t RELAY_PIN = 21;
constexpr bool RELAY_ACTIVE_HIGH = true;

bool relayOn = false;
String command;

void setRelay(bool on) {
  digitalWrite(RELAY_PIN, (on == RELAY_ACTIVE_HIGH) ? HIGH : LOW);
  relayOn = on;
  Serial.println(on ? "Relay ON" : "Relay OFF");
}

void setup() {
  // Set the output latch to OFF before enabling the output.
  digitalWrite(RELAY_PIN, RELAY_ACTIVE_HIGH ? LOW : HIGH);
  pinMode(RELAY_PIN, OUTPUT);
  Serial.begin(115200);
  Serial.println("Relay test ready on GPIO21. Type on or off and press Enter.");
  Serial.println("Relay stays ON until you type off or reset the board.");
}

void loop() {
  while (Serial.available()) {
    char c = Serial.read();
    if (c == '\n' || c == '\r') {
      if (command.length() == 0) continue;
      command.trim();
      command.toLowerCase();
      if (command == "on") setRelay(true);
      else if (command == "off") setRelay(false);
      else Serial.println("Use on or off.");
      command = "";
    } else if (command.length() < 16) {
      command += c;
    }
  }
  delay(1);
}
