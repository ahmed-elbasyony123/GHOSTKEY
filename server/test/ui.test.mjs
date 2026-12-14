// XSS / unsafe-content tests for the message renderer (server/public/ghostkey-ui.mjs).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { createRequire } from 'node:module';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { JSDOM } from 'jsdom';
import { getMessageReactions, getPollResults, renderBubble, renderDeliveryStatus, shouldWarnUntrustedWebHost, parseRelayImportInput, encodeQrMatrix, createQrSvgElement, safeDownloadName, isInlineImageType, isValidBase64 } from '../public/ghostkey-ui.mjs';
import { STRINGS } from '../public/ghostkey-i18n.mjs';

const dom = new JSDOM('<!doctype html><html><body></body></html>');
const doc = dom.window.document;

let urlCounter = 0;
const created = [];
const ctx = {
    decodeBase64: (b64) => Uint8Array.from(Buffer.from(b64, 'base64')),
    createObjectUrl: (bytes, mime) => { created.push(mime); return `blob:test/${++urlCounter}`; },
    onToggleArmor: () => {}
};

const base = { id: 'm1', isOutgoing: false, timestamp: 0, ciphertext: '', showArmor: false };
function render(payload, extra = {}) {
    return renderBubble(doc, { ...base, payload, ...extra }, ctx);
}
function assertNoActiveContent(node) {
    assert.equal(node.querySelectorAll('script, iframe, object, embed, svg, link, style').length, 0);
    for (const e of node.querySelectorAll('*')) {
        for (const a of e.attributes) assert.ok(!/^on/i.test(a.name), `inline handler ${a.name}`);
    }
    for (const a of node.querySelectorAll('a')) assert.match(a.getAttribute('href') || '', /^blob:/);
}

test('text is rendered as text, never as HTML', () => {
    const evil = '<img src=x onerror=alert(1)><script>alert(2)</script>';
    const n = render({ type: 'text', text: evil });
    assertNoActiveContent(n);
    assert.equal(n.querySelector('img'), null);
    assert.equal(n.querySelector('p.text').textContent, evil);
});

test('hostile file names and MIME types cannot inject markup', () => {
    const evilName = '"><script>alert(1)</script><img src=x onerror=alert(2)>.png';
    for (const mimeType of ['image/png" onerror="alert(1)', 'text/html', 'application/x-evil"><script>', 'image/svg+xml']) {
        const n = render({ type: 'media', filename: evilName, mimeType, data: Buffer.from('<svg onload=alert(1)>').toString('base64') });
        assertNoActiveContent(n);
        assert.equal(n.querySelector('img'), null, mimeType);
        assert.ok(n.textContent.includes(evilName));
    }
});

test('SVG is never rendered inline and files are offered as octet-stream Blob URLs', () => {
    created.length = 0;
    const n = render({ type: 'media', filename: 'x.svg', mimeType: 'image/svg+xml', data: Buffer.from('<svg onload=alert(1)/>').toString('base64') });
    assertNoActiveContent(n);
    const link = n.querySelector('a');
    assert.ok(link && link.href.startsWith('blob:'));
    assert.equal(link.getAttribute('download'), 'x.svg');
    assert.deepEqual(created, ['application/octet-stream']);
    assert.ok(!n.innerHTML.includes('data:image/svg'));
});

test('whitelisted images are inlined only as data:image/<type>;base64 with valid base64', () => {
    const png = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).toString('base64');
    const n = render({ type: 'media', filename: 'a.png', mimeType: 'image/png', data: png });
    const img = n.querySelector('img');
    assert.ok(img.getAttribute('src').startsWith('data:image/png;base64,'));
    assert.equal(img.getAttribute('alt'), 'a.png');
    assertNoActiveContent(n);

    for (const bad of ['AAAA" onerror="alert(1)', 'javascript:alert(1)', 'AAAA\nBBBB', 'AAA', '']) {
        const m = render({ type: 'media', filename: 'b.png', mimeType: 'image/png', data: bad });
        assert.equal(m.querySelector('img'), null, JSON.stringify(bad));
        assertNoActiveContent(m);
    }
    for (const mime of ['image/svg+xml', 'image/x-icon', 'image/png;charset=x', 'IMAGE/PNG\n']) {
        assert.equal(isInlineImageType(mime), mime === 'IMAGE/PNG\n' ? true : false, mime);
    }
});

