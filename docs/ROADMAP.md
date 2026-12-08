# GhostKey Future Roadmap & Architectural Initiatives

> This document captures planned post-hardening architectural initiatives for **GhostKey**: defending against untrusted/modified ("poisoned") relays, making self-hosted relay setup effortless, and removing server barriers completely via **Ghost Relay** and a **Briar-style P2P feasibility study**.

---

## 1. Threat Model: Poisoned & Malicious Relays (Zero-Trust Relay Hardening)

### The Concern
As GhostKey shifts from a single shared relay to user-operated and community-run relays, an adversary (or compromised host) could deploy a **modified / "poisoned" relay** running altered server code to attempt Man-in-the-Middle (MITM) interception, traffic manipulation, or user exploitation.

### Current Baseline (What a Relay Already Cannot Do)
Per [`ARCHITECTURE.md`](ARCHITECTURE.md), GhostKey's Android client enforces:
- Client-side OpenPGP sign-then-encrypt (`Ed25519` / `X25519`, mandatory `SEIPD`/`MDC` integrity, `SUBKEY_BINDING` + `SIGN_DATA` signature verification).
- Tor v3 `.onion` transport via embedded Rust **Arti** (preventing clearnet IP/DNS leakage to the relay or ISP).

Therefore, an honest native client **never exposes plaintext** to the relay, and a modified relay **cannot forge** a valid cryptographic signature from an already-verified contact.

### Real Risks from a Poisoned Relay (And Planned Mitigations)
Even with E2EE ciphertexts, a maliciously modified relay **still has dangerous capabilities** that must be closed systematically:

| Attack Vector on a Poisoned Relay | Why It Matters | Planned Mitigation |
|:---|:---|:---|
| **1. Web Console Supply-Chain MITM (`server/public/`)** | Because the relay currently serves `index.html` / `app.js` / `ghostkey-core.mjs`, a poisoned relay can serve modified JavaScript to capture keys, skip signature checks, or exfiltrate plaintext from Web Console users. | **Decouple Web Client from Relays:** Ship a standalone, locally verified / SRI-pinned static Web Client (or offline signed bundle) that connects to relays strictly as untrusted API endpoints, and display explicit warnings against opening Web UIs hosted by 3rd-party relays. |
| **2. First-Contact / Key-Swap MITM** | During initial pairing, introductions, or Quick Pair flows, an unverified key exchange could be targeted if out-of-band fingerprint verification is skipped. | **Mandatory / High-Visibility Safety Numbers:** Require or strongly elevate out-of-band fingerprint / QR verification before marking a contact trusted, plus key-change alerts if a sender fingerprint ever shifts. |
| **3. Selective Drop, Delay, Reorder & Replay** | A modified relay can silently drop messages/ACKs, withhold group key rotations, spoof `RATE_LIMITED` / `AUTH_FAILED` errors, or replay captured encrypted envelopes. | **Client Anti-Replay & E2EE Receipts:** Enforce persistent/session `msgId` deduplication and monotonic counters inside the encrypted envelope, paired with signed end-to-end delivery receipts so senders detect silent drops by the relay. |
| **4. Traffic & `dropId` Timing Correlation** | Even without plaintext, the relay observes `dropId` identifiers, payload bucket sizes, and send/subscribe timing patterns. | **Cover Padding & Multi-Relay Split Routing (Long-Term):** Support optional primary + backup / multi-relay routing so no single relay sees all traffic patterns or holds censorship power. |
| **5. Unverified Server Code** | Users cannot easily tell whether a third-party `.onion` relay runs unmodified open-source GhostKey code. | **Reproducible Relay Builds & Clear UI Trust Badges:** Publish deterministic container/binary hashes (`SHA-256`) for official releases and display clear in-app relay trust disclosures explaining what relays can/cannot observe. |

---

## 2. Effortless One-Click Self-Hosted Relay Setup

### Goal
Running a private relay on a personal server or VPS should require **zero manual Tor/Node.js plumbing**: pick a server, deploy automatically, import the generated `.onion` relay in one tap, and start messaging.

### Planned Deliverables
1. **Unified Container Stack (`Dockerfile` + `docker-compose.yml`)**
   - Pre-wired, minimal container setup bundling the Node.js Wire Protocol v2 relay and a hardened Tor v3 Hidden Service (`SocksPort 0`, `HiddenServicePoWDefensesEnabled 1`, `127.0.0.1` loopback binding).
   - Persist *only* the `hidden_service/` private key/hostname across restarts while keeping all `dropId` mailboxes strictly in volatile RAM.
2. **One-Click Server Templates & Homelab App Stores**
   - Provide ready-to-install manifests and Cloud-Init scripts so users can select a server/provider and deploy in one click:
     - **Homelab / Self-Hosted Stores:** Umbrel, Start9, CasaOS, Raspberry Pi / Docker.
     - **VPS / Cloud One-Click:** Automated Cloud-Init provisioning script / Terraform presets.
