import os
import time
from datetime import datetime, timezone

from config import Config
from fleet import Fleet
from publisher import MqttPublisher


def run(fleet, publisher, interval_seconds, sleep=time.sleep, now=lambda: datetime.now(timezone.utc), max_ticks=None):
    ticks= 0
    while max_ticks is None or ticks < max_ticks:
        publisher.publish_all(fleet.tick(now()))
        sleep(interval_seconds)
        ticks += 1


def main():
    import paho.mqtt.client as mqtt

    config= Config.from_env(os.environ)
    client= mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.connect(config.mqtt_host, config.mqtt_port)
    client.loop_start()
    fleet= Fleet(count=config.vehicle_count, seed=config.seed, scenario=config.scenario, fault_rate=config.fault_rate)
    run(fleet, MqttPublisher(client), config.interval_seconds)


if __name__ == "__main__":
    main()
