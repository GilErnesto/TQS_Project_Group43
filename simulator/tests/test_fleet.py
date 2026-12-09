import json
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator

from fleet import FAULT_CODES, Fleet

SCHEMA_PATH= Path(__file__).resolve().parents[2] / "contracts" / "telemetry.schema.json"
START= datetime(2026, 11, 22, 18, 0, 0, tzinfo=timezone.utc)


def run(fleet, ticks):
    readings= []
    for index in range(ticks):
        readings.extend(fleet.tick(START + timedelta(seconds=5 * index)))
    return readings


def by_vehicle(readings):
    grouped= {}
    for reading in readings:
        grouped.setdefault(reading["vehicleId"], []).append(reading)
    return grouped


def test_every_reading_matches_the_contract():
    validator= Draft202012Validator(json.loads(SCHEMA_PATH.read_text()))

    for reading in run(Fleet(count=6, seed=1, scenario="normal"), 30):
        validator.validate(reading)


def test_each_tick_reports_every_vehicle_once():
    readings= Fleet(count=4, seed=1, scenario="normal").tick(START)

    assert sorted(r["vehicleId"] for r in readings) == ["EB-001", "EB-002", "EB-003", "EB-004"]


def test_timestamp_is_utc_iso_8601():
    reading= Fleet(count=1, seed=1, scenario="normal").tick(START)[0]

    assert reading["timestamp"] == "2026-11-22T18:00:00Z"


def test_battery_never_rises_and_never_goes_below_zero():
    grouped= by_vehicle(run(Fleet(count=4, seed=1, scenario="normal"), 300))

    for readings in grouped.values():
        levels= [r["batteryPercent"] for r in readings]
        assert min(levels) >= 0
        assert levels == sorted(levels, reverse=True)


def test_vehicle_in_use_is_unlocked_without_hub_and_drains():
    grouped= by_vehicle(run(Fleet(count=4, seed=1, scenario="normal"), 10))

    in_use= [rs for rs in grouped.values() if not rs[0]["locked"]]
    assert in_use
    for readings in in_use:
        assert all(r["hubId"] is None for r in readings)
        assert readings[-1]["batteryPercent"] < readings[0]["batteryPercent"]


def test_parked_vehicle_is_locked_at_a_hub_and_keeps_its_battery():
    grouped= by_vehicle(run(Fleet(count=4, seed=1, scenario="normal"), 10))

    parked= [rs for rs in grouped.values() if rs[0]["locked"]]
    assert parked
    for readings in parked:
        assert all(r["hubId"] for r in readings)
        assert readings[-1]["batteryPercent"] == readings[0]["batteryPercent"]
        assert readings[-1]["position"] == readings[0]["position"]


def test_same_seed_gives_same_output():
    first= run(Fleet(count=5, seed=7, scenario="normal"), 20)
    second= run(Fleet(count=5, seed=7, scenario="normal"), 20)

    assert first == second


def test_different_seed_gives_different_positions():
    first= run(Fleet(count=5, seed=1, scenario="normal"), 20)
    second= run(Fleet(count=5, seed=2, scenario="normal"), 20)

    assert [r["position"] for r in first] != [r["position"] for r in second]


def test_normal_scenario_never_reports_a_fault():
    readings= run(Fleet(count=6, seed=1, scenario="normal"), 100)

    assert all(r["fault"] is None for r in readings)


def test_fault_scenario_reports_a_known_fault():
    readings= run(Fleet(count=3, seed=1, scenario="fault"), 20)

    faults= [r["fault"] for r in readings if r["fault"] is not None]
    assert faults
    assert all(f["code"] in FAULT_CODES for f in faults)


def test_low_battery_scenario_starts_above_and_crosses_below_twenty_percent():
    grouped= by_vehicle(run(Fleet(count=3, seed=1, scenario="low-battery"), 15))

    for readings in grouped.values():
        assert readings[0]["batteryPercent"] >= 20
        assert readings[-1]["batteryPercent"] < 20


def test_unknown_scenario_is_rejected():
    with pytest.raises(ValueError):
        Fleet(count=1, seed=1, scenario="chaos")


def test_vehicle_count_must_be_positive():
    with pytest.raises(ValueError):
        Fleet(count=0, seed=1, scenario="normal")


def test_parked_vehicles_report_the_demo_hub_inside_the_vila_pouca_de_aguiar_zone():
    readings= Fleet(4, seed=1, scenario="normal").tick(datetime(2026, 12, 9, tzinfo=timezone.utc))
    parked= [r for r in readings if r["hubId"] == "HUB-01"]
    assert parked
    for reading in parked:
        assert 41.40 < reading["position"]["lat"] < 41.60
        assert -7.78 < reading["position"]["lon"] < -7.50


def test_parked_vehicles_are_split_between_the_two_demo_hubs():
    readings= Fleet(8, seed=1, scenario="normal").tick(datetime(2026, 12, 9, tzinfo=timezone.utc))
    hubs= {r["vehicleId"]: r["hubId"] for r in readings if r["hubId"]}
    assert hubs == {"EB-002": "HUB-01", "EB-004": "HUB-02", "EB-006": "HUB-01", "EB-008": "HUB-02"}
    second= next(r for r in readings if r["vehicleId"] == "EB-004")
    assert second["position"] == {"lat": 41.542, "lon": -7.603}
