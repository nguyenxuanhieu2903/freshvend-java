#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>
#include <ESP32Servo.h>
#include <Preferences.h>
#include <time.h>
#include <esp_wifi.h>

// ================================================================
// FRESHVEND - FIRMWARE CHINH THUC V2 (ESP32-C3 + MQTT OVER TLS)
// Ke thua toan bo Wi-Fi Hotspot + MQTT TLS + Heartbeat tu ban V1
// Nang cap: Chu ky Tien -> Nghi -> Lui & phan biet Lan 1 (Chan) / Lan 2 (Le)
// ================================================================

// 1. Cau hinh dinh danh may ban hang
#define MACHINE_ID         "VM001"
#define FIRMWARE_VERSION   "2.1.0"

// 2. Cau hinh chan dieu khien Servo
#define SERVO1_PIN         4   // Khay 1 (Slot 1)
#define SERVO2_PIN         5   // Khay 2 (Slot 2)
#define SERVO3_PIN         6   // Khay 3 (Slot 3)

#define SERVO_STOP         90  // Dung
#define SERVO_FWD          180 // Quay tien (Day hang)
#define SERVO_REV          0   // Quay lui (Thut ve vi tri cu)
#define SERVO_MIN_US       500
#define SERVO_MAX_US       2400

// ================================================================
// 3. BANG THONG SO DA DO CHO 3 KHAY (MS)
//    (Sau khi lap vao thung in 3D, chi can sua lai cac so o day)
// ================================================================
struct SlotTimingConfig {
  unsigned long pauseMs;      // Thoi gian nghi chuyen chieu Tien -> Lui
  unsigned long round1FwdMs;  // Lan 1 (Chan / Lon 1): Thoi gian day TIEN
  unsigned long round1RevMs;  // Lan 1 (Chan / Lon 1): Thoi gian LUI ve
  unsigned long round2FwdMs;  // Lan 2 (Le / Lon 2):   Thoi gian day TIEN
  unsigned long round2RevMs;  // Lan 2 (Le / Lon 2):   Thoi gian LUI ve
};

const SlotTimingConfig SLOT_CONFIGS[3] = {
  // { pauseMs, lan1_Tien, lan1_Lui, lan2_Tien, lan2_Lui }
  { 250, 1600, 1500, 2700, 2300 }, // Khay 1 (Slot 1 - GPIO 4)
  { 250, 2000, 2000, 2000, 2000 }, // Khay 2 (Slot 2 - GPIO 5)
  { 250, 2000, 1300, 3300, 2800 }  // Khay 3 (Slot 3 - GPIO 6)
};

// 4. Cau hinh MQTT Broker (EMQX Cloud - TLS Port 8883)
#define MQTT_BROKER        "f18d138e.ala.asia-southeast1.emqxsl.com"
#define MQTT_PORT          8883
#define MQTT_CLIENT_ID     "esp32-vm001-hardware"
#define MQTT_USERNAME      "esp32_vm001"
#define MQTT_PASSWORD      "abcxyz123"

// Topics theo chuan hop dong MQTT_CONTRACT.md
#define TOPIC_COMMANDS     "vending/VM001/commands"
#define TOPIC_EVENTS       "vending/VM001/events"
#define TOPIC_HEARTBEAT    "vending/VM001/heartbeat"

// 5. Cau hinh mang Wi-Fi 4G Hotspot dien thoai co dinh
#define WIFI_SSID          "Quoc Vinh"
#define WIFI_PASS          "19122006"

// ================================================================
// DOI TUONG VA TRANG THAI HE THONG
// ================================================================
enum ExecPhase {
  PHASE_IDLE,
  PHASE_FWD,
  PHASE_PAUSE,
  PHASE_REV
};

Servo servo1;
Servo servo2;
Servo servo3;
Servo* servos[3] = { &servo1, &servo2, &servo3 };

WiFiClientSecure secureClient;
PubSubClient mqttClient(secureClient);
Preferences preferences;

// Trang thai thuc thi lenh (3 pha non-blocking)
ExecPhase execPhase = PHASE_IDLE;
int executingSlot = -1;
int executingRound = 1; // 1 = Lan 1 (Chan), 2 = Lan 2 (Le)
unsigned long phaseStartTime = 0;
unsigned long activeFwdMs = 0;
unsigned long activePauseMs = 0;
unsigned long activeRevMs = 0;
String currentCommandId = "";
String currentOrderId = "";

