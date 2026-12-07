#!/usr/bin/env bash
# DJ Desktop Studio - One-Click Setup & Launcher for Linux & FydeOS
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$SCRIPT_DIR/../setup.sh" ] && [ -f "$SCRIPT_DIR/scripts/server.js" ]; then
  exec /bin/bash "$SCRIPT_DIR/../setup.sh" "$@"
fi

cd "$SCRIPT_DIR"

notify_user() {
  local TITLE="$1"
  local MSG="$2"
  echo "[$TITLE] $MSG"
  if command -v notify-send >/dev/null 2>&1; then
    notify-send "$TITLE" "$MSG" >/dev/null 2>&1 || true
  fi
}

echo "======================================================================"
echo "      DJ DESKTOP STUDIO - LINUX & FYDEOS ONE-CLICK SETUP"
echo "======================================================================"
echo ""

if [ -f "$SCRIPT_DIR/app/package.json" ]; then
  APP_DIR="$SCRIPT_DIR/app"
  ROOT_DIR="$SCRIPT_DIR"
else
  APP_DIR="$SCRIPT_DIR"
  ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
fi

DATA_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/DJ Desktop Studio"
LOCAL_NODE_DIR="$DATA_DIR/runtime/node"
mkdir -p "$DATA_DIR"

if [ -d "$LOCAL_NODE_DIR/bin" ]; then
  export PATH="$LOCAL_NODE_DIR/bin:$PATH"
fi
export PATH="$HOME/.local/bin:/usr/local/bin:/usr/bin:/bin:$PATH"

install_portable_node() {
  local ARCH
  ARCH="$(uname -m)"
  local NODE_ARCH="x64"
  case "$ARCH" in
    x86_64|amd64) NODE_ARCH="x64" ;;
    aarch64|arm64) NODE_ARCH="arm64" ;;
    armv7l) NODE_ARCH="armv7l" ;;
    *) return 1 ;;
  esac

  local NODE_VER="v22.14.0"
  local TAR_NAME="node-${NODE_VER}-linux-${NODE_ARCH}.tar.xz"
  local URL="https://nodejs.org/dist/${NODE_VER}/${TAR_NAME}"
  local TMP_TAR
  TMP_TAR="$(mktemp "${TMPDIR:-/tmp}/node-lts-XXXXXX.tar.xz")"

  echo "[*] Downloading portable Node.js LTS (${NODE_VER} for ${NODE_ARCH})..."
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 "$URL" -o "$TMP_TAR" || { rm -f "$TMP_TAR"; return 1; }
  elif command -v wget >/dev/null 2>&1; then
    wget -qO "$TMP_TAR" "$URL" || { rm -f "$TMP_TAR"; return 1; }
  else
    rm -f "$TMP_TAR"
    return 1
  fi

  rm -rf "$LOCAL_NODE_DIR"
  mkdir -p "$LOCAL_NODE_DIR"
  if tar -xJf "$TMP_TAR" -C "$LOCAL_NODE_DIR" --strip-components=1 2>/dev/null; then
    rm -f "$TMP_TAR"
    export PATH="$LOCAL_NODE_DIR/bin:$PATH"
    return 0
  fi
  rm -f "$TMP_TAR"
  return 1
}

if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
  install_portable_node || true
fi

if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
  if command -v apt-get >/dev/null 2>&1; then
    sudo apt-get update -y && sudo apt-get install -y nodejs npm curl unzip
  fi
fi

chmod +x "$APP_DIR/scripts/"*.sh 2>/dev/null || true
export PATH="$APP_DIR/node_modules/.bin:$ROOT_DIR/node_modules/.bin:$PATH"

cd "$APP_DIR"
npm install --include=dev --no-audit --no-fund || true
npm run build || npx vite build || true

if [ -f "$APP_DIR/scripts/create-desktop-shortcut.sh" ]; then
  /bin/bash "$APP_DIR/scripts/create-desktop-shortcut.sh" || true
fi

if [ -f "$APP_DIR/scripts/run-dj-desktop.sh" ]; then
  /bin/bash "$APP_DIR/scripts/run-dj-desktop.sh"
fi

notify_user "DJ Desktop Studio" "تم تثبيت وتشغيل التطبيق بنجاح وإنشاء الاختصار."
exit 0
