import json

import pytest

from backend import HttpBackend
from stub_server import StubServer


@pytest.fixture
def server():
    stub= StubServer()
    stub.answer("GET", "/api/user/trips/current", 404, {"message": "You have no trip in progress."})
    yield stub
    stub.close()


def sent(server, method, path):
    return [r["body"] for r in server.requests if r["method"] == method and r["path"] == path]


def make(server, lines=None):
    return HttpBackend(server.url, "demo-pass", log=(lines.append if lines is not None else lambda entry: None))


def test_riders_are_registered_logged_in_and_given_a_card(server):
    riders= make(server).register_riders(2)

    assert riders == ["sim-rider-01", "sim-rider-02"]
    registrations= sent(server, "POST", "/api/accounts")
    assert registrations[0]["email"] == "sim-rider-01@demo.penedomove.pt"
    assert registrations[0]["acceptedTerms"] is True
    assert len(sent(server, "POST", "/api/auth/login")) == 2
    assert all(card["type"] == "CARD" for card in sent(server, "PUT", "/api/user/payment-method"))


def test_an_account_that_already_exists_still_logs_in(server):
    server.answer("POST", "/api/accounts", 409, {"message": "An account with this email already exists."})

    assert make(server).register_riders(1) == ["sim-rider-01"]
    assert len(sent(server, "POST", "/api/auth/login")) == 1


def test_a_rider_that_cannot_log_in_is_left_out(server):
    server.answer("POST", "/api/auth/login", 401)

    assert make(server).register_riders(2) == []


def test_the_password_never_reaches_the_log(server):
    lines= []

    make(server, lines).register_riders(1)

    assert lines
    assert "demo-pass" not in json.dumps(lines)


def test_a_trip_starts_and_ends_with_the_hub_and_vehicle(server):
    backend= make(server)
    backend.register_riders(1)
    server.answer("POST", "/api/user/trips", 201, {"id": "t1"})

    assert backend.start_trip("sim-rider-01", "HUB-01", "EB-001") == (201, None)
    assert sent(server, "POST", "/api/user/trips") == [{"hubCode": "HUB-01", "vehicleCode": "EB-001"}]

    server.answer("POST", "/api/user/trips/current/end", 409, {"message": "The hub has no free space. End the trip at another hub."})
    assert backend.end_trip("sim-rider-01", "HUB-02") == (409, "The hub has no free space. End the trip at another hub.")
    assert sent(server, "POST", "/api/user/trips/current/end") == [{"hubCode": "HUB-02"}]


def test_a_rider_reports_a_fault_during_the_trip(server):
    backend= make(server)
    backend.register_riders(1)
    server.answer("POST", "/api/user/faults", 201, {"id": "tk"})

    assert backend.report_fault("sim-rider-01", "BRAKE", "MINOR") == 201
    assert sent(server, "POST", "/api/user/faults") == [{"faultCode": "BRAKE", "severity": "MINOR"}]


def test_open_charges_are_paid_one_by_one(server):
    backend= make(server)
    backend.register_riders(1)
    server.answer("GET", "/api/user/charges", 200, [{"id": "c1"}, {"id": "c2"}])

    assert backend.pay_open_charges("sim-rider-01") == 2
    assert len(sent(server, "POST", "/api/user/charges/c1/pay")) == 1
    assert len(sent(server, "POST", "/api/user/charges/c2/pay")) == 1


def test_the_technician_lists_opens_takes_and_closes(server):
    backend= make(server)
    assert backend.login_technician() is True
    server.answer("GET", "/api/technician/alerts", 200, [{"id": "a1"}])
    server.answer("GET", "/api/technician/tickets", 200, [{"id": "t1"}])
    server.answer("POST", "/api/technician/alerts/a1/ticket", 201, {"id": "a1", "ticketId": "t9"})
    server.answer("POST", "/api/technician/tickets/t9/close", 200, {"id": "t9"})

    assert backend.open_alerts() == [{"id": "a1"}]
    assert backend.open_tickets() == [{"id": "t1"}]
    assert backend.open_ticket("a1", "MINOR") == (201, {"id": "a1", "ticketId": "t9"})
    assert backend.take_ticket("t9") == 200
    assert backend.close_ticket("t9")[0] == 200
    closing= sent(server, "POST", "/api/technician/tickets/t9/close")[0]
    assert closing["repairNotes"] and closing["damageCause"]
    assert sent(server, "POST", "/api/technician/alerts/a1/ticket") == [{"severity": "MINOR"}]
    assert sent(server, "POST", "/api/auth/login")[0]["email"] == "tecnico@demo.penedomove.pt"


def test_lists_are_empty_when_the_server_does_not_answer(server):
    server.answer("GET", "/api/technician/alerts", 500)
    backend= make(server)

    assert backend.open_alerts() == []


def test_a_trip_left_open_by_an_earlier_run_is_ended_when_the_rider_registers(server):
    server.answer("GET", "/api/user/trips/current", 200, {"id": "t0"})
    server.answer("GET", "/api/user/charges", 200, [{"id": "c1"}])

    make(server).register_riders(1)

    assert sent(server, "POST", "/api/user/trips/current/end") == [{"hubCode": "HUB-01"}]
    assert len(sent(server, "POST", "/api/user/charges/c1/pay")) == 1


def test_a_full_hub_makes_the_cleanup_try_the_next_one(server):
    server.answer("GET", "/api/user/trips/current", 200, {"id": "t0"})
    server.answer("POST", "/api/user/trips/current/end", 409, {"message": "The hub has no free space. End the trip at another hub."})

    make(server).register_riders(1)

    assert [body["hubCode"] for body in sent(server, "POST", "/api/user/trips/current/end")] == [
        "HUB-01", "HUB-02", "HUB-03", "HUB-04", "HUB-05"]


def test_no_cleanup_when_there_is_no_trip_in_progress(server):
    server.answer("GET", "/api/user/trips/current", 404, {"message": "You have no trip in progress."})

    make(server).register_riders(1)

    assert sent(server, "POST", "/api/user/trips/current/end") == []
