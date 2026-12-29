import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const {
    encodeQrMatrix,
    renderTerminalQr,
    normalizeOnionUrl,
    buildRelayOnboardingLinks
} = require('../lib/terminalQr.js');
const { getBuildInfo } = require('../lib/buildInfo.js');

const here = path.dirname(fileURLToPath(import.meta.url));
const SERVER_PATH = path.resolve(here, '..', 'server.js');
const SAMPLE_ONION_HOST = 'abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrstuvwx.onion';

// Minimal ISO 18004 verifier/decoder to mathematically prove round-trip compliance
const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);
(() => {
    let x = 1;
    for (let i = 0; i < 255; i++) {
        GF_EXP[i] = x;
        GF_LOG[x] = i;
        x <<= 1;
        if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];
})();

function gfMul(a, b) {
    return (a === 0 || b === 0) ? 0 : GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function checkRsZeroSyndrome(block, ecCount) {
    for (let i = 0; i < ecCount; i++) {
        const root = GF_EXP[i];
        let val = 0;
        for (let j = 0; j < block.length; j++) {
            val = gfMul(val, root) ^ block[j];
        }
        assert.equal(val, 0, `RS syndrome[${i}] must be 0`);
    }
}

const DECODER_SPECS = [
    null,
    { align: [], L: [7, 1, 19, 0, 0], M: [10, 1, 16, 0, 0] },
    { align: [6, 18], L: [10, 1, 34, 0, 0], M: [16, 1, 28, 0, 0] },
    { align: [6, 22], L: [15, 1, 55, 0, 0], M: [26, 1, 44, 0, 0] },
    { align: [6, 26], L: [20, 1, 80, 0, 0], M: [18, 2, 32, 0, 0] },
    { align: [6, 30], L: [26, 1, 108, 0, 0], M: [24, 2, 43, 0, 0] },
    { align: [6, 34], L: [18, 2, 68, 0, 0], M: [16, 4, 27, 0, 0] },
    { align: [6, 22, 38], L: [20, 2, 78, 0, 0], M: [18, 4, 31, 0, 0] },
    { align: [6, 24, 42], L: [24, 2, 97, 0, 0], M: [22, 2, 38, 2, 39] },
    { align: [6, 26, 46], L: [30, 2, 116, 0, 0], M: [22, 3, 36, 2, 37] },
    { align: [6, 28, 50], L: [18, 2, 68, 2, 69], M: [26, 4, 43, 1, 44] }
];

function decodeAndVerifyQr(matrix) {
    const size = matrix.length;
    assert.ok(size >= 21 && (size - 17) % 4 === 0, `Invalid QR size: ${size}`);
    const version = (size - 17) / 4;
    assert.ok(version >= 1 && version <= 10, `Version out of range: ${version}`);

    // Verify format info copies and BCH(15,5)
    let fmt1 = 0;
    let fmt2 = 0;
    for (let i = 0; i < 15; i++) {
        const b1 = i < 6 ? matrix[8][i] : i < 8 ? matrix[8][i + 1] : i === 8 ? matrix[7][8] : matrix[14 - i][8];
        const b2 = i < 7 ? matrix[size - 1 - i][8] : matrix[8][size - 15 + i];
        if (b1) fmt1 |= 1 << i;
        if (b2) fmt2 |= 1 << i;
    }
    assert.equal(fmt1, fmt2, 'Format info copy 1 and copy 2 must match');
    const unmaskedFmt = fmt1 ^ 0x5412;
    let bchRem = unmaskedFmt;
    for (let i = 14; i >= 10; i--) {
        if ((bchRem >>> i) & 1) bchRem ^= 0x537 << (i - 10);
    }
    assert.equal(bchRem, 0, 'Format info BCH(15,5) syndrome must be 0');
    const eccBits = (unmaskedFmt >>> 13) & 0x3;
    const mask = (unmaskedFmt >>> 10) & 0x7;
    const ecc = eccBits === 1 ? 'L' : eccBits === 0 ? 'M' : null;
    assert.ok(ecc === 'L' || ecc === 'M', 'Expected ECC L or M');

    // Verify version info for V7..V10
    if (version >= 7) {
        let v1 = 0;
        let v2 = 0;
        for (let i = 0; i < 18; i++) {
            const a = size - 11 + (i % 3);
            const b = Math.floor(i / 3);
            if (matrix[b][a]) v1 |= 1 << i;
            if (matrix[a][b]) v2 |= 1 << i;
        }
        assert.equal(v1, v2, 'Version info copies must match');
        assert.equal(v1 >>> 12, version);
        let vRem = v1;
        for (let i = 17; i >= 12; i--) {
            if ((vRem >>> i) & 1) vRem ^= 0x1f25 << (i - 12);
        }
        assert.equal(vRem, 0, 'Version info Golay(18,6) syndrome must be 0');
    }

    // Reconstruct function-module map to extract raw data bits
    const isFunc = Array.from({ length: size }, () => Array(size).fill(false));
    const markBox = (r0, c0, h, w) => {
        for (let r = Math.max(0, r0); r < Math.min(size, r0 + h); r++) {
            for (let c = Math.max(0, c0); c < Math.min(size, c0 + w); c++) isFunc[r][c] = true;
        }
    };
    markBox(0, 0, 9, 9);
    markBox(0, size - 8, 9, 8);
    markBox(size - 8, 0, 8, 9);
    for (let i = 8; i < size - 8; i++) {
        isFunc[6][i] = true;
        isFunc[i][6] = true;
    }
    for (const cr of DECODER_SPECS[version].align) {
        for (const cc of DECODER_SPECS[version].align) {
            if ((cr <= 8 && cc <= 8) || (cr <= 8 && cc >= size - 9) || (cr >= size - 9 && cc <= 8)) continue;
            markBox(cr - 2, cc - 2, 5, 5);
        }
    }
    if (version >= 7) {
        markBox(0, size - 11, 6, 3);
        markBox(size - 11, 0, 3, 6);
    }

    const maskBit = (r, c) => {
        switch (mask) {
            case 0: return (r + c) % 2 === 0;
            case 1: return r % 2 === 0;
            case 2: return c % 3 === 0;
            case 3: return (r + c) % 3 === 0;
            case 4: return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
            case 5: return ((r * c) % 2) + ((r * c) % 3) === 0;
            case 6: return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
            case 7: return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
            default: return false;
        }
    };

    const bits = [];
    let upward = true;
    for (let right = size - 1; right >= 1; right -= 2) {
        if (right === 6) right--;
        for (let vert = 0; vert < size; vert++) {
            const r = upward ? size - 1 - vert : vert;
            for (let j = 0; j < 2; j++) {
                const c = right - j;
                if (isFunc[r][c]) continue;
                const bit = matrix[r][c] !== maskBit(r, c) ? 1 : 0;
                bits.push(bit);
            }
        }
        upward = !upward;
    }

    const [ecPerBlock, g1Blocks, g1Data, g2Blocks, g2Data] = DECODER_SPECS[version][ecc];
    const totalBlocks = g1Blocks + g2Blocks;
    const totalData = g1Blocks * g1Data + g2Blocks * g2Data;
    const totalCodewords = totalData + totalBlocks * ecPerBlock;

    const codewords = new Uint8Array(totalCodewords);
    for (let i = 0; i < totalCodewords; i++) {
        let byteVal = 0;
        for (let b = 0; b < 8; b++) byteVal = (byteVal << 1) | bits[i * 8 + b];
        codewords[i] = byteVal;
    }

    const blocks = [];
    for (let i = 0; i < g1Blocks; i++) blocks.push({ data: new Uint8Array(g1Data), ec: new Uint8Array(ecPerBlock) });
    for (let i = 0; i < g2Blocks; i++) blocks.push({ data: new Uint8Array(g2Data), ec: new Uint8Array(ecPerBlock) });

    let cursor = 0;
    const maxDataLen = Math.max(g1Data, g2Data);
    for (let col = 0; col < maxDataLen; col++) {
        for (const blk of blocks) {
            if (col < blk.data.length) blk.data[col] = codewords[cursor++];
        }
    }
    for (let col = 0; col < ecPerBlock; col++) {
        for (const blk of blocks) blk.ec[col] = codewords[cursor++];
    }

    for (const blk of blocks) {
        const full = new Uint8Array(blk.data.length + blk.ec.length);
        full.set(blk.data, 0);
        full.set(blk.ec, blk.data.length);
        checkRsZeroSyndrome(full, ecPerBlock);
    }

    const dataStream = [];
    for (const blk of blocks) {
        for (const byteVal of blk.data) {
            for (let b = 7; b >= 0; b--) dataStream.push((byteVal >>> b) & 1);
        }
    }

    const readInt = (pos, len) => {
        let v = 0;
        for (let i = 0; i < len; i++) v = (v << 1) | dataStream[pos + i];
        return v;
    };

    const mode = readInt(0, 4);
    assert.equal(mode, 0b0100, 'Mode indicator must be Byte (0100)');
    const countBits = version <= 9 ? 8 : 16;
    const len = readInt(4, countBits);
    const outBytes = new Uint8Array(len);
    let bitPos = 4 + countBits;
    for (let i = 0; i < len; i++) {
        outBytes[i] = readInt(bitPos, 8);
        bitPos += 8;
    }

    return {
        version,
        ecc,
        text: Buffer.from(outBytes).toString('utf8')
    };
}

function assertFinderPattern(matrix, top, left) {
    for (let r = 0; r < 7; r++) {
        for (let c = 0; c < 7; c++) {
            const onOuter = r === 0 || r === 6 || c === 0 || c === 6;
            const onInner = r >= 2 && r <= 4 && c >= 2 && c <= 4;
            assert.equal(matrix[top + r][left + c], onOuter || onInner, `Finder mismatch at (${top + r}, ${left + c})`);
        }
    }
}

test('encodeQrMatrix produces valid finder, separator, timing, and dark-module patterns', () => {
    const { deepLink } = buildRelayOnboardingLinks(SAMPLE_ONION_HOST);
    const matrix = encodeQrMatrix(deepLink);
    const size = matrix.length;
    assert.ok(size >= 21 && size <= 57 && (size - 17) % 4 === 0);
    for (const row of matrix) {
        assert.equal(row.length, size);
        for (const cell of row) assert.equal(typeof cell, 'boolean');
    }

    // Three 7x7 finder patterns
    assertFinderPattern(matrix, 0, 0);
    assertFinderPattern(matrix, 0, size - 7);
    assertFinderPattern(matrix, size - 7, 0);

    // 1-module white separators around finders
    for (let i = 0; i < 8; i++) {
        assert.equal(matrix[7][i], false);
        assert.equal(matrix[i][7], false);
        assert.equal(matrix[7][size - 8 + i], false);
        assert.equal(matrix[i][size - 8], false);
        assert.equal(matrix[size - 8][i], false);
        assert.equal(matrix[size - 8 + i][7], false);
    }

    // Timing patterns on row 6 and col 6
    for (let i = 8; i < size - 8; i++) {
        assert.equal(matrix[6][i], i % 2 === 0, `Row timing mismatch at col ${i}`);
        assert.equal(matrix[i][6], i % 2 === 0, `Col timing mismatch at row ${i}`);
    }

    // Fixed dark module
    assert.equal(matrix[size - 8][8], true);
});

test('encodeQrMatrix round-trips ISO 18004 format, version, RS syndromes, and payloads across versions 1-10', () => {
    const { onionUrl, deepLink, webLink } = buildRelayOnboardingLinks(SAMPLE_ONION_HOST);
    const cases = [
        { payload: 'hi', opts: { ecc: 'M' }, expectedVersion: 1 },
        { payload: onionUrl, opts: { ecc: 'M' } },
        { payload: deepLink, opts: { ecc: 'M' } },
        { payload: webLink, opts: { ecc: 'M' } },
        { payload: 'GhostKey 🔒 مرحبا', opts: { ecc: 'L' } },
        { payload: 'A'.repeat(160), opts: { ecc: 'M' }, expectedVersion: 9 },
        { payload: 'B'.repeat(213), opts: { ecc: 'M' }, expectedVersion: 10 },
        { payload: 'C'.repeat(260), opts: {}, expectedVersion: 10 }
    ];

    for (const tc of cases) {
        const matrix = encodeQrMatrix(tc.payload, tc.opts);
        const decoded = decodeAndVerifyQr(matrix);
        assert.equal(decoded.text, tc.payload);
        if (tc.expectedVersion) {
            assert.equal(decoded.version, tc.expectedVersion);
        }
    }

    assert.throws(() => encodeQrMatrix('X'.repeat(272)), /too large/i);
});

test('renderTerminalQr outputs crisp half-block characters with quiet zone', () => {
    const { deepLink } = buildRelayOnboardingLinks(SAMPLE_ONION_HOST);
    const rendered = renderTerminalQr(deepLink);
    assert.match(rendered, /^[▀▄█ \n]+$/);
    const lines = rendered.split('\n');
    assert.ok(lines.length >= 20);
    const width = lines[0].length;
    for (const line of lines) {
        assert.equal(line.length, width);
    }
    // Top and bottom quiet-zone rows are solid light blocks (4 modules = 2 lines)
    assert.equal(lines[0], '█'.repeat(width));
    assert.equal(lines[1], '█'.repeat(width));
    assert.equal(lines[lines.length - 1], '█'.repeat(width));
    // Left and right quiet zone (4 chars)
    for (const line of lines) {
        assert.ok(line.startsWith('████') && line.endsWith('████'));
    }
});

test('buildRelayOnboardingLinks and normalizeOnionUrl normalize valid v3 .onion URLs and reject invalid input', () => {
    const fromBare = buildRelayOnboardingLinks(`  ${SAMPLE_ONION_HOST.toUpperCase()}  `);
    assert.equal(fromBare.onionUrl, `http://${SAMPLE_ONION_HOST}`);
    assert.equal(
        fromBare.deepLink,
        `ghostkey://relay?url=${encodeURIComponent(`http://${SAMPLE_ONION_HOST}`)}`
    );
    assert.equal(
        fromBare.webLink,
        `https://www.owly.software/#relay=${encodeURIComponent(`http://${SAMPLE_ONION_HOST}`)}`
    );

    const fromSlash = buildRelayOnboardingLinks(`http://${SAMPLE_ONION_HOST}/`);
    assert.equal(fromSlash.onionUrl, `http://${SAMPLE_ONION_HOST}`);

    assert.equal(normalizeOnionUrl('https://example.com'), null);
    assert.equal(normalizeOnionUrl(''), null);
    assert.equal(normalizeOnionUrl('invalid.onion'), null);
    assert.equal(normalizeOnionUrl('http://abcdefghijklmnop.onion'), null);
    assert.equal(normalizeOnionUrl(`http://user:pass@${SAMPLE_ONION_HOST}`), null);
    assert.equal(normalizeOnionUrl(`http://${SAMPLE_ONION_HOST}/evil?q=1`), null);
    assert.throws(() => buildRelayOnboardingLinks('https://example.com'), TypeError);
});

function freePort() {
    return new Promise((resolve) => {
        const s = net.createServer().listen(0, '127.0.0.1', () => {
            const { port } = s.address();
            s.close(() => resolve(port));
        });
    });
}

async function runServerWithEnv(env) {
    const port = await freePort();
    const proc = spawn(process.execPath, [SERVER_PATH], {
        env: Object.assign({}, process.env, { PORT: String(port) }, env),
        stdio: ['ignore', 'pipe', 'pipe']
    });
    let out = '';
    proc.stdout.on('data', (d) => { out += d; });
    proc.stderr.on('data', (d) => { out += d; });
    for (let i = 0; i < 100 && !out.includes('listening'); i++) {
        await new Promise((r) => setTimeout(r, 50));
    }
    // Wait briefly for optional QR startup output to finish flushing
    for (let i = 0; i < 40 && !/[▀▄█]{10,}/.test(out); i++) {
        await new Promise((r) => setTimeout(r, 50));
    }
    await new Promise((r) => {
        proc.on('exit', r);
        proc.kill();
    });
    return out;
}

test('server.js prints .onion onboarding links, buildSha256, and terminal QR when configured', async () => {
    const { buildSha256 } = getBuildInfo();
    const expected = buildRelayOnboardingLinks(SAMPLE_ONION_HOST);

    const outEnv = await runServerWithEnv({ GK_ONION_HOSTNAME: SAMPLE_ONION_HOST });
    assert.ok(outEnv.includes(expected.onionUrl));
    assert.ok(outEnv.includes(expected.deepLink));
    assert.ok(outEnv.includes(expected.webLink));
    assert.ok(outEnv.includes(buildSha256));
    assert.match(outEnv, /[▀▄█]{10,}/);

    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gk-onion-test-'));
    try {
        const hostFile = path.join(tmpDir, 'hostname');
        fs.writeFileSync(hostFile, `${SAMPLE_ONION_HOST}\n`, 'utf8');
        const outFile = await runServerWithEnv({ GK_ONION_HOSTNAME_FILE: hostFile });
        assert.ok(outFile.includes(expected.onionUrl));
        assert.ok(outFile.includes(expected.deepLink));

        const outMissing = await runServerWithEnv({ GK_ONION_HOSTNAME_FILE: path.join(tmpDir, 'missing') });
        assert.ok(outMissing.includes('listening'));
        assert.ok(!outMissing.includes('Deep Link:'));
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true });
    }
});
