# DJ Desktop Studio — Native Linux

The Linux package is built from the native Tauri desktop project in `src-tauri`. It opens a desktop window and starts the DJ Node API locally in the background; it does not open a normal browser tab.

## Install on FydeOS Linux (x86_64)

Download the Linux `.deb` package from the repository's **Linux v3.14.5** release, and make sure the downloaded file is visible in **Linux files**.

Run this in the FydeOS Linux Terminal:

```bash
DEB="$(find "$HOME" /mnt/chromeos/MyFiles/Downloads -maxdepth 7 -type f -iname '*DJ*Desktop*amd64.deb' -print -quit 2>/dev/null)"
if [ -z "$DEB" ]; then
  echo "The DJ Desktop .deb file was not found. Move it to Linux files and run this again."
else
  sudo apt install -y "$DEB"
fi
```

Open **DJ Desktop** from the FydeOS launcher, or run:

```bash
dj-desktop
```

The package includes its own Node.js runtime and DJ API/server resources. It does not require the portable Node.js setup used for development.

## Uninstall

```bash
sudo apt remove dj-desktop
```

## Build locally on Debian/FydeOS x86_64

Install the Tauri Linux prerequisites and Rust:

```bash
sudo apt update
sudo apt install -y libwebkit2gtk-4.1-dev build-essential curl wget file libxdo-dev libssl-dev libayatana-appindicator3-dev librsvg2-dev
```

Then from the repository:

```bash
cd web/app
npm install --include=dev --no-audit --no-fund --package-lock=false
npm run build:linux
```

The `build:linux` script copies the active Node.js executable into the app's generated runtime resources before building. The Debian package is created under `src-tauri/target/release/bundle/deb/`.

The package targets `amd64` and uses WebKitGTK 4.1, supported by Debian 12 and compatible Ubuntu releases.
