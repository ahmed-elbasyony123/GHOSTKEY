"use client";

import React, { useEffect, useRef, useState } from "react";
import { motion } from "framer-motion";

const CIPHER_CHARS = "0123456789ABCDEF#%*+";

export function SpotlightCard({
  children,
  className = "",
  delay = 0,
  id,
}: {
  children: React.ReactNode;
  className?: string;
  delay?: number;
  id?: string;
}) {
  const cardRef = useRef<HTMLDivElement | null>(null);

  const onMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    const el = cardRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    el.style.setProperty("--spot-x", `${e.clientX - rect.left}px`);
    el.style.setProperty("--spot-y", `${e.clientY - rect.top}px`);
  };

  return (
    <motion.div
      id={id}
      ref={cardRef}
      onMouseMove={onMouseMove}
      initial={{ opacity: 0, y: 20 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.15 }}
      transition={{ duration: 0.45, delay, ease: [0.22, 1, 0.36, 1] }}
      whileHover={{ y: -3 }}
      className={`spotlight-card rounded-2xl p-6 ${className}`}
    >
      {children}
    </motion.div>
  );
}

/**
 * Decodes monospace tokens or short headings through cryptographic noise on mount/change.
 */
export function CipherScrambleText({
  text,
  className = "",
  speedMs = 24,
}: {
  text: string;
  className?: string;
  speedMs?: number;
}) {
  const [display, setDisplay] = useState(text);

  useEffect(() => {
    const reduce = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    if (reduce) {
      setDisplay(text);
      return;
    }

    let frame = 0;
    const totalFrames = Math.min(18, Math.max(8, text.length));
    const timer = setInterval(() => {
      frame += 1;
      const ratio = frame / totalFrames;
      const revealed = Math.floor(text.length * ratio);
      const next = text
        .split("")
        .map((ch, i) => {
          if (ch === " " || ch === "-" || ch === "·") return ch;
          if (i < revealed) return ch;
          return CIPHER_CHARS[(i * 7 + frame * 3) % CIPHER_CHARS.length];
        })
        .join("");
      setDisplay(next);
      if (frame >= totalFrames) {
        clearInterval(timer);
        setDisplay(text);
      }
    }, speedMs);

    return () => clearInterval(timer);
  }, [text, speedMs]);

  return <span className={className}>{display}</span>;
}

export function RevealBlock({
  children,
  className = "",
  delay = 0,
  id,
}: {
  children: React.ReactNode;
  className?: string;
  delay?: number;
  id?: string;
}) {
  return (
    <motion.div
      id={id}
      initial={{ opacity: 0, y: 24 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.12 }}
      transition={{ duration: 0.5, delay, ease: [0.22, 1, 0.36, 1] }}
      className={className}
    >
      {children}
    </motion.div>
  );
}
