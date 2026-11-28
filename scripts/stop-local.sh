#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PID_FILE="$ROOT_DIR/logs/pids.txt"

if [ -f "$PID_FILE" ]; then
  while IFS=: read -r name pid; do
    if [ -n "${pid:-}" ] && kill -0 "$pid" 2>/dev/null; then
      echo "Stopping $name (PID $pid)..."
      kill "$pid" 2>/dev/null || true
    fi
  done < "$PID_FILE"
  rm -f "$PID_FILE"
fi

# Ensure any remaining CraveDash service jars from this workspace are cleanly stopped
pkill -f "$ROOT_DIR/.*/target/.*-1\.0\.0\.jar" 2>/dev/null || true
sleep 2
echo "All CraveDash local services stopped."
