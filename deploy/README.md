# Self-Hosting GhostKey Blind Relay

Deploy your own private, RAM-only GhostKey Wire Protocol v2 relay over a hardened **Tor v3 Hidden Service** with **zero clearnet ports exposed**.

## Security Guarantees

- **Zero Disk Mailboxes:** Encrypted dead-drop queues, WebSocket subscriptions, and 5-minute rendezvous slots live strictly in volatile RAM. Restarting the container wipes all message state.
- **Zero Clearnet Exposure:** `server.js` binds to `127.0.0.1:8765`, `SocksPort 0` disables Tor client proxying, `HiddenServicePoWDefensesEnabled 1` mitigates DoS floods, and `GK_SERVE_WEB_UI=0` runs API-only mode.
- **Persistent `.onion` Identity Only:** Only `/var/lib/tor/hidden_service` is persisted across restarts so your `.onion` address stays stable.
- **Hardened Container:** Runs as unprivileged user `ghostkey` (`UID 10001`), read-only root filesystem, `cap_drop: [ALL]`, `no-new-privileges:true`, and 512 MiB memory limit.

---

## 1. Docker / Docker Compose (Linux, macOS, Windows, Raspberry Pi)

From the repository root:

```bash
docker compose up -d --build
```

Wait ~15–45 seconds for Tor v3 to bootstrap, then print the startup onboarding banner and scannable QR code:

```bash
docker logs ghostkey-relay
```

To restart cleanly (wipes RAM queues while keeping your `.onion` address):

```bash
docker compose restart
```

> **Raspberry Pi (ARM64 / ARMv7):** The `node:22-alpine` image supports `linux/arm64` and `linux/arm/v7` natively. Run the exact same `docker compose up -d --build` command on Raspberry Pi OS 64-bit.

---

## 2. Umbrel (UmbrelOS)

1. Copy [`deploy/umbrel/`](umbrel/) into your Umbrel custom app store or local apps directory as `ghostkey-relay`.
2. Install **GhostKey Blind Relay** from the Umbrel dashboard.
3. View container logs (`docker logs ghostkey-relay_server_1` or via Umbrel Troubleshoot) to scan the `.onion` QR code.
4. [`deploy/umbrel/exports.sh`](umbrel/exports.sh) exports `APP_GHOSTKEY_RELAY_ONION_URL` and `APP_GHOSTKEY_RELAY_DEEP_LINK` for Umbrel integrations.

---

## 3. Start9 (StartOS)

1. Package the files in [`deploy/start9/`](start9/) with your built `ghostkey-relay` image using `start-sdk pack`.
2. Sideload the `.s9pk` package in **StartOS → System → Sideload a Service**.
3. Open **GhostKey Blind Relay → Interfaces → GhostKey Wire v2 Relay** to copy the Tor v3 `.onion` address, or open **Logs** to scan the terminal QR.

---

## 4. CasaOS

1. Open **CasaOS → App Store → Custom Install → Import**.
2. Upload or paste [`deploy/casaos/docker-compose.yml`](casaos/docker-compose.yml) and click **Submit**.
3. Open the app's **Terminal & Logs** view to display and scan your `.onion` QR code.

---

## 5. Cloud-Init VPS (Any Ubuntu/Debian Cloud Provider)

When launching a new VPS (Hetzner, DigitalOcean, Vultr, Linode, AWS, etc.), paste [`deploy/cloud-init/ghostkey-relay.yaml`](cloud-init/ghostkey-relay.yaml) into the provider's **User Data / Cloud-Init** field.

Cloud-Init automatically:
1. Configures `ufw` to **deny all inbound traffic except SSH**.
2. Installs Docker and clones this repository into `/opt/ghostkey`.
3. Builds and starts the hardened `ghostkey-relay` container.

Once provisioned, SSH into your VPS and display the QR code:

```bash
ssh root@<VPS_IP> 'docker logs ghostkey-relay'
```

---

## 6. Terraform One-Click Preset (Hetzner Cloud)

```bash
cd deploy/terraform
terraform init
terraform apply \
  -var="hcloud_token=$HCLOUD_TOKEN" \
  -var="ssh_public_key=$(cat ~/.ssh/id_ed25519.pub)" \
  -var='ssh_allowed_cidrs=["YOUR.PUBLIC.IP/32"]'
```

After `terraform apply` completes, run the command printed in the `qr_logs_command` output:

```bash
$(terraform output -raw qr_logs_command)
```

---

## 7. Scanning the Startup QR into GhostKey Android

1. Run `docker logs ghostkey-relay` on your host/SSH session.
2. Open **GhostKey Android** → **Settings** → **Relay** → **Import Relay** (or **Scan QR**).
3. Point your camera at the terminal QR code (encodes `ghostkey://relay?url=http%3A%2F%2F<56-char>.onion`), or copy/open the `ghostkey://relay?url=...` / `https://www.owly.software/#relay=...` link.
4. GhostKey Android connects over its embedded **Arti** Tor engine, runs `/api/v2/ping` and `/api/v2/relay-info`, and displays the relay's `buildSha256` so you can compare it against `Build SHA256` printed in the server logs and [`server/relay-checksums.json`](../server/relay-checksums.json).
