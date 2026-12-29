#pragma once
#include <Arduino.h>
#include <WebSocketsServer.h>
void wsEvent(uint8_t n, WStype_t type, uint8_t* payload, size_t len);