// Dinh ky gui Heartbeat (moi 30s)
unsigned long lastHeartbeatTime = 0;
const unsigned long HEARTBEAT_INTERVAL_MS = 30000;
unsigned long lastWifiRetry = 0;

// ================================================================
// QUAN LY PHA CHAN/LE (LAN 1 / LAN 2) TRONG NVS FLASH
// ================================================================
const char* roundKeyForSlot(int slot) {
  if (slot == 1) return "s1_round";
  if (slot == 2) return "s2_round";
  return "s3_round";
}

int getSlotRound(int slot) {
  if (slot < 1 || slot > 3) return 1;
  int r = preferences.getInt(roundKeyForSlot(slot), 1);
  return (r == 2) ? 2 : 1;
}

void setSlotRound(int slot, int round) {
  if (slot < 1 || slot > 3) return;
  int normalized = (round == 2) ? 2 : 1;
  preferences.putInt(roundKeyForSlot(slot), normalized);
}

void printAllSlotRounds() {
  Serial.println("[ROUND STATE] Trang thai hien tai cua 3 khay:");
  for (int s = 1; s <= 3; s++) {
    int r = getSlotRound(s);
    Serial.printf("  - Khay %d: Lan %d (%s)\n", s, r, (r == 1) ? "CHAN / Lon 1" : "LE / Lon 2");
  }
}

// ================================================================
// HAM TIEN ICH: UUID V4 & ISO-8601 TIMESTAMP
// ================================================================
String generateUUID() {
  uint32_t r0 = esp_random();
  uint32_t r1 = esp_random();
  uint32_t r2 = esp_random();
  uint32_t r3 = esp_random();

  r1 = (r1 & 0xFFFF0FFF) | 0x00004000;
  r2 = (r2 & 0x3FFFFFFF) | 0x80000000;

  char buf[37];
  snprintf(buf, sizeof(buf), "%08x-%04x-%04x-%04x-%04x%08x",
           r0, (uint16_t)(r1 >> 16), (uint16_t)r1,
           (uint16_t)(r2 >> 16), (uint16_t)r2, r3);
  return String(buf);
}

String getISO8601Timestamp() {
  time_t now = time(nullptr);
  struct tm timeinfo;
  gmtime_r(&now, &timeinfo);
  char buf[30];
  strftime(buf, sizeof(buf), "%Y-%m-%dT%H:%M:%S.000Z", &timeinfo);
  return String(buf);
}

// ================================================================
// DIEU KHIEN MOTOR SERVO
// ================================================================
void stopAllServos() {
  for (int i = 0; i < 3; i++) {
    servos[i]->write(SERVO_STOP);
  }
}

void startMotorForward(int slot) {
  if (slot < 1 || slot > 3) return;
  servos[slot - 1]->write(SERVO_FWD);
  Serial.printf("[MOTOR] Slot %d quay TIEN (180 deg) trong %lu ms\n", slot, activeFwdMs);
}

void startMotorReverse(int slot) {
  if (slot < 1 || slot > 3) return;
  servos[slot - 1]->write(SERVO_REV);
  Serial.printf("[MOTOR] Slot %d quay LUI (0 deg) trong %lu ms\n", slot, activeRevMs);
}

void stopMotor(int slot) {
  if (slot < 1 || slot > 3) return;
  servos[slot - 1]->write(SERVO_STOP);
  Serial.printf("[MOTOR] Slot %d DUNG (90 deg)\n", slot);
}

// ================================================================
// GUI CAC SU KIEN MQTT THEO CHUAN MQTT_CONTRACT.md
// ================================================================
void publishCommandAccepted(const String& cmdId, const String& orderId, int slot) {
  #if ARDUINOJSON_VERSION_MAJOR >= 7
    JsonDocument doc;
  #else
    StaticJsonDocument<512> doc;
  #endif

  doc["eventId"]    = generateUUID();
  doc["commandId"]  = cmdId;
  doc["machineId"]  = MACHINE_ID;
  doc["orderId"]    = orderId;
  doc["eventType"]  = "COMMAND_ACCEPTED";
  doc["slotNumber"] = slot;
  doc["timestamp"]  = getISO8601Timestamp();

  char payload[512];
  serializeJson(doc, payload);
  mqttClient.publish(TOPIC_EVENTS, payload, false);
  Serial.println("[MQTT -> EVENT] Da gui COMMAND_ACCEPTED:");
  Serial.println(payload);
}

