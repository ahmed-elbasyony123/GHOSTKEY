use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI32, Ordering};
use std::sync::Arc;

use arti_client::config::onion_service::OnionServiceConfigBuilder;
use arti_client::config::TorClientConfigBuilder;
use arti_client::TorClient;
use futures::StreamExt;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jstring, JNI_TRUE};
use jni::JNIEnv;
use safelog::DisplayRedacted;
use tokio::net::TcpStream;
use tokio::sync::{oneshot, Semaphore};
use tokio_util::compat::FuturesAsyncReadCompatExt;
use tor_cell::relaycell::msg::{Connected, End, EndReason};
use tor_hsservice::handle_rend_requests;
use tor_hsservice::StreamRequest;
use tor_proto::stream::IncomingStreamRequest;
use tor_rtcompat::PreferredRuntime;

const MAX_CONCURRENT_RELAY_STREAMS: usize = 128;

static LIFECYCLE_LOCK: std::sync::Mutex<()> = std::sync::Mutex::new(());
static BOOTSTRAP_PERCENT: AtomicI32 = AtomicI32::new(0);
static ACTIVE_STREAMS: AtomicI32 = AtomicI32::new(0);
static IS_RUNNING: AtomicBool = AtomicBool::new(false);
static IS_STARTING: AtomicBool = AtomicBool::new(false);
static ONION_HOSTNAME: std::sync::Mutex<Option<String>> = std::sync::Mutex::new(None);
static LAST_ERROR: std::sync::Mutex<String> = std::sync::Mutex::new(String::new());
static SHUTDOWN_TX: std::sync::Mutex<Option<oneshot::Sender<()>>> = std::sync::Mutex::new(None);
static DAEMON_HANDLE: std::sync::Mutex<Option<std::thread::JoinHandle<()>>> =
    std::sync::Mutex::new(None);

#[cfg(target_os = "android")]
fn init_logging() {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag("GhostRelay-Arti"),
    );
}

#[cfg(not(target_os = "android"))]
fn init_logging() {}

fn set_last_error(msg: String) {
    if let Ok(mut lock) = LAST_ERROR.lock() {
        *lock = msg;
    }
}

fn get_last_error() -> String {
    LAST_ERROR.lock().map(|l| l.clone()).unwrap_or_default()
}

fn set_onion_hostname(hostname: Option<String>) {
    if let Ok(mut lock) = ONION_HOSTNAME.lock() {
        *lock = hostname;
    }
}

fn get_onion_hostname() -> Option<String> {
    ONION_HOSTNAME.lock().ok().and_then(|l| l.clone())
}

struct ActiveStreamGuard;

impl ActiveStreamGuard {
    fn acquire() -> Self {
        ACTIVE_STREAMS.fetch_add(1, Ordering::Relaxed);
        Self
    }
}

impl Drop for ActiveStreamGuard {
    fn drop(&mut self) {
        ACTIVE_STREAMS.fetch_sub(1, Ordering::Relaxed);
    }
}

fn shred_dir_recursive(dir: &Path) {
    if let Ok(entries) = std::fs::read_dir(dir) {
        for entry in entries.flatten() {
            let path = entry.path();
            if path.is_dir() {
                shred_dir_recursive(&path);
            } else if path.is_file() {
                if let Ok(meta) = std::fs::metadata(&path) {
                    let len = meta.len().min(1024 * 1024) as usize;
                    if len > 0 {
                        if let Ok(mut f) = std::fs::OpenOptions::new().write(true).open(&path) {
                            use std::io::Write;
                            let zeros = vec![0u8; len];
                            let _ = f.write_all(&zeros);
                            let _ = f.sync_all();
                        }
                    }
                }
                let _ = std::fs::remove_file(&path);
            }
        }
    }
    let _ = std::fs::remove_dir_all(dir);
}

fn ephemeral_state_subdir(base_state_dir: &str) -> PathBuf {
    Path::new(base_state_dir).join("ephemeral")
}

fn wipe_ephemeral_keystore(state_dir: &str) {
    wipe_ephemeral_dir_only(state_dir);
}

fn wipe_ephemeral_dir_only(base_state_dir: &str) {
    let eph_dir = ephemeral_state_subdir(base_state_dir);
    if eph_dir.exists() {
        shred_dir_recursive(&eph_dir);
    }
}

