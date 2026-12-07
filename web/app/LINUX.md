# DJ Desktop Studio — Native Linux

The native Linux application is built from the Tauri project in `src-tauri`. The `setup.sh` scripts in this repository are the legacy browser/server launcher; they are not the native desktop installer.

## Install the published FydeOS/Linux package

Download the `DJ Desktop Studio Linux` Debian package (`.deb`) from the repository's Linux release, then run this from the directory containing the downloaded file:

```bash
sudo apt install ./dj-desktop_3.14.5_amd64.deb
```

Launch **DJ Desktop** from the Linux applications menu, or run:

```bash
dj-desktop
```

To remove it:

```bash
sudo apt remove dj-desktop
```

## Build locally on Debian/FydeOS x86_64

Install the Tauri system dependencies and Rust first:

```bash
sudo apt update
sudo apt install -y libwebkit2gtk-4.1-dev build-essential curl wget file libxdo-dev libssl-dev libayatana-appindicator3-dev librsvg2-dev
```

Install Rust from the official Rust installer if `cargo` is not available. Then from the repository:

```bash
cd web/app
npm install --include=dev --no-audit --no-fund --package-lock=false
npm run build:linux
```

The Debian package is created under `src-tauri/target/release/bundle/deb/`.

The Linux release targets x86_64/amd64 systems and uses WebKitGTK 4.1, which is provided by Debian 12 and compatible Ubuntu releases.
