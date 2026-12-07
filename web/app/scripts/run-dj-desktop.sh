#!/usr/bin/env bash
# DJ Desktop Studio - One-Click Linux / FydeOS Desktop Launcher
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

ROOT_DIR="$(cd "$APP_DIR/.." && pwd)"
SCRIPTS_DIR="$APP_DIR/scripts"
PORT="${PORT:-3000}"
APP_URL="http://127.0.0.1:${PORT}"
DATA_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/DJ Desktop Studio"
BROWSER_DATA="$DATA_DIR/BrowserProfile"
LOCAL_NODE_DIR="$DATA_DIR/runtime/node"

mkdir -p "$DATA_DIR" "$BROWSER_DATA"

# Include user-local Node.js installation if present
if [ -d "$LOCAL_NODE_DIR/bin" ]; then
  export PATH="$LOCAL_NODE_DIR/bin:$PATH"
fi
export PATH="$HOME/.local/bin:/usr/local/bin:/usr/bin:/bin:$PATH"

is_server_listening() {
  if command -v curl >/dev/null 2>&1; then
    curl -fsS --max-time 1 "$APP_URL/api/local-music/health" >/dev/null 2>&1 && return 0
    curl -fsS --max-time 1 "$APP_URL" >/dev/null 2>&1 && return 0
  fi
  if command -v ss >/dev/null 2>&1; then
    ss -ltn 2>/dev/null | grep -qE ":${PORT}[[:space:]]" && return 0
  elif command -v lsof >/dev/null 2>&1; then
    lsof -iTCP:"$PORT" -sTCP:LISTEN >/dev/null 2>&1 && return 0
  elif command -v netstat >/dev/null 2>&1; then
    netstat -tuln 2>/dev/null | grep -qE ":${PORT}[[:space:]]" && return 0
  fi
  return 1
}

if ! is_server_listening; then
  if command -v node >/dev/null 2>&1 && [ -f "$SCRIPTS_DIR/server.js" ]; then
    nohup node "$SCRIPTS_DIR/server.js" "$PORT" >"$DATA_DIR/server.log" 2>&1 &
  elif command -v python3 >/dev/null 2>&1 && [ -d "$APP_DIR/dist" ]; then
    nohup python3 -m http.server "$PORT" --directory "$APP_DIR/dist" >"$DATA_DIR/server.log" 2>&1 &
  fi

  # Wait up to 6 seconds for the local server to accept connections
  for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
    if is_server_listening; then
      break
    fi
    sleep 0.5
  done
fi

# 1. Prioritize Chromium / Google Chrome / Brave / Edge in standalone Application Window Mode
for BROWSER_BIN in \
  google-chrome-stable \
  google-chrome \
  chromium \
  chromium-browser \
  brave-browser \
  microsoft-edge-stable \
  microsoft-edge \
  /usr/bin/google-chrome-stable \
  /usr/bin/google-chrome \
  /usr/bin/chromium \
  /usr/bin/chromium-browser \
  /snap/bin/chromium; do
  if command -v "$BROWSER_BIN" >/dev/null 2>&1; then
    nohup "$BROWSER_BIN" \
      --app="$APP_URL" \
      --user-data-dir="$BROWSER_DATA" \
      --class="DJDesktopStudio" \
      --no-first-run \
      --no-default-browser-check \
      >/dev/null 2>&1 &
    exit 0
  fi
done

# 2. FydeOS / ChromeOS Crostini host browser bridge (garcon-url-handler) or xdg-open fallback
if command -v garcon-url-handler >/dev/null 2>&1; then
  nohup garcon-url-handler "$APP_URL" >/dev/null 2>&1 &
  exit 0
fi

if command -v xdg-open >/dev/null 2>&1; then
  nohup xdg-open "$APP_URL" >/dev/null 2>&1 &
  exit 0
fi

echo "DJ Desktop Studio is running at: $APP_URL"
exit 0
