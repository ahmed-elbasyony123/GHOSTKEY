'use strict';
// Black-box tests for the v2 relay. Run: npm test  (spawns server.js on a free port)
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const net = require('node:net');
const path = require('node:path');
const crypto = require('node:crypto');
const WebSocket = require('ws');

const SERVER = path.join(__dirname, '..', 'server.js');
const hex32 = () => crypto.randomBytes(32).toString('hex');
const deriveDrop = (tok) => crypto.createHash('sha256').update('drop:' + tok, 'utf8').digest('hex');

function freePort() {
    return new Promise((resolve) => {
        const s = net.createServer().listen(0, '127.0.0.1', () => {
            const { port } = s.address();
            s.close(() => resolve(port));
        });
    });
}

async function start(env = {}) {
    const port = await freePort();
    const proc = spawn(process.execPath, [SERVER], {
        env: Object.assign({}, process.env, { PORT: String(port) }, env),
        stdio: ['ignore', 'pipe', 'pipe']
    });
    let out = '';
    proc.stdout.on('data', (d) => { out += d; });
    proc.stderr.on('data', (d) => { out += d; });
    for (let i = 0; i < 100 && !out.includes('listening'); i++) await new Promise((r) => setTimeout(r, 50));
    assert.ok(out.includes('listening'), 'server did not start: ' + out);
    const base = `http://127.0.0.1:${port}`;
    return {
        port, base, get output() { return out; },
        stop: () => new Promise((r) => { proc.on('exit', r); proc.kill(); }),
        req: (method, p, { body, token, headers } = {}) => fetch(base + p, {
            method,
            headers: Object.assign({}, token ? { 'X-Mailbox-Token': token } : {}, body !== undefined ? { 'Content-Type': 'application/json' } : {}, headers || {}),
            body: body === undefined ? undefined : (typeof body === 'string' ? body : JSON.stringify(body))
        })
    };
}

const send = (s, dropId, ciphertext = 'ct', extra = {}) => s.req('POST', '/api/v2/send', { body: Object.assign({ dropId, ciphertext }, extra) });

test('defaults: binds 127.0.0.1, neutral ping, no CORS/HSTS', async () => {
    const s = await start();
    try {
        assert.match(s.output, /http:\/\/127\.0\.0\.1:/);
        const r = await s.req('GET', '/api/v2/ping');
        assert.equal(r.status, 200);
        const j = await r.json();
        assert.deepEqual(Object.keys(j).sort(), ['status', 'timestamp']);
        assert.equal(j.status, 'ok');
        assert.equal(r.headers.get('access-control-allow-origin'), null);
        assert.equal(r.headers.get('strict-transport-security'), null);
        assert.equal((await s.req('GET', '/api/v1/ping')).status, 404);
    } finally { await s.stop(); }
});

test('auth: dropId derived from readToken, 401 on mismatch/missing, no counts leaked, ACK required for deletion', async () => {
    const s = await start();
    try {
        const tok = hex32(), drop = deriveDrop(tok);
        const sent = await (await send(s, drop, 'hello')).json();
        assert.equal(sent.success, true);
        assert.deepEqual(Object.keys(sent).sort(), ['messageId', 'success']);

        let r = await s.req('GET', `/api/v2/inbox/${drop}`);
        assert.equal(r.status, 401);
        assert.ok(!JSON.stringify(await r.json()).includes('count'));

        r = await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok });   // valid owner
        assert.equal(r.status, 200);
        let j = await r.json();
        assert.equal(j.count, 1);
        assert.equal(j.messages[0].ciphertext, 'hello');

        // not deleted by reading
        j = await (await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok })).json();
        assert.equal(j.count, 1);

        // other token cannot read or ACK (anti-squatting & anti-frontrunning)
        assert.equal((await s.req('GET', `/api/v2/inbox/${drop}`, { token: hex32() })).status, 401);
        assert.equal((await s.req('POST', '/api/v2/ack', { token: hex32(), body: { dropId: drop, messageIds: [j.messages[0].id] } })).status, 401);
        assert.equal((await s.req('GET', `/api/v2/inbox/${drop}`, { token: 'not-hex' })).status, 401);

        r = await s.req('POST', '/api/v2/ack', { token: tok, body: { dropId: drop, messageIds: [j.messages[0].id] } });
        assert.deepEqual(await r.json(), { success: true, removed: 1 });
        j = await (await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok })).json();
        assert.equal(j.count, 0);

        // register is idempotent for owner, 401 for others
        assert.equal((await s.req('POST', '/api/v2/register', { token: tok, body: { dropId: drop } })).status, 200);
        assert.equal((await s.req('POST', '/api/v2/register', { token: hex32(), body: { dropId: drop } })).status, 401);
        assert.equal((await s.req('GET', '/api/v2/inbox/short', { token: tok })).status, 400);
    } finally { await s.stop(); }
});

