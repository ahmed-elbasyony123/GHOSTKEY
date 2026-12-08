/**
 * Zero-dependency ISO/IEC 18004 Byte-mode QR Code encoder (Versions 1-10, ECC L/M)
 * and Unicode half-block terminal renderer for GhostKey relay onboarding.
 */

'use strict';

// GF(256) with primitive polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11d)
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
    for (let i = 255; i < 512; i++) {
        GF_EXP[i] = GF_EXP[i - 255];
    }
})();

function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGeneratorPoly(ecCount) {
    let poly = new Uint8Array([1]);
    for (let i = 0; i < ecCount; i++) {
        const next = new Uint8Array(poly.length + 1);
        const factor = GF_EXP[i];
        for (let j = 0; j < poly.length; j++) {
            next[j] ^= poly[j];
            next[j + 1] ^= gfMul(poly[j], factor);
        }
        poly = next;
    }
    return poly;
}

function rsComputeEc(data, ecCount) {
    const gen = rsGeneratorPoly(ecCount);
    const buf = new Uint8Array(data.length + ecCount);
    buf.set(data, 0);
    for (let i = 0; i < data.length; i++) {
        const coef = buf[i];
        if (coef === 0) continue;
        for (let j = 0; j < gen.length; j++) {
            buf[i + j] ^= gfMul(gen[j], coef);
        }
    }
    return buf.subarray(data.length);
}

// [version, alignCenters, L: [ecPerBlock, g1Blocks, g1Data, g2Blocks, g2Data], M: [...]]
const VERSION_SPECS = [
    null,
    { version: 1, align: [], L: [7, 1, 19, 0, 0], M: [10, 1, 16, 0, 0] },
    { version: 2, align: [6, 18], L: [10, 1, 34, 0, 0], M: [16, 1, 28, 0, 0] },
    { version: 3, align: [6, 22], L: [15, 1, 55, 0, 0], M: [26, 1, 44, 0, 0] },
    { version: 4, align: [6, 26], L: [20, 1, 80, 0, 0], M: [18, 2, 32, 0, 0] },
    { version: 5, align: [6, 30], L: [26, 1, 108, 0, 0], M: [24, 2, 43, 0, 0] },
    { version: 6, align: [6, 34], L: [18, 2, 68, 0, 0], M: [16, 4, 27, 0, 0] },
    { version: 7, align: [6, 22, 38], L: [20, 2, 78, 0, 0], M: [18, 4, 31, 0, 0] },
    { version: 8, align: [6, 24, 42], L: [24, 2, 97, 0, 0], M: [22, 2, 38, 2, 39] },
    { version: 9, align: [6, 26, 46], L: [30, 2, 116, 0, 0], M: [22, 3, 36, 2, 37] },
    { version: 10, align: [6, 28, 50], L: [18, 2, 68, 2, 69], M: [26, 4, 43, 1, 44] }
];

const ECC_FORMAT_BITS = { L: 1, M: 0 };

function byteCapacity(version, ecc) {
    const spec = VERSION_SPECS[version];
    const [, g1Blocks, g1Data, g2Blocks, g2Data] = spec[ecc];
    const totalDataBytes = g1Blocks * g1Data + g2Blocks * g2Data;
    const countBits = version <= 9 ? 8 : 16;
    return Math.floor((totalDataBytes * 8 - 4 - countBits) / 8);
}

function selectVersionAndEcc(byteLen, requestedEcc) {
    if (requestedEcc) {
        const ecc = String(requestedEcc).toUpperCase();
        if (ecc !== 'L' && ecc !== 'M') {
            throw new RangeError(`Unsupported QR ECC level: ${requestedEcc} (expected 'L' or 'M')`);
        }
        for (let v = 1; v <= 10; v++) {
            if (byteLen <= byteCapacity(v, ecc)) return { version: v, ecc };
        }
        throw new RangeError(`Payload too large (${byteLen} bytes) for QR version 10 ECC ${ecc}`);
    }
    for (let v = 1; v <= 10; v++) {
        if (byteLen <= byteCapacity(v, 'M')) return { version: v, ecc: 'M' };
    }
    for (let v = 9; v <= 10; v++) {
        if (byteLen <= byteCapacity(v, 'L')) return { version: v, ecc: 'L' };
    }
    throw new RangeError(`Payload too large (${byteLen} bytes) for QR versions 1-10`);
}