void publishCommandRejected(const String& cmdId, const String& orderId, const String& reason) {
  #if ARDUINOJSON_VERSION_MAJOR >= 7
    JsonDocument doc;
  #else
    StaticJsonDocument<512> doc;
  #endif

  doc["eventId"]         = generateUUID();
  doc["commandId"]       = cmdId;
  doc["machineId"]       = MACHINE_ID;
  doc["orderId"]         = orderId;
  doc["eventType"]       = "COMMAND_REJECTED";
  doc["slotNumber"]      = nullptr;
  doc["rejectionReason"] = reason;
  doc["timestamp"]       = getISO8601Timestamp();

  char payload[512];
  serializeJson(doc, payload);
  mqttClient.publish(TOPIC_EVENTS, payload, false);
  Serial.println("[MQTT -> EVENT] Da gui COMMAND_REJECTED:");
  Serial.println(payload);
}

void publishDispenseResult(const String& cmdId, const String& orderId, int slot, const String& result) {
  #if ARDUINOJSON_VERSION_MAJOR >= 7
    JsonDocument doc;
  #else
    StaticJsonDocument<512> doc;
  #endif

  doc["eventId"]           = generateUUID();
  doc["commandId"]         = cmdId;
  doc["machineId"]         = MACHINE_ID;
  doc["orderId"]           = orderId;
  doc["eventType"]         = "DISPENSE_RESULT";
  doc["slotNumber"]        = slot;
  doc["result"]            = result;
  doc["verificationLevel"] = "MOTOR_CYCLE_ONLY";
  doc["failureCode"]       = nullptr;
  doc["failureMessage"]    = nullptr;
  doc["timestamp"]         = getISO8601Timestamp();

  char payload[512];
  serializeJson(doc, payload);
  mqttClient.publish(TOPIC_EVENTS, payload, false);
  Serial.println("[MQTT -> EVENT] Da gui DISPENSE_RESULT:");
  Serial.println(payload);
}

void publishHeartbeat() {
  #if ARDUINOJSON_VERSION_MAJOR >= 7
    JsonDocument doc;
  #else
    StaticJsonDocument<256> doc;
  #endif

  doc["machineId"]       = MACHINE_ID;
  doc["status"]          = "ONLINE";
  doc["firmwareVersion"] = FIRMWARE_VERSION;
  doc["uptimeSeconds"]   = millis() / 1000;
  doc["rssi"]            = WiFi.RSSI();
  doc["timestamp"]       = getISO8601Timestamp();

  char payload[256];
  serializeJson(doc, payload);
  mqttClient.publish(TOPIC_HEARTBEAT, payload, false);
  Serial.printf("[MQTT -> HEARTBEAT] Uptime: %lu s | RSSI: %d dBm\n", millis() / 1000, WiFi.RSSI());
}

// ================================================================
// HOAN TAT CHU KY NHA HANG (SAU KHI DA LUI XONG)
// ================================================================
void finishDispenseCycle() {
  stopMotor(executingSlot);

  int completedSlot = executingSlot;
  int completedRound = executingRound;
  int nextRound = (completedRound == 1) ? 2 : 1;

  // Luu pha tiep theo va commandId vao NVS Flash
  setSlotRound(completedSlot, nextRound);
  preferences.putString("lastCmd", currentCommandId);

  Serial.printf("[DISPENSE DONE] Khay %d hoan thanh Lan %d -> Lan tiep theo se la Lan %d (%s)\n",
                completedSlot, completedRound, nextRound, (nextRound == 1) ? "CHAN" : "LE");

  publishDispenseResult(currentCommandId, currentOrderId, completedSlot, "SUCCESS");

  execPhase = PHASE_IDLE;
  executingSlot = -1;
  executingRound = 1;
  currentCommandId = "";
  currentOrderId = "";
}

