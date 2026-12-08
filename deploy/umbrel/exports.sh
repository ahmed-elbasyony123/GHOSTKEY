#!/bin/sh
# Umbrel app exports for GhostKey Blind Relay

HOSTNAME_FILE="${APP_DATA_DIR:-/embassy}/hidden_service/hostname"
if [ -r "$HOSTNAME_FILE" ]; then
    ONION_HOST="$(tr -d ' \t\r\n' < "$HOSTNAME_FILE" | tr '[:upper:]' '[:lower:]')"
    if printf '%s\n' "$ONION_HOST" | grep -Eq '^[a-z2-7]{56}\.onion$'; then
        export APP_GHOSTKEY_RELAY_ONION_URL="http://${ONION_HOST}"
        export APP_GHOSTKEY_RELAY_DEEP_LINK="ghostkey://relay?url=http%3A%2F%2F${ONION_HOST}"
    fi
fi
