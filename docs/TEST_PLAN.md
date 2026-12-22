# Test Plan

## Test setup

- ESP32 prototype wired according to `WIRING.md`
- Cardboard room model or a real small room area
- Window light, desk lamp, and a cover for changing brightness
- Laptop/phone connected to the same Wi-Fi network or the ESP32 setup access point
- Serial Monitor open at 115200 baud for sensor logs

Record the firmware settings before testing: brightness threshold, hysteresis, no-motion timeout, fan temperature threshold, and manual override duration.

## Functional test cases

| # | Scenario | Expected behaviour | Result |
|---:|---|---|---|
| 1 | Empty bright room | Light OFF, fan OFF |  |
| 2 | Dim room, person enters and moves | Light ON within about 2 seconds |  |
| 3 | Bright room, person moves | Light remains OFF |  |
| 4 | Light ON, person leaves | Light OFF after configured timeout |  |
| 5 | Person sits still after entering | Light remains ON until timeout; record PIR limitation |  |
| 6 | Brightness slowly crosses threshold | No rapid flickering because of hysteresis |  |
| 7 | Dashboard manual light ON in bright room | Light follows manual command |  |
| 8 | Dashboard manual light OFF in dim occupied room | Light follows manual command |  |
| 9 | Manual override expires | System returns to Auto |  |
| 10 | Occupied room and temperature above fan threshold | Fan ON |  |
| 11 | Room becomes empty while fan is ON | Fan OFF after occupancy timeout |  |
| 12 | ESP32 restarts | Saved settings are restored; outputs start safely OFF |  |
| 13 | Wi-Fi disconnects and reconnects | Local automatic control continues; dashboard works again after reconnect |  |
| 14 | Event log downloaded | CSV contains timestamped events |  |

## Labelled data collection

Collect several sessions in each condition:

- Bright room, empty
- Bright room, occupied and moving
- Bright room, occupied and still
- Dim room, empty
- Dim room, occupied and moving
- Dim room, occupied and still
- Evening/window light changing gradually
- Curtains closed with artificial light

For every sample, record:

```text
session_id,timestamp_sec,motion,brightness_pct,person_present,expected_light,temperature_c
```

Use separate recording sessions for training and testing. A 70/30 split by session is recommended. Tune the brightness threshold and timeout on training sessions only, then report final metrics once on test sessions.

## Metrics and targets

| Metric | Definition | Suggested target |
|---|---|---:|
| Decision accuracy | Percentage of samples where light state matches expected state | ≥ 90% |
| False-ON rate | Light ON while bright or empty, divided by all samples | ≤ 5% |
| Missed-ON rate | Light OFF while dim and occupied, divided by all samples | ≤ 10% |
| Response time | Motion detection to light ON | < 2 seconds |
| Switch-off delay | Last motion to light OFF compared with configured timeout | Within ±2 seconds |
| Dashboard override success | Correct manual commands divided by total manual commands | ≥ 95% |

Do not claim a percentage of energy saved unless energy use is actually measured or calculated transparently from a stated load and measured ON-time.

## Evidence to capture for the final report

- Photo of the completed low-voltage prototype
- Wiring diagram and pin table
- Dashboard screenshots for empty/bright, occupied/dim, manual override, and settings
- Serial log or CSV sample
- Labelled-session dataset
- Training/test split explanation
- Selected threshold and timeout
- Metrics table with real measured values
- Graph of brightness, motion/occupancy, and light state over time
- Limitations, especially PIR still-person detection and LDR relative brightness
