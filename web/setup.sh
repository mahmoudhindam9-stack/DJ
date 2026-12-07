#!/usr/bin/env bash
# DJ Desktop Studio - One-Click Setup & Launcher for Linux & FydeOS
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# If double-clicked from a graphical file manager without a terminal attached,
# also show a desktop notification or re-open inside a terminal if interaction is needed.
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
elif [ -f "$SCRIPT_DIR/package.json" ] && [ -f "$SCRIPT_DIR/scripts/server.js" ]; then
  APP_DIR="$SCRIPT_DIR"
  ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
else
  APP_DIR="$SCRIPT_DIR"
  ROOT_DIR="$SCRIPT_DIR"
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

ensure_node_installed() {
  if command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1; then
    return 0
  fi

  notify_user "DJ Desktop Studio" "Installing Node.js LTS requirements for Linux / FydeOS..."

  # 1. First try zero-sudo portable Node.js LTS in ~/.local/share/DJ Desktop Studio/runtime/node
  if install_portable_node; then
    if command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1; then
      return 0
    fi
  fi

  # 2. Fallback to system package manager (Debian/Ubuntu/FydeOS Crostini apt, Fedora dnf, Arch pacman)
  if command -v apt-get >/dev/null 2>&1; then
    echo "[*] Installing Node.js and npm via apt-get..."
    sudo apt-get update -y && sudo apt-get install -y nodejs npm curl unzip
  elif command -v dnf >/dev/null 2>&1; then
    sudo dnf install -y nodejs npm curl unzip
  elif command -v pacman >/dev/null 2>&1; then
    sudo pacman -Sy --noconfirm nodejs npm curl unzip
  fi

  command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1
}

if ! ensure_node_installed; then
  notify_user "DJ Desktop Studio" "Node.js LTS is required. Please install nodejs & npm or check your internet connection."
  exit 1
fi

echo "[+] Node.js: $(node -v)"
echo "[+] npm: $(npm -v)"
echo "[+] App directory: $APP_DIR"
echo ""

# Ensure all Linux helper scripts are executable
for SH_FILE in \
  "$ROOT_DIR/setup.sh" \
  "$ROOT_DIR/uninstall.sh" \
  "$APP_DIR/setup.sh" \
  "$APP_DIR/uninstall.sh" \
  "$APP_DIR/scripts/run-dj-desktop.sh" \
  "$APP_DIR/scripts/create-desktop-shortcut.sh" \
  "$APP_DIR/scripts/apply-update.sh" \
  "$APP_DIR/scripts/setup-local-music-ai.sh"; do
  if [ -f "$SH_FILE" ]; then
    chmod +x "$SH_FILE" 2>/dev/null || true
  fi
done

export PATH="$APP_DIR/node_modules/.bin:$ROOT_DIR/node_modules/.bin:$PATH"

if [ -f "$ROOT_DIR/package.json" ] && [ "$ROOT_DIR" != "$APP_DIR" ]; then
  echo "[*] Installing root dependencies..."
  (cd "$ROOT_DIR" && npm install --include=dev --no-audit --no-fund) || true
fi

cd "$APP_DIR"
echo "[*] Installing application dependencies..."
npm install --include=dev --no-audit --no-fund || true

echo "[*] Building production application (npm run build)..."
if ! npm run build; then
  echo "[*] Retrying build with npx vite build..."
  npx vite build || true
fi

if [ -f "$APP_DIR/scripts/create-desktop-shortcut.sh" ]; then
  echo "[*] Creating Desktop and Application Menu shortcuts..."
  /bin/bash "$APP_DIR/scripts/create-desktop-shortcut.sh" || true
fi

echo "[*] Launching DJ Desktop Studio..."
if [ -f "$APP_DIR/scripts/run-dj-desktop.sh" ]; then
  /bin/bash "$APP_DIR/scripts/run-dj-desktop.sh"
else
  nohup node "$APP_DIR/scripts/server.js" 3000 >"$DATA_DIR/server.log" 2>&1 &
  sleep 1
  if command -v xdg-open >/dev/null 2>&1; then
    xdg-open "http://127.0.0.1:3000" >/dev/null 2>&1 &
  fi
fi

notify_user "DJ Desktop Studio" "تم تثبيت وتشغيل التطبيق بنجاح وإنشاء الاختصار على سطح المكتب وقائمة التطبيقات."
echo ""
echo "======================================================================"
echo "               DJ DESKTOP STUDIO IS READY"
echo "======================================================================"
exit 0
