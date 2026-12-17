# Fleet simulator

Python program that plays the vehicles of PenedoMove. Every few seconds each vehicle publishes its position, battery level and faults to the MQTT broker, and the backend updates the vehicle state from them. The simulation cores (`fleet.py` and `demo_fleet.py`) do no I/O, so they are tested without a broker.

## Run

With the rest of the stack:

```
docker compose up -d --build
```

The compose file starts it with 50 vehicles in the `demo` scenario (see below). For the old behaviour, telemetry only and no API calls:

```
SCENARIO=normal docker compose up -d simulator
```

On its own, with a broker on `localhost:1883`:

```
pip install -r requirements.txt
python main.py
```

The container runs as an unprivileged user.

If the broker is not ready yet, the simulator retries the connection every 5 seconds until it answers. A wrong configuration, such as an invalid port, still stops it at once.

## Settings

All by environment variable.

| Variable | Default | Meaning |
|---|---|---|
| `MQTT_HOST`, `MQTT_PORT` | `localhost`, `1883` | The broker |
| `VEHICLE_COUNT` | `10` (compose: `50`) | Number of vehicles, `EB-001` onwards |
| `INTERVAL_SECONDS` | `5` | Time between two readings of a vehicle |
| `SEED` | `1` | Random seed, the same seed gives the same run |
| `SCENARIO` | `normal` (compose: `demo`) | `demo`, `normal`, `fault` (the first vehicle faults from the third tick and stays broken) or `low-battery` (every vehicle in use from 25%) |
| `FAULT_RATE` | `0.0003` | Chance per vehicle and tick of a random fault, about 10 faults an hour for 50 vehicles |
| `API_URL` | `http://localhost:8080` | The backend REST API, used by the `demo` scenario |
| `SIM_PASSWORD` | `penedomove-demo` | Password of the rider accounts it creates and of the technician demo account |
| `IN_USE_SHARE` | `0.6` | Share of the vehicles out on a trip |
| `FAULT_EVERY_SECONDS` | `300` | One fault every so many seconds |
| `ZONE_EXIT_EVERY_SECONDS` | `120` | One trip leaves the restricted zone every so many seconds |
| `AUTO_CLOSE_SECONDS` | `3600` | Age of an alert or ticket before the technician bot closes it |
| `RIDE_SPEED_KMH` | `25` | Speed on a trip |
| `REPORT_SHARE` | `0.5` | Share of faults the rider reports through the API before the telemetry fault |

## Demo scenario

The `demo` scenario drives the platform the way users would, so the fleet manager sees a living fleet and every action is in the logs. Telemetry still goes over MQTT; everything else goes through the REST API of the backend, and each call is one JSON line in the container log (`actor`, `method`, `path`, `status`, `ms`; no bodies and no passwords).

- Vehicles start parked, ten at each of the five hubs (`HUB-01` to `HUB-05`, in Vila Pouca de Aguiar, the same as the demo data and migration `V17`).
- It creates the accounts `sim-rider-NN@demo.penedomove.pt` (demo password, a sandbox card) and keeps about 60% of the vehicles out on real trips (`POST /api/user/trips`). Trips go in a straight line from hub to hub at a constant speed and end at a hub through the API; a full hub sends the vehicle to the next one. Vehicles on a trip report no hub, so they show as "Em viagem" for the manager and not in the hubs.
- One fault every 5 minutes. Half of the time the rider reports it (`POST /api/user/faults`), the rest only the telemetry says it. A broken vehicle keeps its fault until a ticket is closed.
- One trip every 2 minutes is diverted out of the restricted zone and comes back, so zone alerts open and close.
- A technician bot (`tecnico@demo.penedomove.pt`) takes and closes the tickets, and opens the ticket of an alert, when they are one hour old (`AUTO_CLOSE_SECONDS`). A close refused because the vehicle is still on a trip is tried again a minute later.
- Every 10 seconds it logs the effective rate of readings per second.
- It waits for the backend to answer before it starts and needs the backend healthy (compose does that). It leaves its accounts, trips and charges in the database, so use `SCENARIO=normal` where that is not wanted (the load tests in CI do).

## Other scenarios

In `normal`, `fault` and `low-battery` it only publishes telemetry (`fleet.py`):

- Batteries start between 15% and 100%.
- Vehicles with an even index go out: in use they lose 1% per tick, at 8% or less they return to their hub, charge 2% per tick and go out again at 100%.
- Vehicles with an odd index stay parked at their hub and charge up to 100%.
- A broken vehicle goes to its hub, reports the fault for 3 readings, stays parked for 120 ticks and then rejoins.

## Message format

Topic `penedomove/telemetry/{vehicleId}`, QoS 1, no retain. The payload follows `contracts/telemetry.schema.json`, the contract shared by the backend and the simulator (both test against it):

```json
{
  "vehicleId": "EB-001",
  "timestamp": "2026-12-16T10:00:00Z",
  "batteryPercent": 87,
  "position": {"lat": 41.5006, "lon": -7.6447},
  "hubId": "HUB-01",
  "locked": true,
  "fault": null
}
```

`hubId` is `null` while the vehicle is out, and `fault` is `{"code": "BRAKE"}` (`MOTOR`, `BRAKE`, `BATTERY` or `GPS`) when it reports one.

## Tests

```
pip install -r requirements-dev.txt
pytest
```

The tests include one that checks every message against the JSON schema in `contracts/`.

## Zone exit check

`zone_exit_check.py` is not part of the image. It plays the simulator itself to measure how long the backend takes to raise an alert when a vehicle on a trip leaves its zone (the 10 second goal). It needs the stack running without the simulator and the admin credentials; see [../k6/README.md](../k6/README.md). Its pure functions are in `slo.py`. Stop the simulator first, or start it with `SCENARIO=normal`: its vehicles would be moved by the demo trips.
