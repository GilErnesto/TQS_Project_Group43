#!/usr/bin/env bash
set -euo pipefail

RUNNER_USER=gh-runner
DEPLOY_DIR=/srv/penedomove

if [ "$(id -u)" -ne 0 ]; then
  echo "Run with sudo: sudo bash infra/vm/deploy-setup.sh" >&2
  exit 1
fi

if ! id "$RUNNER_USER" >/dev/null 2>&1; then
  echo "User $RUNNER_USER does not exist. Install the runner first" >&2
  exit 1
fi

if ! getent group docker >/dev/null; then
  echo "Group docker does not exist. Run infra/vm/setup.sh first" >&2
  exit 1
fi

usermod -aG docker "$RUNNER_USER"
install -d -o "$RUNNER_USER" -g "$RUNNER_USER" -m 750 "$DEPLOY_DIR"

if [ ! -f "$DEPLOY_DIR/.env" ]; then
  umask 077
  {
    echo "POSTGRES_DB=penedomove"
    echo "POSTGRES_USER=penedomove"
    echo "POSTGRES_PASSWORD=$(openssl rand -hex 16)"
  } > "$DEPLOY_DIR/.env"
  chown "$RUNNER_USER:$RUNNER_USER" "$DEPLOY_DIR/.env"
  echo "Created $DEPLOY_DIR/.env with generated values"
else
  echo "Kept existing $DEPLOY_DIR/.env"
fi

add_if_missing() {
  if ! grep -q "^$1=" "$DEPLOY_DIR/.env"; then
    echo "$1=$2" >> "$DEPLOY_DIR/.env"
    echo "Added $1 to $DEPLOY_DIR/.env"
  fi
}

add_if_missing PENEDOMOVE_ADMIN_EMAIL "admin@penedomove.local"
add_if_missing PENEDOMOVE_ADMIN_PASSWORD "$(openssl rand -hex 16)"
add_if_missing PENEDOMOVE_MAIL_LINK_BASE_URL "https://deti-tqs-20.ua.pt"
add_if_missing PENEDOMOVE_METRICS_PASSWORD "$(openssl rand -hex 16)"
add_if_missing GRAFANA_ADMIN_PASSWORD "$(openssl rand -hex 16)"

systemctl restart 'actions.runner.*'
echo "Runner restarted so it picks up the docker group"
