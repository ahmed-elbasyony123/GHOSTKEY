"use client";

import React, { useEffect, useState } from "react";
import { motion, useReducedMotion } from "framer-motion";

export type OwlyScene =
  | "waving"
  | "curious"
  | "shy_pin"
  | "keygen"
  | "verified"
  | "locked"
  | "privacy_burn"
  | "tor_stealth"
  | "mesh_radar";

interface OwlyStickerProps {
  scene: OwlyScene;
  size?: number;
  /**
   * "perched-hero": Owly swoops in flying from afar on a curved arc, lands with
   * squash & stretch on a stylized tree branch that flexes under its weight, then
   * settles with calm breathing. Click replays the flight landing.
   * "hover-and-view": Telegram-style feature card animation — plays once on view
   * and replays cleanly on hover or click.
   * "idle": Gentle breathing loop with subtle mood motion.
   */
  playMode?: "perched-hero" | "hover-and-view" | "idle";
  replayKey?: number;
  className?: string;
  label?: string;
}

const SCENE_MOTION: Record<
  OwlyScene,
  {
    y: number[];
    rotate: number[];
    scaleX: number[];
    scaleY: number[];
    duration: number;
  }
> = {
  waving: {
    y: [0, -12, 2, -4, 0],
    rotate: [0, -5, 4, -2, 0],
    scaleX: [1, 0.96, 1.05, 0.99, 1],
    scaleY: [1, 1.05, 0.95, 1.01, 1],
    duration: 0.95,
  },
  curious: {
    y: [0, -4, 0, -2, 0],
    rotate: [0, 8, -6, 3, 0],
    scaleX: [1, 1.02, 0.99, 1.01, 1],
    scaleY: [1, 0.99, 1.02, 1, 1],
    duration: 1.05,
  },
  shy_pin: {
    y: [0, 3, -3, 2, 0],
    rotate: [0, -4, 4, -2, 0],
    scaleX: [1, 1.04, 0.98, 1.01, 1],
    scaleY: [1, 0.96, 1.02, 0.99, 1],
    duration: 0.95,
  },
  keygen: {
    y: [0, -9, 1, -3, 0],
    rotate: [0, -4, 5, -1, 0],
    scaleX: [1, 0.97, 1.04, 1, 1],
    scaleY: [1, 1.04, 0.96, 1, 1],
    duration: 0.95,
  },
  verified: {
    y: [0, -16, 2, -6, 0],
    rotate: [0, -4, 4, -2, 0],
    scaleX: [1, 0.94, 1.07, 0.98, 1],
    scaleY: [1, 1.07, 0.93, 1.02, 1],
    duration: 1.0,
  },
  locked: {
    y: [0, -3, 0, 0, 0],
    rotate: [0, -6, 6, -3, 0],
    scaleX: [1, 1.03, 0.98, 1.01, 1],
    scaleY: [1, 0.97, 1.02, 0.99, 1],
    duration: 0.75,
  },
  privacy_burn: {
    y: [0, -6, 0, -2, 0],
    rotate: [0, -4, 3, -1, 0],
    scaleX: [1, 0.98, 1.03, 1, 1],
    scaleY: [1, 1.02, 0.98, 1, 1],
    duration: 0.95,
  },
  tor_stealth: {
    y: [0, -11, -4, -7, 0],
    rotate: [0, -3, 3, -1, 0],
    scaleX: [1, 0.98, 1.02, 1, 1],
    scaleY: [1, 1.03, 0.99, 1, 1],
    duration: 1.1,
  },
  mesh_radar: {
    y: [0, -8, 1, -3, 0],
    rotate: [0, 5, -4, 2, 0],
    scaleX: [1, 0.98, 1.03, 1, 1],
    scaleY: [1, 1.03, 0.97, 1, 1],
    duration: 0.95,
  },
};

