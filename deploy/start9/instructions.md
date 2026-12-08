# GhostKey Blind Relay on StartOS

GhostKey Blind Relay runs in **API-only mode** (`GK_SERVE_WEB_UI=0`) with all encrypted dead-drop mailboxes held strictly in volatile RAM. No clearnet ports are opened.

## Connecting GhostKey Android

1. Open **GhostKey Blind Relay** in your StartOS dashboard.
2. Go to **Interfaces** → **GhostKey Wire v2 Relay** and copy the **Tor Address** (`http://<56-char>.onion`), or view **Logs** to scan the terminal QR code directly.
3. On your phone, open **GhostKey** → **Settings** → **Relay** → **Import Relay** (or tap **Scan QR**) and paste/scan the `.onion` address.
4. GhostKey routes automatically over its embedded Rust **Arti** Tor engine and verifies the relay's `/api/v2/relay-info` `buildSha256`.

## Security & Backups

- **RAM-only storage:** Restarting the service clears all queued encrypted envelopes and ephemeral rendezvous slots.
- **Hidden service key:** StartOS backups preserve only your Tor `.onion` identity key so contacts do not need to re-import a new relay address after restore.
