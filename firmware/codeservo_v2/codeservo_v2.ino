#include <WiFi.h>
#include <WebServer.h>
#include <ESP32Servo.h>
#include <Preferences.h>

// ================================================================
// FRESHVEND - ESP32-C3 SUPER MINI - 3 SERVO CONTROLLER (V2)
// ================================================================
// Chân điều khiển Servo trên ESP32-C3 Super Mini
#define SERVO1_PIN 4  // Slot 1 (Khay 1)
#define SERVO2_PIN 5  // Slot 2 (Khay 2)
#define SERVO3_PIN 6  // Slot 3 (Khay 3)

// Giá trị xung / góc cho Servo 360 độ (Continuous Rotation)
#define SERVO_STOP    90   // Dừng lại (Neutral point ~ 1500us)
#define SERVO_FWD     180  // Quay tiến hết tốc độ (Đẩy hàng)
#define SERVO_REV     0    // Quay lùi hết tốc độ

#define SERVO_MIN_US  500
#define SERVO_MAX_US  2400

// Thời gian quay mặc định cho 1 chu kỳ nhả hàng (1 vòng lò xo)
#define DEFAULT_DISPENSE_MS 3000

// Tên Access Point ESP32 tự phát
const char* AP_NAME = "ESP32-C3-SETUP";

// ================================================================
// ĐỐI TƯỢNG VÀ BIẾN TOÀN CỤC
// ================================================================
Servo servo1;
Servo servo2;
Servo servo3;

Servo* servos[3] = { &servo1, &servo2, &servo3 };
int servoPins[3] = { SERVO1_PIN, SERVO2_PIN, SERVO3_PIN };

// Trạng thái hiện tại của từng servo: "STOP", "FWD", "REV", "DISPENSING"
String servoState[3] = { "STOP", "STOP", "STOP" };

// Bộ đếm thời gian nhả hàng tự động (Non-blocking)
struct DispenseTimer {
  bool active = false;
  unsigned long stopTime = 0;
};
DispenseTimer dispenseTimers[3];

WebServer server(80);
Preferences preferences;
bool wifiConnecting = false;
unsigned long wifiConnectStartTime = 0;