/** Stylized tree branch matching Concept A's dark-navy outline & warm storybook palette */
function TreeBranchSvg({ className = "" }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 320 76"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      {/* Main branch */}
      <path
        d="M 14 48 C 68 38, 134 33, 202 36 C 244 38, 280 30, 306 18 C 309 22, 308 27, 304 31 C 276 44, 238 51, 198 50 C 132 48, 72 53, 20 62 C 12 60, 10 53, 14 48 Z"
        fill="#5B3D2E"
        stroke="#0D2238"
        strokeWidth="4.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      {/* Warm upper bark highlight */}
      <path
        d="M 32 47 C 86 39, 146 36, 206 39 C 240 40, 270 34, 294 24"
        stroke="#865E48"
        strokeWidth="3.2"
        strokeLinecap="round"
        opacity="0.72"
      />
      {/* Small side twig */}
      <path
        d="M 232 36 C 244 26, 256 18, 268 14"
        stroke="#0D2238"
        strokeWidth="7"
        strokeLinecap="round"
      />
      <path
        d="M 232 36 C 244 26, 256 18, 268 14"
        stroke="#5B3D2E"
        strokeWidth="3.2"
        strokeLinecap="round"
      />
      {/* Two vibrant GhostKey cyan-emerald leaves */}
      <path
        d="M 268 14 C 276 4, 294 4, 298 12 C 292 22, 276 23, 268 14 Z"
        fill="#22C55E"
        stroke="#0D2238"
        strokeWidth="3.2"
        strokeLinejoin="round"
      />
      <path
        d="M 254 20 C 248 8, 260 1, 269 6 C 269 14, 262 20, 254 20 Z"
        fill="#38BDF8"
        stroke="#0D2238"
        strokeWidth="3"
        strokeLinejoin="round"
      />
      {/* Subtle contact shadow under Owly's feet */}
      <ellipse cx="158" cy="39" rx="54" ry="6.5" fill="#061322" opacity="0.34" />
    </svg>
  );
}

