import json

import pytest

from api import Api
from stub_server import TOKEN, StubServer


@pytest.fixture
def server():
    stub= StubServer()
    yield stub
    stub.close()


def test_writes_carry_the_csrf_token_of_the_cookie(server):
    api= Api(server.url, "rider:1", log=lambda entry: None)

    status, _= api.call("POST", "/api/auth/login", {"email": "a@b.pt"})

    assert status == 200
    assert [r["token"] for r in server.requests if r["method"] == "POST"] == [TOKEN]


def test_the_token_is_fetched_once_and_reused(server):
    api= Api(server.url, "rider:1", log=lambda entry: None)

    api.call("POST", "/api/auth/login", {})
    api.call("POST", "/api/auth/logout", {})

    assert [r["path"] for r in server.requests].count("/api/clients") == 1


def test_answers_are_decoded_and_empty_bodies_are_none(server):
    server.answer("GET", "/api/things", 200, [{"id": 1}])
    server.answer("GET", "/api/nothing", 204)
    api= Api(server.url, "rider:1", log=lambda entry: None)

    assert api.call("GET", "/api/things") == (200, [{"id": 1}])
    assert api.call("GET", "/api/nothing") == (204, None)


def test_a_refusal_keeps_its_status_and_message(server):
    server.answer("POST", "/api/user/trips", 409, {"message": "The hub has no free space."})
    api= Api(server.url, "rider:1", log=lambda entry: None)

    assert api.call("POST", "/api/user/trips", {"hubCode": "HUB-01"}) == (409, {"message": "The hub has no free space."})


def test_every_call_is_logged_without_bodies_or_secrets(server):
    lines= []
    api= Api(server.url, "rider:7", log=lines.append)

    api.call("POST", "/api/auth/login", {"email": "a@b.pt", "password": "secret-pass"})

    entry= lines[-1]
    assert entry["actor"] == "rider:7"
    assert (entry["method"], entry["path"], entry["status"]) == ("POST", "/api/auth/login", 200)
    assert isinstance(entry["ms"], int)
    assert "secret-pass" not in json.dumps(lines)


def test_a_server_that_is_down_answers_status_zero_and_is_logged():
    lines= []
    api= Api("http://127.0.0.1:1", "rider:1", log=lines.append)

    assert api.call("GET", "/api/clients") == (0, None)
    assert lines[-1]["status"] == 0
    assert lines[-1]["error"]