test('ttlSeconds validation never drops messages silently', async () => {
    const s = await start();
    try {
        const tok = hex32(), drop = deriveDrop(tok);
        for (const ttl of [undefined, NaN, 'abc', -5, 0, null, 1e12, 5]) {
            const r = await send(s, drop, 'x', ttl === undefined ? {} : { ttlSeconds: ttl });
            assert.equal(r.status, 200, `ttl=${ttl}`);
        }
        const j = await (await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok })).json();
        assert.equal(j.count, 8);
        for (const m of j.messages) assert.ok(m.ttl >= 60000 && m.ttl <= 86400000, 'ttl clamped, got ' + m.ttl);
    } finally { await s.stop(); }
});

test('input handling: bad JSON, bad ids, oversize body, odd Host, static path traversal', async () => {
    const s = await start();
    try {
        assert.equal((await s.req('POST', '/api/v2/send', { body: '{not json' })).status, 400);
        assert.equal((await send(s, 'zz'.repeat(32))).status, 400);
        assert.equal((await s.req('POST', '/api/v2/send', { body: { dropId: hex32() } })).status, 400);

        const big = await s.req('POST', '/api/v2/send', { body: JSON.stringify({ dropId: hex32(), ciphertext: 'a'.repeat(33 * 1024 * 1024) }) });
        assert.equal(big.status, 413);
        assert.equal((await s.req('GET', '/api/v2/ping')).status, 200, 'server survives oversize body');

        // malformed Host header must not crash the server
        await new Promise((resolve) => {
            const c = net.connect(s.port, '127.0.0.1', () => c.write('GET /api/v2/ping HTTP/1.1\r\nHost: bad host:::\r\nConnection: close\r\n\r\n'));
            let d = ''; c.on('data', (x) => { d += x; }); c.on('close', () => { assert.match(d, /^HTTP\/1\.1 (200|400)/); resolve(); });
        });

        for (const p of ['/..%2f..%2fserver.js', '/%2e%2e/server.js', '/../server.js', '/%00', '/..%5cserver.js']) {
            const r = await new Promise((resolve) => {
                const c = net.connect(s.port, '127.0.0.1', () => c.write(`GET ${p} HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n`));
                let d = ''; c.on('data', (x) => { d += x; }); c.on('close', () => resolve(d));
            });
            assert.doesNotMatch(r, /require\('http'\)/, 'must not leak server source for ' + p);
            assert.match(r, /^HTTP\/1\.1 (400|404)/, p);
        }
        const root = await s.req('GET', '/');
        assert.equal(root.status, 200);
        assert.match(root.headers.get('content-type'), /text\/html/);
    } finally { await s.stop(); }
});

