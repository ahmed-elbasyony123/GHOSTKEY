"use client";

import React, { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Eye, EyeOff, Flame, Lock, RotateCcw, Send, ShieldAlert, ShieldCheck } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { CipherScrambleText } from "@/components/motion/MotionPrimitives";

export function TorPacketFlightLab() {
  const { t, setOwlyMood } = useSite();
  const [message, setMessage] = useState("Meet at 21:00 — verify 30-digit Safety Code");
  const [stage, setStage] = useState<-1 | 0 | 1 | 2 | 3>(-1);
  const timersRef = useRef<ReturnType<typeof setTimeout>[]>([]);

  const clearTimers = () => {
    timersRef.current.forEach(clearTimeout);
    timersRef.current = [];
  };

  useEffect(() => () => clearTimers(), []);

  const runSimulation = () => {
    clearTimers();
    setStage(0);
    setOwlyMood("KEYGEN");
    timersRef.current.push(
      setTimeout(() => setStage(1), 900),
      setTimeout(() => setStage(2), 1950),
      setTimeout(() => {
        setStage(3);
        setOwlyMood("VERIFIED");
      }, 3000)
    );
  };

  return (
    <div className="rounded-3xl bg-surface border border-border p-6 space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-lg font-extrabold text-text">{t.demos.flightTitle}</h3>
          <p className="text-xs text-muted mt-1">{t.demos.flightSub}</p>
        </div>
        <motion.button
          type="button"
          whileTap={{ scale: 0.95 }}
          onClick={runSimulation}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold bg-accent text-white hover:bg-[var(--accent-strong)] transition-colors"
        >
          <Send className="w-3.5 h-3.5" />
          <span>{stage === 3 ? t.demos.flightReplayBtn : t.demos.flightSendBtn}</span>
        </motion.button>
      </div>

      <input
        type="text"
        value={message}
        onChange={(e) => setMessage(e.target.value)}
        placeholder={t.demos.flightInputPlaceholder}
        maxLength={80}
        className="w-full px-4 py-2.5 rounded-xl bg-bg border border-border text-sm text-text focus:outline-none focus:border-accent"
      />

      {/* Animated Tor Circuit Track (forced LTR so hop progression is always Alice -> Bob) */}
      <div
        dir="ltr"
        className="relative rounded-2xl bg-[var(--chat-bg)] border border-border p-5 overflow-hidden"
      >
        {/* Connecting Circuit Rail */}
        <div
          aria-hidden="true"
          className="absolute top-[44px] sm:top-[48px] left-[10%] right-[10%] h-[2px] bg-border/80 rounded-full overflow-hidden"
        >
          <motion.div
            animate={{
              width:
                stage < 0
                  ? "0%"
                  : stage === 0
                    ? "12%"
                    : stage === 1
                      ? "55%"
                      : stage === 2
                        ? "78%"
                        : "100%",
            }}
            transition={{ duration: 0.7, ease: "easeInOut" }}
            className="h-full bg-gradient-to-r from-[#22B2F5] via-[#F5A623] to-[#30D158]"
          />
        </div>

        <div className="grid grid-cols-5 items-center gap-2 relative z-10 text-center">
          {[
            { label: "Alice", sub: "OpenPGP", active: stage >= 0 },
            { label: "Guard", sub: "Tor Hop 1", active: stage >= 1 },
            { label: "Middle", sub: "Tor Hop 2", active: stage >= 1 },
            { label: "Blind Relay", sub: stage === 3 ? "ACK Shredded" : "RAM Only", active: stage >= 2 },
            { label: "Bob", sub: "Verified", active: stage >= 3 },
          ].map((node, idx) => (
            <div key={node.label} className="flex flex-col items-center gap-1.5">
              <motion.div
                animate={{
                  scale:
                    (stage === 0 && idx === 0) ||
                    (stage === 1 && (idx === 1 || idx === 2)) ||
                    (stage === 2 && idx === 3) ||
                    (stage === 3 && idx === 4)
                      ? [1, 1.18, 1]
                      : 1,
                  borderColor: node.active ? "#22B2F5" : "var(--border)",
                }}
                transition={{ duration: 0.5 }}
                className={`w-10 h-10 sm:w-12 sm:h-12 rounded-2xl border-2 flex items-center justify-center text-xs font-mono font-bold ${
                  node.active
                    ? "bg-accent text-white shadow-[0_0_20px_rgba(34,178,245,0.4)]"
                    : "bg-bg text-muted"
                }`}
              >
                {idx === 3 && stage === 3 ? "0x0" : `0${idx + 1}`}
              </motion.div>
              <span className="text-[11px] font-bold text-text">{node.label}</span>
              <span className="text-[10px] font-mono text-muted hidden sm:inline">{node.sub}</span>
            </div>
          ))}
        </div>

        {/* Traveling Cipher Packet */}
        {stage >= 0 && (
          <motion.div
            key={`packet-${stage}`}
            initial={{ x: "-40%", opacity: 0.4 }}
            animate={{
              x: stage === 0 ? "0%" : stage === 1 ? "42%" : stage === 2 ? "65%" : "86%",
              opacity: stage === 3 ? [1, 1, 0] : 1,
            }}
            transition={{ duration: 0.75, ease: "easeInOut" }}
            className="mt-4 mx-auto max-w-xs px-3 py-1.5 rounded-lg bg-[#08131E] text-[#22B2F5] border border-[#22B2F5]/40 font-mono text-[10px] truncate text-center"
            dir="ltr"
          >
            {stage === 0
              ? `PGP::SIGN_ENC(seq=42, "${message.slice(0, 12)}...")`
              : stage === 1
                ? "ONION_CELL[512B]::[0x9f4a...c2e1]"
                : stage === 2
                  ? "RAM_QUEUE[dropId=7b8c...]::TTL=3600s"
                  : "E2EE_RECEIPT + ACK_DELETE -> 0x00000000"}
          </motion.div>
        )}
      </div>

      {/* Step Pills */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
        {t.demos.flightSteps.map((step, idx) => {
          const done = stage >= idx;
          return (
            <div
              key={step}
              className={`px-3 py-2 rounded-xl border text-xs font-medium transition-colors ${
                done
                  ? "bg-accent-soft border-accent/40 text-text"
                  : "bg-bg/60 border-border text-muted"
              }`}
            >
              {done ? <CipherScrambleText text={step} speedMs={16} /> : step}
            </div>
          );
        })}
      </div>
    </div>
  );
}

export function OwlyNightVisionXRay() {
  const { t } = useSite();
  const [lensPct, setLensPct] = useState(55);
  const boxRef = useRef<HTMLDivElement | null>(null);
  const [hoverPos, setHoverPos] = useState<{ x: number; y: number } | null>(null);

  const onPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!boxRef.current) return;
    const rect = boxRef.current.getBoundingClientRect();
    setHoverPos({ x: e.clientX - rect.left, y: e.clientY - rect.top });
  };

  return (
    <div className="rounded-3xl bg-surface border border-border p-6 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-lg font-extrabold text-text">{t.demos.xrayTitle}</h3>
          <p className="text-xs text-muted mt-1">{t.demos.xraySub}</p>
        </div>
        <div className="flex items-center gap-2 text-xs font-bold">
          <span className="text-danger">{t.demos.xrayModeNormal}</span>
          <input
            type="range"
            min={0}
            max={100}
            value={lensPct}
            onChange={(e) => {
              setHoverPos(null);
              setLensPct(Number(e.target.value));
            }}
            aria-label="X-Ray Split Slider"
            className="w-24 accent-[#22B2F5]"
          />
          <span className="text-ok">{t.demos.xrayModeGhost}</span>
        </div>
      </div>

      <div
        ref={boxRef}
        onPointerMove={onPointerMove}
        onPointerLeave={() => setHoverPos(null)}
        className="relative rounded-2xl border border-border overflow-hidden h-56 select-none cursor-crosshair touch-none"
      >
        {/* Base Layer: Standard App (ISP Exposed) */}
        <div
          dir="ltr"
          className="absolute inset-0 bg-[#1B1216] text-rose-200 p-5 font-mono text-xs flex flex-col justify-between"
        >
          <div className="flex items-center justify-between border-b border-rose-500/30 pb-2">
            <span className="font-bold text-rose-400">ISP / DPI CAPTURE — STANDARD APP</span>
            <span className="px-2 py-0.5 rounded bg-rose-500/20 text-rose-300">EXPOSED</span>
          </div>
          <div className="space-y-1.5 leading-relaxed">
            <div>SRC_IP: 197.54.182.91 (Home ISP)</div>
            <div>DST_HOST: chat.central-server.com:443 (SNI Visible)</div>
            <div>META: User_A -&gt; User_B | PacketSize: 1,428 bytes | 22:14:03</div>
          </div>
          <div className="text-[11px] text-rose-400/90">
            * Metadata correlation &amp; social graph exposed to relay &amp; ISP.
          </div>
        </div>

        {/* Overlay Layer: GhostKey Night-Vision Lens */}
        <div
          dir="ltr"
          style={{
            clipPath: hoverPos
              ? `circle(125px at ${hoverPos.x}px ${hoverPos.y}px)`
              : `inset(0 ${100 - lensPct}% 0 0)`,
          }}
          className="absolute inset-0 bg-[#08131E] text-sky-200 p-5 font-mono text-xs flex flex-col justify-between transition-[clip-path] duration-75"
        >
          <div className="flex items-center justify-between border-b border-sky-400/30 pb-2">
            <span className="font-bold text-[#22B2F5]">OWLY NIGHT-VISION — GHOSTKEY ARTI TOR</span>
            <span className="px-2 py-0.5 rounded bg-emerald-500/20 text-emerald-300">BLINDED</span>
          </div>
          <div className="space-y-1.5 leading-relaxed">
            <div>SRC_IP: [ISOLATED VIA 3-HOP ARTI TOR CIRCUIT]</div>
            <div>DST_HOST: *.onion (Zero Clearnet DNS / Zero SNI Leak)</div>
            <div>PAYLOAD: PGP+AES256 | BUCKET: 512B PADDED | DROP: 8f3a...e09c</div>
          </div>
          <div className="text-[11px] text-[#F5A623]">
            * Zero readable plaintext, zero social graph, zero server disk storage.
          </div>
        </div>

        {/* Glowing vertical split beam when using slider mode */}
        {!hoverPos && (
          <div
            aria-hidden="true"
            style={{ left: `${lensPct}%` }}
            className="pointer-events-none absolute inset-y-0 w-[2px] -translate-x-1/2 bg-gradient-to-b from-transparent via-[#22B2F5] to-transparent shadow-[0_0_14px_2px_rgba(34,178,245,0.65)]"
          />
        )}
      </div>
    </div>
  );
}

