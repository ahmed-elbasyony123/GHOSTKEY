'use strict';

const crypto = require('crypto');
const cfg = require('./config');

class MailboxStore {
    constructor() {
        this.drops = new Map();
        this.unclaimedCount = 0;
        this.unclaimedBytes = 0;
        this.totalBytes = 0;
        this.rendezvousBytes = 0;
        this.authFailures = new Map();
        this.activeSubscriptions = new Map();
        this.rendezvous = new Map();
        this.registerWin = { start: Date.now(), count: 0 };
        this.rendezvousWin = { start: Date.now(), count: 0 };
        this.claimedSendWin = { start: Date.now(), count: 0 };
        this.unclaimedSendWin = { start: Date.now(), count: 0 };
        this.gcTimer = setInterval(() => this.runGc(), cfg.GC_INTERVAL_MS);
    }

    _consumeGlobalLimit(win, maxPerMin) {
        const now = Date.now();
        if ((now - win.start) >= 60000) {
            win.start = now;
            win.count = 0;
        }
        if (win.count >= maxPerMin) {
            return Math.max(1, Math.ceil((60000 - (now - win.start)) / 1000));
        }
        win.count++;
        return 0;
    }

    checkRegisterRateLimit() {
        return this._consumeGlobalLimit(this.registerWin, cfg.MAX_REGISTER_PER_MIN);
    }

    checkSendRateLimit(claimed = false) {
        if (claimed) {
            return this._consumeGlobalLimit(this.claimedSendWin, cfg.MAX_SENDS_PER_MIN);
        }
        return this._consumeGlobalLimit(
            this.unclaimedSendWin,
            Math.min(cfg.MAX_SENDS_PER_MIN, cfg.MAX_UNCLAIMED_SENDS_PER_MIN)
        );
    }

    setSendTokenHash(drop, sendTokenHash) {
        if (sendTokenHash === null || sendTokenHash === '') {
            drop.sendTokenHash = null;
            return { ok: true };
        }
        const norm = this.normId(sendTokenHash);
        if (!norm) return { ok: false, error: 'Invalid sendTokenHash' };
        drop.sendTokenHash = norm;
        return { ok: true };
    }

    _verifySendToken(drop, rawToken) {
        if (!drop || !drop.sendTokenHash) return true;
        if (typeof rawToken !== 'string' || rawToken.length === 0) return false;
        const computed = crypto.createHash('sha256').update(rawToken, 'utf8').digest('hex');
        const expectedBuf = Buffer.from(drop.sendTokenHash, 'utf8');
        const computedBuf = Buffer.from(computed, 'utf8');
        return expectedBuf.length === computedBuf.length && crypto.timingSafeEqual(expectedBuf, computedBuf);
    }

    normId(value) {
        return (typeof value === 'string' && cfg.ID_RE.test(value)) ? value.toLowerCase() : null;
    }

    deriveDropId(tokenHex) {
        const token = this.normId(tokenHex);
        if (!token) return null;
        return crypto.createHash('sha256').update('drop:' + token, 'utf8').digest('hex');
    }

    toWire(m) {
        return { id: m.id, ciphertext: m.ciphertext, createdAt: m.createdAt, ttl: m.ttl };
    }

    isExpired(m, now) {
        return (now - m.createdAt) >= m.ttl;
    }

    newDrop(now = Date.now(), claimed = false) {
        return {
            claimed,
            queue: [],
            queuedBytes: 0,
            lastActive: now,
            winStart: now,
            winCount: 0,
            winBytes: 0,
            hourWinStart: now,
            hourWinCount: 0,
            sendTokenHash: null
        };
    }

    parseTtlSeconds(value) {
        if (typeof value === 'number' && Number.isFinite(value) && value > 0) {
            return Math.min(Math.max(Math.floor(value), cfg.MIN_TTL_S), cfg.MAX_TTL_S);
        }
        return cfg.DEFAULT_TTL_S;
    }

    parseMessageIds(value) {
        if (!Array.isArray(value) || value.length > cfg.MAX_ACK_IDS) return null;
        const set = new Set();
        for (const id of value) {
            if (typeof id !== 'string' || id.length === 0 || id.length > 100) return null;
            set.add(id);
        }
        return set;
    }

    _filterDropQueue(drop, shouldRemove) {
        if (drop.queue.length === 0) return 0;
        const kept = [];
        let removed = 0;
        for (const m of drop.queue) {
            if (shouldRemove(m)) {
                this.totalBytes -= m.bytes;
                drop.queuedBytes = Math.max(0, (drop.queuedBytes || 0) - m.bytes);
                if (!drop.claimed) {
                    this.unclaimedBytes = Math.max(0, this.unclaimedBytes - m.bytes);
                }
                removed++;
            } else {
                kept.push(m);
            }
        }
        drop.queue = kept;
        return removed;
    }

    removeMessages(drop, idSet) {
        return this._filterDropQueue(drop, (m) => idSet.has(m.id));
    }

