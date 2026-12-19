#!/bin/bash
# /usr/local/bin/teams-notify.sh
#!/usr/bin/env bash
# Usage: teams-notify.sh "<service-name>" "<event>" "<webhook-url>"
USER1=$(ps -p $$ -o user=)

SERVICE_NAME="$1"
EVENT="$2"
WEBHOOK_URL="$3"

if [ -z "$WEBHOOK_URL" ]; then
  echo "TEAMS_WEBHOOK not set"
  exit 1
fi


# Detect actor (who ran systemctl) based on the parent process of the script
ACTOR=$(ps -p $(ps -p $$ -o ppid=) -o user=)

# Fallback to SUDO_USER if it's not set, or use $USER
ACTOR="${ACTOR:-${SUDO_USER:-$USER}}"

REASON=$(systemctl show "$SERVICE_NAME" -p Result --value)
RESTARTS=$(systemctl show "$SERVICE_NAME" -p NRestarts --value)
HOSTNAME="$(hostname)"
TIMESTAMP="$(TZ='Asia/Kolkata' date "+%Y-%m-%d %H:%M:%S")"

# Color based on event
COLOR="#36a64f"
case "$EVENT" in
  started) COLOR="#36a64f" ;;       # green
  stopped) COLOR="#ffa500" ;;       # orange
  reloaded) COLOR="#1e90ff" ;;      # blue
  failed) COLOR="#ff0000" ;;        # red
  *) COLOR="#808080" ;;             # gray
esac

# MessageCard payload for Teams
payload=$(cat <<EOF
{
  "@type": "MessageCard",
  "@context": "https://schema.org/extensions",
  "summary": "Service ${EVENT}: ${SERVICE_NAME}",
  "themeColor": "${COLOR#'#'}",
  "title": "Service ${EVENT}",
  "sections": [
    {
      "facts": [
        {"name": "Service", "value": "${SERVICE_NAME}"},
        {"name": "Event", "value": "${EVENT}"},
        {"name": "Actor", "value": "${ACTOR}"},
        {"name": "Host", "value": "${HOSTNAME}"},
        {"name": "Time", "value": "${TIMESTAMP}"}
      ]
    }
  ]
}
EOF
)

# Send notification
curl -s -X POST -H "Content-Type: application/json" -d "$payload" "$WEBHOOK_URL" >/dev/null 2>&1

