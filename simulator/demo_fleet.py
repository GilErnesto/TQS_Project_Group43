import math
import random
from dataclasses import dataclass, field
from datetime import timezone

from fleet import HUBS

ZONE= (41.40, 41.60, -7.78, -7.50)
OUTSIDE_MARGIN= 0.003
KM_PER_DEGREE= 111.32
DRAIN_PER_MINUTE= 0.5
CHARGE_PER_MINUTE= 2.0
MIN_BATTERY_TO_RIDE= 30
FIRST_BATTERY_RANGE= (60, 100)
FAULT_REPORT_TICKS= 3

PARKED= "PARKED"
RIDING= "RIDING"
WAITING= "WAITING"


@dataclass
class DemoVehicle:
    vehicle_id: str
    hub_id: str
    battery: float
    lat: float
    lon: float
    phase: str= PARKED
    route: list= field(default_factory=list)
    destination: str | None= None
    fault_code: str | None= None
    fault_ticks: int= 0
    broken: bool= False
    diverted: bool= False


def km_between(lat1, lon1, lat2, lon2):
    north= (lat2 - lat1) * KM_PER_DEGREE
    east= (lon2 - lon1) * KM_PER_DEGREE * math.cos(math.radians((lat1 + lat2) / 2))
    return math.hypot(north, east)


def nearest_outside(lat, lon):
    lat_min, lat_max, lon_min, lon_max= ZONE
    scale= math.cos(math.radians(lat))
    ways= (
        ((lat_max - lat) * KM_PER_DEGREE, (lat_max + OUTSIDE_MARGIN, lon)),
        ((lat - lat_min) * KM_PER_DEGREE, (lat_min - OUTSIDE_MARGIN, lon)),
        ((lon_max - lon) * KM_PER_DEGREE * scale, (lat, lon_max + OUTSIDE_MARGIN)),
        ((lon - lon_min) * KM_PER_DEGREE * scale, (lat, lon_min - OUTSIDE_MARGIN)),
    )
    return min(ways, key=lambda way: way[0])[1]


class DemoFleet:
    def __init__(self, count, seed, speed_kmh=15.0, interval_seconds=5.0):
        if count < 1:
            raise ValueError("count must be positive")
        self._hubs= dict(HUBS)
        self._interval= interval_seconds
        self._step_km= speed_kmh * interval_seconds / 3600
        rng= random.Random(seed)
        self._vehicles= {}
        for index in range(count):
            hub_id, (lat, lon)= HUBS[index % len(HUBS)]
            vehicle_id= f"EB-{index + 1:03d}"
            self._vehicles[vehicle_id]= DemoVehicle(
                vehicle_id, hub_id, float(rng.randint(*FIRST_BATTERY_RANGE)), lat, lon)

    def vehicle(self, vehicle_id):
        return self._vehicles[vehicle_id]

    def vehicle_ids(self):
        return list(self._vehicles)

    def ready_to_ride(self):
        return [v.vehicle_id for v in self._vehicles.values()
                if v.phase == PARKED and not v.broken and v.battery >= MIN_BATTERY_TO_RIDE]

    def riding(self):
        return [v.vehicle_id for v in self._vehicles.values() if v.phase in (RIDING, WAITING)]

    def start_ride(self, vehicle_id, destination):
        vehicle= self._vehicles[vehicle_id]
        vehicle.phase= RIDING
        vehicle.destination= destination
        vehicle.route= [self._hubs[destination]]
        vehicle.diverted= False

    def redirect(self, vehicle_id, destination):
        self.start_ride(vehicle_id, destination)

    def park(self, vehicle_id):
        vehicle= self._vehicles[vehicle_id]
        vehicle.phase= PARKED
        vehicle.hub_id= vehicle.destination
        vehicle.lat, vehicle.lon= self._hubs[vehicle.hub_id]
        vehicle.route= []
        vehicle.destination= None
        vehicle.diverted= False

    def divert(self, vehicle_id):
        vehicle= self._vehicles[vehicle_id]
        if vehicle.phase != RIDING or vehicle.diverted:
            return None
        point= nearest_outside(vehicle.lat, vehicle.lon)
        vehicle.route.insert(0, point)
        vehicle.diverted= True
        return point

    def begin_fault(self, vehicle_id, code):
        vehicle= self._vehicles[vehicle_id]
        vehicle.broken= True
        vehicle.fault_code= code
        vehicle.fault_ticks= FAULT_REPORT_TICKS

    def repair(self, vehicle_id):
        vehicle= self._vehicles[vehicle_id]
        vehicle.broken= False
        vehicle.fault_code= None
        vehicle.fault_ticks= 0

    def tick(self, now):
        readings= []
        for vehicle in self._vehicles.values():
            self._advance(vehicle)
            readings.append(self._reading(vehicle, now))
            if vehicle.fault_ticks > 0:
                vehicle.fault_ticks -= 1
        waiting= [v.vehicle_id for v in self._vehicles.values() if v.phase == WAITING]
        return readings, waiting

    def _advance(self, vehicle):
        minutes= self._interval / 60
        if vehicle.phase == PARKED:
            vehicle.battery= min(100.0, vehicle.battery + CHARGE_PER_MINUTE * minutes)
        elif vehicle.phase == RIDING:
            vehicle.battery= max(0.0, vehicle.battery - DRAIN_PER_MINUTE * minutes)
            self._move(vehicle)

    def _move(self, vehicle):
        remaining= self._step_km
        while remaining > 0 and vehicle.route:
            lat, lon= vehicle.route[0]
            distance= km_between(vehicle.lat, vehicle.lon, lat, lon)
            if distance <= remaining:
                vehicle.lat, vehicle.lon= lat, lon
                vehicle.route.pop(0)
                remaining -= distance
            else:
                share= remaining / distance
                vehicle.lat += (lat - vehicle.lat) * share
                vehicle.lon += (lon - vehicle.lon) * share
                remaining= 0
        if not vehicle.route:
            vehicle.phase= WAITING

    @staticmethod
    def _reading(vehicle, now):
        parked= vehicle.phase == PARKED
        reported= vehicle.fault_ticks > 0
        return {
            "vehicleId": vehicle.vehicle_id,
            "timestamp": now.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "batteryPercent": max(0, min(100, round(vehicle.battery))),
            "position": {"lat": round(vehicle.lat, 6), "lon": round(vehicle.lon, 6)},
            "hubId": vehicle.hub_id if parked else None,
            "locked": parked,
            "fault": {"code": vehicle.fault_code} if reported else None,
        }