3. **Instant App Onboarding (`Scan QR` / `Deep-Link Import`)**
   - On startup, the relay prints its `http://<56-char>.onion` URL together with a terminal/dashboard QR code and deep link (`ghostkey://relay?...` / App Link).
   - Inside GhostKey Android: tap **Import Relay** (or scan the QR) to automatically populate the Relay URL, enable Tor routing, run a live handshake check, and switch active transport immediately.

---

## 3. Zero-Server Options (For Users Without a Server)

Not every user has access to a VPS or always-on server. GhostKey will pursue two complementary paths to make the network accessible with zero server infrastructure:

### 3A. Committed Companion App: **Ghost Relay** (Android)
A dedicated, ultra-simple second Android application (**Ghost Relay**) maintained inside the same GhostKey project/monorepo.

- **Purpose & Deployment Modes:**
  - **Spare Device ("3rd Phone") Mode (Primary):** Install **Ghost Relay** on any spare/older Android phone connected to home Wi-Fi and power to run an always-on private Tor `.onion` relay for yourself and trusted peers.
  - **Same-Device / Ad-Hoc Mode:** Run **Ghost Relay** directly on the primary Android device via a Foreground Service when coordinating temporarily without external hardware (with clear UI guidance regarding Android Doze/sleep limits and peer availability).
- **Ultra-Minimal User Experience:**
  - Single-screen interface: **Start / Stop Relay** toggle backed by a persistent Android Foreground Service and battery-optimization guidance.
  - Displays the generated `http://<v3>.onion` relay address and pairing QR code immediately once Tor bootstraps.
  - Three direct primary actions: **Copy**, **Send**, and **Share** (via Android Share Sheet or deep-link URI) so users can drop their relay address straight into GhostKey or hand it to contacts.
  - Live operational telemetry only (Tor state, active socket count, RAM queue usage) — **strictly zero message inspection capability**, matching the exact blind Wire Protocol v2 contract.
- **Technical Scope:**
  - Embedded Tor v3 Hidden Service on Android (`tor-hsservice` via Rust `arti-mobile` once verified stable, or embedded Tor daemon configured strictly as a loopback Hidden Service).
  - Lightweight in-process Kotlin/JVM HTTP + WebSocket server bound to `127.0.0.1`, implementing `/api/v2/send`, `/api/v2/inbox`, `/api/v2/ack`, and `/api/v2/live` strictly in RAM.

---

### 3B. Feasibility Study: **Briar-Style Serverless Direct P2P**
Before committing engineering effort to a fully relay-less mode, conduct a thorough technical and security **feasibility study** modeled on **Briar**'s serverless P2P architecture (where each user's phone hosts its own `.onion` service and peers connect directly without any intermediate relay).

> [!NOTE]
> Even Briar requires simultaneous online presence for pure direct Tor P2P (supplementing it with Bluetooth/Wi-Fi offline sync and a spare-device *Briar Mailbox* app). This aligns directly with pairing a direct-P2P study alongside **Ghost Relay**.

#### Study Evaluation Criteria (Go / No-Go Gate)
1. **Android Background Survivability & Battery Cost:** Benchmark persistent Tor Onion Service hosting (`tor-hsservice` / Tor daemon) on Android 12–15+ across aggressive OEM battery killers (Honor, Xiaomi, Samsung, Pixel).
2. **Asynchronous / Offline Message Delivery:** Evaluate how messages wait when the recipient's phone is powered off or asleep — comparing direct P2P + GhostKey's existing offline transports (`Wi-Fi LAN Mesh`, `BLE Mesh`, `Wi-Fi Direct P2P`) vs seamless fallback to **Ghost Relay** as an asynchronous personal dead-drop.
3. **Metadata & Threat-Model Comparison:** Compare blind-relay timing/`dropId` exposure against direct client-to-client `.onion` exposure (where peers can probe or observe when a contact's hidden service is online).
4. **Arti `tor-hsservice` & F-Droid Compliance:** Verify Rust `arti` hidden-service stability, native `.so` binary size impact on `rust/arti-mobile`, and 100% reproducible F-Droid FOSS builds without proprietary dependencies.

**Decision Gate:** Only greenlight full implementation if the feasibility study confirms acceptable battery drain, reliable NAT/carrier-independent `.onion` reachability on mobile networks, and clean UX without breaking asynchronous delivery.

---

## 4. Recommended Implementation Sequence

1. **Phase 1 — Relay Threat Hardening:** Web Console decoupling/warnings, mandatory fingerprint verification UX, client anti-replay + E2EE delivery receipts, and reproducible server builds.
2. **Phase 2 — One-Click Self-Hosting:** Docker/Compose bundle, homelab app-store templates (Umbrel/Start9/CasaOS), and QR/`ghostkey://relay` one-tap import in GhostKey Android.
3. **Phase 3 — Briar-Style Feasibility Study + `Ghost Relay` Design:** Execute the Android Onion Service battery/connectivity/security study and finalize the shared Wire v2 embedded server architecture.
4. **Phase 4 — `Ghost Relay` Companion App Launch (+ Optional Direct P2P Mode):** Ship **Ghost Relay** APK under the project repository, followed by direct P2P integration if Phase 3's feasibility gate passes.
