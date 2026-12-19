#!/usr/bin/env bash
# Build both service jars.
# Usage: ./deploy/scripts/build.sh [--admin-only|--agent-only]

set -euo pipefail
cd "$(dirname "$0")/../.."

TARGET="all"
case "${1:-}" in
  --admin-only) TARGET="admin" ;;
  --agent-only) TARGET="agent" ;;
  "") ;;
  *) echo "unknown flag: $1" >&2; exit 2 ;;
esac

echo ">>> gradle clean build"
case "$TARGET" in
  admin) ./gradlew :monitoring-admin:bootJar ;;
  agent) ./gradlew :monitoring-agent:bootJar ;;
  all)   ./gradlew clean :monitoring-admin:bootJar :monitoring-agent:bootJar ;;
esac

echo
echo ">>> artifacts"
ls -lh monitoring-admin/build/libs/*.jar 2>/dev/null || true
ls -lh monitoring-agent/build/libs/*.jar 2>/dev/null || true