    purgeExpired(drop, now) {
        return this._filterDropQueue(drop, (m) => this.isExpired(m, now));
    }

    authenticate(dropId, tokenHex) {
        const token = this.normId(tokenHex);
        if (!token) return { ok: false, reason: 'unauthorized' };

        const expectedDropId = this.deriveDropId(token);
        const expectedBuf = expectedDropId ? Buffer.from(expectedDropId, 'utf8') : null;
        const dropBuf = dropId ? Buffer.from(dropId, 'utf8') : null;
        const isValidToken = expectedBuf && dropBuf &&
            expectedBuf.length === dropBuf.length &&
            crypto.timingSafeEqual(expectedBuf, dropBuf);

        const now = Date.now();
        const failRecord = this.authFailures.get(dropId);

        if (!isValidToken) {
            if (failRecord && failRecord.lockedUntil > now) {
                return { ok: false, reason: 'rate_limited' };
            }
            if (this.authFailures.size >= 10000) {
                for (const [k, v] of this.authFailures.entries()) {
                    if (now > v.lockedUntil && (now - v.winStart) > 300000) {
                        this.authFailures.delete(k);
                    }
                }
                if (this.authFailures.size >= 10000) {
                    let evictKey = null;
                    for (const [k, v] of this.authFailures.entries()) {
                        if (v.lockedUntil <= now) { evictKey = k; break; }
                    }
                    if (!evictKey) evictKey = this.authFailures.keys().next().value;
                    if (evictKey) this.authFailures.delete(evictKey);
                }
            }
            const rec = failRecord || { count: 0, winStart: now, lockedUntil: 0 };
            if (now - rec.winStart > 60000) { rec.winStart = now; rec.count = 0; }
            rec.count++;
            if (rec.count >= 15) rec.lockedUntil = now + 60000;
            this.authFailures.set(dropId, rec);
            return { ok: false, reason: 'unauthorized' };
        }

        this.authFailures.delete(dropId);
        let drop = this.drops.get(dropId);
        if (!drop) {
            if (this.drops.size >= cfg.MAX_ACTIVE_DROPS) return { ok: false, reason: 'capacity' };
            drop = this.newDrop(now, true);
            this.drops.set(dropId, drop);
        } else if (!drop.claimed) {
            let claimedBytes = 0;
            for (const m of drop.queue) claimedBytes += m.bytes;
            this.unclaimedBytes = Math.max(0, this.unclaimedBytes - claimedBytes);
            drop.claimed = true;
            this.unclaimedCount = Math.max(0, this.unclaimedCount - 1);
        }
        drop.lastActive = now;
        return { ok: true, drop };
    }

    enqueueMessage(dropId, ciphertext, ttlSeconds, sendToken = '') {
        const bytes = Buffer.byteLength(ciphertext, 'utf8');
        if (bytes > cfg.MAX_BODY_BYTES) return { ok: false, status: 413, error: 'Payload too large' };

        const now = Date.now();
        let drop = this.drops.get(dropId);
        const isClaimed = Boolean(drop && drop.claimed);
        if (drop && drop.sendTokenHash && !this._verifySendToken(drop, sendToken)) {
            // Charge invalid send-token attempts to the unclaimed quota so attackers cannot
            // exhaust claimedSendWin or the victim's per-drop hourly cap.
            const failRetry = this.checkSendRateLimit(false);
            if (failRetry > 0) {
                return { ok: false, status: 429, error: 'Rate limit exceeded', headers: { 'Retry-After': String(failRetry) } };
            }
            return { ok: false, status: 403, error: 'Send token required' };
        }
        const globalRetry = this.checkSendRateLimit(isClaimed);
        if (globalRetry > 0) {
            return { ok: false, status: 429, error: 'Rate limit exceeded', headers: { 'Retry-After': String(globalRetry) } };
        }
        if (!drop) {
            if (this.drops.size >= cfg.MAX_ACTIVE_DROPS || this.unclaimedCount >= cfg.MAX_UNCLAIMED_DROPS) {
                return { ok: false, status: 503, error: 'Relay at capacity' };
            }
        } else {
            this.purgeExpired(drop, now);
            if ((now - drop.winStart) >= 60000) {
                drop.winStart = now;
                drop.winCount = 0;
                drop.winBytes = 0;
            }
            if ((now - drop.hourWinStart) >= 3600000) {
                drop.hourWinStart = now;
                drop.hourWinCount = 0;
            }
            if (drop.winCount >= cfg.MAX_MESSAGES_PER_MINUTE) {
                const retry = Math.max(1, Math.ceil((60000 - (now - drop.winStart)) / 1000));
                return { ok: false, status: 429, error: 'Rate limit exceeded', headers: { 'Retry-After': String(retry) } };
            }
            if (drop.winBytes + bytes > cfg.MAX_BYTES_PER_MINUTE) {
                const retry = Math.max(1, Math.ceil((60000 - (now - drop.winStart)) / 1000));
                return { ok: false, status: 429, error: 'Rate limit exceeded', headers: { 'Retry-After': String(retry) } };
            }
            if (drop.hourWinCount >= cfg.MAX_MESSAGES_PER_HOUR) {
                const retry = Math.max(1, Math.ceil((3600000 - (now - drop.hourWinStart)) / 1000));
                return { ok: false, status: 429, error: 'Hourly rate limit exceeded', headers: { 'Retry-After': String(retry) } };
            }
            const queueCap = drop.claimed
                ? cfg.MAX_QUEUE_PER_DROP
                : Math.min(cfg.MAX_QUEUE_PER_DROP, cfg.MAX_QUEUE_UNCLAIMED_DROP);
            if (drop.queue.length >= queueCap || (drop.queuedBytes || 0) + bytes > cfg.MAX_BYTES_PER_DROP) {
                return { ok: false, status: 429, error: 'Mailbox full' };
            }
        }

        if (this.totalBytes + this.rendezvousBytes + bytes > cfg.MAX_TOTAL_BYTES) {
            return { ok: false, status: 503, error: 'Relay at capacity' };
        }
        if ((!drop || !drop.claimed) && (this.unclaimedBytes + bytes > cfg.MAX_UNCLAIMED_BYTES)) {
            return { ok: false, status: 503, error: 'Relay at capacity' };
        }

        if (!drop) {
            drop = this.newDrop(now, false);
            this.drops.set(dropId, drop);
            this.unclaimedCount++;
        }

        const record = {
            id: crypto.randomUUID(),
            ciphertext,
            createdAt: now,
            ttl: this.parseTtlSeconds(ttlSeconds) * 1000,
            bytes
        };
        drop.queue.push(record);
        drop.queuedBytes = (drop.queuedBytes || 0) + bytes;
        drop.winCount++;
        drop.winBytes = (drop.winBytes || 0) + bytes;
        drop.hourWinCount = (drop.hourWinCount || 0) + 1;
        this.totalBytes += bytes;
        if (!drop.claimed) this.unclaimedBytes += bytes;
        return { ok: true, record };
    }

