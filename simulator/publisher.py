import json

TOPIC_PREFIX= "penedomove/telemetry"


class MqttPublisher:
    def __init__(self, client):
        self._client= client

    def publish(self, reading):
        self._client.publish(
            f"{TOPIC_PREFIX}/{reading['vehicleId']}",
            json.dumps(reading, separators=(",", ":")),
            qos=1,
            retain=False,
        )

    def publish_all(self, readings):
        for reading in readings:
            self.publish(reading)
