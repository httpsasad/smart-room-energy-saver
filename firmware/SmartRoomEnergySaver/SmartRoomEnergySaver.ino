/*
  Smart Room Energy Saver
  -----------------------
  ESP32 + PIR motion sensor + LDR ambient-light sensor
  + LED light + optional 5 V fan + local web dashboard.

  Safety: this is a LOW-VOLTAGE prototype. Do not connect household mains
  wiring to the ESP32, breadboard, LED circuit, or fan driver.
*/

#include <WiFi.h>
#include <WebServer.h>
#include <Preferences.h>
#include <ESPmDNS.h>

// -----------------------------------------------------------------------------
// User configuration
// -----------------------------------------------------------------------------
// Replace these with your Wi-Fi details. If connection fails, the ESP32 starts
// its own access point so the dashboard remains available for the demo.
static const char* WIFI_SSID = "YOUR_WIFI_NAME";
static const char* WIFI_PASSWORD = "YOUR_WIFI_PASSWORD";

static const char* AP_SSID_PREFIX = "SmartRoom-Setup";
// The setup AP password is generated from the ESP32 MAC address and printed
// to Serial Monitor, so no shared default password is published in the repo.
static const char* MDNS_NAME = "smartroom";       // http://smartroom.local

// Set to 1 after installing the Adafruit DHT sensor library and wiring a
// DHT11/DHT22. The core project works without the temperature sensor.
#define ENABLE_TEMPERATURE_SENSOR 0
#define DHT_TYPE DHT22

// Pin assignment from the proposal.
static const uint8_t PIR_PIN = 27;   // Digital input
static const uint8_t LDR_PIN = 34;   // ADC1 input (safe with Wi-Fi)
static const uint8_t LED_PIN = 26;   // Digital output through 220 ohm resistor
static const uint8_t FAN_PIN = 25;   // Digital output to MOSFET/transistor driver
static const uint8_t DHT_PIN = 4;    // Optional temperature sensor
static const uint8_t STATUS_LED_PIN = 2;

// Wiring assumed for the LDR: 3.3V -> LDR -> GPIO34 -> 10k resistor -> GND.
// With that wiring, brighter light produces a higher ADC value. Set this to
// false if your divider is wired in the opposite direction.
static const bool LDR_BRIGHTER_IS_HIGHER = true;

// Calibrate these two values for your room/sensor during testing.
static const int LDR_DARK_ADC = 300;
static const int LDR_BRIGHT_ADC = 3300;

static const uint32_t PIR_WARMUP_MS = 15000;
static const uint32_t SENSOR_INTERVAL_MS = 250;
static const uint32_t PIR_DEBOUNCE_MS = 100;
static const bool LOG_CSV_TO_SERIAL = true;

// Used only for an estimated energy figure on the dashboard. This is not a
// measurement. Change it to the load you are modelling.
static const float LIGHT_LOAD_WATTS = 9.0f;
static const float FAN_LOAD_WATTS = 5.0f;

#if ENABLE_TEMPERATURE_SENSOR
  #include <DHT.h>
  DHT dht(DHT_PIN, DHT_TYPE);
#endif

WebServer server(80);
Preferences preferences;

// -----------------------------------------------------------------------------
// Settings and state
// -----------------------------------------------------------------------------
enum OverrideMode {
  MODE_AUTO,
  MODE_ON,
  MODE_OFF
};

struct Settings {
  float brightnessThresholdPct = 35.0f;
  float hysteresisPct = 5.0f;
  uint32_t noMotionTimeoutSec = 120;
  float fanTemperatureThresholdC = 28.0f;
  uint32_t manualOverrideMinutes = 15;
};

Settings settings;

bool pirRaw = false;
bool pirCandidate = false;
bool pirStable = false;
uint32_t pirCandidateSinceMs = 0;
uint32_t lastMotionMs = 0;
bool warmupFinishedAnnounced = false;

int ldrRawAdc = 0;
float brightnessPct = 0.0f;
bool brightnessInitialised = false;

bool occupied = false;
bool lightOn = false;
bool fanOn = false;
float temperatureC = NAN;
float humidityPct = NAN;

OverrideMode lightMode = MODE_AUTO;
OverrideMode fanMode = MODE_AUTO;
uint32_t lightOverrideUntilMs = 0;
uint32_t fanOverrideUntilMs = 0;

uint32_t lightOnSeconds = 0;
uint32_t fanOnSeconds = 0;
uint32_t lastSensorMs = 0;
uint32_t lastTemperatureMs = 0;
uint32_t lastSecondMs = 0;
uint32_t lastSerialLogMs = 0;
uint32_t lastCounterSaveMs = 0;

