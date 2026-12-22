# GHOSTKEY // E2EE Messaging Suite

> **End-to-End Encrypted • Embedded Tor (Arti Rust Engine) • Ed25519/X25519 • Signed Group Fanout & AES-256-GCM • Blind Dead-Drop Relay • Quick Pair Links (`owly.software`) & QR Pairing • Polls, Reactions & Saved Messages • BLE Mesh & Wi-Fi Direct • Opus PTT Voice • Bilingual AR/EN**

---

## 🎯 Overview

**GhostKey** (and companion **Ghost Relay** by [Owly](https://www.owly.software)) is an end-to-end encrypted messaging suite designed to resist network eavesdropping, traffic inspection, and hostile relay infrastructure. It pairs standard OpenPGP cryptography (Ed25519 + X25519) with an **Embedded Tor Onion Routing Engine (Arti in Rust)** to minimize metadata exposure without requiring any external apps.

> [!NOTE]
> **Latest Highlights:**
> - **Hardened Tor & Network Redundancy:** Faster Arti circuit bootstrapping (`32 KiB` proxy buffers, isolated connection tokens), fail-closed DNS + Cloudflare/Quad9 DoH (`FailClosedTorDns` / `ClearnetDoHDns`, zero `Dns.SYSTEM`), unified primary + backup relay failover (`2-strike` hysteresis & parallel backup polling), fast `ConnectivityManager.NetworkCallback` handoff, HTTP/1.1 Keep-Alive on Ghost Relay, and debounced auto-connect.
> - **Protected Media, Scheduled Messages & Profile Privacy:** Outgoing attachments default to **Protected RAM-Only** (`allowSave: false`, preventing gallery save/share/copy unless sender enables Save), optional RAM-only or Keystore-encrypted Scheduled Messages queue, and Verified-only baseline Profile Photo Privacy (`All Verified`, `Allowlist`, `Blocklist`, `Nobody` + signed `avatarClear`).
> - **Telegram-Grade Chat UX & Onboarding:** Custom Quick Reactions bar, Custom Chat Folders, typography scaling & System Font toggle, dismissible unverified safety banner, in-chat overflow search, Android Share Target (`ACTION_SEND`/`ACTION_SEND_MULTIPLE` for multi-recipient Contacts & Groups), Auto-Biometric Unlock memory, toggleable Saved Messages, Security Primer onboarding step, and interactive Relay Setup Wizard.
> - **Responsive Self-Hosted Web Client & Hardened Ghost Relay:** Responsive multi-section Web Client with RTL support, Quick Pair QR, dismissible Relay Trust banner, custom reactions/folders, protected media, and profile privacy; plus **Ghost Relay** featuring Simple/Pro modes, Simple Mode QR address card, scheduled relay hours, port-80-only embedded Tor v3 Onion Service (`rust/arti-relay/` → `libarti_relay.so`), and opt-in Web Client serving (OFF by default).
> - **Rich Document Viewers, Scheduling & Smart Unlock:** Long-press Send scheduled messages with smart timestamp detection, in-app PDF & PPTX document viewers, and smart 4–8 digit PIN auto-unlock.
> - **owly.software Website & Bilingual UX:** Static `/ar/` Arabic routes with bidirectional `hreflang`, dedicated `/security` Security Lab, and full RTL/BiDi polish across Android and web.
> - **F-Droid & Legacy Device Support:** F-Droid metadata (`metadata/com.ghostkey.app.yml`, `metadata/com.ghostkey.relay.yml`) builds lean `arm64-v8a` APKs from source (`rust/arti-mobile` for GhostKey; pure Gradle Orbot/Loopback mode for Ghost Relay), while CI also publishes separate signed APKs for `armeabi-v7a`, `x86_64`, and `x86` emulators on [GitHub Releases](https://github.com/ahmed-elbasyony123/GHOSTKEY/releases).

---

## 🛡️ Architecture & Threat Model

```mermaid
flowchart TD
    subgraph ClientA["Sender (Alice)"]
        UI_A["Stealth UI (FLAG_SECURE)"]
        CRYPTO_A["Embedded Crypto (Ed25519 / X25519)"]
        STORE_A["Android Keystore (AES-256-GCM)"]
        NET_A["Embedded Arti Tor Engine (Rust)\n(In-Process SOCKS5 & Circuits)"]
    end

    subgraph TorNet["Tor Anonymity Network"]
        GUARD["Guard Node"]
        RELAY["Relay Nodes"]
        ONION["Tor v3 Onion Service"]
    end

    subgraph BlindServer["Blind Relay Server (Node.js)"]
        MEM["RAM Queue (Per-Drop & Global Caps)"]
        AUTH["Token-Hash Authentication"]
        ACK["ACK-Based Deletion Handler"]
        RV["Rendezvous Slots (5-min TTL)"]
    end

    subgraph ClientB["Recipient (Bob)"]
        NET_B["Embedded Arti Tor Engine (Rust)\n(In-Process SOCKS5 & Circuits)"]
        CRYPTO_B["Embedded Crypto (Signature Verify)"]
        UI_B["Stealth UI (Verified Badge)"]
    end

    UI_A -->|1. Sign & Encrypt| CRYPTO_A
    CRYPTO_A -->|2. Dispatch via Embedded Tor| NET_A
    NET_A --> GUARD --> RELAY --> ONION
    ONION -->|3. POST /api/v2/send| MEM
    MEM -->|4. Push / Long-Poll| NET_B
    NET_B -->|5. Decrypt & Verify| CRYPTO_B
    CRYPTO_B -->|6. Plaintext + Sig Status| UI_B
    UI_B -->|7. POST /api/v2/ack| ACK
    ACK -->|8. Delete Confirmed IDs| MEM
```

### Core Security Properties

1. **Transport Protection via Embedded Tor Engine (Arti in Rust):**
   * Tor runs in-process using The Tor Project's official Rust implementation (**Arti**).
   * **Zero External Dependencies:** No Orbot, no VPN — onion routing is 100% self-contained.
   * Local DNS leaks for `.onion` addresses are completely eliminated via in-memory stream routing.

2. **Modern Cryptographic Primitives:**
   * Embedded Bouncy Castle 1.78 engine (Android) and OpenPGP.js v6 (Web).
   * Keys: **Ed25519** (sign/certify primary key) + **X25519** (encryption subkey).
   * **Sign-then-Encrypt:** Payloads are signed before wrapping in the recipient's encryption envelope.

3. **Encrypted Push-to-Talk (PTT) Voice Notes & In-App Camera:**
   * Native **Opus** (`.ogg`) at 32 kbps / 48 kHz for clarity over Tor.
   * **Zero Disk Footprint:** Immediate zero-overwrite file shredding (`shredAndDeleteFile`) for temporary audio and camera files; playback streams exclusively from volatile RAM (`MemoryMediaDataSource`).

4. **Blind Dead-Drop Relay (Protocol v2):**
   * Mailboxes use random 32-byte hex `dropId`s and secret 32-byte hex `readToken`s.
   * Server stores `SHA-256(readToken)` in volatile RAM only. Senders need only the `dropId`.
   * **ACK-Based Deletion:** Messages remain until recipient acknowledges receipt.

5. **Quick Pair Rendezvous (Zero-Knowledge) & Message Requests:**
   * 10-character invite code from unambiguous alphabet (`23456789ABCDEFGHJKLMNPQRSTUVWXYZ`) shared via `https://www.owly.software/#pair=...` (fragment never reaches the server) or `ghostkey://pair?c=...`.
   * Slot ID derived as `SHA-256("gk-rv-id-v1:" + code)`; encryption via `PBKDF2 → AES-256-GCM`.
   * Slots burn after one claim (5-min TTL). Unknown senders are gated behind **Message Requests** unless explicitly accepted or `Allow unverified messages` is enabled.

6. **Traffic Analysis Mitigation:**
   * Fixed bucket padding (512 B / 16 KB) with cryptographically random filler.

7. **Local Anti-Forensics & Storage Security:**
   * **AES-256-GCM** encrypted persistence backed by **Android Keystore** (hardware TEE/StrongBox).
   * **Ephemeral Mode:** Run strictly in RAM without writing identity to disk.
   * **Panic Wipe & Burn Identity:** Destroys keys, shreds temp caches, purges buffers, closes sockets, terminates.
   * **Duress PIN:** Separate PIN that silently wipes everything when entered at the lock screen.
   * **`FLAG_SECURE`:** Blocks screenshots, video capture, and recent-app previews.

---

## 📂 Repository Structure

```text
├── .github/
│   ├── copilot-instructions.md  # Checklist keeping README, Fastlane & F-Droid in sync
│   └── workflows/
│       ├── build-apk.yml        # CI: Build, test, sign & release APK (GitHub Actions)
│       └── deploy-server.yml    # CD: Auto-deploy relay to onion host on push to main
│
├── fastlane/metadata/android/   # F-Droid store metadata & changelogs (EN + AR)
├── metadata/
│   ├── com.ghostkey.app.yml     # F-Droid build recipe (GhostKey)
│   └── com.ghostkey.relay.yml   # F-Droid build recipe (Ghost Relay companion)
│
├── docker-compose.yml           # Hardened 1-click Docker + Tor v3 Onion Relay (zero clearnet ports)
├── deploy/                      # One-click self-hosting templates (Umbrel, Start9, CasaOS, Cloud-Init, Terraform)
│
├── server/                      # Blind Relay Server (Node.js + WebSockets)
│   ├── Dockerfile               # Minimal Node 22 Alpine + hardened Tor v3 image (non-root)
│   ├── docker-entrypoint.sh     # Tor v3 startup, hostname wait, QR onboarding & signal handling
│   ├── server.js                # Ephemeral, zero-log in-memory relay (v2 protocol)
│   ├── lib/
│   │   ├── buildInfo.js         # Deterministic SHA-256 build hash over server source files
│   │   ├── config.js            # Tunable limits (drops, TTL, rate limits, rendezvous, Web UI toggle)
│   │   ├── httpRoutes.js        # REST API: send, inbox, ack, relay-info, rendezvous, static files
│   │   ├── mailboxStore.js      # RAM mailbox store with GC & rendezvous slots
│   │   ├── terminalQr.js        # Zero-dependency ISO 18004 terminal QR & relay onboarding links
│   │   └── wsHub.js             # WebSocket hub: subscribe, push, ACK, heartbeat
│   ├── scripts/
│   │   └── build-web-bundle.mjs # Generates offline SHA-384 SRI bundle (dist-web/) & relay-checksums.json
│   ├── public/                  # Web Console (OpenPGP.js, zero CDNs, XSS-hardened)
│   │   ├── index.html           # Web UI: chat, Quick Pair modal, polls, Relay Trust disclosure
│   │   ├── app.js               # UI logic, anti-replay, receipts, failover routing, Saved Messages
│   │   ├── app.css              # Dark/light theme styles
│   │   ├── ghostkey-core.mjs    # Crypto: OpenPGP, Wire v2 (seq/receipt), AntiReplayTracker, rendezvous
│   │   ├── ghostkey-ui.mjs      # Rendering: bubbles, receipts, polls, media, signatures, host checks
│   │   └── ghostkey-i18n.mjs    # Bilingual strings (EN + AR)
│   ├── relay-checksums.json     # Deterministic SHA-256 server & Web Console checksum manifest
│   ├── test/                    # 61 automated tests (relay, crypto, UI, QR, e2e)
│   ├── torrc                    # Tor v3 Onion Service config template
│   └── package.json
│
├── rust/                        # Embedded Tor Engines (Arti in Rust)
│   ├── arti-mobile/             # :app Tor SOCKS5 client engine (libarti_mobile.so)
│   │   ├── Cargo.toml           # arti-client (rustls + onion-service-client)
│   │   ├── Cargo.lock           # Locked dependencies for reproducible/F-Droid builds
│   │   ├── .cargo/config.toml   # Offline vendored crates build configuration
│   │   └── src/lib.rs           # JNI bridge: bootstrap, streams, shutdown
│   └── arti-relay/              # :ghost-relay Tor v3 Onion Service engine (libarti_relay.so)
│       ├── Cargo.toml           # arti-client + tor-hsservice (onion-service-service)
│       └── src/lib.rs           # JNI bridge: hidden service, ephemeral keystore, streams
│
├── android/                     # Native Android App (Kotlin + Jetpack Compose)
│   ├── app/src/main/java/com/ghostkey/app/
│   │   ├── MainActivity.kt      # Entry, FLAG_SECURE, App Links & deep links
│   │   ├── MainViewModel.kt     # StateFlow UI state, Tor/LAN & request coordination
│   │   ├── audio/               # Opus recording & RAM-only playback
│   │   ├── crypto/
│   │   │   ├── StandalonePgpEngine.kt  # Ed25519/X25519 OpenPGP (LRU cache)
│   │   │   ├── GroupCrypto.kt          # AES-256-GCM group encryption with AAD
│   │   │   ├── AntiReplayTracker.kt    # Bounded LRU msgId replay rejection & seq gap tracking
│   │   │   ├── WireFormat.kt           # Wire protocol v2 (text, media, polls, receipts, requests)
│   │   │   ├── InPersonPairing.kt      # QR code generation/scanning + SAS
│   │   │   └── RendezvousPairing.kt    # Quick Pair link/code crypto (`owly.software`)
│   │   ├── data/
│   │   │   ├── MessagingService.kt     # Send/receive, group fanout/fallback, polls, requests
│   │   │   ├── IdentityRepository.kt   # Prefs, key persistence, settings
│   │   │   ├── SecureStore.kt          # AES-256-GCM via Android Keystore
│   │   │   ├── ContactRequest.kt       # Pending pair request data class
│   │   │   ├── PollResults.kt          # Verified poll tallying & local vote tracking
│   │   │   └── MessageContent.kt       # Typed sealed interface for all content
│   │   ├── net/
│   │   │   ├── ArtiTorManager.kt       # Arti Rust engine lifecycle (JNI)
│   │   │   ├── RelayImportParser.kt    # Strict ghostkey://relay & owly.software/#relay parser
│   │   │   ├── TorRelayClient.kt       # HTTP + WebSocket relay client + live handshake probe & failover
│   │   │   ├── LocalLanMesh.kt         # Wi-Fi LAN peer discovery & messaging
│   │   │   └── mesh/                   # BLE Mesh engine + Wi-Fi Direct P2P
│   │   ├── media/                      # MediaSanitizer (strip EXIF, etc.)
│   │   ├── security/                   # PIN, Duress PIN, SecurityLockManager
│   │   ├── notify/                     # Push notifications (zero-leakage)
│   │   ├── service/                    # TorForegroundService
│   │   ├── util/                       # GhostKeyUtils, MemoryMediaDataSource, TemporaryMedia
│   │   └── ui/
│   │       ├── motion/                 # GhostMotion: Spring physics, GhostHaptics (tap/tick/detent/scrubTick), GhostBitmapCache & Shimmer
│   │       ├── screens/                # Chats (swipe actions, speed-dial), Chat (wallpaper, context menu, date pills), AttachmentPicker, InAppFileBrowser, InAppCamera, MediaViewer, Settings, Profile, Lock, Onboarding
│   │       ├── dialogs/                # GhostModalSheet & GhostDialogCard sheets: MyQrIdentity, PairContact, QuickPair, ImportRelay, SecurityStatus, CreateGroup, OfflineShare, KeyDialogs
│   │       ├── components/             # OwlyMascot, MessageBubble (tails & albums), AudioBubble, AvatarView, NavigationIsland, CommonWidgets, InAppKeypad (LTR-locked + scramble)
│   │       ├── theme/                  # Light/Dark GhostKeyPalette, frosted overlays, GhostSpacing & TabularMono
│   │       └── strings/Strings.kt      # 100% bilingual EN + AR (RTL) strings
│   ├── app/src/test/                   # 18 Kotlin test suites
│   ├── ghost-relay/                    # Companion Android App (com.ghostkey.relay): RAM-only Wire v2 loopback HTTP/WS server + Embedded Arti HS + 4 Kotlin test suites
│   └── build.gradle.kts                # Release signing + CI versionCode injection
│
├── website/                     # owly.software (Next.js 15 bilingual EN/AR landing, static /ar/ routes, /security lab, #pair & #relay handlers)
├── docs/
│   ├── ARCHITECTURE.md          # Cryptographic architecture & threat model
│   ├── ROADMAP.md               # Architectural initiatives & hardening phases
│   ├── BRIAR_P2P_FEASIBILITY.md # Phase 3 Briar-style optional P2P feasibility study
│   └── GHOST_RELAY_DESIGN.md    # Phase 4 Ghost Relay embedded architecture spec
├── LICENSE                      # MIT License
├── start-all.bat                # Windows launcher (Local Relay + Web Console)
└── start-all.ps1                # PowerShell launcher
```

---

## 🚀 Quick Start Guide

### 1. Running the Blind Relay Server & Web Console

```bash
# One-click hardened Docker + Tor v3 Onion Relay (zero clearnet ports, prints terminal QR):
docker compose up -d && docker compose logs -f ghostkey-relay

# Or run locally for development & tests:
cd server
npm install
npm test                  # Runs 61 automated unit, integration, QR & e2e tests
npm run build:web-bundle  # Outputs standalone SRI-pinned Web Console to dist-web/ & relay-checksums.json
GK_SERVE_WEB_UI=0 npm start  # Recommended hardened relay: API-only (or omit env var for dev API + Web Console on 127.0.0.1:8765)
```

To run as a Tor Hidden Service:
```bash
tor -f torrc
# Hostname will be generated in ./hidden_service/hostname
```

### 2. Building the Android Application

**From GitHub (recommended):** Download the latest signed APK from [GitHub Releases](https://github.com/ahmed-elbasyony123/GHOSTKEY/releases). Every release is automatically built, tested, and signed with a stable keystore — updates install over previous versions without data loss.

**F-Droid:** Inclusion metadata (`metadata/com.ghostkey.app.yml` and `metadata/com.ghostkey.relay.yml`) and Fastlane store listings are maintained in-repo for review; until listed on F-Droid, install from GitHub Releases above.

**From source:**
```bash
cd android
./gradlew assembleRelease
# Output: android/app/build/outputs/apk/release/app-release.apk
```

---

## 📱 Mobile Guide (دليل التشغيل الكامل)

### 🧩 المتطلبات:
1. **تطبيق GhostKey APK:** حمّل أحدث إصدار من [GitHub Releases](https://github.com/ahmed-elbasyony123/GHOSTKEY/releases).
2. **لا يتطلب أي تطبيقات خارجية:** محرك **Tor Arti (Rust)** مدمج ذاتياً — لا حاجة لتثبيت Orbot أو VPN.
3. **محرك التشفير مدمج بالكامل (Bouncy Castle Ed25519/X25519).**

---

### 🛠️ خطوات الاستخدام:

```mermaid
flowchart LR
    A["1. افتح GhostKey\n(توليد مفاتيح Ed25519)"] --> B["2. شارك مفتاحك\n(QR أو رابط Quick Pair)"]
    B --> C["3. أضف صديقك\n(قبول طلب الاتصال)"]
    C --> D["4. تطابق كود الأمان\nSafety Code (30 رقماً)"]
    D --> E["5. محادثة مشفرة وموقعة\nوحذف بعد تأكيد الاستلام"]
```

#### الخطوة 1: تشغيل التطبيق وإنشاء الهوية 🔑
* عند أول تشغيل، يولد التطبيق مفاتيح **Ed25519/X25519** ورقم صندوق عشوائي (`dropId`) ورمز قراءة سري (`readToken`).
* يمكنك اختيار حفظ هويتك محلياً (مشفرة بـ AES-256-GCM) أو العمل في الوضع المؤقت (RAM فقط).
* أدخل عنوان الـ Relay الخاص بك (عنوان `.onion`) واختر اسمك المستعار.

#### الخطوة 2: مشاركة المفتاح وإضافة جهات الاتصال 🤝
لديك 3 طرق:
* **Quick Pair (الأسرع):** اضغط زر Quick Pair لتوليد رابط دعوة (`https://www.owly.software/#pair=...`) صالح لـ 5 دقائق. شاركه مع صديقك — عند فتحه يرى صديقك Accept/Decline.
* **In-Person QR (الأأمن):** امسح كود QR بالكاميرا مباشرة وقارن كود الأمان.
* **لصق المفتاح العام:** انسخ المفتاح يدوياً واضغط "New Direct Chat".

#### الخطوة 3: مطابقة كود الأمان (Safety Code) 🛡️
* افتح أيقونة الدرع داخل المحادثة وقارن الأرقام الـ 30 مع صديقك (مقاومة MITM).

#### الخطوة 4: التراسل والميديا والاستطلاعات 💬
* الرسائل والصوتيات والصور والفيديوهات والاستطلاعات (`Polls`) مشفرة وموقعة، مع دعم **الرسائل المحفوظة (Saved Messages)**.
* المرفقات حتى 15 MB (مع منتقي معرض شبيه بتليجرام، كاميرا داخلية، وعارض وسائط ملء الشاشة).
* يتم حذف الرسائل من السيرفر بمجرد وصول تأكيد استلام (ACK).

#### زر الطوارئ (Emergency Panic Wipe) 🔥
* ضغطة واحدة على **PANIC WIPE** تمسح كل شيء: المفاتيح، بيانات Arti، ملفات الكاميرا المؤقتة، والرسائل من الذاكرة، وتغلق التطبيق فوراً.
* أو أدخل رمز الإكراه (**Duress PIN**) عند شاشة القفل لمسح صامت.

---

## ⚙️ CI/CD Pipeline

### APK Build & Release (GitHub Actions)
Every push to `main` automatically:
1. Checks out code and sets up JDK 17 + Rust toolchain with vendored crates
2. Builds Arti Tor engines (`libarti_mobile.so` & `libarti_relay.so` for primary `arm64-v8a`, cached; plus separate `build-legacy-abis` matrix for `armeabi-v7a`, `x86_64`, and `x86` emulators on `main`)
3. Runs Kotlin unit tests (18 `:app` suites + 4 `:ghost-relay` suites)
4. Decodes the release keystore from GitHub Secrets
5. Builds R8-shrunk release APKs signed with a **stable RSA-4096 keystore**
6. Auto-increments patch version / `versionCode` and publishes primary (`app-release.apk`, `GhostRelay-arm64-v8a.apk`) + legacy/emulator APKs on GitHub Releases

### Server Auto-Deploy
Every push to `main` that changes `server/`:
1. Runs 61 server tests (relay, crypto, web console, e2e)
2. Syncs files to the production Tor onion host via SSH/rsync
3. Installs production dependencies and restarts the relay service
4. Verifies the relay is healthy (`/api/v2/ping`)

---

## 🌐 Wire Protocol v2

All messages use a unified JSON envelope with version tagging, optional monotonic `seq` ordering, and random padding:

| Type | Description |
|:---|:---|
| `text` | Encrypted text message with optional TTL (disappearing) and reply |
| `media` | Image, video, file, or Opus audio attachment (`allowSave` protected RAM-only default, up to 15 MB raw) |
| `poll` | Encrypted poll question with 2–10 options |
| `poll_vote` | Signed poll vote linked to `pollId` and `optionId` |
| `reaction` | Encrypted emoji reaction toggle on a message (`targetMsgId`, `emoji`) |
| `receipt` | Signed E2EE delivery receipt (`receiptMsgId`, `receiptStatus: "delivered"`) |
| `group_invite` | Group invitation (`groupDropId`, `sharedKey`, optional member roster) |
| `group_control` | Key rotation (`key_rotate`) or leave notifications |
| `introduction` | Third-party contact introduction with safety code |
| `profile_update` | Alias, avatar (capped at 64 KB) / signed `avatarClear`, and contact request policy updates |
| `clear_chat` | Bilateral chat wipe for both sender and receiver |
| `contact_request` | Signed pairing request with public key, alias, dropId, fingerprint |

---

## 🔀 Network Transports

| Transport | Range | Requirement |
|:---|:---|:---|
| **Tor Relay** (Arti Rust) | Global | Internet connection; in-process SOCKS5 |
| **Wi-Fi LAN Mesh** | Local network | Same Wi-Fi; mDNS/NSD discovery |
| **BLE Mesh** | ~100m radius | Bluetooth LE; multi-hop relay |
| **Wi-Fi Direct P2P** | ~200m | No router needed; direct peer link |

All transports use the same Wire v2 format and OpenPGP encryption.

---

## 🔍 Security Audit Status & Known Limitations

| Component | Status | Details |
|:---|:---|:---|
| **Transport Anonymity** | ✅ Implemented | Tor v3 Onion Routing with remote SOCKS5 DNS resolution. |
| **Cryptography** | ✅ Hardened | Ed25519 + X25519, SEIPD/MDC integrity checks, AES-only ciphers, bounded LRU caches. |
| **Relay Security** | ✅ Hardened | Random drop IDs, hashed read-tokens, ACK deletion, DoS limits, CSRF/CSWSH protection, Slowloris timeouts, `GK_SERVE_WEB_UI=0` API-only toggle, deterministic `/api/v2/relay-info` `buildSha256`, SRI Web bundle, multi-relay failover/split routing. |
| **Replay & Key Hardening** | ✅ Implemented | `AntiReplayTracker` (`msgId` dedup + `seq` gap detection), signed E2EE delivery receipts (`✓✓`), unverified Safety Number banners, key-change alerts, Relay Trust disclosure UI. |
| **Quick Pair & Requests** | ✅ Implemented | Zero-knowledge rendezvous (`owly.software`), PBKDF2 → AES-256-GCM, burn-after-reading, Message Requests gate. |
| **Local Storage** | ✅ Hardened | AndroidKeyStore AES-256-GCM, PBKDF2 PIN hashing, Duress PIN, zero-overwrite camera/audio temp shredding, Ephemeral mode. |
| **Forward Secrecy** | ⚠️ Partial | OpenPGP asymmetric subkeys; no per-message Double Ratchet. |
| **Relay Metadata** | ⚠️ Notice | Relay operators cannot read content, but can observe timing, payload sizes, and drop activity (mitigable via optional backup/split routing). |
| **Testing** | ✅ 61/61 Server + 18 `:app` + 4 `:ghost-relay` Kotlin test suites | Automated CI on every push. |

---

## 📜 License

MIT License. See [LICENSE](LICENSE).
