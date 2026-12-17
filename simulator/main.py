import os
import time
from datetime import datetime, timezone

from backend import HttpBackend
from config import Config
from demo_setup import build_director
from fleet import Fleet
from publisher import MqttPublisher

RETRY_SECONDS= 5.0


def connect_with_retry(client, host, port, sleep=time.sleep):
    while True:
        try:
            client.connect(host, port)
            return
        except OSError as error:
            print(f"broker {host}:{port} not reachable ({error}), retrying in {RETRY_SECONDS:g} s", flush=True)
            sleep(RETRY_SECONDS)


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
    connect_with_retry(client, config.mqtt_host, config.mqtt_port)
    client.loop_start()
    if config.scenario == "demo":
        source= build_director(config, HttpBackend(config.api_url, config.sim_password))
    else:
        source= Fleet(count=config.vehicle_count, seed=config.seed, scenario=config.scenario, fault_rate=config.fault_rate)
    run(source, MqttPublisher(client), config.interval_seconds)


if __name__ == "__main__":
    main()
