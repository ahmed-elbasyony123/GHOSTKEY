import React from "react";

const BIDI_TOKEN_REGEX = /[\u2066\u2069\u200E]*(\.onion\b|content:\/\/)[\u2066\u2069\u200E]*/g;

/**
 * Wraps inline `.onion` and `content://` tokens in explicit LTR-isolated spans
 * so Chromium never reverses leading `.` or trailing `://` inside RTL Arabic copy.
 */
export function BidiText({ text }: { text: string }) {
  const parts: React.ReactNode[] = [];
  let lastIndex = 0;
  let match: RegExpExecArray | null;
  BIDI_TOKEN_REGEX.lastIndex = 0;

  while ((match = BIDI_TOKEN_REGEX.exec(text)) !== null) {
    if (match.index > lastIndex) {
      parts.push(text.slice(lastIndex, match.index));
    }
    const token = match[1];
    parts.push(
      <span
        key={`${match.index}-${token}`}
        dir="ltr"
        style={{ unicodeBidi: "bidi-override", direction: "ltr" }}
        className="inline-block"
      >
        {token}
      </span>
    );
    lastIndex = match.index + match[0].length;
  }

  if (lastIndex < text.length) {
    parts.push(text.slice(lastIndex));
  }

  return <>{parts}</>;
}