test('audio uses a Blob URL; unknown audio types fall back to a file card', () => {
    const n = render({ type: 'media', filename: 'a.mp3', mimeType: 'audio/mpeg', data: Buffer.from('abc').toString('base64') });
    assert.ok(n.querySelector('audio').getAttribute('src').startsWith('blob:'));
    const m = render({ type: 'media', filename: 'a.x', mimeType: 'audio/x-evil', data: Buffer.from('abc').toString('base64') });
    assert.equal(m.querySelector('audio'), null);
    assert.ok(m.querySelector('a').getAttribute('href').startsWith('blob:'));
});

test('download names are sanitised', () => {
    for (const bad of ['../../etc/passwd', 'a\\b:c*?.txt', '.hidden', '\u0000x', '']) {
        const n = safeDownloadName(bad);
        assert.ok(!/[\\/:*?"<>|\u0000-\u001f]/.test(n) && !n.startsWith('.') && n.length > 0 && n.length <= 80, JSON.stringify(n));
    }
    assert.equal(safeDownloadName('x'.repeat(200)).length, 80);
    assert.equal(isValidBase64('QUJD'), true);
});

test('signature badges and failed messages', () => {
    assert.match(render({ type: 'text', text: 'x' }, { signatureStatus: 'VERIFIED', signerFingerprint: 'ABCDEF0123456789' }).querySelector('.sig-ok').textContent, /VERIFIED SIGNATURE · ABCDEF01/);
    assert.equal(render({ type: 'text', text: 'x' }, { signatureStatus: 'UNSIGNED' }).querySelector('.sig-warn').textContent, 'UNSIGNED MESSAGE');
    assert.equal(render({ type: 'text', text: 'x' }, { signatureStatus: 'INVALID_SIGNATURE' }).querySelector('.sig-warn').textContent, 'INVALID SIGNATURE — UNVERIFIED SENDER');
    assert.equal(render({ type: 'text', text: 'x' }, { isOutgoing: true, signatureStatus: 'UNSIGNED' }).querySelector('.sig-warn'), null);
    assert.match(render(null, { failed: true }).textContent, /Could not decrypt/);
    assert.equal(render(null, { fallbackText: '<b>raw</b>' }).querySelector('b'), null);
});

test('armor view is plain text', () => {
    const n = render({ type: 'text', text: 'x' }, { showArmor: true, ciphertext: '<script>alert(1)</script>' });
    assert.equal(n.querySelector('script'), null);
    assert.equal(n.querySelector('pre.armor').textContent, '<script>alert(1)</script>');
});

test('poll results count the latest valid vote per verified direct sender or group alias', () => {
    const pollId = 'a'.repeat(32);
    const firstOption = 'b'.repeat(32);
    const secondOption = 'c'.repeat(32);
    const messages = [
        { payload: { type: 'poll', msgId: pollId, options: [{ id: firstOption }, { id: secondOption }] } },
        { isOutgoing: true, timestamp: 1, payload: { type: 'poll_vote', pollId, optionId: firstOption } },
        { isOutgoing: true, timestamp: 2, payload: { type: 'poll_vote', pollId, optionId: secondOption } },
        { signatureStatus: 'VERIFIED', signerFingerprint: 'abc123', timestamp: 3, payload: { type: 'poll_vote', pollId, optionId: firstOption } },
        { signatureStatus: 'VERIFIED', signerFingerprint: 'ABC123', timestamp: 4, payload: { type: 'poll_vote', pollId, optionId: secondOption } },
        { isGroup: true, timestamp: 5, payload: { type: 'poll_vote', pollId, optionId: firstOption, senderAlias: ' Group User ' } },
        { isGroup: true, timestamp: 6, payload: { type: 'poll_vote', pollId, optionId: secondOption, senderAlias: 'group user' } },
        { signatureStatus: 'UNSIGNED', timestamp: 7, payload: { type: 'poll_vote', pollId, optionId: firstOption } },
        { signatureStatus: 'VERIFIED', signerFingerprint: 'BAD123', timestamp: 8, payload: { type: 'poll_vote', pollId, optionId: 'd'.repeat(32) } }
    ];

    assert.deepEqual(getPollResults(messages, pollId), {
        countsByOption: { [secondOption]: 3 },
        totalVotes: 3,
        hasVoted: true
    });
});

test('reply quotes, group invites, and introductions render without active markup', () => {
    const quoted = {
        id: 'orig-1',
        isOutgoing: false,
        payload: { msgId: 'orig-1', senderAlias: '<img src=x onerror=alert(1)>', type: 'text', text: '<b>quoted</b>' }
    };
    const replyNode = renderBubble(doc, {
        ...base,
        payload: { type: 'text', text: 'reply text', replyTo: 'orig-1' }
    }, { ...ctx, findMessageByWireId: (id) => (id === 'orig-1' ? quoted : null) });
    assertNoActiveContent(replyNode);
    assert.equal(replyNode.querySelector('.reply-quote-author').textContent, '<img src=x onerror=alert(1)>');
    assert.equal(replyNode.querySelector('.reply-quote-text').textContent, '<b>quoted</b>');

    const invNode = renderBubble(doc, {
        ...base,
        payload: { type: 'group_invite', groupName: '<script>x</script>', groupDropId: 'a'.repeat(64) }
    }, { ...ctx, hasGroup: () => false, onJoinGroupInvite: () => {} });
    assertNoActiveContent(invNode);
    assert.ok(invNode.textContent.includes('<script>x</script>'));

    const unsupportedNode = renderBubble(doc, {
        ...base,
        payload: null,
        unsupportedWire: true,
        fallbackText: '{"v":99,"type":"future_secret","text":"leak"}'
    }, ctx);
    assertNoActiveContent(unsupportedNode);
    assert.match(unsupportedNode.textContent, /not supported on this version/i);
    assert.ok(!unsupportedNode.textContent.includes('future_secret'));
});

test('reactions aggregate per verified sender, clear on empty emoji, and render safely', () => {
    const wireId = '0123456789abcdef0123456789abcdef';
    const targetMsg = {
        id: 'server-uuid-1',
        isOutgoing: false,
        payload: { type: 'text', text: 'Hi', msgId: wireId }
    };
    const stream = [
        targetMsg,
        { id: 'r1', isOutgoing: false, signatureStatus: 'VERIFIED', signerFingerprint: 'AAAA', timestamp: 1, payload: { type: 'reaction', targetMsgId: wireId, emoji: '👍' } },
        { id: 'r2', isOutgoing: false, signatureStatus: 'VERIFIED', signerFingerprint: 'AAAA', timestamp: 2, payload: { type: 'reaction', targetMsgId: wireId, emoji: '❤️' } },
        { id: 'r3', isOutgoing: false, signatureStatus: 'UNSIGNED', signerFingerprint: 'BBBB', timestamp: 3, payload: { type: 'reaction', targetMsgId: wireId, emoji: '🔥' } },
        { id: 'r4', isOutgoing: true, timestamp: 4, payload: { type: 'reaction', targetMsgId: wireId, emoji: '❤️' } }
    ];
    const groups = getMessageReactions(stream, targetMsg);
    assert.deepEqual(groups, [{ emoji: '❤️', count: 2, reactedByMe: true }]);

    const bubbleNode = renderBubble(doc, targetMsg, {
        ...ctx,
        getMessageReactions: (m) => getMessageReactions(stream, m),
        onReact: () => {}
    });
    assertNoActiveContent(bubbleNode);
    const chip = bubbleNode.querySelector('.reaction-chip.active');
    assert.ok(chip);
    assert.equal(chip.textContent, '❤️ 2');

    const cleared = getMessageReactions([
        ...stream,
        { id: 'r5', isOutgoing: true, timestamp: 5, payload: { type: 'reaction', targetMsgId: wireId, emoji: '' } }
    ], targetMsg);
    assert.deepEqual(cleared, [{ emoji: '❤️', count: 1, reactedByMe: false }]);
});

test('E2EE delivery status badges render single vs double checkmarks safely without active content', () => {
    const sent = render({ type: 'text', text: 'out1' }, { isOutgoing: true, deliveryState: 'SENT_TO_RELAY' });
    assertNoActiveContent(sent);
    assert.equal(sent.querySelector('.delivery-badge.relay')?.textContent, '✓');

    const e2ee = render({ type: 'text', text: 'out2' }, { isOutgoing: true, deliveryState: 'DELIVERED_E2EE' });
    assertNoActiveContent(e2ee);
    assert.equal(e2ee.querySelector('.delivery-badge.e2ee')?.textContent, '✓✓');

    const failed = render({ type: 'text', text: 'out3' }, { isOutgoing: true, deliveryState: 'FAILED' });
    assertNoActiveContent(failed);
    assert.equal(failed.querySelector('.delivery-badge.failed')?.textContent, '!');

    assert.equal(renderDeliveryStatus(doc, { isOutgoing: false, deliveryState: 'DELIVERED_E2EE' }), null);
});

test('shouldWarnUntrustedWebHost flags remote hosts and exempts loopback and file bundles', () => {
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'http:', hostname: '127.0.0.1' }), false);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'http:', hostname: 'localhost' }), false);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'http:', hostname: '[::1]' }), false);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'file:', hostname: '' }), false);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'https:', hostname: 'relay.example.com' }), true);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'http:', hostname: 'ghostkeyxyz123.onion' }), true);
    assert.equal(shouldWarnUntrustedWebHost({ protocol: 'http:', hostname: '192.168.1.42' }), true);
});

