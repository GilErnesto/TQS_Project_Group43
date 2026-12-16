import pytest

from config import Config


def test_defaults_when_environment_is_empty():
    config= Config.from_env({})

    assert config.mqtt_host == "localhost"
    assert config.mqtt_port == 1883
    assert config.vehicle_count == 10
    assert config.interval_seconds == 5.0
    assert config.seed == 1
    assert config.scenario == "normal"
    assert config.fault_rate == 0.0003


def test_environment_overrides_every_setting():
    config= Config.from_env(
        {
            "MQTT_HOST": "mqtt",
            "MQTT_PORT": "1884",
            "VEHICLE_COUNT": "50",
            "INTERVAL_SECONDS": "0.5",
            "SEED": "9",
            "SCENARIO": "low-battery",
            "FAULT_RATE": "0.01",
        }
    )

    assert (config.mqtt_host, config.mqtt_port) == ("mqtt", 1884)
    assert config.vehicle_count == 50
    assert config.interval_seconds == 0.5
    assert config.seed == 9
    assert config.scenario == "low-battery"
    assert config.fault_rate == 0.01


def test_non_numeric_port_is_rejected():
    with pytest.raises(ValueError):
        Config.from_env({"MQTT_PORT": "abc"})
