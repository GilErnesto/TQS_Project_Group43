# PenedoMove

![CI](https://github.com/GilErnesto/TQS_Project_Group43/actions/workflows/ci.yml/badge.svg)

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
    mqtt --> backend[Backend<br/>Spring Boot, Java 21]
    frontend[Frontend<br/>React, TypeScript] -- REST --> backend
    backend --> db[(PostgreSQL<br/>PostGIS)]
```

| Folder | What it holds |
|---|---|
| `backend/` | REST API, business rules and database migrations |
| `frontend/` | Web application, for phone and desktop |
| `simulator/` | Vehicles that report position, battery and faults |
| `contracts/` | Format of the telemetry messages |
| `infra/` | Broker and VM configuration |
| `Docs/` | Product specification and quality manual |

Payments go to a simulated provider: no real money is charged. How we work (branches, pull requests, code style, definition of done) is in [CONTRIBUTING.md](CONTRIBUTING.md).

## Run locally

You need Docker. Copy `.env.example` to `.env`, fill in the five variables below and leave the others empty:

| Variable | What it is |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Database name and credentials, any you like |
| `PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD` | The first admin account. Without them there is no admin |

Then start everything:

```
docker compose up -d --build
```

| What | Where |
|---|---|
| Application | http://localhost:5173 |
| API documentation (Swagger) | http://localhost:8080/swagger-ui.html |
| OpenAPI document | http://localhost:8080/v3/api-docs |

Log in with the admin account of your `.env`, or register a new user. The database starts with demo clients, hubs, vehicles and routes, and with one demo account of each other role (ask the team for the password).

To stop it, run `docker compose down`. Add `-v` to delete the data too.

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

## Run the tests

| What | Where | Command |
|---|---|---|
| Unit tests | `backend/` | `./mvnw test` |
| Unit, integration and acceptance (Cucumber) tests, with 80% coverage | `backend/` | `./mvnw verify` (needs Docker) |
| Frontend tests and lint | `frontend/` | `npm test` and `npm run lint` |
| End-to-end tests (Playwright) | `frontend/` | `npx playwright install chromium`, then `npm run e2e` |
| Simulator tests | `simulator/` | `pip install -r requirements-dev.txt`, then `pytest` |

## Quality gate

The `sonar` job analyses the backend on SonarCloud (organization `gilernesto`, project `GilErnesto_TQS_Project_Group43`) for every pull request and every push to `main`, and fails when the quality gate fails. A pull request is only merged with the gate green. The project is private: to open it on https://sonarcloud.io you must be a member of the organization.

The job reads `SONAR_TOKEN` from the repository secrets, and `SONAR_ORGANIZATION` and `SONAR_PROJECT_KEY` from the repository variables or secrets.

## Tests in Xray

On every push to `dev`, the `xray` job sends the test results to Xray, in the Jira project `SCRUM`:

- The JUnit results of the unit and integration tests are imported into a new Test Execution.
- The Gherkin features in `backend/src/test/resources/features` are imported as Cucumber Tests, and their results into another Test Execution. The first line of each `.feature` file is the tag of its story (for example `@SCRUM-41`), which links its scenarios to that story in Test Coverage.

The Xray API key is in the repository secrets `XRAY_CLIENT_ID` and `XRAY_CLIENT_SECRET`. Each import also creates Test and Test Execution issues in `SCRUM`, which is why most issue keys are Tests: filter the board or searches with `issuetype not in (Test, "Test Execution")`.

## Infrastructure

The team VM is `deti-tqs-20.ua.pt` (UA network or UA VPN, UA credentials). It runs the self-hosted GitHub runner used by the `deploy` job and the production stack. The runner setup is described in [infra/sonarqube/README.md](infra/sonarqube/README.md) (Self-hosted runner). The SonarQube server described there is no longer used by the CI, which now uses SonarCloud.

## Continuous delivery

A push to `main` (the release pull request from `dev`) deploys to the team VM. The pipeline is in `.github/workflows/ci.yml`:

1. `build` and `simulator` must pass.
2. `images` builds the backend, frontend and simulator images on GitHub and pushes them to GHCR (private), tagged with the commit SHA and `latest`.
3. `deploy` runs on the VM runner. It pulls the images, starts the stack with `docker-compose.yml` plus `docker-compose.prod.yml`, and smoke-tests the backend health and the frontend.

From the UA network or the VPN:

| What | Where |
|---|---|
| Frontend | http://deti-tqs-20.ua.pt |
| Backend health | http://deti-tqs-20.ua.pt:8080/actuator/health |
| API documentation (Swagger) | http://deti-tqs-20.ua.pt:8080/swagger-ui.html |

The database and the broker are internal. The production stack uses about 200 MB of RAM and its logs are capped. On start the backend applies the Flyway migrations in `backend/src/main/resources/db/migration`: the schema and the demo data (clients, hubs, routes, accounts and the 50 vehicles the simulator reports for).

**One-time VM setup**, after the runner is installed (see `infra/sonarqube/README.md`). It adds the runner user to the `docker` group, creates `/srv/penedomove` and a new `.env` with generated passwords, including the first admin account (`PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD`). The development `.env` is not copied. Run it before the first deploy: the admin is only created when its email does not exist yet, and its password is never changed afterwards. The `deploy` job refuses to run while the admin password is missing:

```
ssh <ua-user>@deti-tqs-20.ua.pt 'sudo bash -s' < infra/vm/deploy-setup.sh
```

**Roll back:** open the workflow run of the commit you want to restore, in the Actions tab, and choose Re-run all jobs.

**Check the stack on the VM:**

```
sudo docker compose -p penedomove ps
```
