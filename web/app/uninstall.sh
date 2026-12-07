#!/usr/bin/env bash
# DJ Desktop Studio - Complete Linux / FydeOS Uninstaller
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$SCRIPT_DIR/../uninstall.sh" ] && [ -f "$SCRIPT_DIR/scripts/server.js" ]; then
  exec /bin/bash "$SCRIPT_DIR/../uninstall.sh" "$@"
fi

if command -v lsof >/dev/null 2>&1; then
  PIDS="$(lsof -tiTCP:3000 -sTCP:LISTEN 2>/dev/null || true)"
  if [ -n "$PIDS" ]; then
    kill -9 $PIDS 2>/dev/null || true
  fi
fi
pkill -f "scripts/server.js" 2>/dev/null || true

APPS_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
rm -f "$APPS_DIR/dj-desktop-studio.desktop" 2>/dev/null || true
rm -f "$HOME/Desktop/DJ Desktop Studio.desktop" 2>/dev/null || true
rm -rf "${XDG_DATA_HOME:-$HOME/.local/share}/DJ Desktop Studio" 2>/dev/null || true
rm -rf "$SCRIPT_DIR/dist" "$SCRIPT_DIR/dev-dist" 2>/dev/null || true

echo "DJ Desktop Studio files cleaned up successfully."
exit 0