struct EventLogEntry {
  uint32_t uptimeSec;
  String message;
};

static const size_t MAX_EVENTS = 50;
EventLogEntry eventLog[MAX_EVENTS];
size_t eventCount = 0;
size_t nextEventIndex = 0;

// -----------------------------------------------------------------------------
// Helpers
// -----------------------------------------------------------------------------
String boolJson(bool value) {
  return value ? "true" : "false";
}

String modeToString(OverrideMode mode) {
  if (mode == MODE_ON) return "on";
  if (mode == MODE_OFF) return "off";
  return "auto";
}

OverrideMode modeFromString(const String& value) {
  if (value == "on") return MODE_ON;
  if (value == "off") return MODE_OFF;
  return MODE_AUTO;
}

void addEvent(const String& message) {
  eventLog[nextEventIndex].uptimeSec = millis() / 1000;
  eventLog[nextEventIndex].message = message;
  nextEventIndex = (nextEventIndex + 1) % MAX_EVENTS;
  if (eventCount < MAX_EVENTS) eventCount++;
  Serial.print("[event] ");
  Serial.println(message);
}

String jsonEscape(const String& input) {
  String output;
  output.reserve(input.length() + 8);
  for (size_t i = 0; i < input.length(); i++) {
    char c = input[i];
    if (c == '"' || c == '\\') {
      output += '\\';
      output += c;
    } else if (c == '\n') {
      output += "\\n";
    } else if (c == '\r') {
      output += "\\r";
    } else {
      output += c;
    }
  }
  return output;
}

void loadSettings() {
  preferences.begin("smartroom", false);
  settings.brightnessThresholdPct = preferences.getFloat("threshold", 35.0f);
  settings.hysteresisPct = preferences.getFloat("hysteresis", 5.0f);
  settings.noMotionTimeoutSec = preferences.getUInt("timeout", 120);
  settings.fanTemperatureThresholdC = preferences.getFloat("fanTemp", 28.0f);
  settings.manualOverrideMinutes = preferences.getUInt("overrideMin", 15);
  lightOnSeconds = preferences.getUInt("lightSec", 0);
  fanOnSeconds = preferences.getUInt("fanSec", 0);
}

void saveSettings() {
  preferences.putFloat("threshold", settings.brightnessThresholdPct);
  preferences.putFloat("hysteresis", settings.hysteresisPct);
  preferences.putUInt("timeout", settings.noMotionTimeoutSec);
  preferences.putFloat("fanTemp", settings.fanTemperatureThresholdC);
  preferences.putUInt("overrideMin", settings.manualOverrideMinutes);
}

void saveCounters() {
  preferences.putUInt("lightSec", lightOnSeconds);
  preferences.putUInt("fanSec", fanOnSeconds);
}

// -----------------------------------------------------------------------------
// Sensor processing
// -----------------------------------------------------------------------------
int medianOfFive(int values[5]) {
  for (int i = 0; i < 5; i++) {
    for (int j = i + 1; j < 5; j++) {
      if (values[j] < values[i]) {
        int temp = values[i];
        values[i] = values[j];
        values[j] = temp;
      }
    }
  }
  return values[2];
}

void updateBrightness() {
  int samples[5];
  for (int i = 0; i < 5; i++) {
    samples[i] = analogRead(LDR_PIN);
    delay(2);
  }

  ldrRawAdc = medianOfFive(samples);
  int directionalAdc = LDR_BRIGHTER_IS_HIGHER ? ldrRawAdc : (4095 - ldrRawAdc);
  int constrainedAdc = constrain(directionalAdc, LDR_DARK_ADC, LDR_BRIGHT_ADC);
  float measuredPct = (float)(constrainedAdc - LDR_DARK_ADC) * 100.0f /
                      (float)(LDR_BRIGHT_ADC - LDR_DARK_ADC);

  if (!brightnessInitialised) {
    brightnessPct = measuredPct;
    brightnessInitialised = true;
  } else {
    // Exponential moving average: responsive, but resistant to flicker.
    brightnessPct = (0.25f * measuredPct) + (0.75f * brightnessPct);
  }
}

void updateMotion(uint32_t nowMs) {
  if (nowMs < PIR_WARMUP_MS) {
    pirRaw = false;
    pirCandidate = false;
    pirStable = false;
    return;
  }

  if (!warmupFinishedAnnounced) {
    warmupFinishedAnnounced = true;
    addEvent("PIR warm-up complete");
  }

  pirRaw = digitalRead(PIR_PIN) == HIGH;
  if (pirRaw != pirCandidate) {
    pirCandidate = pirRaw;
    pirCandidateSinceMs = nowMs;
  }

  if (pirCandidate != pirStable && nowMs - pirCandidateSinceMs >= PIR_DEBOUNCE_MS) {
    pirStable = pirCandidate;
    if (pirStable) {
      addEvent("Motion detected");
    }
  }

  if (pirStable) {
    lastMotionMs = nowMs;
  }
}

