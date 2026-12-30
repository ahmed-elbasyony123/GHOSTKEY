'use strict';

const fs = require('fs');
const path = require('path');
const cfg = require('./config');
const { getBuildInfo } = require('./buildInfo');

const BASE_HEADERS = {
    'Cache-Control': 'no-store, no-cache, must-revalidate, private',
    'Pragma': 'no-cache',
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
    'Content-Security-Policy': "default-src 'none'; script-src 'self'; style-src 'self'; style-src-attr 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; connect-src 'self' http: https: ws: wss:; frame-ancestors 'none'; object-src 'none'; base-uri 'none'; form-action 'none';",
    'Referrer-Policy': 'no-referrer'
};

const MIME_TYPES = {
    '.html': 'text/html; charset=utf-8',
    '.js': 'application/javascript; charset=utf-8',
    '.mjs': 'application/javascript; charset=utf-8',
    '.css': 'text/css; charset=utf-8',
    '.json': 'application/json; charset=utf-8',
    '.png': 'image/png',
    '.svg': 'image/svg+xml',
    '.ico': 'image/x-icon',
    '.webp': 'image/webp',
    '.woff2': 'font/woff2',
    '.txt': 'text/plain; charset=utf-8'
};

function sendJson(res, statusCode, data, extraHeaders, onDone) {
    if (res.headersSent || res.writableEnded) return;
    const body = JSON.stringify(data);
    res.writeHead(statusCode, Object.assign({
        'Content-Type': 'application/json; charset=utf-8',
        'Content-Length': Buffer.byteLength(body)
    }, BASE_HEADERS, extraHeaders || {}));
    res.end(body, onDone);
}

function rejectTooLarge(req, res) {
    if (res.headersSent || res.writableEnded) return;
    const sock = req.socket;
    req.removeAllListeners('data');
    if (!sock || sock.destroyed) {
        sendJson(res, 413, { error: 'Payload too large' }, { Connection: 'close' });
        return;
    }

    // RFC 9112 §9.6 lingering half-close: send 413 + Connection: close + TCP FIN
    // while continuing to drain/discard incoming client bytes briefly so the client
    // reads the 413 cleanly instead of receiving a premature TCP RST (EPIPE/ECONNRESET).
    const body = JSON.stringify({ error: 'Payload too large' });
    const headers = Object.assign({
        'Content-Type': 'application/json; charset=utf-8',
        'Content-Length': Buffer.byteLength(body),
        'Connection': 'close'
    }, BASE_HEADERS);
    let raw = 'HTTP/1.1 413 Payload Too Large\r\n';
    for (const [k, v] of Object.entries(headers)) {
        raw += `${k}: ${v}\r\n`;
    }
    raw += '\r\n' + body;

    let drained = 0;
    const maxLingerBytes = cfg.MAX_BODY_BYTES * 2;
    let settled = false;
    const cleanup = () => {
        if (settled) return;
        settled = true;
        clearTimeout(killer);
    };
    const killer = setTimeout(() => {
        cleanup();
        try { sock.destroy(); } catch (_) {}
    }, 2000);
    if (typeof killer.unref === 'function') killer.unref();

    req.on('data', (chunk) => {
        drained += chunk.length;
        if (drained > maxLingerBytes) {
            cleanup();
            try { sock.destroy(); } catch (_) {}
        }
    });
    sock.once('end', () => {
        cleanup();
        try { sock.destroy(); } catch (_) {}
    });
    sock.once('close', cleanup);
    sock.once('error', cleanup);

    try {
        sock.write(raw, () => {
            try { sock.end(); } catch (_) {}
        });
    } catch (_) {
        cleanup();
        try { sock.destroy(); } catch (_) {}
    }
}

function mailboxToken(req) {
    const h = req.headers['x-mailbox-token'];
    return typeof h === 'string' ? h.trim() : '';
}

