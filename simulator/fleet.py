import random
from dataclasses import dataclass
from datetime import datetime, timezone

FAULT_CODES= ("MOTOR", "BRAKE", "BATTERY", "GPS")
SCENARIOS= ("normal", "fault", "low-battery")
HUBS= (("HUB-01", (41.5006, -7.6447)), ("HUB-02", (41.542, -7.603)))
DRAIN_PER_TICK= 1
STEP_DEGREES= 0.0005
LOW_BATTERY_START= 25
FAULT_FROM_TICK= 3


@dataclass
class SimVehicle:
    vehicle_id: str
    in_use: bool
    hub_id: str
    battery: int
    lat: float
    lon: float
    fault_code: str | None= None


class Fleet:
    def __init__(self, count, seed, scenario):
        if count < 1:
            raise ValueError("count must be positive")
        if scenario not in SCENARIOS:
            raise ValueError(f"unknown scenario: {scenario}")
        self._rng= random.Random(seed)
        self._scenario= scenario
        self._ticks= 0
        self._fault_code= self._rng.choice(FAULT_CODES)
        self._vehicles= [self._spawn(index) for index in range(count)]

    def tick(self, now: datetime):
        self._ticks += 1
        return [self._advance(vehicle, now) for vehicle in self._vehicles]

    def _spawn(self, index):
        low_battery= self._scenario == "low-battery"
        hub_id, (lat, lon)= HUBS[1] if index % 4 == 3 else HUBS[0]
        return SimVehicle(
            vehicle_id=f"EB-{index + 1:03d}",
            in_use=low_battery or index % 2 == 0,
            hub_id=hub_id,
            battery=LOW_BATTERY_START if low_battery else self._rng.randint(60, 100),
            lat=lat,
            lon=lon,
        )

    def _advance(self, vehicle, now):
        if vehicle.in_use:
            vehicle.battery= max(0, vehicle.battery - DRAIN_PER_TICK)
            vehicle.lat += self._rng.uniform(-STEP_DEGREES, STEP_DEGREES)
            vehicle.lon += self._rng.uniform(-STEP_DEGREES, STEP_DEGREES)
        if self._scenario == "fault" and vehicle is self._vehicles[0] and self._ticks >= FAULT_FROM_TICK:
            vehicle.fault_code= self._fault_code
        return self._reading(vehicle, now)

    @staticmethod
    def _reading(vehicle, now):
        return {
            "vehicleId": vehicle.vehicle_id,
            "timestamp": now.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "batteryPercent": vehicle.battery,
            "position": {"lat": round(vehicle.lat, 6), "lon": round(vehicle.lon, 6)},
            "hubId": None if vehicle.in_use else vehicle.hub_id,
            "locked": not vehicle.in_use,
            "fault": {"code": vehicle.fault_code} if vehicle.fault_code else None,
        }