void updateTemperature(uint32_t nowMs) {
#if ENABLE_TEMPERATURE_SENSOR
  if (nowMs - lastTemperatureMs < 2000) return;
  lastTemperatureMs = nowMs;
  float newTemperature = dht.readTemperature();
  float newHumidity = dht.readHumidity();
  if (!isnan(newTemperature)) temperatureC = newTemperature;
  if (!isnan(newHumidity)) humidityPct = newHumidity;
#else
  (void)nowMs;
#endif
}

// -----------------------------------------------------------------------------
// Control logic
// -----------------------------------------------------------------------------
bool automaticLightDecision() {
  if (!occupied) return false;

  float switchOnBelow = settings.brightnessThresholdPct - settings.hysteresisPct;
  float switchOffAbove = settings.brightnessThresholdPct + settings.hysteresisPct;

  if (brightnessPct < switchOnBelow) return true;
  if (brightnessPct > switchOffAbove) return false;

  // Inside the hysteresis band, keep the previous state to prevent flicker.
  return lightOn;
}

bool automaticFanDecision() {
  if (!occupied) return false;
  if (isnan(temperatureC)) {
    // Without a temperature sensor, the fan acts as occupancy ventilation.
    return true;
  }
  if (temperatureC >= settings.fanTemperatureThresholdC) return true;
  if (temperatureC <= settings.fanTemperatureThresholdC - 1.0f) return false;
  return fanOn;
}

void expireOverrides(uint32_t nowMs) {
  if (lightMode != MODE_AUTO && (int32_t)(nowMs - lightOverrideUntilMs) >= 0) {
    lightMode = MODE_AUTO;
    addEvent("Light manual override expired; automatic control resumed");
  }
  if (fanMode != MODE_AUTO && (int32_t)(nowMs - fanOverrideUntilMs) >= 0) {
    fanMode = MODE_AUTO;
    addEvent("Fan manual override expired; automatic control resumed");
  }
}

void setLight(bool desired) {
  if (desired == lightOn) return;
  lightOn = desired;
  digitalWrite(LED_PIN, lightOn ? HIGH : LOW);
  addEvent(lightOn ? "Light turned ON" : "Light turned OFF");
}

void setFan(bool desired) {
  if (desired == fanOn) return;
  fanOn = desired;
  digitalWrite(FAN_PIN, fanOn ? HIGH : LOW);
  addEvent(fanOn ? "Fan turned ON" : "Fan turned OFF");
}

void updateControl(uint32_t nowMs) {
  expireOverrides(nowMs);

  occupied = lastMotionMs > 0 &&
             (nowMs - lastMotionMs <= settings.noMotionTimeoutSec * 1000UL);

  bool desiredLight = automaticLightDecision();
  if (lightMode == MODE_ON) desiredLight = true;
  if (lightMode == MODE_OFF) desiredLight = false;

  bool desiredFan = automaticFanDecision();
  if (fanMode == MODE_ON) desiredFan = true;
  if (fanMode == MODE_OFF) desiredFan = false;

  setLight(desiredLight);
  setFan(desiredFan);
}

uint32_t overrideRemainingSec(OverrideMode mode, uint32_t untilMs, uint32_t nowMs) {
  if (mode == MODE_AUTO) return 0;
  if ((int32_t)(untilMs - nowMs) <= 0) return 0;
  return (untilMs - nowMs + 999) / 1000;
}

