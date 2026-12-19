#!/usr/bin/env bash
# Thin wrapper around systemctl for admin + agent instances.
# Usage:
#   ./deploy/scripts/service.sh admin   <start|stop|restart|status|logs|enable|disable>
#   ./deploy/scripts/service.sh agent   <instance> <start|stop|restart|status|logs|enable|disable>
#   ./deploy/scripts/service.sh list

set -euo pipefail
NEEDS_ROOT=(start stop restart enable disable reload)

needs_root() {
    for a in "${NEEDS_ROOT[@]}"; do [[ "$a" == "$1" ]] && return 0; done
    return 1
}

run() {
    local unit=$1; local action=$2
    if needs_root "$action" && [[ $EUID -ne 0 ]]; then
        exec sudo -- "$0" "$@"
    fi
    case "$action" in
        logs)   journalctl -u "$unit" -n 200 --no-pager -f ;;
        status) systemctl status "$unit" --no-pager -l ;;
        *)      systemctl "$action" "$unit" ;;
    esac
}

case "${1:-}" in
    admin)
        shift
        action="${1:-status}"
        run monitoring-admin.service "$action"
        ;;
    agent)
        shift
        instance="${1:?instance name required}"
        shift
        action="${1:-status}"
        run "monitoring-agent@${instance}.service" "$action"
        ;;
    list)
        echo "=== monitoring-admin ==="
        systemctl list-units 'monitoring-admin*' --no-pager || true
        echo
        echo "=== monitoring-agent instances ==="
        systemctl list-units 'monitoring-agent@*' --no-pager || true
        ;;
    *)
        cat <<USAGE
usage:
  $0 admin  <start|stop|restart|status|logs|enable|disable>
  $0 agent  <instance> <start|stop|restart|status|logs|enable|disable>
  $0 list

examples:
  $0 admin status
  $0 admin logs
  $0 agent zydus start
  $0 agent zydus logs
USAGE
        exit 1
        ;;
esac
