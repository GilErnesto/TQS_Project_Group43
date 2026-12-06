# Contributing to PenedoMove

Short rules for everyone who changes this repository. The QA Manual (sections 3 and 4) explains the reasons behind them.

## Repository layout

| Folder | What it holds | Stack |
|---|---|---|
| `backend/` | REST API, telemetry adapter | Spring Boot, Java 21, Maven |
| `frontend/` | Web UI | React, TypeScript, Vite |
| `simulator/` | Fleet telemetry simulator | Python |
| `contracts/` | Payload schemas shared by the backend and the simulator | JSON Schema |
| `infra/` | Broker and SonarQube configuration | Docker Compose |

## Branches and releases

- Every story has its own branch, created from `dev`: `feature/<KEY>-<number>-short-description`. `<KEY>` is the Jira project key.
- A story branch is merged into `dev` through a pull request. Nobody pushes to `dev` or `main` directly.
- A release goes from `dev` to `main` through a pull request. `main` only receives release pull requests.
- Delete the branch after the merge.

## Commits and pull requests

- A commit message starts with the story key: `<KEY>-12 Reject readings from unknown vehicles`. Jira then shows the activity on the story.
- A pull request title starts with the story key. The description states what changed, how it was tested, and whether AI tools helped (see AI use below).
- Keep pull requests small enough to review in one sitting.
- A pull request needs at least one approval from a team member who is not the author, and a green CI run including the quality gate, before it is merged.

## Code style

- Java: the [AOSP Java code style](https://source.android.com/docs/setup/contribute/code-style) is the reference. Key points: 4-space indentation, no wildcard imports, `UpperCamelCase` for types, `lowerCamelCase` for members, `UPPER_SNAKE_CASE` for constants.
- Architecture: business logic depends on ports. Adapters (MQTT, payments) sit behind an interface and hold no business rules.
- Python (`simulator/`): [PEP 8](https://peps.python.org/pep-0008/). Keep the simulation core free of I/O so it can be tested without a broker.
- TypeScript (`frontend/`): the lint rules in `frontend/.oxlintrc.json`. Run `npm run lint` before pushing.
- Never commit secrets. `.env` is ignored by git; `.env.example` lists the variables without values.

## Tests

- Unit tests are named `*Test` and run with `mvn test`. Integration tests are named `*IT`, use Testcontainers and run with `mvn verify`, so they stay separate from the unit tests.
- Prefer writing the test first and see it fail for the right reason before writing the code. A test that cannot fail does not count.
- When the payload in `contracts/` changes, update the backend parser and the simulator in the same pull request. The contract test in the backend checks that the schema and the parser agree.

## Review checklist

A reviewer checks, and the author confirms before asking for review:

- [ ] The story's acceptance criteria are met.
- [ ] Tests cover the new behaviour, including a failure case, and CI is green.
- [ ] No secrets, credentials or generated files are committed.
- [ ] Ports and adapters are respected: no business rules in adapters.
- [ ] Contracts, README and configuration are updated when they change.
- [ ] AI use is declared in the pull request description.

## Definition of done

A story is done when:

1. The acceptance criteria are met and demonstrated.
2. Unit tests cover the business logic. Adapters and persistence have integration tests.
3. The acceptance criteria of core stories are written as Gherkin scenarios and automated.
4. CI is green and the quality gate passes.
5. Another team member approved the pull request and it is merged into `dev`.
6. The Jira story is updated and linked to the pull request.

## AI use

AI tools are allowed when a person stays accountable for every change. The pull request description says which tool helped and for what. A human reads and approves everything that gets merged. The team's AI policy and declaration are in the QA Manual, section 6.

## Running everything locally

```
cp .env.example .env            # then fill in the values
docker compose up -d --build    # db, broker, backend, frontend, simulator
```

| Service | URL or port |
|---|---|
| Frontend | http://localhost:5173 |
| Backend | http://localhost:8080 |
| PostgreSQL | localhost:5433 |
| MQTT broker | localhost:1883 |

Tests, one per module:

```
cd backend && mvn verify
cd frontend && npm ci && npm test && npm run lint
cd simulator && pip install -r requirements-dev.txt && pytest
```
