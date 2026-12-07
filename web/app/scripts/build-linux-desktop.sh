#!/usr/bin/env bash
set -euo pipefail

APP_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NODE_COMMAND="$(command -v node || true)"

if [ -z "$NODE_COMMAND" ]; then
  echo "Node.js 22 is required to build DJ Desktop for Linux." >&2
  exit 1
fi

NODE_REAL="$(readlink -f "$NODE_COMMAND")"
if [ ! -x "$NODE_REAL" ]; then
  echo "Could not resolve the Node.js executable: $NODE_COMMAND" >&2
  exit 1
fi

mkdir -p "$APP_ROOT/node-runtime/bin"
install -m 0755 "$NODE_REAL" "$APP_ROOT/node-runtime/bin/node"
"$APP_ROOT/node-runtime/bin/node" --version

cd "$APP_ROOT"
npx tauri build --bundles deb --verbose
