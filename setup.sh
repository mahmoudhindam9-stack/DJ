#!/usr/bin/env bash
set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$SCRIPT_DIR/web/setup.sh" ]; then
  chmod +x "$SCRIPT_DIR/web/setup.sh" 2>/dev/null || true
  exec /bin/bash "$SCRIPT_DIR/web/setup.sh" "$@"
fi
if [ -f "$SCRIPT_DIR/app/setup.sh" ]; then
  chmod +x "$SCRIPT_DIR/app/setup.sh" 2>/dev/null || true
  exec /bin/bash "$SCRIPT_DIR/app/setup.sh" "$@"
fi
echo "Could not find web/setup.sh" >&2
exit 1
