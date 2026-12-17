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

The stack uses about 540 MiB in total (the backend about 370 MiB of a 512 MiB limit). Prometheus and Grafana are not part of the production stack, see the `observability` profile in the main README.
