// Safe rendering of chat messages, cards, and media for the GhostKey web console.
//
// Everything that comes from the other side (text, aliases, file names, MIME types, file data) is
// untrusted. Rules enforced here:
//   - no innerHTML / insertAdjacentHTML: elements are built strictly with DOM APIs and textContent
//   - inline <img> only for data:image/(png|jpeg|webp|gif);base64,<valid base64>; SVG is never inline
//   - audio and file attachments use Blob URLs; arbitrary files force application/octet-stream
//   - file names are sanitized for download

const INLINE_IMAGE = /^image\/(png|jpeg|webp|gif)$/i;
const AUDIO_TYPE = /^audio\/(mpeg|mp3|ogg|wav|x-wav|webm|mp4|aac|flac)$/i;
const BASE64 = /^[A-Za-z0-9+/]+={0,2}$/;

export function isInlineImageType(mime) {
    return typeof mime === 'string' && INLINE_IMAGE.test(mime.trim());
}

export function isPlayableAudioType(mime) {
    return typeof mime === 'string' && AUDIO_TYPE.test(mime.trim());
}

export function isValidBase64(value) {
    return typeof value === 'string' && value.length > 0 && value.length % 4 === 0 && BASE64.test(value);
}

/**
 * Returns true when the Web Console is served from a non-loopback remote host
 * (not 127.0.0.1, localhost, ::1, or local file: bundle), where a relay could tamper with JS.
 */
export function shouldWarnUntrustedWebHost(loc) {
    if (!loc || typeof loc !== 'object') return true;
    const protocol = String(loc.protocol || '').toLowerCase();
    if (protocol === 'file:') return false;
    const rawHost = String(loc.hostname || '').trim().toLowerCase().replace(/^\[|\]$/g, '');
    if (!rawHost) return true;
    return !['127.0.0.1', 'localhost', '::1'].includes(rawHost);
}

