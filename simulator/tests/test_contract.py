import json
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator, ValidationError

SCHEMA_PATH= Path(__file__).resolve().parents[2] / "contracts" / "telemetry.schema.json"

VALID= {
    "vehicleId": "EB-001",
    "timestamp": "2026-11-22T18:00:00Z",
    "batteryPercent": 87,
    "position": {"lat": 40.64, "lon": -8.65},
    "hubId": "HUB-01",
    "locked": True,
    "fault": None,
}


@pytest.fixture(scope="module")
def validator():
    return Draft202012Validator(json.loads(SCHEMA_PATH.read_text()))


def test_valid_reading_is_accepted(validator):
    validator.validate(VALID)


def test_fault_with_known_code_is_accepted(validator):
    validator.validate({**VALID, "fault": {"code": "MOTOR"}})


@pytest.mark.parametrize(
    "mutation",
    [
        {"batteryPercent": 101},
        {"batteryPercent": -1},
        {"batteryPercent": 50.5},
        {"fault": {"code": "UNKNOWN"}},
        {"locked": "yes"},
        {"position": {"lat": 91, "lon": 0}},
        {"vehicleId": ""},
        {"extra": 1},
    ],
)
def test_invalid_reading_is_rejected(validator, mutation):
    with pytest.raises(ValidationError):
        validator.validate({**VALID, **mutation})


@pytest.mark.parametrize("missing", list(VALID))
def test_missing_field_is_rejected(validator, missing):
    payload= {key: value for key, value in VALID.items() if key != missing}

    with pytest.raises(ValidationError):
        validator.validate(payload)
