# Smart Room Energy Saver — 2-Minute Demo Script

## Before starting

Open the interactive simulator and keep the GitHub repository ready in another tab.

## Script

### 0:00–0:25 — Introduction

**Say:**

> Assalam-o-Alaikum Ma'am. Our project is **Smart Room Energy Saver**. In classrooms and offices, lights and fans often remain on even when nobody is present, or when enough daylight is already available. Our system reduces this wastage by controlling the light and fan automatically.

### 0:25–0:50 — How it works

**Say:**

> We are using an **ESP32** as the main controller. A **PIR sensor** detects movement or occupancy, and an **LDR sensor** measures ambient brightness. The light turns on only when the room is occupied and the brightness is below our selected threshold. The optional fan works according to occupancy and temperature.

### 0:50–1:35 — Simulator demo

**Action:** Select **“Enter dim room.”**

**Say:**

> In this simulator, a person has entered a dim room, so the system turns the light on. Because the temperature is also high, the fan is running.

**Action:** Select **“Daylight sufficient.”**

**Say:**

> Now the person is still present, but sufficient daylight is available. Therefore, the system keeps the light off and saves energy.

**Action:** Select **“Person leaves”** or **“Empty + bright.”**

**Say:**

> When no movement is detected for the selected timeout, the room is treated as empty and the outputs are switched off. The dashboard also provides manual override, settings, event history, and estimated energy usage.

### 1:35–2:00 — Current stage and closing

**Action:** Show the GitHub repository, screenshots, wiring diagram, and code folders.

**Say:**

> At this stage, we have completed the proposal, ESP32 firmware, web dashboard, simulator, mobile web app, Android app, wiring design, components list, and test plan. The complete project is also available on GitHub. In the next phase, we will assemble the low-voltage hardware prototype and test it with real sensor readings. Thank you, Ma'am.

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
Proposal, firmware, dashboard, simulator, mobile web app, Android app, wiring guide, components list, screenshots, test plan, and GitHub repository. Hardware assembly and real measurements are the next phase.
