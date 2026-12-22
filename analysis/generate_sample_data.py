"""Generate clearly labelled SYNTHETIC data to test the analysis pipeline.

Replace sample_data.csv with real labelled ESP32 sessions for the final
project report. Synthetic data must not be presented as measured results.
"""

from __future__ import annotations

import argparse
import csv
import random
from pathlib import Path


SCENARIOS = [
    # session_id, brightness_start, brightness_end, person_start, person_end,
    # still_start, still_end, temperature
    ("bright_empty", 78, 82, None, None, None, None, 26.0),
    ("bright_occupied", 72, 76, 20, 160, 90, 135, 27.0),
    ("dim_empty", 16, 14, None, None, None, None, 25.0),
    ("dim_occupied", 18, 15, 15, 165, 95, 140, 29.0),
    ("evening_occupied", 58, 22, 10, 170, 105, 145, 28.5),
    ("morning_occupied", 24, 64, 10, 170, 80, 120, 27.5),
    ("curtains_closed", 28, 25, 25, 155, 85, 130, 28.0),
    ("window_light", 48, 55, 20, 160, 90, 125, 26.5),
    ("short_visit_dim", 20, 19, 45, 105, 75, 95, 28.2),
    ("short_visit_bright", 70, 74, 45, 105, 75, 95, 26.8),
    ("dim_still_person", 17, 16, 10, 170, 35, 165, 29.2),
    ("changing_clouds", 42, 34, 15, 165, 90, 135, 27.8),
]


def generate_rows(seed: int = 42) -> list[dict[str, object]]:
    rng = random.Random(seed)
    rows: list[dict[str, object]] = []

    for (
        session_id,
        brightness_start,
        brightness_end,
        person_start,
        person_end,
        still_start,
        still_end,
        temperature,
    ) in SCENARIOS:
        for timestamp in range(0, 181):
            progress = timestamp / 180
            base_brightness = brightness_start + (
                brightness_end - brightness_start
            ) * progress
            brightness = max(0.0, min(100.0, rng.gauss(base_brightness, 2.5)))

            person_present = (
                person_start is not None
                and person_end is not None
                and person_start <= timestamp <= person_end
            )
            person_still = (
                still_start is not None
                and still_end is not None
                and still_start <= timestamp <= still_end
            )

            if not person_present:
                motion = rng.random() < 0.002
            elif person_still:
                motion = rng.random() < 0.015
            else:
                motion = rng.random() < 0.72

            expected_light = bool(person_present and brightness < 35.0)
            rows.append(
                {
                    "session_id": session_id,
                    "timestamp_sec": timestamp,
                    "motion": int(motion),
                    "brightness_pct": round(brightness, 2),
                    "person_present": int(person_present),
                    "expected_light": int(expected_light),
                    "temperature_c": round(rng.gauss(temperature, 0.25), 2),
                }
            )

    return rows


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "output",
        nargs="?",
        default=str(Path(__file__).with_name("sample_data.csv")),
        help="Output CSV path",
    )
    args = parser.parse_args()

    rows = generate_rows()
    output_path = Path(args.output)
    with output_path.open("w", newline="", encoding="utf-8") as file:
        writer = csv.DictWriter(file, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)

    print(f"Wrote {len(rows)} synthetic rows to {output_path}")
    print("WARNING: synthetic pipeline-test data only; not measured results.")


if __name__ == "__main__":
    main()