test('per-dropId rate limit (30/min), queue cap, active-dropId cap, global RAM cap', async () => {
    let s = await start();
    try {
        const tok = hex32(), drop = deriveDrop(tok);
        assert.equal((await s.req('POST', '/api/v2/register', { token: tok, body: { dropId: drop } })).status, 200);
        for (let i = 0; i < 30; i++) assert.equal((await send(s, drop)).status, 200, 'msg ' + i);
        const r = await send(s, drop);
        assert.equal(r.status, 429);
        assert.ok(r.headers.get('retry-after'));
        assert.equal((await send(s, hex32())).status, 200, 'other dropIds unaffected');
    } finally { await s.stop(); }

    s = await start({ GK_MAX_QUEUE: '3', GK_MAX_MSG_PER_MIN: '1000' });
    try {
        const drop = hex32();
        for (let i = 0; i < 3; i++) assert.equal((await send(s, drop)).status, 200);
        assert.equal((await send(s, drop)).status, 429);
    } finally { await s.stop(); }

    s = await start({ GK_MAX_ACTIVE_DROPS: '3' });
    try {
        for (let i = 0; i < 3; i++) assert.equal((await send(s, hex32())).status, 200);
        assert.equal((await send(s, hex32())).status, 503);
        const tCap = hex32(), dCap = deriveDrop(tCap);
        assert.equal((await s.req('GET', `/api/v2/inbox/${dCap}`, { token: tCap })).status, 503);
    } finally { await s.stop(); }

    // Unclaimed drop spam cannot starve reserved slots for authenticated users
    s = await start({ GK_MAX_ACTIVE_DROPS: '4', GK_MAX_UNCLAIMED_DROPS: '2' });
    try {
        assert.equal((await send(s, hex32())).status, 200);
        assert.equal((await send(s, hex32())).status, 200);
        assert.equal((await send(s, hex32())).status, 503, 'unclaimed cap blocks excess spam');
        const tAuth = hex32(), dAuth = deriveDrop(tAuth);
        assert.equal((await s.req('GET', `/api/v2/inbox/${dAuth}`, { token: tAuth })).status, 200, 'reserved claimed slot succeeds');
    } finally { await s.stop(); }

    s = await start({ GK_MAX_TOTAL_BYTES: '1000' });
    try {
        const tok = hex32(), drop = deriveDrop(tok);
        assert.equal((await send(s, drop, 'a'.repeat(600))).status, 200);
        assert.equal((await send(s, hex32(), 'a'.repeat(600))).status, 503);
        // ACK frees accounted memory
        const j = await (await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok })).json();
        await s.req('POST', '/api/v2/ack', { token: tok, body: { dropId: drop, messageIds: [j.messages[0].id] } });
        assert.equal((await send(s, hex32(), 'a'.repeat(600))).status, 200);
    } finally { await s.stop(); }
});

function wsOpen(s, opts) {
    return new Promise((resolve, reject) => {
        const ws = new WebSocket(`ws://127.0.0.1:${s.port}/api/v2/live`, opts);
        ws.inbox = [];
        ws.on('message', (d) => ws.inbox.push(JSON.parse(d.toString())));
        ws.on('open', () => resolve(ws));
        ws.on('error', reject);
    });
}
const waitFor = async (fn, ms = 3000) => {
    const t = Date.now();
    while (Date.now() - t < ms) { const v = fn(); if (v) return v; await new Promise((r) => setTimeout(r, 25)); }
    throw new Error('timeout waiting for condition');
};

