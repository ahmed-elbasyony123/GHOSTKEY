/**
 * Strict Zero-Knowledge Relay deep-link parser and builder matching
 * android/.../net/RelayImportParser.kt and server/lib/terminalQr.js.
 *
 * Security invariants:
 * - `#relay=...` lives strictly in the URL hash fragment so browsers never transmit
 *   private `.onion` or self-hosted relay addresses to web servers.
 * - Accepts only Tor v3 `.onion` (`^[a-z2-7]{56}\.onion$`), `https://` clearnet hosts,
 *   or loopback addresses (`127.0.0.1`, `localhost`, `[::1]`).
 * - Rejects `javascript:`, `file:`, `data:`, userinfo (`@`), control/CRLF/bidi chars,
 *   clearnet `http://`, path traversal, and overlong URLs (> 512 chars).
 */

export const MAX_ENDPOINT_URL_LENGTH = 512;
const MAX_RAW_INPUT_LENGTH = 1536;
const MAX_LABEL_LENGTH = 48;

const V3_ONION_HOST_REGEX = /^[a-z2-7]{56}\.onion$/;
const BARE_V3_ONION_REGEX = /^[a-z2-7]{56}\.onion(?::\d{1,5})?\/?$/i;
const DNS_LABEL_REGEX = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;
const SAFE_PATH_REGEX = /^(?:\/[a-zA-Z0-9._~-]+)*\/?$/;
const PORT_DIGITS_REGEX = /^\d{1,5}$/;
const FORBIDDEN_URL_CHARS = /[\u0000-\u001F\u007F\s<>"'`\\\u202A-\u202E\u200E\u200F]/;
const CONTROL_OR_BIDI_CHARS = /[\u0000-\u001F\u007F\u202A-\u202E\u200E\u200F]/;
const ALIAS_CONTROL_CHARS = /[\r\n\t\u202A-\u202E\u200E\u200F<>]/g;

export type RelayTransportKind = "onion" | "https" | "loopback";

export interface ImportedRelayConfig {
  primaryUrl: string;
  backupUrl: string | null;
  label: string | null;
  isOnion: boolean;
  isLoopback: boolean;
  transportKind: RelayTransportKind;
}

interface ValidatedEndpoint {
  normalizedUrl: string;
  isOnion: boolean;
  isLoopback: boolean;
}

export function sanitizeRelayLabel(raw: string | null | undefined, maxLen = MAX_LABEL_LENGTH): string {
  if (!raw) return "";
  return raw.trim().replace(ALIAS_CONTROL_CHARS, "").slice(0, maxLen).trim();
}

function isLoopbackHost(host: string): boolean {
  const h = host.toLowerCase();
  return h === "127.0.0.1" || h === "localhost" || h === "[::1]" || h === "::1";
}

function isValidIpv4(host: string): boolean {
  const parts = host.split(".");
  if (parts.length !== 4) return false;
  return parts.every((part) => {
    if (!/^(?:0|[1-9]\d{0,2})$/.test(part)) return false;
    const n = Number(part);
    return Number.isInteger(n) && n >= 0 && n <= 255;
  });
}

function isValidClearnetHost(host: string): boolean {
  if (host.length > 253) return false;
  if (isValidIpv4(host)) {
    if (host === "0.0.0.0" || host === "255.255.255.255" || host.startsWith("0.")) {
      return false;
    }
    return true;
  }
  const labels = host.split(".");
  if (labels.length < 2) return false;
  return labels.every((label) => DNS_LABEL_REGEX.test(label));
}

function extractRawPort(rawAuthority: string): string | null {
  if (rawAuthority.startsWith("[")) {
    const closeIdx = rawAuthority.indexOf("]");
    if (closeIdx < 0) return "";
    const rest = rawAuthority.slice(closeIdx + 1);
    if (!rest) return null;
    if (!rest.startsWith(":")) return "";
    return rest.slice(1);
  }
  const colonIdx = rawAuthority.indexOf(":");
  if (colonIdx < 0) return null;
  if (rawAuthority.indexOf(":", colonIdx + 1) >= 0) return "";
  return rawAuthority.slice(colonIdx + 1);
}

export function validateRelayEndpointUrl(raw: string): ValidatedEndpoint | null {
  if (!raw || raw.length > MAX_ENDPOINT_URL_LENGTH) return null;
  if (FORBIDDEN_URL_CHARS.test(raw)) return null;

  const candidate = BARE_V3_ONION_REGEX.test(raw) ? `http://${raw}` : raw;
  const lower = candidate.toLowerCase();
  if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null;

  const schemeSepIdx = candidate.indexOf("://");
  const afterScheme = candidate.slice(schemeSepIdx + 3);
  if (!afterScheme) return null;
  if (afterScheme.includes("?") || afterScheme.includes("#")) return null;

  const pathStartIdx = afterScheme.indexOf("/");
  const rawAuthority = pathStartIdx >= 0 ? afterScheme.slice(0, pathStartIdx) : afterScheme;
  if (!rawAuthority || rawAuthority.includes("@")) return null;
  let rawHost = rawAuthority;
  if (rawAuthority.startsWith("[")) {
    const closeBracket = rawAuthority.indexOf("]");
    if (closeBracket < 0) return null;
    rawHost = rawAuthority.slice(0, closeBracket + 1);
  } else {
    const colonIdx = rawAuthority.indexOf(":");
    if (colonIdx >= 0) rawHost = rawAuthority.slice(0, colonIdx);
  }

  const portPart = extractRawPort(rawAuthority);
  if (portPart !== null) {
    if (!PORT_DIGITS_REGEX.test(portPart)) return null;
    const portNum = Number(portPart);
    if (!Number.isInteger(portNum) || portNum < 1 || portNum > 65535) return null;
  }

  const rawPath = pathStartIdx >= 0 ? afterScheme.slice(pathStartIdx) : "";
  if (rawPath) {
    if (!SAFE_PATH_REGEX.test(rawPath)) return null;
    if (rawPath.split("/").some((seg) => seg === ".." || seg === ".")) return null;
  }
  const normalizedPath = rawPath.replace(/\/+$/, "");

  let parsed: URL;
  try {
    parsed = new URL(candidate);
  } catch {
    return null;
  }
  if (parsed.username || parsed.password || parsed.search || parsed.hash) return null;

  const scheme = parsed.protocol.replace(":", "").toLowerCase();
  if (scheme !== "http" && scheme !== "https") return null;

  const host = parsed.hostname.toLowerCase();
  if (!host || rawHost.toLowerCase() !== host) return null;

  const isOnion = host === "onion" || host.endsWith(".onion");
  const isLoopback = isLoopbackHost(host);

  if (isOnion) {
    if (!V3_ONION_HOST_REGEX.test(host)) return null;
  } else if (!isLoopback) {
    if (scheme !== "https") return null;
    if (!isValidClearnetHost(host)) return null;
  }

  const portSuffix = parsed.port ? `:${parsed.port}` : "";
  const normalizedUrl = `${scheme}://${host}${portSuffix}${normalizedPath}`;
  if (normalizedUrl.length > MAX_ENDPOINT_URL_LENGTH) return null;

  return {
    normalizedUrl,
    isOnion,
    isLoopback,
  };
}

function decodeParam(raw: string): string | null {
  try {
    return decodeURIComponent(raw.replace(/\+/g, "%20"));
  } catch {
    return null;
  }
}

function parseParamMap(rawQuery: string): Record<string, string> | null {
  if (!rawQuery) return {};
  const result: Record<string, string> = {};
  for (const pair of rawQuery.split("&")) {
    if (!pair) continue;
    const eq = pair.indexOf("=");
    if (eq <= 0) continue;
    const key = decodeParam(pair.slice(0, eq))?.toLowerCase();
    const value = decodeParam(pair.slice(eq + 1));
    if (key == null || value == null) return null;
    if (CONTROL_OR_BIDI_CHARS.test(key) || CONTROL_OR_BIDI_CHARS.test(value)) {
      return null;
    }
    if (!(key in result)) {
      result[key] = value;
    }
  }
  return result;
}

function buildConfig(
  rawPrimary: string,
  rawBackup?: string | null,
  rawLabel?: string | null
): ImportedRelayConfig | null {
  const primary = validateRelayEndpointUrl(rawPrimary);
  if (!primary) return null;

  let backup: ValidatedEndpoint | null = null;
  if (rawBackup && rawBackup.length > 0) {
    backup = validateRelayEndpointUrl(rawBackup);
    if (!backup) return null;
  }

  const cleanBackupUrl =
    backup && backup.normalizedUrl !== primary.normalizedUrl ? backup.normalizedUrl : null;

  let cleanLabel: string | null = null;
  if (rawLabel) {
    if (CONTROL_OR_BIDI_CHARS.test(rawLabel)) return null;
    const sanitized = sanitizeRelayLabel(rawLabel, MAX_LABEL_LENGTH);
    cleanLabel = sanitized.length > 0 ? sanitized : null;
  }

  const isOnion = primary.isOnion || Boolean(backup?.isOnion && cleanBackupUrl);
  const transportKind: RelayTransportKind = primary.isOnion
    ? "onion"
    : primary.isLoopback
      ? "loopback"
      : "https";

  return {
    primaryUrl: primary.normalizedUrl,
    backupUrl: cleanBackupUrl,
    label: cleanLabel,
    isOnion,
    isLoopback: primary.isLoopback,
    transportKind,
  };
}

function parseRelayParams(params: Record<string, string> | null): ImportedRelayConfig | null {
  if (!params || !("relay" in params)) return null;
  const rawRelayValue = params.relay;
  if (!rawRelayValue) return null;

  let primaryCandidate = rawRelayValue;
  let backupCandidate: string | undefined = params.backup;
  let labelCandidate: string | undefined = params.name ?? params.label;

  // Support nested format: #relay=url=<encoded>&backup=<optional>&name=<optional>
  if (rawRelayValue.toLowerCase().startsWith("url=")) {
    const nested = parseParamMap(rawRelayValue);
    if (!nested || !nested.url) return null;
    primaryCandidate = nested.url;
    if (!backupCandidate) backupCandidate = nested.backup;
    if (!labelCandidate) labelCandidate = nested.name ?? nested.label;
  }

  return buildConfig(primaryCandidate, backupCandidate, labelCandidate);
}

function parseGhostKeyDeepLink(trimmed: string): ImportedRelayConfig | null {
  let uri: URL;
  try {
    uri = new URL(trimmed);
  } catch {
    return null;
  }
  if (uri.protocol.toLowerCase() !== "ghostkey:") return null;
  if (uri.hostname.toLowerCase() !== "relay") return null;
  if (uri.username || uri.password) return null;
  if (uri.pathname && uri.pathname !== "/") return null;
  if (uri.hash) return null;

  const rawQuery = uri.search.startsWith("?") ? uri.search.slice(1) : uri.search;
  const params = parseParamMap(rawQuery);
  if (!params || !params.url) return null;
  return buildConfig(params.url, params.backup, params.name ?? params.label);
}

function isOwlyUniversalLink(lower: string): boolean {
  return lower.startsWith("https://www.owly.software") || lower.startsWith("https://owly.software");
}

function parseOwlyUniversalLink(trimmed: string): ImportedRelayConfig | null {
  let uri: URL;
  try {
    uri = new URL(trimmed);
  } catch {
    return null;
  }
  if (uri.protocol.toLowerCase() !== "https:") return null;
  const host = uri.hostname.toLowerCase();
  if (host !== "owly.software" && host !== "www.owly.software") return null;
  if (uri.username || uri.password) return null;

  const rawFrag = uri.hash.startsWith("#") ? uri.hash.slice(1) : uri.hash;
  const rawQuery = uri.search.startsWith("?") ? uri.search.slice(1) : uri.search;
  return parseLocationRelay(rawFrag, rawQuery);
}

/**
 * Parses `window.location.hash` / `window.location.search` strictly client-side.
 * Prefers `#relay=...` fragment so relay addresses are never transmitted to servers,
 * with `?relay=...` query fallback.
 */
export function parseLocationRelay(hash: string, search = ""): ImportedRelayConfig | null {
  const cleanHash = hash.startsWith("#") ? hash.slice(1) : hash;
  const cleanSearch = search.startsWith("?") ? search.slice(1) : search;

  if (cleanHash && cleanHash.length <= MAX_RAW_INPUT_LENGTH && !CONTROL_OR_BIDI_CHARS.test(cleanHash)) {
    const fragParams = parseParamMap(cleanHash);
    const parsedFromHash = parseRelayParams(fragParams);
    if (parsedFromHash) return parsedFromHash;
  }

  if (cleanSearch && cleanSearch.length <= MAX_RAW_INPUT_LENGTH && !CONTROL_OR_BIDI_CHARS.test(cleanSearch)) {
    const queryParams = parseParamMap(cleanSearch);
    const parsedFromQuery = parseRelayParams(queryParams);
    if (parsedFromQuery) return parsedFromQuery;
  }

  return null;
}

/**
 * Parses any supported relay deep link (`ghostkey://relay?...`), universal link
 * (`https://www.owly.software/#relay=...`), fragment (`#relay=...`), or raw `.onion`/`https://` URL.
 */
export function parseRelayInput(rawInput: string | null | undefined): ImportedRelayConfig | null {
  if (rawInput == null) return null;
  if (CONTROL_OR_BIDI_CHARS.test(rawInput)) return null;
  const trimmed = rawInput.replace(/^ +| +$/g, "");
  if (!trimmed || trimmed.length > MAX_RAW_INPUT_LENGTH) return null;

  const lower = trimmed.toLowerCase();
  if (lower.startsWith("ghostkey://")) return parseGhostKeyDeepLink(trimmed);
  if (isOwlyUniversalLink(lower)) return parseOwlyUniversalLink(trimmed);
  if (lower.startsWith("#") || lower.startsWith("relay=")) {
    return parseLocationRelay(trimmed.startsWith("#") ? trimmed : `#${trimmed}`, "");
  }
  if (lower.startsWith("?")) {
    return parseLocationRelay("", trimmed);
  }

  const validated = validateRelayEndpointUrl(trimmed);
  if (!validated) return null;
  return {
    primaryUrl: validated.normalizedUrl,
    backupUrl: null,
    label: null,
    isOnion: validated.isOnion,
    isLoopback: validated.isLoopback,
    transportKind: validated.isOnion ? "onion" : validated.isLoopback ? "loopback" : "https",
  };
}

/**
 * Builds canonical `ghostkey://relay?url=...` deep link matching `RelayImportParser.buildRelayDeepLink`.
 */
export function buildRelayDeepLink(
  primaryUrl: string,
  backupUrl?: string | null,
  label?: string | null
): string | null {
  const validPrimary = validateRelayEndpointUrl(primaryUrl.trim());
  if (!validPrimary) return null;

  let validBackup: ValidatedEndpoint | null = null;
  if (backupUrl && backupUrl.trim()) {
    validBackup = validateRelayEndpointUrl(backupUrl.trim());
    if (!validBackup) return null;
  }

  const cleanLabel = sanitizeRelayLabel(label, MAX_LABEL_LENGTH);
  let out = `ghostkey://relay?url=${encodeURIComponent(validPrimary.normalizedUrl)}`;
  if (validBackup && validBackup.normalizedUrl !== validPrimary.normalizedUrl) {
    out += `&backup=${encodeURIComponent(validBackup.normalizedUrl)}`;
  }
  if (cleanLabel) {
    out += `&name=${encodeURIComponent(cleanLabel)}`;
  }
  return out;
}

/**
 * Builds canonical zero-knowledge `https://www.owly.software/#relay=...` universal link.
 */
export function buildRelayWebLink(
  primaryUrl: string,
  backupUrl?: string | null,
  label?: string | null
): string | null {
  const validPrimary = validateRelayEndpointUrl(primaryUrl.trim());
  if (!validPrimary) return null;

  let validBackup: ValidatedEndpoint | null = null;
  if (backupUrl && backupUrl.trim()) {
    validBackup = validateRelayEndpointUrl(backupUrl.trim());
    if (!validBackup) return null;
  }

  const cleanLabel = sanitizeRelayLabel(label, MAX_LABEL_LENGTH);
  let out = `https://www.owly.software/#relay=${encodeURIComponent(validPrimary.normalizedUrl)}`;
  if (validBackup && validBackup.normalizedUrl !== validPrimary.normalizedUrl) {
    out += `&backup=${encodeURIComponent(validBackup.normalizedUrl)}`;
  }
  if (cleanLabel) {
    out += `&name=${encodeURIComponent(cleanLabel)}`;
  }
  return out;
}
