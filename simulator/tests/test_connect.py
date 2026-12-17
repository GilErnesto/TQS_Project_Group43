import pytest

from main import RETRY_SECONDS, connect_with_retry


class FlakyClient:
    def __init__(self, refusals):
        self.refusals= refusals
        self.calls= []

    def connect(self, host, port):
        self.calls.append((host, port))
        if len(self.calls) <= self.refusals:
            raise ConnectionRefusedError("broker not ready")


def test_connects_at_once_when_the_broker_is_ready():
    client= FlakyClient(refusals=0)
    sleeps= []

    connect_with_retry(client, "mqtt", 1883, sleep=sleeps.append)

    assert client.calls == [("mqtt", 1883)]
    assert sleeps == []


def test_tries_again_until_the_broker_answers():
    client= FlakyClient(refusals=3)
    sleeps= []

    connect_with_retry(client, "mqtt", 1883, sleep=sleeps.append)

    assert len(client.calls) == 4
    assert sleeps == [RETRY_SECONDS] * 3


def test_a_name_that_does_not_resolve_is_also_retried():
    class Unresolved(FlakyClient):
        def connect(self, host, port):
            self.calls.append((host, port))
            if len(self.calls) == 1:
                raise OSError("Name or service not known")

    client= Unresolved(refusals=0)

    connect_with_retry(client, "mqtt", 1883, sleep=lambda _: None)

    assert len(client.calls) == 2


def test_a_wrong_configuration_is_not_retried():
    class Broken(FlakyClient):
        def connect(self, host, port):
            raise ValueError("port must be in range")

    with pytest.raises(ValueError):
        connect_with_retry(Broken(refusals=0), "mqtt", 99999, sleep=lambda _: None)
