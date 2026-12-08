#!/bin/sh
set -eu

HS_DIR="/var/lib/tor/hidden_service"
TOR_DATA_BASE="/var/lib/tor/data"
TOR_DATA_DIR="${TOR_DATA_BASE}/tor"
HOSTNAME_FILE="${GK_ONION_HOSTNAME_FILE:-${HS_DIR}/hostname}"
RELAY_PORT="${PORT:-8765}"
TORRC_RUNTIME="/tmp/ghostkey-torrc"

case "$RELAY_PORT" in
    ''|*[!0-9]*)
        echo "[GhostKey Entrypoint] ERROR: Invalid PORT '$RELAY_PORT'" >&2
        exit 1
        ;;
esac
if [ "$RELAY_PORT" -lt 1 ] || [ "$RELAY_PORT" -gt 65535 ]; then
    echo "[GhostKey Entrypoint] ERROR: PORT out of range '$RELAY_PORT'" >&2
    exit 1
fi

if [ "$(id -u)" = "0" ]; then
    mkdir -p "$HS_DIR" "$TOR_DATA_BASE"
    chown -R ghostkey:ghostkey "$HS_DIR" "$TOR_DATA_BASE"
    chmod 700 "$HS_DIR" "$TOR_DATA_BASE"
    exec su-exec ghostkey "$0" "$@"
fi

mkdir -p "$HS_DIR" "$TOR_DATA_DIR"
chmod 700 "$HS_DIR" "$TOR_DATA_DIR"

cat > "$TORRC_RUNTIME" <<EOF
DataDirectory ${TOR_DATA_DIR}
HiddenServiceDir ${HS_DIR}
HiddenServiceVersion 3
HiddenServicePort 80 127.0.0.1:${RELAY_PORT}
AvoidDiskWrites 0
SafeLogging 1
Log notice stdout
SocksPort 0
HiddenServicePoWDefensesEnabled 1
EOF

TOR_PID=""
NODE_PID=""

cleanup() {
    if [ -n "$NODE_PID" ] && kill -0 "$NODE_PID" 2>/dev/null; then
        kill -TERM "$NODE_PID" 2>/dev/null || true
    fi
    if [ -n "$TOR_PID" ] && kill -0 "$TOR_PID" 2>/dev/null; then
        kill -TERM "$TOR_PID" 2>/dev/null || true
    fi
    if [ -n "$NODE_PID" ]; then
        wait "$NODE_PID" 2>/dev/null || true
    fi
    if [ -n "$TOR_PID" ]; then
        wait "$TOR_PID" 2>/dev/null || true
    fi
}

trap 'cleanup; exit 0' TERM INT

echo "[GhostKey Entrypoint] Starting Tor v3 Hidden Service..."
tor -f "$TORRC_RUNTIME" &
TOR_PID=$!

waited=0
max_wait=45
while [ ! -s "$HOSTNAME_FILE" ]; do
    if ! kill -0 "$TOR_PID" 2>/dev/null; then
        echo "[GhostKey Entrypoint] ERROR: Tor exited unexpectedly before generating ${HOSTNAME_FILE}" >&2
        exit 1
    fi
    if [ "$waited" -ge "$max_wait" ]; then
        echo "[GhostKey Entrypoint] ERROR: Timed out after ${max_wait}s waiting for ${HOSTNAME_FILE}" >&2
        cleanup
        exit 1
    fi
    sleep 1
    waited=$((waited + 1))
done

export GK_ONION_HOSTNAME_FILE="$HOSTNAME_FILE"

echo "[GhostKey Entrypoint] Onion hostname ready; launching GhostKey Blind Relay..."
node /app/server.js &
NODE_PID=$!

set +e
wait "$NODE_PID"
STATUS=$?
set -e

cleanup
exit "$STATUS"
