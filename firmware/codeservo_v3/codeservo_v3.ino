#include <WiFi.h>
#include <WebServer.h>
#include <ESP32Servo.h>
#include <Preferences.h>

// ================================================================
// FRESHVEND - ESP32-C3 SUPER MINI - 3 SERVO CALIBRATION (V3)
// Phien ban test do thong so ms cho co che day 2 lon (Lan 1 / Lan 2)
// ================================================================
#define SERVO1_PIN 4  // Slot 1 (Khay 1)
#define SERVO2_PIN 5  // Slot 2 (Khay 2)
#define SERVO3_PIN 6  // Slot 3 (Khay 3)

// Gia tri xung / goc cho Servo 360 do (Continuous Rotation)
#define SERVO_STOP    90
#define SERVO_FWD     180
#define SERVO_REV     0

#define SERVO_MIN_US  500
#define SERVO_MAX_US  2400

// Ten Access Point ESP32 tu phat
const char* AP_NAME = "ESP32-C3-SETUP";

// ================================================================
// TRANG THAI & BO DEM THOI GIAN CHO TUNG SERVO
// ================================================================
enum SlotMode {
  MODE_IDLE,
  MODE_MANUAL_FWD,
  MODE_MANUAL_REV,
  MODE_SEQ_FWD,
  MODE_SEQ_PAUSE,
  MODE_SEQ_REV
};

struct SlotController {
  SlotMode mode = MODE_IDLE;
  unsigned long phaseStartMs = 0;
  unsigned long seqFwdMs = 0;
  unsigned long seqPauseMs = 250;
  unsigned long seqRevMs = 0;
  unsigned long lastRunMs = 0;
  String lastDirection = "NONE";
};

Servo servo1;
Servo servo2;
Servo servo3;

Servo* servos[3] = { &servo1, &servo2, &servo3 };
int servoPins[3] = { SERVO1_PIN, SERVO2_PIN, SERVO3_PIN };
SlotController slots[3];

WebServer server(80);
Preferences preferences;
bool wifiConnecting = false;
unsigned long wifiConnectStartTime = 0;

