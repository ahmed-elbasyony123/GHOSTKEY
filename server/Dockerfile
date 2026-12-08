FROM node:22-alpine

RUN apk add --no-cache tor su-exec \
    && addgroup -g 10001 -S ghostkey \
    && adduser -u 10001 -S -G ghostkey -H -D ghostkey \
    && mkdir -p /app /var/lib/tor/hidden_service /var/lib/tor/data \
    && chown -R ghostkey:ghostkey /app /var/lib/tor \
    && chmod 700 /var/lib/tor/hidden_service /var/lib/tor/data

WORKDIR /app

COPY --chown=ghostkey:ghostkey package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force

COPY --chown=ghostkey:ghostkey server.js torrc docker-entrypoint.sh ./
COPY --chown=ghostkey:ghostkey lib ./lib
COPY --chown=ghostkey:ghostkey public ./public

RUN chmod 755 /app/docker-entrypoint.sh

ENV NODE_ENV=production \
    HOST=127.0.0.1 \
    PORT=8765 \
    GK_SERVE_WEB_UI=0 \
    GK_ONION_HOSTNAME_FILE=/var/lib/tor/hidden_service/hostname

USER ghostkey

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD node -e "fetch('http://127.0.0.1:' + (process.env.PORT || 8765) + '/api/v2/ping').then((r) => process.exit(r.ok ? 0 : 1)).catch(() => process.exit(1))"

ENTRYPOINT ["/app/docker-entrypoint.sh"]
