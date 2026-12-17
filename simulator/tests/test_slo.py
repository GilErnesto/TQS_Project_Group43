import json
from datetime import datetime, timezone
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator

from slo import INSIDE_ZONE, OUTSIDE_ZONE, alert_latency, percentile, ready_for_trip, reading, within_limit

SCHEMA_PATH= Path(__file__).resolve().parents[2] / "contracts" / "telemetry.schema.json"
NOW= datetime(2026, 12, 12, 10, 0, 0, 250000, tzinfo=timezone.utc)
ZONE_LAT= (41.40, 41.60)
ZONE_LON= (-7.78, -7.50)


def inside_zone(position):
    lat, lon= position
    return ZONE_LAT[0] <= lat <= ZONE_LAT[1] and ZONE_LON[0] <= lon <= ZONE_LON[1]


@pytest.fixture(scope="module")
def validator():
    return Draft202012Validator(json.loads(SCHEMA_PATH.read_text()))


def test_percentile_takes_the_nearest_rank():
    assert percentile(list(range(1, 21)), 95) == 19


def test_percentile_of_one_hundred_is_the_largest():
    assert percentile([3, 9, 1], 100) == 9


def test_percentile_of_a_single_value_is_that_value():
    assert percentile([4.2], 95) == 4.2


def test_percentile_ignores_the_order_of_the_values():
    assert percentile([5, 1, 4, 2, 3], 50) == 3


def test_percentile_of_nothing_is_refused():
    with pytest.raises(ValueError):
        percentile([], 95)


def test_the_demo_zone_contains_the_inside_position_and_not_the_outside_one():
    assert inside_zone(INSIDE_ZONE)
    assert not inside_zone(OUTSIDE_ZONE)


def test_reading_follows_the_telemetry_contract(validator):
    validator.validate(reading("EB-050", NOW, OUTSIDE_ZONE))
    validator.validate(reading("EB-050", NOW, INSIDE_ZONE, hub_id="HUB-01"))


def test_reading_carries_the_millisecond_timestamp():
    assert reading("EB-050", NOW, INSIDE_ZONE)["timestamp"] == "2026-12-12T10:00:00.250Z"


def test_reading_at_a_hub_is_parked_and_locked():
    parked= reading("EB-050", NOW, INSIDE_ZONE, hub_id="HUB-01")
    assert parked["hubId"] == "HUB-01"
    assert parked["locked"] is True


def test_reading_away_from_a_hub_is_in_use_and_unlocked():
    riding= reading("EB-050", NOW, OUTSIDE_ZONE)
    assert riding["hubId"] is None
    assert riding["locked"] is False


def test_reading_has_no_fault_and_enough_battery_to_be_available():
    payload= reading("EB-050", NOW, INSIDE_ZONE, hub_id="HUB-01")
    assert payload["fault"] is None
    assert payload["batteryPercent"] >= 20


def test_alert_latency_is_the_time_between_the_reading_and_the_alert():
    alert= {"readingAt": "2026-12-12T10:00:00.200Z", "raisedAt": "2026-12-12T10:00:00.950Z"}
    assert alert_latency(alert) == pytest.approx(0.75)


def test_alert_latency_reads_nanosecond_timestamps():
    alert= {"readingAt": "2026-12-12T10:00:00Z", "raisedAt": "2026-12-12T10:00:02.123456789Z"}
    assert alert_latency(alert) == pytest.approx(2.123456)


def test_a_result_within_the_limit_passes():
    assert within_limit([0.1] * 19 + [9.9], 10) == (True, 0.1)


def test_a_result_over_the_limit_fails():
    assert within_limit([11.0, 12.0, 0.5], 10) == (False, 12.0)


def fleet_row(**changes):
    row= {"code": "EB-050", "state": "AVAILABLE", "hubCode": "HUB-01", "lastReadingAt": "2026-12-12T10:00:00Z"}
    return {**row, **changes}


def test_a_vehicle_is_ready_when_available_at_the_hub_after_a_reading():
    assert ready_for_trip(fleet_row(), "EB-050", "HUB-01")


def test_a_vehicle_still_at_another_hub_is_not_ready():
    assert not ready_for_trip(fleet_row(hubCode="HUB-05"), "EB-050", "HUB-01")


def test_a_vehicle_without_a_reading_is_not_ready():
    assert not ready_for_trip(fleet_row(lastReadingAt=None), "EB-050", "HUB-01")


def test_a_vehicle_that_is_not_available_is_not_ready():
    assert not ready_for_trip(fleet_row(state="UNAVAILABLE"), "EB-050", "HUB-01")


def test_a_row_of_another_vehicle_is_not_ready():
    assert not ready_for_trip(fleet_row(code="EB-001"), "EB-050", "HUB-01")