// ================================================================
// XU LY LENH TU BACKEND (MQTT CALLBACK)
// ================================================================
void onMqttMessage(char* topic, byte* payloadBytes, unsigned int length) {
  Serial.println("\n------------------------------------------------");
  Serial.printf("[MQTT RECV] Topic: %s (Do dai: %u bytes)\n", topic, length);

  char payload[1024];
  if (length >= sizeof(payload)) {
    Serial.println("[MQTT ERROR] Payload qua lon, vuot qua buffer!");
    return;
  }
  memcpy(payload, payloadBytes, length);
  payload[length] = '\0';
  Serial.println(payload);

  #if ARDUINOJSON_VERSION_MAJOR >= 7
    JsonDocument doc;
  #else
    StaticJsonDocument<1024> doc;
  #endif

  DeserializationError error = deserializeJson(doc, payload);
  if (error) {
    Serial.printf("[JSON ERROR] Parse that bai: %s\n", error.c_str());
    publishCommandRejected("", "", "INVALID_PAYLOAD");
    return;
  }

  String cmdId   = doc["commandId"] | "";
  String machine = doc["machineId"] | "";
  String orderId = doc["orderId"] | "";
  int slot       = doc["slotNumber"] | 0;
  String action  = doc["action"] | "";

  // 1. Kiem tra ma may
  if (machine != MACHINE_ID) {
    Serial.printf("[REJECT] Sai machineId: %s (Doi: %s)\n", machine.c_str(), MACHINE_ID);
    publishCommandRejected(cmdId, orderId, "INVALID_MACHINE");
    return;
  }

  // 2. Kiem tra action
  if (action != "DISPENSE") {
    Serial.printf("[REJECT] Action khong ho tro: %s\n", action.c_str());
    publishCommandRejected(cmdId, orderId, "UNKNOWN_ACTION");
    return;
  }

  // 3. Kiem tra so khay
  if (slot < 1 || slot > 3) {
    Serial.printf("[REJECT] Slot khong hop le: %d\n", slot);
    publishCommandRejected(cmdId, orderId, "INVALID_SLOT");
    return;
  }

  // 4. Kiem tra xem co dang ban chay lenh khac khong
  if (execPhase != PHASE_IDLE) {
    Serial.println("[REJECT] He thong dang ban nha hang mot lenh khac!");
    publishCommandRejected(cmdId, orderId, "BUSY");
    return;
  }

  // 5. Kiem tra chong trung lap (Idempotency qua NVS Flash)
  String lastHandledCmd = preferences.getString("lastCmd", "");
  if (lastHandledCmd == cmdId && cmdId.length() > 0) {
    Serial.printf("[REJECT] Lenh da xu ly truoc do: %s\n", cmdId.c_str());
    publishCommandRejected(cmdId, orderId, "DUPLICATE_COMMAND");
    return;
  }

  // 6. Xac dinh Lan 1 (Chan) hoac Lan 2 (Le)
  //    Uu tien lay tu Backend DB (parameters.dispenseRound); neu khong co thi fallback ve NVS Flash
  int backendRound = doc["parameters"]["dispenseRound"] | 0;
  int backendStock = doc["parameters"]["stockQuantity"] | -1;
  int round = 1;
  const char* roundSource = "NVS_FALLBACK";
  if (backendRound == 1 || backendRound == 2) {
    round = backendRound;
    roundSource = "BACKEND_DB";
  } else {
    round = getSlotRound(slot);
  }

  const SlotTimingConfig& cfg = SLOT_CONFIGS[slot - 1];

  activePauseMs = cfg.pauseMs;
  if (round == 1) {
    activeFwdMs = cfg.round1FwdMs;
    activeRevMs = cfg.round1RevMs;
  } else {
    activeFwdMs = cfg.round2FwdMs;
    activeRevMs = cfg.round2RevMs;
  }

  Serial.printf("\n[ACCEPT] Khay %d | Nguon: %s (stock=%d) | Che do: Lan %d (%s) | Tien=%lums, Nghi=%lums, Lui=%lums\n",
                slot, roundSource, backendStock, round,
                (round == 1) ? "CHAN / Lon 1" : "LE / Lon 2",
                activeFwdMs, activePauseMs, activeRevMs);

  publishCommandAccepted(cmdId, orderId, slot);

  // Bat dau Pha 1: TIEN
  executingSlot = slot;
  executingRound = round;
  currentCommandId = cmdId;
  currentOrderId = orderId;
  execPhase = PHASE_FWD;
  phaseStartTime = millis();

  startMotorForward(slot);
}

