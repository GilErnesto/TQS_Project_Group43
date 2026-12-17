import random
from collections import deque
from datetime import datetime, timedelta, timezone

from api import emit
from demo_fleet import RIDING, km_between, nearest_outside
from fleet import FAULT_CODES, HUBS

MAX_STARTS_PER_TICK= 3
REFUSED_BLOCK= timedelta(seconds=60)
EMISSION_LOG_SECONDS= 10
RIDING_FAULT_SHARE= 0.7
SEVERITIES= ("BLOCKING", "MINOR")
HUB_CODES= [code for code, _ in HUBS]


def iso(moment):
    return moment.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse(text):
    try:
        return datetime.fromisoformat(text)
    except (TypeError, ValueError):
        return None


def ticket_id_of(body):
    if not isinstance(body, dict):
        return None
    return body.get("ticketId") or (body.get("id") if "slaDeadline" in body else None)


class Director:
    def __init__(self, fleet, backend, riders, seed, log=emit, in_use_share=0.6, fault_every=300.0,
                 zone_exit_every=120.0, auto_close=3600.0, report_share=0.5, technician_every=60.0):
        self._fleet= fleet
        self._backend= backend
        self._free= deque(riders)
        self._rng= random.Random(seed)
        self._emit= log
        self._target= round(in_use_share * len(fleet.vehicle_ids()))
        self._fault_every= timedelta(seconds=fault_every)
        self._zone_exit_every= timedelta(seconds=zone_exit_every)
        self._auto_close= timedelta(seconds=auto_close)
        self._report_share= report_share
        self._technician_every= timedelta(seconds=technician_every)
        self._rider_of= {}
        self._blocked= {}
        self._arrived= []
        self._next_fault= None
        self._next_zone_exit= None
        self._next_technician= None
        self._emission_since= None
        self._emission_count= 0

    def tick(self, now):
        if self._next_fault is None:
            self._next_fault= now + self._fault_every
            self._next_zone_exit= now + self._zone_exit_every
            self._emission_since= now
        self._finish_trips(now)
        self._start_trips(now)
        if self._fault_every and now >= self._next_fault:
            self._inject_fault(now)
            self._next_fault= now + self._fault_every
        if self._zone_exit_every and now >= self._next_zone_exit and self._leave_zone(now):
            self._next_zone_exit= now + self._zone_exit_every
        if self._next_technician is None or now >= self._next_technician:
            self._technician_round(now)
            self._next_technician= now + self._technician_every
        readings, self._arrived= self._fleet.tick(now)
        self._count_emission(now, len(readings))
        return readings

    def _log(self, now, event, **fields):
        self._emit({"at": iso(now), "actor": "director", "event": event, **fields})

    def _count_emission(self, now, readings):
        self._emission_count += readings
        elapsed= (now - self._emission_since).total_seconds()
        if elapsed >= EMISSION_LOG_SECONDS:
            self._log(now, "emission.rate", readingsPerSecond=round(self._emission_count / elapsed, 2))
            self._emission_since= now
            self._emission_count= 0

    def _finish_trips(self, now):
        for vehicle_id in self._arrived:
            rider= self._rider_of[vehicle_id]
            destination= self._fleet.vehicle(vehicle_id).destination
            status, _= self._backend.end_trip(rider, destination)
            if status == 409:
                other= HUB_CODES[(HUB_CODES.index(destination) + 1) % len(HUB_CODES)]
                self._fleet.redirect(vehicle_id, other)
                self._log(now, "trip.redirected", vehicle=vehicle_id, rider=rider, full=destination, to=other)
            elif status in (200, 404):
                self._fleet.park(vehicle_id)
                self._free.append(self._rider_of.pop(vehicle_id))
                self._log(now, "trip.ended", vehicle=vehicle_id, rider=rider, hub=destination, status=status)

    def _start_trips(self, now):
        attempts= 0
        while attempts < MAX_STARTS_PER_TICK and self._free and len(self._fleet.riding()) < self._target:
            candidates= [v for v in self._fleet.ready_to_ride() if self._blocked.get(v, now) <= now]
            if not candidates:
                break
            vehicle_id= self._rng.choice(candidates)
            rider= self._free.popleft()
            origin= self._fleet.vehicle(vehicle_id).hub_id
            status, message= self._backend.start_trip(rider, origin, vehicle_id)
            attempts += 1
            if status == 201:
                destination= self._rng.choice([hub for hub in HUB_CODES if hub != origin])
                self._fleet.start_ride(vehicle_id, destination)
                self._rider_of[vehicle_id]= rider
                self._log(now, "trip.started", vehicle=vehicle_id, rider=rider, hub=origin, destination=destination)
                continue
            self._free.append(rider)
            if message and "charge to pay" in message:
                self._backend.pay_open_charges(rider)
            else:
                self._blocked[vehicle_id]= now + REFUSED_BLOCK
            self._log(now, "trip.refused", vehicle=vehicle_id, rider=rider, status=status)

    def _inject_fault(self, now):
        code= self._rng.choice(FAULT_CODES)
        riding= [v for v in self._fleet.riding() if not self._fleet.vehicle(v).broken]
        parked= self._fleet.ready_to_ride()
        by_rider= bool(riding) and self._rng.random() < self._report_share
        pool= riding if by_rider else (riding if riding and self._rng.random() < RIDING_FAULT_SHARE else parked) or riding
        if not pool:
            return
        vehicle_id= self._rng.choice(pool)
        via= "telemetry"
        if by_rider:
            severity= self._rng.choice(SEVERITIES)
            if self._backend.report_fault(self._rider_of[vehicle_id], code, severity) == 201:
                via= "rider"
        self._fleet.begin_fault(vehicle_id, code)
        self._log(now, "fault.injected", vehicle=vehicle_id, code=code, via=via)

    def _leave_zone(self, now):
        candidates= [v for v in self._fleet.riding()
                     if self._fleet.vehicle(v).phase == RIDING and not self._fleet.vehicle(v).broken
                     and not self._fleet.vehicle(v).diverted]
        if not candidates:
            return False

        def way_out(vehicle_id):
            vehicle= self._fleet.vehicle(vehicle_id)
            return km_between(vehicle.lat, vehicle.lon, *nearest_outside(vehicle.lat, vehicle.lon))

        vehicle_id= min(candidates, key=way_out)
        self._fleet.divert(vehicle_id)
        self._log(now, "zone.exit", vehicle=vehicle_id)
        return True

    def _old_enough(self, text, now):
        moment= parse(text)
        return moment is not None and now - moment >= self._auto_close

    def _technician_round(self, now):
        closed= set()
        for alert in self._backend.open_alerts():
            if alert.get("status") == "TICKETED" or not self._old_enough(alert.get("readingAt"), now):
                continue
            status, body= self._backend.open_ticket(alert["id"], "MINOR")
            ticket_id= ticket_id_of(body) if status in (200, 201) else None
            if ticket_id is None:
                continue
            self._log(now, "ticket.opened", vehicle=alert.get("vehicleId"), ticket=ticket_id)
            if self._close(now, ticket_id, (body or {}).get("vehicleCode") or alert.get("vehicleId")):
                closed.add(ticket_id)
        for ticket in self._backend.open_tickets():
            if ticket["id"] in closed or not self._old_enough(ticket.get("openedAt"), now):
                continue
            self._close(now, ticket["id"], ticket.get("vehicleCode"))

    def _close(self, now, ticket_id, vehicle_id):
        self._backend.take_ticket(ticket_id)
        status, _= self._backend.close_ticket(ticket_id)
        if status != 200:
            self._log(now, "ticket.close_refused", vehicle=vehicle_id, ticket=ticket_id, status=status)
            return False
        if vehicle_id in self._fleet.vehicle_ids():
            self._fleet.repair(vehicle_id)
        self._log(now, "ticket.closed", vehicle=vehicle_id, ticket=ticket_id)
        return True