export function PanicWipeAndShieldLabs() {
  const { t, setOwlyMood } = useSite();
  const [wiped, setWiped] = useState(false);
  const [shieldOn, setShieldOn] = useState(false);

  const triggerWipe = () => {
    setWiped(true);
    setOwlyMood("LOCKED");
  };

  const resetWipe = () => {
    setWiped(false);
    setOwlyMood("WAVING");
  };

  const toggleShield = () => {
    const next = !shieldOn;
    setShieldOn(next);
    setOwlyMood(next ? "SHY_PIN" : "WAVING");
  };

  return (
    <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
      {/* Live Panic Wipe Simulator */}
      <motion.div
        animate={wiped ? { x: [0, -8, 8, -5, 5, 0] } : { x: 0 }}
        transition={{ duration: 0.42 }}
        className="rounded-3xl bg-surface border border-border p-6 flex flex-col justify-between gap-4"
      >
        <div className="space-y-1.5">
          <div className="inline-flex items-center gap-2 text-xs font-bold text-danger">
            <Flame className="w-4 h-4" />
            <span>PANIC WIPE / DURESS PIN</span>
          </div>
          <h3 className="text-base font-extrabold text-text">{t.demos.panicTitle}</h3>
          <p className="text-xs text-muted">{t.demos.panicSub}</p>
        </div>

        <AnimatePresence mode="wait">
          {!wiped ? (
            <motion.div
              key="active-mem"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0, scale: 0.94, filter: "blur(6px)" }}
              dir="ltr"
              className="rounded-2xl bg-bg border border-border p-3.5 font-mono text-[11px] space-y-1 text-text/90"
            >
              <div>ED25519_KEY: 9F4A 82C1 D07E 410B</div>
              <div>ARTI_STATE: Circuit #42 Ready</div>
              <div>TEMP_CACHE: voice_04.ogg (RAM)</div>
            </motion.div>
          ) : (
            <motion.div
              key="wiped-mem"
              initial={{ opacity: 0, scale: 0.95 }}
              animate={{ opacity: 1, scale: 1 }}
              className="rounded-2xl bg-danger/10 border border-danger/40 p-3.5 font-mono text-[11px] text-danger font-bold"
            >
              {t.demos.panicWipedMsg}
            </motion.div>
          )}
        </AnimatePresence>

        <button
          type="button"
          onClick={wiped ? resetWipe : triggerWipe}
          className={`w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold transition-colors ${
            wiped
              ? "bg-bg border border-border text-text hover:border-accent"
              : "bg-danger text-white hover:opacity-90"
          }`}
        >
          {wiped ? <RotateCcw className="w-3.5 h-3.5" /> : <ShieldAlert className="w-3.5 h-3.5" />}
          <span>{wiped ? t.demos.panicResetBtn : t.demos.panicBtn}</span>
        </button>
      </motion.div>

      {/* Interactive Privacy Shield (SHY_PIN) */}
      <div className="rounded-3xl bg-surface border border-border p-6 flex flex-col justify-between gap-4">
        <div className="space-y-1.5">
          <div className="inline-flex items-center gap-2 text-xs font-bold text-accent">
            <Lock className="w-4 h-4" />
            <span>FLAG_SECURE &amp; SHY_PIN</span>
          </div>
          <h3 className="text-base font-extrabold text-text">{t.demos.shieldTitle}</h3>
          <p className="text-xs text-muted">{t.demos.shieldSub}</p>
        </div>

        <div className="relative rounded-2xl bg-bg border border-border p-4 overflow-hidden">
          <div
            dir="ltr"
            className={`font-mono text-xs space-y-1 transition-all duration-300 ${
              shieldOn ? "blur-md select-none opacity-40" : "opacity-100"
            }`}
          >
            <div className="text-muted">SAFETY CODE (30 DIGITS):</div>
            <div className="font-bold text-accent tracking-wider">
              48291 03948 71625 99401 38274 65012
            </div>
          </div>

          {shieldOn && (
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              className="absolute inset-0 flex items-center justify-center bg-bg/40 backdrop-blur-[2px]"
            >
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-[#08131E] text-[#F5A623] border border-[#F5A623]/40">
                <ShieldCheck className="w-3.5 h-3.5" />
                <span>OWLY SHIELD ACTIVE</span>
              </span>
            </motion.div>
          )}
        </div>

        <button
          type="button"
          onClick={toggleShield}
          className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold bg-accent text-white hover:bg-[var(--accent-strong)] transition-colors"
        >
          {shieldOn ? <Eye className="w-3.5 h-3.5" /> : <EyeOff className="w-3.5 h-3.5" />}
          <span>{shieldOn ? t.demos.shieldToggleOff : t.demos.shieldToggleOn}</span>
        </button>
      </div>
    </div>
  );
}

