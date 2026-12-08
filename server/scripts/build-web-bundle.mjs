import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const { getBuildInfo, readNormalizedBytes, sha256Hex } = require('../lib/buildInfo.js');

const here = path.dirname(fileURLToPath(import.meta.url));
const serverRoot = path.resolve(here, '..');
const publicDir = path.join(serverRoot, 'public');
const distDir = path.join(serverRoot, 'dist-web');
const checksumsPath = path.join(serverRoot, 'relay-checksums.json');

const WEB_ASSETS = [
    'app.css',
    'app.js',
    'ghostkey-core.mjs',
    'ghostkey-i18n.mjs',
    'ghostkey-ui.mjs',
    'openpgp.min.js'
];

function sriSha384(bytes) {
    return 'sha384-' + crypto.createHash('sha384').update(bytes).digest('base64');
}

function injectSriIntoHtml(html, assetHashes) {
    let out = html
        .replace(
            '<link rel="stylesheet" href="app.css">',
            `<link rel="stylesheet" href="app.css" integrity="${assetHashes['app.css'].sri}" crossorigin="anonymous">`
        )
        .replace(
            '<script src="openpgp.min.js"></script>',
            `<script src="openpgp.min.js" integrity="${assetHashes['openpgp.min.js'].sri}" crossorigin="anonymous"></script>`
        )
        .replace(
            '<script type="module" src="app.js"></script>',
            [
                `<link rel="modulepreload" href="ghostkey-core.mjs" integrity="${assetHashes['ghostkey-core.mjs'].sri}" crossorigin="anonymous">`,
                `<link rel="modulepreload" href="ghostkey-ui.mjs" integrity="${assetHashes['ghostkey-ui.mjs'].sri}" crossorigin="anonymous">`,
                `<link rel="modulepreload" href="ghostkey-i18n.mjs" integrity="${assetHashes['ghostkey-i18n.mjs'].sri}" crossorigin="anonymous">`,
                `<script type="module" src="app.js" integrity="${assetHashes['app.js'].sri}" crossorigin="anonymous"></script>`
            ].join('\n')
        );
    out = out.replace(
        '<meta name="referrer" content="no-referrer">',
        '<meta name="referrer" content="no-referrer">\n    <meta name="ghostkey-bundle-mode" content="standalone">'
    );
    return out;
}

export function buildAll({ checksumsOnly = false } = {}) {
    const buildInfo = getBuildInfo(serverRoot);
    const webFiles = {};

    for (const file of [...WEB_ASSETS, 'index.html'].sort()) {
        const srcPath = path.join(publicDir, file);
        webFiles[file] = sha256Hex(readNormalizedBytes(srcPath));
    }

    const checksumsManifest = {
        protocol: 2,
        buildSha256: buildInfo.buildSha256,
        serverFiles: buildInfo.files,
        webFiles
    };
    fs.writeFileSync(checksumsPath, JSON.stringify(checksumsManifest, null, 2) + '\n', 'utf8');

    if (checksumsOnly) {
        return { checksumsManifest, distDir: null, sriManifest: null };
    }

    fs.rmSync(distDir, { recursive: true, force: true });
    fs.mkdirSync(distDir, { recursive: true });

    const assetHashes = {};
    for (const asset of WEB_ASSETS) {
        const srcPath = path.join(publicDir, asset);
        const destPath = path.join(distDir, asset);
        const rawBytes = fs.readFileSync(srcPath);
        fs.writeFileSync(destPath, rawBytes);
        assetHashes[asset] = {
            sri: sriSha384(rawBytes),
            sha256: sha256Hex(readNormalizedBytes(srcPath))
        };
    }

    const indexSrcPath = path.join(publicDir, 'index.html');
    const rawHtml = fs.readFileSync(indexSrcPath, 'utf8');
    const bundledHtml = injectSriIntoHtml(rawHtml, assetHashes);
    const htmlBuf = Buffer.from(bundledHtml, 'utf8');
    fs.writeFileSync(path.join(distDir, 'index.html'), htmlBuf);
    assetHashes['index.html'] = {
        sri: sriSha384(htmlBuf),
        sha256: sha256Hex(Buffer.from(bundledHtml.replace(/\r\n/g, '\n'), 'utf8'))
    };

    const sriManifest = {
        protocol: 2,
        algorithm: 'sha384',
        relayBuildSha256: buildInfo.buildSha256,
        files: Object.fromEntries(Object.keys(assetHashes).sort().map((k) => [k, assetHashes[k]]))
    };
    fs.writeFileSync(path.join(distDir, 'sri-manifest.json'), JSON.stringify(sriManifest, null, 2) + '\n', 'utf8');

    return { checksumsManifest, distDir, sriManifest };
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
    const checksumsOnly = process.argv.includes('--checksums-only') || process.argv.includes('--checksums');
    const res = buildAll({ checksumsOnly });
    if (checksumsOnly) {
        console.log(`[checksums] Wrote relay-checksums.json (buildSha256=${res.checksumsManifest.buildSha256})`);
    } else {
        console.log(`[build-web-bundle] Built dist-web/ with SHA-384 SRI & relay-checksums.json (buildSha256=${res.checksumsManifest.buildSha256})`);
    }
}
