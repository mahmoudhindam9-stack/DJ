#!/usr/bin/env bash
set -euo pipefail

UPDATES_DIR="${HOME}/.local/share/dj-desktop-studio/updates"
VERSIONS_DIR="${HOME}/.local/share/dj-desktop-studio/versions"
USER_BIN="${HOME}/.local/bin"
USER_APPS="${HOME}/.local/share/applications"
EXPECTED_SHA256="__DJ_PACKAGE_SHA256__"
PACKAGE="${1:-}"

if [[ -z "$PACKAGE" ]]; then
  PACKAGE="$(find "$UPDATES_DIR" -maxdepth 1 -type f -name 'dj-desktop-android-port_*.deb' -printf '%T@ %p\n' 2>/dev/null | sort -nr | head -n1 | cut -d' ' -f2-)"
fi

if [[ -z "$PACKAGE" || ! -f "$PACKAGE" ]]; then
  echo "No downloaded DJ Linux .deb package was found in:"
  echo "  $UPDATES_DIR"
  echo "Pass the package path as the first argument."
  exit 1
fi
command -v dpkg-deb >/dev/null || { echo "dpkg-deb is missing from this Linux container."; exit 1; }

if [[ ! "$PACKAGE" =~ \.deb$ ]]; then
  echo "The selected update is not a Debian package."
  exit 1
fi
ACTUAL_SHA256="$(sha256sum "$PACKAGE" | awk '{print $1}')"
if [[ "$ACTUAL_SHA256" != "$EXPECTED_SHA256" ]]; then
  echo "SHA-256 verification failed. The package was not installed."
  echo "Expected: $EXPECTED_SHA256"
  echo "Actual:   $ACTUAL_SHA256"
  exit 1
fi

VERSION="$(dpkg-deb -f "$PACKAGE" Version)"
if [[ ! "$VERSION" =~ ^[0-9]+(\.[0-9]+)*$ ]]; then
  echo "The package version is not a valid DJ Linux version: $VERSION"
  exit 1
fi

mkdir -p "$VERSIONS_DIR" "$USER_BIN" "$USER_APPS"
STAGING="$VERSIONS_DIR/.bootstrap-$VERSION"
DEST="$VERSIONS_DIR/$VERSION"
rm -rf "$STAGING"
mkdir -p "$STAGING"

echo "Unpacking DJ Linux $VERSION into your user profile (no sudo, no password)..."
dpkg-deb --extract "$PACKAGE" "$STAGING"

LAUNCHER="$(find "$STAGING/opt" -type f -executable -path '*/bin/dj-desktop-android-port' -print -quit 2>/dev/null || true)"
if [[ -z "$LAUNCHER" ]]; then
  LAUNCHER="$(find "$STAGING/opt" -type f -executable -path '*/bin/*' ! -name java ! -name keytool ! -name jpackage -print -quit 2>/dev/null || true)"
fi
if [[ -z "$LAUNCHER" ]]; then
  rm -rf "$STAGING"
  echo "Could not locate the DJ application launcher in the downloaded package."
  exit 1
fi

RELATIVE_LAUNCHER="${LAUNCHER#"$STAGING/"}"
rm -rf "$DEST"
mv "$STAGING" "$DEST"
INSTALLED_LAUNCHER="$DEST/$RELATIVE_LAUNCHER"
[[ -x "$INSTALLED_LAUNCHER" ]] || chmod u+x "$INSTALLED_LAUNCHER"

WRAPPER="$USER_BIN/dj-desktop-android-port"
WRAPPER_TMP="$WRAPPER.tmp"
printf '#!/bin/sh\nexec "%s" "$@"\n' "$INSTALLED_LAUNCHER" > "$WRAPPER_TMP"
chmod u+x "$WRAPPER_TMP"
mv -f "$WRAPPER_TMP" "$WRAPPER"

cat > "$USER_APPS/dj-desktop-android-port.desktop" <<EOF
[Desktop Entry]
Version=1.0
Type=Application
Name=DJ Studio
Comment=DJ Desktop Studio
Exec="$WRAPPER"
TryExec=$WRAPPER
Icon=audio-x-generic
Terminal=false
Categories=AudioVideo;Audio;Player;
StartupNotify=true
EOF

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$USER_APPS" >/dev/null 2>&1 || true
fi

echo
echo "DJ Linux $VERSION is now installed for your user."
echo "No administrator password was required."
if [[ "${DJ_USER_INSTALL_NO_START:-0}" == "1" ]]; then
  echo "User-local installation verified; automatic launch skipped by the test harness."
else
  echo "Starting the new version..."
  nohup "$WRAPPER" >/dev/null 2>&1 &
fi
