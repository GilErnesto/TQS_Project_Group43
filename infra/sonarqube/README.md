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
   - Variable `SONAR_HOST_URL`: `http://localhost:9000`. The `sonar` job runs on the self-hosted runner on the team VM, next to the server (see below).
3. If the variable or the secret is missing, the `sonar` job fails with a clear message. It is never skipped silently.
4. After the first analysis, open Project Settings, Branches and rename the main branch to `dev`. Only pushes to `dev` are analysed.

## Quality gate policy

- **Pull requests:** the `build` job runs `mvn verify`, and a JaCoCo check fails the job when line coverage is below 80% (`jacoco.minimum.coverage` in `backend/pom.xml`). Require the `build` and `simulator` checks in the branch ruleset so a failing pull request cannot be merged.
- **Pushes to `dev`:** the `sonar` job analyses the code and waits for the quality gate (`sonar.qualitygate.wait`). A failing gate fails the run, and the author gets the usual GitHub email.
- **Gate:** the built-in "Sonar way" (on new code: coverage at least 80%, duplication at most 3%, ratings A, security hotspots reviewed).
- **Dependabot:** its runs cannot read Actions secrets, so the `sonar` job does not run for it.

## Limits

Community Build analyses one branch only and does not analyse pull requests. A scan of another branch would replace the project's last analysis. This is why the pull request gate is the JaCoCo check and not Sonar.

## Team VM (deti-tqs-20)

SonarQube runs on the department VM `deti-tqs-20.ua.pt`: Ubuntu 24.04, 2 CPUs, 3.7 GB of RAM, so memory is tight. It is reachable from the UA network or the UA VPN, with UA credentials. Docker networks stay in `10.139.0.0/16` (set in `/etc/docker/daemon.json`). Never use `172.18.0.0/16`, it clashes with the VPN. Disk is limited: no extra images, and the logs are capped.

### One-time setup

1. Install Docker and a 2 GB swap file. It is safe to run again: `sudo bash infra/vm/setup.sh`
2. Clone the repository on the VM. It is private, so a repository admin adds the VM's public key as a read-only deploy key (Settings, Deploy keys):
   ```
   ssh-keygen -t ed25519 -f ~/.ssh/tqs_deploy -N ""
   cat ~/.ssh/tqs_deploy.pub
   GIT_SSH_COMMAND="ssh -i ~/.ssh/tqs_deploy" git clone git@github.com:Enrique-Or/TQS_Project_Group43.git
   cd TQS_Project_Group43 && git config core.sshCommand "ssh -i ~/.ssh/tqs_deploy"
   ```
3. Create the database password, readable only by you, next to the compose file:
   ```
   cd infra/sonarqube
   umask 077
   printf 'SONAR_DB_PASSWORD=%s\n' "$(openssl rand -hex 16)" > .env
   ```
4. Start it. The second file binds port 9000 to localhost only and caps the logs:
   ```
   sudo docker compose -f docker-compose.yml -f docker-compose.vm.yml up -d
   ```
5. Open the UI through an SSH tunnel, log in as `admin`, change the password and create a token (My Account, Security):
   ```
   ssh -L 9000:localhost:9000 <ua-user>@deti-tqs-20.ua.pt
   ```
   Then browse to http://localhost:9000.

### Update after a merge

On the VM, in `TQS_Project_Group43/infra/sonarqube`:

```
git pull
sudo docker compose -f docker-compose.yml -f docker-compose.vm.yml up -d
```

### Self-hosted runner (repository admin)

The `sonar` job runs on the VM because the GitHub runners cannot reach it. The `build` job uploads the compiled classes and the JaCoCo report, and the `sonar` job only analyses them, so the tests do not run twice on a small machine.

1. On the VM, create an unprivileged user: `sudo useradd -m -s /bin/bash gh-runner`
2. In GitHub: Settings, Actions, Runners, New self-hosted runner (Linux, x64). Run the commands it shows as `gh-runner`, and add `--labels tqs-vm` to `./config.sh`. The workflow uses `runs-on: [self-hosted, tqs-vm]`.
3. Install it as a service, from the runner folder: `sudo ./svc.sh install gh-runner && sudo ./svc.sh start`
4. Set the repository variable `SONAR_HOST_URL` to `http://localhost:9000` and the repository secret `SONAR_TOKEN`.

The `sonar` job does not need Docker, so the runner user stays out of the `docker` group.