export function OwlySticker({
  scene,
  size = 128,
  playMode = "idle",
  replayKey = 0,
  className = "",
  label = "Owly mascot",
}: OwlyStickerProps) {
  const reducedMotion = useReducedMotion();
  const [pulseCount, setPulseCount] = useState(0);
  const [flightKey, setFlightKey] = useState(0);

  useEffect(() => {
    if (replayKey > 0) {
      if (playMode === "perched-hero") {
        setFlightKey((k) => k + 1);
      } else {
        setPulseCount((c) => c + 1);
      }
    }
  }, [replayKey, playMode]);

  const src = `/owly/owly_${scene}.webp`;
  const motionSpec = SCENE_MOTION[scene] ?? SCENE_MOTION.waving;

  // --- PERCHED HERO MODE: Flies in from afar on a curved arc & lands on a tree branch ---
  if (playMode === "perched-hero") {
    return (
      <div
        style={{ width: size, height: size }}
        className={`relative select-none flex items-center justify-center ${className}`}
      >
        {/* Subtle curved flight trail fading out as Owly arrives */}
        {!reducedMotion && (
          <motion.svg
            key={`trail-${flightKey}`}
            viewBox="0 0 300 300"
            fill="none"
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 w-full h-full overflow-visible"
            initial={{ opacity: 0 }}
            animate={{ opacity: [0, 0.65, 0] }}
            transition={{ duration: 1.05, times: [0, 0.35, 1], ease: "easeOut" }}
          >
            <motion.path
              d="M 278 36 C 232 62, 198 112, 162 154"
              stroke="url(#owlyTrailGrad)"
              strokeWidth="4"
              strokeLinecap="round"
              strokeDasharray="10 10"
              initial={{ pathLength: 0 }}
              animate={{ pathLength: 1 }}
              transition={{ duration: 0.72, ease: "easeOut" }}
            />
            <defs>
              <linearGradient id="owlyTrailGrad" x1="278" y1="36" x2="162" y2="154" gradientUnits="userSpaceOnUse">
                <stop stopColor="#38BDF8" stopOpacity="0" />
                <stop offset="0.55" stopColor="#38BDF8" stopOpacity="0.85" />
                <stop offset="1" stopColor="#FDBD1B" stopOpacity="0" />
              </linearGradient>
            </defs>
          </motion.svg>
        )}

        {/* Stylized tree branch that flexes downward right as Owly lands */}
        <motion.div
          key={`branch-${flightKey}`}
          className="pointer-events-none absolute bottom-[2%] left-[-4%] w-[108%] z-0"
          initial={reducedMotion ? false : { y: 0, rotate: 0 }}
          animate={
            reducedMotion
              ? { y: 0, rotate: 0 }
              : {
                  y: [0, 0, 7, -2, 0],
                  rotate: [0, 0, 2.1, -0.7, 0],
                }
          }
          transition={{
            duration: 1.35,
            times: [0, 0.58, 0.72, 0.86, 1],
            ease: "easeOut",
          }}
        >
          <TreeBranchSvg className="w-full h-auto drop-shadow-[0_10px_18px_rgba(2,13,26,0.42)]" />
        </motion.div>

        {/* Flying Owly swooping in from afar -> landing squash & stretch -> calm breathing */}
        <motion.div
          key={`fly-${flightKey}`}
          className="relative z-10 w-[86%] h-[86%] -mt-[11%] flex items-center justify-center"
          initial={
            reducedMotion
              ? false
              : {
                  x: 120,
                  y: -115,
                  scale: 0.24,
                  rotate: -20,
                  opacity: 0.15,
                }
          }
          animate={
            reducedMotion
              ? { x: 0, y: 0, scale: 1, rotate: 0, opacity: 1 }
              : {
                  x: [120, 48, 6, 0, 0],
                  y: [-115, -56, -14, 5, 0],
                  scaleX: [0.24, 0.66, 0.96, 1.07, 1],
                  scaleY: [0.24, 0.7, 1.05, 0.92, 1],
                  rotate: [-20, 9, -5, 2, 0],
                  opacity: [0.15, 1, 1, 1, 1],
                }
          }
          transition={{
            duration: 1.28,
            times: [0, 0.38, 0.62, 0.78, 1],
            ease: [0.22, 1, 0.36, 1],
          }}
        >
          <motion.img
            src={src}
            alt={label}
            width={512}
            height={512}
            draggable={false}
            animate={
              reducedMotion
                ? undefined
                : {
                    y: [0, -4, 0],
                    rotate: [0, -1.2, 1, 0],
                  }
            }
            transition={{
              delay: 1.35,
              duration: 3.8,
              repeat: Infinity,
              ease: "easeInOut",
            }}
            className="w-full h-full object-contain drop-shadow-[0_16px_26px_rgba(2,13,26,0.38)]"
          />
        </motion.div>
      </div>
    );
  }

  // --- FEATURE CARD & DIALOG MODES: Scene-specific expressive motion ---
  const isHoverView = playMode === "hover-and-view";

  return (
    <div
      style={{ width: size, height: size }}
      className={`relative select-none flex items-center justify-center ${className}`}
    >
      {/* Subtle scene accent aura for Tor / Mesh / Verified */}
      {scene === "tor_stealth" && !reducedMotion && (
        <motion.div
          aria-hidden="true"
          animate={{ rotate: 360 }}
          transition={{ duration: 16, repeat: Infinity, ease: "linear" }}
          className="pointer-events-none absolute inset-[6%] rounded-full border border-dashed border-sky-400/25"
        />
      )}
      {scene === "mesh_radar" && !reducedMotion && (
        <motion.div
          aria-hidden="true"
          key={`radar-${pulseCount}`}
          initial={{ scale: 0.75, opacity: 0.45 }}
          animate={{ scale: 1.12, opacity: 0 }}
          transition={{ duration: 1.2, ease: "easeOut" }}
          className="pointer-events-none absolute inset-[12%] rounded-full border-2 border-sky-400/40"
        />
      )}

      <motion.img
        key={isHoverView ? `pulse-${pulseCount}` : scene}
        src={src}
        alt={label}
        width={512}
        height={512}
        loading={isHoverView ? "lazy" : "eager"}
        draggable={false}
        initial={isHoverView && !reducedMotion ? { scale: 0.92, y: 6, opacity: 0.85 } : false}
        whileInView={
          isHoverView && !reducedMotion
            ? {
                scale: 1,
                opacity: 1,
                y: motionSpec.y,
                rotate: motionSpec.rotate,
                scaleX: motionSpec.scaleX,
                scaleY: motionSpec.scaleY,
              }
            : undefined
        }
        viewport={isHoverView ? { once: true, amount: 0.3 } : undefined}
        animate={
          !isHoverView && !reducedMotion
            ? {
                y: [0, -5, 0],
                rotate: scene === "curious" ? [-2, 3, -2] : [0, -1.5, 1.5, 0],
              }
            : undefined
        }
        transition={
          isHoverView
            ? { duration: motionSpec.duration, ease: [0.22, 1, 0.36, 1] }
            : { duration: 3.4, repeat: Infinity, ease: "easeInOut" }
        }
        className="relative z-10 w-full h-full object-contain drop-shadow-[0_12px_20px_rgba(2,13,26,0.32)]"
      />
    </div>
  );
}
