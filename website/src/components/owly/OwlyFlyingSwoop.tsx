"use client";

import React from "react";
import { motion } from "framer-motion";

export type SwoopDirection = "down" | "rtl-sweep" | "ltr-sweep";

interface OwlyFlyingSwoopProps {
  direction: SwoopDirection;
  accentColor?: string;
}

/**
 * Top-Down Bird's-Eye View Flying Owly matching the geometric Guardian Owl palette.
 * Glides with majestic, deliberate wingbeats (0.46s cycle) across the viewport.
 */
export function OwlyFlyingSwoop({
  direction,
  accentColor = "#22B2F5",
}: OwlyFlyingSwoopProps) {
  const rotation =
    direction === "down" ? 180 : direction === "rtl-sweep" ? -90 : 90;

  return (
    <div
      style={{ transform: `rotate(${rotation}deg)` }}
      className="relative flex items-center justify-center pointer-events-none select-none"
    >
      {/* Glowing Slipstream Aura */}
      <motion.div
        animate={{ opacity: [0.45, 0.9, 0.45], scale: [0.95, 1.08, 0.95] }}
        transition={{ duration: 0.7, repeat: Infinity, ease: "easeInOut" }}
        className="absolute w-80 h-48 rounded-full blur-2xl"
        style={{
          background: `radial-gradient(circle, ${accentColor}55 0%, rgba(245,166,35,0.28) 55%, transparent 75%)`,
        }}
      />

      <svg
        width="270"
        height="200"
        viewBox="0 0 260 190"
        className="overflow-visible drop-shadow-[0_16px_28px_rgba(8,19,30,0.45)]"
        aria-hidden="true"
      >
        {/* Wind Wake Trails & Feather Motes behind wings and tail */}
        <motion.path
          d="M34 114 L26 178 M226 114 L234 178 M112 146 L104 205 M130 152 L130 218 M148 146 L156 205"
          stroke={accentColor}
          strokeWidth="2.6"
          strokeLinecap="round"
          strokeDasharray="14 12"
          animate={{ strokeDashoffset: [0, -52] }}
          transition={{ duration: 0.65, repeat: Infinity, ease: "linear" }}
        />

        {/* Tail Fan (Top-Down) */}
        <motion.g
          style={{ transformOrigin: "130px 128px" }}
          animate={{ scaleX: [0.95, 1.06, 0.95] }}
          transition={{ duration: 0.46, repeat: Infinity, ease: "easeInOut" }}
        >
          <path
            d="M114 122 L102 158 L120 150 L130 164 L140 150 L158 158 L146 122 Z"
            fill="#15324F"
            stroke="#08131E"
            strokeWidth="4"
            strokeLinejoin="round"
          />
          <path d="M120 124 L112 148 L127 142 Z" fill="#2B5C8F" />
          <path d="M140 124 L148 148 L133 142 Z" fill="#2B5C8F" />
        </motion.g>

        {/* Left Spread Wing (Deliberate Owl Wingbeats) */}
        <motion.g
          style={{ transformOrigin: "112px 86px" }}
          animate={{
            scaleX: [1, 0.74, 1],
            rotate: [-5, 15, -5],
          }}
          transition={{ duration: 0.46, repeat: Infinity, ease: "easeInOut" }}
        >
          <path
            d="M115 74 C76 60, 28 74, 8 106 C34 110, 62 118, 86 116 C100 112, 110 102, 115 92 Z"
            fill="#1A426B"
            stroke="#08131E"
            strokeWidth="4.5"
            strokeLinejoin="round"
          />
          <path
            d="M112 78 C78 68, 42 78, 22 98 C44 96, 72 96, 104 92 Z"
            fill="#22B2F5"
          />
          <path
            d="M42 108 L64 96 M62 112 L84 98 M82 112 L98 98"
            stroke="#08131E"
            strokeWidth="3"
            strokeLinecap="round"
          />
        </motion.g>

        {/* Right Spread Wing (Deliberate Owl Wingbeats) */}
        <motion.g
          style={{ transformOrigin: "148px 86px" }}
          animate={{
            scaleX: [1, 0.74, 1],
            rotate: [5, -15, 5],
          }}
          transition={{ duration: 0.46, repeat: Infinity, ease: "easeInOut" }}
        >
          <path
            d="M145 74 C184 60, 232 74, 252 106 C226 110, 198 118, 174 116 C160 112, 150 102, 145 92 Z"
            fill="#1A426B"
            stroke="#08131E"
            strokeWidth="4.5"
            strokeLinejoin="round"
          />
          <path
            d="M148 78 C182 68, 218 78, 238 98 C216 96, 188 96, 156 92 Z"
            fill="#22B2F5"
          />
          <path
            d="M218 108 L196 96 M198 112 L176 98 M178 112 L162 98"
            stroke="#08131E"
            strokeWidth="3"
            strokeLinecap="round"
          />
        </motion.g>

        {/* Torso & Back Crest */}
        <path
          d="M112 70 C106 94, 114 124, 130 134 C146 124, 154 94, 148 70 Z"
          fill="#10243A"
          stroke="#08131E"
          strokeWidth="4.5"
          strokeLinejoin="round"
        />
        <path d="M122 80 L130 116 L138 80 Z" fill="#3A7BB8" />

        {/* Top-Down Head, Horned Ear-Tufts & Golden Beak */}
        <g>
          <circle cx="130" cy="60" r="22" fill="#10243A" stroke="#08131E" strokeWidth="4.5" />
          <path
            d="M114 54 L96 76 L114 68 Z"
            fill="#3A7BB8"
            stroke="#08131E"
            strokeWidth="3.5"
            strokeLinejoin="round"
          />
          <path
            d="M146 54 L164 76 L146 68 Z"
            fill="#3A7BB8"
            stroke="#08131E"
            strokeWidth="3.5"
            strokeLinejoin="round"
          />
          <path
            d="M114 52 Q130 40 146 52 Q138 62 130 56 Q122 62 114 52 Z"
            fill="#F5F8FA"
          />
          <circle cx="121" cy="50" r="4.5" fill="#F5A623" stroke="#08131E" strokeWidth="1.8" />
          <circle cx="139" cy="50" r="4.5" fill="#F5A623" stroke="#08131E" strokeWidth="1.8" />
          <path
            d="M130 34 L136 46 L130 49 L124 46 Z"
            fill="#F5A623"
            stroke="#08131E"
            strokeWidth="2.5"
            strokeLinejoin="round"
          />
        </g>
      </svg>
    </div>
  );
}
