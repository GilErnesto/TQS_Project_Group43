import json

from publisher import MqttPublisher

READING= {
    "vehicleId": "EB-007",
    "timestamp": "2026-11-22T18:00:00Z",
    "batteryPercent": 42,
    "position": {"lat": 40.64, "lon": -8.65},
    "hubId": None,
    "locked": False,
    "fault": None,
}


class FakeClient:
    def __init__(self):
        self.calls= []

    def publish(self, topic, payload, qos, retain):
        self.calls.append((topic, payload, qos, retain))


def test_publishes_on_the_vehicle_topic_with_qos_one_and_no_retain():
    client= FakeClient()

    MqttPublisher(client).publish(READING)

    topic, _, qos, retain= client.calls[0]
    assert topic == "penedomove/telemetry/EB-007"
    assert qos == 1
    assert retain is False


def test_payload_is_the_reading_as_json():
    client= FakeClient()

    MqttPublisher(client).publish(READING)

    assert json.loads(client.calls[0][1]) == READING


def test_publish_all_sends_one_message_per_reading():
    client= FakeClient()
    other= {**READING, "vehicleId": "EB-008"}

    MqttPublisher(client).publish_all([READING, other])

    assert [call[0] for call in client.calls] == [
        "penedomove/telemetry/EB-007",
        "penedomove/telemetry/EB-008",
    ]
