"""Tune brightness threshold/timeout on training sessions and test once.

Input CSV columns:
session_id,timestamp_sec,motion,brightness_pct,person_present,
expected_light,temperature_c

Sessions are split as complete recordings so test conditions remain unseen
during tuning.
"""

from __future__ import annotations

import argparse
import csv
import random
from collections import defaultdict
from pathlib import Path

from control_logic import Settings, classification_metrics, simulate_rows


def load_rows(path: Path) -> list[dict[str, object]]:
    with path.open(newline="", encoding="utf-8") as file:
        rows = list(csv.DictReader(file))

    required = {
        "session_id",
        "timestamp_sec",
        "motion",
        "brightness_pct",
        "expected_light",
    }
    if not rows:
        raise ValueError("CSV contains no data rows")
    missing = required.difference(rows[0].keys())
    if missing:
        raise ValueError(f"Missing required columns: {sorted(missing)}")

    for row in rows:
        row["timestamp_sec"] = float(row["timestamp_sec"])
        row["motion"] = int(row["motion"])
        row["brightness_pct"] = float(row["brightness_pct"])
        row["expected_light"] = int(row["expected_light"])
        if row.get("temperature_c") not in (None, ""):
            row["temperature_c"] = float(row["temperature_c"])

    return sorted(rows, key=lambda r: (str(r["session_id"]), float(r["timestamp_sec"])))


def split_sessions(
    rows: list[dict[str, object]], test_fraction: float = 0.30, seed: int = 42
) -> tuple[list[dict[str, object]], list[dict[str, object]]]:
    sessions: dict[str, list[dict[str, object]]] = defaultdict(list)
    for row in rows:
        sessions[str(row["session_id"])].append(row)

    session_ids = sorted(sessions)
    if len(session_ids) < 2:
        raise ValueError("At least two recording sessions are required")

    rng = random.Random(seed)
    rng.shuffle(session_ids)
    test_count = max(1, round(len(session_ids) * test_fraction))
    test_ids = set(session_ids[:test_count])

    train_rows: list[dict[str, object]] = []
    test_rows: list[dict[str, object]] = []
    for session_id in sorted(sessions):
        target = test_rows if session_id in test_ids else train_rows
        target.extend(sessions[session_id])

    return train_rows, test_rows


def evaluate(rows: list[dict[str, object]], settings: Settings) -> dict[str, float]:
    predictions = simulate_rows(rows, settings)
    expected = [bool(int(row["expected_light"])) for row in rows]
    return classification_metrics(predictions, expected)


def tune_settings(train_rows: list[dict[str, object]]) -> tuple[Settings, dict[str, float]]:
    best_settings: Settings | None = None
    best_metrics: dict[str, float] | None = None
    best_score: tuple[float, float, float] | None = None

    for threshold in range(20, 61, 5):
        for timeout in (30, 60, 90, 120, 180):
            settings = Settings(
                brightness_threshold_pct=float(threshold),
                hysteresis_pct=5.0,
                no_motion_timeout_sec=float(timeout),
            )
            metrics = evaluate(train_rows, settings)
            score = (
                metrics["accuracy_pct"],
                -metrics["false_on_rate_pct"],
                -metrics["missed_on_rate_pct"],
            )
            if best_score is None or score > best_score:
                best_score = score
                best_settings = settings
                best_metrics = metrics

    assert best_settings is not None and best_metrics is not None
    return best_settings, best_metrics


def print_metrics(title: str, metrics: dict[str, float]) -> None:
    print(title)
    print(f"  Samples:          {int(metrics['samples'])}")
    print(f"  Decision accuracy:{metrics['accuracy_pct']:7.2f}%")
    print(f"  False-ON rate:    {metrics['false_on_rate_pct']:7.2f}%")
    print(f"  Missed-ON rate:   {metrics['missed_on_rate_pct']:7.2f}%")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "csv_path",
        nargs="?",
        default=str(Path(__file__).with_name("sample_data.csv")),
        help="Labelled session CSV",
    )
    args = parser.parse_args()

    rows = load_rows(Path(args.csv_path))
    train_rows, test_rows = split_sessions(rows)
    settings, train_metrics = tune_settings(train_rows)
    test_metrics = evaluate(test_rows, settings)

    print("Selected settings from training sessions")
    print(f"  Brightness threshold: {settings.brightness_threshold_pct:.0f}%")
    print(f"  Hysteresis:           {settings.hysteresis_pct:.0f}%")
    print(f"  No-motion timeout:    {settings.no_motion_timeout_sec:.0f} seconds")
    print()
    print_metrics("Training metrics", train_metrics)
    print()
    print_metrics("Held-out test metrics", test_metrics)
    print()
    print("Note: if this was sample_data.csv, the data is synthetic and must")
    print("be replaced with real labelled sessions for the final report.")


if __name__ == "__main__":
    main()
