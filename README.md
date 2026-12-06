# TQS_Project_Group43

![CI](https://github.com/GilErnesto/TQS_Project_Group43/actions/workflows/ci.yml/badge.svg)

Gil Ernesto - 125031
Artur Yavorskyy - 125275
Enrique Ornelas - 124762
João Pereira - 125683

## Run locally

Copy `.env.example` to `.env` and fill in `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `PENEDOMOVE_ADMIN_EMAIL` and `PENEDOMOVE_ADMIN_PASSWORD`. Without the admin variables no admin account is created.

```
docker compose up -d --build
```

To run the backend outside Docker, start only the database (`docker compose up -d db`, published on port 5433) and pass the credentials as environment variables. `application.properties` only sets the URL `jdbc:postgresql://localhost:5433/penedomove`:

```
cd backend
SPRING_DATASOURCE_USERNAME=<user> SPRING_DATASOURCE_PASSWORD=<password> \
PENEDOMOVE_ADMIN_EMAIL=<email> PENEDOMOVE_ADMIN_PASSWORD=<password> mvn spring-boot:run
```

The database name in the URL must match `POSTGRES_DB`, otherwise also set `SPRING_DATASOURCE_URL`. Tests need Docker: `mvn verify` starts PostGIS and Mosquitto with Testcontainers.

The API documentation is generated from the code: Swagger UI at http://localhost:8080/swagger-ui.html and the OpenAPI document at http://localhost:8080/v3/api-docs.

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

The database and the broker are internal. The production stack uses about 200 MB of RAM and its logs are capped. On start the backend applies the Flyway migrations in `backend/src/main/resources/db/migration`: the schema and demo data (two demo clients, hub `HUB-01` and the 50 vehicles the simulator reports for).

**One-time VM setup**, after the runner is installed (see `infra/sonarqube/README.md`). It adds the runner user to the `docker` group, creates `/srv/penedomove` and a new `.env` with generated passwords, including the first admin account (`PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD`). The development `.env` is not copied. Run it before the first deploy: the admin is only created when its email does not exist yet, and its password is never changed afterwards. The `deploy` job refuses to run while the admin password is missing:

```
ssh <ua-user>@deti-tqs-20.ua.pt 'sudo bash -s' < infra/vm/deploy-setup.sh
```

**Roll back:** open the workflow run of the commit you want to restore, in the Actions tab, and choose Re-run all jobs.

**Check the stack on the VM:**

```
sudo docker compose -p penedomove ps
```