const V3_ONION_HOST_RE = /^[a-z2-7]{56}\.onion$/;
const BARE_V3_ONION_RE = /^[a-z2-7]{56}\.onion(?::\d{1,5})?\/?$/i;
const DNS_LABEL_RE = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;
const SAFE_PATH_RE = /^(?:\/[a-zA-Z0-9._~-]+)*\/?$/;
const FORBIDDEN_URL_CHARS_RE = /[\u0000-\u001f\u007f\s<>"'`\\\u202a-\u202e\u200e\u200f]/;
const CONTROL_OR_BIDI_RE = /[\u0000-\u001f\u007f\u202a-\u202e\u200e\u200f]/;
const MAX_RELAY_ENDPOINT_LENGTH = 512;
const MAX_RELAY_RAW_INPUT_LENGTH = 1536;

function isLoopbackHost(host) {
    return host === '127.0.0.1' || host === 'localhost' || host === '[::1]' || host === '::1';
}

function isValidIpv4(host) {
    const parts = host.split('.');
    if (parts.length !== 4) return false;
    return parts.every((part) => /^(?:0|[1-9]\d{0,2})$/.test(part) && Number(part) >= 0 && Number(part) <= 255);
}

function isValidClearnetHost(host) {
    if (!host || host.length > 253) return false;
    if (isValidIpv4(host)) {
        if (host === '0.0.0.0' || host === '255.255.255.255' || host.startsWith('0.')) return false;
        return true;
    }
    const labels = host.split('.');
    if (labels.length < 2) return false;
    return labels.every((label) => DNS_LABEL_RE.test(label));
}

function decodeRelayParam(raw) {
    try {
        return decodeURIComponent(String(raw).replace(/\+/g, '%20'));
    } catch (_) {
        return null;
    }
}

function parseRelayParamMap(rawQuery) {
    if (!rawQuery) return {};
    const out = {};
    for (const pair of String(rawQuery).split('&')) {
        if (!pair) continue;
        const eq = pair.indexOf('=');
        if (eq <= 0) continue;
        const key = decodeRelayParam(pair.slice(0, eq));
        const val = decodeRelayParam(pair.slice(eq + 1));
        if (key === null || val === null) return null;
        if (CONTROL_OR_BIDI_RE.test(key) || CONTROL_OR_BIDI_RE.test(val)) return null;
        const lk = key.toLowerCase();
        if (!(lk in out)) out[lk] = val;
    }
    return out;
}

function validateRelayEndpointUrl(raw, URLCtor = URL) {
    if (typeof raw !== 'string' || !raw || raw.length > MAX_RELAY_ENDPOINT_LENGTH) return null;
    if (FORBIDDEN_URL_CHARS_RE.test(raw)) return null;
    const candidate = BARE_V3_ONION_RE.test(raw) ? `http://${raw}` : raw;
    const lower = candidate.toLowerCase();
    if (!lower.startsWith('http://') && !lower.startsWith('https://')) return null;

    const afterScheme = candidate.slice(candidate.indexOf('://') + 3);
    if (!afterScheme || afterScheme.includes('?') || afterScheme.includes('#')) return null;
    const pathIdx = afterScheme.indexOf('/');
    const rawAuthority = pathIdx >= 0 ? afterScheme.slice(0, pathIdx) : afterScheme;
    const rawPrePath = pathIdx >= 0 ? afterScheme.slice(pathIdx) : '';
    if (!rawAuthority || rawAuthority.includes('@')) return null;
    let rawHost = rawAuthority;
    if (rawAuthority.startsWith('[')) {
        const closeBracket = rawAuthority.indexOf(']');
        if (closeBracket < 0) return null;
        rawHost = rawAuthority.slice(0, closeBracket + 1);
    } else {
        const colonIdx = rawAuthority.indexOf(':');
        if (colonIdx >= 0) rawHost = rawAuthority.slice(0, colonIdx);
    }
    if (rawPrePath) {
        if (!SAFE_PATH_RE.test(rawPrePath)) return null;
        if (rawPrePath.split('/').some((seg) => seg === '..' || seg === '.')) return null;
    }

    let parsed;
    try {
        parsed = new URLCtor(candidate);
    } catch (_) {
        return null;
    }
    if (parsed.username || parsed.password || parsed.search || parsed.hash) return null;
    const scheme = parsed.protocol.slice(0, -1).toLowerCase();
    if (scheme !== 'http' && scheme !== 'https') return null;

    const host = parsed.hostname.toLowerCase();
    if (!host || rawHost.toLowerCase() !== host) return null;
    if (parsed.port) {
        const portNum = Number(parsed.port);
        if (!/^\d{1,5}$/.test(parsed.port) || portNum < 1 || portNum > 65535) return null;
    }

    const rawPath = parsed.pathname === '/' ? '' : parsed.pathname;
    if (rawPath) {
        if (!SAFE_PATH_RE.test(rawPath)) return null;
        if (rawPath.split('/').some((seg) => seg === '..' || seg === '.')) return null;
    }
    const normalizedPath = rawPath.replace(/\/+$/, '');

    const isOnion = host === 'onion' || host.endsWith('.onion');
    const isLoopback = isLoopbackHost(host);
    if (isOnion) {
        if (!V3_ONION_HOST_RE.test(host)) return null;
    } else if (!isLoopback) {
        if (scheme !== 'https') return null;
        if (!isValidClearnetHost(host)) return null;
    }

    const formattedHost = host.includes(':') && !host.startsWith('[') ? `[${host}]` : host;
    const portSuffix = parsed.port ? `:${parsed.port}` : '';
    const normalizedUrl = `${scheme}://${formattedHost}${portSuffix}${normalizedPath}`;
    if (normalizedUrl.length > MAX_RELAY_ENDPOINT_LENGTH) return null;
    return { normalizedUrl, isOnion, isLoopback };
}

function buildParsedRelayConfig(rawPrimary, rawBackup, rawLabel, URLCtor) {
    const primary = validateRelayEndpointUrl(rawPrimary, URLCtor);
    if (!primary) return null;
    let backup = null;
    if (rawBackup) {
        backup = validateRelayEndpointUrl(rawBackup, URLCtor);
        if (!backup) return null;
    }
    const cleanBackupUrl = backup && backup.normalizedUrl !== primary.normalizedUrl ? backup.normalizedUrl : null;
    let cleanLabel = null;
    if (rawLabel) {
        if (CONTROL_OR_BIDI_RE.test(rawLabel)) return null;
        cleanLabel = rawLabel.replace(/[<>"'`]/g, '').trim().slice(0, 48) || null;
    }
    return {
        primaryUrl: primary.normalizedUrl,
        backupUrl: cleanBackupUrl,
        label: cleanLabel,
        isOnion: primary.isOnion || Boolean(backup && backup.isOnion && cleanBackupUrl)
    };
}

/**
 * Parses a GhostKey relay onboarding link (`ghostkey://relay?...`,
 * `https://[www.]owly.software/#relay=...`), bare Tor v3 `.onion` address, or direct relay URL.
 * Returns `{ primaryUrl, backupUrl, label, isOnion }` or `null` if invalid/insecure.
 */
export function parseRelayImportInput(rawInput, URLCtor = URL) {
    if (typeof rawInput !== 'string') return null;
    if (CONTROL_OR_BIDI_RE.test(rawInput)) return null;
    const trimmed = rawInput.trim();
    if (!trimmed || trimmed.length > MAX_RELAY_RAW_INPUT_LENGTH) return null;
    const lower = trimmed.toLowerCase();

    if (lower.startsWith('ghostkey://')) {
        const match = /^ghostkey:\/\/([^/?#]+)(\/?)(?:\?([^#]*))?$/i.exec(trimmed);
        if (!match) return null;
        const authority = match[1];
        if (authority.includes('@') || authority.toLowerCase() !== 'relay') return null;
        const params = parseRelayParamMap(match[3] || '');
        if (!params || !params.url) return null;
        return buildParsedRelayConfig(params.url, params.backup || null, params.name || params.label || null, URLCtor);
    }

    if (lower.startsWith('https://www.owly.software') || lower.startsWith('https://owly.software')) {
        let parsed;
        try {
            parsed = new URLCtor(trimmed);
        } catch (_) {
            return null;
        }
        if (parsed.protocol !== 'https:' || parsed.username || parsed.password) return null;
        const host = parsed.hostname.toLowerCase();
        if (host !== 'owly.software' && host !== 'www.owly.software') return null;
        const fragParams = parseRelayParamMap((parsed.hash || '').replace(/^#/, ''));
        const queryParams = parseRelayParamMap((parsed.search || '').replace(/^\?/, ''));
        if (fragParams === null || queryParams === null) return null;
        const source = ('relay' in fragParams) ? fragParams : ('relay' in queryParams) ? queryParams : null;
        if (!source || !source.relay) return null;
        let primaryCandidate = source.relay;
        let backupCandidate = source.backup || null;
        let labelCandidate = source.name || source.label || null;
        if (primaryCandidate.toLowerCase().startsWith('url=')) {
            const nested = parseRelayParamMap(primaryCandidate);
            if (!nested || !nested.url) return null;
            primaryCandidate = nested.url;
            if (!backupCandidate) backupCandidate = nested.backup || null;
            if (!labelCandidate) labelCandidate = nested.name || nested.label || null;
        }
        return buildParsedRelayConfig(primaryCandidate, backupCandidate, labelCandidate, URLCtor);
    }

    const endpoint = validateRelayEndpointUrl(trimmed, URLCtor);
    if (!endpoint) return null;
    return {
        primaryUrl: endpoint.normalizedUrl,
        backupUrl: null,
        label: null,
        isOnion: endpoint.isOnion
    };
}

export function renderDeliveryStatus(doc, msg, strings = {}) {
    if (!msg || !msg.isOutgoing) return null;
    const state = msg.deliveryState || 'SENT_TO_RELAY';
    if (state === 'FAILED') {
        const badge = el(doc, 'span', 'delivery-badge failed', '!');
        badge.title = strings.deliveryFailed || 'Delivery failed';
        return badge;
    }
    if (state === 'DELIVERED_E2EE') {
        const badge = el(doc, 'span', 'delivery-badge e2ee', '✓✓');
        badge.title = strings.deliveryDeliveredE2ee || 'Verified E2EE delivery receipt';
        return badge;
    }
    if (state === 'SENDING' || state === 'QUEUED') {
        const badge = el(doc, 'span', 'delivery-badge pending', '…');
        badge.title = strings.deliverySending || 'Sending';
        return badge;
    }
    const badge = el(doc, 'span', 'delivery-badge relay', '✓');
    badge.title = strings.deliverySentRelay || 'Accepted by relay';
    return badge;
}

/** A file name that is safe to hand to the download attribute. */
export function safeDownloadName(name) {
    let n = String(name || 'file');
    n = n.replace(/[\u0000-\u001f\u007f]/g, '').replace(/[\\/:*?"<>|]+/g, '_').replace(/^\.+/, '_').trim();
    if (n.length > 80) n = n.slice(0, 80);
    return n || 'file';
}

function el(doc, tag, className, text) {
    const node = doc.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
}

function renderMedia(doc, payload, ctx, isOutgoing = false) {
    const wrap = el(doc, 'div', 'media');
    const filename = String(payload.filename || 'file');
    const mime = String(payload.mimeType || 'application/octet-stream');
    const isProtectedRamOnly = !isOutgoing && payload.allowSave === false;

    if (isInlineImageType(mime) && isValidBase64(payload.data)) {
        const img = doc.createElement('img');
        img.className = 'media-image' + (isProtectedRamOnly ? ' protected-media' : '');
        img.alt = filename;
        img.src = `data:${mime.trim().toLowerCase()};base64,${payload.data}`;
        if (isProtectedRamOnly) {
            img.draggable = false;
            img.addEventListener('contextmenu', (e) => e.preventDefault());
        }
        wrap.appendChild(img);
        const caption = el(doc, 'div', 'media-name-row');
        caption.appendChild(el(doc, 'span', 'media-name', filename));
        if (isProtectedRamOnly) {
            caption.appendChild(el(doc, 'span', 'protected-media-badge', ctx.strings?.mediaProtectedBadge || 'RAM-Only'));
        }
        wrap.appendChild(caption);
        return wrap;
    }

    let bytes = null;
    try {
        bytes = ctx.decodeBase64(payload.data);
    } catch (e) {
        wrap.appendChild(el(doc, 'div', 'media-name', `${filename} (attachment could not be decoded)`));
        return wrap;
    }

    if (isPlayableAudioType(mime)) {
        const audio = doc.createElement('audio');
        audio.className = 'media-audio';
        audio.controls = true;
        if (isProtectedRamOnly && 'controlsList' in audio) {
            audio.setAttribute('controlsList', 'nodownload');
        }
        audio.src = ctx.createObjectUrl(bytes, mime.trim().toLowerCase());
        const label = filename.startsWith('voice_') ? `Voice note (${filename})` : filename;
        wrap.appendChild(el(doc, 'div', 'media-name', label));
        wrap.appendChild(audio);
        if (isProtectedRamOnly) {
            wrap.appendChild(el(doc, 'span', 'protected-media-badge', ctx.strings?.mediaProtectedBadge || 'RAM-Only'));
        }
        return wrap;
    }

    const card = el(doc, 'div', 'file-card' + (isProtectedRamOnly ? ' protected' : ''));
    card.appendChild(el(doc, 'span', 'file-name', filename));
    if (isProtectedRamOnly) {
        card.appendChild(el(doc, 'span', 'protected-media-badge', ctx.strings?.mediaProtectedBadge || 'RAM-Only'));
        wrap.appendChild(card);
        wrap.appendChild(el(doc, 'div', 'media-name', ctx.strings?.mediaProtectedFileHint || 'Protected RAM-only view · saving disabled by sender'));
        return wrap;
    }
    const link = doc.createElement('a');
    link.className = 'btn small';
    link.textContent = 'SAVE';
    link.href = ctx.createObjectUrl(bytes, 'application/octet-stream');
    link.download = safeDownloadName(filename);
    link.rel = 'noopener';
    card.appendChild(link);
    wrap.appendChild(card);
    wrap.appendChild(el(doc, 'div', 'media-name', `type: ${mime.slice(0, 60)}`));
    return wrap;
}

function renderSignature(doc, msg) {
    if (msg.isOutgoing) return null;
    if (msg.isUnverifiedRequest) return el(doc, 'div', 'sig-warn', 'UNVERIFIED CONTACT REQUEST');
    if (msg.isGroup && msg.signatureStatus !== 'VERIFIED') return el(doc, 'div', 'sig-ok', 'GROUP AES-256-GCM');
    if (msg.signatureStatus === 'VERIFIED') {
        const fp = msg.signerFingerprint ? ` \u00b7 ${msg.signerFingerprint.slice(0, 8)}` : '';
        return el(doc, 'div', 'sig-ok', `VERIFIED SIGNATURE${fp}`);
    }
    if (msg.signatureStatus === 'UNSIGNED') {
        return el(doc, 'div', 'sig-warn', 'UNSIGNED MESSAGE');
    }
    if (msg.signatureStatus === 'INVALID_SIGNATURE') {
        return el(doc, 'div', 'sig-warn', 'INVALID SIGNATURE \u2014 UNVERIFIED SENDER');
    }
    return null;
}

export const QUICK_REACTIONS = ['❤️', '👍', '😂', '😮', '😢', '🙏', '🔥'];

export function summarizePayload(payload) {
    if (!payload) return 'Message';
    if (payload.type === 'text') return payload.text.slice(0, 80);
    if (payload.type === 'media') return `[File: ${payload.filename || 'attachment'}]`;
    if (payload.type === 'poll') return `[Poll: ${payload.question || 'Poll'}]`;
    if (payload.type === 'poll_vote') return 'Voted in a poll';
    if (payload.type === 'reaction') return payload.emoji ? `Reacted ${payload.emoji}` : 'Reaction removed';
    if (payload.type === 'group_invite') return `[Group Invite: ${payload.groupName || 'Group'}]`;
    if (payload.type === 'introduction') return `[Introduction: ${payload.introAlias || 'Peer'}]`;
    return `[${payload.type || 'message'}]`;
}

export function getMessageReactions(messages, targetMsg) {
    if (!targetMsg) return [];
    const refs = new Set([targetMsg.id, targetMsg.payload?.msgId].filter(Boolean));
    if (refs.size === 0) return [];

    const latest = new Map();
    for (const [index, message] of messages.entries()) {
        const p = message.payload;
        if (message.failed || p?.type !== 'reaction' || !refs.has(p.targetMsgId)) continue;

        let reactorId = null;
        if (message.isOutgoing) {
            reactorId = 'self';
        } else if (message.signatureStatus === 'VERIFIED' && message.signerFingerprint) {
            reactorId = `fingerprint:${message.signerFingerprint.toUpperCase()}`;
        }
        if (!reactorId) continue;

        const ts = Number(message.timestamp || p.ts || 0);
        const prev = latest.get(reactorId);
        if (!prev || ts > prev.ts || (ts === prev.ts && index > prev.index)) {
            latest.set(reactorId, { emoji: String(p.emoji || '').trim(), ts, index });
        }
    }

    const counts = new Map();
    for (const [reactorId, entry] of latest.entries()) {
        if (!entry.emoji) continue;
        const bucket = counts.get(entry.emoji) || { emoji: entry.emoji, count: 0, reactedByMe: false };
        bucket.count += 1;
        if (reactorId === 'self') bucket.reactedByMe = true;
        counts.set(entry.emoji, bucket);
    }
    return [...counts.values()].sort((a, b) => (b.count - a.count) || (Number(b.reactedByMe) - Number(a.reactedByMe)));
}

export function getPollResults(messages, pollId) {
    const pollMessage = messages.find((message) =>
        message.payload?.type === 'poll' && message.payload.msgId === pollId
    );
    if (!pollMessage) return { countsByOption: {}, totalVotes: 0, hasVoted: false };

    const optionIds = new Set(pollMessage.payload.options.map((option) => option.id));
    const latestVotes = new Map();
    for (const [index, message] of messages.entries()) {
        const vote = message.payload;
        if (message.failed || vote?.type !== 'poll_vote' || vote.pollId !== pollId || !optionIds.has(vote.optionId)) continue;

        let voterId = null;
        if (message.isOutgoing) {
            voterId = 'self';
        } else if (message.signatureStatus === 'VERIFIED' && message.signerFingerprint) {
            voterId = `fingerprint:${message.signerFingerprint.toUpperCase()}`;
        } else if (message.isGroup && vote.senderAlias) {
            voterId = `group:${String(vote.senderAlias).trim().toLowerCase()}`;
        }
        if (!voterId) continue;

        const timestamp = Number(message.timestamp || vote.ts || 0);
        const previous = latestVotes.get(voterId);
        if (!previous || timestamp > previous.timestamp || (timestamp === previous.timestamp && index > previous.index)) {
            latestVotes.set(voterId, { optionId: vote.optionId, timestamp, index });
        }
    }

    const countsByOption = {};
    for (const vote of latestVotes.values()) {
        countsByOption[vote.optionId] = (countsByOption[vote.optionId] || 0) + 1;
    }
    return {
        countsByOption,
        totalVotes: latestVotes.size,
        hasVoted: latestVotes.has('self')
    };
}

function renderPollCard(doc, msg, payload, ctx) {
    const strings = ctx.strings || {};
    const result = typeof ctx.getPollResults === 'function'
        ? ctx.getPollResults(payload.msgId)
        : { countsByOption: {}, totalVotes: 0, hasVoted: false };
    const pendingVote = typeof ctx.hasPendingPollVote === 'function' &&
        ctx.hasPendingPollVote(payload.msgId);
    const hasVoted = result.hasVoted || pendingVote;
    const showResults = hasVoted || result.totalVotes > 0;
    const card = el(doc, 'div', 'poll-card');
    card.appendChild(el(doc, 'div', 'poll-question', payload.question));

    for (const option of payload.options) {
        const count = result.countsByOption[option.id] || 0;
        const fraction = result.totalVotes ? Math.min(1, count / result.totalVotes) : 0;
        const button = el(doc, 'button', 'poll-option');
        button.type = 'button';
        button.disabled = hasVoted;
        button.appendChild(el(doc, 'span', 'poll-option-label', option.text));
        if (showResults) button.appendChild(el(doc, 'span', 'poll-option-count', String(count)));
        if (showResults) {
            const track = el(doc, 'span', 'poll-progress');
            const fill = el(doc, 'span', 'poll-progress-fill');
            fill.style.width = `${fraction * 100}%`;
            track.appendChild(fill);
            button.appendChild(track);
        }
        button.addEventListener('click', () => {
            if (!hasVoted && typeof ctx.onPollVote === 'function') {
                ctx.onPollVote(payload.msgId, option.id, msg);
            }
        });
        card.appendChild(button);
    }

    const footer = pendingVote
        ? strings.pollVotePending || 'Sending vote...'
        : result.hasVoted
            ? `${strings.pollVoted || 'You voted'} · ${result.totalVotes} ${strings.pollVotes || 'votes'}`
            : showResults
                ? `${result.totalVotes} ${strings.pollVotes || 'votes'}`
                : strings.pollChooseOne || 'Choose one answer';
    card.appendChild(el(doc, 'div', 'poll-footer', footer));
    card.appendChild(el(
        doc,
        'div',
        'poll-privacy',
        strings.pollPrivacyNote || 'Only totals are shown; sender data may still identify voters.'
    ));
    return card;
}

function renderSpecialCard(doc, msg, payload, ctx) {
    if (payload.type === 'group_invite') {
        const card = el(doc, 'div', 'special-card');
        card.appendChild(el(doc, 'div', 'special-title', `Group Invite: ${payload.groupName || 'Encrypted Group'}`));
        card.appendChild(el(doc, 'div', 'special-meta', `Drop-ID: ${(payload.groupDropId || '').slice(0, 12)}...`));
        if (!msg.isOutgoing && typeof ctx.onJoinGroupInvite === 'function') {
            const alreadyJoined = typeof ctx.hasGroup === 'function' && ctx.hasGroup(payload.groupDropId);
            const btn = el(doc, 'button', 'btn small', alreadyJoined ? 'Joined' : 'Join Group');
            btn.type = 'button';
            btn.disabled = alreadyJoined;
            btn.addEventListener('click', () => ctx.onJoinGroupInvite(payload));
            card.appendChild(btn);
        }
        return card;
    }
    if (payload.type === 'introduction') {
        const card = el(doc, 'div', 'special-card');
        card.appendChild(el(doc, 'div', 'special-title', `Contact Introduction: ${payload.introAlias || 'Peer'}`));
        card.appendChild(el(doc, 'div', 'special-meta', `Drop-ID: ${(payload.introDropId || '').slice(0, 12)}...`));
        if (payload.introSafetyCode) {
            card.appendChild(el(doc, 'div', 'special-meta', `Safety Code: ${payload.introSafetyCode}`));
        }
        if (!msg.isOutgoing && typeof ctx.onAcceptIntroduction === 'function') {
            const btn = el(doc, 'button', 'btn small', 'Add Contact');
            btn.type = 'button';
            btn.addEventListener('click', () => ctx.onAcceptIntroduction(payload));
            card.appendChild(btn);
        }
        return card;
    }
    if (payload.type === 'group_control') {
        const desc = payload.action === 'key_rotate'
            ? `${payload.senderAlias || 'Member'} rotated the group AES-256 key`
            : payload.action === 'leave'
                ? `${payload.senderAlias || 'Member'} left the group`
                : `Group control: ${payload.action}`;
        return el(doc, 'div', 'system-note', desc);
    }
    if (payload.type === 'profile_update') {
        const who = payload.profileAlias || payload.senderAlias || 'Peer';
        return el(doc, 'div', 'system-note', `Profile updated (${who})`);
    }
    return null;
}

/**
 * Build the DOM node for one message.
 * msg: { id, isOutgoing, isGroup, timestamp, payload, failed, signatureStatus, signerFingerprint, ciphertext, showArmor }
 * ctx: { decodeBase64, createObjectUrl, onToggleArmor, onReply?, findMessageByWireId?, onJoinGroupInvite?, hasGroup?, onAcceptIntroduction?, getPollResults?, onPollVote? }
 */
export function renderBubble(doc, msg, ctx) {
    const wrapper = el(doc, 'div', 'bubble-row ' + (msg.isOutgoing ? 'out' : 'in'));
    const bubble = el(doc, 'div', 'bubble ' + (msg.isOutgoing ? 'out' : 'in'));

    const head = el(doc, 'div', 'bubble-head');
    const dirLabel = msg.isOutgoing
        ? 'OUTGOING'
        : (msg.isGroup && msg.payload?.senderAlias ? msg.payload.senderAlias : 'INCOMING');
    head.appendChild(el(doc, 'span', 'dir', dirLabel));

    const metaRight = el(doc, 'span', 'bubble-meta-right');
    if (msg.payload && typeof msg.payload.ttl === 'number' && msg.payload.ttl > 0) {
        metaRight.appendChild(el(doc, 'span', 'ttl-tag', `${msg.payload.ttl}s`));
    }
    metaRight.appendChild(el(doc, 'span', 'time', new Date(msg.timestamp).toLocaleTimeString()));
    const deliveryBadge = renderDeliveryStatus(doc, msg, ctx.strings);
    if (deliveryBadge) metaRight.appendChild(deliveryBadge);
    head.appendChild(metaRight);
    bubble.appendChild(head);

    const sig = renderSignature(doc, msg);
    if (sig) bubble.appendChild(sig);

    if (msg.payload && msg.payload.replyTo && typeof ctx.findMessageByWireId === 'function') {
        const quoted = ctx.findMessageByWireId(msg.payload.replyTo);
        const quoteBox = el(doc, 'div', 'reply-quote');
        const who = quoted
            ? (quoted.isOutgoing ? 'You' : (quoted.payload?.senderAlias || 'Peer'))
            : 'Quoted message';
        quoteBox.appendChild(el(doc, 'div', 'reply-quote-author', who));
        quoteBox.appendChild(el(doc, 'div', 'reply-quote-text', quoted ? summarizePayload(quoted.payload) : msg.payload.replyTo.slice(0, 10)));
        bubble.appendChild(quoteBox);
    }

    if (msg.failed) {
        bubble.appendChild(el(doc, 'p', 'text warn', 'Could not decrypt this message. It stays on the relay and is retried on the next connection.'));
    } else if (msg.unsupportedWire) {
        bubble.appendChild(el(doc, 'p', 'text warn', 'This message is not supported on this version of GhostKey.'));
    } else if (msg.payload && msg.payload.type === 'media') {
        bubble.appendChild(renderMedia(doc, msg.payload, ctx, Boolean(msg.isOutgoing)));
    } else if (msg.payload && msg.payload.type === 'poll') {
        bubble.appendChild(renderPollCard(doc, msg, msg.payload, ctx));
    } else if (msg.payload && (msg.payload.type === 'poll_vote' || msg.payload.type === 'reaction')) {
        bubble.appendChild(el(doc, 'p', 'text', ''));
    } else if (msg.payload && (msg.payload.type === 'group_invite' || msg.payload.type === 'introduction' || msg.payload.type === 'group_control' || msg.payload.type === 'profile_update')) {
        const card = renderSpecialCard(doc, msg, msg.payload, ctx);
        if (card) bubble.appendChild(card);
    } else {
        const text = msg.payload && typeof msg.payload.text === 'string' ? msg.payload.text : String(msg.fallbackText || '');
        bubble.appendChild(el(doc, 'p', 'text', text));
    }

    const reactions = typeof ctx.getMessageReactions === 'function' ? ctx.getMessageReactions(msg) : [];
    if (reactions.length > 0) {
        const bar = el(doc, 'div', 'reaction-bar');
        for (const r of reactions) {
            const chip = el(doc, 'button', 'reaction-chip' + (r.reactedByMe ? ' active' : ''));
            chip.type = 'button';
            chip.textContent = `${r.emoji} ${r.count}`;
            chip.addEventListener('click', () => {
                if (typeof ctx.onReact === 'function') ctx.onReact(msg, r.emoji);
            });
            bar.appendChild(chip);
        }
        bubble.appendChild(bar);
    }

    const foot = el(doc, 'div', 'bubble-foot');
    if (!msg.failed && !msg.unsupportedWire && typeof ctx.onReact === 'function') {
        const picker = el(doc, 'span', 'reaction-quick-row');
        const myEmoji = reactions.find((r) => r.reactedByMe)?.emoji || null;
        const quickList = Array.isArray(ctx.quickReactions) && ctx.quickReactions.length > 0
            ? ctx.quickReactions.slice(0, 12)
            : QUICK_REACTIONS.slice(0, 5);
        for (const emoji of quickList) {
            const cleanEmoji = String(emoji || '').trim();
            if (!cleanEmoji) continue;
            const qBtn = el(doc, 'button', 'reaction-quick-btn' + (myEmoji === cleanEmoji ? ' active' : ''), cleanEmoji);
            qBtn.type = 'button';
            qBtn.title = `React ${cleanEmoji}`;
            qBtn.addEventListener('click', () => ctx.onReact(msg, cleanEmoji));
            picker.appendChild(qBtn);
        }
        foot.appendChild(picker);
    }
    if (!msg.failed && typeof ctx.onReply === 'function') {
        const replyBtn = el(doc, 'button', 'link-btn', 'Reply');
        replyBtn.type = 'button';
        replyBtn.addEventListener('click', () => ctx.onReply(msg));
        foot.appendChild(replyBtn);
    }
    const toggle = el(doc, 'button', 'link-btn', msg.showArmor ? 'Hide PGP armor' : 'Inspect PGP armor');
    toggle.type = 'button';
    toggle.addEventListener('click', () => ctx.onToggleArmor(msg.id));
    foot.appendChild(toggle);
    bubble.appendChild(foot);

    if (msg.showArmor) {
        bubble.appendChild(el(doc, 'pre', 'armor', String(msg.ciphertext || '')));
    }

    wrapper.appendChild(bubble);
    return wrapper;
}