// ================================================================
// GIAO DIEN WEB HTML + CSS + JS (DO MS TRUC TIEP & TEST 2 PHA)
// ================================================================
const char MAIN_PAGE[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>FreshVend V3 - Do Thong So 2 Lon</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
    body { background: #0f172a; color: #f8fafc; padding: 14px; display: flex; justify-content: center; }
    .container { width: 100%; max-width: 560px; }

    h1 { font-size: 21px; text-align: center; color: #38bdf8; margin-bottom: 4px; }
    p.subtitle { text-align: center; font-size: 13px; color: #94a3b8; margin-bottom: 14px; }

    .card { background: #1e293b; border-radius: 14px; padding: 15px; margin-bottom: 15px; border: 1px solid #334155; }
    .card-title { font-size: 15px; font-weight: 700; color: #f1f5f9; margin-bottom: 10px; display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .badge { font-size: 11px; padding: 3px 8px; border-radius: 6px; font-weight: 700; text-transform: uppercase; white-space: nowrap; }
    .badge-idle { background: #334155; color: #94a3b8; }
    .badge-run { background: #065f46; color: #34d399; }
    .badge-rev { background: #78350f; color: #fbbf24; }
    .badge-stop { background: #7f1d1d; color: #f87171; }

    .status-box { background: #090d16; border-radius: 8px; padding: 10px 12px; font-size: 13px; color: #cbd5e1; margin-bottom: 10px; line-height: 1.5; border-left: 4px solid #38bdf8; }

    .timer-box { background: #090d16; border: 1px solid #334155; border-radius: 10px; padding: 12px; margin-bottom: 10px; text-align: center; }
    .timer-label { font-size: 11px; color: #94a3b8; text-transform: uppercase; letter-spacing: 0.5px; }
    .timer-value { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 32px; font-weight: 800; color: #38bdf8; margin: 4px 0; }
    .timer-sub { font-size: 12px; color: #cbd5e1; min-height: 18px; }

    .btn-grid-4 { display: grid; grid-template-columns: 1fr 1fr 1fr 1fr; gap: 6px; }
    .btn-grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 8px; }
    button { border: none; border-radius: 8px; padding: 11px 8px; font-size: 13px; font-weight: 700; color: #fff; cursor: pointer; transition: 0.12s; }
    button:active { transform: scale(0.97); opacity: 0.85; }

    .btn-fwd { background: #2563eb; }
    .btn-stop { background: #dc2626; }
    .btn-rev { background: #d97706; }
    .btn-lap { background: #7c3aed; }
    .btn-seq1 { background: #059669; width: 100%; margin-top: 8px; padding: 12px; }
    .btn-seq2 { background: #0891b2; width: 100%; margin-top: 8px; padding: 12px; }
    .btn-panic { background: #b91c1c; width: 100%; padding: 12px; font-size: 14px; margin-bottom: 14px; border: 1px solid #ef4444; }
    .btn-wifi { background: #0284c7; width: 100%; margin-top: 8px; padding: 11px; }
    .btn-mini { background: #334155; color: #e2e8f0; padding: 6px 8px; font-size: 11px; border-radius: 6px; }

    .section-box { background: #0f172a; border: 1px solid #334155; border-radius: 10px; padding: 11px; margin-top: 10px; }
    .section-title { font-size: 12px; font-weight: 700; color: #38bdf8; margin-bottom: 8px; text-transform: uppercase; }

    label { font-size: 12px; color: #94a3b8; display: block; margin-top: 6px; }
    input, select { width: 100%; padding: 8px 10px; border: 1px solid #475569; border-radius: 8px; background: #1e293b; color: #fff; font-size: 14px; margin-top: 4px; }
    input:focus, select:focus { outline: none; border-color: #38bdf8; }

    .row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
    .lap-log { margin-top: 8px; font-size: 12px; color: #cbd5e1; background: #090d16; border-radius: 8px; padding: 8px 10px; max-height: 110px; overflow-y: auto; line-height: 1.5; }
    .quick-assign { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
    .hint { font-size: 11px; color: #64748b; margin-top: 6px; line-height: 1.4; }
    details summary { cursor: pointer; font-size: 14px; font-weight: 700; color: #e2e8f0; }
  </style>
</head>
<body>

<div class="container">
  <h1>FreshVend V3 - Đo Thông Số 2 Lon</h1>
  <p class="subtitle">Đếm ms trực tiếp & Test chu kỳ Tiến → Dừng → Lùi cho từng khay</p>

  <button class="btn-panic" onclick="stopAll()">⛔ DỪNG KHẨN CẤP TẤT CẢ SERVO</button>

  <!-- WI-FI (Gọn trong thẻ đóng mở được để đỡ chiếm màn hình khi test) -->
  <div class="card">
    <details>
      <summary>Cấu Hình Wi-Fi (2.4GHz) — <span id="wifiBadge" class="badge badge-idle">Đang đọc...</span></summary>
      <div style="margin-top:10px;">
        <div class="status-box" id="wifiStatusText">Đang kiểm tra kết nối...</div>
        <button class="btn-wifi" style="background:#475569;" onclick="scanWifi()">1. Quét Tìm Wi-Fi Xung Quanh</button>
        <label>Chọn Wi-Fi tìm thấy:</label>
        <select id="wifiSelect" onchange="selectScannedWifi(this.value)">
          <option value="">-- Bấm "Quét Tìm" ở trên --</option>
        </select>
        <label>Hoặc tự nhập tên Wi-Fi (SSID 2.4GHz):</label>
        <input type="text" id="manualSsid" placeholder="Tên Wi-Fi 2.4GHz">
        <label>Mật khẩu Wi-Fi:</label>
        <input type="password" id="wifiPass" placeholder="Mật khẩu Wi-Fi">
        <button class="btn-wifi" onclick="connectWifi()">2. Lưu & Kết Nối Wi-Fi</button>
      </div>
    </details>
  </div>

  <!-- 3 KHAY SERVO -->
  <div id="servoContainer"></div>
</div>

<script>
  const pins = [4, 5, 6];
  const items = ["Khay 1 (Slot 1)", "Khay 2 (Slot 2)", "Khay 3 (Slot 3)"];

  // Trang thai dong ho bam gio tren trinh duyet cho tung slot
  const timers = {
    1: { running: false, startPerf: 0, dir: 'NONE', lastMs: 0, lastDir: 'NONE', rafId: null, seqTimer: null },
    2: { running: false, startPerf: 0, dir: 'NONE', lastMs: 0, lastDir: 'NONE', rafId: null, seqTimer: null },
    3: { running: false, startPerf: 0, dir: 'NONE', lastMs: 0, lastDir: 'NONE', rafId: null, seqTimer: null }
  };

  function loadSaved(slot, key, fallback) {
    const v = localStorage.getItem(`fv3_s${slot}_${key}`);
    return v !== null ? v : fallback;
  }

  function saveField(slot, key, val) {
    localStorage.setItem(`fv3_s${slot}_${key}`, val);
  }

  let html = '';
  for (let i = 1; i <= 3; i++) {
    const f1 = loadSaved(i, 'fwd1', 1500);
    const r1 = loadSaved(i, 'rev1', 1400);
    const f2 = loadSaved(i, 'fwd2', 2800);
    const r2 = loadSaved(i, 'rev2', 2600);
    const ps = loadSaved(i, 'pause', 250);

    html += `
    <div class="card">
      <div class="card-title">
        <span>${items[i - 1]} <span style="font-size:12px;color:#38bdf8;">(GPIO ${pins[i - 1]})</span></span>
        <span class="badge badge-stop" id="badge${i}">ĐANG DỪNG</span>
      </div>

      <!-- BO DEM MS TRUC TIEP -->
      <div class="timer-box">
        <div class="timer-label">Đồng Hồ Đo Thời Gian Chạy</div>
        <div class="timer-value" id="clock${i}">0 ms</div>
        <div class="timer-sub" id="clockSub${i}">Sẵn sàng đo thủ công</div>
      </div>

      <div class="btn-grid-4">
        <button class="btn-fwd" onclick="manualMove(${i}, 'fwd')">▶ TIẾN</button>
        <button class="btn-lap" onclick="markLap(${i})">📍 MỐC</button>
        <button class="btn-stop" onclick="manualStop(${i})">■ DỪNG</button>
        <button class="btn-rev" onclick="manualMove(${i}, 'rev')">◀ LÙI</button>
      </div>

      <div class="quick-assign">
        <button class="btn-mini" onclick="assignLast(${i}, 'fwd1')">Gán → Tiến Lần 1</button>
        <button class="btn-mini" onclick="assignLast(${i}, 'rev1')">Gán → Lùi Lần 1</button>
        <button class="btn-mini" onclick="assignLast(${i}, 'fwd2')">Gán → Tiến Lần 2</button>
        <button class="btn-mini" onclick="assignLast(${i}, 'rev2')">Gán → Lùi Lần 2</button>
        <button class="btn-mini" onclick="clearLog(${i})">Xóa log</button>
      </div>

      <div class="lap-log" id="log${i}">Chưa có mốc đo nào. Bấm ▶ TIẾN rồi bấm 📍 MỐC hoặc ■ DỪNG để ghi ms.</div>

      <!-- TEST TU DONG 2 PHA -->
      <div class="section-box">
        <div class="section-title">Test Chu Kỳ Tự Động (ESP32 tự canh ms)</div>

        <label>Thời gian nghỉ chuyển chiều Tiến → Lùi (ms):</label>
        <input type="number" id="pause${i}" value="${ps}" step="50" min="0" max="2000" onchange="saveField(${i},'pause',this.value)">

        <div class="row-2" style="margin-top:6px;">
          <div>
            <label>Lần 1 - Tiến X (ms):</label>
            <input type="number" id="fwd1_${i}" value="${f1}" step="50" min="50" max="20000" onchange="saveField(${i},'fwd1',this.value)">
          </div>
          <div>
            <label>Lần 1 - Lùi về (ms):</label>
            <input type="number" id="rev1_${i}" value="${r1}" step="50" min="0" max="20000" onchange="saveField(${i},'rev1',this.value)">
          </div>
        </div>
        <button class="btn-seq1" onclick="runSequence(${i}, 1)">⚡ TEST LẦN 1 (Chẵn / Lon 1: Tiến → Lùi)</button>

        <div class="row-2" style="margin-top:8px;">
          <div>
            <label>Lần 2 - Tiến Y (ms):</label>
            <input type="number" id="fwd2_${i}" value="${f2}" step="50" min="50" max="20000" onchange="saveField(${i},'fwd2',this.value)">
          </div>
          <div>
            <label>Lần 2 - Lùi về (ms):</label>
            <input type="number" id="rev2_${i}" value="${r2}" step="50" min="0" max="20000" onchange="saveField(${i},'rev2',this.value)">
          </div>
        </div>
        <button class="btn-seq2" onclick="runSequence(${i}, 2)">⚡ TEST LẦN 2 (Lẻ / Lon 2: Tiến → Lùi)</button>
      </div>

      <div class="hint" id="hint${i}">Mẹo: Dùng đo thủ công để ước lượng khoảng X, Y rồi test lại bằng nút Tự Động để tinh chỉnh từng 50ms.</div>
    </div>
    `;
  }
  document.getElementById('servoContainer').innerHTML = html;

  function appendLog(slot, text) {
    const el = document.getElementById(`log${slot}`);
    if (el.dataset.hasEntry !== '1') {
      el.innerHTML = '';
      el.dataset.hasEntry = '1';
    }
    const line = document.createElement('div');
    line.textContent = text;
    el.prepend(line);
  }

  function clearLog(slot) {
    const el = document.getElementById(`log${slot}`);
    el.dataset.hasEntry = '0';
    el.textContent = 'Đã xóa log đo.';
  }

  function stopBrowserClock(slot) {
    const t = timers[slot];
    t.running = false;
    if (t.rafId) {
      cancelAnimationFrame(t.rafId);
      t.rafId = null;
    }
    if (t.seqTimer) {
      clearTimeout(t.seqTimer);
      t.seqTimer = null;
    }
  }

  function startBrowserClock(slot, label, dir) {
    stopBrowserClock(slot);
    const t = timers[slot];
    t.running = true;
    t.startPerf = performance.now();
    t.dir = dir;
    document.getElementById(`clockSub${slot}`).textContent = label;

    function tick() {
      if (!t.running) return;
      const elapsed = Math.round(performance.now() - t.startPerf);
      document.getElementById(`clock${slot}`).textContent = `${elapsed} ms`;
      t.rafId = requestAnimationFrame(tick);
    }
    tick();
  }

  function manualMove(slot, dir) {
    fetch(`/control?slot=${slot}&action=${dir}`)
      .then(r => r.json())
      .then(res => {
        if (!res.ok) return;
        updateBadge(slot, dir);
        startBrowserClock(slot, dir === 'fwd' ? 'Đang chạy TIẾN...' : 'Đang chạy LÙI...', dir.toUpperCase());
      })
      .catch(() => alert('Không kết nối được ESP32!'));
  }

  function manualStop(slot) {
    fetch(`/control?slot=${slot}&action=stop`)
      .then(r => r.json())
      .then(res => {
        stopBrowserClock(slot);
        updateBadge(slot, 'stop');
        const hwMs = typeof res.elapsedMs === 'number' ? res.elapsedMs : Math.round(performance.now() - timers[slot].startPerf);
        const dir = res.lastDirection || timers[slot].dir || 'NONE';
        if (dir !== 'NONE' && hwMs > 0) {
          timers[slot].lastMs = hwMs;
          timers[slot].lastDir = dir;
          document.getElementById(`clock${slot}`).textContent = `${hwMs} ms`;
          document.getElementById(`clockSub${slot}`).textContent = `Đã dừng (${dir}: ${hwMs} ms theo ESP32)`;
          appendLog(slot, `■ DỪNG [${dir}]: ${hwMs} ms (ESP32)`);
        } else {
          document.getElementById(`clockSub${slot}`).textContent = 'Đã dừng';
        }
      })
      .catch(() => alert('Không kết nối được ESP32!'));
  }

  function markLap(slot) {
    fetch(`/lap?slot=${slot}`)
      .then(r => r.json())
      .then(res => {
        if (!res.ok) {
          alert(res.msg || 'Servo chưa chạy để đánh dấu mốc!');
          return;
        }
        const ms = res.elapsedMs;
        const dir = res.direction;
        timers[slot].lastMs = ms;
        timers[slot].lastDir = dir;
        document.getElementById(`clockSub${slot}`).textContent = `Vừa chốt mốc [${dir}]: ${ms} ms`;
        appendLog(slot, `📍 MỐC [${dir}]: ${ms} ms (đang chạy tiếp)`);
      })
      .catch(() => alert('Lỗi kết nối ESP32!'));
  }

  function assignLast(slot, targetKey) {
    const ms = timers[slot].lastMs;
    if (!ms || ms <= 0) {
      alert('Chưa có giá trị ms vừa đo! Hãy bấm TIẾN/LÙI rồi bấm MỐC hoặc DỪNG trước.');
      return;
    }
    const inputId = `${targetKey}_${slot}`;
    const inputEl = document.getElementById(inputId);
    if (inputEl) {
      inputEl.value = ms;
      saveField(slot, targetKey, ms);
      document.getElementById(`hint${slot}`).textContent = `Đã gán ${ms} ms vào ô ${targetKey}.`;
    }
  }

  function runSequence(slot, round) {
    const fwdMs = parseInt(document.getElementById(`fwd${round}_${slot}`).value || '0', 10);
    const revMs = parseInt(document.getElementById(`rev${round}_${slot}`).value || '0', 10);
    const pauseMs = parseInt(document.getElementById(`pause${slot}`).value || '250', 10);

    if (fwdMs < 50) {
      alert('Thời gian Tiến phải >= 50 ms!');
      return;
    }

    fetch(`/sequence?slot=${slot}&fwdMs=${fwdMs}&pauseMs=${pauseMs}&revMs=${revMs}`)
      .then(r => r.json())
      .then(res => {
        if (!res.ok) {
          alert(res.msg || 'Lỗi chạy chu kỳ!');
          return;
        }
        const totalMs = fwdMs + (revMs > 0 ? pauseMs + revMs : 0);
        updateBadge(slot, 'seq');
        startBrowserClock(slot, `Đang chạy Lần ${round}: Tiến ${fwdMs}ms → Lùi ${revMs}ms`, 'SEQ');
        document.getElementById(`hint${slot}`).textContent = `Lần ${round}: Tiến ${fwdMs}ms, nghỉ ${pauseMs}ms, lùi ${revMs}ms...`;

        timers[slot].seqTimer = setTimeout(() => {
          stopBrowserClock(slot);
          updateBadge(slot, 'stop');
          document.getElementById(`clock${slot}`).textContent = `${totalMs} ms`;
          document.getElementById(`clockSub${slot}`).textContent = `Xong Lần ${round} (Tiến ${fwdMs}ms / Lùi ${revMs}ms)`;
          document.getElementById(`hint${slot}`).textContent = `Hoàn tất Lần ${round}: Tiến ${fwdMs}ms → Lùi ${revMs}ms.`;
          appendLog(slot, `⚡ Lần ${round}: Tiến ${fwdMs}ms + Nghỉ ${pauseMs}ms + Lùi ${revMs}ms`);
        }, totalMs + 60);
      })
      .catch(() => alert('Không kết nối được ESP32!'));
  }

  function stopAll() {
    fetch('/stopall')
      .then(() => {
        for (let i = 1; i <= 3; i++) {
          stopBrowserClock(i);
          updateBadge(i, 'stop');
          document.getElementById(`clockSub${i}`).textContent = 'Đã dừng khẩn cấp';
        }
      })
      .catch(() => alert('Lỗi gửi lệnh dừng khẩn cấp!'));
  }

  function updateBadge(slot, act) {
    const b = document.getElementById(`badge${slot}`);
    if (act === 'stop') {
      b.className = 'badge badge-stop';
      b.innerText = 'ĐANG DỪNG';
    } else if (act === 'fwd') {
      b.className = 'badge badge-run';
      b.innerText = 'TIẾN';
    } else if (act === 'rev') {
      b.className = 'badge badge-rev';
      b.innerText = 'LÙI';
    } else if (act === 'seq') {
      b.className = 'badge badge-run';
      b.innerText = 'CHẠY CHU KỲ';
    }
  }

  function scanWifi() {
    const select = document.getElementById('wifiSelect');
    select.innerHTML = '<option value="">Đang quét sóng Wi-Fi...</option>';
    fetch('/scan')
      .then(r => r.json())
      .then(data => {
        select.innerHTML = '<option value="">-- Chọn mạng Wi-Fi --</option>';
        if (!data.networks || data.networks.length === 0) {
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
    if (val) document.getElementById('manualSsid').value = val;
  }

  function connectWifi() {
    const ssid = document.getElementById('manualSsid').value.trim();
    const pass = document.getElementById('wifiPass').value;
    if (!ssid) {
      alert('Vui lòng chọn hoặc tự nhập tên Wi-Fi!');
      return;
    }
    document.getElementById('wifiStatusText').innerText = `Đang gửi lệnh kết nối tới mạng: ${ssid}...`;
    fetch(`/connect?ssid=${encodeURIComponent(ssid)}&pass=${encodeURIComponent(pass)}`)
      .then(r => r.json())
      .then(() => {
        alert('Đã lưu! ESP32 đang kết nối. Vui lòng đợi khoảng 5-10 giây.');
      })
      .catch(() => alert('Lỗi gửi thông tin Wi-Fi'));
  }

  function checkStatus() {
    fetch('/status')
      .then(r => r.json())
      .then(st => {
        const badge = document.getElementById('wifiBadge');
        const box = document.getElementById('wifiStatusText');
        if (st.connected) {
          badge.className = 'badge badge-run';
          badge.innerText = 'ĐÃ KẾT NỐI';
          box.innerHTML = `✅ <b>Đã vào Wi-Fi:</b> ${st.ssid}<br>🌐 <b>IP máy:</b> <span style="color:#38bdf8;font-weight:bold;">${st.ip}</span>`;
        } else {
          badge.className = 'badge badge-stop';
          badge.innerText = 'CHƯA VÀO WIFI';
          box.innerHTML = `⚠️ <b>Chưa kết nối Wi-Fi phòng.</b><br>Đang phát AP: <b>${st.ap_ssid}</b> (IP: 192.168.4.1)`;
        }
      })
      .catch(() => {});
  }

  setInterval(checkStatus, 4000);
  checkStatus();
</script>
</body>
</html>
)rawliteral";

// ================================================================
// HAM DIEU KHIEN SERVO
// ================================================================
void writeServo(int slot, int angle) {
  if (slot < 1 || slot > 3) return;
  servos[slot - 1]->write(angle);
}

void stopSlot(int slot) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  SlotController& sc = slots[idx];

  if (sc.mode == MODE_MANUAL_FWD || sc.mode == MODE_SEQ_FWD) {
    sc.lastRunMs = millis() - sc.phaseStartMs;
    sc.lastDirection = "FWD";
  } else if (sc.mode == MODE_MANUAL_REV || sc.mode == MODE_SEQ_REV) {
    sc.lastRunMs = millis() - sc.phaseStartMs;
    sc.lastDirection = "REV";
  }

  writeServo(slot, SERVO_STOP);
  sc.mode = MODE_IDLE;
  Serial.printf("[SLOT %d] STOP (Last: %s %lu ms)\n", slot, sc.lastDirection.c_str(), sc.lastRunMs);
}

void startManualFwd(int slot) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  slots[idx].mode = MODE_MANUAL_FWD;
  slots[idx].phaseStartMs = millis();
  slots[idx].lastRunMs = 0;
  slots[idx].lastDirection = "FWD";
  writeServo(slot, SERVO_FWD);
  Serial.printf("[SLOT %d] MANUAL FWD START\n", slot);
}

void startManualRev(int slot) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  slots[idx].mode = MODE_MANUAL_REV;
  slots[idx].phaseStartMs = millis();
  slots[idx].lastRunMs = 0;
  slots[idx].lastDirection = "REV";
  writeServo(slot, SERVO_REV);
  Serial.printf("[SLOT %d] MANUAL REV START\n", slot);
}

void startSequence(int slot, unsigned long fwdMs, unsigned long pauseMs, unsigned long revMs) {
  if (slot < 1 || slot > 3) return;
  int idx = slot - 1;
  SlotController& sc = slots[idx];
  sc.seqFwdMs = fwdMs;
  sc.seqPauseMs = pauseMs;
  sc.seqRevMs = revMs;
  sc.mode = MODE_SEQ_FWD;
  sc.phaseStartMs = millis();
  writeServo(slot, SERVO_FWD);
  Serial.printf("[SLOT %d] SEQUENCE START: FWD=%lums, PAUSE=%lums, REV=%lums\n", slot, fwdMs, pauseMs, revMs);
}

// ================================================================
// WEB ROUTES
// ================================================================
void setupWebRoutes() {
  server.on("/", HTTP_GET, []() {
    server.send_P(200, "text/html", MAIN_PAGE);
  });

  server.on("/scan", HTTP_GET, []() {
    int n = WiFi.scanNetworks(false, true);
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
  });

  server.on("/connect", HTTP_GET, []() {
    String ssid = server.arg("ssid");
    String pass = server.arg("pass");
    if (ssid.length() == 0) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"SSID empty\"}");
      return;
    }
    preferences.putString("ssid", ssid);
    preferences.putString("pass", pass);
    WiFi.disconnect();
    WiFi.begin(ssid.c_str(), pass.c_str());
    wifiConnecting = true;
    wifiConnectStartTime = millis();
    server.send(200, "application/json", "{\"ok\":true}");
  });

  server.on("/status", HTTP_GET, []() {
    bool connected = (WiFi.status() == WL_CONNECTED);
    String json = "{";
    json += "\"connected\":" + String(connected ? "true" : "false") + ",";
    json += "\"ssid\":\"" + (connected ? WiFi.SSID() : "") + "\",";
    json += "\"ip\":\"" + (connected ? WiFi.localIP().toString() : "") + "\",";
    json += "\"ap_ssid\":\"" + String(AP_NAME) + "\"";
    json += "}";
    server.send(200, "application/json", json);
  });

  server.on("/control", HTTP_GET, []() {
    int slot = server.arg("slot").toInt();
    String action = server.arg("action");
    if (slot < 1 || slot > 3) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Invalid slot\"}");
      return;
    }

    if (action == "fwd") {
      startManualFwd(slot);
      server.send(200, "application/json", "{\"ok\":true,\"action\":\"fwd\"}");
    } else if (action == "rev") {
      startManualRev(slot);
      server.send(200, "application/json", "{\"ok\":true,\"action\":\"rev\"}");
    } else if (action == "stop") {
      stopSlot(slot);
      SlotController& sc = slots[slot - 1];
      String json = "{\"ok\":true,\"action\":\"stop\",\"elapsedMs\":" + String(sc.lastRunMs) +
                    ",\"lastDirection\":\"" + sc.lastDirection + "\"}";
      server.send(200, "application/json", json);
    } else {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Unknown action\"}");
    }
  });

  server.on("/lap", HTTP_GET, []() {
    int slot = server.arg("slot").toInt();
    if (slot < 1 || slot > 3) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Invalid slot\"}");
      return;
    }
    SlotController& sc = slots[slot - 1];
    if (sc.mode != MODE_MANUAL_FWD && sc.mode != MODE_MANUAL_REV) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Servo dang dung, khong the danh dau moc!\"}");
      return;
    }
    unsigned long elapsed = millis() - sc.phaseStartMs;
    String dir = (sc.mode == MODE_MANUAL_FWD) ? "FWD" : "REV";
    Serial.printf("[SLOT %d] LAP [%s]: %lu ms\n", slot, dir.c_str(), elapsed);
    server.send(200, "application/json", "{\"ok\":true,\"elapsedMs\":" + String(elapsed) + ",\"direction\":\"" + dir + "\"}");
  });

  server.on("/sequence", HTTP_GET, []() {
    int slot = server.arg("slot").toInt();
    long fwdMs = server.arg("fwdMs").toInt();
    long pauseMs = server.hasArg("pauseMs") ? server.arg("pauseMs").toInt() : 250;
    long revMs = server.hasArg("revMs") ? server.arg("revMs").toInt() : 0;

    if (slot < 1 || slot > 3) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Invalid slot\"}");
      return;
    }
    if (fwdMs < 50 || fwdMs > 20000 || pauseMs < 0 || pauseMs > 5000 || revMs < 0 || revMs > 20000) {
      server.send(400, "application/json", "{\"ok\":false,\"msg\":\"Thong so ms khong hop le\"}");
      return;
    }

    startSequence(slot, (unsigned long)fwdMs, (unsigned long)pauseMs, (unsigned long)revMs);
    server.send(200, "application/json", "{\"ok\":true}");
  });

  server.on("/stopall", HTTP_GET, []() {
    stopSlot(1);
    stopSlot(2);
    stopSlot(3);
    server.send(200, "application/json", "{\"ok\":true}");
  });

  server.begin();
  Serial.println("[WEB] Web server V3 khoi dong thanh cong port 80.");
}

// ================================================================
// SETUP & LOOP
// ================================================================
void setup() {
  Serial.begin(115200);
  delay(500);

  Serial.println("\n==========================================");
  Serial.println("  FRESHVEND - ESP32-C3 CALIBRATION V3     ");
  Serial.println("==========================================");

  preferences.begin("freshvend-wifi", false);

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

  stopSlot(1);
  stopSlot(2);
  stopSlot(3);

  WiFi.mode(WIFI_AP_STA);
  WiFi.setSleep(false);

  WiFi.softAP(AP_NAME);
  Serial.print("[AP] Wi-Fi AP: ");
  Serial.println(AP_NAME);
  Serial.print("[AP] IP: http://");
  Serial.println(WiFi.softAPIP());

  String savedSSID = preferences.getString("ssid", "");
  String savedPass = preferences.getString("pass", "");
  if (savedSSID.length() > 0) {
    Serial.printf("[WIFI] Dang ket noi Wi-Fi da luu: %s...\n", savedSSID.c_str());
    WiFi.begin(savedSSID.c_str(), savedPass.c_str());
    wifiConnecting = true;
    wifiConnectStartTime = millis();
  }

  setupWebRoutes();
}

void loop() {
  server.handleClient();

  unsigned long now = millis();
  for (int i = 0; i < 3; i++) {
    int slot = i + 1;
    SlotController& sc = slots[i];

    if (sc.mode == MODE_SEQ_FWD) {
      if (now - sc.phaseStartMs >= sc.seqFwdMs) {
        if (sc.seqRevMs == 0) {
          stopSlot(slot);
        } else if (sc.seqPauseMs == 0) {
          sc.mode = MODE_SEQ_REV;
          sc.phaseStartMs = now;
          writeServo(slot, SERVO_REV);
          Serial.printf("[SLOT %d] SEQ -> REV (%lu ms)\n", slot, sc.seqRevMs);
        } else {
          sc.mode = MODE_SEQ_PAUSE;
          sc.phaseStartMs = now;
          writeServo(slot, SERVO_STOP);
          Serial.printf("[SLOT %d] SEQ -> PAUSE (%lu ms)\n", slot, sc.seqPauseMs);
        }
      }
    } else if (sc.mode == MODE_SEQ_PAUSE) {
      if (now - sc.phaseStartMs >= sc.seqPauseMs) {
        sc.mode = MODE_SEQ_REV;
        sc.phaseStartMs = now;
        writeServo(slot, SERVO_REV);
        Serial.printf("[SLOT %d] SEQ -> REV (%lu ms)\n", slot, sc.seqRevMs);
      }
    } else if (sc.mode == MODE_SEQ_REV) {
      if (now - sc.phaseStartMs >= sc.seqRevMs) {
        stopSlot(slot);
        Serial.printf("[SLOT %d] SEQ DONE.\n", slot);
      }
    }
  }

  if (wifiConnecting) {
    if (WiFi.status() == WL_CONNECTED) {
      wifiConnecting = false;
      Serial.print("\n[WIFI] Da ket noi! IP: http://");
      Serial.println(WiFi.localIP());
    } else if (now - wifiConnectStartTime > 15000) {
      wifiConnecting = false;
      Serial.println("\n[WIFI] Ket noi timeout (15s).");
    }
  }
}