struct EphemeralKeystoreGuard {
    state_dir: String,
    persistent: bool,
}

impl Drop for EphemeralKeystoreGuard {
    fn drop(&mut self) {
        if !self.persistent {
            wipe_ephemeral_keystore(&self.state_dir);
        }
    }
}

fn update_hs_status(state: &tor_hsservice::status::State) {
    if state.is_fully_reachable() {
        BOOTSTRAP_PERCENT.store(100, Ordering::Relaxed);
        set_last_error(String::new());
        return;
    }
    let dbg = format!("{:?}", state);
    if dbg.contains("DegradedReachable") {
        BOOTSTRAP_PERCENT.store(100, Ordering::Relaxed);
        set_last_error(String::new());
    } else if dbg.contains("Broken") {
        let msg = "Arti onion service entered Broken state".to_string();
        log::error!("{}", msg);
        set_last_error(msg);
        BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
    } else {
        let current = BOOTSTRAP_PERCENT.load(Ordering::Relaxed);
        if (0..92).contains(&current) {
            BOOTSTRAP_PERCENT.store(92, Ordering::Relaxed);
        }
    }
}

async fn handle_hs_stream(stream_req: StreamRequest, target_port: u16) {
    let allowed = matches!(
        stream_req.request(),
        IncomingStreamRequest::Begin(begin) if begin.port().get() == 80
    );
    if !allowed {
        let _ = stream_req
            .reject(End::new_with_reason(EndReason::CONNECTREFUSED))
            .await;
        return;
    }

    let addr = format!("127.0.0.1:{}", target_port);
    let mut local_tcp = match tokio::time::timeout(
        std::time::Duration::from_secs(10),
        TcpStream::connect(&addr),
    )
    .await
    {
        Ok(Ok(stream)) => stream,
        _ => {
            let _ = stream_req.reject(End::new_misc()).await;
            return;
        }
    };
    let _ = local_tcp.set_nodelay(true);

    let data_stream = match stream_req.accept(Connected::new_empty()).await {
        Ok(s) => s,
        Err(e) => {
            log::warn!("Arti HS stream accept failed: {}", e);
            return;
        }
    };

    let _guard = ActiveStreamGuard::acquire();
    let mut tor_stream = data_stream.compat();
    let _ = tokio::io::copy_bidirectional_with_sizes(
        &mut local_tcp,
        &mut tor_stream,
        32 * 1024,
        32 * 1024,
    )
    .await;
}

