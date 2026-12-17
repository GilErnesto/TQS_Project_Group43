from datetime import datetime, timedelta, timezone

from demo_fleet import DemoFleet
from director import Director

START= datetime(2026, 12, 16, 12, 0, 0, tzinfo=timezone.utc)
FULL= "The hub has no free space. End the trip at another hub."


def iso(moment):
    return moment.strftime("%Y-%m-%dT%H:%M:%SZ")


class FakeBackend:
    def __init__(self):
        self.started= []
        self.ended= []
        self.reported= []
        self.paid= []
        self.opened= []
        self.taken= []
        self.closed= []
        self.start_answers= {}
        self.end_answers= []
        self.close_answers= []
        self.alerts= []
        self.tickets= []
        self.open_status= 201

    def start_trip(self, rider, hub, vehicle):
        self.started.append((rider, hub, vehicle))
        return self.start_answers.get(vehicle, (201, None))

    def end_trip(self, rider, hub):
        self.ended.append((rider, hub))
        return self.end_answers.pop(0) if self.end_answers else (200, None)

    def report_fault(self, rider, code, severity):
        self.reported.append((rider, code, severity))
        return 201

    def pay_open_charges(self, rider):
        self.paid.append(rider)
        return 1

    def open_alerts(self):
        return list(self.alerts)

    def open_tickets(self):
        return list(self.tickets)

    def open_ticket(self, alert_id, severity):
        self.opened.append((alert_id, severity))
        return self.open_status, {"id": alert_id, "ticketId": f"t-{alert_id}"}

    def take_ticket(self, ticket_id):
        self.taken.append(ticket_id)
        return 200

    def close_ticket(self, ticket_id):
        self.closed.append(ticket_id)
        answer= self.close_answers.pop(0) if self.close_answers else (200, {"id": ticket_id})
        if answer[0] == 200:
            self.alerts= [a for a in self.alerts if f"t-{a['id']}" != ticket_id]
            self.tickets= [t for t in self.tickets if t["id"] != ticket_id]
        return answer


def build(count=10, speed=30.0, riders=10, **options):
    fleet= DemoFleet(count=count, seed=1, speed_kmh=speed, interval_seconds=5.0)
    backend= FakeBackend()
    events= []
    director= Director(fleet, backend, [f"sim-rider-{n:02d}" for n in range(1, riders + 1)], seed=3,
                       log=events.append, **options)
    return director, fleet, backend, events


def run(director, ticks, first=0):
    for index in range(first, first + ticks):
        director.tick(START + timedelta(seconds=5 * index))


def named(events, event):
    return [e for e in events if e["event"] == event]


def test_it_starts_trips_until_the_target_share_is_riding():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)

    run(director, 3)

    assert len(fleet.riding()) == 6
    assert len(backend.started) == 6
    assert len({rider for rider, _, _ in backend.started}) == 6
    for rider, hub, vehicle in backend.started:
        assert fleet.vehicle(vehicle).hub_id == hub


def test_it_starts_at_most_three_trips_per_tick():
    director, fleet, _, _= build(count=50, riders=40, fault_every=0, zone_exit_every=0)

    run(director, 1)

    assert len(fleet.riding()) == 3


def test_the_share_is_kept_as_trips_end_and_riders_are_reused():
    director, fleet, backend, _= build(speed=300.0, fault_every=0, zone_exit_every=0)

    run(director, 120)

    assert len(fleet.riding()) == 6
    assert len(backend.ended) > 6
    assert len(backend.started) > 12


def test_a_vehicle_that_arrives_is_parked_at_its_destination_when_the_trip_ends():
    director, fleet, backend, _= build(speed=300.0, fault_every=0, zone_exit_every=0, in_use_share=0.1)

    run(director, 40)

    assert backend.ended
    rider, hub= backend.ended[0]
    parked= [fleet.vehicle(v) for v in fleet.vehicle_ids() if fleet.vehicle(v).hub_id == hub]
    assert parked


def test_a_full_hub_sends_the_vehicle_to_another_hub():
    director, fleet, backend, events= build(speed=300.0, fault_every=0, zone_exit_every=0, in_use_share=0.1)
    backend.end_answers.append((409, FULL))

    run(director, 60)

    first_hub= backend.ended[0][1]
    second_hub= backend.ended[1][1]
    assert first_hub != second_hub
    assert named(events, "trip.redirected")


def test_a_refused_start_blocks_the_vehicle_for_a_minute():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0, in_use_share=1.0)
    backend.start_answers["EB-002"]= (409, "The vehicle is not available. Someone else may have just booked it.")

    run(director, 12)
    early= [s for s in backend.started if s[2] == "EB-002"]
    run(director, 20, first=12)
    later= [s for s in backend.started if s[2] == "EB-002"]

    assert len(early) == 1
    assert len(later) > 1


def test_a_debt_is_paid_before_the_rider_tries_again():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0, in_use_share=0.1)
    for vehicle_id in fleet.vehicle_ids():
        backend.start_answers[vehicle_id]= (409, "You have a charge to pay. Pay it before booking or starting a trip.")

    run(director, 4)

    assert backend.paid


