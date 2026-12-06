"use client";

import React, { useEffect, useRef, useState } from "react";
import { motion, useMotionValue, useSpring, useTransform } from "framer-motion";
import type { OwlyMood } from "@/lib/i18n";

interface OwlyGuardianProps {
  mood?: OwlyMood;
  size?: number;
  interactive?: boolean;
  className?: string;
}

/**
 * Geometric Guardian Horned Owl ("Owly") with separated animatable SVG layers:
 * halo, branch, talons, tail, body, wing-left, wing-right, head, eyes.
 *
 * OWLY_SVG_SWAP_POINT: When the final vector SVG arrives, its grouped paths can
 * drop cleanly into these same layer groups without changing motion or mood logic.
 */
export function OwlyGuardian({
  mood = "WAVING",
  size = 280,
  interactive = true,
  className = "",
}: OwlyGuardianProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [isBlinking, setIsBlinking] = useState(false);

  const mouseX = useMotionValue(0);
  const mouseY = useMotionValue(0);

  const smoothX = useSpring(mouseX, { stiffness: 160, damping: 20 });
  const smoothY = useSpring(mouseY, { stiffness: 160, damping: 20 });

  const tiltY = useTransform(smoothX, [-1, 1], [-8, 8]);
  const tiltX = useTransform(smoothY, [-1, 1], [6, -6]);
  const pupilX = useTransform(smoothX, [-1, 1], [-3.2, 3.2]);
  const pupilY = useTransform(smoothY, [-1, 1], [-2.5, 2.5]);
  const haloShiftX = useTransform(smoothX, [-1, 1], [6, -6]);
  const haloShiftY = useTransform(smoothY, [-1, 1], [6, -6]);

  useEffect(() => {
    let timerA: ReturnType<typeof setTimeout>;
    let timerB: ReturnType<typeof setTimeout>;
    const scheduleBlink = () => {
      timerA = setTimeout(() => {
        setIsBlinking(true);
        timerB = setTimeout(() => {
          setIsBlinking(false);
          scheduleBlink();
        }, 125);
      }, 2800 + Math.random() * 1400);
    };
    scheduleBlink();
    return () => {
      clearTimeout(timerA);
      clearTimeout(timerB);
    };
  }, []);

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

  const haloColor =
    mood === "VERIFIED"
      ? "#22B853"
      : mood === "LOCKED"
        ? "#E53935"
        : mood === "KEYGEN"
          ? "#3FA9F5"
          : "#22B2F5";

  const isShy = mood === "SHY_PIN";
  const isWaving = mood === "WAVING";
  const isCurious = mood === "CURIOUS";
  const isKeygen = mood === "KEYGEN";
  const isVerified = mood === "VERIFIED";
  const isLocked = mood === "LOCKED";

  return (
    <div
      ref={containerRef}
      onMouseMove={handleMouseMove}
      onMouseLeave={handleMouseLeave}
      style={{ width: size, height: size, perspective: 900 }}
      className={`relative select-none flex items-center justify-center ${className}`}
    >
      <motion.div
        style={{
          rotateX: interactive ? tiltX : 0,
          rotateY: interactive ? tiltY : 0,
          transformStyle: "preserve-3d",
        }}
        animate={
          isLocked
            ? { y: [0, -3, 0], scale: [1, 0.985, 1] }
            : isVerified
              ? { y: [0, -10, 0], scale: [1, 1.03, 1] }
              : { y: [0, -6, 0] }
        }
        transition={{
          duration: isLocked ? 2.8 : 3.2,
          repeat: Infinity,
          ease: "easeInOut",
        }}
        className="w-full h-full"
      >
        <svg
          viewBox="0 0 400 400"
          className="w-full h-full overflow-visible drop-shadow-[0_18px_36px_rgba(10,21,32,0.28)]"
          aria-label="Owly Guardian Mascot"
        >
          <defs>
            <radialGradient id="owly-halo-grad" cx="50%" cy="45%" r="55%">
              <stop offset="0%" stopColor={haloColor} stopOpacity="0.98" />
              <stop offset="85%" stopColor={haloColor} stopOpacity="0.86" />
              <stop offset="100%" stopColor={haloColor} stopOpacity="0.72" />
            </radialGradient>
            <filter id="owly-eye-glow" x="-30%" y="-30%" width="160%" height="160%">
              <feGaussianBlur stdDeviation="2.5" result="blur" />
              <feMerge>
                <feMergeNode in="blur" />
                <feMergeNode in="SourceGraphic" />
              </feMerge>
            </filter>
          </defs>

          {/* Layer 1: Celestial Halo */}
          <motion.g
            id="owly-halo"
            style={{ x: interactive ? haloShiftX : 0, y: interactive ? haloShiftY : 0 }}
          >
            <motion.circle
              cx="200"
              cy="176"
              r="138"
              fill="url(#owly-halo-grad)"
              animate={{
                scale: isKeygen ? [1, 1.045, 1] : [1, 1.018, 1],
              }}
              transition={{ duration: isKeygen ? 1.4 : 3.4, repeat: Infinity, ease: "easeInOut" }}
              style={{ transformOrigin: "200px 176px" }}
            />
            {isKeygen && (
              <motion.circle
                cx="200"
                cy="176"
                r="150"
                fill="none"
                stroke="#F5A623"
                strokeWidth="2.5"
                strokeDasharray="10 10"
                animate={{ rotate: 360 }}
                transition={{ duration: 9, repeat: Infinity, ease: "linear" }}
                style={{ transformOrigin: "200px 176px" }}
              />
            )}
            {isVerified && (
              <motion.circle
                cx="200"
                cy="176"
                r="146"
                fill="none"
                stroke="#30D158"
                strokeWidth="3"
                initial={{ scale: 0.9, opacity: 0 }}
                animate={{ scale: [1, 1.06, 1], opacity: [0.8, 0.3, 0.8] }}
                transition={{ duration: 2, repeat: Infinity }}
                style={{ transformOrigin: "200px 176px" }}
              />
            )}
          </motion.g>

          {/* Layer 2: Angular Perch Branch */}
          <g id="owly-branch">
            <path
              d="M52 325 L258 332 L322 310 L328 317 L278 334 L344 334 L336 350 L250 347 L46 340 Z"
              fill="#3F5266"
              stroke="#08131E"
              strokeWidth="4.5"
              strokeLinejoin="round"
            />
          </g>

          {/* Layer 3: Tail Feathers */}
          <g id="owly-tail">
            <path
              d="M166 342 L180 378 L195 346 L200 386 L206 346 L221 378 L234 342 Z"
              fill="#15324F"
              stroke="#08131E"
              strokeWidth="5"
              strokeLinejoin="round"
            />
            <path d="M174 342 L183 368 L194 344 Z" fill="#2B5C8F" />
            <path d="M226 342 L217 368 L206 344 Z" fill="#2B5C8F" />
          </g>

          {/* Layer 4: Body Torso & White Chest Shield */}
          <g id="owly-body">
            <path
              d="M138 175 C118 220, 125 292, 162 340 L238 340 C275 292, 282 220, 262 175 Z"
              fill="#10243A"
              stroke="#08131E"
              strokeWidth="6"
              strokeLinejoin="round"
            />
            <path
              d="M161 182 C178 195, 192 204, 200 212 C208 204, 222 195, 239 182 C233 218, 226 254, 200 280 C174 254, 167 218, 161 182 Z"
              fill="#F5F8FA"
              stroke="#08131E"
              strokeWidth="4.5"
              strokeLinejoin="round"
            />
            <path
              d="M170 215 Q186 226 196 227 M230 215 Q214 226 204 227"
              fill="none"
              stroke="#10243A"
              strokeWidth="4"
              strokeLinecap="round"
            />
          </g>

          {/* Layer 5: Left Wing */}
          <motion.g
            id="owly-wing-left"
            style={{ transformOrigin: "145px 190px" }}
            animate={
              isShy
                ? { rotate: 118, x: 26, y: -34 }
                : isWaving
                  ? { rotate: [0, 8, 0], y: [0, -2, 0] }
                  : isKeygen
                    ? { rotate: [0, 14, 0] }
                    : { rotate: 0, x: 0, y: 0 }
            }
            transition={{
              duration: isShy ? 0.35 : 1.6,
              repeat: isShy ? 0 : Infinity,
              ease: "easeInOut",
            }}
          >
            <path
              d="M148 182 C110 202, 102 272, 134 328 C144 300, 154 275, 158 248 C156 224, 156 202, 148 182 Z"
              fill="#1A426B"
              stroke="#08131E"
              strokeWidth="6"
              strokeLinejoin="round"
            />
            <path
              d="M144 190 C123 203, 118 232, 125 262 C133 236, 141 215, 148 202 Z"
              fill="#22B2F5"
            />
            <path d="M122 260 L144 282" stroke="#08131E" strokeWidth="4" strokeLinecap="round" />
          </motion.g>

          {/* Layer 6: Right Wing (Waves warmly in WAVING mood!) */}
          <motion.g
            id="owly-wing-right"
            style={{ transformOrigin: "255px 190px" }}
            animate={
              isShy
                ? { rotate: -118, x: -26, y: -34 }
                : isWaving
                  ? { rotate: [-28, -56, -24, -52, -28], x: [0, 6, 0] }
                  : isKeygen
                    ? { rotate: [0, -14, 0] }
                    : { rotate: 0, x: 0, y: 0 }
            }
            transition={{
              duration: isShy ? 0.35 : isWaving ? 1.4 : 1.6,
              repeat: isShy ? 0 : Infinity,
              ease: "easeInOut",
            }}
          >
            <path
              d="M252 182 C290 202, 298 272, 266 328 C256 300, 246 275, 242 248 C244 224, 244 202, 252 182 Z"
              fill="#1A426B"
              stroke="#08131E"
              strokeWidth="6"
              strokeLinejoin="round"
            />
            <path
              d="M256 190 C277 203, 282 232, 275 262 C267 236, 259 215, 252 202 Z"
              fill="#22B2F5"
            />
            <path d="M278 260 L256 282" stroke="#08131E" strokeWidth="4" strokeLinecap="round" />
          </motion.g>

          {/* Layer 7: Talons Anchored on Branch */}
          <g id="owly-talons">
            <path
              d="M159 332 C159 315, 179 315, 182 332 M170 318 L170 340 M161 324 L158 338 M180 324 L183 338"
              fill="#F5A623"
              stroke="#08131E"
              strokeWidth="4.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
            <path
              d="M218 332 C221 315, 241 315, 241 332 M230 318 L230 340 M220 324 L217 338 M239 324 L242 338"
              fill="#F5A623"
              stroke="#08131E"
              strokeWidth="4.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </g>

          {/* Layer 8: Head, Horned Ear-Tufts, Facial Disc, Eyes & Beak */}
          <motion.g
            id="owly-head"
            style={{ transformOrigin: "200px 155px" }}
            animate={
              isCurious
                ? { rotate: [0, -10, -7, -10, 0] }
                : isLocked
                  ? { rotate: [0, -4, 4, 0] }
                  : { rotate: 0 }
            }
            transition={{
              duration: isCurious ? 2.6 : 0.7,
              repeat: isCurious ? Infinity : 0,
              ease: "easeInOut",
            }}
          >
            {/* Head silhouette */}
            <path
              d="M126 112 C110 144, 122 184, 158 196 C178 202, 192 204, 200 212 C208 204, 222 202, 242 196 C278 184, 290 144, 274 112 C258 84, 142 84, 126 112 Z"
              fill="#10243A"
              stroke="#08131E"
              strokeWidth="6"
              strokeLinejoin="round"
            />

            {/* Swept Horned Brows */}
            <path
              d="M196 128 C168 106, 134 86, 110 56 C122 76, 134 90, 142 96 C126 94, 112 88, 104 80 C114 102, 134 114, 158 118 L196 132 Z"
              fill="#3A7BB8"
              stroke="#08131E"
              strokeWidth="5"
              strokeLinejoin="round"
            />
            <path
              d="M204 128 C232 106, 266 86, 290 56 C278 76, 266 90, 258 96 C274 94, 288 88, 296 80 C286 102, 266 114, 242 118 L204 132 Z"
              fill="#3A7BB8"
              stroke="#08131E"
              strokeWidth="5"
              strokeLinejoin="round"
            />

            {/* Crisp White Facial Disc */}
            <path
              d="M140 118 C126 134, 128 168, 156 184 C174 194, 190 194, 200 202 C210 194, 226 194, 244 184 C272 168, 274 134, 260 118 C244 106, 214 120, 200 138 C186 120, 156 106, 140 118 Z"
              fill="#F5F8FA"
              stroke="#08131E"
              strokeWidth="5"
              strokeLinejoin="round"
            />

            {/* Layer 9: Eyes Group */}
            <g id="owly-eyes" filter="url(#owly-eye-glow)">
              {/* Left Eye */}
              <g transform="translate(168, 145)">
                <circle r="19" fill="#F5A623" stroke="#08131E" strokeWidth="4.5" />
                <motion.g style={{ x: interactive ? pupilX : 0, y: interactive ? pupilY : 0 }}>
                  <circle r="10.5" fill="#08131E" />
                  <circle cx="-4" cy="-4" r="3.4" fill="#FFFFFF" />
                </motion.g>
                {/* Eyelid / Blink / Shy */}
                {(isBlinking || isShy) && (
                  <path
                    d="M-19 0 A19 19 0 0 1 19 0 Z"
                    fill="#F5F8FA"
                    stroke="#08131E"
                    strokeWidth="3.5"
                  />
                )}
                {/* Fierce Guardian Brow Cut */}
                <path d="M-21 -12 Q0 -21 20 -6" fill="none" stroke="#08131E" strokeWidth="4.5" strokeLinecap="round" />
              </g>

              {/* Right Eye */}
              <g transform="translate(232, 145)">
                <circle r="19" fill="#F5A623" stroke="#08131E" strokeWidth="4.5" />
                <motion.g style={{ x: interactive ? pupilX : 0, y: interactive ? pupilY : 0 }}>
                  <circle r="10.5" fill="#08131E" />
                  <circle cx="-4" cy="-4" r="3.4" fill="#FFFFFF" />
                </motion.g>
                {(isBlinking || isShy) && (
                  <path
                    d="M-19 0 A19 19 0 0 1 19 0 Z"
                    fill="#F5F8FA"
                    stroke="#08131E"
                    strokeWidth="3.5"
                  />
                )}
                <path d="M-20 -6 Q0 -21 21 -12" fill="none" stroke="#08131E" strokeWidth="4.5" strokeLinecap="round" />
              </g>
            </g>

            {/* Amber-Gold Diamond Beak */}
            <path
              d="M200 148 L211 161 L200 180 L189 161 Z"
              fill="#F5A623"
              stroke="#08131E"
              strokeWidth="4"
              strokeLinejoin="round"
            />
          </motion.g>

          {/* Status Overlay Badges (Verified Check / Locked Padlock) */}
          {isVerified && (
            <motion.g
              initial={{ scale: 0, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ type: "spring", stiffness: 320, damping: 18 }}
              transform="translate(292, 266)"
            >
              <circle r="24" fill="#22B853" stroke="#08131E" strokeWidth="4" />
              <path
                d="M-9 1 L-2 8 L10 -6"
                fill="none"
                stroke="#FFFFFF"
                strokeWidth="4.5"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </motion.g>
          )}
          {isLocked && (
            <motion.g
              initial={{ scale: 0, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ type: "spring", stiffness: 320, damping: 18 }}
              transform="translate(292, 266)"
            >
              <circle r="24" fill="#E53935" stroke="#08131E" strokeWidth="4" />
              <path
                d="M-6 -2 V-6 A6 6 0 0 1 6 -6 V-2 M-9 -2 H9 V10 H-9 Z"
                fill="none"
                stroke="#FFFFFF"
                strokeWidth="3.2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </motion.g>
          )}
        </svg>
      </motion.div>
    </div>
  );
}