test('parseRelayImportInput matches GhostKey & Ghost Relay deep links, owly universal links, and security rules', () => {
    const validOnion = 'a2b3c4d5e6f7g2h3i4j5k6l7m2n3o4p5q6r7s2t3u4v5w6x7y2z3a2b3.onion';
    const backupOnion = 'z7y6x5w4v3u2t7s6r5q4p3o2n7m6l5k4j3i2h7g6f5e4d3c2b7a6z7y6.onion';

    // Exact Ghost Relay Companion deep link (Tor v3 .onion)
    assert.deepEqual(
        parseRelayImportInput(`ghostkey://relay?url=http%3A%2F%2F${validOnion}&name=Ghost%20Relay`),
        { primaryUrl: `http://${validOnion}`, backupUrl: null, label: 'Ghost Relay', isOnion: true }
    );

    // Exact Ghost Relay Companion deep link (Loopback)
    assert.deepEqual(
        parseRelayImportInput('ghostkey://relay?url=http%3A%2F%2F127.0.0.1%3A8765&name=Ghost%20Relay'),
        { primaryUrl: 'http://127.0.0.1:8765', backupUrl: null, label: 'Ghost Relay', isOnion: false }
    );

    // Owly universal link with backup and name
    assert.deepEqual(
        parseRelayImportInput(`https://www.owly.software/#relay=http%3A%2F%2F${validOnion}&backup=http%3A%2F%2F${backupOnion}&name=Home%20Relay`),
        { primaryUrl: `http://${validOnion}`, backupUrl: `http://${backupOnion}`, label: 'Home Relay', isOnion: true }
    );

    // Bare v3 .onion and HTTPS clearnet
    assert.deepEqual(
        parseRelayImportInput(validOnion),
        { primaryUrl: `http://${validOnion}`, backupUrl: null, label: null, isOnion: true }
    );
    assert.deepEqual(
        parseRelayImportInput('https://relay.example.com:8443/'),
        { primaryUrl: 'https://relay.example.com:8443', backupUrl: null, label: null, isOnion: false }
    );

    // Rejects insecure clearnet HTTP, userinfo, invalid .onion, CRLF, dangerous schemes
    assert.equal(parseRelayImportInput('http://relay.example.com'), null);
    assert.equal(parseRelayImportInput(`http://user:pass@${validOnion}`), null);
    assert.equal(parseRelayImportInput('http://short.onion'), null);
    assert.equal(parseRelayImportInput('javascript:alert(1)'), null);
    assert.equal(parseRelayImportInput(`ghostkey://relay?url=http%3A%2F%2F${validOnion}%0d%0a`), null);
    assert.equal(parseRelayImportInput('https://relay.example.com/../etc/passwd'), null);
    assert.equal(parseRelayImportInput('http://10.0.2.2:8765'), null);
    assert.equal(parseRelayImportInput('https://0.0.0.0:8443'), null);
    assert.equal(parseRelayImportInput('http://0177.0.0.1:8765'), null);
    assert.equal(parseRelayImportInput('http://127.0.0.1.attacker.com:8765'), null);
    assert.equal(parseRelayImportInput('http://localhost.evil.com:8765'), null);
    assert.equal(parseRelayImportInput('http://[::ffff:127.0.0.1]:8765'), null);
});

