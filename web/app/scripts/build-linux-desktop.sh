#!/usr/bin/env bash
set -euo pipefail

APP_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NODE_COMMAND="$(command -v node || true)"

if [ -z "$NODE_COMMAND" ]; then
  echo "Node.js 18 or later is required to build DJ Desktop for Linux." >&2
  exit 1
fi

NODE_VERSION="$("$NODE_COMMAND" --version)"
NODE_MAJOR="$(printf '%s' "$NODE_VERSION" | sed -E 's/^v([0-9]+).*/\1/')"
if ! [[ "$NODE_MAJOR" =~ ^[0-9]+$ ]] || (( NODE_MAJOR < 18 )); then
  echo "Node.js 18 or later is required; found $NODE_VERSION." >&2
  exit 1
fi

# The installed Debian package provides Node.js through its nodejs dependency.
# Do not copy the build runner's large Node executable into the app bundle.
rm -rf "$APP_ROOT/node-runtime"

cd "$APP_ROOT"
npx tauri build --bundles deb --verbose
