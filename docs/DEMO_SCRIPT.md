# Smart Room Energy Saver — Physical Presentation Demo Script

Use this version when presenting the working low-voltage hardware prototype to Ma'am. Keep the simulator or mobile app Demo mode ready as a backup, but do not say that the hardware will be built in the next phase.

## Before starting

- Power the ESP32 and allow the PIR sensor about **15 seconds** to warm up.
- Connect the phone and ESP32 to the same Wi-Fi network, or connect the phone to the ESP32 setup access point.
- Open the Android app or mobile web app in **Device mode** and confirm the ESP32 address, for example `192.168.4.1` or `smartroom.local`.
- Keep Light and Fan in **AUTO** mode.
- Set the no-motion timeout to **30–60 seconds** for the presentation so Ma'am does not have to wait for the default two minutes.
- Quickly test the LDR by covering it and then shining a phone torch on it.

## Script

### 0:00–0:25 — Introduction

**Say:**

> Assalam-o-Alaikum Ma'am. Our project is **Smart Room Energy Saver**. In classrooms and offices, lights and fans often remain on even when nobody is present, or when enough daylight is already available. Our system reduces this wastage by controlling the light and fan automatically.

### 0:25–0:45 — How it works

**Say:**

> We are using an **ESP32** as the main controller. A **PIR sensor** detects movement or occupancy, and an **LDR sensor** measures ambient brightness. The light turns on only when the room is occupied and the brightness is below our selected threshold. The fan works according to occupancy and temperature.

### 0:45–1:35 — Physical demo

**Action:** Cover the LDR and move a hand in front of the PIR sensor. The LED should turn on.

**Say:**

> The room is occupied and dim, so the light turns on automatically.

**Action:** Shine a phone torch on the LDR. The LED should turn off.

**Say:**

> Now sufficient daylight is available, so even though a person is present, the light stays off and energy is saved.

**Action:** Show the phone app. Switch the Fan or Light ON from the app, then return it to AUTO.

**Say:**

> The same system can also be controlled from a mobile app — Light and Fan ON, OFF, or AUTO — along with live occupancy, brightness, and temperature status.

**Action:** Stop moving in front of the PIR sensor and wait for the shortened presentation timeout.

**Say:**

> When no movement is detected for the selected timeout, the room is treated as empty and the outputs switch off.

### 1:35–2:00 — Closing

**Action:** Briefly show the GitHub repository, screenshots, wiring diagram, and code folders if time allows.

**Say:**

> Ma'am, this is our working low-voltage prototype: ESP32 firmware, PIR and LDR sensing, automatic light and fan control, a web dashboard, a mobile web app, and an Android app. The complete project, with wiring guide and screenshots, is also available on GitHub. Thank you, Ma'am.

## If the hardware fails during the demo

Switch calmly to the simulator or the mobile app **Demo mode** and say:

> Ma'am, I will show the same control logic in demo mode.

Then run **Enter dim room**, **Daylight sufficient**, mobile ON/OFF/AUTO control, and **Person leaves**. The logic and presentation flow remain the same.

## If Ma'am asks questions

**Why ESP32?**  
It is low-cost, has built-in Wi-Fi, and can host the dashboard without a separate server.

**What if a person sits still?**  
A PIR sensor detects movement, not perfect presence. We use a no-motion timeout, and in future work we can add an mmWave or ultrasonic sensor for better presence detection.

**Is the energy value measured?**  
At this stage it is estimated from load wattage and ON-time. Real measurement would require a current or energy sensor.

**Why not control a real 220V bulb?**  
For safety, the prototype uses a low-voltage LED and small 5V fan. A real lighting version would require certified relay hardware and qualified installation.

**Can it be controlled from a mobile phone?**  
Yes. We have a mobile web app and an Android app. Both provide Light and Fan ON/OFF/AUTO controls, status, settings, and events. For real hardware control, the phone connects to the ESP32 address on the same local Wi-Fi network.

**What is completed right now?**  
Working low-voltage prototype, ESP32 firmware, dashboard, simulator, mobile web app, Android app, wiring guide, components list, screenshots, test plan, and GitHub repository.
