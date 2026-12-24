# Smart Room Energy Saver

An occupancy-aware IoT prototype that switches a low-voltage LED light on only when a room is occupied **and** ambient light is insufficient. An optional 5 V fan provides ventilation control. The ESP32 hosts a live local web dashboard, and the project also includes a mobile web app and an Android app for switching the light/fan from a phone.

> **Safety:** This project is a low-voltage prototype. Do not connect household mains wiring to the ESP32, breadboard, LED circuit, or fan driver. Any real mains-lighting version must use properly rated enclosed equipment and qualified supervision.

## Screenshots

> Captured from the interactive simulator and the mobile web app in demo mode. All sensor values are simulated — no ESP32 hardware was connected.

![Simulator dashboard with simulated occupancy, brightness, light and fan status](screenshots/simulator-dashboard.png)
*Dashboard simulator (simulated sensor values, no hardware connected).*

![Simulator scenarios, environment controls, ESP32 settings and estimated energy](screenshots/simulator-controls-settings.png)
*Simulator controls and settings with simulated values.*

![Simulator history chart and event log over simulated time](screenshots/simulator-history-event-log.png)
*Simulated history and controller event log.*

![Mobile web app in demo mode with simulated room values](screenshots/mobile-web-app-demo.png)
*Mobile web app, demo mode — simulated values, no hardware connected.*

![Wiring diagram](screenshots/wiring-diagram.svg)
*Wiring diagram for the physical ESP32 build.*

## What is included

```text
smart-room-energy-saver/
├── firmware/
│   └── SmartRoomEnergySaver/
│       └── SmartRoomEnergySaver.ino   # Complete ESP32 firmware + dashboard
├── dashboard-simulator/
│   └── index.html                     # Demo without hardware
├── mobile-web-app/
│   ├── index.html                     # Phone web app / PWA
│   ├── manifest.webmanifest
│   ├── sw.js
│   └── icon.svg
├── android-app/
│   ├── app/src/main/                  # Native Android source
│   ├── build-apk.sh
│   └── README.md
├── releases/
│   └── SmartRoomEnergySaver-debug.apk  # Installable debug APK in project ZIP/release
├── analysis/
│   ├── generate_sample_data.py        # Clearly labelled synthetic data
│   ├── analyze_results.py             # Threshold/timeout tuning + metrics
│   ├── control_logic.py               # Testable Python mirror of the logic
│   └── sample_data.csv
├── docs/
│   ├── WIRING.md
│   ├── wiring-diagram.svg
│   ├── BOM.csv
│   ├── DEMO_SCRIPT.md
│   ├── PRESENTATION_CHECKLIST.md
│   └── TEST_PLAN.md
├── screenshots/
│   ├── dashboard-preview.svg
│   ├── simulator-preview.svg
│   ├── mobile-app-preview.svg
│   └── wiring-diagram.svg
└── tests/
    └── test_control_logic.py
```

## Core behaviour

| Condition | Light |
|---|---|
| Motion/occupancy detected and room is dim | ON |
| Room is bright, even if occupied | OFF |
| No motion for the configured timeout | OFF |
| Brightness is inside the hysteresis band | Previous state is retained |
| Manual ON/OFF selected on dashboard | Manual state until override expires |
| Manual override expires | Automatic control resumes |

The optional fan turns on when the room is occupied and, if a temperature sensor is enabled, the temperature reaches the configured threshold. Without a temperature sensor, it acts as occupancy-based ventilation.

## Hardware

Core components:

- ESP32 development board
- PIR motion sensor, such as HC-SR501
- LDR with 10 kΩ resistor
- LED with 220 Ω resistor
- Breadboard and jumper wires
- USB cable / regulated 5 V supply

Optional extension:

- DHT11 or DHT22 temperature sensor with 10 kΩ pull-up resistor
- 5 V DC fan
- Logic-level MOSFET or suitable transistor driver module
- 1N4007 flyback diode
- Separate regulated 5 V supply for the fan if its current is more than a small USB-powered demo load

See [`docs/BOM.csv`](docs/BOM.csv) for estimated costs and [`docs/WIRING.md`](docs/WIRING.md) for exact connections.

## Wiring summary

