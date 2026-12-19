#!/usr/bin/env bash
# Rotate the per-agent X-Agent-Key. Calls admin's /api/servers/{id}/agent-secret,
# captures the returned plaintext, and rewrites ADMIN_AGENT_KEY in the agent env file.
#
# Prereqs:
#   - jq installed
#   - ADMIN_URL + an ADMIN_TOKEN with SERVER_MANAGE permission exported
#
# Usage:
#   ADMIN_URL=https://admin.monitoring.internal \
#   ADMIN_TOKEN=eyJ... \
#     sudo ./deploy/scripts/rotate-agent-key.sh <instance> <server_id>

set -euo pipefail
[[ $EUID -ne 0 ]] && { echo "run as root (needs to write /etc/botree/...)" >&2; exit 1; }
command -v jq >/dev/null || { echo "jq required" >&2; exit 1; }

INSTANCE="${1:?instance required}"
SERVER_ID="${2:?server_id required}"
: "${ADMIN_URL:?ADMIN_URL required}"
: "${ADMIN_TOKEN:?ADMIN_TOKEN required}"

ENV_FILE="/etc/botree/monitoring-agent/${INSTANCE}.env"
[[ -f "$ENV_FILE" ]] || { echo "no env file: $ENV_FILE" >&2; exit 1; }

echo ">>> requesting new secret from $ADMIN_URL"
resp=$(curl -fsS -X POST "$ADMIN_URL/api/servers/$SERVER_ID/agent-secret" \
            -H "Authorization: Bearer $ADMIN_TOKEN")
new_key=$(echo "$resp" | jq -r '.agentKey')
agent_id=$(echo "$resp" | jq -r '.agentId')

if [[ -z "$new_key" || "$new_key" == "null" ]]; then
    echo "bad response: $resp" >&2; exit 1
fi

echo ">>> writing to $ENV_FILE (backing up .bak)"
cp -a "$ENV_FILE" "${ENV_FILE}.bak"
if grep -q '^ADMIN_AGENT_KEY=' "$ENV_FILE"; then
    sed -i "s|^ADMIN_AGENT_KEY=.*|ADMIN_AGENT_KEY=$new_key|" "$ENV_FILE"
else
    echo "ADMIN_AGENT_KEY=$new_key" >> "$ENV_FILE"
fi

echo ">>> restarting monitoring-agent@$INSTANCE"
systemctl restart "monitoring-agent@${INSTANCE}.service"

echo "done. agent_id=$agent_id"