// ================================================================
// QUAN LY KET NOI WI-FI VA MQTT
// ================================================================
void connectWiFi() {
  Serial.println("\n=================================================");
  Serial.println("[WIFI] DANG KHOI TAO KET NOI 4G HOTSPOT...");

  WiFi.disconnect(true);
  delay(200);
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);

  // Mo rong dai kenh Wi-Fi tu kenh 1 den 13 (Chuan Viet Nam)
  wifi_country_t country = {"VN", 1, 13, 20, WIFI_COUNTRY_POLICY_AUTO};
  esp_wifi_set_country(&country);

  Serial.println("[WIFI SCAN] Dang do tim song xung quanh...");
  int n = WiFi.scanNetworks(false, true);
  bool found = false;
  int targetChannel = 0;
  for (int i = 0; i < n; i++) {
    String s = WiFi.SSID(i);
    if (s == WIFI_SSID) {
      found = true;
      targetChannel = WiFi.channel(i);
      Serial.printf("  ===> TIM THAY '%s'! Kenh: %d | Song: %d dBm | Auth: %d\n",
                    WIFI_SSID, targetChannel, WiFi.RSSI(i), (int)WiFi.encryptionType(i));
      break;
    }
  }

  if (!found) {
    Serial.printf("  ===> [CANH BAO] ESP32 KHONG THAY song '%s'!\n", WIFI_SSID);
    Serial.println("       Cac mang tim thay gan do:");
    for (int i = 0; i < n && i < 5; i++) {
      Serial.printf("       + '%s' (Kenh %d, %d dBm)\n", WiFi.SSID(i).c_str(), WiFi.channel(i), WiFi.RSSI(i));
    }
  }

  String ssid = WIFI_SSID;
  String pass = WIFI_PASS;

  Serial.printf("[WIFI] Bat dau ket noi vao '%s'...\n", ssid.c_str());
  if (pass.length() > 0) {
    WiFi.begin(ssid.c_str(), pass.c_str(), targetChannel);
  } else {
    WiFi.begin(ssid.c_str());
  }

  int attempts = 0;
  while (WiFi.status() != WL_CONNECTED && attempts < 30) {
    delay(500);
    Serial.print(".");
    attempts++;
  }

  if (WiFi.status() == WL_CONNECTED) {
    Serial.println("\n[WIFI] DA KET NOI THANH CONG!");
    Serial.printf("[WIFI] IP: %s | RSSI: %d dBm\n", WiFi.localIP().toString().c_str(), WiFi.RSSI());

    configTime(0, 0, "pool.ntp.org", "time.google.com");
    Serial.println("[SNTP] Dang dong bo thoi gian UTC...");
  } else {
    int st = WiFi.status();
    Serial.printf("\n[WIFI] Ket noi chua thanh cong! Status code = %d (", st);
    if (st == 1) Serial.print("WL_NO_SSID_AVAIL");
    else if (st == 4) Serial.print("WL_CONNECT_FAILED - Sai pass");
    else if (st == 6) Serial.print("WL_DISCONNECTED - Chua vao duoc");
    else Serial.print("Status khac");
    Serial.println("). Se thu lai sau 10 giay...");
  }
}

void reconnectMqtt() {
  if (WiFi.status() != WL_CONNECTED) return;

  while (!mqttClient.connected()) {
    Serial.printf("[MQTT] Dang ket noi toi EMQX Cloud Broker: %s:%d...\n", MQTT_BROKER, MQTT_PORT);

    if (mqttClient.connect(MQTT_CLIENT_ID, MQTT_USERNAME, MQTT_PASSWORD, nullptr, 0, false, nullptr, true)) {
      Serial.println("[MQTT] KET NOI THANH CONG TOI BROKER!");

      if (mqttClient.subscribe(TOPIC_COMMANDS, 1)) {
        Serial.printf("[MQTT SUB] Da subscribe topic: %s\n", TOPIC_COMMANDS);
      }

      publishHeartbeat();
      lastHeartbeatTime = millis();
    } else {
      Serial.printf("[MQTT ERROR] That bai, rc=%d. Thu lai sau 4 giay...\n", mqttClient.state());
      delay(4000);
    }
  }
}