test('websocket: auth, backlog + live push, ACK over WS, multi-subscription, cleanup', async () => {
    const s = await start();
    try {
        const t1 = hex32(), d1 = deriveDrop(t1), t2 = hex32(), d2 = deriveDrop(t2);
        await send(s, d1, 'backlog-1');

        const ws = await wsOpen(s);
        ws.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: d1, readToken: t1 }));   // valid owner claims/subscribes
        await waitFor(() => ws.inbox.find((m) => m.type === 'SUBSCRIBED'));
        // an impostor with a different token on the same dropId must fail (anti-squatting)
        const imp = await wsOpen(s);
        imp.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: d1, readToken: hex32() }));
        await waitFor(() => imp.inbox.find((m) => m.type === 'AUTH_FAILED'));
        assert.ok(!imp.inbox.some((m) => m.type === 'MESSAGE'));
        imp.close();
        ws.close();

        // proper flow with known tokens on two dropIds from one socket
        const c = await wsOpen(s);
        c.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: d2, readToken: t2 }));
        const t3 = hex32(), d3 = deriveDrop(t3);
        c.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: d3, readToken: t3 }));
        await waitFor(() => c.inbox.filter((m) => m.type === 'SUBSCRIBED').length === 2);
        const sent = await (await send(s, d2, 'live-1')).json();
        const msg = await waitFor(() => c.inbox.find((m) => m.type === 'MESSAGE'));
        assert.equal(msg.message.ciphertext, 'live-1');
        assert.equal(msg.message.id, sent.messageId);

        // still queued until ACK
        let j = await (await s.req('GET', `/api/v2/inbox/${d2}`, { token: t2 })).json();
        assert.equal(j.count, 1);

        // ACK for a dropId this socket is not subscribed to is rejected
        c.send(JSON.stringify({ type: 'ACK', dropId: d1, messageIds: ['x'] }));
        await waitFor(() => c.inbox.find((m) => m.type === 'AUTH_FAILED'));

        c.send(JSON.stringify({ type: 'ACK', dropId: d2, messageIds: [msg.message.id] }));
        const acked = await waitFor(() => c.inbox.find((m) => m.type === 'ACKED'));
        assert.equal(acked.removed, 1);
        j = await (await s.req('GET', `/api/v2/inbox/${d2}`, { token: t2 })).json();
        assert.equal(j.count, 0);

        // re-subscribing delivers leftover backlog
        await send(s, d2, 'offline-1');
        c.close();
        await new Promise((r) => setTimeout(r, 100));
        const c2 = await wsOpen(s);
        c2.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: d2, readToken: t2 }));
        const bl = await waitFor(() => c2.inbox.find((m) => m.type === 'MESSAGE'));
        assert.equal(bl.message.ciphertext, 'offline-1');
        c2.close();
    } finally { await s.stop(); }
});

test('websocket: server heartbeat terminates connections that never pong', async () => {
    const s = await start({ GK_HEARTBEAT_MS: '150' });
    try {
        const dead = await wsOpen(s, { autoPong: false });
        const alive = await wsOpen(s);
        let deadClosed = false, aliveClosed = false;
        dead.on('close', () => { deadClosed = true; });
        alive.on('close', () => { aliveClosed = true; });
        await waitFor(() => deadClosed, 2000);
        await new Promise((r) => setTimeout(r, 400));
        assert.equal(aliveClosed, false, 'healthy connection must stay open');
        alive.close();
    } finally { await s.stop(); }
});

test('websocket: oversized frames (>32 MB) are refused', async () => {
    const s = await start();
    try {
        const ws = await wsOpen(s);
        const closed = new Promise((r) => ws.on('close', (code) => r(code)));
        ws.send('x'.repeat(32 * 1024 * 1024 + 10));
        const code = await closed;
        assert.ok(code === 1009 || code === 1006, 'connection must be closed, got ' + code);
        assert.equal((await s.req('GET', '/api/v2/ping')).status, 200, 'server survives');
    } finally { await s.stop(); }
});

test('rendezvous: create, atomic claim (burn-after-reading), conflict, validation, and limits', async () => {
    const s = await start({ GK_MAX_RENDEZVOUS_SLOTS: '2', GK_MAX_RENDEZVOUS_BYTES: '64' });
    try {
        const slot1 = '1'.repeat(64);
        const slot2 = '2'.repeat(64);
        const slot3 = '3'.repeat(64);

        const badId = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: 'bad', sealedBlob: 'abc' } });
        assert.equal(badId.status, 400);

        const tooBig = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot1, sealedBlob: 'x'.repeat(65) } });
        assert.equal(tooBig.status, 413);

        const created = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot1, sealedBlob: '{"v":1}', ttlSeconds: 300 } });
        assert.equal(created.status, 200);
        const createdJson = await created.json();
        assert.equal(createdJson.success, true);
        assert.equal(createdJson.ttlSeconds, 300);

        const dup = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot1, sealedBlob: '{"v":2}' } });
        assert.equal(dup.status, 409);

        const c2 = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot2, sealedBlob: '{"v":2}' } });
        assert.equal(c2.status, 200);

        const cap = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot3, sealedBlob: '{"v":3}' } });
        assert.equal(cap.status, 503);

        const claimed = await s.req('GET', `/api/v2/rendezvous/${slot1}`);
        assert.equal(claimed.status, 200);
        assert.equal((await claimed.json()).sealedBlob, '{"v":1}');

        const replay = await s.req('GET', `/api/v2/rendezvous/${slot1}`);
        assert.equal(replay.status, 404);

        // Slot freed after burn-after-reading allows creating slot3
        const c3 = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: slot3, sealedBlob: '{"v":3}' } });
        assert.equal(c3.status, 200);
    } finally { await s.stop(); }
});

