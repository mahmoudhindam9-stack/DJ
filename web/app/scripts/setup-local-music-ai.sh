#!/usr/bin/env bash
# DJ Desktop Studio - ACE-Step 1.5 Local Music AI Setup for Linux / FydeOS
set -euo pipefail

DATA_ROOT="${XDG_DATA_HOME:-$HOME/.local/share}/DJ Desktop Studio/AI"
REPO_DIR="$DATA_ROOT/ACE-Step-1.5"
TEMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/ACE-Step-Setup-XXXXXX")"
ZIP_PATH="$TEMP_DIR/ACE-Step-1.5.zip"

cleanup() {
  rm -rf "$TEMP_DIR" 2>/dev/null || true
}
trap cleanup EXIT

echo ""
echo "============================================================"
echo "       DJ DESKTOP - ACE-STEP 1.5 LOCAL MUSIC AI (LINUX)"
echo "============================================================"
echo "First setup needs an internet connection to download runtime/model files."
echo "After the model is downloaded, music generation can run offline."
echo "Keep this terminal window open while the local engine is running."
echo ""

mkdir -p "$DATA_ROOT"
export PATH="$HOME/.local/bin:$HOME/.cargo/bin:$PATH"

if ! command -v uv >/dev/null 2>&1; then
  echo "[1/4] Installing the uv Python manager..."
  if command -v curl >/dev/null 2>&1; then
    curl -LsSf https://astral.sh/uv/install.sh | sh
  elif command -v wget >/dev/null 2>&1; then
    wget -qO- https://astral.sh/uv/install.sh | sh
  else
    echo "Error: curl or wget is required to install uv." >&2
    read -r -p "Press Enter to close..." _ || true
    exit 1
  fi
  export PATH="$HOME/.local/bin:$HOME/.cargo/bin:$PATH"
fi

if [ ! -f "$REPO_DIR/pyproject.toml" ]; then
  echo "[2/4] Downloading ACE-Step 1.5 source from GitHub..."
  if command -v curl >/dev/null 2>&1; then
    curl -fL "https://codeload.github.com/ACE-Step/ACE-Step-1.5/zip/refs/heads/main" -o "$ZIP_PATH"
  else
    wget -qO "$ZIP_PATH" "https://codeload.github.com/ACE-Step/ACE-Step-1.5/zip/refs/heads/main"
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -oq "$ZIP_PATH" -d "$TEMP_DIR"
  else
    python3 -m zipfile -e "$ZIP_PATH" "$TEMP_DIR"
  fi
  rm -rf "$REPO_DIR"
  mv "$TEMP_DIR/ACE-Step-1.5-main" "$REPO_DIR"
else
  echo "[2/4] ACE-Step source is already installed."
fi

cd "$REPO_DIR"
echo "[3/4] Installing Python dependencies (the first run can take a while)..."
uv sync --python 3.11

echo "[4/4] Starting the local API and preparing model weights..."
echo "Local API address: http://127.0.0.1:8001"
uv run --python 3.11 acestep-api
