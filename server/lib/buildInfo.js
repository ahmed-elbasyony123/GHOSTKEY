'use strict';

const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const SERVER_SOURCE_FILES = [
    'lib/buildInfo.js',
    'lib/config.js',
    'lib/httpRoutes.js',
    'lib/mailboxStore.js',
    'lib/terminalQr.js',
    'lib/wsHub.js',
    'package.json',
    'server.js'
];

const TEXT_EXTENSIONS = new Set(['.js', '.mjs', '.json', '.html', '.css', '.txt', '.md']);

function readNormalizedBytes(filePath) {
    const raw = fs.readFileSync(filePath);
    const ext = path.extname(filePath).toLowerCase();
    if (!TEXT_EXTENSIONS.has(ext)) return raw;
    return Buffer.from(raw.toString('utf8').replace(/\r\n/g, '\n'), 'utf8');
}

function sha256Hex(bytes) {
    return crypto.createHash('sha256').update(bytes).digest('hex');
}

function computeBuildInfo(serverRoot = path.resolve(__dirname, '..')) {
    const aggregate = crypto.createHash('sha256');
    const files = {};
    for (const relPath of SERVER_SOURCE_FILES) {
        const fullPath = path.join(serverRoot, relPath);
        const bytes = readNormalizedBytes(fullPath);
        files[relPath] = sha256Hex(bytes);
        aggregate.update(relPath, 'utf8');
        aggregate.update('\0', 'utf8');
        aggregate.update(bytes);
        aggregate.update('\n', 'utf8');
    }
    return {
        buildSha256: aggregate.digest('hex'),
        files
    };
}

let cached = null;

function getBuildInfo(serverRoot) {
    if (serverRoot) return computeBuildInfo(serverRoot);
    if (!cached) cached = computeBuildInfo();
    return cached;
}

module.exports = {
    SERVER_SOURCE_FILES,
    computeBuildInfo,
    getBuildInfo,
    readNormalizedBytes,
    sha256Hex
};
