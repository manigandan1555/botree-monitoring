#!/usr/bin/env bash
# Install (or upgrade in-place) the central monitoring-admin service.
# Idempotent — safe to re-run.
# Usage: sudo ./deploy/scripts/install-admin.sh [path/to/monitoring-admin.jar]

set -euo pipefail

if [[ $EUID -ne 0 ]]; then echo "run as root" >&2; exit 1; fi

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"

JAR="${1:-$REPO/monitoring-admin/build/libs/monitoring-admin-0.0.1.jar}"
if [[ ! -f "$JAR" ]]; then
    echo "jar not found: $JAR"
    echo "build first with:  ./deploy/scripts/build.sh --admin-only"
    exit 1
fi

APP_HOME=/opt/botree/monitoring-admin
ENV_FILE=/etc/botree/monitoring-admin.env
CONF_DIR=/etc/botree/monitoring-admin
LOG_DIR=/var/log/botree/monitoring-admin
DATA_DIR=/var/lib/botree/monitoring-admin
SERVICE=monitoring-admin.service

echo ">>> user + directories"
id -u botree &>/dev/null || useradd --system --home-dir /nonexistent --shell /sbin/nologin botree
install -d -o botree -g botree "$APP_HOME" "$LOG_DIR" "$DATA_DIR" /etc/botree "$CONF_DIR" "$CONF_DIR/i18n"

echo ">>> jar"
install -m 0644 -o botree -g botree "$JAR" "$APP_HOME/monitoring-admin.jar"

echo ">>> admin queries (global config/admin/queries + per-company overrides)"
install -d -o botree -g botree "$APP_HOME/config/queries/overrides"
if [[ -d "$REPO/config/admin/queries" ]]; then
    # base XMLs
    install -m 0644 -o botree -g botree \
        "$REPO/config/admin/queries"/*.xml "$APP_HOME/config/queries/" 2>/dev/null || true
    # overrides/<company>/*.xml — preserve the folder-per-company layout
    if [[ -d "$REPO/config/admin/queries/overrides" ]]; then
        cp -R "$REPO/config/admin/queries/overrides/." "$APP_HOME/config/queries/overrides/"
        chown -R botree:botree "$APP_HOME/config/queries/overrides"
    fi
fi

echo ">>> application yml + i18n (do not clobber if already customized)"
for f in application.yml application-prod.yml; do
    if [[ -f "$REPO/config/admin/$f" && ! -f "$CONF_DIR/$f" ]]; then
        install -m 0644 -o root -g botree "$REPO/config/admin/$f" "$CONF_DIR/$f"
    fi
done
if [[ -d "$REPO/config/admin/i18n" ]]; then
    install -m 0644 -o root -g botree \
        "$REPO/config/admin/i18n"/*.properties "$CONF_DIR/i18n/" 2>/dev/null || true
fi

echo ">>> env file"
if [[ ! -f "$ENV_FILE" ]]; then
    install -m 0640 -o root -g botree "$REPO/deploy/env/monitoring-admin.env.sample" "$ENV_FILE"
    echo "  wrote $ENV_FILE  — EDIT SECRETS BEFORE STARTING"
else
    echo "  $ENV_FILE exists, leaving as-is"
fi

echo ">>> systemd unit"
install -m 0644 "$REPO/deploy/systemd/monitoring-admin.service" "/etc/systemd/system/$SERVICE"
systemctl daemon-reload

echo ">>> enable (not starting automatically — edit env first)"
systemctl enable "$SERVICE"

cat <<EOF

Install complete.
Next:
  1. edit  $ENV_FILE  (JWT_SECRET, DB_*, CRYPTO_*, AGENT_KEY, FCM_CREDENTIALS_PATH, ...)
  2. optional: place firebase-service-account.json at /var/lib/botree/monitoring-admin/
  3. systemctl start $SERVICE
  4. journalctl -u $SERVICE -f
EOF