function buildDataCodewords(bytes, version, ecc) {
    const spec = VERSION_SPECS[version];
    const [, g1Blocks, g1Data, g2Blocks, g2Data] = spec[ecc];
    const totalDataBytes = g1Blocks * g1Data + g2Blocks * g2Data;
    const totalDataBits = totalDataBytes * 8;
    const countBits = version <= 9 ? 8 : 16;

    const bits = [];
    const pushBits = (val, len) => {
        for (let i = len - 1; i >= 0; i--) {
            bits.push((val >>> i) & 1);
        }
    };

    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, countBits);
    for (let i = 0; i < bytes.length; i++) {
        pushBits(bytes[i], 8);
    }
    const terminatorLen = Math.min(4, totalDataBits - bits.length);
    for (let i = 0; i < terminatorLen; i++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);

    const codewords = new Uint8Array(totalDataBytes);
    let idx = 0;
    for (let i = 0; i < bits.length; i += 8) {
        let byteVal = 0;
        for (let b = 0; b < 8; b++) {
            byteVal = (byteVal << 1) | bits[i + b];
        }
        codewords[idx++] = byteVal;
    }
    let padToggle = 0;
    while (idx < totalDataBytes) {
        codewords[idx++] = padToggle === 0 ? 0xec : 0x11;
        padToggle ^= 1;
    }
    return codewords;
}

function interleaveBlocks(dataCodewords, version, ecc) {
    const [ecPerBlock, g1Blocks, g1Data, g2Blocks, g2Data] = VERSION_SPECS[version][ecc];
    const blocks = [];
    let offset = 0;
    for (let i = 0; i < g1Blocks; i++) {
        const data = dataCodewords.subarray(offset, offset + g1Data);
        offset += g1Data;
        blocks.push({ data, ec: rsComputeEc(data, ecPerBlock) });
    }
    for (let i = 0; i < g2Blocks; i++) {
        const data = dataCodewords.subarray(offset, offset + g2Data);
        offset += g2Data;
        blocks.push({ data, ec: rsComputeEc(data, ecPerBlock) });
    }

    const maxDataLen = Math.max(g1Data, g2Data);
    const out = [];
    for (let col = 0; col < maxDataLen; col++) {
        for (const b of blocks) {
            if (col < b.data.length) out.push(b.data[col]);
        }
    }
    for (let col = 0; col < ecPerBlock; col++) {
        for (const b of blocks) {
            out.push(b.ec[col]);
        }
    }
    return Uint8Array.from(out);
}

function bchFormatBits(ecc, mask) {
    const data = (ECC_FORMAT_BITS[ecc] << 3) | mask;
    let rem = data << 10;
    for (let i = 14; i >= 10; i--) {
        if ((rem >>> i) & 1) rem ^= 0x537 << (i - 10);
    }
    return ((data << 10) | rem) ^ 0x5412;
}

function bchVersionBits(version) {
    let rem = version << 12;
    for (let i = 17; i >= 12; i--) {
        if ((rem >>> i) & 1) rem ^= 0x1f25 << (i - 12);
    }
    return (version << 12) | rem;
}

function maskCondition(mask, r, c) {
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
}

function computePenalty(matrix) {
    const size = matrix.length;
    let penalty = 0;

    // N1 + N3 on rows and columns
    const finderA = [true, false, true, true, true, false, true, false, false, false, false];
    const finderB = [false, false, false, false, true, false, true, true, true, false, true];

    for (let r = 0; r < size; r++) {
        let rowRunColor = matrix[r][0];
        let rowRunLen = 1;
        let colRunColor = matrix[0][r];
        let colRunLen = 1;

        for (let c = 1; c < size; c++) {
            if (matrix[r][c] === rowRunColor) {
                rowRunLen++;
            } else {
                if (rowRunLen >= 5) penalty += 3 + (rowRunLen - 5);
                rowRunColor = matrix[r][c];
                rowRunLen = 1;
            }
            if (matrix[c][r] === colRunColor) {
                colRunLen++;
            } else {
                if (colRunLen >= 5) penalty += 3 + (colRunLen - 5);
                colRunColor = matrix[c][r];
                colRunLen = 1;
            }
        }
        if (rowRunLen >= 5) penalty += 3 + (rowRunLen - 5);
        if (colRunLen >= 5) penalty += 3 + (colRunLen - 5);

        for (let c = 0; c <= size - 11; c++) {
            let matchRowA = true;
            let matchRowB = true;
            let matchColA = true;
            let matchColB = true;
            for (let k = 0; k < 11; k++) {
                if (matrix[r][c + k] !== finderA[k]) matchRowA = false;
                if (matrix[r][c + k] !== finderB[k]) matchRowB = false;
                if (matrix[c + k][r] !== finderA[k]) matchColA = false;
                if (matrix[c + k][r] !== finderB[k]) matchColB = false;
            }
            if (matchRowA) penalty += 40;
            if (matchRowB) penalty += 40;
            if (matchColA) penalty += 40;
            if (matchColB) penalty += 40;
        }
    }

    // N2: 2x2 same-color blocks
    for (let r = 0; r < size - 1; r++) {
        for (let c = 0; c < size - 1; c++) {
            const v = matrix[r][c];
            if (matrix[r][c + 1] === v && matrix[r + 1][c] === v && matrix[r + 1][c + 1] === v) {
                penalty += 3;
            }
        }
    }

    // N4: balance of dark modules
    let dark = 0;
    for (let r = 0; r < size; r++) {
        for (let c = 0; c < size; c++) {
            if (matrix[r][c]) dark++;
        }
    }
    const total = size * size;
    penalty += Math.floor(Math.abs(dark * 20 - total * 10) / total) * 10;
    return penalty;
}