test('hardening: WS origin same-host check, auth timeout, subscriber cap, rate limit', async () => {
    const s = await start({
        GK_WS_AUTH_TIMEOUT_MS: '150',
        GK_MAX_SUBSCRIBERS_PER_DROP: '2',
        GK_WS_MAX_MSGS_PER_MIN: '4'
    });
    try {
        // Cross-site .onion or mismatched localhost port is rejected with 403
        await assert.rejects(() => wsOpen(s, { headers: { Origin: 'http://evil1234567890.onion' } }), /403/);
        await assert.rejects(() => wsOpen(s, { headers: { Origin: 'http://localhost:9999' } }), /403/);

        // Same-origin (including custom HTTPS host or IPv6 loopback) is accepted
        const wsSame = await wsOpen(s, { headers: { Origin: `http://127.0.0.1:${s.port}` } });
        wsSame.close();
        const wsHttps = await wsOpen(s, { headers: { Host: 'relay.example.com', Origin: 'https://relay.example.com' } });
        wsHttps.close();
        const wsV6 = await wsOpen(s, { headers: { Host: `[::1]:${s.port}`, Origin: `http://[::1]:${s.port}` } });
        wsV6.close();

        // Unauthenticated socket without SUBSCRIBE is closed after WS_AUTH_TIMEOUT_MS
        const idle = await wsOpen(s);
        const idleClosed = await new Promise((resolve) => idle.on('close', (code) => resolve(code)));
        assert.equal(idleClosed, 4008);

        // Per-drop subscriber cap + per-socket message rate limit
        const tok = hex32(), drop = deriveDrop(tok);
        const sub1 = await wsOpen(s);
        const sub2 = await wsOpen(s);
        const sub3 = await wsOpen(s);
        sub1.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: drop, readToken: tok }));
        sub2.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: drop, readToken: tok }));
        await waitFor(() => sub1.inbox.find((m) => m.type === 'SUBSCRIBED'));
        await waitFor(() => sub2.inbox.find((m) => m.type === 'SUBSCRIBED'));

        sub3.send(JSON.stringify({ type: 'SUBSCRIBE', dropId: drop, readToken: tok }));
        const err3 = await waitFor(() => sub3.inbox.find((m) => m.type === 'ERROR'));
        assert.match(err3.error, /Too many subscribers/);

        for (let i = 0; i < 5; i++) sub1.send(JSON.stringify({ type: 'PING' }));
        const rl = await waitFor(() => sub1.inbox.find((m) => m.type === 'RATE_LIMITED'));
        assert.equal(rl.type, 'RATE_LIMITED');

        sub1.close();
        sub2.close();
        sub3.close();
    } finally { await s.stop(); }
});