test('protected media (allowSave: false) suppresses download links and custom quick reactions render safely', () => {
    const node = renderBubble(doc, {
        ...base,
        isOutgoing: false,
        payload: {
            type: 'media',
            filename: 'secret.pdf',
            mimeType: 'application/pdf',
            data: Buffer.from('%PDF-1.4').toString('base64'),
            allowSave: false
        }
    }, {
        ...ctx,
        quickReactions: ['🫡', '🔥', '<img src=x onerror=alert(1)>'],
        onReact: () => {}
    });
    assertNoActiveContent(node);
    assert.equal(node.querySelector('a'), null);
    assert.ok(node.querySelector('.protected-media-badge'));

    const quickBtns = Array.from(node.querySelectorAll('.reaction-quick-btn')).map((b) => b.textContent);
    assert.deepEqual(quickBtns, ['🫡', '🔥', '<img src=x onerror=alert(1)>']);
});

test('ghostkey-i18n.mjs maintains 100% EN/AR key parity', () => {
    const enKeys = Object.keys(STRINGS.en).sort();
    const arKeys = Object.keys(STRINGS.ar).sort();
    assert.deepEqual(enKeys, arKeys);
    for (const k of enKeys) {
        assert.ok(typeof STRINGS.en[k] === 'string' && STRINGS.en[k].length > 0, `en.${k}`);
        assert.ok(typeof STRINGS.ar[k] === 'string' && STRINGS.ar[k].length > 0, `ar.${k}`);
    }
});