function buildMatrix(codewords, version, ecc) {
    const size = 17 + 4 * version;
    const modules = Array.from({ length: size }, () => Array(size).fill(false));
    const isFunc = Array.from({ length: size }, () => Array(size).fill(false));

    const setFunc = (r, c, val) => {
        modules[r][c] = val;
        isFunc[r][c] = true;
    };

    const drawFinder = (top, left) => {
        for (let dr = -1; dr <= 7; dr++) {
            const r = top + dr;
            if (r < 0 || r >= size) continue;
            for (let dc = -1; dc <= 7; dc++) {
                const c = left + dc;
                if (c < 0 || c >= size) continue;
                const onOuter = dr === 0 || dr === 6 || dc === 0 || dc === 6;
                const onInner = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
                const inPattern = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
                setFunc(r, c, inPattern && (onOuter || onInner));
            }
        }
    };

    drawFinder(0, 0);
    drawFinder(0, size - 7);
    drawFinder(size - 7, 0);

    // Timing patterns
    for (let i = 8; i < size - 8; i++) {
        const dark = i % 2 === 0;
        setFunc(6, i, dark);
        setFunc(i, 6, dark);
    }

    // Alignment patterns
    const centers = VERSION_SPECS[version].align;
    for (const cr of centers) {
        for (const cc of centers) {
            const overlapsFinder =
                (cr <= 8 && cc <= 8) ||
                (cr <= 8 && cc >= size - 9) ||
                (cr >= size - 9 && cc <= 8);
            if (overlapsFinder) continue;
            for (let dr = -2; dr <= 2; dr++) {
                for (let dc = -2; dc <= 2; dc++) {
                    const dist = Math.max(Math.abs(dr), Math.abs(dc));
                    setFunc(cr + dr, cc + dc, dist === 0 || dist === 2);
                }
            }
        }
    }

    // Dark module
    setFunc(size - 8, 8, true);

    // Reserve format information areas
    for (let i = 0; i <= 8; i++) {
        if (i !== 6) {
            isFunc[8][i] = true;
            isFunc[i][8] = true;
        }
        if (i < 8) {
            isFunc[8][size - 1 - i] = true;
            if (i < 7) isFunc[size - 1 - i][8] = true;
        }
    }

    // Version information (versions 7..10)
    if (version >= 7) {
        const vBits = bchVersionBits(version);
        for (let i = 0; i < 18; i++) {
            const bit = ((vBits >>> i) & 1) === 1;
            const a = size - 11 + (i % 3);
            const b = Math.floor(i / 3);
            setFunc(b, a, bit);
            setFunc(a, b, bit);
        }
    }

    // Data & EC codewords zigzag placement
    let bitIdx = 0;
    const totalBits = codewords.length * 8;
    let upward = true;
    for (let right = size - 1; right >= 1; right -= 2) {
        if (right === 6) right--;
        for (let vert = 0; vert < size; vert++) {
            const r = upward ? size - 1 - vert : vert;
            for (let j = 0; j < 2; j++) {
                const c = right - j;
                if (isFunc[r][c]) continue;
                let bit = false;
                if (bitIdx < totalBits) {
                    bit = ((codewords[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) === 1;
                    bitIdx++;
                }
                modules[r][c] = bit;
            }
        }
        upward = !upward;
    }

    const applyMaskAndFormat = (grid, mask) => {
        for (let r = 0; r < size; r++) {
            for (let c = 0; c < size; c++) {
                if (!isFunc[r][c] && maskCondition(mask, r, c)) {
                    grid[r][c] = !grid[r][c];
                }
            }
        }
        const fBits = bchFormatBits(ecc, mask);
        for (let i = 0; i < 15; i++) {
            const bit = ((fBits >>> i) & 1) === 1;
            // Copy 1 (top-left)
            if (i < 6) grid[8][i] = bit;
            else if (i < 8) grid[8][i + 1] = bit;
            else if (i === 8) grid[7][8] = bit;
            else grid[14 - i][8] = bit;

            // Copy 2 (bottom-left and top-right)
            if (i < 7) grid[size - 1 - i][8] = bit;
            else grid[8][size - 15 + i] = bit;
        }
        grid[size - 8][8] = true; // Always dark module
    };

    let bestMask = 0;
    let bestPenalty = Infinity;
    let bestGrid = null;
    for (let mask = 0; mask < 8; mask++) {
        const candidate = modules.map((row) => row.slice());
        applyMaskAndFormat(candidate, mask);
        const p = computePenalty(candidate);
        if (p < bestPenalty) {
            bestPenalty = p;
            bestMask = mask;
            bestGrid = candidate;
        }
    }
    return bestGrid;
}

/**
 * Encodes UTF-8 text into a 2D boolean QR matrix (`true` = dark module, `false` = light module).
 * Supports QR versions 1-10 with ECC level 'L' or 'M' (defaults to 'M', falling back to 'L' above 213 bytes).
 */
function encodeQrMatrix(text, options = {}) {
    if (typeof text !== 'string') {
        throw new TypeError('QR payload must be a string');
    }
    const bytes = Buffer.from(text, 'utf8');
    const { version, ecc } = selectVersionAndEcc(bytes.length, options.ecc);
    const dataCodewords = buildDataCodewords(bytes, version, ecc);
    const interleaved = interleaveBlocks(dataCodewords, version, ecc);
    return buildMatrix(interleaved, version, ecc);
}

/**
 * Renders text as crisp Unicode half-block terminal art (`▀`, `▄`, `█`, ` `) with a quiet zone.
 * By default renders light modules as `█` and dark modules as ` `, giving a true dark-on-light
 * QR code with a solid bright border on dark SSH / `docker logs` terminals.
 */
function renderTerminalQr(text, options = {}) {
    const quietZone = Number.isInteger(options.quietZone) && options.quietZone >= 0 ? options.quietZone : 4;
    const invert = Boolean(options.invert);
    const matrix = encodeQrMatrix(text, options);
    const size = matrix.length;
    const totalSize = size + quietZone * 2;

    const isDark = (r, c) => {
        if (r < quietZone || r >= size + quietZone || c < quietZone || c >= size + quietZone) {
            return false;
        }
        return matrix[r - quietZone][c - quietZone];
    };

    const lines = [];
    for (let r = 0; r < totalSize; r += 2) {
        let line = '';
        for (let c = 0; c < totalSize; c++) {
            const topDark = isDark(r, c) !== invert;
            const bottomDark = (r + 1 < totalSize ? isDark(r + 1, c) : false) !== invert;
            if (topDark && bottomDark) line += ' ';
            else if (!topDark && !bottomDark) line += '█';
            else if (topDark && !bottomDark) line += '▄';
            else line += '▀';
        }
        lines.push(line);
    }
    return lines.join('\n');
}

const ONION_HOST_RE = /^[a-z2-7]{56}\.onion$/;

/**
 * Normalizes a raw `.onion` hostname or URL to `http://<host>.onion`, or returns `null` if invalid.
 */
function normalizeOnionUrl(raw) {
    if (typeof raw !== 'string') return null;
    const trimmed = raw.trim();
    if (!trimmed || /[\u0000-\u001f\u007f\s<>\\]/.test(trimmed)) return null;
    const withScheme = /^https?:\/\//i.test(trimmed) ? trimmed : `http://${trimmed}`;
    let parsed;
    try {
        parsed = new URL(withScheme);
    } catch (_) {
        return null;
    }
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return null;
    if (parsed.username || parsed.password || parsed.search || parsed.hash) return null;
    if (parsed.pathname && parsed.pathname !== '/') return null;
    const host = parsed.hostname.toLowerCase();
    if (!ONION_HOST_RE.test(host)) return null;
    const portSuffix = parsed.port ? `:${parsed.port}` : '';
    return `${parsed.protocol}//${host}${portSuffix}`;
}

/**
 * Builds canonical onboarding URLs for a GhostKey `.onion` relay.
 */
function buildRelayOnboardingLinks(rawOnionUrl) {
    const onionUrl = normalizeOnionUrl(rawOnionUrl);
    if (!onionUrl) {
        throw new TypeError('Invalid .onion relay URL or hostname');
    }
    const encoded = encodeURIComponent(onionUrl);
    return {
        onionUrl,
        deepLink: `ghostkey://relay?url=${encoded}`,
        webLink: `https://www.owly.software/#relay=${encoded}`
    };
}

module.exports = {
    encodeQrMatrix,
    renderTerminalQr,
    normalizeOnionUrl,
    buildRelayOnboardingLinks
};
