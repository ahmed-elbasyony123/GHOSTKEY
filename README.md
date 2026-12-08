# GHOSTKEY // E2EE Messaging Suite

> **End-to-End Encrypted • Embedded Tor (Arti Rust Engine) • Ed25519/X25519 • Signed Group Fanout & AES-256-GCM • Blind Dead-Drop Relay • Quick Pair Links (`owly.software`) & QR Pairing • Polls, Reactions & Saved Messages • BLE Mesh & Wi-Fi Direct • Opus PTT Voice • Bilingual AR/EN**

---

## 🎯 Overview

**GhostKey** is an end-to-end encrypted messaging suite designed to resist network eavesdropping, traffic inspection, and hostile relay infrastructure. It pairs standard OpenPGP cryptography (Ed25519 + X25519) with an **Embedded Tor Onion Routing Engine (Arti in Rust)** to minimize metadata exposure without requiring any external apps.

> [!NOTE]
> **Latest Highlights:**
> - **Telegram-Grade UI/UX & Owly Mascot Stage:** Unified light/dark palette with translucent surface overlays and soft semantic containers, persistent **Owly** stage across onboarding & lock screens (`WAVING`, `CURIOUS`, `VERIFIED`, `LOCKED`, `SHY_PIN`, `KEYGEN`), floating `NavigationIsland` (`Chats · Profile · Settings`) with unread badges, procedural `Canvas` vector chat wallpaper, grouped bubbles with curved tails & 2–4+ media collage albums, floating date pills, scroll-to-bottom FAB, Telegram-style long-press context menu, and full `GhostModalSheet` / `GhostDialogCard` modal architecture.
> - **Edge-to-Edge Media & Camera:** Telegram-style attachment picker with shimmer placeholders and caption composer, clickable-breadcrumb in-app File Browser with type filters, thumb-zone in-app Camera (flash, tap-to-focus ring, photo review & zero-overwrite temp shredding), and multi-media `HorizontalPager` fullscreen viewer with up/down swipe-to-dismiss, double-tap zoom, and `±5s` video seek.
> - **In-Chat Polls, Reactions & Saved Messages:** Create and vote in signed polls (`poll` / `poll_vote`), react to messages (`reaction`) via long-press quick bar or tap-to-toggle chips across Android and Web, plus private local **Saved Messages** (Self Chat).
> - **Quick Pair (`owly.software` App Links) & Message Requests Gate:** Zero-knowledge 5-minute invite links, compact Contact Requests review sheet with optional unverified message preview (`allowUnverifiedMessages`), Owly-branded QR Identity Pass, and optional scrambled Lock Screen keypad.
> - **Zero-Trust Relay Hardening (Phase 1):** API-only hardened relay mode (`GK_SERVE_WEB_UI=0`), deterministic `/api/v2/relay-info` `buildSha256`, offline SHA-384 SRI Web Console bundle (`npm run build:web-bundle`) with untrusted-host warning banner, Safety Number verification & key-change alerts, `AntiReplayTracker` + signed E2EE delivery receipts (`✓✓`), multi-relay failover/split routing, and Relay Trust disclosure UI.
> - **F-Droid status:** Inclusion metadata (`metadata/com.ghostkey.app.yml`) and Fastlane store listings are maintained in `fastlane/metadata/android/`; until listed on F-Droid, download signed APKs from [GitHub Releases](https://github.com/ahmed-elbasyony123/GHOSTKEY/releases).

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
│   ├── test/                    # 57 automated tests (relay, crypto, UI, QR, e2e)
│   ├── torrc                    # Tor v3 Onion Service config template
│   └── package.json
│
├── rust/                        # Embedded Tor Engine (Arti in Rust)
│   └── arti-mobile/
│       ├── Cargo.toml           # arti-client (rustls + onion-service-client)
│       ├── Cargo.lock           # Locked dependencies for reproducible/F-Droid builds
│       ├── .cargo/config.toml   # Offline vendored crates build configuration
│       └── src/lib.rs           # JNI bridge: bootstrap, streams, shutdown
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
│   ├── app/src/test/                   # 11 Kotlin test suites
│   ├── ghost-relay/                    # Companion Android App (com.ghostkey.relay): RAM-only Wire v2 loopback HTTP/WS server + Owly UI + 3 Kotlin test suites
│   └── build.gradle.kts                # Release signing + CI versionCode injection
│
├── website/                     # owly.software (Next.js 15 bilingual EN/AR landing, #pair & #relay handlers, Security Labs)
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
npm test                  # Runs 57 automated unit, integration, QR & e2e tests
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

**F-Droid:** Inclusion metadata (`metadata/com.ghostkey.app.yml`) and Fastlane store listings are maintained in-repo for review; until listed on F-Droid, install from GitHub Releases above.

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
2. Builds Arti Tor engine (Rust → `libarti_mobile.so` for arm64-v8a, cached)
3. Runs Kotlin unit tests (10 test suites: crypto, anti-replay, wire format, polls, reactions, contacts, mesh, utils, rendezvous, localization)
4. Decodes the release keystore from GitHub Secrets
5. Builds R8-shrunk release APK signed with a **stable RSA-4096 keystore**
6. Auto-increments patch version / `versionCode` and publishes a GitHub Release

### Server Auto-Deploy
Every push to `main` that changes `server/`:
1. Runs 49 server tests (relay, crypto, web console, e2e)
2. Syncs files to the production Tor onion host via SSH/rsync
3. Installs production dependencies and restarts the relay service
4. Verifies the relay is healthy (`/api/v2/ping`)

---

## 🌐 Wire Protocol v2

All messages use a unified JSON envelope with version tagging, optional monotonic `seq` ordering, and random padding:

| Type | Description |
|:---|:---|
| `text` | Encrypted text message with optional TTL (disappearing) and reply |
| `media` | Image, video, file, or Opus audio attachment (Base64, up to 15 MB raw) |
| `poll` | Encrypted poll question with 2–10 options |
| `poll_vote` | Signed poll vote linked to `pollId` and `optionId` |
| `reaction` | Encrypted emoji reaction toggle on a message (`targetMsgId`, `emoji`) |
| `receipt` | Signed E2EE delivery receipt (`receiptMsgId`, `receiptStatus: "delivered"`) |
| `group_invite` | Group invitation (`groupDropId`, `sharedKey`, optional member roster) |
| `group_control` | Key rotation (`key_rotate`) or leave notifications |
| `introduction` | Third-party contact introduction with safety code |
| `profile_update` | Alias, avatar (capped at 64 KB), and contact request policy updates |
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
| **Testing** | ✅ 49/49 Server + 10 Android test suites | Automated CI on every push. |

---

## 📜 License

MIT License. See [LICENSE](LICENSE).
