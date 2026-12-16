import math
import random
from dataclasses import dataclass
from datetime import datetime, timezone

FAULT_CODES= ("MOTOR", "BRAKE", "BATTERY", "GPS")
SCENARIOS= ("normal", "fault", "low-battery")
HUBS= (
    ("HUB-01", (41.5006, -7.6447)),
    ("HUB-02", (41.542, -7.603)),
    ("HUB-03", (41.475, -7.69)),
    ("HUB-04", (41.45, -7.54)),
    ("HUB-05", (41.575, -7.70)),
)
FIRST_NEWER_HUB= 2
PARKED_PER_NEWER_HUB= 2
FIRST_NEWER_INDEX= 9
DRAIN_PER_TICK= 1
CHARGE_PER_TICK= 2
FULL_BATTERY= 100
RETURN_AT= 8
FIRST_BATTERY_RANGE= (15, 100)
STEP_DEGREES= 0.0005
LOW_BATTERY_START= 25
FAULT_FROM_TICK= 3
FAULT_REPORT_TICKS= 3
REPAIR_TICKS= 120
FOREVER= math.inf


@dataclass
class SimVehicle:
    vehicle_id: str
    in_use: bool
    hub_id: str
    battery: int
    lat: float
    lon: float
    goes_out: bool
    fault_code: str | None= None
    fault_ticks: float= 0
    repair_ticks: float= 0


class Fleet:
    def __init__(self, count, seed, scenario, fault_rate=0.0):
        if count < 1:
            raise ValueError("count must be positive")
        if scenario not in SCENARIOS:
            raise ValueError(f"unknown scenario: {scenario}")
        self._rng= random.Random(seed)
        self._scenario= scenario
        self._fault_rate= fault_rate
        self._ticks= 0
        self._fault_code= self._rng.choice(FAULT_CODES)
        self._vehicles= [self._spawn(index) for index in range(count)]

    def tick(self, now: datetime):
        self._ticks += 1
        return [self._advance(vehicle, now) for vehicle in self._vehicles]

    def _spawn(self, index):
        low_battery= self._scenario == "low-battery"
        hub_id, (lat, lon)= self._hub_of(index)
        in_use= low_battery or index % 2 == 0
        return SimVehicle(
            vehicle_id=f"EB-{index + 1:03d}",
            in_use=in_use,
            hub_id=hub_id,
            battery=LOW_BATTERY_START if low_battery else self._rng.randint(*FIRST_BATTERY_RANGE),
            lat=lat,
            lon=lon,
            goes_out=in_use,
        )

    @staticmethod
    def _hub_of(index):
        if index % 4 == 3:
            return HUBS[1]
        slot= (index - FIRST_NEWER_INDEX) // 4
        if index % 4 == 1 and 0 <= slot < PARKED_PER_NEWER_HUB * (len(HUBS) - FIRST_NEWER_HUB):
            return HUBS[FIRST_NEWER_HUB + slot // PARKED_PER_NEWER_HUB]
        return HUBS[0]

    def _advance(self, vehicle, now):
        self._maybe_break(vehicle)
        fault= vehicle.fault_code if vehicle.fault_ticks > 0 else None
        if vehicle.repair_ticks > 0:
            vehicle.repair_ticks -= 1
            vehicle.fault_ticks -= 1
            self._charge(vehicle)
        elif vehicle.in_use:
            self._ride(vehicle)
        else:
            self._charge(vehicle)
            if vehicle.goes_out and vehicle.battery >= FULL_BATTERY:
                vehicle.in_use= True
        return self._reading(vehicle, now, fault)

    def _maybe_break(self, vehicle):
        if vehicle.repair_ticks > 0:
            return
        if self._scenario == "fault":
            if vehicle is self._vehicles[0] and self._ticks >= FAULT_FROM_TICK:
                self._break(vehicle, self._fault_code, FOREVER, FOREVER)
        elif self._fault_rate and self._rng.random() < self._fault_rate:
            self._break(vehicle, self._rng.choice(FAULT_CODES), FAULT_REPORT_TICKS, REPAIR_TICKS)

    def _break(self, vehicle, code, fault_ticks, repair_ticks):
        self._park(vehicle)
        vehicle.fault_code= code
        vehicle.fault_ticks= fault_ticks
        vehicle.repair_ticks= repair_ticks

    def _ride(self, vehicle):
        vehicle.battery= max(0, vehicle.battery - DRAIN_PER_TICK)
        vehicle.lat += self._rng.uniform(-STEP_DEGREES, STEP_DEGREES)
        vehicle.lon += self._rng.uniform(-STEP_DEGREES, STEP_DEGREES)
        if vehicle.battery <= RETURN_AT:
            self._park(vehicle)

    @staticmethod
    def _charge(vehicle):
        vehicle.battery= min(FULL_BATTERY, vehicle.battery + CHARGE_PER_TICK)

    @staticmethod
    def _park(vehicle):
        vehicle.in_use= False
        vehicle.lat, vehicle.lon= dict(HUBS)[vehicle.hub_id]

    @staticmethod
    def _reading(vehicle, now, fault):
        return {
            "vehicleId": vehicle.vehicle_id,
            "timestamp": now.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "batteryPercent": vehicle.battery,
            "position": {"lat": round(vehicle.lat, 6), "lon": round(vehicle.lon, 6)},
            "hubId": None if vehicle.in_use else vehicle.hub_id,
            "locked": not vehicle.in_use,
            "fault": {"code": fault} if fault else None,
        }
