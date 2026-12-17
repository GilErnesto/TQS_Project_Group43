# Team VM (deti-tqs-20)

The `deploy` job of the CI runs on the department VM `deti-tqs-20.ua.pt`: Ubuntu 24.04, 2 CPUs, 3.7 GB of RAM, so memory is tight. It is reachable from the UA network or the UA VPN, with UA credentials over SSH. Only SSH is open from outside, which is why the site cannot get a public TLS certificate and is served over plain HTTP.

Docker networks stay in `10.139.0.0/16` (set in `/etc/docker/daemon.json`). Never use `172.18.0.0/16`, it clashes with the VPN. Disk is limited: no extra images, and the container logs are capped.

## One-time setup

1. Install Docker and a 2 GB swap file. It is safe to run again:

   ```
   ssh <ua-user>@deti-tqs-20.ua.pt 'sudo bash -s' < infra/vm/setup.sh
   ```

2. Register the self-hosted runner (repository admin). On the VM, create an unprivileged user:

   ```
   sudo useradd -m -s /bin/bash gh-runner
   ```

   In GitHub: Settings, Actions, Runners, New self-hosted runner (Linux, x64). Run the commands it shows as `gh-runner`, and add `--labels tqs-vm` to `./config.sh`. The workflow uses `runs-on: [self-hosted, tqs-vm]`. Install it as a service, from the runner folder:

   ```
   sudo ./svc.sh install gh-runner && sudo ./svc.sh start
   ```

   The runner only needs outbound HTTPS. Only the `deploy` job uses it, and only on a push to `main`. Keep it that way: a public repository must never let a fork pull request reach a self-hosted runner. The repository is public, so the VM needs no deploy key and no clone: the runner checks the code out for each job.

3. Prepare the deploy. It adds the runner user to the `docker` group, creates `/srv/penedomove` and a new `.env` with generated passwords, including the first admin account (`PENEDOMOVE_ADMIN_EMAIL`, `PENEDOMOVE_ADMIN_PASSWORD`). The development `.env` is not copied. Run it before the first deploy: the admin is only created when its email does not exist yet, and its password is never changed afterwards. The `deploy` job refuses to run while the admin password is missing:

   ```
   ssh <ua-user>@deti-tqs-20.ua.pt 'sudo bash -s' < infra/vm/deploy-setup.sh
   ```

   The script restarts every runner service on the VM.

## Operate

Check the stack:

```
sudo docker compose -p penedomove ps
```

Roll back: open the workflow run of the commit you want to restore, in the Actions tab, and choose Re-run all jobs. This changes production.

The stack uses about 540 MiB in total (the backend about 370 MiB of a 512 MiB limit). Prometheus and Grafana add about 210 MiB (measured on 2026-12-17: Grafana 133 MiB of a 256 MiB limit, Prometheus 80 MiB of a 192 MiB limit).

## Monitoring

Prometheus and Grafana run in production, started by `docker-compose.prod.yml` (the `observability` profile is switched off there). Prometheus has no published port and keeps 7 days of data in the `prometheus-data` volume. Grafana listens on port 3000 of the VM, with the dashboard "PenedoMove backend" already provisioned: `http://deti-tqs-20.ua.pt:3000`, user `admin`, password `GRAFANA_ADMIN_PASSWORD` from `/srv/penedomove/.env`. The backend metrics endpoint is read with the user `metrics` and `PENEDOMOVE_METRICS_PASSWORD`.

`deploy-setup.sh` generates both passwords. Run it before the first deploy with monitoring: the compose file refuses to start while `GRAFANA_ADMIN_PASSWORD` is missing, and the running stack stays untouched.

If port 3000 is not reachable from your network, use a tunnel and open `http://localhost:3000`:

```
ssh -L 3000:127.0.0.1:3000 <ua-user>@deti-tqs-20.ua.pt
```

There are no alert rules yet.
