/**
 * Quick Pair code & link utilities matching android/.../RendezvousPairing.kt
 * and server/public/ghostkey-core.mjs.
 * Note: `#pair=...` is a URL hash fragment; browsers never transmit it to servers.
 */

export const QUICK_PAIR_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
export const QUICK_PAIR_LEN = 10;

const LINK_PARAM_REGEX = /(?:^|[#&?])(?:pair|c)=([^&#\s]+)/i;

export function normalizeQuickPairCode(rawInput: string): string | null {
  const cleaned = rawInput.toUpperCase().replace(/[^0-9A-Z]/g, "");
  if (cleaned.length !== QUICK_PAIR_LEN) return null;
  for (const ch of cleaned) {
    if (!QUICK_PAIR_ALPHABET.includes(ch)) return null;
  }
  return cleaned;
}

export function formatQuickPairCode(canonical: string): string {
  const clean = normalizeQuickPairCode(canonical);
  if (!clean) return "";
  return `${clean.slice(0, 5)}-${clean.slice(5)}`;
}

export function extractQuickPairCode(rawInput: string): string | null {
  const trimmed = rawInput.trim();
  if (!trimmed) return null;

  const paramMatch = LINK_PARAM_REGEX.exec(trimmed);
  if (paramMatch?.[1]) {
    try {
      const decoded = decodeURIComponent(paramMatch[1]);
      const normalized = normalizeQuickPairCode(decoded);
      if (normalized) return formatQuickPairCode(normalized);
    } catch {
      // fall through
    }
  }

  const hashIdx = trimmed.indexOf("#");
  if (hashIdx >= 0 && hashIdx + 1 < trimmed.length) {
    const frag = trimmed.slice(hashIdx + 1).replace(/^pair=/i, "");
    try {
      const decoded = decodeURIComponent(frag);
      const normalized = normalizeQuickPairCode(decoded);
      if (normalized) return formatQuickPairCode(normalized);
    } catch {
      // fall through
    }
  }

  const direct = normalizeQuickPairCode(trimmed);
  return direct ? formatQuickPairCode(direct) : null;
}

export function buildAppPairLink(formattedCode: string): string {
  return `ghostkey://pair?c=${encodeURIComponent(formattedCode)}`;
}

export function buildWebPairLink(formattedCode: string): string {
  return `https://www.owly.software/#pair=${encodeURIComponent(formattedCode)}`;
}
