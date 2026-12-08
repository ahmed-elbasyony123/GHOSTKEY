# Phase 3 Feasibility Study: Briar-Style Serverless Direct P2P vs. Ghost Relay

> **Status:** Complete (Phase 3 Architecture Gate)  
> **Scope:** Evaluation of adding an **optional** direct client-to-client Tor v3 Onion Service P2P mode on Android **alongside** GhostKey's existing blind dead-drop Wire Protocol v2 relay (which remains intact), short-range offline mesh transports, embedded Rust Arti stack, and F-Droid reproducible build pipeline.  
> **Decision Summary:** **DEFER** embedding direct `.onion` P2P inside `:app` for now (strictly as a future optional opt-in *"Direct Live Session"* transport alongside the relay); **GO** immediately for **Phase 4: Ghost Relay Companion App (`com.ghostkey.relay`)**, keeping the Blind Relay architecture intact.

---

## 1. Executive Summary & Go / No-Go Decision Gate

GhostKey currently achieves metadata-resistant, zero-knowledge messaging through three layers documented in [`ARCHITECTURE.md`](ARCHITECTURE.md):

1. **Client-side E2EE:** Embedded OpenPGP (`Ed25519`/`X25519`, mandatory `SEIPD`/`MDC`, `SUBKEY_BINDING` + `SIGN_DATA`) and `AES-256-GCM` group envelopes padded to `512 B` or `16 KiB` buckets (`WireFormat.kt`), protected by `AntiReplayTracker` and optional signed E2EE delivery receipts.
2. **Tor v3 Client Transport:** Embedded Rust **Arti** (`arti-client = 0.48.0` in [`rust/arti-mobile/Cargo.toml`](../rust/arti-mobile/Cargo.toml), compiled to `libarti_mobile.so` and managed by [`ArtiTorManager.kt`](../android/app/src/main/java/com/ghostkey/app/net/ArtiTorManager.kt)) with [`OrbotPortWatcher.kt`](../android/app/src/main/java/com/ghostkey/app/net/OrbotPortWatcher.kt) fallback.
3. **Blind RAM-Only Dead-Drop Relays + Short-Range Mesh:** Outbound-only connections from mobile clients to a blind Wire Protocol v2 relay (`server/`), supplemented offline by [`LocalLanMesh.kt`](../android/app/src/main/java/com/ghostkey/app/net/LocalLanMesh.kt), [`BleMeshEngine.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/BleMeshEngine.kt), and [`WifiDirectEngine.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/WifiDirectEngine.kt).

