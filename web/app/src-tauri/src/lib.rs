use std::{
    env,
    fs::{self, OpenOptions},
    io,
    net::{IpAddr, Ipv4Addr, SocketAddr, TcpListener, TcpStream},
    path::{Path, PathBuf},
    process::{Child, Command, Stdio},
    sync::Mutex,
    thread,
    time::{Duration, Instant},
};

use tauri::{
    webview::WebviewWindowBuilder,
    Manager,
    WebviewUrl,
    WindowEvent,
};

struct BackendProcess(Mutex<Child>);

fn io_error(message: impl Into<String>) -> io::Error {
    io::Error::new(io::ErrorKind::Other, message.into())
}

fn node_is_usable(path: &Path) -> bool {
    let output = match Command::new(path).arg("--version").output() {
        Ok(output) if output.status.success() => output,
        _ => return false,
    };

    let version = String::from_utf8_lossy(&output.stdout);
    let version = version.trim().strip_prefix('v').unwrap_or(version.trim());
    let major = version
        .split('.')
        .next()
        .and_then(|value| value.parse::<u32>().ok());

    matches!(major, Some(major) if major >= 18)
}

fn resolve_node() -> io::Result<PathBuf> {
    let mut candidates = Vec::new();

    if let Some(home) = env::var_os("HOME") {
        candidates.push(
            PathBuf::from(home)
                .join(".local/share/DJ Desktop Studio/runtime/node/bin/node"),
        );
    }

    if let Some(path) = env::var_os("PATH") {
        candidates.extend(env::split_paths(&path).map(|dir| dir.join("node")));
    }

    candidates.push(PathBuf::from("/usr/bin/node"));
    candidates.push(PathBuf::from("/usr/local/bin/node"));

    for candidate in candidates {
        if node_is_usable(&candidate) {
            return Ok(candidate);
        }
    }

    Err(io_error(
        "Node.js 18 or later is required. The Linux package installs it through the system nodejs dependency.",
    ))
}

fn reserve_loopback_port() -> io::Result<u16> {
    let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0))?;
    Ok(listener.local_addr()?.port())
}

fn start_local_server(
    app_dir: &Path,
    node_path: &Path,
    port: u16,
    log_path: &Path,
) -> io::Result<Child> {
    let server_file = app_dir.join("scripts/server.js");
    let frontend_index = app_dir.join("dist/index.html");

    if !server_file.is_file() {
        return Err(io_error(format!(
            "The DJ local API server is missing: {}",
            server_file.display()
        )));
    }
    if !frontend_index.is_file() {
        return Err(io_error(format!(
            "The DJ production interface is missing: {}",
            frontend_index.display()
        )));
    }

    if let Some(parent) = log_path.parent() {
        fs::create_dir_all(parent)?;
    }
    let log = OpenOptions::new()
        .create(true)
        .append(true)
        .open(log_path)?;
    let log_stderr = log.try_clone()?;

    Command::new(node_path)
        .arg(&server_file)
        .arg(port.to_string())
        .current_dir(app_dir)
        .env("DJ_APP_DIR", app_dir)
        .env("PORT", port.to_string())
        .stdin(Stdio::null())
        .stdout(Stdio::from(log))
        .stderr(Stdio::from(log_stderr))
        .spawn()
}

fn wait_for_local_server(child: &mut Child, port: u16) -> io::Result<()> {
    let address = SocketAddr::new(IpAddr::V4(Ipv4Addr::LOCALHOST), port);
    let started = Instant::now();
    let timeout = Duration::from_secs(25);

    loop {
        if TcpStream::connect_timeout(&address, Duration::from_millis(300)).is_ok() {
            return Ok(());
        }

        if let Some(status) = child.try_wait()? {
            return Err(io_error(format!(
                "The DJ local server exited during startup: {status}. See the DJ server log in the application data directory."
            )));
        }

        if started.elapsed() >= timeout {
            let _ = child.kill();
            let _ = child.wait();
            return Err(io_error(
                "The DJ local server did not become ready within 25 seconds.",
            ));
        }

        thread::sleep(Duration::from_millis(150));
    }
}

pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .setup(|app| {
            let resource_dir = app.path().resource_dir()?;
            let bundled_app_dir = resource_dir.join("dj-app");
            let source_app_dir = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("..");
            let app_dir = if bundled_app_dir.join("scripts/server.js").is_file() {
                bundled_app_dir
            } else {
                source_app_dir
            };

            let node_path = resolve_node()?;
            let port = reserve_loopback_port()?;
            let log_path = app.path().app_log_dir()?.join("dj-server.log");
            let mut child = start_local_server(&app_dir, &node_path, port, &log_path)?;
            if let Err(error) = wait_for_local_server(&mut child, port) {
                let _ = child.kill();
                let _ = child.wait();
                return Err(Box::new(error));
            }

            app.manage(BackendProcess(Mutex::new(child)));

            let start_url = format!("http://127.0.0.1:{port}/");
            let parsed_url = start_url.parse().map_err(|error| {
                Box::new(io_error(format!("Invalid local DJ address: {error}")))
                    as Box<dyn std::error::Error>
            })?;

            WebviewWindowBuilder::new(
                app,
                "main",
                WebviewUrl::External(parsed_url),
            )
            .title("DJ Desktop")
            .inner_size(1280.0, 840.0)
            .min_inner_size(960.0, 640.0)
            .center()
            .build()?;

            println!("DJ local server is ready at {start_url}");
            Ok(())
        })
        .on_window_event(|window, event| {
            if window.label() == "main" && matches!(event, WindowEvent::Destroyed) {
                if let Some(backend) = window.app_handle().try_state::<BackendProcess>() {
                    if let Ok(mut child) = backend.0.lock() {
                        let _ = child.kill();
                        let _ = child.wait();
                    }
                }
            }
        })
        .run(tauri::generate_context!())
        .expect("error while running DJ Desktop application");
}
