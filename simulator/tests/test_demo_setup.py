from datetime import datetime, timezone

from config import Config
from demo_setup import build_director

NOW= datetime(2026, 12, 16, 12, 0, 0, tzinfo=timezone.utc)


class FakeBackend:
    def __init__(self, failures=0):
        self.failures= failures
        self.asked= []
        self.technician_logins= 0
        self.started= []

    def register_riders(self, count):
        self.asked.append(count)
        if self.failures > 0:
            self.failures -= 1
            return []
        return [f"sim-rider-{n:02d}" for n in range(1, count + 1)]

    def login_technician(self):
        self.technician_logins += 1
        return self.technician_logins > 1

    def start_trip(self, rider, hub, vehicle):
        self.started.append(vehicle)
        return 201, None

    def end_trip(self, rider, hub):
        return 200, None

    def open_alerts(self):
        return []

    def open_tickets(self):
        return []


def config(**env):
    return Config.from_env({"VEHICLE_COUNT": "50", "SCENARIO": "demo", **env})


def test_defaults_describe_the_demo():
    settings= Config.from_env({})

    assert settings.api_url == "http://localhost:8080"
    assert settings.sim_password == "penedomove-demo"
    assert settings.in_use_share == 0.6
    assert settings.fault_every_seconds == 300.0
    assert settings.zone_exit_every_seconds == 120.0
    assert settings.auto_close_seconds == 3600.0
    assert settings.ride_speed_kmh == 25.0
    assert settings.report_share == 0.5


def test_the_demo_settings_come_from_the_environment():
    settings= config(API_URL="http://backend:8080", SIM_PASSWORD="x", IN_USE_SHARE="0.5", FAULT_EVERY_SECONDS="20",
                     ZONE_EXIT_EVERY_SECONDS="10", AUTO_CLOSE_SECONDS="60", RIDE_SPEED_KMH="40", REPORT_SHARE="1")

    assert settings.api_url == "http://backend:8080"
    assert settings.sim_password == "x"
    assert settings.in_use_share == 0.5
    assert (settings.fault_every_seconds, settings.zone_exit_every_seconds, settings.auto_close_seconds) == (20.0, 10.0, 60.0)
    assert settings.ride_speed_kmh == 40.0
    assert settings.report_share == 1.0


def test_it_registers_enough_riders_for_the_share_plus_a_few_spares():
    backend= FakeBackend()

    build_director(config(), backend, sleep=lambda seconds: None, log=lambda entry: None)

    assert backend.asked == [35]


def test_it_waits_for_the_backend_before_starting():
    backend= FakeBackend(failures=2)
    sleeps= []

    build_director(config(), backend, sleep=sleeps.append, log=lambda entry: None)

    assert backend.asked == [35, 35, 35]
    assert backend.technician_logins == 2
    assert len(sleeps) == 3
    assert all(seconds > 0 for seconds in sleeps)


def test_the_director_it_builds_starts_the_trips_of_the_configured_share():
    backend= FakeBackend()
    director= build_director(config(VEHICLE_COUNT="10"), backend, sleep=lambda seconds: None, log=lambda entry: None)

    for _ in range(3):
        readings= director.tick(NOW)

    assert len(readings) == 10
    assert len(backend.started) == 6
