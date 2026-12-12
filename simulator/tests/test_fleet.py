import json
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator

from fleet import FAULT_CODES, HUBS, Fleet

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


def test_battery_stays_between_zero_and_one_hundred():
    for reading in run(Fleet(count=6, seed=1, scenario="normal"), 400):
        assert 0 <= reading["batteryPercent"] <= 100


def test_vehicles_start_with_different_batteries():
    readings= Fleet(count=50, seed=1, scenario="normal").tick(START)

    levels= {r["batteryPercent"] for r in readings}
    assert len(levels) >= 20
    assert min(levels) < 40 < 80 < max(levels)


def test_vehicle_in_use_is_unlocked_without_hub_and_drains():
    grouped= by_vehicle(run(Fleet(count=4, seed=1, scenario="normal"), 5))

    in_use= [rs for rs in grouped.values() if not rs[0]["locked"]]
    assert in_use
    for readings in in_use:
        assert all(r["hubId"] is None for r in readings)
        assert readings[-1]["batteryPercent"] < readings[0]["batteryPercent"]


def test_parked_vehicle_charges_at_its_hub_without_moving():
    grouped= by_vehicle(run(Fleet(count=4, seed=1, scenario="normal"), 10))

    parked= [rs for rs in grouped.values() if rs[0]["locked"]]
    assert parked
    for readings in parked:
        assert all(r["hubId"] for r in readings)
        assert readings[-1]["position"] == readings[0]["position"]
        levels= [r["batteryPercent"] for r in readings]
        assert levels == sorted(levels)
        assert levels[-1] > levels[0] or levels[0] == 100


def test_a_vehicle_returns_to_its_hub_when_the_battery_is_nearly_flat_and_then_charges():
    fleet= Fleet(count=2, seed=1, scenario="normal")
    readings= [r for r in run(fleet, 200) if r["vehicleId"] == "EB-001"]

    returned= next(i for i, r in enumerate(readings) if r["locked"])
    assert readings[returned]["hubId"] == "HUB-01"
    assert readings[returned]["batteryPercent"] <= 10
    assert readings[returned + 10]["batteryPercent"] > readings[returned]["batteryPercent"]
    assert readings[returned + 10]["locked"]


def test_a_fully_charged_vehicle_goes_out_again():
    readings= [r for r in run(Fleet(count=2, seed=1, scenario="normal"), 400) if r["vehicleId"] == "EB-001"]

    outings= sum(1 for before, after in zip(readings, readings[1:]) if before["locked"] and not after["locked"])
    assert outings >= 1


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


def test_six_parked_vehicles_start_at_the_three_newer_demo_hubs():
    readings= Fleet(32, seed=1, scenario="normal").tick(datetime(2026, 12, 9, tzinfo=timezone.utc))
    hubs= {r["vehicleId"]: r["hubId"] for r in readings if r["hubId"]}
    assert {code: hubs[code] for code in ("EB-010", "EB-014", "EB-018", "EB-022", "EB-026", "EB-030")} == {
        "EB-010": "HUB-03", "EB-014": "HUB-03", "EB-018": "HUB-04",
        "EB-022": "HUB-04", "EB-026": "HUB-05", "EB-030": "HUB-05",
    }
    assert hubs["EB-002"] == "HUB-01"
    assert hubs["EB-004"] == "HUB-02"
    fourth= next(r for r in readings if r["vehicleId"] == "EB-018")
    assert fourth["position"] == {"lat": 41.45, "lon": -7.54}


def test_every_demo_hub_lies_inside_the_vila_pouca_de_aguiar_zone():
    for _, (lat, lon) in HUBS:
        assert 41.40 < lat < 41.60
        assert -7.78 < lon < -7.50


def faults_of(readings):
    return [r for r in readings if r["fault"] is not None]


def test_a_fault_rate_makes_vehicles_report_faults_now_and_then():
    readings= run(Fleet(count=20, seed=1, scenario="normal", fault_rate=0.01), 200)

    faults= faults_of(readings)
    assert faults
    assert all(f["fault"]["code"] in FAULT_CODES for f in faults)
    assert len({f["vehicleId"] for f in faults}) < 20


def test_without_a_fault_rate_nothing_ever_breaks():
    assert not faults_of(run(Fleet(count=20, seed=1, scenario="normal", fault_rate=0.0), 300))


def test_a_random_fault_is_reported_in_three_readings_and_then_stops():
    grouped= by_vehicle(run(Fleet(count=3, seed=4, scenario="normal", fault_rate=0.02), 300))

    broken= [rs for rs in grouped.values() if faults_of(rs)]
    assert broken
    for readings in broken:
        flags= [r["fault"] is not None for r in readings]
        first= flags.index(True)
        assert flags[first:first + 3] == [True, True, True]
        assert not any(flags[first + 3:first + 40])


def test_a_broken_vehicle_stays_parked_at_its_hub_while_it_waits_for_repair():
    grouped= by_vehicle(run(Fleet(count=3, seed=4, scenario="normal", fault_rate=0.02), 300))

    for readings in grouped.values():
        if not faults_of(readings):
            continue
        first= next(i for i, r in enumerate(readings) if r["fault"] is not None)
        waiting= readings[first:first + 100]
        assert all(r["locked"] and r["hubId"] for r in waiting)
        assert len({(r["position"]["lat"], r["position"]["lon"]) for r in waiting}) == 1


def test_a_repaired_vehicle_that_goes_out_rejoins_the_cycle():
    readings= by_vehicle(run(Fleet(count=2, seed=1, scenario="normal", fault_rate=0.003), 1500))["EB-001"]

    first= next(i for i, r in enumerate(readings) if r["fault"] is not None)
    assert any(not r["locked"] for r in readings[first + 130:])
