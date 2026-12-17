import json
from collections import Counter
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator

from demo_fleet import ZONE, DemoFleet, nearest_outside
from fleet import FAULT_CODES, HUBS

SCHEMA_PATH= Path(__file__).resolve().parents[2] / "contracts" / "telemetry.schema.json"
START= datetime(2026, 12, 16, 12, 0, 0, tzinfo=timezone.utc)
HUB_POSITION= dict(HUBS)
FAST= 300.0


def make(count=10, speed=FAST, seed=1):
    return DemoFleet(count=count, seed=seed, speed_kmh=speed, interval_seconds=5.0)


def tick(fleet, index=0):
    return fleet.tick(START + timedelta(seconds=5 * index))


def of(readings, vehicle_id):
    return next(r for r in readings if r["vehicleId"] == vehicle_id)


def inside(position):
    lat_min, lat_max, lon_min, lon_max= ZONE
    return lat_min <= position["lat"] <= lat_max and lon_min <= position["lon"] <= lon_max


def ride_until_waiting(fleet, vehicle_id, limit=200):
    for index in range(limit):
        readings, arrivals= tick(fleet, index)
        if vehicle_id in arrivals:
            return index, readings
    raise AssertionError("the vehicle never arrived")


def test_every_reading_matches_the_contract():
    validator= Draft202012Validator(json.loads(SCHEMA_PATH.read_text()))
    fleet= make()
    fleet.start_ride("EB-002", "HUB-01")
    for index in range(40):
        readings, _= tick(fleet, index)
        for reading in readings:
            validator.validate(reading)


def test_vehicles_start_parked_at_the_hub_of_their_number_with_different_batteries():
    fleet= make(50)
    readings, arrivals= tick(fleet)

    assert arrivals == []
    assert all(r["locked"] and r["hubId"] for r in readings)
    assert Counter(r["hubId"] for r in readings) == {code: 10 for code, _ in HUBS}
    assert of(readings, "EB-001")["hubId"] == "HUB-01"
    assert of(readings, "EB-002")["hubId"] == "HUB-02"
    assert len({r["batteryPercent"] for r in readings}) >= 15


def test_a_riding_vehicle_has_no_hub_is_unlocked_and_moves_in_a_straight_line_to_the_destination():
    fleet= make(speed=60.0)
    fleet.start_ride("EB-001", "HUB-02")

    first, _= tick(fleet, 0)
    second, _= tick(fleet, 1)

    one, two= of(first, "EB-001"), of(second, "EB-001")
    assert one["hubId"] is None and one["locked"] is False
    start, end= HUB_POSITION["HUB-01"], HUB_POSITION["HUB-02"]
    for reading in (one, two):
        lat, lon= reading["position"]["lat"], reading["position"]["lon"]
        fraction= (lat - start[0]) / (end[0] - start[0])
        assert 0 < fraction < 1
        assert lon == pytest.approx(start[1] + (end[1] - start[1]) * fraction, abs=1e-5)
    assert two["position"]["lat"] > one["position"]["lat"]


def test_speed_decides_how_long_the_trip_takes():
    slow, fast= make(speed=30.0), make(speed=60.0)
    slow.start_ride("EB-001", "HUB-02")
    fast.start_ride("EB-001", "HUB-02")

    slow_ticks, _= ride_until_waiting(slow, "EB-001")
    fast_ticks, _= ride_until_waiting(fast, "EB-001")

    assert slow_ticks == pytest.approx(2 * fast_ticks, abs=2)


def test_the_vehicle_waits_at_the_destination_until_it_is_parked():
    fleet= make()
    fleet.start_ride("EB-001", "HUB-02")
    _, readings= ride_until_waiting(fleet, "EB-001")

    waiting= of(readings, "EB-001")
    assert waiting["position"] == {"lat": HUB_POSITION["HUB-02"][0], "lon": HUB_POSITION["HUB-02"][1]}
    assert waiting["hubId"] is None and waiting["locked"] is False
    _, arrivals= tick(fleet, 999)
    assert "EB-001" in arrivals

    fleet.park("EB-001")
    parked= of(tick(fleet, 1000)[0], "EB-001")
    assert parked["hubId"] == "HUB-02" and parked["locked"] is True
    assert "EB-001" not in tick(fleet, 1001)[1]


def test_a_waiting_vehicle_can_be_sent_to_another_hub():
    fleet= make()
    fleet.start_ride("EB-001", "HUB-02")
    ride_until_waiting(fleet, "EB-001")

    fleet.redirect("EB-001", "HUB-03")
    ride_until_waiting(fleet, "EB-001")
    fleet.park("EB-001")

    assert of(tick(fleet, 1)[0], "EB-001")["hubId"] == "HUB-03"


