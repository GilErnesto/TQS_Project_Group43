# SonarQube

Server for the CI quality gate. Runs on the team host, not on GitHub.

## Host requirements

- `vm.max_map_count` at least 524288 (`sysctl -w vm.max_map_count=524288`).
- `fs.file-max` at least 131072.
- Reachable from the GitHub runners. A host on a private network needs a self-hosted runner.

## Start

```bash
SONAR_DB_PASSWORD=<password> docker compose up -d
```

UI on port 9000. Default login `admin` / `admin`, change it at first login.

## Connect the CI

1. In SonarQube: My Account, Security, generate a token.
2. In GitHub, repository settings:
   - Secret `SONAR_TOKEN`: the token.
   - Variable `SONAR_HOST_URL`: the server URL, for example `http://host:9000`.
3. If the variable or the secret is missing, the `sonar` job fails with a clear message. It is never skipped silently.
4. After the first analysis, open Project Settings, Branches and rename the main branch to `dev`. Only pushes to `dev` are analysed.

## Quality gate policy

- **Pull requests:** the `build` job runs `mvn verify`, and a JaCoCo check fails the job when line coverage is below 80% (`jacoco.minimum.coverage` in `backend/pom.xml`). Require the `build` and `simulator` checks in the branch ruleset so a failing pull request cannot be merged.
- **Pushes to `dev`:** the `sonar` job analyses the code and waits for the quality gate (`sonar.qualitygate.wait`). A failing gate fails the run, and the author gets the usual GitHub email.
- **Gate:** the built-in "Sonar way" (on new code: coverage at least 80%, duplication at most 3%, ratings A, security hotspots reviewed).
- **Dependabot:** its runs cannot read Actions secrets, so the `sonar` job does not run for it.

## Limits

Community Build analyses one branch only and does not analyse pull requests. A scan of another branch would replace the project's last analysis. This is why the pull request gate is the JaCoCo check and not Sonar.
