import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from http.cookiejar import CookieJar

from publisher import MqttPublisher
from slo import INSIDE_ZONE, OUTSIDE_ZONE, alert_latency, percentile, reading, within_limit

HUB= "HUB-01"
ALERT_WAIT_SECONDS= 15
POLL_SECONDS= 0.05


class Api:
    def __init__(self, base_url):
        self._base= base_url
        self._jar= CookieJar()
        self._opener= urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self._jar))
        self.call("GET", "/api/clients")

    def call(self, method, path, body=None):
        headers= {"Content-Type": "application/json"}
        token= next((cookie.value for cookie in self._jar if cookie.name == "XSRF-TOKEN"), None)
        if token:
            headers["X-XSRF-TOKEN"]= token
        data= None if body is None else json.dumps(body).encode()
        request= urllib.request.Request(self._base + path, data=data, method=method, headers=headers)
        try:
            with self._opener.open(request) as response:
                return response.status, _json(response.read())
        except urllib.error.HTTPError as error:
            return error.code, _json(error.read())


def _json(raw):
    try:
        return json.loads(raw) if raw else None
    except ValueError:
        return None


def require(answer, wanted, what):
    status, body= answer
    if status not in wanted:
        raise SystemExit(f"{what} answered {status}: {body}")
    return body


def open_alert(admin, vehicle):
    alerts= require(admin.call("GET", "/api/admin/zone-alerts?status=OPEN"), (200,), "listing the alerts")
    return next((alert for alert in alerts if alert["vehicleCode"] == vehicle), None)


def wait_for(probe, seconds):
    deadline= time.monotonic() + seconds
    while time.monotonic() < deadline:
        found= probe()
        if found:
            return found
        time.sleep(POLL_SECONDS)
    return None


def prepare_rider(api_url):
    run= format(int(time.time()), "x")
    email, password= f"slo3-{run}@load.test", f"slo3-{run}-pass"
    rider= Api(api_url)
    require(rider.call("POST", "/api/accounts", {
        "name": "Medicao SLO3", "email": email, "password": password, "acceptedTerms": True}), (201,), "registration")
    require(rider.call("POST", "/api/auth/login", {"email": email, "password": password}), (200,), "rider login")
    require(rider.call("PUT", "/api/user/payment-method", {
        "type": "CARD", "cardNumber": "4242424242424242", "expiryMonth": "12", "expiryYear": "2035", "cvc": "123"}),
        (200, 201), "saving the card")
    return rider


def prepare_admin(api_url, email, password):
    admin= Api(api_url)
    require(admin.call("POST", "/api/auth/login", {"email": email, "password": password}), (200,), "admin login")
    return admin


def send(publisher, vehicle, position, hub_id=None):
    publisher.publish(reading(vehicle, datetime.now(timezone.utc), position, hub_id))


def is_available(admin, vehicle):
    fleet= require(admin.call("GET", "/api/admin/vehicles"), (200,), "listing the fleet")
    return any(row["code"] == vehicle and row["state"] == "AVAILABLE" for row in fleet)


def measure(publisher, admin, vehicle):
    send(publisher, vehicle, INSIDE_ZONE)
    send(publisher, vehicle, OUTSIDE_ZONE)
    alert= wait_for(lambda: open_alert(admin, vehicle), ALERT_WAIT_SECONDS)
    if alert is None:
        return float("inf")
    send(publisher, vehicle, INSIDE_ZONE)
    if not wait_for(lambda: open_alert(admin, vehicle) is None, ALERT_WAIT_SECONDS):
        raise SystemExit("the alert did not close after the vehicle came back")
    return alert_latency(alert)


def run(api_url, publisher, admin_email, admin_password, vehicle, samples, limit_seconds):
    admin= prepare_admin(api_url, admin_email, admin_password)
    rider= prepare_rider(api_url)
    send(publisher, vehicle, INSIDE_ZONE, HUB)
    if not wait_for(lambda: is_available(admin, vehicle), ALERT_WAIT_SECONDS):
        raise SystemExit(f"{vehicle} did not become available; run on a fresh stack without the simulator on it")
    require(rider.call("POST", "/api/user/trips", {"hubCode": HUB, "vehicleCode": vehicle}), (201,), "starting the trip")
    latencies= [measure(publisher, admin, vehicle) for _ in range(samples)]
    send(publisher, vehicle, INSIDE_ZONE, HUB)
    rider.call("POST", "/api/user/trips/current/end", {"hubCode": HUB})
    ok, p95= within_limit(latencies, limit_seconds)
    print(f"zone exit alerts: {samples} samples, p50 {percentile(latencies, 50) * 1000:.0f} ms, "
          f"p95 {p95 * 1000:.0f} ms, max {max(latencies) * 1000:.0f} ms, limit {limit_seconds * 1000:.0f} ms")
    return 0 if ok else 1


def main():
    import paho.mqtt.client as mqtt
    env= os.environ
    for name in ("ADMIN_EMAIL", "ADMIN_PASSWORD"):
        if not env.get(name):
            raise SystemExit(f"{name} is required")
    client= mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.connect(env.get("MQTT_HOST", "localhost"), int(env.get("MQTT_PORT", "1883")))
    client.loop_start()
    code= run(
        env.get("API_URL", "http://localhost:8080"), MqttPublisher(client), env["ADMIN_EMAIL"], env["ADMIN_PASSWORD"],
        env.get("VEHICLE", "EB-050"), int(env.get("SAMPLES", "20")), float(env.get("LIMIT_SECONDS", "10")))
    client.loop_stop()
    sys.exit(code)


if __name__ == "__main__":
    main()