| Component | ESP32 connection | Notes |
|---|---:|---|
| PIR output | GPIO 27 | PIR VCC normally to 5 V/VIN, GND to GND; verify your module |
| LDR divider node | GPIO 34 | ADC1 pin, safe while Wi-Fi is active |
| LED | GPIO 26 | Through 220 Ω resistor |
| Fan driver gate/base | GPIO 25 | Never connect the fan directly to the GPIO |
| DHT data, optional | GPIO 4 | 10 kΩ pull-up to 3.3 V |
| Status LED | GPIO 2 | Built-in LED on many ESP32 boards |

LDR divider used by the firmware:

```text
3.3V ── LDR ── GPIO34 ── 10kΩ ── GND
```

With this wiring, brighter light gives a higher ADC reading.

## Upload the firmware

1. Install Arduino IDE.
2. Add the ESP32 board package from Espressif in Boards Manager.
3. Open `firmware/SmartRoomEnergySaver/SmartRoomEnergySaver.ino`.
4. Replace `YOUR_WIFI_NAME` and `YOUR_WIFI_PASSWORD` near the top of the sketch.
5. Select your ESP32 board, commonly **ESP32 Dev Module** or **DOIT ESP32 DEVKIT V1**.
6. Select the correct COM/serial port.
7. Upload the sketch.
8. Open Serial Monitor at **115200 baud**.
9. Open the IP address printed in Serial Monitor, or try `http://smartroom.local`.

If Wi-Fi connection fails or the placeholder credentials are left unchanged, the ESP32 starts an access point:

```text
SSID: SmartRoom-Setup-XXXX
Password: printed in Serial Monitor
Dashboard: http://192.168.4.1
```

The setup access-point password is generated from the ESP32 MAC address and printed in Serial Monitor, so the repository does not publish a shared default password.

## Dashboard

The dashboard updates every second and shows:

- Occupied/empty state and PIR warm-up status
- Ambient brightness percentage and raw LDR ADC value
- Light and fan state
- Automatic/manual mode and override countdown
- Temperature, when the optional sensor is enabled
- Estimated energy based on configured load wattage
- Recent event log
- Settings for brightness threshold, hysteresis, no-motion timeout, fan temperature, and override duration
- Event-log CSV download

Settings are stored in ESP32 non-volatile flash and survive restart.

### API endpoints

| Endpoint | Method | Purpose |
|---|---|---|
| `/` | GET | Web dashboard |
| `/api/status` | GET | Current sensor/device/settings JSON |
| `/api/control` | POST | `device=light|fan`, `mode=auto|on|off` |
| `/api/settings` | POST | Update and save settings |
| `/api/events` | GET | Recent events as JSON |
| `/api/log.csv` | GET | Download event log |

## Calibration

1. Open Serial Monitor at 115200 baud.
2. Cover the LDR or darken the room and note the `ldr_adc` value.
3. Expose the LDR to bright window/lamp light and note the value again.
4. Update `LDR_DARK_ADC` and `LDR_BRIGHT_ADC` in the firmware.
5. Upload again.
6. Use the dashboard to choose a brightness threshold for the room.
7. Set the no-motion timeout long enough for a seated person. Two minutes is a reasonable demo starting point; real rooms usually need longer.

The LDR gives a relative brightness estimate, not a calibrated lux measurement.

## Enable the temperature sensor

1. Install the **DHT sensor library** by Adafruit and its Adafruit Unified Sensor dependency.
2. Wire the DHT data pin to GPIO 4 with a 10 kΩ pull-up to 3.3 V.
3. In the firmware, set:

```cpp
#define ENABLE_TEMPERATURE_SENSOR 1
#define DHT_TYPE DHT22   // or DHT11
```

4. Upload the sketch again.

## Run the browser simulator

Open `dashboard-simulator/index.html` in a browser. It demonstrates the same core rules without hardware. You can simulate:

- Person entering, moving, sitting still, and leaving
- Brightness and temperature changes
- Threshold, hysteresis, and timeout settings
- Manual override
- Light/fan state, event log, history chart, and estimated energy

The simulator is for demonstration and logic testing; it does not replace hardware measurements.

## Mobile apps

Two phone control options are included:

### Mobile web app

Open `mobile-web-app/index.html` on a phone. It has:

- Clearly labelled **Demo mode** for presentation without hardware
- **ESP32 Device mode** using the device address, for example `192.168.4.1` or `smartroom.local`
- Light and fan **ON / OFF / AUTO** controls
- Occupancy, brightness, temperature, estimated energy, settings, and events
- Web app manifest/service worker for add-to-home-screen where supported

### Android app

Install `releases/SmartRoomEnergySaver-debug.apk` on an Android phone. This is a debug-signed APK for direct installation and presentation, not a Play Store release. Android source and build instructions are in [`android-app/`](android-app/).

For real control, the phone and ESP32 must be reachable on the same trusted local network. Enter the ESP32 address in Device mode and tap Connect. Manual ON/OFF returns to Auto after the configured override time.

## Data analysis

The firmware prints one CSV-style line per second to Serial Monitor:

```text
timestamp_ms,motion,brightness_pct,ldr_adc,occupied,light,fan,temperature_c
```

For the proposal evaluation, collect labelled sessions and add ground-truth columns for actual occupancy and expected light state. Split by recording session, not by individual rows, so the test sessions remain unseen during threshold tuning.

A synthetic sample is included only to verify the analysis pipeline:

```bash
cd analysis
python3 generate_sample_data.py
python3 analyze_results.py sample_data.csv
```

The analysis script searches brightness thresholds and no-motion timeouts on training sessions, then reports decision accuracy, false-ON rate, missed-ON rate, and the selected settings on test sessions. Replace the synthetic file with real labelled measurements for the final report.

Run the logic tests with:

```bash
python3 -m unittest discover -s tests -v
```

## Physical presentation demo

Use [`docs/DEMO_SCRIPT.md`](docs/DEMO_SCRIPT.md) for the two-minute spoken script and [`docs/PRESENTATION_CHECKLIST.md`](docs/PRESENTATION_CHECKLIST.md) for shopping, home testing, presentation-day checks, and failure fallback.

Suggested sequence:

1. Power the ESP32 and allow the PIR sensor about 15 seconds to warm up.
2. Set the no-motion timeout to **30–60 seconds** for the presentation.
3. Cover the LDR and move in front of the PIR: light ON.
4. Shine a phone torch on the LDR: light OFF because daylight is sufficient.
5. Use the mobile app to switch Light/Fan ON or OFF, then return to AUTO.
6. Stop moving and wait for the timeout: outputs OFF because the room is treated as empty.
7. If hardware fails, switch calmly to the simulator or mobile app Demo mode and show the same logic.

## Troubleshooting

| Problem | Check |
|---|---|
| Dashboard does not open | Use the IP from Serial Monitor; confirm phone/laptop and ESP32 are on the same network, or connect to `SmartRoom-Setup` |
| PIR triggers constantly | Allow warm-up time; reduce sensitivity; keep it away from heat sources, curtains, and direct sunlight |
| Light never turns on | Check PIR output on GPIO 27, LED polarity, 220 Ω resistor, brightness threshold, and whether the room is being read as bright |
| Brightness moves in the wrong direction | Reverse `LDR_BRIGHTER_IS_HIGHER` in the firmware or correct the divider wiring |
| Brightness percentage is inaccurate | Recalibrate `LDR_DARK_ADC` and `LDR_BRIGHT_ADC` |
| Fan does not run | Check the separate 5 V supply, common ground, MOSFET orientation, gate resistor, pull-down, and flyback diode |
| ESP32 resets when fan starts | Use a separate regulated fan supply and common ground; do not power the fan from the 3.3 V pin |
| Temperature shows blank | Enable `ENABLE_TEMPERATURE_SENSOR`, install the DHT library, and check the pull-up resistor |

## Limitations

- A PIR sensor detects movement, not guaranteed presence. A still person can be missed after the timeout.
- An LDR measures relative brightness, not calibrated lux.
- The dashboard is intended for a trusted local network and has no user login.
- Estimated energy is calculated from configured wattage and ON-time; it is not measured energy.
- The prototype controls low-voltage loads only.

## Future work

- Multiple rooms with MQTT and a central dashboard
- PIR plus mmWave/ultrasonic/CO₂ sensor fusion for true presence detection
- Current/energy measurement hardware
- Schedules, notifications, user accounts, and historical reports
- Certified relay hardware for real lighting, installed safely by a qualified person
