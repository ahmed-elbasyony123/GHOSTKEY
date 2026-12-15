# GhostKey (`owly.software`) — Distribution & Indexing Launch Kit

This document contains ready-to-paste directory listings, awesome-list PR entries, technical launch drafts, F-Droid RFP audit notes, and the 3-step manual checklist for actions that require your personal login or click.

---

## 1. Quick 3-Step Manual Checklist

1. **Google Search Console Verification:**
   - Open `https://search.google.com/search-console`, add URL-prefix property `https://www.owly.software/`, choose **HTML tag**, and copy the `<meta name="google-site-verification" content="..." />` token.
   - Paste the token into `website/src/app/layout.tsx` (`metadata.verification = { google: "<token>" }`), commit/push, click **Verify**, and submit `https://www.owly.software/sitemap.xml`.
2. **Bing Webmaster Tools (1-Click Import from GSC):**
   - Open `https://www.bing.com/webmasters`, sign in, and click **Import from Google Search Console** to verify `https://www.owly.software/` and import `sitemap.xml` in one click (IndexNow is already automated via `.github/workflows/indexnow.yml`).
3. **Paste External Directory Listings & PRs:**
   - Submit **AlternativeTo** and **OpenAlternative** listings below.
   - Open PRs to **`awesome-privacy`** and **`awesome-android-open-source`** using the ready-to-paste Markdown entries below.
   - Post the **Show HN** and **Reddit** technical threads when ready to answer developer questions live.

### Manual IndexNow First-Ping Command
Run after Vercel finishes deploying `https://www.owly.software/8bbd1f6fc3c3dbddcd42357902097fec.txt`:

```bash
curl -i -X POST "https://api.indexnow.org/indexnow" \
  -H "Content-Type: application/json; charset=utf-8" \
  -d '{"host":"www.owly.software","key":"8bbd1f6fc3c3dbddcd42357902097fec","keyLocation":"https://www.owly.software/8bbd1f6fc3c3dbddcd42357902097fec.txt","urlList":["https://www.owly.software/","https://www.owly.software/security/","https://www.owly.software/download/","https://www.owly.software/docs/","https://www.owly.software/pair/","https://www.owly.software/relay/"]}'
```

---

## 2. F-Droid RFP Audit (`metadata/` & `fastlane/`)

Audited files:
- `metadata/com.ghostkey.app.yml`
- `metadata/com.ghostkey.relay.yml`
- `fastlane/metadata/android/en-US/` & `fastlane/metadata/android/ar/`

### Fixed Now
- Added `WebSite: https://www.owly.software` to both `metadata/com.ghostkey.app.yml` and `metadata/com.ghostkey.relay.yml`.

### Remaining F-Droid RFP Action Items Before Submitting MR to `fdroiddata`
1. **Sync `metadata/com.ghostkey.app.yml` to latest release tag:**
   - Currently pinned to `versionName: 3.0.5` / `versionCode: 114` (`commit: 4f5142acdabb61459311b9ffaec5911f758325fb`), whereas `fastlane/metadata/android/en-US/changelogs/` has changelogs up to `132.txt`. Update `Builds`, `CurrentVersion`, `CurrentVersionCode`, and the `vendor.tar.gz` SHA-256 in `MaintainerNotes` to match the latest tagged release before opening the F-Droid RFP.
2. **Pin `metadata/com.ghostkey.relay.yml` commit hash:**
   - `commit: HEAD` is not accepted by F-Droid's `fdroiddata` linter. Pin it to a real git commit hash or release tag when submitting Ghost Relay.
3. **Add Fastlane visual assets for F-Droid listing:**
   - Create `fastlane/metadata/android/en-US/images/icon.png` (512×512 PNG), `featureGraphic.png` (1024×500 PNG), and 2–4 screenshots under `fastlane/metadata/android/en-US/images/phoneScreenshots/` (and optionally mirror in `ar/images/`).
4. **Rust offline vendor staging note:**
   - `com.ghostkey.app.yml` already documents the vendored Cargo archive cleanly in `MaintainerNotes`; when opening the RFP issue on GitLab (`fdroid/rfp`), link the exact release tag's `vendor.tar.gz` and its SHA-256 checksum.

---

## 3. AlternativeTo Listing Copy

- **App Name:** GhostKey
- **Developer / Publisher:** Owly Software
- **Official Website:** `https://www.owly.software/`
- **Source Code:** `https://github.com/ahmed-elbasyony123/GHOSTKEY`
- **License:** Open Source (MIT License)
- **Platforms:** Android, Web (Self-Hosted)
- **Tags:** `encrypted-chat`, `tor`, `openpgp`, `mesh-networking`, `privacy`, `open-source`, `self-hosted`, `no-phone-number`, `e2ee`, `offline-messaging`
- **Alternative to:** Signal, Briar, Session, SimpleX Chat, Element

