"use client";

import React, { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import {
  Bluetooth,
  Check,
  Clock,
  Copy,
  MessageSquareLock,
  Mic,
  Pause,
  Play,
  QrCode,
  Radio,
  Search,
  Send,
  Server,
  Share2,
  ShieldCheck,
  Sparkles,
  Wifi,
  WifiOff,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";

type ScreenTab = "chat" | "pair" | "mesh" | "relay";

function OwlyEyeDeliveryMark({ state }: { state: "wing" | "eye" }) {
  if (state === "wing") {
    return (
      <svg width="14" height="14" viewBox="0 0 16 16" aria-hidden="true" className="inline-block">
        <path
          d="M2.5 9.5C5 6.5 9.5 4.5 13.5 3.5C12.2 6.8 9.2 10.2 4.8 11.8L2.5 9.5Z"
          fill="currentColor"
          opacity="0.78"
        />
      </svg>
    );
  }
  return (
    <svg width="15" height="15" viewBox="0 0 18 18" aria-hidden="true" className="inline-block">
      <path
        d="M1.5 9C3.8 5.2 6.8 4 9 4C11.2 4 14.2 5.2 16.5 9C14.2 12.8 11.2 14 9 14C6.8 14 3.8 12.8 1.5 9Z"
        stroke="currentColor"
        strokeWidth="1.4"
        fill="none"
      />
      <circle cx="9" cy="9" r="3.1" fill="#F5A623" />
      <circle cx="9" cy="9" r="1.4" fill="#08131E" />
    </svg>
  );
}

export function AppShowcase() {
  const { lang } = useSite();
  const isAr = lang === "ar";

  const [screen, setScreen] = useState<ScreenTab>("chat");
  const [voicePlaying, setVoicePlaying] = useState(false);
  const [copiedPair, setCopiedPair] = useState(false);
  const [activeMeshPeer, setActiveMeshPeer] = useState<"ble" | "p2p" | "lan">("ble");
  const [ghostRelayRunning, setGhostRelayRunning] = useState(true);
  const [copiedRelayAddr, setCopiedRelayAddr] = useState(false);

  const tabs: Array<{
    id: ScreenTab;
    icon: React.ComponentType<{ className?: string }>;
    titleAr: string;
    titleEn: string;
    descAr: string;
    descEn: string;
  }> = [
    {
      id: "chat",
      icon: MessageSquareLock,
      titleAr: "تراسل مشفّر عبر Arti Tor + تحصين Anti-Replay",
      titleEn: "Arti Tor E2EE Chat + Anti-Replay",
      descAr:
        "محادثات OpenPGP (Ed25519/X25519) عبر 3 قفزات Tor مع عدادات seq ضد إعادة البث، إيصالات E2EE موقّعة، تنبيه تغيّر المفاتيح، وتبديل احتياطي للخوادم.",
      descEn:
        "OpenPGP (Ed25519/X25519) over 3-hop Arti Tor with monotonic seq anti-replay, signed E2EE receipts, key-change alerts, and split/backup relay failover.",
    },
    {
      id: "pair",
      icon: QrCode,
      titleAr: "ربط Quick Pair ورموز الأمان (30 رقم)",
      titleEn: "Zero-Knowledge Quick Pair & Safety Code",
      descAr:
        "تبادل مفاتيح عبر كود من 10 أحرف صالح لـ 5 دقائق ويحترق عند أول قراءة — مشفّر محلياً بـ PBKDF2 + AES-256-GCM مع تحقق إلزامي من رمز الأمان.",
      descEn:
        "Exchange keys with a 10-character, 5-minute burn-after-reading invite sealed locally with PBKDF2 + AES-256-GCM and mandatory 30-digit Safety Numbers.",
    },
    {
      id: "mesh",
      icon: Bluetooth,
      titleAr: "شبكة Mesh بدون إنترنت",
      titleEn: "Off-Grid Mesh (Zero Internet)",
      descAr:
        "استمر في التراسل المشفّر حتى عند انقطاع الإنترنت أو حجبه عبر BLE Mesh وWi-Fi Direct وLAN mDNS بنفس تشفير Wire v2.",
      descEn:
        "Keep communicating during blackouts or censorship via BLE Mesh (~100m), Wi-Fi Direct (~200m), and LAN mDNS with full Wire v2 E2EE.",
    },
    {
      id: "relay",
      icon: Server,
      titleAr: "Ghost Relay — خادم .onion بلا VPS",
      titleEn: "Ghost Relay — Zero-VPS Companion App",
      descAr:
        "حوّل أي هاتف أندرويد احتياطي إلى خادم Tor v3 أعمى في الذاكرة فقط مع قياس صفري للمحتوى، أو انشر خادمك بـ Docker Compose وامسح QR.",
      descEn:
        "Turn any spare Android phone into a RAM-only Tor v3 blind relay with zero-inspection telemetry — or deploy with Docker Compose and scan the startup QR.",
    },
  ];

  const handleCopyDemoCode = () => {
    setCopiedPair(true);
    setTimeout(() => setCopiedPair(false), 1500);
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-center">
      {/* Feature Selector Cards */}
      <div className="lg:col-span-6 space-y-3.5">
        {tabs.map((item) => {
          const Icon = item.icon;
          const active = screen === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setScreen(item.id)}
              className={`w-full text-start rounded-2xl p-5 border transition-all duration-200 ${
                active
                  ? "bg-surface border-accent shadow-[0_10px_30px_rgba(34,178,245,0.14)]"
                  : "bg-surface/55 border-border hover:border-accent/50"
              }`}
            >
              <div className="flex items-start gap-3.5">
                <div
                  className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 transition-colors ${
                    active ? "bg-accent text-white" : "bg-accent-soft text-accent"
                  }`}
                >
                  <Icon className="w-5 h-5" />
                </div>
                <div className="space-y-1">
                  <div className="flex items-center gap-2">
                    <h3 className="text-sm sm:text-base font-extrabold text-text">
                      {isAr ? item.titleAr : item.titleEn}
                    </h3>
                    {active && (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-bold bg-accent-soft text-accent">
                        <Sparkles className="w-2.5 h-2.5" />
                        {isAr ? "تفاعلي" : "LIVE"}
                      </span>
                    )}
                  </div>
                  <p className="text-xs sm:text-sm text-muted leading-relaxed">
                    {isAr ? item.descAr : item.descEn}
                  </p>
                </div>
              </div>
            </button>
          );
        })}
      </div>

      {/* High-Fidelity Interactive Android Device Preview */}
      <div className="lg:col-span-6 flex justify-center">
        <div className="relative w-full max-w-[340px] rounded-[2.6rem] p-2.5 bg-gradient-to-b from-[#26384E] via-[#131F2E] to-[#0B131E] shadow-[0_28px_70px_rgba(0,0,0,0.5)] border border-white/10">
          {/* Speaker / Camera Cutout */}
          <div className="absolute top-4 left-1/2 -translate-x-1/2 z-20 w-20 h-4 rounded-full bg-[#070D14] flex items-center justify-end px-2">
            <span className="w-2 h-2 rounded-full bg-[#1C2D42] ring-1 ring-sky-400/30" />
          </div>

          {/* Phone Screen */}
          <div className="relative rounded-[2.1rem] overflow-hidden bg-[var(--chat-bg)] border border-border min-h-[530px] flex flex-col">
            {/* Android Status Bar */}
            <div
              dir="ltr"
              className="px-5 pt-3 pb-1.5 flex items-center justify-between text-[10px] font-mono text-muted bg-surface/90"
            >
              <span>21:00</span>
              <span
                className={`inline-flex items-center gap-1.5 font-bold ${
                  screen === "mesh"
                    ? "text-[#F5A623]"
                    : screen === "relay" && !ghostRelayRunning
                      ? "text-danger"
                      : "text-ok"
                }`}
              >
                <span
                  className={`w-1.5 h-1.5 rounded-full animate-pulse ${
                    screen === "mesh"
                      ? "bg-[#F5A623]"
                      : screen === "relay" && !ghostRelayRunning
                        ? "bg-danger"
                        : "bg-ok"
                  }`}
                />
                {screen === "mesh"
                  ? "OFF-GRID MESH"
                  : screen === "relay"
                    ? ghostRelayRunning
                      ? "GHOST RELAY LIVE"
                      : "RELAY STOPPED"
                    : "ARTI TOR"}
              </span>
            </div>

            <AnimatePresence mode="wait">
              {screen === "chat" && (
                <motion.div
                  key="screen-chat"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col"
                >
                  {/* Chat Top Bar */}
                  <div className="px-4 py-2.5 bg-surface border-b border-border flex items-center justify-between">
                    <div className="flex items-center gap-2.5">
                      <div className="relative w-8 h-8 rounded-full bg-gradient-to-br from-[#22B2F5] to-[#175896] text-white font-bold text-xs flex items-center justify-center">
                        N
                        <span className="absolute -bottom-0.5 -end-0.5 w-2.5 h-2.5 rounded-full bg-ok ring-2 ring-surface" />
                      </div>
                      <div className="leading-tight">
                        <div className="text-xs font-extrabold text-text flex items-center gap-1">
                          <span>Nadia</span>
                          <ShieldCheck className="w-3.5 h-3.5 text-ok" />
                        </div>
                        <div className="text-[10px] font-mono text-muted">
                          Ed25519 · .onion v3
                        </div>
                      </div>
                    </div>
                    <div className="w-7 h-7 rounded-full bg-bg border border-border flex items-center justify-center text-muted">
                      <Search className="w-3.5 h-3.5" />
                    </div>
                  </div>

                  {/* Chat Messages */}
                  <div className="flex-1 p-3.5 space-y-3 bg-cipher-grid">
                    {/* E2EE Banner Pill */}
                    <div className="mx-auto w-fit px-2.5 py-1 rounded-full bg-surface/90 border border-border text-[10px] font-mono text-muted flex items-center gap-1.5">
                      <ShieldCheck className="w-3 h-3 text-ok" />
                      <span>
                        {isAr ? "OpenPGP · seq#42 · إيصال E2EE" : "OpenPGP · seq#42 · E2EE Receipt"}
                      </span>
                    </div>

                    {/* Incoming message */}
                    <div className="max-w-[85%] rounded-2xl rounded-ts-sm bg-surface border border-border px-3.5 py-2.5 text-xs text-text shadow-sm space-y-1">
                      <p className="leading-relaxed">
                        {isAr
                          ? "تم التحقق من رمز الأمان (30 رقم). الرسالة وصلت عبر Arti بدون أي IP ظاهر."
                          : "30-digit Safety Code verified. Received over Arti Tor with zero IP exposure."}
                      </p>
                      <div className="text-[10px] font-mono text-muted text-end">20:58</div>
                    </div>

                    {/* Outgoing encrypted message with TTL */}
                    <div className="ms-auto max-w-[85%] rounded-2xl rounded-te-sm bg-accent text-white px-3.5 py-2.5 text-xs shadow-md space-y-1.5">
                      <p className="leading-relaxed">
                        {isAr
                          ? "تمام، الخادم الأعمى مسح الحزمة من الـ RAM فور وصول الـ ACK."
                          : "Confirmed—blind relay shredded the ciphertext from RAM on ACK."}
                      </p>
                      <div className="flex items-center justify-between gap-2 text-[10px] text-white/85 font-mono">
                        <span className="inline-flex items-center gap-1 opacity-90">
                          <Clock className="w-2.5 h-2.5" /> TTL 5m
                        </span>
                        <span className="inline-flex items-center gap-1">
                          20:59 <OwlyEyeDeliveryMark state="eye" />
                        </span>
                      </div>
                    </div>

                    {/* Outgoing Opus Voice Note */}
                    <div className="ms-auto max-w-[85%] rounded-2xl rounded-te-sm bg-accent text-white px-3.5 py-2.5 text-xs shadow-md space-y-1.5">
                      <div className="flex items-center gap-2.5">
                        <button
                          type="button"
                          onClick={() => setVoicePlaying((v) => !v)}
                          aria-label={voicePlaying ? "Pause voice note" : "Play voice note"}
                          className="w-8 h-8 rounded-full bg-white text-accent flex items-center justify-center shrink-0 shadow-sm"
                        >
                          {voicePlaying ? (
                            <Pause className="w-3.5 h-3.5" />
                          ) : (
                            <Play className="w-3.5 h-3.5 ms-0.5" />
                          )}
                        </button>
                        <div className="flex-1 flex items-center gap-[3px] h-6">
                          {[35, 70, 50, 95, 65, 40, 85, 100, 55, 75, 45, 60, 80, 35].map((h, i) => (
                            <motion.span
                              key={i}
                              animate={
                                voicePlaying
                                  ? { height: [`${h * 0.45}%`, `${h}%`, `${h * 0.5}%`] }
                                  : { height: `${h * 0.7}%` }
                              }
                              transition={{
                                duration: 0.55,
                                repeat: voicePlaying ? Infinity : 0,
                                delay: i * 0.05,
                              }}
                              className="flex-1 rounded-full bg-white/85"
                            />
                          ))}
                        </div>
                        <span className="font-mono text-[10px] text-white/90">0:14</span>
                      </div>
                      <div className="flex items-center justify-between text-[10px] text-white/80 font-mono">
                        <span>OPUS 32kbps · RAM</span>
                        <span className="inline-flex items-center gap-1">
                          21:00 <OwlyEyeDeliveryMark state="wing" />
                        </span>
                      </div>
                    </div>

                    {/* Reaction pill */}
                    <div className="flex justify-end -mt-1.5 pe-2">
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] bg-surface border border-border shadow-sm">
                        <span>🦉</span>
                        <span className="font-mono text-accent font-bold">1</span>
                      </span>
                    </div>
                  </div>

                  {/* Composer Bar */}
                  <div className="p-3 bg-surface border-t border-border flex items-center gap-2">
                    <div className="flex-1 px-3 py-2 rounded-full bg-bg border border-border text-[11px] text-muted">
                      {isAr ? "رسالة مشفرة عبر Tor..." : "Encrypted via Arti Tor..."}
                    </div>
                    <div className="w-8 h-8 rounded-full bg-accent text-white flex items-center justify-center shrink-0">
                      <Mic className="w-3.5 h-3.5" />
                    </div>
                  </div>
                </motion.div>
              )}

              {screen === "pair" && (
                <motion.div
                  key="screen-pair"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col justify-between p-4 bg-bg space-y-3"
                >
                  <div className="flex items-center justify-between">
                    <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[10px] font-bold bg-accent-soft text-accent">
                      <QrCode className="w-3 h-3" />
                      <span>QUICK PAIR</span>
                    </span>
                    <span dir="ltr" className="inline-flex items-center gap-1 text-[10px] font-mono font-bold text-[#F5A623]">
                      <Clock className="w-3 h-3" />
                      04:52
                    </span>
                  </div>

                  {/* Sealed Invite Card */}
                  <div className="rounded-2xl bg-surface border border-border p-4 text-center space-y-3">
                    <div className="text-[11px] font-bold text-muted">
                      {isAr ? "كود دعوة لمرة واحدة (يحترق بعد القراءة)" : "One-Time Burn-After-Reading Code"}
                    </div>
                    <div
                      dir="ltr"
                      className="text-2xl font-mono font-extrabold tracking-widest text-accent"
                    >
                      7K9MP-X4Q2Z
                    </div>
                    <div
                      dir="ltr"
                      className="rounded-xl bg-[#08131E] border border-[#253444] px-2.5 py-2 font-mono text-[10px] text-sky-300 truncate"
                    >
                      owly.software/<span className="text-[#F5A623]">#pair=7K9MP-X4Q2Z</span>
                    </div>
                    <button
                      type="button"
                      onClick={handleCopyDemoCode}
                      className="w-full inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl text-xs font-bold bg-accent text-white hover:bg-[var(--accent-strong)] transition-colors"
                    >
                      {copiedPair ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                      <span>
                        {copiedPair
                          ? isAr
                            ? "تم نسخ الرابط الآمن!"
                            : "Copied Zero-Knowledge Link!"
                          : isAr
                            ? "نسخ رابط الدعوة"
                            : "Copy Invite Link"}
                      </span>
                    </button>
                  </div>

                  {/* Crypto Breakdown */}
                  <div dir="ltr" className="rounded-2xl bg-surface/80 border border-border p-3 font-mono text-[10px] space-y-1.5 text-muted">
                    <div className="flex justify-between">
                      <span>KDF:</span>
                      <span className="text-text font-bold">PBKDF2 (100k) + AES-256-GCM</span>
                    </div>
                    <div className="flex justify-between">
                      <span>SERVER SEES:</span>
                      <span className="text-ok font-bold">SHA-256(slotId) ONLY</span>
                    </div>
                    <div className="flex justify-between">
                      <span>SAFETY CODE:</span>
                      <span className="text-accent font-bold">30 DIGITS VERIFIED</span>
                    </div>
                    <div className="flex justify-between">
                      <span>FAILOVER:</span>
                      <span className="text-ok font-bold">PRIMARY + BACKUP</span>
                    </div>
                  </div>
                </motion.div>
              )}

              {screen === "relay" && (
                <motion.div
                  key="screen-relay"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col justify-between p-4 bg-[#08131E] text-white space-y-3"
                >
                  <div className="flex items-center justify-between">
                    <div className="leading-tight">
                      <div className="text-xs font-extrabold text-white">Ghost Relay</div>
                      <div dir="ltr" className="text-[9px] font-mono text-[#22B2F5]">
                        TOR V3 BLIND RELAY · 127.0.0.1
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => setGhostRelayRunning((v) => !v)}
                      className={`px-2.5 py-1 rounded-full text-[10px] font-bold transition-colors ${
                        ghostRelayRunning
                          ? "bg-ok/20 text-ok border border-ok/40"
                          : "bg-danger/20 text-danger border border-danger/40"
                      }`}
                    >
                      {ghostRelayRunning ? (isAr ? "إيقاف" : "STOP") : isAr ? "تشغيل" : "START"}
                    </button>
                  </div>

                  {/* Private .onion QR & Address */}
                  <div className="rounded-2xl bg-[#0F1E30] border border-[#22B2F5]/30 p-3.5 text-center space-y-2.5">
                    <div className="mx-auto w-20 h-20 rounded-xl bg-white p-1.5 flex items-center justify-center">
                      <QrCode className="w-16 h-16 text-[#08131E]" />
                    </div>
                    <div
                      dir="ltr"
                      className="rounded-lg bg-[#08131E] border border-[#253444] px-2 py-1.5 font-mono text-[9px] text-sky-300 truncate"
                    >
                      {ghostRelayRunning
                        ? "http://vww6ybal4bd7sz...copnpyyd.onion"
                        : isAr
                          ? "تم إيقاف الخدمة ومسح RAM"
                          : "Service Stopped · RAM Wiped"}
                    </div>
                    <div dir="ltr" className="grid grid-cols-3 gap-1.5 text-[10px] font-bold">
                      <button
                        type="button"
                        onClick={() => {
                          setCopiedRelayAddr(true);
                          setTimeout(() => setCopiedRelayAddr(false), 1400);
                        }}
                        className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-[#16293E] text-sky-200 hover:bg-[#1D3550]"
                      >
                        {copiedRelayAddr ? <Check className="w-3 h-3 text-ok" /> : <Copy className="w-3 h-3" />}
                        <span>{copiedRelayAddr ? "OK" : "Copy"}</span>
                      </button>
                      <span className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-accent text-white">
                        <Send className="w-3 h-3" />
                        <span>Send</span>
                      </span>
                      <span className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-[#16293E] text-sky-200">
                        <Share2 className="w-3 h-3" />
                        <span>Share</span>
                      </span>
                    </div>
                  </div>

                  {/* Zero-Inspection Aggregate Telemetry */}
                  <div dir="ltr" className="grid grid-cols-2 gap-2 font-mono text-[9px]">
                    <div className="rounded-xl bg-[#0D1B2A] border border-white/10 p-2">
                      <div className="text-sky-200/60">TOR STATE</div>
                      <div className="text-ok font-bold mt-0.5">
                        {ghostRelayRunning ? "Onion Published" : "Stopped (0x0)"}
                      </div>
                    </div>
                    <div className="rounded-xl bg-[#0D1B2A] border border-white/10 p-2">
                      <div className="text-sky-200/60">RAM QUEUE</div>
                      <div className="text-[#F5A623] font-bold mt-0.5">
                        {ghostRelayRunning ? "12 msgs · 1.4/64 MB" : "0 msgs · 0/64 MB"}
                      </div>
                    </div>
                  </div>
                </motion.div>
              )}

              {screen === "mesh" && (
                <motion.div
                  key="screen-mesh"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col justify-between p-4 bg-[#08131E] text-white space-y-3"
                >
                  {/* Mini Off-Grid Radar */}
                  <div className="relative mx-auto w-40 h-40 rounded-full bg-[#0D1D2E] border border-[#22B2F5]/35 flex items-center justify-center overflow-hidden">
                    {[1, 2].map((ring) => (
                      <motion.div
                        key={ring}
                        animate={{ scale: [0.35, 1.15], opacity: [0.65, 0] }}
                        transition={{ duration: 2.6, repeat: Infinity, delay: ring * 1.1 }}
                        className="absolute inset-3 rounded-full border border-[#22B2F5]/60"
                      />
                    ))}
                    <div className="relative z-10 w-11 h-11 rounded-xl bg-[#10243A] border border-[#F5A623]/60 flex flex-col items-center justify-center text-[#F5A623]">
                      <WifiOff className="w-4 h-4" />
                      <span className="text-[8px] font-mono">NO NET</span>
                    </div>
                  </div>

                  {/* Interactive Mesh Transport Selector */}
                  <div className="space-y-2">
                    <div className="text-[11px] font-bold text-sky-200/80 text-center">
                      {isAr ? "الأقران المكتشفون محلياً (Wire v2 E2EE)" : "Nearby Discovered Peers (Wire v2 E2EE)"}
                    </div>

                    {[
                      {
                        id: "ble" as const,
                        icon: Bluetooth,
                        title: "BLE Mesh · ~100m",
                        peer: isAr ? "طارق · قفزتان مشفّرتان" : "Tarek · 2 Encrypted Hops",
                        color: "text-[#22B2F5]",
                      },
                      {
                        id: "p2p" as const,
                        icon: Radio,
                        title: "Wi-Fi Direct · ~200m",
                        peer: isAr ? "سارة · اتصال مباشر P2P" : "Sara · Direct P2P Link",
                        color: "text-[#30D158]",
                      },
                      {
                        id: "lan" as const,
                        icon: Wifi,
                        title: "LAN mDNS · Local",
                        peer: isAr ? "عمر · نفس الشبكة المحلية" : "Omar · Local Subnet",
                        color: "text-[#F5A623]",
                      },
                    ].map((node) => {
                      const Icon = node.icon;
                      const selected = activeMeshPeer === node.id;
                      return (
                        <button
                          key={node.id}
                          type="button"
                          onClick={() => setActiveMeshPeer(node.id)}
                          className={`w-full rounded-xl p-2.5 border text-start flex items-center gap-2.5 transition-colors ${
                            selected
                              ? "bg-[#12263C] border-[#22B2F5]/70"
                              : "bg-[#0D1B2A] border-white/10 hover:border-white/25"
                          }`}
                        >
                          <div className={`w-8 h-8 rounded-lg bg-white/5 flex items-center justify-center shrink-0 ${node.color}`}>
                            <Icon className="w-4 h-4" />
                          </div>
                          <div className="min-w-0 flex-1">
                            <div dir="ltr" className="text-[11px] font-mono font-bold text-white">
                              {node.title}
                            </div>
                            <div className="text-[10px] text-sky-200/75 truncate">{node.peer}</div>
                          </div>
                          {selected && <span className="w-2 h-2 rounded-full bg-ok shrink-0" />}
                        </button>
                      );
                    })}
                  </div>
                </motion.div>
              )}

              {screen === "relay" && (
                <motion.div
                  key="screen-relay"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col justify-between p-4 bg-[#08131E] text-white space-y-3"
                >
                  <div className="flex items-center justify-between">
                    <div className="leading-tight">
                      <div className="text-xs font-extrabold text-white">Ghost Relay</div>
                      <div dir="ltr" className="text-[9px] font-mono text-[#22B2F5]">
                        TOR V3 BLIND RELAY · 127.0.0.1
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => setGhostRelayRunning((v) => !v)}
                      className={`px-2.5 py-1 rounded-full text-[10px] font-bold transition-colors ${
                        ghostRelayRunning
                          ? "bg-ok/20 text-ok border border-ok/40"
                          : "bg-danger/20 text-danger border border-danger/40"
                      }`}
                    >
                      {ghostRelayRunning ? (isAr ? "إيقاف" : "STOP") : isAr ? "تشغيل" : "START"}
                    </button>
                  </div>

                  {/* Private .onion QR & Address */}
                  <div className="rounded-2xl bg-[#0F1E30] border border-[#22B2F5]/30 p-3.5 text-center space-y-2.5">
                    <div className="mx-auto w-20 h-20 rounded-xl bg-white p-1.5 flex items-center justify-center">
                      <QrCode className="w-16 h-16 text-[#08131E]" />
                    </div>
                    <div
                      dir="ltr"
                      className="rounded-lg bg-[#08131E] border border-[#253444] px-2 py-1.5 font-mono text-[9px] text-sky-300 truncate"
                    >
                      {ghostRelayRunning
                        ? "http://vww6ybal4bd7sz...copnpyyd.onion"
                        : isAr
                          ? "تم إيقاف الخدمة ومسح RAM"
                          : "Service Stopped · RAM Wiped"}
                    </div>
                    <div dir="ltr" className="grid grid-cols-3 gap-1.5 text-[10px] font-bold">
                      <button
                        type="button"
                        onClick={() => {
                          setCopiedRelayAddr(true);
                          setTimeout(() => setCopiedRelayAddr(false), 1400);
                        }}
                        className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-[#16293E] text-sky-200 hover:bg-[#1D3550]"
                      >
                        {copiedRelayAddr ? <Check className="w-3 h-3 text-ok" /> : <Copy className="w-3 h-3" />}
                        <span>{copiedRelayAddr ? "OK" : "Copy"}</span>
                      </button>
                      <span className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-accent text-white">
                        <Send className="w-3 h-3" />
                        <span>Send</span>
                      </span>
                      <span className="inline-flex items-center justify-center gap-1 py-1.5 rounded-lg bg-[#16293E] text-sky-200">
                        <Share2 className="w-3 h-3" />
                        <span>Share</span>
                      </span>
                    </div>
                  </div>

                  {/* Zero-Inspection Aggregate Telemetry */}
                  <div dir="ltr" className="grid grid-cols-2 gap-2 font-mono text-[9px]">
                    <div className="rounded-xl bg-[#0D1B2A] border border-white/10 p-2">
                      <div className="text-sky-200/60">TOR STATE</div>
                      <div className="text-ok font-bold mt-0.5">
                        {ghostRelayRunning ? "Onion Published" : "Stopped (0x0)"}
                      </div>
                    </div>
                    <div className="rounded-xl bg-[#0D1B2A] border border-white/10 p-2">
                      <div className="text-sky-200/60">RAM QUEUE</div>
                      <div className="text-[#F5A623] font-bold mt-0.5">
                        {ghostRelayRunning ? "12 msgs · 1.4/64 MB" : "0 msgs · 0/64 MB"}
                      </div>
                    </div>
                  </div>
                </motion.div>
              )}
            </AnimatePresence>
          </div>
        </div>
      </div>
    </div>
  );
}