// ================================================================
// LENH SERIAL TIEN ICH DE KIEM TRA / RESET PHA CHAN-LE KHI NAP HANG
// (Mo Serial Monitor 115200: go 'status', 'reset', 'r1', 'r2', 'r3')
// ================================================================
void handleSerialCommands() {
  if (!Serial.available()) return;
  String cmd = Serial.readStringUntil('\n');
  cmd.trim();
  cmd.toLowerCase();

  if (cmd == "status") {
    printAllSlotRounds();
  } else if (cmd == "reset") {
    setSlotRound(1, 1);
    setSlotRound(2, 1);
    setSlotRound(3, 1);
    Serial.println("[RESET] Da dat ca 3 khay ve Lan 1 (CHAN).");
    printAllSlotRounds();
  } else if (cmd == "r1") {
    setSlotRound(1, 1);
    Serial.println("[RESET] Khay 1 -> Lan 1 (CHAN).");
  } else if (cmd == "r2") {
    setSlotRound(2, 1);
    Serial.println("[RESET] Khay 2 -> Lan 1 (CHAN).");
  } else if (cmd == "r3") {
    setSlotRound(3, 1);
    Serial.println("[RESET] Khay 3 -> Lan 1 (CHAN).");
  }
}

// ================================================================
// SETUP
// ================================================================
void setup() {
  Serial.begin(115200);
  delay(1000);

  Serial.println("\n========================================================");
  Serial.println("  FRESHVEND - ESP32-C3 FIRMWARE V2 (MQTT TLS + 2-ROUND) ");
  Serial.println("  Machine ID: " MACHINE_ID " | Broker: EMQX Cloud       ");
  Serial.println("========================================================");

  preferences.begin("freshvend-wifi", false);
  printAllSlotRounds();

  ESP32PWM::allocateTimer(0);
  ESP32PWM::allocateTimer(1);
  ESP32PWM::allocateTimer(2);
  ESP32PWM::allocateTimer(3);

  servo1.setPeriodHertz(50);
  servo2.setPeriodHertz(50);
  servo3.setPeriodHertz(50);

  servo1.attach(SERVO1_PIN, SERVO_MIN_US, SERVO_MAX_US);
  servo2.attach(SERVO2_PIN, SERVO_MIN_US, SERVO_MAX_US);
  servo3.attach(SERVO3_PIN, SERVO_MIN_US, SERVO_MAX_US);

  stopAllServos();

  secureClient.setInsecure();
  mqttClient.setServer(MQTT_BROKER, MQTT_PORT);
  mqttClient.setCallback(onMqttMessage);
  mqttClient.setBufferSize(1024);

  connectWiFi();
}

// ================================================================
// LOOP (NON-BLOCKING)
// ================================================================
void loop() {
  handleSerialCommands();

  // 1. Duy tri ket noi Wi-Fi
  if (WiFi.status() != WL_CONNECTED) {
    if (millis() - lastWifiRetry >= 10000) {
      lastWifiRetry = millis();
      connectWiFi();
    }
    return;
  }

  // 2. Duy tri ket noi MQTT
  if (!mqttClient.connected()) {
    reconnectMqtt();
  }
  mqttClient.loop();

  // 3. Quan ly chu ky 3 pha: TIEN -> NGHI -> LUI
  unsigned long now = millis();
  if (execPhase == PHASE_FWD) {
    if (now - phaseStartTime >= activeFwdMs) {
      if (activeRevMs == 0) {
        finishDispenseCycle();
      } else if (activePauseMs == 0) {
        execPhase = PHASE_REV;
        phaseStartTime = now;
        startMotorReverse(executingSlot);
      } else {
        execPhase = PHASE_PAUSE;
        phaseStartTime = now;
        stopMotor(executingSlot);
        Serial.printf("[MOTOR] Slot %d NGHI chuyen chieu (%lu ms)...\n", executingSlot, activePauseMs);
      }
    }
  } else if (execPhase == PHASE_PAUSE) {
    if (now - phaseStartTime >= activePauseMs) {
      execPhase = PHASE_REV;
      phaseStartTime = now;
      startMotorReverse(executingSlot);
    }
  } else if (execPhase == PHASE_REV) {
    if (now - phaseStartTime >= activeRevMs) {
      finishDispenseCycle();
    }
  }

  // 4. Phat Heartbeat dinh ky moi 30 giay
  if (millis() - lastHeartbeatTime >= HEARTBEAT_INTERVAL_MS) {
    lastHeartbeatTime = millis();
    if (mqttClient.connected()) {
      publishHeartbeat();
    }
  }
}