def test_riding_drains_the_battery_and_parking_charges_it():
    fleet= make(speed=20.0)
    before= of(tick(fleet)[0], "EB-001")["batteryPercent"]
    fleet.start_ride("EB-001", "HUB-02")
    for index in range(1, 60):
        readings, _= tick(fleet, index)
    riding= of(readings, "EB-001")["batteryPercent"]

    assert riding < before

    ride_until_waiting(fleet, "EB-001", limit=2000)
    fleet.park("EB-001")
    drained= of(tick(fleet, 3000)[0], "EB-001")["batteryPercent"]
    for index in range(3001, 3030):
        readings, _= tick(fleet, index)

    assert of(readings, "EB-001")["batteryPercent"] > drained


def test_battery_always_stays_between_zero_and_one_hundred():
    fleet= make(speed=20.0)
    for vehicle_id in ("EB-001", "EB-003"):
        fleet.start_ride(vehicle_id, "HUB-02")
    for index in range(1500):
        for reading in tick(fleet, index)[0]:
            assert 0 <= reading["batteryPercent"] <= 100


def test_a_diverted_vehicle_leaves_the_zone_and_comes_back():
    fleet= make(speed=60.0)
    fleet.start_ride("EB-001", "HUB-02")
    tick(fleet, 0)

    assert fleet.divert("EB-001") is not None

    positions= []
    for index in range(1, 400):
        readings, arrivals= tick(fleet, index)
        positions.append(of(readings, "EB-001")["position"])
        if "EB-001" in arrivals:
            break
    flags= [inside(p) for p in positions]
    assert False in flags
    assert flags[-1] is True
    assert flags.index(False) > 0
    assert True in flags[flags.index(False):]


def test_a_vehicle_that_is_not_riding_cannot_be_diverted():
    assert make().divert("EB-002") is None


def test_a_fault_is_reported_in_three_readings_and_the_vehicle_stays_broken():
    fleet= make()
    fleet.begin_fault("EB-002", "BRAKE")

    flags= [of(tick(fleet, index)[0], "EB-002")["fault"] for index in range(6)]

    assert flags[:3] == [{"code": "BRAKE"}] * 3
    assert flags[3:] == [None] * 3
    assert "EB-002" not in fleet.ready_to_ride()


def test_a_repaired_vehicle_can_ride_again():
    fleet= make()
    fleet.begin_fault("EB-002", "MOTOR")
    fleet.repair("EB-002")

    assert "EB-002" in fleet.ready_to_ride()


def test_a_fault_during_the_trip_does_not_stop_it():
    fleet= make()
    fleet.start_ride("EB-001", "HUB-02")
    fleet.begin_fault("EB-001", "GPS")

    index, readings= ride_until_waiting(fleet, "EB-001")

    assert of(readings, "EB-001")["position"]["lat"] == HUB_POSITION["HUB-02"][0]


def test_only_parked_charged_vehicles_are_ready_to_ride():
    fleet= make(50)
    ready= fleet.ready_to_ride()
    fleet.start_ride(ready[0], "HUB-01")

    assert ready[0] not in fleet.ready_to_ride()
    assert fleet.riding() == [ready[0]]
    assert all(fleet.vehicle(v).battery >= 30 for v in ready)


def test_same_seed_gives_the_same_batteries():
    assert [r["batteryPercent"] for r in tick(make(20, seed=5))[0]] == [r["batteryPercent"] for r in tick(make(20, seed=5))[0]]


def test_fault_codes_are_the_ones_of_the_contract():
    fleet= make()
    for code in FAULT_CODES:
        fleet.begin_fault("EB-002", code)
        assert of(tick(fleet)[0], "EB-002")["fault"] == {"code": code}


@pytest.mark.parametrize("lat, lon, side", [
    (41.595, -7.64, "north"),
    (41.405, -7.64, "south"),
    (41.50, -7.505, "east"),
    (41.50, -7.775, "west"),
])
def test_the_way_out_is_through_the_nearest_edge_of_the_zone(lat, lon, side):
    point= nearest_outside(lat, lon)

    assert not inside({"lat": point[0], "lon": point[1]})
    lat_min, lat_max, lon_min, lon_max= ZONE
    assert {"north": point[0] > lat_max, "south": point[0] < lat_min,
            "east": point[1] > lon_max, "west": point[1] < lon_min}[side]


def test_it_lists_its_vehicle_ids_in_order():
    assert make(3).vehicle_ids() == ["EB-001", "EB-002", "EB-003"]