test('hardening: unclaimed bytes cap, register/rendezvous rate limits, cross-site GET rendezvous protection', async () => {
    let s = await start({ GK_MAX_TOTAL_BYTES: '1000', GK_MAX_UNCLAIMED_BYTES: '400' });
    try {
        // Unclaimed drop spam cannot exhaust the reserved claimed-drop RAM pool
        assert.equal((await send(s, hex32(), 'a'.repeat(300))).status, 200);
        assert.equal((await send(s, hex32(), 'a'.repeat(200))).status, 503);

        const tok = hex32(), drop = deriveDrop(tok);
        assert.equal((await s.req('GET', `/api/v2/inbox/${drop}`, { token: tok })).status, 200);
        assert.equal((await send(s, drop, 'a'.repeat(400))).status, 200);
    } finally { await s.stop(); }

    s = await start({ GK_MAX_REGISTER_PER_MIN: '2', GK_MAX_RENDEZVOUS_PER_MIN: '2' });
    try {
        const t1 = hex32(), d1 = deriveDrop(t1);
        const t2 = hex32(), d2 = deriveDrop(t2);
        const t3 = hex32(), d3 = deriveDrop(t3);
        assert.equal((await s.req('POST', '/api/v2/register', { token: t1, body: { dropId: d1 } })).status, 200);
        assert.equal((await s.req('POST', '/api/v2/register', { token: t2, body: { dropId: d2 } })).status, 200);
        const regLimited = await s.req('POST', '/api/v2/register', { token: t3, body: { dropId: d3 } });
        assert.equal(regLimited.status, 429);
        assert.ok(regLimited.headers.get('retry-after'));

        const s1 = 'a'.repeat(64), s2 = 'b'.repeat(64), s3 = 'c'.repeat(64);
        assert.equal((await s.req('POST', '/api/v2/rendezvous', { body: { slotId: s1, sealedBlob: '1' } })).status, 200);
        assert.equal((await s.req('POST', '/api/v2/rendezvous', { body: { slotId: s2, sealedBlob: '2' } })).status, 200);
        const rvLimited = await s.req('POST', '/api/v2/rendezvous', { body: { slotId: s3, sealedBlob: '3' } });
        assert.equal(rvLimited.status, 429);

        // Cross-site GET to rendezvous must be rejected with 403 and must NOT burn the slot
        const xsite = await s.req('GET', `/api/v2/rendezvous/${s1}`, { headers: { 'Sec-Fetch-Site': 'cross-site' } });
        assert.equal(xsite.status, 403);
        const validClaim = await s.req('GET', `/api/v2/rendezvous/${s1}`);
        assert.equal(validClaim.status, 200);
        assert.equal((await validClaim.json()).sealedBlob, '1');
    } finally { await s.stop(); }
});

test('phase1: GK_SERVE_WEB_UI=0 disables static Web UI and /api/v2/relay-info exposes deterministic buildSha256', async () => {
    const sDefault = await start();
    let firstHash = '';
    try {
        const uiRoot = await sDefault.req('GET', '/');
        assert.equal(uiRoot.status, 200);
        const infoRes = await sDefault.req('GET', '/api/v2/relay-info');
        assert.equal(infoRes.status, 200);
        const info = await infoRes.json();
        assert.equal(info.protocol, 2);
        assert.equal(info.ramOnly, true);
        assert.equal(info.webUiEnabled, true);
        assert.match(info.buildSha256, /^[0-9a-f]{64}$/);
        firstHash = info.buildSha256;
    } finally { await sDefault.stop(); }

    const sApiOnly = await start({ GK_SERVE_WEB_UI: '0' });
    try {
        for (const p of ['/', '/index.html', '/app.js']) {
            const res = await sApiOnly.req('GET', p);
            assert.equal(res.status, 404, `expected 404 on ${p}`);
            assert.deepEqual(await res.json(), { error: 'Web UI disabled on this relay' });
        }
        const ping = await sApiOnly.req('GET', '/api/v2/ping');
        assert.equal(ping.status, 200);
        const infoRes = await sApiOnly.req('GET', '/api/v2/relay-info');
        assert.equal(infoRes.status, 200);
        const info = await infoRes.json();
        assert.equal(info.protocol, 2);
        assert.equal(info.ramOnly, true);
        assert.equal(info.webUiEnabled, false);
        assert.equal(info.buildSha256, firstHash, 'buildSha256 must be deterministic across instances');
    } finally { await sApiOnly.stop(); }
});

