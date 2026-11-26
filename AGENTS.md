# Agent instructions

Instructions for AI coding agents working in this repository. Humans: read `CONTRIBUTING.md`. This file must stay consistent with it and with the QA Manual (sections 3, 4 and 6).

## Project

PenedoMove is a light-mobility fleet platform (bikes, e-scooters). It has a Spring Boot backend, a React web UI, and a Python fleet simulator that publishes telemetry to an MQTT broker. The backend reads telemetry only through a port with an MQTT adapter, so the simulator can be replaced without changing business logic.

## Layout

- `backend/`: Java 21, Spring Boot, Maven. Telemetry code is in `backend/src/main/java/pt/ua/tqs/penedomove/telemetry/`.
- `frontend/`: React, TypeScript, Vite. Served by Nginx in Docker.
- `simulator/`: Python. `fleet.py` is the pure core, `publisher.py` and `main.py` are the MQTT edge.
- `contracts/telemetry.schema.json`: the payload contract shared by the backend and the simulator.
- `docker-compose.yml`: db (PostGIS), mqtt (Mosquitto), backend, frontend, simulator. `infra/` holds broker and SonarQube config.

## Commands

| Task | Command |
|---|---|
| Backend unit tests | `cd backend && mvn test` |
| Backend unit and integration tests | `cd backend && mvn verify` (integration tests need Docker) |
| Frontend tests | `cd frontend && npm ci && npm test` |
| Frontend lint and build | `cd frontend && npm run lint && npm run build` |
| Simulator tests | `cd simulator && pip install -r requirements-dev.txt && pytest` |
| Whole stack | `cp .env.example .env`, fill in values, then `docker compose up -d --build` |

## Rules

- Write the test first. Run it and confirm it fails for the right reason, then write the code. A test that cannot fail is not a test.
- Unit tests are `*Test`, integration tests are `*IT` (Testcontainers). Keep them separate.
- Business logic depends on ports. Adapters (MQTT, payments) hold no business rules.
- Change `contracts/telemetry.schema.json` only together with the backend parser and the simulator, in one pull request. `TelemetryContractTest` must stay green.
- Never read, print or commit `.env` or any secret. Use `.env.example` for variable names.
- Do not push to `main` or `dev`. Work on a `feature/<KEY>-<number>-short-description` branch and open a pull request into `dev`.
- Commit messages and pull request titles start with the Jira story key.
- Keep changes small and limited to the story. Mention unrelated problems instead of fixing them.
- Do not invent data, endpoints or requirements. If the specification is silent, say so and ask.

## Definition of done

Acceptance criteria met, tests written and passing, CI green with the quality gate, pull request approved by a human who is not the author, Jira story updated.