    createRendezvous(slotId, sealedBlob, ttlMs) {
        const retryAfter = this._consumeGlobalLimit(this.rendezvousWin, cfg.MAX_RENDEZVOUS_PER_MIN);
        if (retryAfter > 0) {
            return {
                ok: false,
                status: 429,
                error: 'Rate limit exceeded',
                headers: { 'Retry-After': String(retryAfter) }
            };
        }
        const now = Date.now();
        this.purgeExpiredRendezvous(now);
        const existing = this.rendezvous.get(slotId);
        if (existing && now < existing.expiresAt) {
            return { ok: false, status: 409, error: 'Rendezvous slot already exists' };
        }
        if (existing) {
            this.rendezvousBytes = Math.max(0, this.rendezvousBytes - (existing.bytes || 0));
            this.rendezvous.delete(slotId);
        }
        const blobBytes = Buffer.byteLength(sealedBlob, 'utf8');
        if (this.rendezvous.size >= cfg.MAX_RENDEZVOUS_SLOTS ||
            this.totalBytes + this.rendezvousBytes + blobBytes > cfg.MAX_TOTAL_BYTES) {
            return { ok: false, status: 503, error: 'Server busy: rendezvous capacity reached' };
        }
        const expiresAt = now + ttlMs;
        this.rendezvous.set(slotId, { sealedBlob, bytes: blobBytes, createdAt: now, expiresAt });
        this.rendezvousBytes += blobBytes;
        return { ok: true, expiresAt };
    }

    claimRendezvous(slotId) {
        const now = Date.now();
        const entry = this.rendezvous.get(slotId);
        if (!entry) return null;
        this.rendezvous.delete(slotId);
        this.rendezvousBytes = Math.max(0, this.rendezvousBytes - (entry.bytes || 0));
        if (now >= entry.expiresAt) return null;
        return entry;
    }

    purgeExpiredRendezvous(now) {
        for (const [slotId, entry] of this.rendezvous.entries()) {
            if (now >= entry.expiresAt) {
                this.rendezvous.delete(slotId);
                this.rendezvousBytes = Math.max(0, this.rendezvousBytes - (entry.bytes || 0));
            }
        }
    }

    runGc() {
        const now = Date.now();
        this.purgeExpiredRendezvous(now);
        for (const [dropId, drop] of this.drops.entries()) {
            this.purgeExpired(drop, now);
            if (drop.queue.length > 0 || this.activeSubscriptions.has(dropId)) continue;
            if (!drop.claimed || (now - drop.lastActive) > cfg.CLAIM_IDLE_MS) {
                if (!drop.claimed) this.unclaimedCount = Math.max(0, this.unclaimedCount - 1);
                this.drops.delete(dropId);
            }
        }
        for (const [dropId, rec] of this.authFailures.entries()) {
            if (now > rec.lockedUntil && (now - rec.winStart) > 300000) {
                this.authFailures.delete(dropId);
            }
        }
    }

    close() {
        clearInterval(this.gcTimer);
    }
}

module.exports = { MailboxStore };