/** Compact vector mark for navbar & footer */
export function OwlyLogoMark({ size = 34 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true" className="shrink-0">
      <circle cx="32" cy="32" r="29" fill="#22B2F5" />
      <path
        d="M17 14 L25 22 C28 20 36 20 39 22 L47 14 C48 21 46 27 44 31 C45 38 41 48 32 52 C23 48 19 38 20 31 C18 27 16 21 17 14 Z"
        fill="#10243A"
        stroke="#08131E"
        strokeWidth="2.5"
        strokeLinejoin="round"
      />
      <path
        d="M21 25 C19 30 22 37 32 40 C42 37 45 30 43 25 C39 22 35 25 32 28 C29 25 25 22 21 25 Z"
        fill="#F5F8FA"
      />
      <circle cx="26.5" cy="30" r="3.4" fill="#F5A623" stroke="#08131E" strokeWidth="1.4" />
      <circle cx="37.5" cy="30" r="3.4" fill="#F5A623" stroke="#08131E" strokeWidth="1.4" />
      <circle cx="26.5" cy="30" r="1.6" fill="#08131E" />
      <circle cx="37.5" cy="30" r="1.6" fill="#08131E" />
      <path d="M32 31 L34.2 34 L32 37.5 L29.8 34 Z" fill="#F5A623" />
    </svg>
  );
}