Per [`ROADMAP.md` Section 3B](ROADMAP.md), before committing engineering effort to a **Briar-style serverless direct P2P mode** (where every user's phone hosts its own persistent Tor v3 `.onion` Hidden Service and peers connect directly phone-to-phone with zero intermediate server), this study evaluates all four Phase 3 Decision Gate criteria.

### Go / No-Go Decision Gate Matrix

| Gate Criterion | Evaluation Summary | Primary Failure / Friction Point | Risk Level | Gate Verdict |
|:---|:---|:---|:---|:---|
| **1. Android Background Survivability & Battery Cost** | Hosting a 24/7 `.onion` service on a primary phone collides with Android 12–15+ Doze, Standby Buckets, Android 15's 6h/24h `dataSync` FGS cap, and OEM killers (Honor/Xiaomi/Samsung). | Continuous guard TLS + 3-intro-point circuits + `HSDir` refreshes + cellular radio tail-energy drain battery and get frozen in background. | **Critical** | **NO-GO** (for primary handset always-on hosting) |
| **2. Asynchronous / Offline Message Delivery** | Direct `.onion` P2P requires both peers to be simultaneously online and Tor-bootstrapped; carrier handoffs drop rendezvous circuits. | Fails when the recipient's phone is asleep, powered off, or in airplane mode; still requires an asynchronous fallback (standard Blind Relay or Ghost Relay) for offline delivery. | **Critical** | **DEFER / OPT-IN ONLY** (online-only supplement; Blind Relay & Ghost Relay remain required for async delivery) |
| **3. Metadata & Threat-Model Comparison** | Direct `.onion` hosting removes relay `dropId` observation but introduces **silent 24/7 online-presence probing** via `HSDir` descriptors and introduction points, plus 1:1 circuit timing correlation. | Contacts (or anyone holding the `.onion` address) can probe exact sleep/wake & mobility windows without sending a message; group chats explode circuit count. | **High** | **NO-GO** (worse presence privacy for most users) |
| **4. Arti `tor-hsservice` & F-Droid Compliance** | `arti-client 0.48.0` currently enables only `onion-service-client`; `tor-hsservice` is absent from `Cargo.lock`, lacks C Tor PoW parity, stresses Android storage (`fs-mistrust`), and bloats `:app`'s `7.13 MB` `.so`. | Adding `tor-hsservice` unconditionally to `:app` inflates APK size for every user and complicates F-Droid offline Rust vendoring (`vendor.tar.gz`). | **Medium-High** | **CONDITIONAL** (acceptable *only* if isolated in feature-gated `:ghost-relay`) |

### Overall Phase 3 Verdict

* **DEFER (Opt-In Future Mode Only):** Do **not** bundle `tor-hsservice` into the core `:app` APK yet. When revisited post-Phase 4, Briar-style direct `.onion` P2P will be strictly an **optional opt-in transport mode alongside** the existing Blind Relay (never replacing it), targeting simultaneous-online sessions where both peers explicitly accept its battery and presence-probing trade-offs.
* **GO Immediately:** Proceed to **Phase 4: `Ghost Relay` Companion App (`com.ghostkey.relay`)** (detailed in [`GHOST_RELAY_DESIGN.md`](GHOST_RELAY_DESIGN.md)), which adds zero-server asynchronous wide-area delivery on a spare plugged-in Android device (or ad-hoc coordinator phone) alongside standard self-hosted/shared Blind Relays, preserving 100% compatibility with Wire Protocol v2 and GhostKey's existing offline mesh.

---

## 2. Architectural Topology Comparison

```mermaid
flowchart LR
    subgraph Current["A. Blind Dead-Drop Relay / Ghost Relay (Asynchronous)"]
        direction LR
        A1["Alice Phone<br/>(Arti Client Only)"] -->|"Outbound Tor Circuit<br/>POST /api/v2/send"| R1["Blind Relay / Ghost Relay<br/>(.onion v3 · 127.0.0.1 RAM)"]
        R1 -->|"WS Push or Poll<br/>when Bob wakes"| B1["Bob Phone<br/>(Arti Client Only)"]
    end

    subgraph DirectP2P["B. Briar-Style Direct .onion P2P (Synchronous Tor)"]
        direction LR
        A2["Alice Phone<br/>(Arti Client + tor-hsservice)<br/>a...onion"] <-->|"6-Hop Rendezvous<br/>Requires BOTH online"| B2["Bob Phone<br/>(Arti Client + tor-hsservice)<br/>b...onion"]
    end

    subgraph ShortRange["C. GhostKey Existing Offline Mesh (Proximity)"]
        direction LR
        A3["Alice Phone"] <-->|"LocalLanMesh (UDP/TCP 8766)<br/>BleMeshEngine (GATT TTL<=7)<br/>WifiDirectEngine (P2P)"| B3["Bob Phone"]
    end
```

---

## 3. Criterion 1: Android Background Survivability & Battery Cost

### 3.1 Platform Constraints in GhostKey's Target Range (`minSdk 26`, `targetSdk 34`, Android 12–15+)

Per [`android/app/build.gradle.kts`](../android/app/build.gradle.kts), GhostKey targets API 34 (`compileSdk = 34`, `targetSdk = 34`, `minSdk = 26`). Its existing keep-alive mechanism in [`TorForegroundService.kt`](../android/app/src/main/java/com/ghostkey/app/service/TorForegroundService.kt) and [`AndroidManifest.xml`](../android/app/src/main/AndroidManifest.xml) already exposes the exact OS limits any background Tor service encounters:

1. **Android 6–15+ Doze & App Standby Buckets:**
   * GhostKey intentionally avoids Google Play Services / FCM (`Strings.kt`: *"Delivers messages without Google Play Services"*). Without high-priority FCM wakeups, idle devices enter Deep Doze, suspending background network access, `AlarmManager` timers, and long-lived sockets outside short maintenance windows unless the app holds an active Foreground Service (FGS) and user-granted battery exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
2. **Android 12 (API 31) Background FGS Launch Restrictions:**
   * Apps cannot start foreground services from the background (e.g., after network recovery or boot broadcasts) except under narrow exemptions such as active battery-optimization whitelisting.
3. **Android 14 (API 34) & Android 15 (API 35) `dataSync` FGS 6-Hour Cap:**
   * [`TorForegroundService.kt`](../android/app/src/main/java/com/ghostkey/app/service/TorForegroundService.kt#L47-L70) currently declares `FOREGROUND_SERVICE_TYPE_DATA_SYNC` (`START_NOT_STICKY`) and explicitly implements `onTimeout(startId)` because Android 14+/15 enforces runtime timeouts.
   * On **Android 15 (API 35)**, `dataSync` foreground services are strictly limited to **6 hours total within a 24-hour rolling window**, after which the OS fires `onTimeout` and forces termination (throwing a fatal `RemoteServiceException` if `stopSelf()` is not called). A primary messaging app using `dataSync` **cannot legally stay reachable 24/7** as an `.onion` server on Android 15+.
   * Conversely, a dedicated companion relay app (`Ghost Relay`) installed on a spare device can use `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` (with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`), `START_STICKY`, and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with explicit user consent.
4. **Aggressive OEM Background Killers:**
   * **Honor / Huawei (MagicOS / EMUI):** System PowerGenie / App Launch auto-management terminates background native sockets and kills FGS processes unless the user manually disables *Manage automatically* and enables *Run in background*.
   * **Xiaomi (MIUI / HyperOS):** Default *Battery Saver* freezes background network sockets after ~10 minutes of screen-off time; reliable operation requires toggling *No restrictions* plus enabling *Autostart*.
   * **Samsung (One UI):** *Sleeping / Deep Sleeping Apps* throttles background wakeups unless added to *Never auto sleeping apps*; Wi-Fi power-saving mode drops idle TCP streams unless holding a `WifiLock`.
   * **Pixel / AOSP:** Enforces Standby Buckets (`ACTIVE`, `WORKING_SET`, `FREQUENT`, `RARE`, `RESTRICTED`) and Adaptive Battery, aggressively restricting background CPU/network for apps not interactively opened.

### 3.2 Persistent `.onion` Hosting vs. Client-Only Arti Polling/WebSocket

| Dimension | Client-Only Arti (Current `:app` Model) | Persistent `.onion` Hosting on Handset (Direct P2P) |
|:---|:---|:---|
| **Tor Circuits Maintained When Idle** | **0–1**: Client can close or idle-suspend when screen is off (`TorForegroundService` is off by default in `:app`) and reconnect on resume via `TorConnectionCoordinator.ensureConnectedOnResume()`. | **Minimum 3+ persistent circuits**: At least 3 long-lived circuits to **Introduction Points**, plus directory consensus refreshes and periodic **Rendezvous** circuits per peer check. |
| **Directory / Descriptor Traffic** | Downloads consensus/microdescriptors on startup and periodic cache expiry only. | Must generate, sign, and **upload v3 Onion Service Descriptors** to 6 `HSDir` nodes per time period and whenever any Introduction Point rotates or drops. |
| **Network Handoff Recovery** | Outbound WebSocket/HTTP reconnects via [`Backoff.kt`](../android/app/src/main/java/com/ghostkey/app/net/Backoff.kt) (`25s` handshake watchdog in [`TorRelayClient.kt`](../android/app/src/main/java/com/ghostkey/app/net/TorRelayClient.kt#L784-L798)); missed messages wait safely on the relay. | Wi-Fi ↔ LTE handoff breaks all 3 Intro Point circuits + guard TLS connections; device must rebuild guards, pick new Intro Points, upload a new descriptor, and wait for `HSDir` propagation before peers can reach it again. |
| **Cellular Radio & Wakeup Overhead** | Wakeups occur only during active chat or periodic inbox polling (`GET /api/v2/inbox/{dropId}`). | Keepalives across 3 Intro Point circuits plus descriptor republishing trigger frequent cellular modem transitions (`IDLE` → `RRC_CONNECTED` + tail-energy decay), driving continuous background battery drain. |
| **DoS / Battery Exhaustion Surface** | Blind relay absorbs connection floods; handset only reads its authenticated `dropId`. | Anyone who knows the user's `.onion` address can flood `INTRODUCE1` cells, forcing the phone's CPU and radio to build rendezvous circuits unless PoW defenses are enabled and tuned. |

**Criterion 1 Finding:** Running a persistent Tor v3 Onion Service on a user's primary daily-carry phone introduces unacceptable battery drain and suffers frequent silent unreachability on Honor, Xiaomi, Samsung, and Android 15+ devices.

---

## 4. Criterion 2: Asynchronous / Offline Message Delivery

### 4.1 The Simultaneous-Online Constraint & Carrier Handoffs

In a pure direct `.onion`-to-`.onion` architecture:
1. Alice can only transmit a message to Bob if **both phones are simultaneously awake, connected to the internet, bootstrapped into Tor, and holding healthy circuits** at the moment of rendezvous (`Alice → Guard → Middle → Bob's Intro Point`, then `Bob → Rendezvous` and `Alice → Rendezvous`).
2. If Bob's phone enters a subway dead zone, switches from home Wi-Fi to cellular `rmnet` CGNAT, enters Doze, or is powered off overnight, **delivery fails immediately**.
3. Attempting to compensate without a relay forces Alice's phone to keep an unencrypted-transport retry queue in RAM (or disk, violating GhostKey's volatile RAM anti-forensics posture) and continuously probe Bob's `.onion` until both devices happen to overlap online. If Alice turns off her phone before Bob turns his on, messages still stall indefinitely.

By contrast, GhostKey's Wire Protocol v2 (`POST /api/v2/send`, `GET /api/v2/inbox/{dropId}`, `POST /api/v2/ack` in [`server/lib/httpRoutes.js`](../server/lib/httpRoutes.js)) is **inherently asynchronous and circuit-tolerant**:
* Ciphertexts wait in volatile RAM on the relay up to `ttlSeconds` (`[60, 86400]`, default `3600` in [`server/lib/config.js`](../server/lib/config.js#L28-L30)).
* Messages are removed **only** upon explicit client ACK (`POST /api/v2/ack` or WebSocket `ACK` in [`TorRelayClient.kt`](../android/app/src/main/java/com/ghostkey/app/net/TorRelayClient.kt#L686-L705)), surviving arbitrary Tor circuit drops and mobile IP changes.

### 4.2 The Briar Precedent (*Briar Mailbox*)

Briar itself provides the strongest real-world empirical proof against pure relay-less P2P on mobile phones:
* Despite being built from inception around direct Tor `.onion` P2P + Bluetooth/Wi-Fi sync, Briar users regularly experienced missed/delayed messages whenever both phones were not online at the exact same time.
* Briar was forced to create **Briar Mailbox** — a separate companion Android app installed on a spare device left at home on Wi-Fi and AC power — acting as an asynchronous `.onion` pickup/drop-off point.

GhostKey already has the right protocol for this exact model! A spare Android phone running **Ghost Relay** (`com.ghostkey.relay`) behind a Tor v3 `.onion` service gives GhostKey users the *Briar Mailbox* capability **with zero protocol changes** to `TorRelayClient.kt` or `WireFormat.kt`.

### 4.3 Complementary Transport Matrix (Existing Offline Mesh + Ghost Relay)

GhostKey already implements three short-range offline transports inside [`GhostTransport.kt`](../android/app/src/main/java/com/ghostkey/app/net/GhostTransport.kt). Evaluating how they fit with **Ghost Relay** shows clean complementarity with no redundancy:

| Transport Layer (Repo Component) | Range & Topology | Works When Recipient Phone Is Asleep / Miles Away? | Max Payload / Constraints Observed in Code | Role in Zero-Server Stack |
|:---|:---|:---|:---|:---|
| **`LocalLanMesh`** ([`LocalLanMesh.kt`](../android/app/src/main/java/com/ghostkey/app/net/LocalLanMesh.kt)) | Same Wi-Fi / Hotspot subnet (`UDP`/`TCP 8766`) | Same LAN only; must be running simultaneously | `MAX_LINE_LENGTH = 4 MB`; ephemeral UDP beacon (`ephemeralNodeId`) + authenticated TCP peer exchange; excludes `tun`/`tap`/`rmnet`/`ccmni` | Fast zero-internet local chat & media on shared Wi-Fi/hotspot |
| **`BleMeshEngine`** ([`BleMeshEngine.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/BleMeshEngine.kt), [`MeshPacket.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/MeshPacket.kt)) | Nearby BLE peers, multi-hop (`MAX_TTL_HOPS = 7`) | Store-and-forward up to **`15 min`** (`96` packets) across nearby hops; cannot cross WAN | ATT MTU `517`; `180 B × 256 = 46,080 B` (~45 KiB) max packet; `12s` scan / `6s` idle duty cycle; Ed25519 ephemeral signatures | Short-range blackout / protest / multi-hop text & small payloads |
| **`WifiDirectEngine`** ([`WifiDirectEngine.kt`](../android/app/src/main/java/com/ghostkey/app/net/mesh/WifiDirectEngine.kt)) + [`OfflineAppSharer.kt`](../android/app/src/main/java/com/ghostkey/app/net/share/OfflineAppSharer.kt) | Direct Wi-Fi P2P (`DIRECT-XX-Ghost`, `192.168.49.1`, HTTP `8787`) | Local proximity only; holds `WIFI_MODE_FULL_HIGH_PERF` lock | Routerless peer link + WPA QR (`WIFI:T:WPA;...`) | Zero-internet APK distribution & high-bandwidth LAN bootstrap |
| **Ghost Relay** (`com.ghostkey.relay` — Phase 4) | **Global WAN via Tor v3 `.onion`** | **Yes** — 24/7 asynchronous dead-drop up to `MAX_TTL_S = 86400` (24h) | Up to `16–32 MiB` E2EE media/messages in RAM; supports 5-min `/api/v2/rendezvous` Quick Pair slots | **Asynchronous wide-area store-and-forward without any VPS or cloud server** |

**Criterion 2 Finding:** Neither direct `.onion` P2P nor local BLE/Wi-Fi mesh solves asynchronous wide-area delivery when Alice and Bob are geographically separated and offline at different times. Only a persistent dead-drop (self-hosted VPS/homelab OR **Ghost Relay** on a spare device) solves this cleanly.

---

## 5. Criterion 3: Metadata & Threat-Model Comparison

A common misconception is that removing a blind relay strictly improves metadata privacy. In Tor v3 systems, **hosting an `.onion` service on a user's personal handset shifts metadata from a single blind mailbox operator onto the global Tor directory layer and every peer in the user's contact graph.**

### 5.1 Threat-Model & Metadata Exposure Matrix

| Adversary / Exposure Vector | Blind Dead-Drop Relay + Phase 1 Hardening (Incl. Self-Hosted / Ghost Relay) | Direct Client-to-Client `.onion` P2P (Briar-Style) |
|:---|:---|:---|
| **1. Online-Presence Probing by Peers or Leaked Contact** | **Immune to silent HS probing.** Handsets never host an `.onion` service or publish descriptors. Neither contacts nor third parties can probe whether Bob's phone is powered on, awake, or asleep in Tor. *(Bob optionally controls `TYPE_RECEIPT` in `WireFormat.kt`.)* | **High Exposure.** Any peer holding Bob's `.onion` (or any adversary who obtains it via device seizure or introduction) can fetch Bob's `HSDir` descriptor and send `INTRODUCE1` probes 24/7—mapping exact wake/sleep cycles, timezone, and travel blackouts without triggering any chat UI alert. *(Even with x25519 client auth, all authorized contacts can probe silently.)* |
| **2. `HSDir` Descriptor Publication Frequency** | **Zero from user phones.** Only the shared/private relay (e.g., stationary spare phone at home Wi-Fi or Docker host) publishes a descriptor. | **Continuous from every handset.** Each phone publishes signed v3 descriptors across `HSDir` hash rings periodically and after every cellular/Wi-Fi IP drop. Local ISP/Guard observers can fingerprint HS publication bursts synced to screen-wake/mobility events. |
| **3. Circuit Build & Timing Correlation** | **Time-decoupled for async messages.** Alice's `POST /api/v2/send` and Bob's later `GET /api/v2/inbox` are separated by seconds to hours. Using `splitRoutingEnabled` + `backupServerBaseUrl` (`TorRelayClient.kt`) further splits visibility across independent relays. | **Tightly coupled for every live delivery.** Alice's rendezvous circuit and Bob's rendezvous circuit must overlap within the exact same second for every single message, aiding global passive traffic correlation. |
| **4. What the Relay / Infrastructure Sees** | Relay observes: `dropId` (`SHA-256("drop:" + readToken)`), ciphertext bucket size (`512 B` / `16 KiB` padded), send/poll timestamps, and active WebSocket subscription count. **Mitigations:** `GK_SERVE_WEB_UI=0`, `AntiReplayTracker`, E2EE receipts, `buildSha256` verification, or running your own **Ghost Relay** where you own the RAM. | No relay observes `dropId` groupings; however, Tor `HSDir` nodes observe blinded key query rates for each user's `.onion`, and Introduction Points observe rendezvous load per personal `.onion` identity. |
| **5. Contact Graph & Group Scaling** | Group chats share **one** random `groupDropId` + `AES-256-GCM` key ([`WireFormat.kt`](../android/app/src/main/java/com/ghostkey/app/crypto/WireFormat.kt#L237-L267)). Even a 20-member group costs 1 WebSocket subscription per client and exposes zero member `.onion` addresses to peers. | Requires $N-1$ pairwise `.onion` connections per member or store-and-forward gossip across phones, leaking peer online status to all group members and multiplying battery/circuit load. |
| **6. `INTRODUCE2` / Connection Flood DoS** | Relay enforces strict bounds (`30 msg/min/dropId`, `100` queue cap, unclaimed RAM cap, `HiddenServicePoWDefensesEnabled 1` in `server/torrc`). Handset CPU/battery are completely shielded. | Target handset bears full `INTRODUCE2` circuit-build CPU/radio drain unless PoW defenses are enabled and work reliably on mobile Arti. |

**Criterion 3 Finding:** Direct `.onion` P2P eliminates relay `dropId` metadata at the cost of **exposing every user's live online/offline presence to silent probing** and degrading group/timing unlinkability. Running a private **Ghost Relay** (or self-hosted Docker relay with `GK_SERVE_WEB_UI=0`) preserves handset presence invisibility while removing third-party server trust.

---

## 6. Criterion 4: Arti `tor-hsservice` & F-Droid Reproducible Build Compliance

### 6.1 Exact Baseline in `rust/arti-mobile`

Inspection of [`rust/arti-mobile/Cargo.toml`](../rust/arti-mobile/Cargo.toml), [`rust/arti-mobile/Cargo.lock`](../rust/arti-mobile/Cargo.lock), and [`rust/arti-mobile/src/lib.rs`](../rust/arti-mobile/src/lib.rs) establishes the exact current state:

* **Current `Cargo.toml` dependencies:**
  * `arti-client = { version = "0.48.0", default-features = false, features = ["tokio", "rustls", "onion-service-client", "compression"] }`
  * `tor-rtcompat = { version = "0.48.0", default-features = false, features = ["tokio", "rustls"] }`
  * `rustls = "0.23"` (`ring`), `rusqlite = "0.40"` (`bundled`), `tokio = "1"`, `jni = "0.21"`.
  * `[profile.release]`: `opt-level = "s"`, `lto = true`, `codegen-units = 1`, `panic = "abort"`, `strip = "symbols"`.
* **Current `Cargo.lock` & Binary Footprint:**
  * `Cargo.lock` resolves `arti-client 0.48.0`, `tor-hsclient`, `tor-hscrypto`, `tor-keymgr 0.48.0`, and `fs-mistrust`, and does **not** include `tor-hsservice` or `tor-hsrproxy`.
  * The compiled `arm64-v8a` shared library at [`android/app/src/main/jniLibs/arm64-v8a/libarti_mobile.so`](../android/app/src/main/jniLibs/arm64-v8a/libarti_mobile.so) is **`7,133,792` bytes (`~6.80 MiB`)**.

### 6.2 `tor-hsservice` API Maturity, `keymgr`, and `fs-mistrust` on Android

1. **Reverse Proxy & API Wiring (`onion-service-service`):**
   * Enabling `arti-client/onion-service-service` brings in `tor-hsservice` (and optionally `tor-hsrproxy`). Unlike `arti-mobile`'s existing inbound SOCKS5 proxy ([`lib.rs`](../rust/arti-mobile/src/lib.rs#L174-L212)), hosting an `.onion` service requires calling `TorClient::launch_onion_service(OnionServiceConfig)`, consuming the `RendRequest` stream, calling `accept()` to obtain incoming `StreamRequest`s, filtering to virtual port `80` (matching `HiddenServicePort 80 127.0.0.1:8765` in [`server/torrc`](../server/torrc#L18)), and splicing each `DataStream` to `127.0.0.1:<relayPort>`.
   * **PoW Anti-DoS Gap vs. C Tor:** [`server/torrc`](../server/torrc#L29) relies on `HiddenServicePoWDefensesEnabled 1` (`equix` client puzzles) for production DoS defense. While Arti `0.48.0` has made major strides in Onion Service server support, C Tor's `tor` daemon remains more battle-tested for long-running PoW-hardened hidden services, motivating a clean **`OnionServiceBackend` abstraction** in Ghost Relay (embedded Arti `tor-hsservice` primary, with Orbot / local Tor daemon bridge fallback).
2. **Android Storage & `fs-mistrust` / `tor-keymgr`:**
   * [`rust/arti-mobile/src/lib.rs#L237`](../rust/arti-mobile/src/lib.rs#L237) explicitly disables strict POSIX permission checks via:
     `config_builder.storage().permissions().dangerously_trust_everyone();`
     because Android's `/data/data/<pkg>/files` mount ownership, parent traversal rules, and SELinux labels trigger `fs-mistrust` failures.
   * `tor-hsservice` relies on `tor-keymgr` (`CtorKeystore` / `ArtiNativeKeystore`) under `state_dir/keystore/` to store the `.onion` v3 identity (`KS_hs_id`) and blinded signing keys (`KS_hs_blind_id`). On Android, keystore configuration must explicitly inherit the `dangerously_trust_everyone()` mistrust posture, handle stale `.lock` cleanup after OEM process kills (matching [`ArtiTorManager.kt`](../android/app/src/main/java/com/ghostkey/app/net/ArtiTorManager.kt#L68-L71)), and differentiate **Persistent `.onion` Mode** (Spare Device) vs. **Ephemeral `.onion` Mode** (wipe keystore on Stop).
3. **Native `.so` Size Impact:**
   * Compiling `tor-hsservice`, descriptor serialization/signing, keymgr keystore backends, and optional `hs-pow` into `libarti_mobile.so` adds substantial new codegen even under `opt-level = "s"` + `lto = true` (typically on the order of `+1.2–2.5 MiB` on top of the current `~6.80 MiB` (`7,133,792` bytes) `arm64-v8a` `.so`, requiring verification during Phase 4 build profiling).
   * Bundling `tor-hsservice` unconditionally inside `:app` penalizes **100% of messaging users** with extra binary size and attack surface even though most users connect to a relay or spare Ghost Relay. Feature-gating `onion-service` inside `rust/arti-mobile` keeps `:app` at `7,133,792` bytes while enabling `tor-hsservice` exclusively for `:ghost-relay`.

### 6.3 F-Droid Reproducible Build & Offline Rust Vendoring Constraints

Per [`metadata/com.ghostkey.app.yml`](../metadata/com.ghostkey.app.yml) and [`.github/workflows/build-apk.yml`](../.github/workflows/build-apk.yml):
* F-Droid enforces `scandelete: [server, android/app/src/main/jniLibs]` and compiles in an **isolated, network-free VM** using:
  * Rust `1.92.0` (`aarch64-linux-android`), Android NDK `r27c`
  * Deterministic `SOURCE_DATE_EPOCH=$(git log -1 --format=%ct)` and `RUSTFLAGS="--remap-path-prefix=..."`
  * `cargo build ... --locked --offline` against a pre-staged, SHA-256-verified `vendor.tar.gz` at `$HOME/.cache/ghostkey/vendor`.
* **Compliance Impact:**
  1. **Zero proprietary dependencies:** Neither `:app` nor `:ghost-relay` may introduce GMS, Play Services, or non-FOSS Maven/Cargo crates.
  2. **Vendor archive synchronization:** Even if `onion-service` is an optional Cargo feature (`default = []`), adding new dependencies to `rust/arti-mobile/Cargo.toml` updates `Cargo.lock`, so `vendor.tar.gz` (and its SHA-256 hash in CI + F-Droid metadata) **must be regenerated** via `cargo vendor` before any release that turns on the feature.
  3. **Separate Module Cleanliness:** Placing Ghost Relay in `android/ghost-relay/` (`com.ghostkey.relay`) lets `metadata/com.ghostkey.app.yml` stay untouched and allows a dedicated `metadata/com.ghostkey.relay.yml` F-Droid recipe (`subdir: android/ghost-relay`) built from the same monorepo.

---

## 7. Final Decision Gate Recommendation

Based on Criteria 1–4 above:

1. **Proceed Immediately with Phase 4 — `Ghost Relay` Companion App (`android/ghost-relay/`, `com.ghostkey.relay`):**
   * Delivers true zero-server, zero-VPS private `.onion` infrastructure using any spare Android 8.0+ device (or ad-hoc coordinator phone).
   * Solves asynchronous WAN delivery natively using GhostKey's existing Wire Protocol v2 (`/api/v2/*` + `/api/v2/live`), seamlessly matching `:app`'s `RelayImportParser` (`ghostkey://relay?url=...`), `ImportRelayDialog`, and `buildSha256` verification without bloating `:app`.
   * Preserves handset battery life and protects users from silent `HSDir`/Intro-Point online-presence probing.
2. **Defer Optional Direct `.onion` P2P Mode (`tor-hsservice` inside `:app`) to Post-Phase 4:**
   * The existing Blind Relay stays completely intact as GhostKey's core asynchronous transport; any future Direct `.onion` P2P support will be added strictly as an **optional opt-in mode alongside** the relay and **Ghost Relay**.
   * Continue using GhostKey's existing [`LocalLanMesh`](../android/app/src/main/java/com/ghostkey/app/net/LocalLanMesh.kt), [`BleMeshEngine`](../android/app/src/main/java/com/ghostkey/app/net/mesh/BleMeshEngine.kt), and [`WifiDirectEngine`](../android/app/src/main/java/com/ghostkey/app/net/mesh/WifiDirectEngine.kt) for zero-server local/offline proximity sync.
   * Re-evaluate optional direct `.onion` P2P **after Phase 4 ships** as an opt-in *"Direct Live Session"* transport for peers who are online simultaneously and explicitly accept the battery and online-presence trade-offs (with seamless fallback to the Blind Relay / Ghost Relay when offline).
