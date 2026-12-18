# PenedoMove

![CI](https://github.com/GilErnesto/TQS_Project_Group43/actions/workflows/ci.yml/badge.svg)
![Quality](https://github.com/GilErnesto/TQS_Project_Group43/actions/workflows/quality.yml/badge.svg)

A platform for shared light mobility: e-bikes and e-scooters that organisations, such as councils and hotels, offer to residents and tourists. PenedoMove runs the fleet, and each organisation sets its own rules and prices.

| Role | What they do |
|---|---|
| User | Finds, books and rides vehicles, sees suggested routes, pays after each trip |
| Client manager | Sets the organisation's rules, approves residents, follows usage, service levels and repairs |
| Technician | Sees faults and vehicles to repair, takes and closes maintenance tickets |
| Admin | Manages clients, hubs, vehicles, zones and staff accounts |

Project of Group 43 for TQS (Universidade de Aveiro):

| Name | Student number |
|---|---|
| Gil Ernesto | 125031 |
| Artur Yavorskyy | 125275 |
| Enrique Ornelas | 124762 |
| João Pereira | 125683 |

## How it fits together

```mermaid
flowchart LR
    simulator[Fleet simulator<br/>Python] -- telemetry --> mqtt[Mosquitto<br/>MQTT]
    simulator -- trips, faults and tickets --> backend
    mqtt --> backend[Backend<br/>Spring Boot, Java 21]
    frontend[Frontend<br/>React, TypeScript] -- REST --> backend
    backend --> db[(PostgreSQL<br/>PostGIS)]
    prometheus[Prometheus<br/>optional] -- metrics --> backend
```

| Folder | What it holds |
|---|---|
| `backend/` | REST API, business rules and database migrations |
| `frontend/` | Web application, for phone and desktop ([frontend/README.md](frontend/README.md)) |
| `simulator/` | Vehicles that report position, battery and faults, and a demo mode that rides, breaks and repairs them through the API ([simulator/README.md](simulator/README.md)) |
| `contracts/` | Format of the telemetry messages |
| `k6/` | Load tests for the performance goals ([k6/README.md](k6/README.md)) |
| `infra/` | Broker, Prometheus, Grafana and VM configuration |
| `Docs/` | Product specification and quality manual |

Payments go to a simulated provider: no real money is charged. The backend keeps every telemetry reading for 30 days and then deletes it. How we work (branches, pull requests, code style, definition of done) is in [CONTRIBUTING.md](CONTRIBUTING.md).

## Run locally

You need Docker. Copy `.env.example` to `.env`, fill in the five variables below and leave the others empty:

| Variable | What it is |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Database name and credentials, any you like |
| `PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD` | The first admin account. Without them there is no admin |

The other variables are optional: `PENEDOMOVE_MAIL_LINK_BASE_URL` (the address in the set-password links, default `http://localhost:5173`), and `PENEDOMOVE_METRICS_PASSWORD` and `GRAFANA_ADMIN_PASSWORD` for the monitoring below.

Then start everything:

```
docker compose up -d --build
```

| What | Where |
|---|---|
| Application | http://localhost:5173 |
| API documentation (Swagger) | http://localhost:8080/swagger-ui.html |
| OpenAPI document | http://localhost:8080/v3/api-docs |

Log in with the admin account of your `.env`, or register a new user. The database starts with demo clients, hubs, vehicles and routes, and with one demo account for the user, client manager and technician roles. The login page has an "Entrar como" switch that fills in each of them.

The accounts that an admin creates for staff start without a password. There is no real mail server: the admin reads the set-password link in the Accounts screen, which lists the emails the platform "sent" (`GET /api/admin/sent-emails`).

To stop it, run `docker compose down`. Add `-v` to delete the data too.

All containers run as an unprivileged user. Inside the frontend container the web server listens on port 8080, which is why the mapped ports differ from the usual 80.

### Without Docker for the code

Start the database and the broker, and then each part on its own. You need Java 21 and Node.js:

```
docker compose up -d db mqtt

cd backend
SPRING_DATASOURCE_USERNAME=<user> SPRING_DATASOURCE_PASSWORD=<password> \
PENEDOMOVE_ADMIN_EMAIL=<email> PENEDOMOVE_ADMIN_PASSWORD=<password> ./mvnw spring-boot:run

cd frontend
npm ci
npm run dev
```

The backend looks for a database called `penedomove` on port 5433. If `POSTGRES_DB` has another name, also set `SPRING_DATASOURCE_URL`.

### Monitoring (optional)

Prometheus and Grafana are in the `observability` profile of the compose file and never start by default. Set `PENEDOMOVE_METRICS_PASSWORD` and `GRAFANA_ADMIN_PASSWORD` in `.env`, then:

```
docker compose --profile observability up -d --build
```

| What | Where |
|---|---|
| Grafana, dashboard "PenedoMove backend" | http://localhost:3000 (user `admin`) |
| Prometheus | http://localhost:9090 |
| Metrics of the backend | http://localhost:8080/actuator/prometheus (user `metrics`, HTTP Basic) |

The metrics endpoint refuses every request while `PENEDOMOVE_METRICS_PASSWORD` is empty, and `/actuator/health` stays public. Prometheus and Grafana only listen on `127.0.0.1` and are not part of the production stack. The dashboard shows telemetry readings per second, p95 latency by endpoint, requests by status, JVM memory, database connections and CPU.

## Run the tests

| What | Where | Command |
|---|---|---|
| Unit tests | `backend/` | `./mvnw test` |
| Unit, integration and acceptance (Cucumber) tests, with 80% coverage | `backend/` | `./mvnw verify` (needs Docker) |
| Frontend tests and lint | `frontend/` | `npm test` and `npm run lint` |
| End-to-end tests (Playwright) | `frontend/` | `npx playwright install chromium`, then `npm run e2e` |
| Simulator tests | `simulator/` | `pip install -r requirements-dev.txt`, then `pytest` |
| Performance goals (k6) | `k6/` | see [k6/README.md](k6/README.md) |

On 2026-12-17 the backend had 1066 unit tests and 874 integration and acceptance tests, and the 42 Gherkin features in `backend/src/test/resources/features` run as 301 scenarios (the outlines expanded). The frontend has 21 Vitest files with 232 tests and 44 Playwright tests (4 specs, phone and desktop, 8 of them accessibility scans with axe), and the simulator has 137 tests. If a local `docker compose` stack is running, its broker moves the demo vehicles under the tests: stop it, or add `-Dpenedomove.mqtt.broker-url=tcp://127.0.0.1:1` to `./mvnw verify`.

## Continuous integration

Two workflows run on every pull request and every push to `main` and `dev`.

| Workflow | Job | What it checks |
|---|---|---|
| `ci.yml` | `simulator` | Simulator tests |
| | `build` | `./mvnw verify` with the 80% coverage gate |
| | `sonar` | SonarCloud analysis and quality gate (pull requests from this repository and pushes to `main`) |
| | `xray` | Sends the results to Xray (push to `dev`) |
| | `images`, `deploy` | Build, push and deploy (push to `main`) |
| `quality.yml` | `frontend` | Lint, Vitest and the type check with the build |
| | `e2e` | Playwright tests, with the report as an artifact |
| | `trivy` | Vulnerabilities in the dependencies, secrets and Dockerfile mistakes (HIGH and CRITICAL with a fix fail the job) |
| | `performance` | Not on pull requests. Builds the images, scans them with Trivy, starts the stack and runs the four performance goals, with the k6 summaries as an artifact |

The `sonar` job analyses the backend on SonarCloud (organization `gilernesto`, project `GilErnesto_TQS_Project_Group43`) and fails when the quality gate fails: on new code the gate asks for rating A in reliability, security and maintainability, and checks coverage, duplication and that security hotspots are reviewed. It reads `SONAR_TOKEN` from the repository secrets, and `SONAR_ORGANIZATION` and `SONAR_PROJECT_KEY` from the repository variables or secrets. The free plan only analyses `main` and pull requests, so a push to `dev` does not run it. The branch ruleset `Main Protection` asks for a pull request with one approval and for the required checks.

The Trivy and k6 tools run from container images pinned by digest in `quality.yml`.

## Tests in Xray

On every push to `dev`, the `xray` job sends the test results to Xray, in the Jira project `SCRUM`:

- The JUnit results of the unit and integration tests are imported into a new Test Execution.
- The Gherkin features in `backend/src/test/resources/features` are imported as Cucumber Tests, and their results into another Test Execution. The first line of each `.feature` file is the tag of its story (for example `@SCRUM-41`), which links its scenarios to that story in Test Coverage.

The Xray API key is in the repository secrets `XRAY_CLIENT_ID` and `XRAY_CLIENT_SECRET`. Each import also creates Test and Test Execution issues in `SCRUM`, which is why most issue keys are Tests: filter the board or searches with `issuetype not in (Test, "Test Execution")`.

## Infrastructure

The team VM is `deti-tqs-20.ua.pt` (UA network or UA VPN, UA credentials). It runs the self-hosted GitHub runner used by the `deploy` job and the production stack. The runner setup is described in [infra/vm/README.md](infra/vm/README.md).

## Continuous delivery

A push to `main` (the release pull request from `dev`) deploys to the team VM. The pipeline is in `.github/workflows/ci.yml`:

1. `build` and `simulator` must pass.
2. `images` builds the backend, frontend and simulator images on GitHub and pushes them to GHCR, tagged with the commit SHA and `latest`.
3. `deploy` runs on the VM runner. It pulls the images, starts the stack with `docker-compose.yml` plus `docker-compose.prod.yml`, and smoke-tests the backend health and the frontend.

From the UA network or the VPN:

| What | Where |
|---|---|
| Frontend | https://deti-tqs-20.ua.pt |
| Backend health | https://deti-tqs-20.ua.pt/actuator/health |
| API documentation (Swagger) | https://deti-tqs-20.ua.pt/swagger-ui.html |

The site is served over HTTPS and port 80 redirects to it. Only SSH is open from outside the VM, so no public certificate can be issued: the service `tls-init` creates a self-signed one on the first start, and browsers show a warning until it is accepted. The backend is published only on the VM itself (`127.0.0.1:8080`). The database and the broker are internal. The production stack uses about 540 MiB of RAM (the backend about 370 MiB of a 512 MiB limit) and its logs are capped. On start the backend applies the Flyway migrations in `backend/src/main/resources/db/migration`: the schema and the demo data (clients, hubs, routes, accounts and the 50 vehicles the simulator reports for). The demo accounts stay in production so that the site can be tried without registering.

**One-time VM setup**, after the runner is installed (see `infra/vm/README.md`). It adds the runner user to the `docker` group, creates `/srv/penedomove` and a new `.env` with generated passwords, including the first admin account (`PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD`). The development `.env` is not copied. Run it before the first deploy: the admin is only created when its email does not exist yet, and its password is never changed afterwards. The `deploy` job refuses to run while the admin password is missing:

```
ssh <ua-user>@deti-tqs-20.ua.pt 'sudo bash -s' < infra/vm/deploy-setup.sh
```

**Roll back:** open the workflow run of the commit you want to restore, in the Actions tab, and choose Re-run all jobs.

**Check the stack on the VM:**

```
sudo docker compose -p penedomove ps
```