test('security hardening: binary WS frames rejected (1003), invalid Origin/scheme rejected, rendezvous counts against RAM cap', async () => {
    const s = await start({ GK_MAX_TOTAL_BYTES: '100', GK_MAX_RENDEZVOUS_BYTES: '80' });
    try {
        // Binary WS frames must be closed with 1003
        const ws = await wsOpen(s);
        const closed = new Promise((resolve) => ws.on('close', (code) => resolve(code)));
        ws.send(Buffer.from([1, 2, 3, 4]), { binary: true });
        assert.equal(await closed, 1003);

        // Pre-auth oversized frame (>8 KiB before SUBSCRIBED) must be refused with 1009
        const wsBigPreAuth = await wsOpen(s);
        const closedBig = new Promise((resolve) => wsBigPreAuth.on('close', (code) => resolve(code)));
        wsBigPreAuth.send('x'.repeat(16384));
        assert.equal(await closedBig, 1009);

        // Non-http(s) Origin must be refused (403) even when host matches
        await assert.rejects(() => wsOpen(s, { headers: { Origin: `ws://127.0.0.1:${s.port}` } }), /403/);

        // Rendezvous bytes count toward GK_MAX_TOTAL_BYTES and free on claim
        const s1 = 'a'.repeat(64);
        const s2 = 'b'.repeat(64);
        assert.equal((await s.req('POST', '/api/v2/rendezvous', { body: { slotId: s1, sealedBlob: 'x'.repeat(60) } })).status, 200);
        assert.equal((await send(s, hex32(), 'y'.repeat(50))).status, 503);
        assert.equal((await s.req('POST', '/api/v2/rendezvous', { body: { slotId: s2, sealedBlob: 'z'.repeat(50) } })).status, 503);
        assert.equal((await s.req('GET', `/api/v2/rendezvous/${s1}`)).status, 200);
        assert.equal((await send(s, hex32(), 'y'.repeat(50))).status, 200);
    } finally { await s.stop(); }
});

test('mailbox flood protection: per-drop byte cap, unclaimed queue cap, global send cap, optional sendTokenHash', async () => {
    const s = await start({
        GK_MAX_BYTES_PER_DROP: '100',
        GK_MAX_QUEUE: '10',
        GK_MAX_QUEUE_UNCLAIMED: '2',
        GK_MAX_MSG_PER_HOUR: '5',
        GK_MAX_SENDS_PER_MIN: '50'
    });
    try {
        // Unclaimed drop queue cap of 2
        const unclaimed = hex32();
        assert.equal((await send(s, unclaimed, 'm1')).status, 200);
        assert.equal((await send(s, unclaimed, 'm2')).status, 200);
        assert.equal((await send(s, unclaimed, 'm3')).status, 429);

        // Per-drop queued byte cap
        const byteTok = hex32();
        const byteDrop = deriveDrop(byteTok);
        assert.equal((await s.req('POST', '/api/v2/register', { token: byteTok, body: { dropId: byteDrop } })).status, 200);
        assert.equal((await send(s, byteDrop, 'a'.repeat(60))).status, 200);
        assert.equal((await send(s, byteDrop, 'b'.repeat(50))).status, 429);

        // Optional sendTokenHash enforcement + clearing
        const tok = hex32();
        const drop = deriveDrop(tok);
        const rawSendToken = 'secret-contact-send-token-123';
        const sendTokenHash = crypto.createHash('sha256').update(rawSendToken, 'utf8').digest('hex');

        // Reject invalid sendTokenHash format
        assert.equal((await s.req('POST', '/api/v2/register', {
            token: tok,
            body: { dropId: drop, sendTokenHash: 'not-hex' }
        })).status, 400);

        // Configure valid sendTokenHash
        assert.equal((await s.req('POST', '/api/v2/register', {
            token: tok,
            body: { dropId: drop, sendTokenHash }
        })).status, 200);

        // Missing or wrong sendToken rejected with 403
        assert.equal((await send(s, drop, 'blocked-no-token')).status, 403);
        assert.equal((await s.req('POST', '/api/v2/send', {
            body: { dropId: drop, ciphertext: 'blocked-bad-token', sendToken: 'wrong' }
        })).status, 403);

        // Valid sendToken via body or header succeeds
        assert.equal((await s.req('POST', '/api/v2/send', {
            body: { dropId: drop, ciphertext: 'allowed-body', sendToken: rawSendToken }
        })).status, 200);
        assert.equal((await s.req('POST', '/api/v2/send', {
            headers: { 'X-Send-Token': rawSendToken },
            body: { dropId: drop, ciphertext: 'allowed-header' }
        })).status, 200);

        // Clear sendTokenHash -> open again
        assert.equal((await s.req('POST', '/api/v2/register', {
            token: tok,
            body: { dropId: drop, sendTokenHash: null }
        })).status, 200);
        assert.equal((await send(s, drop, 'allowed-cleared')).status, 200);

        // Hourly sustained cap (5/hour) blocks 6th message on this drop
        assert.equal((await send(s, drop, 'm4')).status, 200);
        assert.equal((await send(s, drop, 'm5')).status, 200);
        assert.equal((await send(s, drop, 'm6')).status, 429);
    } finally { await s.stop(); }
});

