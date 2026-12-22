"use client";

import React, { useRef, useState } from "react";
import { motion, useMotionValue, useSpring, useTransform } from "framer-motion";
import type { OwlyMood } from "@/lib/i18n";
import { OwlySticker, type OwlyScene } from "./OwlySticker";

interface OwlyGuardianProps {
  mood?: OwlyMood;
  size?: number;
  interactive?: boolean;
  /** When true (Hero stage), Owly swoops in flying from afar and lands on a tree branch */
  perched?: boolean;
  className?: string;
}

const MOOD_TO_SCENE: Record<OwlyMood, OwlyScene> = {
  WAVING: "waving",
  CURIOUS: "curious",
  SHY_PIN: "shy_pin",
  KEYGEN: "keygen",
  VERIFIED: "verified",
  LOCKED: "locked",
};

/**
 * GhostKey's expressive Concept-A Owly Guardian mascot across all 6 moods:
 * WAVING, CURIOUS, SHY_PIN, KEYGEN, VERIFIED, LOCKED.
 */
export function OwlyGuardian({
  mood = "WAVING",
  size = 280,
  interactive = true,
  perched = false,
  className = "",
}: OwlyGuardianProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [replayKey, setReplayKey] = useState(0);

  const mouseX = useMotionValue(0);
  const mouseY = useMotionValue(0);

  const smoothX = useSpring(mouseX, { stiffness: 150, damping: 20 });
  const smoothY = useSpring(mouseY, { stiffness: 150, damping: 20 });

  const tiltY = useTransform(smoothX, [-1, 1], [-7, 7]);
  const tiltX = useTransform(smoothY, [-1, 1], [5, -5]);

  const handleMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    if (!interactive || !containerRef.current) return;
    const rect = containerRef.current.getBoundingClientRect();
    const nx = ((e.clientX - rect.left) / rect.width) * 2 - 1;
    const ny = ((e.clientY - rect.top) / rect.height) * 2 - 1;
    mouseX.set(Math.max(-1, Math.min(1, nx)));
    mouseY.set(Math.max(-1, Math.min(1, ny)));
  };

  const handleMouseLeave = () => {
    mouseX.set(0);
    mouseY.set(0);
  };

  const scene = MOOD_TO_SCENE[mood] ?? "waving";

  return (
    <div
      ref={containerRef}
      onMouseMove={handleMouseMove}
      onMouseLeave={handleMouseLeave}
      onClick={interactive ? () => setReplayKey((k) => k + 1) : undefined}
      style={{ width: size, height: size, perspective: 900 }}
      className={`relative select-none flex items-center justify-center ${
        interactive ? "cursor-pointer" : ""
      } ${className}`}
    >
      <motion.div
        style={{
          rotateX: interactive ? tiltX : 0,
          rotateY: interactive ? tiltY : 0,
          transformStyle: "preserve-3d",
        }}
        className="w-full h-full flex items-center justify-center"
      >
        <OwlySticker
          scene={scene}
          size={size}
          playMode={perched ? "perched-hero" : "idle"}
          replayKey={replayKey}
          className="!w-full !h-full"
          label={`Owly Guardian (${mood.toLowerCase()})`}
        />
      </motion.div>
    </div>
  );
}

/** Compact vector mark matching the exact Guardian Owly palette */
export function OwlyLogoMark({ size = 34 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true" className="shrink-0">
      <circle cx="32" cy="32" r="29" fill="#24B4F6" />
      <path
        d="M17 14 L25 22 C28 20 36 20 39 22 L47 14 C48 21 46 27 44 31 C45 38 41 48 32 52 C 23 48 19 38 20 31 C18 27 16 21 17 14 Z"
        fill="#020E1C"
        stroke="#020E1C"
        strokeWidth="2.2"
        strokeLinejoin="round"
      />
      <path
        d="M21 25 C19 30 22 37 32 40 C42 37 45 30 43 25 C39 22 35 25 32 28 C29 25 25 22 21 25 Z"
        fill="#F1F7FD"
      />
      <circle cx="26.5" cy="30" r="3.4" fill="#FDBD1B" stroke="#020E1C" strokeWidth="1.4" />
      <circle cx="37.5" cy="30" r="3.4" fill="#FDBD1B" stroke="#020E1C" strokeWidth="1.4" />
      <circle cx="26.5" cy="30" r="1.6" fill="#020E1C" />
      <circle cx="37.5" cy="30" r="1.6" fill="#020E1C" />
      <path d="M32 31 L34.2 34 L32 37.5 L29.8 34 Z" fill="#FDA619" />
    </svg>
  );
}