def test_a_fault_is_injected_every_five_minutes():
    director, fleet, backend, events= build(zone_exit_every=0)

    run(director, 59)
    assert named(events, "fault.injected") == []
    run(director, 3, first=59)
    assert len(named(events, "fault.injected")) == 1
    run(director, 60, first=62)
    assert len(named(events, "fault.injected")) == 2
    assert sum(1 for v in fleet.vehicle_ids() if fleet.vehicle(v).broken) == 2


def test_the_rider_reports_the_fault_when_the_share_says_so():
    director, fleet, backend, events= build(zone_exit_every=0, report_share=1.0)

    run(director, 62)

    injected= named(events, "fault.injected")[0]
    assert injected["via"] == "rider"
    assert backend.reported
    assert backend.reported[0][1] == injected["code"]
    assert backend.reported[0][2] in ("BLOCKING", "MINOR")


def test_without_the_rider_the_fault_only_goes_by_telemetry():
    director, fleet, backend, events= build(zone_exit_every=0, report_share=0.0)

    run(director, 62)

    assert named(events, "fault.injected")[0]["via"] == "telemetry"
    assert backend.reported == []


def test_a_trip_leaves_the_zone_every_two_minutes():
    director, fleet, _, events= build(fault_every=0)

    run(director, 24)
    assert named(events, "zone.exit") == []
    run(director, 2, first=24)
    assert len(named(events, "zone.exit")) == 1
    run(director, 24, first=26)
    assert len(named(events, "zone.exit")) == 2


def test_the_technician_closes_an_alert_that_is_over_an_hour_old():
    director, fleet, backend, events= build(fault_every=0, zone_exit_every=0)
    fleet.begin_fault("EB-002", "BRAKE")
    backend.alerts.append({"id": "a1", "vehicleId": "EB-002", "readingAt": iso(START - timedelta(hours=2))})

    run(director, 14)

    assert backend.opened == [("a1", "MINOR")]
    assert backend.taken == ["t-a1"]
    assert backend.closed == ["t-a1"]
    assert fleet.vehicle("EB-002").broken is False
    assert named(events, "ticket.closed")


def test_a_recent_alert_is_left_alone():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)
    fleet.begin_fault("EB-002", "BRAKE")
    backend.alerts.append({"id": "a1", "vehicleId": "EB-002", "readingAt": iso(START - timedelta(minutes=30))})

    run(director, 30)

    assert backend.opened == [] and backend.closed == []
    assert fleet.vehicle("EB-002").broken is True


def test_an_open_ticket_that_is_over_an_hour_old_is_taken_and_closed():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)
    fleet.begin_fault("EB-004", "GPS")
    backend.tickets.append({"id": "t7", "vehicleCode": "EB-004", "openedAt": iso(START - timedelta(minutes=61))})

    run(director, 14)

    assert backend.taken == ["t7"] and backend.closed == ["t7"]
    assert fleet.vehicle("EB-004").broken is False


def test_a_refused_close_is_tried_again_on_the_next_round():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)
    fleet.begin_fault("EB-004", "GPS")
    backend.tickets.append({"id": "t7", "vehicleCode": "EB-004", "openedAt": iso(START - timedelta(hours=3))})
    backend.close_answers.append((409, {"message": "The vehicle is still in a trip. Close the ticket after the trip ends."}))

    run(director, 8)
    assert fleet.vehicle("EB-004").broken is True
    run(director, 20, first=8)

    assert len(backend.closed) == 2
    assert fleet.vehicle("EB-004").broken is False


def test_the_technician_only_looks_once_a_minute():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)
    backend.tickets.append({"id": "t7", "vehicleCode": "EB-004", "openedAt": iso(START - timedelta(hours=3))})
    backend.close_answers.extend([(409, {}), (409, {}), (409, {})])

    run(director, 24)

    assert len(backend.closed) == 2


def test_every_decision_is_logged_with_its_vehicle():
    director, fleet, backend, events= build(zone_exit_every=0)

    run(director, 62)

    assert named(events, "trip.started")
    assert all("vehicle" in e for e in named(events, "trip.started"))
    assert all(e["actor"] == "director" for e in events)


def test_each_zone_exit_takes_a_different_vehicle():
    director, fleet, _, events= build(fault_every=0)

    run(director, 75)

    vehicles= [e["vehicle"] for e in named(events, "zone.exit")]
    assert len(vehicles) == 3
    assert len(set(vehicles)) == 3


def test_an_alert_ticket_answered_with_200_is_also_closed():
    director, fleet, backend, _= build(fault_every=0, zone_exit_every=0)
    backend.open_status= 200
    fleet.begin_fault("EB-002", "BRAKE")
    backend.alerts.append({"id": "a1", "vehicleId": "EB-002", "readingAt": iso(START - timedelta(hours=2))})

    run(director, 3)

    assert backend.closed == ["t-a1"]
