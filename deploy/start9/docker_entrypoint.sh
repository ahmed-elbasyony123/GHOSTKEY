#!/bin/sh
set -eu

export GK_SERVE_WEB_UI="${GK_SERVE_WEB_UI:-0}"
export PORT="${PORT:-8765}"

# When StartOS manages Tor via interfaces.relay.tor-config, it forwards Tor port 80
# into this container's port 8765 on the isolated StartOS container bridge.
# Set START9_USE_BUNDLED_TOR=1 to delegate to the bundled Tor v3 entrypoint instead.
if [ "${START9_USE_BUNDLED_TOR:-0}" = "1" ]; then
    exec /app/docker-entrypoint.sh
fi

export HOST="${HOST:-0.0.0.0}"
if [ -n "${TOR_ADDRESS:-}" ] && [ -z "${GK_ONION_HOSTNAME:-}" ]; then
    export GK_ONION_HOSTNAME="$TOR_ADDRESS"
fi

echo "[GhostKey Start9] Starting GhostKey Blind Relay (API-only, RAM mailboxes)..."
exec node /app/server.js