test('web client QR encoder matches ISO 18004 server encoder and index.html has single modal close buttons', () => {
    const require = createRequire(import.meta.url);
    const { encodeQrMatrix: serverEncode } = require('../lib/terminalQr.js');
    const payload = 'https://www.owly.software/#pair=7K9MP-X4Q2Z';
    assert.deepEqual(encodeQrMatrix(payload), serverEncode(payload));

    const svg = createQrSvgElement(doc, payload, { sizePx: 184 });
    assert.equal(svg.tagName.toLowerCase(), 'svg');
    assert.equal(svg.querySelectorAll('rect').length, 1);
    assert.equal(svg.querySelectorAll('path').length, 1);
    assert.ok((svg.querySelector('path').getAttribute('d') || '').length > 50);

    const here = path.dirname(fileURLToPath(import.meta.url));
    const html = fs.readFileSync(path.resolve(here, '../public/index.html'), 'utf8');
    const pageDom = new JSDOM(html).window.document;
    assert.equal(pageDom.querySelectorAll('#relay-trust-close').length, 0);
    assert.equal(pageDom.querySelectorAll('#relay-trust-close-x').length, 1);
    assert.equal(pageDom.querySelectorAll('#safety-close').length, 0);
    assert.equal(pageDom.querySelectorAll('#safety-close-x').length, 1);
    assert.ok(pageDom.getElementById('untrusted-dismiss-btn'));
    assert.ok(pageDom.getElementById('rv-qr-box'));
    assert.ok(pageDom.getElementById('identity-qr-btn'));
});