// ================================================================
// GIAO DIỆN WEB HTML + CSS + JS (RESPONSIVE CHO ĐIỆN THOẠI)
// ================================================================
const char MAIN_PAGE[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>FreshVend - Test 3 Servo (V2)</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
    body { background: #0f172a; color: #f8fafc; padding: 16px; display: flex; justify-content: center; }
    .container { width: 100%; max-width: 520px; }
    
    h1 { font-size: 22px; text-align: center; color: #38bdf8; margin-bottom: 4px; }
    p.subtitle { text-align: center; font-size: 13px; color: #94a3b8; margin-bottom: 18px; }
    
    .card { background: #1e293b; border-radius: 14px; padding: 16px; margin-bottom: 16px; border: 1px solid #334155; }
    .card-title { font-size: 16px; font-weight: 700; color: #f1f5f9; margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center; }
    .badge { font-size: 11px; padding: 3px 8px; border-radius: 6px; font-weight: 600; text-transform: uppercase; }
    .badge-idle { background: #334155; color: #94a3b8; }
    .badge-run { background: #065f46; color: #34d399; }
    .badge-stop { background: #7f1d1d; color: #f87171; }
    
    .status-box { background: #090d16; border-radius: 8px; padding: 10px 12px; font-size: 13px; color: #cbd5e1; margin-bottom: 12px; line-height: 1.5; border-left: 4px solid #38bdf8; }
    
    /* Nút bấm */
    .btn-group { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 8px; margin-top: 10px; }
    button { border: none; border-radius: 8px; padding: 12px 8px; font-size: 14px; font-weight: 700; color: #fff; cursor: pointer; transition: 0.15s; }
    button:active { transform: scale(0.97); opacity: 0.85; }
    
    .btn-dispense { grid-column: span 3; background: #059669; padding: 14px; font-size: 15px; margin-bottom: 4px; box-shadow: 0 4px 12px rgba(5,150,105,0.3); }
    .btn-fwd { background: #2563eb; }
    .btn-stop { background: #dc2626; }
    .btn-rev { background: #d97706; }
    .btn-wifi { background: #0284c7; width: 100%; margin-top: 8px; padding: 12px; }
    
    /* Input & Select */
    label { font-size: 12px; color: #94a3b8; display: block; margin-top: 8px; }
    input, select { width: 100%; padding: 10px 12px; border: 1px solid #475569; border-radius: 8px; background: #0f172a; color: #fff; font-size: 14px; margin-top: 4px; }
    input:focus, select:focus { outline: none; border-color: #38bdf8; }
    
    .row { display: flex; gap: 8px; align-items: center; margin-top: 6px; }
    .row input { width: 90px; text-align: center; }
    .row span { font-size: 13px; color: #94a3b8; }
    
    .hint { font-size: 11px; color: #64748b; margin-top: 6px; }
  </style>
</head>
<body>

<div class="container">
  <h1>FreshVend V2 - ESP32-C3</h1>
  <p class="subtitle">Bảng Điều Khiển & Hiệu Chỉnh 3 Khay Lò Xo</p>

  <!-- PHẦN 1: KẾT NỐI WI-FI -->
  <div class="card">
    <div class="card-title">
      <span>Cấu Hình Wi-Fi (2.4GHz)</span>
      <span class="badge badge-idle" id="wifiBadge">Đang đọc...</span>
    </div>
    
    <div class="status-box" id="wifiStatusText">Đang kiểm tra kết nối...</div>

    <button class="btn-wifi" style="background:#475569;" onclick="scanWifi()">1. Quét Tìm Wi-Fi Xung Quanh</button>
    
    <label>Chọn Wi-Fi tìm thấy:</label>
    <select id="wifiSelect" onchange="selectScannedWifi(this.value)">
      <option value="">-- Bấm "Quét Tìm" ở trên --</option>
    </select>

    <label>Hoặc tự nhập tên Wi-Fi phòng trọ (SSID):</label>
    <input type="text" id="manualSsid" placeholder="Tên Wi-Fi (Bắt buộc băng tần 2.4GHz)">

    <label>Mật khẩu Wi-Fi:</label>
    <input type="password" id="wifiPass" placeholder="Mật khẩu Wi-Fi">

    <button class="btn-wifi" onclick="connectWifi()">2. Lưu & Kết Nối Wi-Fi</button>
    <div class="hint">* Lưu ý: ESP32 chỉ hỗ trợ Wi-Fi 2.4GHz. Nếu không thấy Wi-Fi trọ, hãy nhập tên thủ công vào ô trên.</div>
  </div>

  <!-- PHẦN 2: ĐIỀU KHIỂN 3 SERVO -->
  <div id="servoContainer"></div>
</div>

<script>
  // Khởi tạo giao diện 3 Servo
  const pins = [4, 5, 6];
  const items = ["Nước Suối (Slot 1)", "Snack Bim Bim (Slot 2)", "Kẹo / Bánh (Slot 3)"];
  
  let html = '';
  for(let i = 1; i <= 3; i++) {
    html += `
    <div class="card">
      <div class="card-title">
        <span>KHAY ${i} - ${items[i-1]} <span style="font-size:12px;color:#38bdf8;">(GPIO ${pins[i-1]})</span></span>
        <span class="badge badge-idle" id="badge${i}">ĐANG DỪNG</span>
      </div>

      <div class="row">
        <span>Thời gian nhả 1 món:</span>
        <input type="number" id="time${i}" value="3000" step="100" min="500" max="8000">
        <span>mili-giây (ms)</span>
      </div>

      <div class="btn-group">
        <button class="btn-dispense" onclick="dispense(${i})">⚡ XẢ HÀNG THỬ (TỰ DỪNG)</button>
        <button class="btn-fwd" onclick="sendAction(${i}, 'fwd')">TIẾN ▶</button>
        <button class="btn-stop" onclick="sendAction(${i}, 'stop')">■ DỪNG</button>
        <button class="btn-rev" onclick="sendAction(${i}, 'rev')">◀ LÙI</button>
      </div>
      <div class="hint" id="hint${i}">Bấm "XẢ HÀNG THỬ" để servo quay theo số ms rồi tự dừng.</div>
    </div>
    `;
  }
  document.getElementById('servoContainer').innerHTML = html;

  // Gọi lệnh điều khiển chung
  function sendAction(slot, act) {
    fetch(`/control?slot=${slot}&action=${act}`)
      .then(r => r.json())
      .then(res => {
        updateBadge(slot, act);
      })
      .catch(() => alert('Không kết nối được ESP32!'));
  }

  // Gọi lệnh nhả hàng tự dừng
  function dispense(slot) {
    const ms = document.getElementById(`time${slot}`).value || 3000;
    document.getElementById(`hint${slot}`).innerText = `Đang nhả hàng trong ${ms}ms...`;
    
    fetch(`/control?slot=${slot}&action=dispense&ms=${ms}`)
      .then(r => r.json())
      .then(res => {
        updateBadge(slot, 'dispense');
        setTimeout(() => {
          updateBadge(slot, 'stop');
          document.getElementById(`hint${slot}`).innerText = `Đã hoàn thành chu kỳ nhả hàng ${ms}ms.`;
        }, parseInt(ms));
      })
      .catch(() => alert('Lỗi gửi lệnh!'));
  }

  function updateBadge(slot, act) {
    const b = document.getElementById(`badge${slot}`);
    if(act === 'stop') {
      b.className = 'badge badge-stop';
      b.innerText = 'ĐANG DỪNG';
    } else if(act === 'fwd') {
      b.className = 'badge badge-run';
      b.innerText = 'TIẾN LIÊN TỤC';
    } else if(act === 'rev') {
      b.className = 'badge badge-run';
      b.innerText = 'LÙI LIÊN TỤC';
    } else if(act === 'dispense') {
      b.className = 'badge badge-run';
      b.innerText = 'ĐANG XẢ HÀNG';
    }
  }

  // Quét Wi-Fi
  function scanWifi() {
    const select = document.getElementById('wifiSelect');
    select.innerHTML = '<option value="">Đang quét sóng Wi-Fi...</option>';
    
    fetch('/scan')
      .then(r => r.json())
      .then(data => {
        select.innerHTML = '<option value="">-- Chọn mạng Wi-Fi --</option>';
        if(!data.networks || data.networks.length === 0) {
          select.innerHTML = '<option value="">Không tìm thấy sóng 2.4GHz</option>';
          return;
        }
        data.networks.forEach(net => {
          const opt = document.createElement('option');
          opt.value = net.ssid;
          opt.textContent = `${net.ssid} (${net.rssi} dBm)`;
          select.appendChild(opt);
        });
      })
      .catch(() => {
        select.innerHTML = '<option value="">Lỗi quét Wi-Fi</option>';
      });
  }

  function selectScannedWifi(val) {
    if(val) document.getElementById('manualSsid').value = val;
  }

  // Kết nối Wi-Fi
  function connectWifi() {
    const ssid = document.getElementById('manualSsid').value.trim();
    const pass = document.getElementById('wifiPass').value;
    
    if(!ssid) {
      alert('Vui lòng chọn hoặc tự nhập tên Wi-Fi!');
      return;
    }
    
    document.getElementById('wifiStatusText').innerText = `Đang gửi lệnh kết nối tới mạng: ${ssid}...`;
    
    fetch(`/connect?ssid=${encodeURIComponent(ssid)}&pass=${encodeURIComponent(pass)}`)
      .then(r => r.json())
      .then(res => {
        alert('Đã lưu! ESP32 đang kết nối. Vui lòng đợi khoảng 5-10 giây.');
      })
      .catch(() => alert('Lỗi gửi thông tin Wi-Fi'));
  }

  // Tự động kiểm tra trạng thái Wi-Fi định kỳ
  function checkStatus() {
    fetch('/status')
      .then(r => r.json())
      .then(st => {
        const badge = document.getElementById('wifiBadge');
        const box = document.getElementById('wifiStatusText');
        if(st.connected) {
          badge.className = 'badge badge-run';
          badge.innerText = 'ĐÃ KẾT NỐI';
          box.innerHTML = `✅ <b>Đã vào Wi-Fi:</b> ${st.ssid}<br>🌐 <b>Địa chỉ IP máy:</b> <span style="color:#38bdf8;font-weight:bold;">${st.ip}</span><br><small style="color:#94a3b8">Bây giờ bạn có thể truy cập bằng IP trên khi chung mạng.</small>`;
        } else {
          badge.className = 'badge badge-stop';
          badge.innerText = 'CHƯA VÀO WIFI';
          box.innerHTML = `⚠️ <b>Chưa kết nối Wi-Fi phòng.</b><br>Đang phát điểm phát sóng: <b>${st.ap_ssid}</b> (IP: 192.168.4.1)`;
        }
      })
      .catch(() => {});
  }

  setInterval(checkStatus, 3000);
  checkStatus();
</script>

</body>
</html>
)rawliteral";

// ================================================================
// HÀM ĐIỀU KHIỂN SERVO
// ================================================================
void setServoAngle(int slot, int angle) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  servos[idx]->write(angle);
  
  Serial.printf("[SERVO %d (GPIO %d)] -> Goc/Xung: %d\n", slot, servoPins[idx], angle);
}

void stopServo(int slot) {
  if (slot < 1 || slot > 3) return;
  setServoAngle(slot, SERVO_STOP);
  servoState[slot - 1] = "STOP";
  dispenseTimers[slot - 1].active = false;
}

void forwardServo(int slot) {
  if (slot < 1 || slot > 3) return;
  setServoAngle(slot, SERVO_FWD);
  servoState[slot - 1] = "FWD";
  dispenseTimers[slot - 1].active = false;
}

void reverseServo(int slot) {
  if (slot < 1 || slot > 3) return;
  setServoAngle(slot, SERVO_REV);
  servoState[slot - 1] = "REV";
  dispenseTimers[slot - 1].active = false;
}

void triggerDispense(int slot, unsigned long durationMs) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  
  setServoAngle(slot, SERVO_FWD);
  servoState[idx] = "DISPENSING";
  
  dispenseTimers[idx].active = true;
  dispenseTimers[idx].stopTime = millis() + durationMs;
  
  Serial.printf("[DISPENSE] Slot %d quay trong %lu ms rồi tự dừng.\n", slot, durationMs);
}

// ================================================================
// THIẾT LẬP CÁC ENDPOINT WEB SERVER
// ================================================================
void setupWebRoutes() {
  // 1. Trang chủ giao diện Web
  server.on("/", HTTP_GET, []() {
    server.send_P(200, "text/html", MAIN_PAGE);
  });

  // 2. API Quét Wi-Fi xung quanh (Hỗ trợ băng tần 2.4GHz)
  server.on("/scan", HTTP_GET, []() {
    Serial.println("[WIFI] Bat dau quet song Wi-Fi 2.4GHz...");
    int n = WiFi.scanNetworks(false, true); // Quét chủ động cả kênh ẩn
    
    String json = "{\"networks\":[";
    if (n > 0) {
      bool first = true;
      for (int i = 0; i < n; i++) {
        String ssid = WiFi.SSID(i);
        if (ssid.length() == 0) continue;
        if (!first) json += ",";
        first = false;
        
        ssid.replace("\"", "\\\"");
        json += "{\"ssid\":\"" + ssid + "\",\"rssi\":" + String(WiFi.RSSI(i)) + "}";
      }
    }
    json += "]}";
    
    server.send(200, "application/json", json);
    WiFi.scanDelete();
    Serial.printf("[WIFI] Quet xong. Tim thay %d mang.\n", (n > 0 ? n : 0));
  });

  // 3. API Nhận thông tin cấu hình Wi-Fi
  server.on("/connect", HTTP_GET, []() {
    String ssid = server.arg("ssid");
    String pass = server.arg("pass");

    if (ssid.length() == 0) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"SSID empty\"}");
      return;
    }

    preferences.putString("ssid", ssid);
    preferences.putString("pass", pass);

    Serial.printf("[WIFI] Luu cau hinh moi: SSID = %s\n", ssid.c_str());

    WiFi.disconnect();
    WiFi.begin(ssid.c_str(), pass.c_str());
    wifiConnecting = true;
    wifiConnectStartTime = millis();

    server.send(200, "application/json", "{\"ok\":true}");
  });

  // 4. API Lấy trạng thái máy (Dùng cho giao diện polling)
  server.on("/status", HTTP_GET, []() {
    bool connected = (WiFi.status() == WL_CONNECTED);
    String json = "{";
    json += "\"connected\":" + String(connected ? "true" : "false") + ",";
    json += "\"ssid\":\"" + (connected ? WiFi.SSID() : "") + "\",";
    json += "\"ip\":\"" + (connected ? WiFi.localIP().toString() : "") + "\",";
    json += "\"ap_ssid\":\"" + String(AP_NAME) + "\",";
    json += "\"slot1\":\"" + servoState[0] + "\",";
    json += "\"slot2\":\"" + servoState[1] + "\",";
    json += "\"slot3\":\"" + servoState[2] + "\"";
    json += "}";
    server.send(200, "application/json", json);
  });

  // 5. API Điều khiển Servo: /control?slot=1&action=dispense&ms=1500
  server.on("/control", HTTP_GET, []() {
    int slot = server.arg("slot").toInt();
    String action = server.arg("action");

    if (slot < 1 || slot > 3) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Invalid slot\"}");
      return;
    }

    if (action == "dispense") {
      unsigned long ms = server.hasArg("ms") ? server.arg("ms").toInt() : DEFAULT_DISPENSE_MS;
      if (ms < 100) ms = DEFAULT_DISPENSE_MS;
      triggerDispense(slot, ms);
    } else if (action == "fwd") {
      forwardServo(slot);
    } else if (action == "rev") {
      reverseServo(slot);
    } else if (action == "stop") {
      stopServo(slot);
    } else {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Unknown action\"}");
      return;
    }

    server.send(200, "application/json", "{\"ok\":true,\"slot\":" + String(slot) + ",\"state\":\"" + servoState[slot-1] + "\"}");
  });

  // 6. Endpoint API REST chuẩn cho tích hợp phần mềm sau này: /api/dispense?slot=1
  server.on("/api/dispense", HTTP_GET, []() {
    int slot = server.arg("slot").toInt();
    unsigned long ms = server.hasArg("ms") ? server.arg("ms").toInt() : DEFAULT_DISPENSE_MS;

    if (slot < 1 || slot > 3) {
      server.send(400, "application/json", "{\"status\":\"error\",\"message\":\"Slot phai tu 1 den 3\"}");
      return;
    }

    triggerDispense(slot, ms);
    server.send(200, "application/json", "{\"status\":\"success\",\"slot\":" + String(slot) + ",\"duration_ms\":" + String(ms) + "}");
  });

  server.begin();
  Serial.println("[WEB] Web server khoi dong thanh cong port 80.");
}

// ================================================================
// SETUP
// ================================================================
void setup() {
  Serial.begin(115200);
  delay(500);

  Serial.println("\n==========================================");
  Serial.println("  FRESHVEND - ESP32-C3 3-SERVO TEST V2    ");
  Serial.println("==========================================");

  // Mở bộ nhớ NVS Flash để lưu SSID & Password
  preferences.begin("freshvend-wifi", false);

  // Cấu hình timer PWM cho ESP32Servo
  ESP32PWM::allocateTimer(0);
  ESP32PWM::allocateTimer(1);
  ESP32PWM::allocateTimer(2);
  ESP32PWM::allocateTimer(3);

  servo1.setPeriodHertz(50);
  servo2.setPeriodHertz(50);
  servo3.setPeriodHertz(50);

  // Gắn chân điều khiển cho 3 servo
  servo1.attach(SERVO1_PIN, SERVO_MIN_US, SERVO_MAX_US);
  servo2.attach(SERVO2_PIN, SERVO_MIN_US, SERVO_MAX_US);
  servo3.attach(SERVO3_PIN, SERVO_MIN_US, SERVO_MAX_US);

  // Đặt tất cả về trạng thái DỪNG ngay từ đầu
  stopServo(1);
  stopServo(2);
  stopServo(3);

  // Cấu hình Wi-Fi chế độ đồng thời: AP (Điểm phát) + STA (Trạm thu)
  WiFi.mode(WIFI_AP_STA);
  WiFi.setSleep(false); // Tắt sleep để phản hồi web siêu nhanh

  // Phát AP để cấu hình ban đầu
  WiFi.softAP(AP_NAME);
  Serial.print("[AP] Da tao diem phat Wi-Fi: ");
  Serial.println(AP_NAME);
  Serial.print("[AP] Truy cap IP: http://");
  Serial.println(WiFi.softAPIP());

  // Tự động kết nối Wi-Fi đã lưu nếu có
  String savedSSID = preferences.getString("ssid", "");
  String savedPass = preferences.getString("pass", "");

  if (savedSSID.length() > 0) {
    Serial.printf("[WIFI] Tim thay Wi-Fi da luu: %s. Dang ket noi...\n", savedSSID.c_str());
    WiFi.begin(savedSSID.c_str(), savedPass.c_str());
    wifiConnecting = true;
    wifiConnectStartTime = millis();
  }

  // Khởi động Web Server
  setupWebRoutes();
}

// ================================================================
// LOOP (KHÔNG DÙNG DELAY ĐỂ KHÔNG CHẶN WEB)
// ================================================================
void loop() {
  server.handleClient();

  // Kiểm tra bộ đếm nhả hàng tự dừng cho 3 khay
  unsigned long now = millis();
  for (int i = 0; i < 3; i++) {
    if (dispenseTimers[i].active && now >= dispenseTimers[i].stopTime) {
      stopServo(i + 1);
      Serial.printf("[DISPENSE] Slot %d da het thoi gian -> TU DONG DUNG.\n", i + 1);
    }
  }

  // Xử lý timeout kết nối Wi-Fi (15 giây)
  if (wifiConnecting) {
    if (WiFi.status() == WL_CONNECTED) {
      wifiConnecting = false;
      Serial.println("\n[WIFI] KET NOI THANH CONG!");
      Serial.print("[WIFI] Dia chi IP moi: http://");
      Serial.println(WiFi.localIP());
    } else if (millis() - wifiConnectStartTime > 15000) {
      wifiConnecting = false;
      Serial.println("\n[WIFI] Ket noi timeout (15s). Vui long kiem tra lai ten va mat khau!");
    }
  }
}
