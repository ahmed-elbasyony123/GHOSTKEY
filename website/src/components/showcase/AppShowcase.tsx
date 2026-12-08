"use client";

import React, { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import {
  Delete,
  FileText,
  Lock,
  MessageSquareLock,
  Mic,
  Pause,
  Play,
  Search,
  ShieldCheck,
  Sparkles,
  ZoomIn,
  ZoomOut,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";

type ScreenTab = "chat" | "pdf" | "pin";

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
  const [pdfZoom, setPdfZoom] = useState(100);
  const [pin, setPin] = useState("");
  const [pinStatus, setPinStatus] = useState<"idle" | "error" | "ok">("idle");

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
      titleAr: "محادثة مشفّرة وعلامات Owly",
      titleEn: "Encrypted Chat & Owly Marks",
      descAr:
        "علامات تسليم مخصّصة ببصمة Owly، صوتيات Opus تُشغّل من الذاكرة فقط، وردود فعل فورية مع بحث داخل المحادثة.",
      descEn:
        "Custom Owly vector delivery marks (feather, swept wing, guardian eye), RAM-only Opus voice notes, reactions, and in-chat search.",
    },
    {
      id: "pdf",
      icon: FileText,
      titleAr: "عارض PDF ومستندات بلا تسريب",
      titleEn: "Zero-Leak In-App PDF Viewer",
      descAr:
        "افتح ملفات PDF والنصوص والمفاتيح مباشرة داخل صندوق التطبيق بدون تصديرها لأي تطبيق خارجي، مع تمزيق صفري عند الإغلاق.",
      descEn:
        "Inspect PDFs, JSON, Markdown, and PGP keys natively inside the sandboxed app without leaking files to external viewers—zero-shredded on close.",
    },
    {
      id: "pin",
      icon: Lock,
      titleAr: "قفل عتادي و Duress PIN",
      titleEn: "Hardware Lock & Duress PIN",
      descAr:
        "جرّب إدخال الرمز (1337 للفتح، أو أي رمز خاطئ لرؤية الاهتزاز الأحمر وردّة فعل Owly الحقيقية).",
      descEn:
        "Try typing a PIN right here (1337 to unlock, or any other 4 digits to see the red error shake & live Owly reaction).",
    },
  ];

  const handleDigit = (d: string) => {
    if (pin.length >= 4) return;
    const next = pin + d;
    setPin(next);
    setPinStatus("idle");
    if (next.length === 4) {
      if (next === "1337") {
        setPinStatus("ok");
      } else {
        setPinStatus("error");
        setTimeout(() => {
          setPin("");
          setPinStatus("idle");
        }, 720);
      }
    }
  };

  const handleBackspace = () => {
    if (pinStatus === "ok") {
      setPin("");
      setPinStatus("idle");
      return;
    }
    setPin((p) => p.slice(0, -1));
    setPinStatus("idle");
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-center">
      {/* Left / Start: Feature Selector Cards */}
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

      {/* Right / End: High-Fidelity Interactive Android Device Preview */}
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
              <span className="inline-flex items-center gap-1.5 text-ok font-bold">
                <span className="w-1.5 h-1.5 rounded-full bg-ok animate-pulse" />
                TOR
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
                          Ed25519 · Verified
                        </div>
                      </div>
                    </div>
                    <div className="w-7 h-7 rounded-full bg-bg border border-border flex items-center justify-center text-muted">
                      <Search className="w-3.5 h-3.5" />
                    </div>
                  </div>

                  {/* Chat Messages */}
                  <div className="flex-1 p-3.5 space-y-3 bg-cipher-grid">
                    {/* Incoming message */}
                    <div className="max-w-[85%] rounded-2xl rounded-ts-sm bg-surface border border-border px-3.5 py-2.5 text-xs text-text shadow-sm space-y-1">
                      <p className="leading-relaxed">
                        {isAr
                          ? "تم التحقق من رمز الأمان (30 رقم). ابعتلي تقرير الفحص هنا."
                          : "30-digit Safety Code verified. Send the audit report here."}
                      </p>
                      <div className="text-[10px] font-mono text-muted text-end">20:58</div>
                    </div>

                    {/* Outgoing PDF attachment */}
                    <div className="ms-auto max-w-[88%] rounded-2xl rounded-te-sm bg-accent text-white px-3.5 py-2.5 text-xs shadow-md space-y-2">
                      <button
                        type="button"
                        onClick={() => setScreen("pdf")}
                        className="w-full rounded-xl bg-black/20 hover:bg-black/30 transition-colors p-2.5 flex items-center gap-2.5 text-start"
                      >
                        <div className="w-8 h-8 rounded-lg bg-white/15 flex items-center justify-center shrink-0">
                          <FileText className="w-4 h-4 text-[#F5A623]" />
                        </div>
                        <div className="min-w-0 flex-1">
                          <div dir="ltr" className="font-mono font-bold text-[11px] truncate">
                            security_audit_v3.pdf
                          </div>
                          <div className="text-[10px] text-white/80">
                            {isAr ? "420 KB · اضغط للمعاينة الآمنة" : "420 KB · Tap for Zero-Leak View"}
                          </div>
                        </div>
                      </button>
                      <div className="flex items-center justify-end gap-1 text-[10px] text-white/85 font-mono">
                        <span>20:59</span>
                        <OwlyEyeDeliveryMark state="eye" />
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

              {screen === "pdf" && (
                <motion.div
                  key="screen-pdf"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col bg-[#08101A]"
                >
                  {/* Sandboxed PDF Header */}
                  <div className="px-3.5 py-2.5 bg-[#101C2B] border-b border-white/10 flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <div dir="ltr" className="text-[11px] font-mono font-bold text-white truncate">
                        security_audit_v3.pdf
                      </div>
                      <div className="text-[10px] text-ok font-mono flex items-center gap-1">
                        <Lock className="w-2.5 h-2.5" />
                        <span>{isAr ? "عرض معزول · بلا تصدير" : "SANDBOXED · ZERO LEAK"}</span>
                      </div>
                    </div>
                    <span className="px-2 py-0.5 rounded-full bg-white/10 text-white font-mono text-[10px]">
                      1 / 4
                    </span>
                  </div>

                  {/* PDF Page Canvas */}
                  <div className="flex-1 p-4 flex items-center justify-center overflow-hidden">
                    <motion.div
                      animate={{ scale: pdfZoom / 100 }}
                      transition={{ type: "spring", stiffness: 280, damping: 24 }}
                      className="w-full rounded-xl bg-white text-[#101B29] p-4 shadow-2xl space-y-2.5"
                    >
                      <div className="flex items-center justify-between border-b border-slate-200 pb-2">
                        <span className="font-mono font-extrabold text-[11px] text-[#0F4C81]">
                          GHOSTKEY AUDIT
                        </span>
                        <span className="text-[9px] font-mono px-1.5 py-0.5 rounded bg-emerald-100 text-emerald-700 font-bold">
                          VERIFIED
                        </span>
                      </div>
                      <div className="space-y-1.5">
                        <div className="h-2 rounded bg-slate-800/80 w-4/5" />
                        <div className="h-1.5 rounded bg-slate-300 w-full" />
                        <div className="h-1.5 rounded bg-slate-300 w-11/12" />
                        <div className="h-1.5 rounded bg-slate-300 w-3/4" />
                      </div>
                      <div className="rounded-lg bg-slate-100 p-2 font-mono text-[9px] text-slate-700 space-y-0.5">
                        <div>CIPHER: Ed25519 + X25519</div>
                        <div>TRANSPORT: Arti Rust Tor v3</div>
                        <div>DISK_LEAK: 0 bytes (RAM shred)</div>
                      </div>
                      <div className="space-y-1.5 pt-1">
                        <div className="h-1.5 rounded bg-slate-200 w-full" />
                        <div className="h-1.5 rounded bg-slate-200 w-5/6" />
                      </div>
                    </motion.div>
                  </div>

                  {/* Zoom & Shred Footer */}
                  <div className="px-4 py-3 bg-[#101C2B] border-t border-white/10 flex items-center justify-between">
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => setPdfZoom((z) => Math.max(85, z - 15))}
                        aria-label="Zoom out"
                        className="p-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-white"
                      >
                        <ZoomOut className="w-3.5 h-3.5" />
                      </button>
                      <span className="font-mono text-[11px] text-sky-300 w-10 text-center">
                        {pdfZoom}%
                      </span>
                      <button
                        type="button"
                        onClick={() => setPdfZoom((z) => Math.min(130, z + 15))}
                        aria-label="Zoom in"
                        className="p-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-white"
                      >
                        <ZoomIn className="w-3.5 h-3.5" />
                      </button>
                    </div>
                    <span className="text-[10px] font-mono text-[#F5A623]">
                      0x00 Shred on Close
                    </span>
                  </div>
                </motion.div>
              )}

              {screen === "pin" && (
                <motion.div
                  key="screen-pin"
                  initial={{ opacity: 0, x: 14 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -14 }}
                  transition={{ duration: 0.22 }}
                  className="flex-1 flex flex-col items-center justify-between p-5 bg-bg"
                >
                  <div className="flex flex-col items-center gap-1.5 pt-1">
                    <OwlyGuardian
                      mood={
                        pinStatus === "ok"
                          ? "VERIFIED"
                          : pinStatus === "error"
                            ? "LOCKED"
                            : pin.length > 0
                              ? "SHY_PIN"
                              : "WAVING"
                      }
                      size={104}
                      interactive={false}
                    />
                    <div className="text-xs font-extrabold text-text">
                      {pinStatus === "ok"
                        ? isAr
                          ? "تم الفتح بنجاح!"
                          : "Vault Unlocked!"
                        : pinStatus === "error"
                          ? isAr
                            ? "رمز خاطئ — حاول 1337"
                            : "Wrong PIN — try 1337"
                          : isAr
                            ? "أدخل رمز القفل (جرّب 1337)"
                            : "Enter Vault PIN (try 1337)"}
                    </div>
                  </div>

                  {/* Animated 4-Box PIN Display */}
                  <motion.div
                    dir="ltr"
                    animate={
                      pinStatus === "error" ? { x: [0, -10, 10, -7, 7, -3, 3, 0] } : { x: 0 }
                    }
                    transition={{ duration: 0.45 }}
                    className="flex items-center gap-3 my-2"
                  >
                    {[0, 1, 2, 3].map((idx) => {
                      const filled = idx < pin.length;
                      return (
                        <motion.div
                          key={idx}
                          animate={
                            filled
                              ? { scale: [1, 1.18, 1], y: [0, -5, 0] }
                              : { scale: 1, y: 0 }
                          }
                          transition={{ type: "spring", stiffness: 450, damping: 18 }}
                          className={`w-11 h-12 rounded-xl border-2 flex items-center justify-center transition-colors ${
                            pinStatus === "error"
                              ? "border-danger bg-danger/15"
                              : pinStatus === "ok"
                                ? "border-ok bg-ok/15"
                                : filled
                                  ? "border-accent bg-accent-soft"
                                  : "border-border bg-surface"
                          }`}
                        >
                          {filled && (
                            <span
                              className={`w-2.5 h-2.5 rounded-full ${
                                pinStatus === "error"
                                  ? "bg-danger"
                                  : pinStatus === "ok"
                                    ? "bg-ok"
                                    : "bg-accent"
                              }`}
                            />
                          )}
                        </motion.div>
                      );
                    })}
                  </motion.div>

                  {/* Compact In-App Keypad */}
                  <div dir="ltr" className="grid grid-cols-3 gap-2 w-full max-w-[230px]">
                    {["1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "del"].map(
                      (key, idx) => {
                        if (key === "") return <div key={idx} />;
                        if (key === "del") {
                          return (
                            <motion.button
                              key="del"
                              type="button"
                              whileTap={{ scale: 0.9 }}
                              onClick={handleBackspace}
                              aria-label="Backspace"
                              className="h-10 rounded-xl bg-surface border border-border text-muted hover:text-text flex items-center justify-center"
                            >
                              <Delete className="w-4 h-4" />
                            </motion.button>
                          );
                        }
                        return (
                          <motion.button
                            key={key}
                            type="button"
                            whileTap={{ scale: 0.9 }}
                            onClick={() => handleDigit(key)}
                            className="h-10 rounded-xl bg-surface border border-border hover:border-accent font-mono font-bold text-sm text-text transition-colors"
                          >
                            {key}
                          </motion.button>
                        );
                      }
                    )}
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
