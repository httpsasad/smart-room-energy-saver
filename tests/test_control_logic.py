import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "analysis"))

from control_logic import (
    RoomController,
    Settings,
    automatic_fan,
    automatic_light,
    classification_metrics,
)


class AutomaticLightTests(unittest.TestCase):
    def test_dim_occupied_room_turns_light_on(self):
        self.assertTrue(automatic_light(True, 20, False))

    def test_bright_occupied_room_keeps_light_off(self):
        self.assertFalse(automatic_light(True, 70, True))

    def test_empty_dim_room_keeps_light_off(self):
        self.assertFalse(automatic_light(False, 10, True))

    def test_hysteresis_retains_previous_state(self):
        self.assertTrue(automatic_light(True, 35, True))
        self.assertFalse(automatic_light(True, 35, False))


class RoomControllerTests(unittest.TestCase):
    def test_occupancy_expires_after_timeout(self):
        controller = RoomController(Settings(no_motion_timeout_sec=20))
        first = controller.update(0, True, 20, 29)
        still_occupied = controller.update(20, False, 20, 29)
        expired = controller.update(21, False, 20, 29)

        self.assertTrue(first["occupied"])
        self.assertTrue(first["light"])
        self.assertTrue(still_occupied["occupied"])
        self.assertFalse(expired["occupied"])
        self.assertFalse(expired["light"])
        self.assertFalse(expired["fan"])

    def test_manual_override_wins_over_automatic_logic(self):
        controller = RoomController()
        result = controller.update(
            0, False, 90, 24, light_mode="on", fan_mode="on"
        )
        self.assertTrue(result["light"])
        self.assertTrue(result["fan"])


class AutomaticFanTests(unittest.TestCase):
    def test_hot_occupied_room_turns_fan_on(self):
        self.assertTrue(automatic_fan(True, 30, False))

    def test_cool_occupied_room_turns_fan_off(self):
        self.assertFalse(automatic_fan(True, 25, True))

    def test_empty_hot_room_turns_fan_off(self):
        self.assertFalse(automatic_fan(False, 35, True))


class MetricsTests(unittest.TestCase):
    def test_metrics(self):
        metrics = classification_metrics(
            [True, True, False, False],
            [True, False, True, False],
        )
        self.assertEqual(metrics["accuracy_pct"], 50.0)
        self.assertEqual(metrics["false_on_rate_pct"], 25.0)
        self.assertEqual(metrics["missed_on_rate_pct"], 25.0)


if __name__ == "__main__":
    unittest.main()