// -----------------------------------------------------------------------------
// Web dashboard
// -----------------------------------------------------------------------------
const char DASHBOARD_HTML[] PROGMEM = R"rawliteral(
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#07111f">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="Smart Room">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="icon" href="/icon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="/icon.svg">
<title>Smart Room Energy Saver</title>
<style>
  :root{color-scheme:dark;--bg:#07111f;--panel:#0d1d31;--panel2:#10263f;--text:#eef6ff;--muted:#9db4cc;--accent:#18c8b9;--amber:#ffc857;--red:#ff6b6b;--border:#1e3a56}
  *{box-sizing:border-box} body{margin:0;font-family:Inter,system-ui,-apple-system,Segoe UI,Roboto,Arial,sans-serif;background:radial-gradient(circle at top left,#12365d 0,#07111f 42%);color:var(--text)}
  main{max-width:1120px;margin:0 auto;padding:28px 18px 44px} header{display:flex;justify-content:space-between;gap:16px;align-items:flex-end;flex-wrap:wrap;margin-bottom:22px}
  h1{margin:0;font-size:clamp(30px,5vw,52px);line-height:1.02;letter-spacing:-.04em} .sub{color:var(--muted);margin-top:8px}
  .pill{border:1px solid var(--border);background:rgba(13,29,49,.82);padding:10px 14px;border-radius:999px;color:var(--muted)} .dot{display:inline-block;width:9px;height:9px;border-radius:50%;background:var(--accent);margin-right:8px;box-shadow:0 0 14px var(--accent)}
  .grid{display:grid;grid-template-columns:repeat(4,1fr);gap:14px} .card{background:linear-gradient(160deg,var(--panel2),var(--panel));border:1px solid var(--border);border-radius:20px;padding:18px;box-shadow:0 18px 40px rgba(0,0,0,.22)}
  .label{color:var(--muted);font-size:13px;text-transform:uppercase;letter-spacing:.12em} .value{font-size:34px;font-weight:800;margin-top:8px} .small{color:var(--muted);margin-top:6px;line-height:1.45}
  .on{color:var(--amber)} .off{color:#7f95ad} .good{color:var(--accent)} .bar{height:12px;background:#07111f;border:1px solid var(--border);border-radius:999px;overflow:hidden;margin-top:14px} .fill{height:100%;width:0;background:linear-gradient(90deg,#315f8f,var(--amber));transition:width .35s}
  .wide{grid-column:span 2} h2{margin:0 0 14px;font-size:20px} .buttons{display:flex;gap:9px;flex-wrap:wrap;margin-top:14px}
  button{border:1px solid var(--border);background:#0a1a2c;color:var(--text);padding:10px 14px;border-radius:12px;cursor:pointer;font-weight:700} button:hover{border-color:var(--accent)} button.primary{background:var(--accent);color:#04201d;border-color:var(--accent)}
  form{display:grid;grid-template-columns:repeat(2,1fr);gap:12px} label{color:var(--muted);font-size:13px} input{width:100%;margin-top:6px;background:#07111f;color:var(--text);border:1px solid var(--border);border-radius:11px;padding:11px}
  .events{max-height:260px;overflow:auto;display:grid;gap:8px} .event{display:flex;justify-content:space-between;gap:12px;border-bottom:1px solid rgba(255,255,255,.06);padding:8px 0;color:#d8e7f7} .event span:first-child{color:var(--muted);white-space:nowrap}
  footer{color:var(--muted);margin-top:18px;line-height:1.55} a{color:var(--accent)}
  @media(max-width:850px){.grid{grid-template-columns:repeat(2,1fr)}.wide{grid-column:span 2}} @media(max-width:540px){.grid{grid-template-columns:1fr}.wide{grid-column:span 1}form{grid-template-columns:1fr}}
</style>
</head>
<body>
<main>
  <header>
    <div><h1>Smart Room<br>Energy Saver</h1><div class="sub">Occupancy-aware lighting and fan control</div></div>
    <div class="pill"><span class="dot"></span><span id="connection">Connecting…</span></div>
  </header>

  <section class="grid">
    <article class="card"><div class="label">Room</div><div class="value" id="occupied">—</div><div class="small" id="motionInfo">Waiting for sensor data</div></article>
    <article class="card"><div class="label">Brightness</div><div class="value" id="brightness">—</div><div class="bar"><div class="fill" id="brightnessFill"></div></div><div class="small" id="rawAdc">LDR ADC —</div></article>
    <article class="card"><div class="label">Light</div><div class="value" id="light">—</div><div class="small" id="lightMode">Mode: auto</div><div class="buttons"><button onclick="control('light','on')">On</button><button onclick="control('light','off')">Off</button><button class="primary" onclick="control('light','auto')">Auto</button></div></article>
    <article class="card"><div class="label">Fan</div><div class="value" id="fan">—</div><div class="small" id="fanInfo">Mode: auto</div><div class="buttons"><button onclick="control('fan','on')">On</button><button onclick="control('fan','off')">Off</button><button class="primary" onclick="control('fan','auto')">Auto</button></div></article>

    <article class="card wide"><h2>Settings</h2>
      <form id="settingsForm">
        <label>Brightness threshold (%)<input name="threshold" type="number" min="5" max="90" step="1" required></label>
        <label>Hysteresis (%)<input name="hysteresis" type="number" min="0" max="20" step="1" required></label>
        <label>No-motion timeout (seconds)<input name="timeout" type="number" min="10" max="1800" step="10" required></label>
        <label>Fan temperature (°C)<input name="fanTemp" type="number" min="18" max="40" step="0.5" required></label>
        <label>Manual override (minutes)<input name="overrideMinutes" type="number" min="1" max="120" step="1" required></label>
        <div style="align-self:end"><button class="primary" type="submit" style="width:100%">Save settings</button></div>
      </form>
      <div class="small" id="settingsMessage"></div>
    </article>

    <article class="card wide"><h2>Recent events</h2><div class="events" id="events"><div class="small">Loading events…</div></div></article>
    <article class="card"><div class="label">Estimated energy</div><div class="value" id="energy">—</div><div class="small">Configured-load estimate, not a meter reading.</div></article>
    <article class="card"><div class="label">Device</div><div class="value" id="uptime" style="font-size:26px">—</div><div class="small" id="network">—</div></article>
  </section>
  <footer>Manual override automatically returns to Auto after the configured time. Download the <a href="/api/log.csv">event log CSV</a>.</footer>
</main>
<script>
let settingsLoaded=false;
const $=id=>document.getElementById(id);
function formatDuration(sec){sec=Math.max(0,Math.floor(sec));const h=Math.floor(sec/3600),m=Math.floor(sec%3600/60),s=sec%60;return h?`${h}h ${m}m`:m?`${m}m ${s}s`:`${s}s`}
async function control(device,mode){
  const body=new URLSearchParams({device,mode});
  await fetch('/api/control',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body});
  refresh();
}
async function refresh(){
  try{
    const r=await fetch('/api/status',{cache:'no-store'}); if(!r.ok) throw new Error(r.status);
    const d=await r.json();
    $('connection').textContent=d.wifiConnected?'Connected to Wi-Fi':'Setup access point active';
    $('occupied').textContent=d.warmingUp?'Warming up':(d.occupied?'Occupied':'Empty');
    $('occupied').className='value '+(d.occupied?'good':'off');
    $('motionInfo').textContent=d.warmingUp?'PIR sensor is stabilising':d.motion?'Motion detected now':d.lastMotionAgoSec==null?'No motion recorded yet':`Last motion ${formatDuration(d.lastMotionAgoSec)} ago`;
    $('brightness').textContent=Math.round(d.brightnessPct)+'%';
    $('brightnessFill').style.width=Math.max(0,Math.min(100,d.brightnessPct))+'%';
    $('rawAdc').textContent=`LDR ADC ${d.ldrRawAdc} · threshold ${Math.round(d.settings.threshold)}%`;
    $('light').textContent=d.light?'ON':'OFF'; $('light').className='value '+(d.light?'on':'off');
    $('fan').textContent=d.fan?'ON':'OFF'; $('fan').className='value '+(d.fan?'good':'off');
    $('lightMode').textContent=`Mode: ${d.lightMode}`+(d.lightOverrideRemainingSec?` · returns to Auto in ${formatDuration(d.lightOverrideRemainingSec)}`:'');
    $('fanInfo').textContent=`Mode: ${d.fanMode}`+(d.temperatureC==null?' · no temperature sensor':` · ${d.temperatureC.toFixed(1)} °C`)+(d.fanOverrideRemainingSec?` · Auto in ${formatDuration(d.fanOverrideRemainingSec)}`:'');
    $('energy').textContent=d.estimatedEnergyWh.toFixed(2)+' Wh';
    $('uptime').textContent=formatDuration(d.uptimeSec);
    $('network').textContent=`${d.ip} · RSSI ${d.rssi} dBm`;
    if(!settingsLoaded){
      const f=$('settingsForm');
      f.threshold.value=d.settings.threshold; f.hysteresis.value=d.settings.hysteresis;
      f.timeout.value=d.settings.timeout; f.fanTemp.value=d.settings.fanTemp;
      f.overrideMinutes.value=d.settings.overrideMinutes; settingsLoaded=true;
    }
  }catch(e){$('connection').textContent='Connection lost — retrying';}
}
async function refreshEvents(){
  try{
    const r=await fetch('/api/events',{cache:'no-store'}); const events=await r.json();
    $('events').innerHTML=events.length?events.map(e=>`<div class="event"><span>${formatDuration(e.uptimeSec)}</span><span>${e.message}</span></div>`).join(''):'<div class="small">No events yet.</div>';
  }catch(e){}
}
$('settingsForm').addEventListener('submit',async e=>{
  e.preventDefault();
  const body=new URLSearchParams(new FormData(e.target));
  const r=await fetch('/api/settings',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body});
  $('settingsMessage').textContent=r.ok?'Settings saved.':'Could not save settings.';
  refresh();
});
refresh(); refreshEvents(); setInterval(refresh,1000); setInterval(refreshEvents,5000);
</script>
</body>
</html>
)rawliteral";

String statusJson() {
  uint32_t nowMs = millis();
  float estimatedEnergyWh = (lightOnSeconds * LIGHT_LOAD_WATTS +
                             fanOnSeconds * FAN_LOAD_WATTS) / 3600.0f;

  String json;
  json.reserve(900);
  json += "{";
  json += "\"warmingUp\":" + boolJson(nowMs < PIR_WARMUP_MS) + ",";
  json += "\"motion\":" + boolJson(pirStable) + ",";
  json += "\"occupied\":" + boolJson(occupied) + ",";
  json += "\"brightnessPct\":" + String(brightnessPct, 1) + ",";
  json += "\"ldrRawAdc\":" + String(ldrRawAdc) + ",";
  json += "\"light\":" + boolJson(lightOn) + ",";
  json += "\"fan\":" + boolJson(fanOn) + ",";
  json += "\"lightMode\":\"" + modeToString(lightMode) + "\",";
  json += "\"fanMode\":\"" + modeToString(fanMode) + "\",";
  json += "\"lightOverrideRemainingSec\":" +
          String(overrideRemainingSec(lightMode, lightOverrideUntilMs, nowMs)) + ",";
  json += "\"fanOverrideRemainingSec\":" +
          String(overrideRemainingSec(fanMode, fanOverrideUntilMs, nowMs)) + ",";

  if (lastMotionMs == 0) {
    json += "\"lastMotionAgoSec\":null,";
  } else {
    json += "\"lastMotionAgoSec\":" + String((nowMs - lastMotionMs) / 1000) + ",";
  }

  if (isnan(temperatureC)) {
    json += "\"temperatureC\":null,\"humidityPct\":null,";
  } else {
    json += "\"temperatureC\":" + String(temperatureC, 1) + ",";
    json += "\"humidityPct\":" + String(humidityPct, 1) + ",";
  }

  bool wifiConnected = WiFi.status() == WL_CONNECTED;
  json += "\"wifiConnected\":" + boolJson(wifiConnected) + ",";
  json += "\"ip\":\"" + (wifiConnected ? WiFi.localIP().toString() : WiFi.softAPIP().toString()) + "\",";
  json += "\"rssi\":" + String(wifiConnected ? WiFi.RSSI() : 0) + ",";
  json += "\"uptimeSec\":" + String(nowMs / 1000) + ",";
  json += "\"lightOnSeconds\":" + String(lightOnSeconds) + ",";
  json += "\"fanOnSeconds\":" + String(fanOnSeconds) + ",";
  json += "\"estimatedEnergyWh\":" + String(estimatedEnergyWh, 3) + ",";
  json += "\"settings\":{";
  json += "\"threshold\":" + String(settings.brightnessThresholdPct, 1) + ",";
  json += "\"hysteresis\":" + String(settings.hysteresisPct, 1) + ",";
  json += "\"timeout\":" + String(settings.noMotionTimeoutSec) + ",";
  json += "\"fanTemp\":" + String(settings.fanTemperatureThresholdC, 1) + ",";
  json += "\"overrideMinutes\":" + String(settings.manualOverrideMinutes);
  json += "}}";
  return json;
}

void sendCorsHeaders() {
  // The dashboard has no login and is intended for a trusted local network.
  // CORS lets the separate mobile web app and Android app call this API.
  server.sendHeader("Access-Control-Allow-Origin", "*");
  server.sendHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  server.sendHeader("Access-Control-Allow-Headers", "Content-Type");
  server.sendHeader("Access-Control-Max-Age", "86400");
}

void handleOptions() {
  sendCorsHeaders();
  server.send(204, "text/plain", "");
}

void handleRoot() {
  server.send_P(200, "text/html", DASHBOARD_HTML);
}

void handleManifest() {
  const char* manifest =
      "{\"name\":\"Smart Room Energy Saver\","
      "\"short_name\":\"Smart Room\","
      "\"start_url\":\"/\","
      "\"scope\":\"/\","
      "\"display\":\"standalone\","
      "\"background_color\":\"#07111f\","
      "\"theme_color\":\"#07111f\","
      "\"icons\":[{\"src\":\"/icon.svg\",\"sizes\":\"any\","
      "\"type\":\"image/svg+xml\",\"purpose\":\"any\"}]}";
  server.send(200, "application/manifest+json", manifest);
}

void handleIcon() {
  const char* icon =
      "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'>"
      "<rect width='512' height='512' rx='112' fill='#07111f'/>"
      "<path d='M112 256 256 128l144 128v144H304v-96H208v96H112z' fill='#18c8b9'/>"
      "<circle cx='256' cy='292' r='42' fill='#ffc857'/>"
      "</svg>";
  server.send(200, "image/svg+xml", icon);
}

void handleStatus() {
  sendCorsHeaders();
  server.send(200, "application/json", statusJson());
}

void handleControl() {
  String device = server.arg("device");
  String modeValue = server.arg("mode");
  OverrideMode mode = modeFromString(modeValue);
  uint32_t untilMs = millis() + settings.manualOverrideMinutes * 60000UL;

  if (device == "light") {
    lightMode = mode;
    lightOverrideUntilMs = untilMs;
    addEvent("Light mode set to " + modeToString(mode));
  } else if (device == "fan") {
    fanMode = mode;
    fanOverrideUntilMs = untilMs;
    addEvent("Fan mode set to " + modeToString(mode));
  } else {
    sendCorsHeaders();
    server.send(400, "application/json", "{\"error\":\"Unknown device\"}");
    return;
  }

  updateControl(millis());
  sendCorsHeaders();
  server.send(200, "application/json", statusJson());
}

void handleSettings() {
  if (!server.hasArg("threshold") || !server.hasArg("hysteresis") ||
      !server.hasArg("timeout") || !server.hasArg("fanTemp") ||
      !server.hasArg("overrideMinutes")) {
    sendCorsHeaders();
    server.send(400, "application/json", "{\"error\":\"Missing settings\"}");
    return;
  }

  settings.brightnessThresholdPct = constrain(server.arg("threshold").toFloat(), 5.0f, 90.0f);
  settings.hysteresisPct = constrain(server.arg("hysteresis").toFloat(), 0.0f, 20.0f);
  settings.noMotionTimeoutSec = constrain(server.arg("timeout").toInt(), 10, 1800);
  settings.fanTemperatureThresholdC = constrain(server.arg("fanTemp").toFloat(), 18.0f, 40.0f);
  settings.manualOverrideMinutes = constrain(server.arg("overrideMinutes").toInt(), 1, 120);
  saveSettings();
  addEvent("Settings updated from mobile app");
  updateControl(millis());
  sendCorsHeaders();
  server.send(200, "application/json", statusJson());
}

void handleEvents() {
  String json = "[";
  for (size_t i = 0; i < eventCount; i++) {
    size_t index = (nextEventIndex + MAX_EVENTS - 1 - i) % MAX_EVENTS;
    if (i > 0) json += ",";
    json += "{\"uptimeSec\":" + String(eventLog[index].uptimeSec) +
            ",\"message\":\"" + jsonEscape(eventLog[index].message) + "\"}";
  }
  json += "]";
  sendCorsHeaders();
  server.send(200, "application/json", json);
}

void handleLogCsv() {
  String csv = "uptime_sec,event\n";
  for (size_t i = 0; i < eventCount; i++) {
    size_t index = (nextEventIndex + MAX_EVENTS - eventCount + i) % MAX_EVENTS;
    String message = eventLog[index].message;
    message.replace("\"", "\"\"");
    csv += String(eventLog[index].uptimeSec) + ",\"" + message + "\"\n";
  }
  sendCorsHeaders();
  server.sendHeader("Content-Disposition", "attachment; filename=smart-room-events.csv");
  server.send(200, "text/csv", csv);
}

void setupWebServer() {
  server.on("/", HTTP_GET, handleRoot);
  server.on("/manifest.webmanifest", HTTP_GET, handleManifest);
  server.on("/icon.svg", HTTP_GET, handleIcon);
  server.on("/api/status", HTTP_GET, handleStatus);
  server.on("/api/control", HTTP_POST, handleControl);
  server.on("/api/settings", HTTP_POST, handleSettings);
  server.on("/api/events", HTTP_GET, handleEvents);
  server.on("/api/log.csv", HTTP_GET, handleLogCsv);
  server.on("/api/status", HTTP_OPTIONS, handleOptions);
  server.on("/api/control", HTTP_OPTIONS, handleOptions);
  server.on("/api/settings", HTTP_OPTIONS, handleOptions);
  server.on("/api/events", HTTP_OPTIONS, handleOptions);
  server.on("/api/log.csv", HTTP_OPTIONS, handleOptions);
  server.onNotFound([]() {
    sendCorsHeaders();
    server.send(404, "application/json", "{\"error\":\"Not found\"}");
  });
  server.begin();
}

// -----------------------------------------------------------------------------
// Wi-Fi
// -----------------------------------------------------------------------------
void setupWiFi() {
  WiFi.mode(WIFI_STA);
  WiFi.setAutoReconnect(true);

  bool placeholderCredentials = String(WIFI_SSID) == "YOUR_WIFI_NAME";
  if (!placeholderCredentials) {
    Serial.print("Connecting to Wi-Fi");
    WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
    uint32_t startedMs = millis();
    while (WiFi.status() != WL_CONNECTED && millis() - startedMs < 15000) {
      delay(300);
      Serial.print(".");
      digitalWrite(STATUS_LED_PIN, !digitalRead(STATUS_LED_PIN));
    }
    Serial.println();
  }

  if (WiFi.status() == WL_CONNECTED) {
    digitalWrite(STATUS_LED_PIN, HIGH);
    Serial.print("Dashboard: http://");
    Serial.println(WiFi.localIP());
    addEvent("Connected to Wi-Fi");
  } else {
    WiFi.mode(WIFI_AP);
    uint64_t mac = ESP.getEfuseMac();
    char apSsid[32];
    char apPassword[24];
    snprintf(apSsid, sizeof(apSsid), "%s-%04X", AP_SSID_PREFIX,
             (unsigned int)(mac & 0xFFFF));
    snprintf(apPassword, sizeof(apPassword), "smart-%06X",
             (unsigned int)(mac & 0xFFFFFF));
    WiFi.softAP(apSsid, apPassword);
    digitalWrite(STATUS_LED_PIN, LOW);
    Serial.print("Setup access point: ");
    Serial.println(apSsid);
    Serial.print("Setup AP password: ");
    Serial.println(apPassword);
    Serial.print("Dashboard: http://");
    Serial.println(WiFi.softAPIP());
    addEvent("Setup access point started");
  }

  if (MDNS.begin(MDNS_NAME)) {
    MDNS.addService("http", "tcp", 80);
    Serial.print("mDNS: http://");
    Serial.print(MDNS_NAME);
    Serial.println(".local");
  }
}

// -----------------------------------------------------------------------------
// Arduino entry points
// -----------------------------------------------------------------------------
void setup() {
  Serial.begin(115200);
  delay(300);

  pinMode(PIR_PIN, INPUT);
  pinMode(LDR_PIN, INPUT);
  pinMode(LED_PIN, OUTPUT);
  pinMode(FAN_PIN, OUTPUT);
  pinMode(STATUS_LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, LOW);
  digitalWrite(FAN_PIN, LOW);
  digitalWrite(STATUS_LED_PIN, LOW);

  analogReadResolution(12);
  analogSetPinAttenuation(LDR_PIN, ADC_11db);

  loadSettings();

#if ENABLE_TEMPERATURE_SENSOR
  dht.begin();
#endif

  updateBrightness();
  addEvent("Smart Room Energy Saver started");
  setupWiFi();
  setupWebServer();

  if (LOG_CSV_TO_SERIAL) {
    Serial.println("timestamp_ms,motion,brightness_pct,ldr_adc,occupied,light,fan,temperature_c");
  }
}

void loop() {
  uint32_t nowMs = millis();
  server.handleClient();
  updateMotion(nowMs);
  updateTemperature(nowMs);

  if (nowMs - lastSensorMs >= SENSOR_INTERVAL_MS) {
    lastSensorMs = nowMs;
    updateBrightness();
    updateControl(nowMs);
  }

  if (nowMs - lastSecondMs >= 1000) {
    lastSecondMs = nowMs;
    if (lightOn) lightOnSeconds++;
    if (fanOn) fanOnSeconds++;
  }

  if (LOG_CSV_TO_SERIAL && nowMs - lastSerialLogMs >= 1000) {
    lastSerialLogMs = nowMs;
    Serial.print(nowMs);
    Serial.print(",");
    Serial.print(pirStable ? 1 : 0);
    Serial.print(",");
    Serial.print(brightnessPct, 1);
    Serial.print(",");
    Serial.print(ldrRawAdc);
    Serial.print(",");
    Serial.print(occupied ? 1 : 0);
    Serial.print(",");
    Serial.print(lightOn ? 1 : 0);
    Serial.print(",");
    Serial.print(fanOn ? 1 : 0);
    Serial.print(",");
    if (isnan(temperatureC)) Serial.println("");
    else Serial.println(temperatureC, 1);
  }

  if (nowMs - lastCounterSaveMs >= 300000) {
    lastCounterSaveMs = nowMs;
    saveCounters();
  }

  delay(10);
}