async fn run_arti_relay_daemon(
    state_dir: String,
    cache_dir: String,
    target_port: u16,
    persistent: bool,
    ready_tx: std::sync::mpsc::SyncSender<Result<(), String>>,
    mut shutdown_rx: oneshot::Receiver<()>,
) -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
    fn fail_init(msg: String, ready_tx: &std::sync::mpsc::SyncSender<Result<(), String>>) {
        log::error!("{}", msg);
        set_last_error(msg.clone());
        BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
        let _ = ready_tx.send(Err(msg));
        IS_RUNNING.store(false, Ordering::Relaxed);
        IS_STARTING.store(false, Ordering::Relaxed);
    }

    BOOTSTRAP_PERCENT.store(5, Ordering::Relaxed);
    ACTIVE_STREAMS.store(0, Ordering::Relaxed);
    set_last_error(String::new());
    set_onion_hostname(None);

    // Always purge any leftover ephemeral state dir (even when switching to persistent mode)
    wipe_ephemeral_dir_only(&state_dir);
    let effective_state_dir = if persistent {
        state_dir.clone()
    } else {
        let eph = ephemeral_state_subdir(&state_dir);
        let _ = std::fs::create_dir_all(&eph);
        eph.to_string_lossy().into_owned()
    };
    let _keystore_guard = EphemeralKeystoreGuard {
        state_dir: state_dir.clone(),
        persistent,
    };

    let mut config_builder = TorClientConfigBuilder::from_directories(
        PathBuf::from(&effective_state_dir),
        PathBuf::from(&cache_dir),
    );
    config_builder
        .storage()
        .permissions()
        .dangerously_trust_everyone();

    let config = match config_builder.build() {
        Ok(c) => c,
        Err(e) => {
            fail_init(format!("Arti relay config build error: {}", e), &ready_tx);
            return Err(e.into());
        }
    };

    let runtime = match PreferredRuntime::current() {
        Ok(r) => r,
        Err(e) => {
            fail_init(
                format!("Failed to acquire PreferredRuntime: {}", e),
                &ready_tx,
            );
            return Err(e.into());
        }
    };

    let tor_client_builder = TorClient::with_runtime(runtime).config(config);
    let tor_client: Arc<TorClient<PreferredRuntime>> = tokio::select! {
        _ = &mut shutdown_rx => {
            IS_RUNNING.store(false, Ordering::Relaxed);
            IS_STARTING.store(false, Ordering::Relaxed);
            return Ok(());
        }
        res = tor_client_builder.create_unbootstrapped_async() => {
            match res {
                Ok(tc) => tc,
                Err(e) => {
                    fail_init(format!("Arti relay client create error: {}", e), &ready_tx);
                    return Err(e.into());
                }
            }
        }
    };

    IS_RUNNING.store(true, Ordering::Relaxed);
    IS_STARTING.store(false, Ordering::Relaxed);
    let _ = ready_tx.send(Ok(()));

    let mut boot_events = tor_client.bootstrap_events();
    let boot_progress_task = tokio::spawn(async move {
        while let Some(status) = boot_events.next().await {
            let scaled = 5 + ((status.as_frac() * 80.0).round() as i32).clamp(0, 80);
            let current = BOOTSTRAP_PERCENT.load(Ordering::Relaxed);
            if current >= 0 && scaled > current && current < 90 {
                BOOTSTRAP_PERCENT.store(scaled, Ordering::Relaxed);
            }
        }
    });

    tokio::select! {
        _ = &mut shutdown_rx => {
            boot_progress_task.abort();
            IS_RUNNING.store(false, Ordering::Relaxed);
            set_onion_hostname(None);
            BOOTSTRAP_PERCENT.store(0, Ordering::Relaxed);
            if !persistent {
                wipe_ephemeral_keystore(&state_dir);
            }
            return Ok(());
        }
        res = tor_client.bootstrap() => {
            boot_progress_task.abort();
            if let Err(e) = res {
                let err_msg = format!("Arti Tor bootstrap failed: {}", e);
                log::error!("{}", err_msg);
                set_last_error(err_msg);
                BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
                IS_RUNNING.store(false, Ordering::Relaxed);
                if !persistent {
                    wipe_ephemeral_keystore(&state_dir);
                }
                return Err(e.into());
            }
        }
    }

    let hs_config = match OnionServiceConfigBuilder::default()
        .nickname("ghost-relay".parse().map_err(|e| format!("Invalid HS nickname: {}", e))?)
        .build()
    {
        Ok(c) => c,
        Err(e) => {
            let err_msg = format!("OnionServiceConfig build failed: {}", e);
            log::error!("{}", err_msg);
            set_last_error(err_msg);
            BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
            IS_RUNNING.store(false, Ordering::Relaxed);
            return Err(e.into());
        }
    };

    let launch_res = match tor_client.launch_onion_service(hs_config) {
        Ok(Some(pair)) => pair,
        Ok(None) => {
            let err_msg = "Arti onion service is disabled in configuration".to_string();
            log::error!("{}", err_msg);
            set_last_error(err_msg.clone());
            BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
            IS_RUNNING.store(false, Ordering::Relaxed);
            return Err(err_msg.into());
        }
        Err(e) => {
            let err_msg = format!("Failed to launch Arti onion service: {}", e);
            log::error!("{}", err_msg);
            set_last_error(err_msg);
            BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
            IS_RUNNING.store(false, Ordering::Relaxed);
            return Err(e.into());
        }
    };

    let (running_service, rend_requests) = launch_res;
    if let Some(addr) = running_service.onion_address() {
        let host = addr.display_unredacted().to_string();
        log::info!("Arti Tor v3 Onion Service address initialized");
        set_onion_hostname(Some(host));
    }
    BOOTSTRAP_PERCENT.store(90, Ordering::Relaxed);
    update_hs_status(&running_service.status().state());

    let mut hs_status_events = running_service.status_events();
    let status_task = tokio::spawn(async move {
        while let Some(status) = hs_status_events.next().await {
            update_hs_status(&status.state());
        }
    });

    let conn_semaphore = Arc::new(Semaphore::new(MAX_CONCURRENT_RELAY_STREAMS));
    let reject_semaphore = Arc::new(Semaphore::new(32));
    let mut stream_requests = handle_rend_requests(rend_requests);

    loop {
        tokio::select! {
            _ = &mut shutdown_rx => {
                log::info!("Arti relay shutting down on request.");
                break;
            }
            maybe_req = stream_requests.next() => {
                let Some(stream_req) = maybe_req else {
                    log::warn!("Arti onion service request stream ended");
                    break;
                };
                match conn_semaphore.clone().try_acquire_owned() {
                    Ok(permit) => {
                        tokio::spawn(async move {
                            let _permit = permit;
                            handle_hs_stream(stream_req, target_port).await;
                        });
                    }
                    Err(_) => {
                        if let Ok(reject_permit) = reject_semaphore.clone().try_acquire_owned() {
                            tokio::spawn(async move {
                                let _reject_permit = reject_permit;
                                let _ = tokio::time::timeout(
                                    std::time::Duration::from_secs(3),
                                    stream_req.reject(End::new_misc()),
                                )
                                .await;
                            });
                        } else {
                            drop(stream_req);
                        }
                    }
                }
            }
        }
    }

    status_task.abort();
    drop(running_service);

    IS_RUNNING.store(false, Ordering::Relaxed);
    IS_STARTING.store(false, Ordering::Relaxed);
    ACTIVE_STREAMS.store(0, Ordering::Relaxed);
    BOOTSTRAP_PERCENT.store(0, Ordering::Relaxed);
    set_onion_hostname(None);
    if !persistent {
        wipe_ephemeral_keystore(&state_dir);
    }
    let _keystore_guard = EphemeralKeystoreGuard {
        state_dir: state_dir.clone(),
        persistent,
    };

    Ok(())
}