test('N1/N2: unclaimed send flood cannot starve claimed mailboxes or bypass sendToken quota', async () => {
    const s = await start({
        GK_MAX_SENDS_PER_MIN: '50',
        GK_MAX_UNCLAIMED_SENDS_PER_MIN: '3'
    });
    try {
        // Claim a mailbox first
        const tok = hex32();
        const drop = deriveDrop(tok);
        assert.equal((await s.req('POST', '/api/v2/register', { token: tok, body: { dropId: drop } })).status, 200);

        // Exhaust the unclaimed global send quota with random unclaimed dropIds
        assert.equal((await send(s, hex32(), 'u1')).status, 200);
        assert.equal((await send(s, hex32(), 'u2')).status, 200);
        assert.equal((await send(s, hex32(), 'u3')).status, 200);
        assert.equal((await send(s, hex32(), 'u4')).status, 429);

        // Claimed mailbox MUST still succeed despite unclaimed quota being exhausted
        assert.equal((await send(s, drop, 'claimed-still-works')).status, 200);

        // Invalid sendToken charges unclaimed quota (429 when exhausted) rather than claimed quota
        const sendToken = 'valid-send-token-123';
        const sendTokenHash = crypto.createHash('sha256').update(sendToken, 'utf8').digest('hex');
        assert.equal((await s.req('POST', '/api/v2/register', {
            token: tok,
            body: { dropId: drop, sendTokenHash }
        })).status, 200);
        assert.equal((await s.req('POST', '/api/v2/send', {
            body: { dropId: drop, ciphertext: 'bad-tok', sendToken: 'wrong' }
        })).status, 429);
        assert.equal((await s.req('POST', '/api/v2/send', {
            body: { dropId: drop, ciphertext: 'good-tok', sendToken }
        })).status, 200);
    } finally { await s.stop(); }
});

test('N1 regression: attacker registering 20 claimed drops cannot starve victim claimed drop', async () => {
    const s = await start({
        GK_MAX_SENDS_PER_MIN: '600',
        GK_MAX_UNCLAIMED_SENDS_PER_MIN: '120',
        GK_MAX_REGISTER_PER_MIN: '60',
        GK_MAX_MSG_PER_MIN: '30'
    });
    try {
        const victimTok = hex32();
        const victimDrop = deriveDrop(victimTok);
        assert.equal((await s.req('POST', '/api/v2/register', { token: victimTok, body: { dropId: victimDrop } })).status, 200);

        // Attacker registers 20 drops and sends 600 messages (30 per drop)
        const attackerDrops = [];
        for (let i = 0; i < 20; i++) {
            const t = hex32();
            const d = deriveDrop(t);
            assert.equal((await s.req('POST', '/api/v2/register', { token: t, body: { dropId: d } })).status, 200);
            attackerDrops.push(d);
        }
        for (const d of attackerDrops) {
            for (let j = 0; j < 30; j++) {
                assert.equal((await send(s, d, `spam-${j}`)).status, 200);
            }
        }

        // Honest send to victim's claimed drop MUST still succeed (200, not 429)
        assert.equal((await send(s, victimDrop, 'honest-victim-msg')).status, 200);
    } finally { await s.stop(); }
});
