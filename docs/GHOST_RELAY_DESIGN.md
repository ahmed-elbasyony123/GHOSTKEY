# Phase 4 Design Specification: `Ghost Relay` Android Companion App (`com.ghostkey.relay`)

> **Status:** Implementation-Ready Specification (Phase 3 Output → Phase 4 Execution)  
> **Target Module:** `android/ghost-relay/` (`:ghost-relay` in [`android/settings.gradle.kts`](../android/settings.gradle.kts))  
> **Application ID:** `com.ghostkey.relay` (debug suffix `.debug`)  
> **Contract Compatibility:** 100% Wire Protocol v2 parity with [`server/`](../server/server.js) (`v2.2.0`), [`TorRelayClient.kt`](../android/app/src/main/java/com/ghostkey/app/net/TorRelayClient.kt), and [`RelayImportParser.kt`](../android/app/src/main/java/com/ghostkey/app/net/RelayImportParser.kt).

---

## 1. Purpose & Module Topology

**Ghost Relay** is an ultra-minimal, zero-inspection Android companion application that turns any spare Android 8.0+ device (or temporarily the user's primary phone) into a **private, RAM-only Tor v3 `.onion` blind dead-drop relay**. It eliminates VPS setup, Docker knowledge, and third-party server trust while preserving GhostKey's core security guarantees.

### 1.1 Monorepo & Gradle Integration

In [`android/settings.gradle.kts`](../android/settings.gradle.kts), register the companion module alongside `:app`:

```kotlin
rootProject.name = "GhostKey"
include(":app", ":ghost-relay")
```

```text
android/
├── app/                         # com.ghostkey.app (Existing E2EE Messenger; unchanged binary footprint)
├── ghost-relay/                 # com.ghostkey.relay (New Companion Relay APK)
│   ├── build.gradle.kts         # compileSdk 34, minSdk 26, targetSdk 34, abiFilters("arm64-v8a")
│   ├── proguard-rules.pro       # Strip Log.d/v in release; keep JNI & JSON symbols
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── jniLibs/arm64-v8a/libarti_relay.so   # Built with `--features onion-service` (deleted by F-Droid scandelete)
│       │   └── java/com/ghostkey/relay/
│       │       ├── RelayApplication.kt
│       │       ├── MainActivity.kt
│       │       ├── RelayViewModel.kt
│       │       ├── service/GhostRelayForegroundService.kt
│       │       ├── store/RelayMailboxStore.kt
│       │       ├── server/RelayHttpServer.kt
│       │       ├── server/RelayWebSocketHub.kt
│       │       ├── tor/OnionServiceBackend.kt
│       │       ├── tor/ArtiOnionServiceBackend.kt
│       │       ├── tor/ArtiRelayNative.kt
│       │       ├── tor/OrbotLoopbackBridgeBackend.kt
│       │       ├── tor/LoopbackOnlyBackend.kt
│       │       ├── util/RelayDeepLink.kt
│       │       └── ui/GhostRelayScreen.kt
│       └── test/java/com/ghostkey/relay/            # Wire v2 parity tests mirroring server/test/relay.test.js
├── build.gradle.kts
└── settings.gradle.kts
```

### 1.2 Toolchain, Dependencies & F-Droid Compliance

Aligning directly with [`android/build.gradle.kts`](../android/build.gradle.kts) and [`android/app/build.gradle.kts`](../android/app/build.gradle.kts):

* **Plugins:** AGP `8.5.2`, Kotlin `2.0.0`, `org.jetbrains.kotlin.plugin.compose` `2.0.0`, Java 17.
* **SDK & ABI:** `compileSdk = 34`, `minSdk = 26`, `targetSdk = 34`, `abiFilters += listOf("arm64-v8a")`.
* **Build Hardening:** `isMinifyEnabled = true`, `isShrinkResources = true`, release keystore env pattern identical to `:app` (omitted if env vars are absent so F-Droid can apply its own signature cleanly).
* **Zero Crypto / UI Bloat (FOSS-Only Dependencies):**
  * `androidx.core:core-ktx:1.13.1`, `androidx.lifecycle:lifecycle-runtime-ktx:2.8.4`, `androidx.activity:activity-compose:1.9.1`
  * `androidx.compose:compose-bom:2024.08.00` (`ui`, `ui-graphics`, `material3`, `material-icons-core`)
  * `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1`
  * `com.google.zxing:core:3.5.3` (QR matrix rendering only — **no** CameraX, **no** Bouncy Castle `bcpg`/`bcprov`, **no** Play Services, **no** OkHttp server deps)
  * `testImplementation("junit:junit:4.13.2")`, `testImplementation("org.json:json:20240303")`
* **Separate F-Droid Recipe (`metadata/com.ghostkey.relay.yml`):** Uses `subdir: android/ghost-relay`, `scandelete: [server, android/app/src/main/jniLibs, android/ghost-relay/src/main/jniLibs]`, and compiles `rust/arti-mobile` with `--features onion-service` offline (`--locked --offline`) using Rust `1.92.0` + NDK `r27c`, leaving [`metadata/com.ghostkey.app.yml`](../metadata/com.ghostkey.app.yml) cleanly isolated.

---

## 2. Deployment Modes

```mermaid
flowchart TB
    subgraph Mode1["Mode 1: Spare Device ('3rd Phone') — Primary"]
        direction TB
        AC["AC Charger + Home Wi-Fi"] --> FGS1["GhostRelayForegroundService<br/>(specialUse · START_STICKY)"]
        FGS1 --> WL["PARTIAL_WAKE_LOCK +<br/>WIFI_MODE_FULL_HIGH_PERF"]
        FGS1 --> ART1["ArtiOnionServiceBackend<br/>(Persistent .onion identity)"]
        ART1 --> LOOP1["127.0.0.1:8765 RAM Wire v2"]
        LOOP1 -. "Tor v3 .onion<br/>24/7 Async Delivery" .-> PEERS["User & Trusted Peers<br/>(GhostKey :app)"]
    end

    subgraph Mode2["Mode 2: Same-Device / Ad-Hoc — Secondary"]
        direction TB
        FGS2["GhostRelayForegroundService<br/>(Doze / OEM Sleep Warning Banner)"] --> ART2["Arti / Loopback Backend"]
        ART2 --> DL["1-Tap 'Send to GhostKey'<br/>ACTION_VIEW ghostkey://relay?url=..."]
        DL --> GK["GhostKey :app (Same Device)<br/>ImportRelayDialog → Live Probe"]
    end
```

### 2.1 Spare Device ("3rd Phone") Mode — Primary (Always-On Home Relay)

Designed for any spare or retired Android 8.0+ phone left plugged into wall power on home Wi-Fi:

1. **Foreground Service Type (`specialUse` vs `dataSync`):**
   * Unlike `:app`'s [`TorForegroundService.kt`](../android/app/src/main/java/com/ghostkey/app/service/TorForegroundService.kt), which uses `FOREGROUND_SERVICE_TYPE_DATA_SYNC` and hits Android 15's **6-hour per 24h runtime cap** (`onTimeout`), `GhostRelayForegroundService` declares:
     * `FOREGROUND_SERVICE_SPECIAL_USE` (`android:foregroundServiceType="specialUse"`) with manifest `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="User-controlled Tor v3 blind relay service for asynchronous encrypted messaging" />`
     * `START_STICKY` so the OS restarts the relay automatically if killed under transient resource pressure (restarting cleanly with empty RAM queues and the persisted `.onion` hostname).
2. **Wake & Radio Retention:**
   * Holds `PowerManager.PARTIAL_WAKE_LOCK` (`GhostRelay:RelayCpuLock`) and `WifiManager.WifiLock` (`WifiManager.WIFI_MODE_FULL_HIGH_PERF` on API 29+, mirroring [`WifiDirectEngine.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/WifiDirectEngine.kt#L293-L305)) while active in Spare Device Mode so Tor guard connections and Intro Point circuits do not drop when the screen turns off.
3. **Battery Optimization & OEM Survival Checklist:**
   * Requests `Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and inspects `PowerManager.isIgnoringBatteryOptimizations(packageName)` directly in the UI.
   * Shows an inline actionable OEM tip chip when unexempted or running on Honor/Huawei, Xiaomi, or Samsung (disable auto-manage / lock in recents / allow background activity).
4. **Optional Auto-Start on Boot (`RECEIVE_BOOT_COMPLETED`):**
   * User-togglable **Resume Relay After Reboot** setting (active only in Spare Device Mode with Persistent `.onion` identity enabled) so a brief power outage does not permanently orphan remote peers.
5. **Memory Pressure Protection (`ComponentCallbacks2`):**
   * Implements `onTrimMemory(level)`: at `TRIM_MEMORY_RUNNING_LOW` / `TRIM_MEMORY_RUNNING_CRITICAL`, immediately runs expired GC and evicts oldest **unclaimed** spam drops first while protecting claimed peer mailboxes up to configured ceiling.

### 2.2 Same-Device / Ad-Hoc Mode — Secondary (No Spare Hardware)

Allows a user to run `:ghost-relay` directly on their primary handset during temporary meetups or rapid serverless bootstrapping:

1. **Explicit Availability Banner:** Displays a non-dismissible amber info pill explaining that Android Doze or OEM background killers can pause the `.onion` relay when the screen is off, recommending Spare Device Mode for 24/7 asynchronous delivery.
2. **Power Profile Tuning:** Releases `PARTIAL_WAKE_LOCK` by default (unless user explicitly opts in) while keeping the FGS active for foreground/short-session coordination.
3. **1-Tap `Send to GhostKey` Deep Link:**
   * Manifest `<queries>` declares `com.ghostkey.app` and `com.ghostkey.app.debug`.
   * Tapping **Send** fires `Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))` where `deepLink = "ghostkey://relay?url=${urlEncode(onionUrl)}&name=Ghost%20Relay"`.
   * [`MainActivity.handleIncomingIntent`](../android/app/src/main/java/com/ghostkey/app/MainActivity.kt#L143-L151) routes this straight to `RelayImportParser.isRelayImportIntentUri` → `ImportRelayDialog` → `TorRelayClient.probeRelayEndpoint` → live handshake verification in `:app`.
   * If `:app` is not installed, falls back cleanly to a system Share Sheet / Copy toast.

---

## 3. Shared Wire Protocol v2 Embedded Server Contract

### 3.1 Loopback Network & Transport Engine

* **Strict Binding:** `ServerSocket` binds **only** to `InetAddress.getByName("127.0.0.1")` on preferred port `8765` (falling back to `0` if `8765` is in use). Never binds `0.0.0.0`, Wi-Fi LAN IPs, or cellular interfaces.
* **Pure-Kotlin Bounded HTTP/1.1 + RFC 6455 WebSocket Implementation:**
  * Follows the bounded-reader architecture already proven in [`OfflineAppSharer.kt`](../android/app/src/main/java/com/ghostkey/app/net/share/OfflineAppSharer.kt#L141-L185) using Kotlin `Coroutines` (`Dispatchers.IO`) + Java `ServerSocket`, extended with:
    * Strict header limits (`MAX_HEADER_BYTES = 16 KiB`, `MAX_HEADER_LINES = 64`, `HEADERS_TIMEOUT_MS = 15_000`, `REQUEST_TIMEOUT_MS = 30_000`).
    * Explicit `Content-Length` bounds enforcement before allocation (`Chunked` transfer rejected or bounded to `MAX_BODY_BYTES`).
    * Complete **RFC 6455 WebSocket upgrade & framing**: SHA-1 + Base64 `Sec-WebSocket-Accept`, client-to-server 4-byte unmasking, fragmented frame assembly capped at `WS_MAX_PAYLOAD`, `PING` (`0x9`), `PONG` (`0xA`), `CLOSE` (`0x8`), and serialized per-socket write channel with bounded backpressure.
  * **Why pure Kotlin over Ktor/Netty:** Zero third-party HTTP library dependencies, ~150 KB bytecode overhead, deterministic R8 shrinking, zero reflection/Netty native buffer surprises on low-RAM phones, and zero F-Droid repository additions.

### 3.2 Endpoint & WebSocket Parity Contract

Every endpoint and frame schema matches [`server/lib/httpRoutes.js`](../server/lib/httpRoutes.js), [`server/lib/wsHub.js`](../server/lib/wsHub.js), and [`server/lib/mailboxStore.js`](../server/lib/mailboxStore.js) byte-for-byte on the wire:

#### HTTP Endpoints

| Method & Path | Request Requirements | Auth / Guards | Response Payload & Status Codes |
|:---|:---|:---|:---|
| `GET /api/v2/ping` | None | Reject `Sec-Fetch-Site: cross-site` (`403`) | `200`: `{"status":"ok","timestamp":<epochMs>}` |
| `GET /api/v2/relay-info` | None | Reject `Sec-Fetch-Site: cross-site` (`403`) | `200`: `{"protocol":2,"ramOnly":true,"webUiEnabled":false,"buildSha256":"<64-hex>"}` |
| `POST /api/v2/register` | `Content-Type: application/json`, `{"dropId":"<64-hex>"}`, header `X-Mailbox-Token` | Global rate limit (`60/min` → `429` + `Retry-After`); constant-time `SHA-256("drop:" + token) == dropId`; auth failure lockout | `200`: `{"success":true}` / `400` / `401` / `429` / `503` |
| `POST /api/v2/send` | `Content-Type: application/json`, `{"dropId":"<64-hex>","ciphertext":"<non-empty>","ttlSeconds"?:<num>}` | No readToken required (blind write); TTL clamped `[60, 86400]`, default `3600`; per-drop `30/min` rate limit; queue & RAM caps | `200`: `{"success":true,"messageId":"<uuid>"}` + pushes WS `MESSAGE`; `400`/`413`/`429`/`503` |
| `GET /api/v2/inbox/{dropId}` | `64-hex` `dropId`, header `X-Mailbox-Token` | Constant-time token check; purges expired entries; stops adding page items if `budget + msg.bytes > INBOX_RESPONSE_BYTES` (sets `more=true`) | `200`: `{"dropId":"...","count":n,"more":bool,"messages":[{"id":"...","ciphertext":"...","createdAt":ms,"ttl":ttlMs}]}` |
| `POST /api/v2/ack` | `Content-Type: application/json`, `{"dropId":"<64-hex>","messageIds":[...]}`, header `X-Mailbox-Token` | Constant-time token check; `messageIds` array `<= 1000` strings of `1..100` chars | `200`: `{"success":true,"removed":n}`; decrements `totalBytes` immediately |
| `POST /api/v2/rendezvous` | `Content-Type: application/json`, `{"slotId":"<64-hex>","sealedBlob":"<non-empty>","ttlSeconds"?:<num>}` | Global `60/min` rate limit; `sealedBlob <= 131072` B (`413`); TTL clamped `[60, 900]` (default `300`); `409` if unexpired slot exists | `200`: `{"success":true,"slotId":"...","expiresAt":ms,"ttlSeconds":n}` |
| `GET /api/v2/rendezvous/{slotId}` | `64-hex` `slotId` | **Check `Sec-Fetch-Site: cross-site` → `403` BEFORE claim**; atomic burn-after-reading delete | `200`: `{"sealedBlob":"...","createdAt":ms}` or `404` |
| `GET /*` (non-API) | Any | `webUiEnabled` is strictly `false` | `404`: `{"error":"Web UI disabled on this relay"}` |

#### Security Response Headers (Applied to Every HTTP Response)

Matches `BASE_HEADERS` in [`server/lib/httpRoutes.js`](../server/lib/httpRoutes.js#L8-L15):
* `Cache-Control: no-store, no-cache, must-revalidate, private`
* `Pragma: no-cache`
* `X-Content-Type-Options: nosniff`
* `X-Frame-Options: DENY`
* `Referrer-Policy: no-referrer`
* No `Access-Control-Allow-Origin` and no `Strict-Transport-Security` (`.onion` runs plain HTTP inside Tor's end-to-end encrypted circuit).

#### WebSocket Hub (`WS /api/v2/live`)

* **Upgrade Policy:** Validates `Origin` against `Host` (`403` on mismatch; accepts absent `Origin` for native clients like [`TorRelayClient.kt`](../android/app/src/main/java/com/ghostkey/app/net/TorRelayClient.kt)). Rejects connections beyond `MAX_WS_CLIENTS` (`503`).
* **Auth Timeout:** Closes sockets that do not complete at least one valid `SUBSCRIBE` within `30,000 ms` using close code `4008` (`Subscription timeout`).
* **Client Frames:**
  * `{"type":"SUBSCRIBE","dropId":"...","readToken":"..."}` → validates caps (`MAX_SUBS_PER_SOCKET = 8`, `MAX_SUBSCRIBERS_PER_DROP = 16`) & token → replies `SUBSCRIBED` and streams backlog `MESSAGE` frames respecting `WS_BACKPRESSURE_BYTES`.
  * `{"type":"ACK","dropId":"...","messageIds":[...]}` → requires `dropId` in socket's authenticated `subs` set (`AUTH_FAILED` otherwise) → removes messages and replies `{"type":"ACKED","dropId":"...","removed":n}`.
  * `{"type":"UNSUBSCRIBE","dropId":"..."}` → removes subscription cleanly.
  * `{"type":"PING"}` → replies `{"type":"PONG","timestamp":<epochMs>}`.
* **Heartbeat & Rate Limits:** Server sends RFC 6455 `Ping` every `30,000 ms`, closing unresponsive sockets (`isAlive == false`). Enforces `WS_MAX_MSGS_PER_MIN = 1200` (returning `RATE_LIMITED`, closing `1008` above `2x`).

### 3.3 Mobile-Tuned RAM Caps & Memory Representation

Android devices typically enforce tighter per-process heap budgets than a `512 MiB` Docker container ([`docker-compose.yml`](../docker-compose.yml#L23)). In addition, Java/Kotlin `String` stores ASCII/Base64 OpenPGP armor as **UTF-16 (`2 bytes/char`)**, which would double RAM consumption.

* **UTF-8 `ByteArray` Storage Invariant:** `RelayMailboxStore` stores `ciphertextUtf8: ByteArray` (exact UTF-8 byte length matching `Buffer.byteLength(ciphertext, 'utf8')`) and formats wire JSON directly from `ByteArray` chunks, avoiding 2x heap expansion and reducing GC churn.

| Parameter | Node.js Server Default ([`config.js`](../server/lib/config.js)) | Ghost Relay Mobile Default (`64 MiB` Profile) | High-Memory Profile (`128 MiB` Spare Phone) | Rationale |
|:---|:---|:---|:---|:---|
| `MAX_TOTAL_BYTES` | `512 MiB` | **`64 MiB`** (auto-capped at `<= 25%` of `ActivityManager.memoryClass`) | `128 MiB` | Prevents `OutOfMemoryError` on 2–4 GB RAM spare devices |
| `MAX_UNCLAIMED_BYTES` | `65%` (`332.8 MiB`) | **`65%` (`41.6 MiB`)** | `65%` (`83.2 MiB`) | Reserves `35%` (`22.4 MiB`) strictly for authenticated claimed drops |
| `MAX_BODY_BYTES` / `WS_MAX_PAYLOAD` | `32 MiB` | **`16 MiB`** | `24 MiB` | Covers text, voice notes, photos, and ~10 MiB raw media without OOM |
| `MAX_INFLIGHT_BODY_BYTES` | `128 MiB` | **`32 MiB`** | `48 MiB` | Prevents concurrent uploads from spiking JVM heap above `MAX_TOTAL_BYTES` |
| `MAX_CONCURRENT_BODIES` | `32` | **`8`** | `12` | Bounds simultaneous coroutine body buffers on mobile CPUs |
| `INBOX_RESPONSE_BYTES` / `WS_BACKPRESSURE_BYTES` | `36 MiB` | **`16 MiB`** | `24 MiB` | Matches `MAX_BODY_BYTES`; prevents serialization spike during backlog flush |
| `MAX_ACTIVE_DROPS` | `10,000` | **`1,000`** | `2,000` | Sized for personal / trusted peer groups |
| `MAX_UNCLAIMED_DROPS` | `5,000` | **`500`** | `1,000` | Blocks unauthenticated mailbox spam flooding |
| `MAX_QUEUE_PER_DROP` | `100` | **`100`** | `100` | Preserves per-mailbox parity with Wire v2 |
| `MAX_WS_CLIENTS` | `2,000` | **`128`** | `256` | Bounds FDs and coroutine count on Android |
| `MAX_RENDEZVOUS_SLOTS` / `BYTES` | `2,000` / `128 KiB` | **`200` / `128 KiB`** | `400` / `128 KiB` | Full Quick Pair compatibility in `<= 25 MiB` worst case |
| `GC_INTERVAL_MS` / `CLAIM_IDLE_MS` | `30s` / `3 days` | **`30s` / `3 days`** | `30s` / `3 days` | Matches [`mailboxStore.js`](../server/lib/mailboxStore.js#L242-L258) |

### 3.4 Zero Disk Writes, Zero Payload Logging & Deterministic `buildSha256`

1. **Zero Message Disk Writes:** `RelayMailboxStore`, active subscriptions, auth failure records, and rendezvous slots live strictly in RAM. Stopping the service or tapping **Stop Relay** immediately clears all maps and overwrites `ByteArray` buffers where feasible (`Arrays.fill(bytes, 0)` on ACK/expiry/shutdown).
2. **Zero Payload / Identifier Logging:** Production & debug relay code **must never log** `dropId`, `readToken`, `ciphertext`, `slotId`, `sealedBlob`, or peer connection timestamps. Only aggregate integer metrics and Tor bootstrap progress may appear in diagnostics.
3. **Deterministic `buildSha256`:** A Gradle build task in `android/ghost-relay/build.gradle.kts` hashes the canonical normalized (`\r\n` → `\n`) source files under `store/` and `server/` in sorted lexicographical order (mirroring [`server/lib/buildInfo.js`](../server/lib/buildInfo.js)), embedding the resulting 64-char hex digest into `BuildConfig.RELAY_BUILD_SHA256`. `/api/v2/relay-info` returns this hash so GhostKey `:app` displays verifiable relay code provenance in `ImportRelayDialog` and `RelayTrustCard`.

---

## 4. Tor v3 Hidden Service Transport Architecture (`OnionServiceBackend`)

### 4.1 Clean Backend Interface

```kotlin
sealed class OnionBackendState {
    object Stopped : OnionBackendState()
    data class Bootstrapping(val progressPercent: Int, val backendName: String) : OnionBackendState()
    data class Running(
        val onionUrl: String,            // "http://<56-char>.onion" or "http://127.0.0.1:<port>"
        val localTargetPort: Int,
        val isPersistentIdentity: Boolean,
        val isTorEncrypted: Boolean,
        val backendName: String
    ) : OnionBackendState()
    data class Error(val message: String, val backendName: String) : OnionBackendState()
}

interface OnionServiceBackend {
    val backendId: String
    val state: StateFlow<OnionBackendState>
    suspend fun start(
        context: Context,
        localTargetPort: Int,
        persistentIdentity: Boolean
    ): Result<String>
    suspend fun stop()
    suspend fun rotateOnionIdentity(context: Context): Result<String>
    fun wipe(context: Context)
}
```

```mermaid
flowchart LR
    UI["GhostRelayScreen<br/>(Start/Stop · QR · Telemetry)"] --> FGS["GhostRelayForegroundService"]
    FGS --> HTTP["RelayHttpServer + RelayWebSocketHub<br/>127.0.0.1:8765 (RAM-Only Wire v2)"]
    FGS --> IFACE["OnionServiceBackend"]
    IFACE --> B1["1. ArtiOnionServiceBackend (Primary)<br/>rust/arti-mobile --features onion-service"]
    IFACE --> B2["2. OrbotLoopbackBridgeBackend (Fallback)<br/>External Orbot / Tor Daemon Port 80→8765"]
    IFACE --> B3["3. LoopbackOnlyBackend (Local Debug)<br/>Direct 127.0.0.1:8765 (No Tor)"]
    B1 -->|"Splice Tor DataStream ↔ 127.0.0.1:8765"| HTTP
    B2 -->|"Orbot HS Port 80 → 127.0.0.1:8765"| HTTP
```

### 4.2 Backend 1 (Primary): Embedded Rust `arti-mobile` `tor-hsservice` JNI Bridge

To keep `:app`'s existing `libarti_mobile.so` (`7,133,792` bytes in [`android/app/src/main/jniLibs/arm64-v8a/libarti_mobile.so`](../android/app/src/main/jniLibs/arm64-v8a/libarti_mobile.so)) completely unaffected in binary size and symbols:

1. **Feature-Gated Cargo Extension ([`rust/arti-mobile/Cargo.toml`](../rust/arti-mobile/Cargo.toml)):**
   * Add an opt-in feature (not in `default`):
     ```toml
     [features]
     default = []
     onion-service = ["arti-client/onion-service-service"]
     ```
   * Keep existing [`src/lib.rs`](../rust/arti-mobile/src/lib.rs) untouched for `:app` (`cargo ndk ... build --release --locked --offline` builds `libarti_mobile.so` with zero `tor-hsservice` symbols).
   * Compile the relay library with `--features onion-service` and output/rename to `libarti_relay.so` staged only under `android/ghost-relay/src/main/jniLibs/arm64-v8a/`.
   * **Offline Vendor Sync:** When Phase 4 lands this feature, regenerate `vendor.tar.gz` via `cargo vendor` once so all optional `tor-hsservice` crates are offline-vendored with a single updated SHA-256 shared across CI and both F-Droid recipes.
2. **Rust JNI Bridge (`rust/arti-mobile/src/hs_bridge.rs`, `#[cfg(feature = "onion-service")]`):**
   * Exports `Java_com_ghostkey_relay_tor_ArtiRelayNative_*`:
     * `startRelayNative(stateDir: String, cacheDir: String, targetPort: Int, persistentIdentity: Boolean): Int`
     * `getOnionHostnameNative(): String?` (returns `<56-char>.onion` once `launch_onion_service` initializes identity)
     * `getBootstrapProgressNative(): Int` (`0..100`, or `-1` on fatal error)
     * `getActiveStreamCountNative(): Int`
     * `getLastErrorNative(): String?`
     * `stopRelayNative()`
   * **Storage & Keystore Permissions (`fs-mistrust`):** Configures `config_builder.storage().permissions().dangerously_trust_everyone();` (matching [`src/lib.rs#L237`](../rust/arti-mobile/src/lib.rs#L237)) so `tor-keymgr` keystore reads/writes inside Android's sandbox (`filesDir/arti_relay_state/keystore`) succeed reliably across OEM filesystems. Cleans stale `.lock` files before startup (matching [`ArtiTorManager.kt`](../android/app/src/main/java/com/ghostkey/app/net/ArtiTorManager.kt#L68-L71)).
   * **Persistent vs. Ephemeral `.onion` Identity:**
     * *Persistent Mode (Default in Spare Device Mode):* Uses a stable keystore directory under `filesDir/arti_relay_state` and fixed nickname `"ghost_relay"` so the `.onion` address survives reboots and app restarts.
     * *Ephemeral / Rotate Mode:* On **Rotate `.onion`** or ephemeral toggle, stops Arti, recursively deletes `arti_relay_state/keystore`, and re-launches with a freshly generated Ed25519 v3 onion keypair.
   * **Reverse-Proxy Loop:** Calls `tor_client.launch_onion_service(...)`, accepts `RendRequest` items, accepts incoming `StreamRequest` streams **only for virtual port `80`** (matching [`server/torrc`](../server/torrc#L18), rejecting all other virtual ports), opens `TcpStream::connect(("127.0.0.1", target_port))`, and splices with `tokio::io::copy_bidirectional` bounded by an `AtomicUsize` concurrency semaphore (`MAX_CONCURRENT_HS_STREAMS = 128`).

### 4.3 Backend 2 (Fallback): `OrbotLoopbackBridgeBackend`

* Enables operating Ghost Relay behind an external Tor / Orbot v3 Hidden Service mapping virtual port `80` → `127.0.0.1:8765` (e.g., if an operator specifically wants C Tor's `HiddenServicePoWDefensesEnabled 1` under heavy DoS, or as a resilient fallback if an OEM kernel triggers an Arti `tor-hsservice` issue).
* User provides or reads the configured `<56-char>.onion` hostname from Orbot's Hidden Service bridge UI, while Ghost Relay binds `127.0.0.1:8765` and serves Wire v2 identically.

### 4.4 Backend 3 (Same-Device Testing): `LoopbackOnlyBackend`

* Bypasses Tor completely and emits `http://127.0.0.1:<port>`.
* Designed strictly for same-device QA testing with GhostKey `:app` (already whitelisted by [`RelayImportParser.isLoopbackUrl`](../android/app/src/main/java/com/ghostkey/app/net/RelayImportParser.kt#L91-L94) and [`GhostKeyUtils.sanitizeRelayUrl`](../android/app/src/main/java/com/ghostkey/app/util/GhostKeyUtils.kt#L27-L46)).
* Forces a red warning banner (`LOCAL LOOPBACK TEST MODE — ZERO TOR ANONYMITY`) and cannot be exported with a public `.onion` badge.

---

## 5. Ultra-Minimal Single-Screen Owly UI & Zero-Inspection Telemetry

The UI shares GhostKey's Guardian Nocturne / Porcelain design tokens ([`Color.kt`](../android/app/src/main/java/com/ghostkey/app/ui/theme/Color.kt)) and vector [`OwlyMascot`](../android/app/src/main/java/com/ghostkey/app/ui/components/OwlyMascot.kt) language, adapted strictly to a **single-screen control & telemetry surface**:

```text
+-------------------------------------------------------+
| [Owly Mascot]  Ghost Relay          [Mode Pill v] [☀] |
|                TOR V3 BLIND RELAY                     |
+-------------------------------------------------------+
|  [  ●  START / STOP RELAY  ]   Bootstrapping / Live   |
|  ■■■■■■■■■■■□□□  78%  ·  Embedded Arti v3             |
|  [!] Exempt from battery optimization  [Fix Now ->]   |  <-- Shown only if restricted
+-------------------------------------------------------+
|  YOUR PRIVATE .ONION RELAY                            |
|  +-----------------------+                            |
|  |   [  ZXing QR Code  ] |  ghostkey://relay?url=...  |
|  |                       |                            |
|  +-----------------------+                            |
|  http://7x...56chars...qd.onion                       |
|                                                       |
|  [ Copy ]     [ Send to GhostKey ]     [ Share ]      |
|  (Rotate .onion Identity)                             |
+-------------------------------------------------------+
|  ZERO-INSPECTION TELEMETRY (AGGREGATE ONLY)           |
|  +----------------------+  +----------------------+   |
|  | Tor State            |  | Uptime               |   |
|  | Onion Published      |  | 04:19:42             |   |
|  +----------------------+  +----------------------+   |
|  +----------------------+  +----------------------+   |
|  | Active WebSockets    |  | RAM Queue & Memory   |   |
|  | 3 live               |  | 12 msgs · 1.4/64 MB  |   |
|  +----------------------+  +----------------------+   |
|  Build SHA-256: <RELAY_BUILD_SHA256_PREFIX> [Copy Hash] |
+-------------------------------------------------------+
```

### 5.1 Owly Mood Mapping & Actions

* **`OwlyMood` State Machine:**
  * `CURIOUS`: Relay stopped / idle.
  * `KEYGEN`: Tor bootstrapping (`0..99%`) or publishing v3 descriptor.
  * `VERIFIED`: Tor 100% connected and `.onion` active.
  * `LOCKED`: Startup error or Loopback-only warning state.
* **Three Primary Actions (Directly Under `.onion` & QR):**
  1. **Copy:** Copies `http://<v3>.onion` (or `ghostkey://relay?url=...` via long-press/toggle) to clipboard.
  2. **Send:** 1-tap `ACTION_VIEW` `ghostkey://relay?url=...&name=Ghost%20Relay` deep link targeting GhostKey `:app`.
  3. **Share:** Opens Android `Intent.ACTION_SEND` chooser with `ghostkey://relay?url=...` (and optional `https://www.owly.software/#relay=...` universal link compatible with [`RelayImportParser.parseOwlyUniversalLink`](../android/app/src/main/java/com/ghostkey/app/net/RelayImportParser.kt#L154-L187)).
* **Zero-Inspection Guarantee by Construction:**
  * Telemetry reads **only** atomic aggregate counters (`activeWebSockets`, `queuedMessages`, `queuedDrops`, `rendezvousSlots`, `usedRamBytes`, `maxRamBytes`, `uptimeMs`, `torState`, `buildSha256`).
  * `:ghost-relay` contains **zero** PGP libraries, **zero** message parsers, **zero** contact tables, and **zero** chat screens—making ciphertext inspection structurally impossible even from inside the UI layer.

---

## 6. Security Invariants & Phase 4 Verification Plan

### 6.1 Mandatory Security Invariants

| Invariant | Enforcement Mechanism |
|:---|:---|
| **Loopback-Only Socket Exposure** | `RelayHttpServer` binds strictly `127.0.0.1`; external connections arrive solely through Tor virtual port `80`. |
| **Zero Disk Message Persistence** | Mailboxes & rendezvous slots exist strictly in volatile RAM `ByteArray` maps; wiped on ACK, TTL expiry, stop, or process exit; `android:allowBackup="false"`. |
| **Zero Payload & Identifier Logging** | No `dropId`, `readToken`, `ciphertext`, `slotId`, or `sealedBlob` ever enters `Logcat` or error JSON strings. |
| **Release Screen Anti-Forensics** | `FLAG_SECURE`, `filterTouchesWhenObscured = true`, and `IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS` on `MainActivity` in release builds (matching `:app`). |
| **Constant-Time Auth & Anti-Squatting** | `MessageDigest.isEqual` over UTF-8 bytes of `SHA-256("drop:" + token)` vs `dropId`; 15-failure lockout per `dropId` for `60s`. |
| **Unclaimed Spam Isolation** | Separate `MAX_UNCLAIMED_DROPS` and `65%` `MAX_UNCLAIMED_BYTES` ceilings prevent anonymous `POST /api/v2/send` floods from starving claimed mailboxes. |
| **Cross-Site & Origin Protection** | Rejects `Sec-Fetch-Site: cross-site` (`403`) *before* claiming `/api/v2/rendezvous/{slotId}`; WS upgrade verifies `Origin` host == `Host` header when `Origin` is present. |
| **Zero Web Console Supply-Chain Surface** | `webUiEnabled` hardcoded to `false`; all non-`/api/v2/*` paths return `404`. |
| **Deterministic Binary & Hash Verification** | `BuildConfig.RELAY_BUILD_SHA256` exposed in `/api/v2/relay-info` and verifiable against release source; F-Droid reproducible build without proprietary binaries. |

### 6.2 Phase 4 Verification Plan

1. **JVM Wire Protocol v2 Conformance Suite (`android/ghost-relay/src/test/`):**
   * Port every test scenario from [`server/test/relay.test.js`](../server/test/relay.test.js) to JUnit4 + OkHttp client against `RelayHttpServer` + `RelayWebSocketHub`:
     * Loopback binding, `ping`, `relay-info` (`webUiEnabled == false`, valid 64-hex `buildSha256`).
     * `dropId = SHA-256("drop:" + token)` auth, `401` anti-squatting, ACK deletion & byte-accounting decrement, TTL `[60, 86400]` clamping.
     * Per-drop rate limit (`30/min`), queue cap (`100`), unclaimed bytes isolation (`65%`), `16 MiB` oversize `413` recovery.
     * WebSocket `SUBSCRIBE` backlog + live push, `ACK` auth scoping, `4008` auth timeout, `Origin` mismatch `403`, `WS_MAX_PAYLOAD`, heartbeat timeout.
     * Rendezvous `POST`/`GET` atomic burn-after-reading, `409` duplicate, `Sec-Fetch-Site: cross-site` `403` without burning slot.
2. **Rust Native & Build Size Regression Gate:**
   * `cargo test` in `rust/arti-mobile` both *without* features (`:app` baseline) and *with* `--features onion-service` (`:ghost-relay`).
   * Verify `android/app/src/main/jniLibs/arm64-v8a/libarti_mobile.so` stays at `<= 7.2 MB` (unaffected by `onion-service`), and verify `--locked --offline` build succeeds for both targets using updated `vendor.tar.gz`.
3. **Android Instrumentation & Deep-Link Handshake Tests:**
   * Verify `GhostRelayScreen` `ghostkey://relay?url=...` output parses cleanly via [`RelayImportParser.parse`](../android/app/src/main/java/com/ghostkey/app/net/RelayImportParser.kt#L54) in `:app`.
   * Verify `GhostRelayForegroundService` stays alive across screen-off / Doze maintenance cycles on test devices with battery optimization exempted (`specialUse` FGS, `WakeLock`, `WifiLock`) and cleanly wipes RAM state on Stop.
4. **Live Two-Device Tor v3 E2E Verification:**
   * Device A (Spare Phone running **Ghost Relay** on home Wi-Fi) publishes `.onion` QR → Device B & Device C (running **GhostKey `:app`** on cellular LTE/5G) scan QR → live `/api/v2/relay-info` `buildSha256` match → Quick Pair rendezvous + E2EE text/voice/media round-trip while Device C sleeps and wakes asynchronously.