fn stop_and_join_daemon() {
    IS_STARTING.store(false, Ordering::Relaxed);
    IS_RUNNING.store(false, Ordering::Relaxed);
    ACTIVE_STREAMS.store(0, Ordering::Relaxed);
    BOOTSTRAP_PERCENT.store(0, Ordering::Relaxed);
    set_onion_hostname(None);

    if let Ok(mut lock) = SHUTDOWN_TX.lock() {
        if let Some(tx) = lock.take() {
            let _ = tx.send(());
        }
    }
    if let Ok(mut lock) = DAEMON_HANDLE.lock() {
        if let Some(handle) = lock.take() {
            if handle.thread().id() != std::thread::current().id() {
                let _ = handle.join();
            }
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_startRelayNative(
    mut env: JNIEnv,
    _class: JClass,
    j_state_dir: JString,
    j_cache_dir: JString,
    target_port: jint,
    persistent_identity: jboolean,
) -> jint {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let _lifecycle_guard = LIFECYCLE_LOCK.lock().ok();
        init_logging();

        let _ = rustls::crypto::ring::default_provider().install_default();

        if target_port <= 0 || target_port > 65_535 {
            set_last_error(format!("Invalid target loopback port: {}", target_port));
            return -1;
        }
        let target_port_u16 = target_port as u16;
        let persistent = persistent_identity == JNI_TRUE;

        if IS_RUNNING.load(Ordering::Relaxed) || IS_STARTING.load(Ordering::Relaxed) {
            stop_and_join_daemon();
        }

        if IS_STARTING
            .compare_exchange(false, true, Ordering::SeqCst, Ordering::SeqCst)
            .is_err()
        {
            set_last_error("Arti relay startup already in progress".to_string());
            return -1;
        }

        if let Ok(mut lock) = DAEMON_HANDLE.lock() {
            if let Some(handle) = lock.take() {
                if handle.thread().id() != std::thread::current().id() {
                    let _ = handle.join();
                }
            }
        }

        let state_dir: String = match env.get_string(&j_state_dir) {
            Ok(s) => s.into(),
            Err(e) => {
                set_last_error(format!("Invalid state_dir string: {}", e));
                IS_STARTING.store(false, Ordering::Relaxed);
                return -1;
            }
        };
        let cache_dir: String = match env.get_string(&j_cache_dir) {
            Ok(s) => s.into(),
            Err(e) => {
                set_last_error(format!("Invalid cache_dir string: {}", e));
                IS_STARTING.store(false, Ordering::Relaxed);
                return -1;
            }
        };

        let (ready_tx, ready_rx) = std::sync::mpsc::sync_channel::<Result<(), String>>(1);
        let (shutdown_tx, shutdown_rx) = oneshot::channel();

        if let Ok(mut lock) = SHUTDOWN_TX.lock() {
            *lock = Some(shutdown_tx);
        }

        let handle = std::thread::spawn(move || {
            let panic_res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
                let rt = match tokio::runtime::Builder::new_multi_thread()
                    .worker_threads(3)
                    .enable_all()
                    .build()
                {
                    Ok(r) => r,
                    Err(e) => {
                        let msg = format!("Failed to create Tokio runtime: {}", e);
                        log::error!("{}", msg);
                        set_last_error(msg.clone());
                        BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
                        let _ = ready_tx.send(Err(msg));
                        IS_STARTING.store(false, Ordering::Relaxed);
                        return;
                    }
                };

                rt.block_on(async move {
                    if let Err(e) = run_arti_relay_daemon(
                        state_dir,
                        cache_dir,
                        target_port_u16,
                        persistent,
                        ready_tx,
                        shutdown_rx,
                    )
                    .await
                    {
                        log::error!("Arti relay daemon error: {}", e);
                        IS_STARTING.store(false, Ordering::Relaxed);
                        IS_RUNNING.store(false, Ordering::Relaxed);
                    }
                });
            }));

            if let Err(panic_payload) = panic_res {
                let panic_msg = if let Some(s) = panic_payload.downcast_ref::<&str>() {
                    format!("Arti relay thread panicked: {}", s)
                } else if let Some(s) = panic_payload.downcast_ref::<String>() {
                    format!("Arti relay thread panicked: {}", s)
                } else {
                    "Arti relay thread panicked with unknown error".to_string()
                };
                log::error!("{}", panic_msg);
                set_last_error(panic_msg);
                BOOTSTRAP_PERCENT.store(-1, Ordering::Relaxed);
                IS_STARTING.store(false, Ordering::Relaxed);
                IS_RUNNING.store(false, Ordering::Relaxed);
            }
        });

        if let Ok(mut lock) = DAEMON_HANDLE.lock() {
            *lock = Some(handle);
        }

        match ready_rx.recv_timeout(std::time::Duration::from_secs(15)) {
            Ok(Ok(())) => 0,
            Ok(Err(err_msg)) => {
                set_last_error(err_msg);
                stop_and_join_daemon();
                -1
            }
            Err(_) => {
                stop_and_join_daemon();
                if get_last_error().is_empty() {
                    set_last_error("Timed out waiting for Arti relay initialization".to_string());
                }
                -1
            }
        }
    }))
    .unwrap_or_else(|_| {
        set_last_error("Arti startRelayNative panicked".to_string());
        IS_STARTING.store(false, Ordering::Relaxed);
        IS_RUNNING.store(false, Ordering::Relaxed);
        -1
    })
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_getOnionHostnameNative(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let Some(hostname) = get_onion_hostname() else {
            return std::ptr::null_mut();
        };
        if hostname.is_empty() {
            return std::ptr::null_mut();
        }
        match env.new_string(hostname) {
            Ok(s) => s.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_getBootstrapProgressNative(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        BOOTSTRAP_PERCENT.load(Ordering::Relaxed)
    }))
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_getActiveStreamCountNative(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        ACTIVE_STREAMS.load(Ordering::Relaxed)
    }))
    .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_getLastErrorNative(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let err = get_last_error();
        if err.is_empty() {
            return std::ptr::null_mut();
        }
        match env.new_string(err) {
            Ok(s) => s.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_ghostkey_relay_tor_ArtiRelayNative_stopRelayNative(
    _env: JNIEnv,
    _class: JClass,
) {
    let _ = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let _lifecycle_guard = LIFECYCLE_LOCK.lock().ok();
        stop_and_join_daemon();
    }));
}
