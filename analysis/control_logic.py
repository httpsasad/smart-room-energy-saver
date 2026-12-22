"""Testable Python mirror of the Smart Room Energy Saver control rules.

The ESP32 firmware is the source of truth for the hardware. This module keeps
the same core decisions in Python so the logic can be unit-tested and used for
offline threshold/timeout analysis.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Iterable, Mapping, Optional


@dataclass(frozen=True)
class Settings:
    brightness_threshold_pct: float = 35.0
    hysteresis_pct: float = 5.0
    no_motion_timeout_sec: float = 120.0
    fan_temperature_threshold_c: float = 28.0


def automatic_light(
    occupied: bool,
    brightness_pct: float,
    previous_light: bool,
    settings: Settings = Settings(),
) -> bool:
    """Return the automatic light state.

    The light turns on below threshold-hysteresis, off above
    threshold+hysteresis, and retains its previous state inside the band.
    An empty room always turns the light off.
    """
    if not occupied:
        return False
    if brightness_pct < settings.brightness_threshold_pct - settings.hysteresis_pct:
        return True
    if brightness_pct > settings.brightness_threshold_pct + settings.hysteresis_pct:
        return False
    return previous_light


def automatic_fan(
    occupied: bool,
    temperature_c: Optional[float],
    previous_fan: bool,
    settings: Settings = Settings(),
) -> bool:
    """Return the automatic fan state."""
    if not occupied:
        return False
    if temperature_c is None:
        return True
    if temperature_c >= settings.fan_temperature_threshold_c:
        return True
    if temperature_c <= settings.fan_temperature_threshold_c - 1.0:
        return False
    return previous_fan


class RoomController:
    """Stateful controller matching the firmware's occupancy timeout."""

    def __init__(self, settings: Settings = Settings()) -> None:
        self.settings = settings
        self.last_motion_time: Optional[float] = None
        self.occupied = False
        self.light = False
        self.fan = False

    def reset(self) -> None:
        self.last_motion_time = None
        self.occupied = False
        self.light = False
        self.fan = False

    def update(
        self,
        timestamp_sec: float,
        motion: bool,
        brightness_pct: float,
        temperature_c: Optional[float] = None,
        light_mode: str = "auto",
        fan_mode: str = "auto",
    ) -> dict[str, bool]:
        if motion:
            self.last_motion_time = timestamp_sec

        self.occupied = (
            self.last_motion_time is not None
            and timestamp_sec - self.last_motion_time
            <= self.settings.no_motion_timeout_sec
        )

        desired_light = automatic_light(
            self.occupied, brightness_pct, self.light, self.settings
        )
        if light_mode == "on":
            desired_light = True
        elif light_mode == "off":
            desired_light = False

        desired_fan = automatic_fan(
            self.occupied, temperature_c, self.fan, self.settings
        )
        if fan_mode == "on":
            desired_fan = True
        elif fan_mode == "off":
            desired_fan = False

        self.light = desired_light
        self.fan = desired_fan
        return {
            "occupied": self.occupied,
            "light": self.light,
            "fan": self.fan,
        }


def simulate_rows(
    rows: Iterable[Mapping[str, object]],
    settings: Settings = Settings(),
) -> list[bool]:
    """Simulate light decisions for labelled rows grouped by session."""
    predictions: list[bool] = []
    controller = RoomController(settings)
    current_session: Optional[object] = None

    for row in rows:
        session_id = row.get("session_id")
        if session_id != current_session:
            controller.reset()
            current_session = session_id

        temperature = row.get("temperature_c")
        result = controller.update(
            timestamp_sec=float(row["timestamp_sec"]),
            motion=bool(int(row["motion"])),
            brightness_pct=float(row["brightness_pct"]),
            temperature_c=None if temperature in (None, "") else float(temperature),
        )
        predictions.append(result["light"])

    return predictions


def classification_metrics(
    predicted: Iterable[bool], expected: Iterable[bool]
) -> dict[str, float]:
    """Calculate accuracy, false-ON rate, and missed-ON rate."""
    predicted_list = list(predicted)
    expected_list = list(expected)
    if len(predicted_list) != len(expected_list):
        raise ValueError("predicted and expected must have the same length")
    if not predicted_list:
        raise ValueError("at least one sample is required")

    correct = sum(p == e for p, e in zip(predicted_list, expected_list))
    false_on = sum(p and not e for p, e in zip(predicted_list, expected_list))
    missed_on = sum((not p) and e for p, e in zip(predicted_list, expected_list))
    total = len(predicted_list)

    return {
        "accuracy_pct": correct / total * 100.0,
        "false_on_rate_pct": false_on / total * 100.0,
        "missed_on_rate_pct": missed_on / total * 100.0,
        "samples": float(total),
    }
