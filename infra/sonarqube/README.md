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
3. Without `SONAR_HOST_URL` the CI skips the Sonar step.

## Limits

Community Build analyses one branch only. A scan on a pull request replaces the project's last analysis.