function replyAuthFailure(res, result) {
    if (result.reason === 'capacity') return sendJson(res, 503, { error: 'Relay at capacity' });
    if (result.reason === 'rate_limited') {
        return sendJson(res, 429, { error: 'Too many authentication failures, try again shortly' }, { 'Retry-After': '60' });
    }
    return sendJson(res, 401, { error: 'Unauthorized' });
}

function createHttpHandler(store, wsHub) {
    let activeJsonReads = 0;
    let activeBodyBytes = 0;
    const buildInfo = getBuildInfo();

    function readJsonBody(req, res) {
        return new Promise((resolve) => {
            const ct = req.headers['content-type'];
            if (typeof ct !== 'string' || !ct.toLowerCase().includes('application/json')) {
                sendJson(res, 415, { error: 'Unsupported media type; application/json expected' });
                return resolve(null);
            }
            const rawCl = req.headers['content-length'];
            if (rawCl !== undefined && !/^\d{1,15}$/.test(String(rawCl).trim())) {
                sendJson(res, 400, { error: 'Invalid Content-Length' });
                return resolve(null);
            }
            const declared = rawCl !== undefined ? Number(rawCl) : NaN;
            if (Number.isFinite(declared) && declared > cfg.MAX_BODY_BYTES) {
                rejectTooLarge(req, res);
                return resolve(null);
            }
            if (
                activeJsonReads >= cfg.MAX_CONCURRENT_BODIES ||
                (Number.isFinite(declared) && declared > 0 && activeBodyBytes + declared > cfg.MAX_INFLIGHT_BODY_BYTES)
            ) {
                sendJson(res, 503, { error: 'Relay busy; try again shortly' }, { 'Retry-After': '5' });
                req.destroy();
                return resolve(null);
            }

            activeJsonReads++;
            const chunks = [];
            let size = 0;
            let finished = false;
            let cleaned = false;

            const cleanup = () => {
                if (cleaned) return;
                cleaned = true;
                activeJsonReads = Math.max(0, activeJsonReads - 1);
                activeBodyBytes = Math.max(0, activeBodyBytes - size);
                chunks.length = 0;
            };

            req.on('data', (chunk) => {
                if (finished) return;
                if (size + chunk.length > cfg.MAX_BODY_BYTES) {
                    finished = true;
                    cleanup();
                    rejectTooLarge(req, res);
                    return resolve(null);
                }
                if (activeBodyBytes + chunk.length > cfg.MAX_INFLIGHT_BODY_BYTES) {
                    finished = true;
                    cleanup();
                    sendJson(res, 503, { error: 'Relay busy; try again shortly' }, { 'Retry-After': '5' });
                    req.destroy();
                    return resolve(null);
                }
                size += chunk.length;
                activeBodyBytes += chunk.length;
                chunks.push(chunk);
            });

            req.on('end', () => {
                if (finished) return;
                finished = true;
                let parsed;
                try {
                    parsed = JSON.parse(Buffer.concat(chunks).toString('utf8'));
                } catch (_) {
                    cleanup();
                    sendJson(res, 400, { error: 'Malformed JSON payload' });
                    return resolve(null);
                }
                cleanup();
                if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
                    sendJson(res, 400, { error: 'JSON object expected' });
                    return resolve(null);
                }
                resolve(parsed);
            });

            const abort = () => {
                if (finished) return;
                finished = true;
                cleanup();
                resolve(null);
            };
            req.on('error', abort);
            req.on('close', abort);
        });
    }

    async function handleApi(req, res, pathname) {
        if (String(req.headers['sec-fetch-site'] || '').trim().toLowerCase() === 'cross-site') {
            return sendJson(res, 403, { error: 'Cross-site requests forbidden' });
        }

        if (req.method === 'GET' && pathname === '/api/v2/ping') {
            return sendJson(res, 200, { status: 'ok', timestamp: Date.now() });
        }

        if (req.method === 'GET' && pathname === '/api/v2/relay-info') {
            return sendJson(res, 200, {
                protocol: 2,
                ramOnly: true,
                webUiEnabled: cfg.SERVE_WEB_UI,
                buildSha256: buildInfo.buildSha256
            });
        }

        if (req.method === 'POST' && pathname === '/api/v2/register') {
            const retry = store.checkRegisterRateLimit();
            if (retry > 0) {
                return sendJson(res, 429, { error: 'Rate limit exceeded' }, { 'Retry-After': String(retry) });
            }
            const data = await readJsonBody(req, res);
            if (!data) return;
            const dropId = store.normId(data.dropId);
            if (!dropId) return sendJson(res, 400, { error: 'Invalid dropId' });
            const auth = store.authenticate(dropId, mailboxToken(req));
            if (!auth.ok) return replyAuthFailure(res, auth);
            if (Object.prototype.hasOwnProperty.call(data, 'sendTokenHash')) {
                const tokenRes = store.setSendTokenHash(auth.drop, data.sendTokenHash);
                if (!tokenRes.ok) return sendJson(res, 400, { error: tokenRes.error });
            }
            return sendJson(res, 200, { success: true });
        }

        if (req.method === 'POST' && pathname === '/api/v2/send') {
            const data = await readJsonBody(req, res);
            if (!data) return;
            const dropId = store.normId(data.dropId);
            if (!dropId) return sendJson(res, 400, { error: 'Invalid dropId' });
            if (typeof data.ciphertext !== 'string' || data.ciphertext.length === 0) {
                return sendJson(res, 400, { error: 'Ciphertext is required' });
            }
            const headerSendToken = typeof req.headers['x-send-token'] === 'string' ? req.headers['x-send-token'].trim() : '';
            const bodySendToken = typeof data.sendToken === 'string' ? data.sendToken.trim() : '';
            const enq = store.enqueueMessage(dropId, data.ciphertext, data.ttlSeconds, headerSendToken || bodySendToken);
            if (!enq.ok) return sendJson(res, enq.status, { error: enq.error }, enq.headers);
            wsHub.pushLive(dropId, enq.record);
            return sendJson(res, 200, { success: true, messageId: enq.record.id });
        }

        if (req.method === 'GET' && pathname.startsWith('/api/v2/inbox/')) {
            const dropId = store.normId(pathname.slice('/api/v2/inbox/'.length));
            if (!dropId) return sendJson(res, 400, { error: 'Invalid dropId' });
            const auth = store.authenticate(dropId, mailboxToken(req));
            if (!auth.ok) return replyAuthFailure(res, auth);

            const drop = auth.drop;
            store.purgeExpired(drop, Date.now());
            const messages = [];
            let budget = 0;
            let more = false;
            for (const m of drop.queue) {
                if (messages.length > 0 && budget + m.bytes > cfg.INBOX_RESPONSE_BYTES) {
                    more = true;
                    break;
                }
                budget += m.bytes;
                messages.push(store.toWire(m));
            }
            return sendJson(res, 200, { dropId, count: messages.length, more, messages });
        }

        if (req.method === 'POST' && pathname === '/api/v2/ack') {
            const data = await readJsonBody(req, res);
            if (!data) return;
            const dropId = store.normId(data.dropId);
            if (!dropId) return sendJson(res, 400, { error: 'Invalid dropId' });
            const auth = store.authenticate(dropId, mailboxToken(req));
            if (!auth.ok) return replyAuthFailure(res, auth);

            const ids = store.parseMessageIds(data.messageIds);
            if (!ids) return sendJson(res, 400, { error: 'messageIds must be an array of strings' });
            const removed = store.removeMessages(auth.drop, ids);
            return sendJson(res, 200, { success: true, removed });
        }

        if (req.method === 'POST' && pathname === '/api/v2/rendezvous') {
            const data = await readJsonBody(req, res);
            if (!data) return;
            const slotId = store.normId(data.slotId);
            if (!slotId) return sendJson(res, 400, { error: 'Invalid slotId' });
            if (typeof data.sealedBlob !== 'string' || !data.sealedBlob) {
                return sendJson(res, 400, { error: 'sealedBlob must be a non-empty string' });
            }
            if (Buffer.byteLength(data.sealedBlob, 'utf8') > cfg.MAX_RENDEZVOUS_BYTES) {
                return sendJson(res, 413, { error: 'sealedBlob exceeds size limit' });
            }
            const rawTtl = Number.isFinite(Number(data.ttlSeconds))
                ? Number(data.ttlSeconds)
                : cfg.RENDEZVOUS_DEFAULT_TTL_S;
            const ttlSeconds = Math.max(
                cfg.RENDEZVOUS_MIN_TTL_S,
                Math.min(cfg.RENDEZVOUS_MAX_TTL_S, Math.floor(rawTtl))
            );
            const result = store.createRendezvous(slotId, data.sealedBlob, ttlSeconds * 1000);
            if (!result.ok) return sendJson(res, result.status, { error: result.error }, result.headers);
            return sendJson(res, 200, {
                success: true,
                slotId,
                expiresAt: result.expiresAt,
                ttlSeconds
            });
        }

        const rvMatch = req.method === 'GET' && pathname.match(/^\/api\/v2\/rendezvous\/([0-9a-fA-F]{64})$/);
        if (rvMatch) {
            const slotId = rvMatch[1].toLowerCase();
            const entry = store.claimRendezvous(slotId);
            if (!entry) return sendJson(res, 404, { error: 'Rendezvous slot not found or expired' });
            return sendJson(res, 200, {
                sealedBlob: entry.sealedBlob,
                createdAt: entry.createdAt
            });
        }

        return sendJson(res, 404, { error: 'Endpoint not found' });
    }

    async function serveStatic(req, res, pathname) {
        let decoded;
        try { decoded = decodeURIComponent(pathname); } catch (_) { return sendJson(res, 400, { error: 'Bad request' }); }
        if (decoded.includes('\0')) return sendJson(res, 400, { error: 'Bad request' });

        const safePath = (decoded === '/' || decoded === '/app' || decoded === '/app/') ? '/index.html' : decoded;
        const filePath = path.resolve(cfg.PUBLIC_DIR, '.' + safePath);
        if (!(filePath === cfg.PUBLIC_DIR || filePath.startsWith(cfg.PUBLIC_DIR + path.sep))) {
            return sendJson(res, 404, { error: 'Not found' });
        }
        if (path.basename(filePath).startsWith('.')) return sendJson(res, 404, { error: 'Not found' });

        let stat;
        try { stat = await fs.promises.stat(filePath); } catch (_) { return sendJson(res, 404, { error: 'Not found' }); }
        if (!stat.isFile()) return sendJson(res, 404, { error: 'Not found' });

        try {
            const real = await fs.promises.realpath(filePath);
            if (!(real === cfg.PUBLIC_DIR || real.startsWith(cfg.PUBLIC_DIR + path.sep))) {
                return sendJson(res, 404, { error: 'Not found' });
            }
        } catch (_) {
            return sendJson(res, 404, { error: 'Not found' });
        }

        res.writeHead(200, Object.assign({
            'Content-Type': MIME_TYPES[path.extname(filePath).toLowerCase()] || 'application/octet-stream',
            'Content-Length': stat.size
        }, BASE_HEADERS));

        if (req.method === 'HEAD') return res.end();

        const stream = fs.createReadStream(filePath);
        res.on('close', () => { if (!stream.destroyed) stream.destroy(); });
        stream.on('error', () => {
            if (!res.headersSent) sendJson(res, 500, { error: 'Internal error' });
            else res.destroy();
        });
        stream.pipe(res);
    }

    return async function handleRequest(req, res) {
        let pathname;
        try { pathname = new URL(req.url, 'http://localhost').pathname; } catch (_) { return sendJson(res, 400, { error: 'Bad request' }); }
        if (pathname.startsWith('/api/')) return handleApi(req, res, pathname);
        if (!cfg.SERVE_WEB_UI) return sendJson(res, 404, { error: 'Web UI disabled on this relay' });
        if (req.method === 'GET' || req.method === 'HEAD') return serveStatic(req, res, pathname);
        return sendJson(res, 404, { error: 'Endpoint not found' });
    };
}

module.exports = { createHttpHandler, sendJson };
