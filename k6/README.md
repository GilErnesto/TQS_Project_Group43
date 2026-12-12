# k6 load tests (T5)

Two scripts check the performance SLOs of the Product Specification (section 4.2). Each fails the run (exit code 99) when its threshold is crossed.

| Script | SLO | What it does | Threshold |
|---|---|---|---|
| `search.js` | SLO4 | 50 users search available vehicles by hub and type, one request per second each | p95 of `search` below 300 ms, errors below 1% |
| `booking.js` | SLO1 | 50 users list the free vehicles, book one starting in 2 hours, then cancel it (free) | p95 of `book` below 500 ms, errors below 1% |

A booking refused because another user took the vehicle first (409) is the expected answer to a race, so it is counted in `bookings_refused_taken` and not as an error. Any other status counts as a failure.

Not covered here: SLO2 (telemetry lag) and SLO3 (zone exit alert), because k6 has no MQTT client without an extension. SLO3 is measured with a simulator scenario.

## Run

Start the stack with the simulator, so vehicles are available (`docker compose up -d db mqtt backend simulator`), then:

```
docker run --rm --network host -v "$PWD/k6:/scripts:ro" grafana/k6 run /scripts/search.js
docker run --rm --network host -v "$PWD/k6:/scripts:ro" grafana/k6 run /scripts/booking.js
```

| Variable | Default | Meaning |
|---|---|---|
| `BASE_URL` | `http://localhost:8080` | backend address |
| `USERS` | `50` | concurrent users |
| `DURATION` | `1m` | length of the load phase |
| `SEARCH_P95_MS` | `300` | p95 limit of `search.js` |
| `BOOKING_P95_MS` | `500` | p95 limit of `booking.js` |

Each run registers `USERS` accounts (`k6-<run>-<n>@load.test`; with a card for `booking.js`) and leaves them behind. Run it on a disposable database, not on production. Bookings are cancelled free of charge, so nobody is billed.

## Last result

2026-12-12, local Docker stack with the simulator, 50 users for 1 minute:

| Script | p95 | Errors | Requests |
|---|---|---|---|
| `search.js` | 19 ms | 0% | 3000 searches |
| `booking.js` | 30 ms | 0% | 2575 bookings, 325 refused (vehicle taken) |
