# ADR 0001: Keep the Web Console Zero-Dependency and CSP-Strict

## Status

Accepted

## Context

The GhostKey Web Console is served directly from the Blind Relay (`server/public/`) and is frequently accessed over Tor or untrusted networks. It currently enforces a strict Content Security Policy (`default-src 'none'; script-src 'self'; style-src 'self'`) with zero external fonts, scripts, styles, or CDNs.

When redesigning the Web Console to match WhatsApp Web's layout and GhostKey's visual system, we considered adopting a modern frontend framework (React/Next.js) versus keeping the existing vanilla HTML/CSS/ESM architecture.

## Decision

Keep the Web Console **zero-dependency** (vanilla HTML, CSS, ES modules, and inline UI chrome SVGs only). Do not introduce external frameworks, build pipelines, CDNs, or remote font assets into `server/public/`.

## Consequences

- **Positive:** Preserves the strict CSP and eliminates supply-chain and external-request leakage over Tor.
- **Positive:** Keeps `server/public/` tiny, instant to serve from any Blind Relay, and directly compatible with existing `npm run build:web-bundle` checksums and `node --test` suites (`test/ui.test.mjs`, `test/web-e2e.test.mjs`).
- **Trade-off:** Interactive UI state (drawers, menus, modals, media viewer) must be maintained explicitly in vanilla JS while preserving existing DOM IDs and keeping untrusted message rendering strictly SVG-free.