### Short Description
> GhostKey (owly.software) is an open-source, MIT-licensed end-to-end encrypted messenger for Android and Web with an embedded Rust Tor engine (Arti — no Orbot or VPN required), OpenPGP (Ed25519/X25519), blind RAM-only dead-drop relays, and off-grid BLE/Wi-Fi Direct mesh.

### Full Description
> GhostKey is a privacy-focused, open-source (MIT) encrypted messenger built without phone numbers, email addresses, Google Play Services, or telemetry.
>
> **Core capabilities:**
> - **Embedded Arti Tor (Rust):** Routes traffic over Tor v3 onion circuits in-process via JNI with Fail-Closed Tor DNS and Cloudflare/Quad9 DoH — no Orbot or external VPN needed.
> - **Standard OpenPGP Cryptography:** Ed25519 signing + X25519 encryption (Bouncy Castle 1.78 on Android, OpenPGP.js v6 on Web), AES-256-GCM groups, 30-digit Safety Numbers, monotonic `seq` anti-replay, and signed E2EE delivery receipts.
> - **Blind Dead-Drop Relay & Ghost Relay:** RAM-only Node.js relay using random 32-byte `dropId`s, hashed `readToken`s, fixed bucket padding (512 B / 16 KB), and ACK-based deletion. Self-host in one command (Docker, Umbrel, Start9, CasaOS, Terraform) or run the companion **Ghost Relay** Android app with embedded Arti Tor v3.
> - **Off-Grid Mesh:** Multi-hop BLE Mesh (~100m), Wi-Fi Direct P2P (~200m), and local LAN mDNS using the same Wire v2 E2EE format.
> - **Anti-Forensics:** Hardware Android Keystore (AES-256-GCM), Ephemeral RAM-only Identity, Protected RAM-only Media (`allowSave=false` default), `FLAG_SECURE`, Duress PIN, and one-tap Panic Wipe.
> - **Bilingual:** 100% English and Arabic (RTL).
>
> **Comparison notes:**
> - **vs. Signal:** No phone number or centralized account; embedded Arti Tor hides IP addresses; self-hostable RAM-only `.onion` relays and off-grid BLE/Wi-Fi Direct mesh. (Trade-off: GhostKey uses OpenPGP subkeys rather than Signal's per-message Double Ratchet.)
> - **vs. Briar:** Supports asynchronous delivery via Blind Dead-Drop Relays or Ghost Relay without requiring both phones online simultaneously, plus modern media/polls/reactions UX and Arabic/English support.
> - **vs. Session:** Uses standard OpenPGP over the Tor network via embedded Rust Arti instead of the Oxen/Service Node network, and adds local BLE/Wi-Fi Direct/LAN mesh transports.

---

## 4. OpenAlternative Listing Copy

- **Name:** GhostKey
- **Website:** `https://www.owly.software/`
- **Repository:** `https://github.com/ahmed-elbasyony123/GHOSTKEY`
- **Tagline:** Open-source E2EE Tor (Arti Rust) & OpenPGP messenger with blind RAM-only relays and off-grid mesh.
- **Alternatives To:** Signal, WhatsApp, Telegram, Briar, Session
- **Categories / Topics:** Messaging, Privacy, Security, Self-Hosted, Android, Tor, OpenPGP

---

## 5. Awesome-List PR Entries (Ready-to-Paste Markdown)

### For `awesome-privacy` (Instant Messaging / Encrypted Chat section)
```markdown
- [GhostKey](https://www.owly.software/) ([Source](https://github.com/ahmed-elbasyony123/GHOSTKEY)) - Open-source (MIT) end-to-end encrypted messenger for Android and Web with an embedded Rust Tor engine (Arti, no Orbot/VPN), OpenPGP (Ed25519/X25519), self-hostable blind RAM-only `.onion` relays, off-grid BLE/Wi-Fi Direct mesh, Duress PIN, and Panic Wipe.
```

### For `awesome-android-open-source` (Communication / Messaging section)
```markdown
- [GhostKey](https://github.com/ahmed-elbasyony123/GHOSTKEY) - End-to-end encrypted Tor & off-grid mesh messenger with embedded Arti (Rust), OpenPGP (Ed25519/X25519), blind RAM-only dead-drop relays, zero Google Play Services, and bilingual EN/AR UI. ([Website](https://www.owly.software/))
```

---

## 6. Technical Launch Drafts (Factual & Non-Promotional)

### Hacker News — Show HN
**Title:**
`Show HN: GhostKey – E2EE Android/Web messenger with embedded Arti Tor (Rust) and RAM-only relays`

**URL:**
`https://www.owly.software/`

**First Comment (Author Context):**
> Hi HN — I built GhostKey (`https://github.com/ahmed-elbasyony123/GHOSTKEY`), an MIT-licensed E2EE messenger for Android (Kotlin/Compose) and Web (OpenPGP.js) designed around embedded Tor routing and untrusted RAM-only relays.
>
> A few technical choices worth noting:
> - **Embedded Arti (Rust) via JNI:** Instead of asking users to install Orbot or a VPN, `rust/arti-mobile` compiles The Tor Project's Rust `arti-client` into `libarti_mobile.so` and runs Tor v3 circuits in-process, with Fail-Closed Tor DNS and Cloudflare/Quad9 DoH (`ClearnetDoHDns`, zero `Dns.SYSTEM`).
> - **Blind Dead-Drop Relay (Wire v2):** A small Node.js server storing encrypted envelopes strictly in RAM under random 32-byte `dropId`s and `SHA-256(readToken)` hashes, with 512 B / 16 KB bucket padding and immediate deletion on recipient ACK. It can be self-hosted via Docker/Umbrel/Start9/CasaOS/Terraform or run on a spare Android phone using the companion **Ghost Relay** app (`rust/arti-relay` → `libarti_relay.so`).
> - **Zero-Knowledge Quick Pair & Relay Import:** Pairing links (`https://www.owly.software/#pair=...`) and relay import links (`#relay=...`) keep secrets strictly in the URL `#` fragment so the web host never receives them.
> - **Off-Grid Mesh:** BLE Mesh, Wi-Fi Direct P2P, and LAN mDNS share the same Wire v2 + OpenPGP envelope format.
> - **Honest limitations:** Cryptography is OpenPGP (Ed25519/X25519 + SEIPD/MDC + AES-256-GCM groups), which means partial forward secrecy (no per-message Double Ratchet yet). Relay operators also still see random `dropId` timing and padded bucket sizes (mitigable via self-hosting or primary/backup split routing).
>
> Happy to answer questions on embedding Arti on Android, F-Droid reproducible Rust builds, or the threat model.

---

### Reddit — `r/privacy` / `r/selfhosted` / `r/androidapps`

**Title (`r/privacy`):**
`GhostKey: Open-source (MIT) E2EE messenger with embedded Arti Tor (Rust), blind RAM-only relays, and off-grid BLE/Wi-Fi Direct mesh`

**Title (`r/selfhosted`):**
`GhostKey: Self-hostable RAM-only Tor v3 blind relay (Docker/Umbrel/Start9/CasaOS) + E2EE Android/Web messenger with embedded Arti Tor`

**Title (`r/androidapps`):**
`[DEV] GhostKey – Open-source (MIT) E2EE Tor & offline mesh messenger for Android (embedded Rust Arti, zero Play Services, no phone number)`

**Body:**
> I've been working on **GhostKey** ([owly.software](https://www.owly.software/) | [GitHub](https://github.com/ahmed-elbasyony123/GHOSTKEY)), an MIT-licensed end-to-end encrypted messenger for Android and Web with zero phone numbers, zero Google Play Services, and zero telemetry.
>
> **How it works:**
> - **Embedded Arti Tor (Rust):** Tor runs inside the Android app via JNI (`libarti_mobile.so`) — no Orbot or external VPN needed. DNS is fail-closed with Cloudflare/Quad9 DoH fallback for clearnet checks.
> - **Blind RAM-Only Dead-Drop Relay:** Encrypted envelopes sit in volatile RAM under random `dropId`s and hashed `readToken`s, padded to 512 B / 16 KB, and deleted on recipient ACK. You can self-host a private `.onion` relay in one command (`docker compose up -d`), via Umbrel/Start9/CasaOS/Terraform, or on a spare Android phone with the companion **Ghost Relay** app.
> - **Cryptography:** Standard OpenPGP (Ed25519 + X25519), AES-256-GCM groups, 30-digit Safety Numbers, monotonic `seq` anti-replay, and signed E2EE delivery receipts.
> - **Off-Grid Mesh:** BLE Mesh (~100m), Wi-Fi Direct (~200m), and LAN mDNS when internet is unavailable.
> - **Local Anti-Forensics:** Android Keystore AES-256-GCM storage, Ephemeral RAM-only mode, Protected RAM-only Media (`allowSave: false` by default), `FLAG_SECURE`, Duress PIN, and one-tap Panic Wipe.
>
> **Known limitations (documented in the README):**
> - Uses OpenPGP asymmetric subkeys rather than a per-message Double Ratchet (partial forward secrecy).
> - Relay operators can still observe random `dropId` timing and padded packet sizes unless you self-host or split traffic across backup relays.
>
> Signed APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) are built via GitHub Actions on every release, and F-Droid metadata is maintained in-repo. Feedback and security reviews are welcome.
