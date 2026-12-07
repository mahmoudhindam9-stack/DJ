#!/usr/bin/env bash
# DJ Desktop Studio - Linux & FydeOS Desktop + Application Menu Shortcut Creator
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CANDIDATE_APP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

if [ -f "$CANDIDATE_APP_DIR/package.json" ] && [ -f "$CANDIDATE_APP_DIR/scripts/server.js" ]; then
  APP_DIR="$CANDIDATE_APP_DIR"
elif [ -f "$CANDIDATE_APP_DIR/app/package.json" ] && [ -f "$CANDIDATE_APP_DIR/app/scripts/server.js" ]; then
  APP_DIR="$CANDIDATE_APP_DIR/app"
else
  APP_DIR="$CANDIDATE_APP_DIR"
fi

SH_LAUNCHER="$SCRIPT_DIR/run-dj-desktop.sh"
chmod +x "$SH_LAUNCHER" 2>/dev/null || true

ICON_PATH=""
for CANDIDATE_ICON in \
  "$APP_DIR/public/pwa-512x512.png" \
  "$APP_DIR/public/apple-touch-icon.png" \
  "$APP_DIR/public/pwa-192x192.png" \
  "$APP_DIR/public/icon.jpg" \
  "$APP_DIR/public/icon.ico" \
  "$SCRIPT_DIR/icon.ico"; do
  if [ -f "$CANDIDATE_ICON" ]; then
    ICON_PATH="$CANDIDATE_ICON"
    break
  fi
done

APPS_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
DESKTOP_DIR="$HOME/Desktop"
if command -v xdg-user-dir >/dev/null 2>&1; then
  XDG_DESKTOP="$(xdg-user-dir DESKTOP 2>/dev/null || true)"
  if [ -n "$XDG_DESKTOP" ]; then
    DESKTOP_DIR="$XDG_DESKTOP"
  fi
fi

mkdir -p "$APPS_DIR"

write_desktop_entry() {
  local TARGET_FILE="$1"
  cat > "$TARGET_FILE" <<EOF
[Desktop Entry]
Version=1.0
Type=Application
Name=DJ Desktop Studio
GenericName=Professional Audio Player & DJ Mixer
Comment=DJ Desktop Studio - Professional Audio Player, Quran Reader & DJ Mixer
Exec="/bin/bash" "$SH_LAUNCHER"
Path=$APP_DIR
Icon=${ICON_PATH:-multimedia-player}
Terminal=false
StartupNotify=true
StartupWMClass=DJDesktopStudio
Categories=AudioVideo;Audio;Music;Player;
EOF
  chmod +x "$TARGET_FILE" 2>/dev/null || true
  if command -v gio >/dev/null 2>&1; then
    gio set "$TARGET_FILE" metadata::trusted true >/dev/null 2>&1 || true
  fi
}

APP_MENU_FILE="$APPS_DIR/dj-desktop-studio.desktop"
write_desktop_entry "$APP_MENU_FILE"

if [ -d "$DESKTOP_DIR" ] || mkdir -p "$DESKTOP_DIR" 2>/dev/null; then
  DESKTOP_SHORTCUT="$DESKTOP_DIR/DJ Desktop Studio.desktop"
  write_desktop_entry "$DESKTOP_SHORTCUT"
fi

# Also place a convenient clickable shortcut inside the project root if possible
ROOT_DIR="$(cd "$APP_DIR/.." && pwd)"
if [ -w "$ROOT_DIR" ]; then
  write_desktop_entry "$ROOT_DIR/DJ Desktop Studio.desktop"
fi

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APPS_DIR" >/dev/null 2>&1 || true
fi

echo "[+] Linux / FydeOS Desktop and Application Launcher shortcuts created."
exit 0
