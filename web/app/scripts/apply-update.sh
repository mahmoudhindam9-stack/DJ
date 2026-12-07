#!/usr/bin/env bash
# DJ Desktop Studio - Self-Contained Update Installer for Linux / FydeOS
set -euo pipefail

PACKAGE_URL=""
APP_DIR=""
TARGET_VERSION=""
SERVER_PID="0"

while [ $# -gt 0 ]; do
  case "$1" in
    --package-url|-PackageUrl)
      PACKAGE_URL="${2:-}"
      shift 2
      ;;
    --app-dir|-AppDir)
      APP_DIR="${2:-}"
      shift 2
      ;;
    --target-version|-TargetVersion)
      TARGET_VERSION="${2:-}"
      shift 2
      ;;
    --server-pid|-ServerPid)
      SERVER_PID="${2:-0}"
      shift 2
      ;;
    *)
      shift
      ;;
  esac
done

if [ -z "$PACKAGE_URL" ] || [ -z "$APP_DIR" ] || [ -z "$TARGET_VERSION" ]; then
  echo "[DJ Desktop] Missing required update arguments." >&2
  exit 1
fi

STAMP="$(date +%Y%m%d-%H%M%S)"
TEMP_ROOT="$(mktemp -d "${TMPDIR:-/tmp}/DJ-Desktop-Update-${STAMP}-XXXXXX")"
DOWNLOADS_DIR="$HOME/Downloads"
ZIP_NAME="DJ-Desktop-PC-v${TARGET_VERSION}.zip"
ZIP_PATH="$DOWNLOADS_DIR/$ZIP_NAME"
PARTIAL_PATH="${ZIP_PATH}.download"
EXTRACT_ROOT="$TEMP_ROOT/package"
BACKUP_DIR="${APP_DIR}.previous-${STAMP}"
APP_MOVED=0

cleanup() {
  rm -f "$PARTIAL_PATH" 2>/dev/null || true
  rm -rf "$TEMP_ROOT" 2>/dev/null || true
}
trap cleanup EXIT

rollback_and_reopen() {
  if [ "$APP_MOVED" -eq 1 ] && [ -d "$BACKUP_DIR" ]; then
    rm -rf "$APP_DIR" 2>/dev/null || true
    mv "$BACKUP_DIR" "$APP_DIR" 2>/dev/null || true
  fi
  if [ -f "$APP_DIR/scripts/run-dj-desktop.sh" ]; then
    chmod +x "$APP_DIR/scripts/run-dj-desktop.sh" 2>/dev/null || true
    nohup /bin/bash "$APP_DIR/scripts/run-dj-desktop.sh" >/dev/null 2>&1 &
  fi
}

verify_extracted_package() {
  local DEST="$1"
  local CANDIDATE_APP="$DEST/app"
  if [ ! -f "$CANDIDATE_APP/package.json" ]; then
    return 1
  fi
  if [ ! -f "$CANDIDATE_APP/dist/index.html" ] || [ ! -f "$CANDIDATE_APP/scripts/server.js" ]; then
    return 1
  fi
  return 0
}

mkdir -p "$DOWNLOADS_DIR" "$EXTRACT_ROOT"

EXTRACT_OK=0
if [ -f "$ZIP_PATH" ]; then
  if command -v unzip >/dev/null 2>&1 && unzip -oq "$ZIP_PATH" -d "$EXTRACT_ROOT" 2>/dev/null; then
    if verify_extracted_package "$EXTRACT_ROOT"; then
      EXTRACT_OK=1
    fi
  elif command -v python3 >/dev/null 2>&1 && python3 -m zipfile -e "$ZIP_PATH" "$EXTRACT_ROOT" 2>/dev/null; then
    if verify_extracted_package "$EXTRACT_ROOT"; then
      EXTRACT_OK=1
    fi
  fi
  if [ "$EXTRACT_OK" -eq 0 ]; then
    rm -rf "$EXTRACT_ROOT"
    mkdir -p "$EXTRACT_ROOT"
    rm -f "$ZIP_PATH"
  fi
fi

if [ "$EXTRACT_OK" -eq 0 ]; then
  echo "[DJ Desktop] Downloading v${TARGET_VERSION}..."
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 -o "$PARTIAL_PATH" "$PACKAGE_URL"
  elif command -v wget >/dev/null 2>&1; then
    wget -qO "$PARTIAL_PATH" "$PACKAGE_URL"
  else
    echo "[DJ Desktop] Neither curl nor wget is available." >&2
    rollback_and_reopen
    exit 1
  fi
  mv -f "$PARTIAL_PATH" "$ZIP_PATH"
  if command -v unzip >/dev/null 2>&1; then
    unzip -oq "$ZIP_PATH" -d "$EXTRACT_ROOT"
  elif command -v python3 >/dev/null 2>&1; then
    python3 -m zipfile -e "$ZIP_PATH" "$EXTRACT_ROOT"
  else
    echo "[DJ Desktop] No zip extractor found." >&2
    rollback_and_reopen
    exit 1
  fi
  if ! verify_extracted_package "$EXTRACT_ROOT"; then
    echo "[DJ Desktop] Downloaded archive failed verification." >&2
    rollback_and_reopen
    exit 1
  fi
fi

if [ "$SERVER_PID" -gt 0 ] 2>/dev/null; then
  for _ in $(seq 1 20); do
    if ! kill -0 "$SERVER_PID" 2>/dev/null; then
      break
    fi
    sleep 0.5
  done
  kill -9 "$SERVER_PID" 2>/dev/null || true
fi

mv "$APP_DIR" "$BACKUP_DIR"
APP_MOVED=1
mv "$EXTRACT_ROOT/app" "$APP_DIR"

# Preserve Linux launcher scripts if the remote zip didn't bundle them yet
for SCRIPT_NAME in run-dj-desktop.sh create-desktop-shortcut.sh apply-update.sh setup-local-music-ai.sh; do
  if [ ! -f "$APP_DIR/scripts/$SCRIPT_NAME" ] && [ -f "$BACKUP_DIR/scripts/$SCRIPT_NAME" ]; then
    cp -f "$BACKUP_DIR/scripts/$SCRIPT_NAME" "$APP_DIR/scripts/$SCRIPT_NAME"
  fi
  chmod +x "$APP_DIR/scripts/$SCRIPT_NAME" 2>/dev/null || true
done

rm -rf "$BACKUP_DIR" 2>/dev/null || true

if [ -f "$APP_DIR/scripts/run-dj-desktop.sh" ]; then
  nohup /bin/bash "$APP_DIR/scripts/run-dj-desktop.sh" >/dev/null 2>&1 &
fi

exit 0
