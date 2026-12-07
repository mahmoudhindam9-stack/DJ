#!/usr/bin/env bash
# DJ Desktop Studio - Complete Linux / FydeOS Uninstaller
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo "======================================================================"
echo "              DJ DESKTOP STUDIO - LINUX UNINSTALL"
echo "======================================================================"

echo "[1/4] Stopping DJ Desktop Studio on port 3000..."
if command -v lsof >/dev/null 2>&1; then
  PIDS="$(lsof -tiTCP:3000 -sTCP:LISTEN 2>/dev/null || true)"
  if [ -n "$PIDS" ]; then
    kill -9 $PIDS 2>/dev/null || true
  fi
fi
pkill -f "scripts/server.js" 2>/dev/null || true

echo "[2/4] Removing Desktop and Application Menu shortcuts..."
APPS_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
rm -f "$APPS_DIR/dj-desktop-studio.desktop" 2>/dev/null || true
rm -f "$HOME/Desktop/DJ Desktop Studio.desktop" 2>/dev/null || true
rm -f "$SCRIPT_DIR/DJ Desktop Studio.desktop" 2>/dev/null || true
if command -v xdg-user-dir >/dev/null 2>&1; then
  XDG_DESKTOP="$(xdg-user-dir DESKTOP 2>/dev/null || true)"
  if [ -n "$XDG_DESKTOP" ]; then
    rm -f "$XDG_DESKTOP/DJ Desktop Studio.desktop" 2>/dev/null || true
  fi
fi

echo "[3/4] Removing DJ Desktop Studio user profile data..."
DATA_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/DJ Desktop Studio"
rm -rf "$DATA_DIR" 2>/dev/null || true

echo "[4/4] Cleaning build artifacts..."
rm -rf "$SCRIPT_DIR/dist" "$SCRIPT_DIR/app/dist" "$SCRIPT_DIR/app/dev-dist" 2>/dev/null || true

echo "DJ Desktop Studio files cleaned up successfully."
exit 0
