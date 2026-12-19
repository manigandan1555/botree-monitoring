#!/usr/bin/env bash
# Remove a service. Config files and logs are kept unless --purge.
# Usage:
#   sudo ./deploy/scripts/uninstall.sh admin [--purge]
#   sudo ./deploy/scripts/uninstall.sh agent <instance> [--purge]

set -euo pipefail
[[ $EUID -ne 0 ]] && { echo "run as root" >&2; exit 1; }

PURGE=false
remove_admin() {
    systemctl disable --now monitoring-admin.service 2>/dev/null || true
    rm -f /etc/systemd/system/monitoring-admin.service
    rm -rf /opt/botree/monitoring-admin
    if $PURGE; then
        rm -f  /etc/botree/monitoring-admin.env
        rm -rf /var/log/botree/monitoring-admin
        rm -rf /var/lib/botree/monitoring-admin
    fi
}
remove_agent() {
    local i=$1
    systemctl disable --now "monitoring-agent@${i}.service" 2>/dev/null || true
    if $PURGE; then
        rm -f  "/etc/botree/monitoring-agent/${i}.env"
        rm -rf "/var/log/botree/monitoring-agent/${i}"
        rm -rf "/var/lib/botree/monitoring-agent/${i}"
    fi
}

case "${1:-}" in
    admin)  [[ "${2:-}" == "--purge" ]] && PURGE=true; remove_admin ;;
    agent)  i="${2:?instance required}"; [[ "${3:-}" == "--purge" ]] && PURGE=true; remove_agent "$i" ;;
    *) echo "usage: $0 admin|agent <instance> [--purge]" >&2; exit 2 ;;
esac

systemctl daemon-reload
echo "done (purge=$PURGE)"
