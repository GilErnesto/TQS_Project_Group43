import math
import time

from api import emit
from demo_fleet import DemoFleet
from director import Director

SPARE_RIDERS= 5
RETRY_SECONDS= 5.0


def build_director(config, backend, sleep=time.sleep, log=emit):
    wanted= math.ceil(config.in_use_share * config.vehicle_count) + SPARE_RIDERS
    riders= backend.register_riders(wanted)
    while not riders:
        log({"actor": "simulator", "event": "backend.waiting"})
        sleep(RETRY_SECONDS)
        riders= backend.register_riders(wanted)
    while not backend.login_technician():
        log({"actor": "simulator", "event": "technician.waiting"})
        sleep(RETRY_SECONDS)
    fleet= DemoFleet(
        count=config.vehicle_count, seed=config.seed, speed_kmh=config.ride_speed_kmh,
        interval_seconds=config.interval_seconds)
    return Director(
        fleet, backend, riders, config.seed, log=log, in_use_share=config.in_use_share,
        fault_every=config.fault_every_seconds, zone_exit_every=config.zone_exit_every_seconds,
        auto_close=config.auto_close_seconds, report_share=config.report_share)
