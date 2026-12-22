# Wiring Guide

## Safety first

Build and demonstrate this project with **low-voltage USB power, an LED, and a small 5 V fan only**. Do not connect household mains wiring to the ESP32, breadboard, LED circuit, or fan driver.

Turn power off while changing wires. Check polarity and common ground before powering the circuit again.

## Pin map

| Part | Connection |
|---|---|
| PIR OUT | ESP32 GPIO 27 |
| LDR divider node | ESP32 GPIO 34 |
| LED resistor | ESP32 GPIO 26 |
| Fan driver input | ESP32 GPIO 25 |
| DHT data, optional | ESP32 GPIO 4 |

## PIR motion sensor

For a common HC-SR501 module:

```text
PIR VCC ── ESP32 VIN / 5V
PIR GND ── ESP32 GND
PIR OUT ── ESP32 GPIO27
```

Some PIR modules accept 3.3 V and some expect 5 V. Check the markings/datasheet for your exact module. The output used here must be safe for a 3.3 V ESP32 input.

Allow the PIR to warm up after power-up. The firmware ignores motion for the first 15 seconds by default.

## LDR light sensor

```text
ESP32 3.3V ── LDR ──●── 10kΩ ── ESP32 GND
                    │
                    └────────── ESP32 GPIO34
```

With this divider, brighter light lowers the LDR resistance and raises the GPIO34 voltage. GPIO34 is an ADC1 pin, so it remains usable while Wi-Fi is active.

If your brightness percentage falls when the room becomes brighter, either the divider is reversed or `LDR_BRIGHTER_IS_HIGHER` must be changed to `false` in the firmware.

## LED light

```text
ESP32 GPIO26 ── 220Ω ── LED anode (+)
LED cathode (-) ─────── ESP32 GND
```

The longer LED leg is normally the anode. Do not connect the LED directly between a GPIO and ground without a current-limiting resistor.

## Optional DHT temperature sensor

```text
DHT VCC ── ESP32 3.3V
DHT GND ── ESP32 GND
DHT DATA ── ESP32 GPIO4
DHT DATA ── 10kΩ ── ESP32 3.3V
```

Many breakout boards already include the pull-up resistor. Do not add unnecessary duplicate pull-ups without checking the board.

## Optional 5 V fan driver

Never power or drive the fan directly from an ESP32 GPIO.

Use a logic-level MOSFET suitable for the fan current, such as an IRLZ44N for a small fan, or a ready-made MOSFET driver module. A 2N7000 is suitable only for very small loads; check the fan current and transistor rating.

```text
Regulated 5V (+) ─────────────── Fan (+)
Fan (-) ──────────────────────── MOSFET drain
MOSFET source ────────────────── GND
ESP32 GPIO25 ── 100Ω ─────────── MOSFET gate
MOSFET gate ── 10kΩ ──────────── GND
ESP32 GND ────────────────────── Fan supply GND
```

Flyback diode across the fan:

```text
Diode cathode (striped end) ── Fan (+) / regulated 5V
Diode anode ───────────────── Fan (-) / MOSFET drain
```

If the fan supply is separate from the ESP32 USB supply, the grounds **must** be connected together. Use a regulated 5 V supply with enough current for the fan's start-up current.

## Power

- Power the ESP32 through USB with a supply capable of at least 1 A.
- Do not power a fan from the ESP32 3.3 V pin.
- Keep sensor and logic wiring away from the fan motor wires where practical.
- If the ESP32 resets when the fan starts, use a separate regulated fan supply, common ground, shorter power wires, and check the driver/diode wiring.

## Pre-power checklist

- [ ] No mains wiring anywhere in the prototype
- [ ] PIR output goes to GPIO27
- [ ] LDR node goes to GPIO34
- [ ] LED has a 220 Ω resistor and correct polarity
- [ ] Fan is driven through a MOSFET/transistor, not directly by GPIO25
- [ ] Fan flyback diode orientation is correct
- [ ] ESP32 ground and fan supply ground are common
- [ ] No loose jumper wires touching adjacent breadboard rows
- [ ] Correct ESP32 board and serial port selected in Arduino IDE
