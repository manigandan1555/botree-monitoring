#!/usr/bin/env bash
# Install one monitoring-agent instance for a specific client.
# The agent jar is shared across instances — only the per-instance env file + log/data dirs differ.
#
# Usage: sudo ./deploy/scripts/install-agent.sh <CLIENT_CODE> [path/to/monitoring-agent.jar]
# Example: sudo ./deploy/scripts/install-agent.sh zydus
# Afterwards: systemctl enable --now monitoring-agent@zydus

set -euo pipefail

if [[ $EUID -ne 0 ]]; then echo "run as root" >&2; exit 1; fi
if [[ $# -lt 1 ]]; then echo "usage: $0 <CLIENT_CODE> [jar]" >&2; exit 2; fi

INSTANCE="$(echo "$1" | tr '[:upper:]' '[:lower:]')"
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"

JAR="${2:-$REPO/monitoring-agent/build/libs/monitoring-agent-0.0.1.jar}"
if [[ ! -f "$JAR" ]]; then
    echo "jar not found: $JAR"
    echo "build first with:  ./deploy/scripts/build.sh --agent-only"
    exit 1
fi

APP_HOME=/opt/botree/monitoring-agent
ENV_DIR=/etc/botree/monitoring-agent
ENV_FILE="$ENV_DIR/$INSTANCE.env"
LOG_DIR=/var/log/botree/monitoring-agent/$INSTANCE
DATA_DIR=/var/lib/botree/monitoring-agent/$INSTANCE
TEMPLATE=monitoring-agent@.service
HEAP_TEMPLATE=monitoring-agent-heapdump@.service

echo ">>> user + directories"
id -u botree &>/dev/null || useradd --system --home-dir /nonexistent --shell /sbin/nologin botree
install -d -o botree -g botree "$APP_HOME" "$LOG_DIR" "$DATA_DIR/heap" "$ENV_DIR"
install -d -o botree -g botree "$APP_HOME/scripts" "$APP_HOME/config"

echo ">>> jar"
install -m 0644 -o botree -g botree "$JAR" "$APP_HOME/monitoring-agent.jar"

echo ">>> agent queries (global config/agent/queries + per-company overrides)"
install -d -o botree -g botree "$APP_HOME/config/queries/overrides"
if [[ -d "$REPO/config/agent/queries" ]]; then
    install -m 0644 -o botree -g botree \
        "$REPO/config/agent/queries"/*.xml "$APP_HOME/config/queries/" 2>/dev/null || true
    if [[ -d "$REPO/config/agent/queries/overrides" ]]; then
        cp -R "$REPO/config/agent/queries/overrides/." "$APP_HOME/config/queries/overrides/"
        chown -R botree:botree "$APP_HOME/config/queries/overrides"
    fi
fi

echo ">>> helper scripts"
install -m 0755 "$REPO/config/upload-heapdump.sh" "$APP_HOME/scripts/upload-heapdump.sh" 2>/dev/null || true
install -m 0755 "$REPO/config/teams-notify.sh"    "$APP_HOME/scripts/teams-notify.sh"    2>/dev/null || true

echo ">>> per-instance env file"
if [[ ! -f "$ENV_FILE" ]]; then
    install -m 0640 -o root -g botree "$REPO/deploy/env/monitoring-agent.env.sample" "$ENV_FILE"
    sed -i "s/^CLIENT_CODE=.*/CLIENT_CODE=${INSTANCE^^}/" "$ENV_FILE"
    sed -i "s|/var/lib/botree/monitoring-agent/zydus|/var/lib/botree/monitoring-agent/$INSTANCE|g" "$ENV_FILE"
    echo "  wrote $ENV_FILE  — EDIT SECRETS/IDS BEFORE STARTING"
else
    echo "  $ENV_FILE exists, leaving as-is"
fi

echo ">>> systemd units"
install -m 0644 "$REPO/deploy/systemd/$TEMPLATE"      "/etc/systemd/system/$TEMPLATE"
install -m 0644 "$REPO/deploy/systemd/$HEAP_TEMPLATE" "/etc/systemd/system/$HEAP_TEMPLATE"
systemctl daemon-reload

cat <<EOF

Install complete for instance '$INSTANCE'.
Next:
  1. edit  $ENV_FILE  (AGENT_ID, PROJECT_CODE, MON_DB_*, ADMIN_BASE_URL, ADMIN_AGENT_KEY, ...)
  2. systemctl enable --now monitoring-agent@$INSTANCE
  3. journalctl -u monitoring-agent@$INSTANCE -f
EOF
