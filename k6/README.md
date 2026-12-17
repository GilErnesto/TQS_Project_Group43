# Performance checks (T5)

Four scripts check the performance SLOs of the Product Specification (section 4.2). Each fails the run (non-zero exit code) when its threshold is crossed.

| Script | SLO | What it does | Threshold |
|---|---|---|---|
| `k6/search.js` | SLO4 | 50 users search available vehicles by hub and type, one request per second each | p95 of `search` below 300 ms, errors below 1% |
| `k6/booking.js` | SLO1 | 50 users list the free vehicles, book one starting in 2 hours, then cancel it (free) | p95 of `book` below 500 ms, errors below 1% |
| `k6/telemetry-lag.js` | SLO2 | watches the fleet while the simulator reports 50 vehicles every 5 s, and measures the time from each reading to the backend showing it | p95 of `telemetry_lag_ms` below 5 s, at least 8 readings per second seen |
| `simulator/zone_exit_check.py` | SLO3 | puts a vehicle on a trip, moves it out of the demo zone and back 20 times over MQTT, and measures the time from each exit reading to the alert | p95 below 10 s |

A booking refused because another user took the vehicle first (409) is the expected answer to a race, so it is counted in `bookings_refused_taken` and not as an error. Any other status counts as a failure.

## Run

Start the stack (`docker compose up -d db mqtt backend`). The admin account is the one in `.env` (`PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD`). Use a disposable database: every run leaves accounts behind.

SLO4 and SLO1 need the simulator running, so vehicles are available. Start it as telemetry only, so its trips do not compete with the load (`SCENARIO=normal docker compose up -d simulator`):

```
docker run --rm --network host -v "$PWD/k6:/scripts:ro" grafana/k6 run /scripts/search.js
docker run --rm --network host -v "$PWD/k6:/scripts:ro" grafana/k6 run /scripts/booking.js
```

SLO2 needs the simulator at 50 vehicles in the `normal` scenario (the compose file starts the `demo` scenario unless `SCENARIO` is set):

```
SCENARIO=normal VEHICLE_COUNT=50 docker compose up -d --no-deps simulator
docker run --rm --network host -v "$PWD/k6:/scripts:ro" -e DURATION=60s -e ADMIN_EMAIL=... -e ADMIN_PASSWORD=... grafana/k6 run /scripts/telemetry-lag.js
```

SLO3 plays the simulator itself, so stop the simulator first (it would also publish the test vehicle). From `simulator/`, with `pip install -r requirements.txt`:

```
ADMIN_EMAIL=... ADMIN_PASSWORD=... python zone_exit_check.py
```

| Variable | Default | Meaning |
|---|---|---|
| `BASE_URL` | `http://localhost:8080` | backend address (k6) |
| `USERS` | `50` | concurrent users (`search.js`, `booking.js`) |
| `DURATION` | `1m` | length of the load phase (k6) |
| `SEARCH_P95_MS` | `300` | p95 limit of `search.js` |
| `BOOKING_P95_MS` | `500` | p95 limit of `booking.js` |
| `TELEMETRY_P95_MS` | `5000` | p95 limit of `telemetry-lag.js` |
| `MIN_READINGS_PER_SECOND` | `8` | readings `telemetry-lag.js` must see per second (50 vehicles every 5 s is 10) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | none | admin account (`telemetry-lag.js`, `zone_exit_check.py`) |
| `API_URL`, `MQTT_HOST`, `MQTT_PORT` | `http://localhost:8080`, `localhost`, `1883` | where `zone_exit_check.py` connects |
| `VEHICLE`, `SAMPLES`, `LIMIT_SECONDS` | `EB-050`, `20`, `10` | vehicle, number of exits and p95 limit of `zone_exit_check.py` |

## How it is measured

- `search.js`, `booking.js`: the response time k6 sees, with 50 virtual users. Each registers its own account first. Bookings are cancelled free of charge, so nobody is billed.
- `telemetry-lag.js`: the backend stores the timestamp of the reading as the vehicle's last reading. The script polls the fleet every 100 ms and, when that timestamp changes, takes the current time minus it. The simulator stamps whole seconds and the poll adds up to 100 ms, so the result is an upper bound: the real lag is smaller.
- `zone_exit_check.py`: the alert time is its `raisedAt` minus its `readingAt` (the timestamp of the exit reading, in milliseconds). The script also checks that the alert closes when the vehicle comes back. A missing alert counts as a failure. Run it on a fresh stack. The demo vehicles start `AVAILABLE` but are spread over the five hubs (`EB-050` starts at `HUB-05`), so the script first sends one reading from `HUB-01` and waits until the fleet shows the vehicle `AVAILABLE` at `HUB-01` with a last reading (`ready_for_trip` in `slo.py`), and only then starts the trip.

## In the CI

The `performance` job of `.github/workflows/quality.yml` runs the four checks on every push to `main` and `dev` (not on pull requests), on a fresh stack made only for the job. The order matters:

1. The stack starts without the simulator, and the images built for the job are scanned with Trivy.
2. SLO3 runs first, because it plays the simulator itself.
3. The simulator starts with 50 vehicles in the `normal` scenario and the job waits 30 seconds.
4. SLO2, SLO4 and SLO1 run one after the other.

The k6 summaries are saved as the artifact `k6-summary`. A threshold that is crossed fails the job.

## Last result

2026-12-16, local Docker stack, in the order the CI uses:

| Script | Result | Limit |
|---|---|---|
| `search.js` (50 users, 1 min) | p95 9 ms, 0% errors | 300 ms |
| `booking.js` (50 users, 1 min) | p95 23 ms, 0% errors | 500 ms |
| `telemetry-lag.js` (50 vehicles, 1 min) | p95 0.95 s, 10 readings per second | 5 s |
| `zone_exit_check.py` (20 exits) | p95 23 ms, max 29 ms | 10 s |