export function PoisonedRelayDefenseLab() {
  const { t, setOwlyMood } = useSite();
  const [selectedId, setSelectedId] = useState<string>(t.demos.relayGuardScenarios[0].id);

  const activeScenario =
    t.demos.relayGuardScenarios.find((s) => s.id === selectedId) || t.demos.relayGuardScenarios[0];

  const handleSelect = (id: string) => {
    setSelectedId(id);
    setOwlyMood(id === "keyswap" ? "LOCKED" : "VERIFIED");
  };

  return (
    <div className="rounded-3xl bg-surface border border-border p-6 space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-lg font-extrabold text-text">{t.demos.relayGuardTitle}</h3>
          <p className="text-xs text-muted mt-1">{t.demos.relayGuardSub}</p>
        </div>
        <div className="flex flex-wrap gap-1.5">
          {t.demos.relayGuardScenarios.map((scenario) => {
            const active = scenario.id === activeScenario.id;
            return (
              <button
                key={scenario.id}
                type="button"
                onClick={() => handleSelect(scenario.id)}
                className={`px-3 py-1.5 rounded-xl text-xs font-bold border transition-colors ${
                  active
                    ? "bg-accent text-white border-accent"
                    : "bg-bg border-border text-muted hover:text-text hover:border-accent/50"
                }`}
              >
                {scenario.label}
              </button>
            );
          })}
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="rounded-2xl bg-danger/10 border border-danger/30 p-4 space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold text-danger">
            <ShieldAlert className="w-4 h-4" />
            <span>{activeScenario.attackTitle}</span>
          </div>
          <div
            dir="ltr"
            className="rounded-xl bg-[#08131E] border border-danger/40 px-3 py-2.5 font-mono text-[11px] text-rose-300 break-all"
          >
            {activeScenario.attackPayload}
          </div>
        </div>

        <div className="rounded-2xl bg-ok/10 border border-ok/30 p-4 space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold text-ok">
            <ShieldCheck className="w-4 h-4" />
            <span>{activeScenario.defenseTitle}</span>
          </div>
          <p className="text-xs text-text/90 leading-relaxed">{activeScenario.defenseOutcome}</p>
        </div>
      </div>
    </div>
  );
}
