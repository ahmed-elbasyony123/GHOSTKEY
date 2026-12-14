"use client";

import React from "react";
import { Check, Minus, ShieldCheck, X } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";

type CellState = "yes" | "partial" | "no";

interface CompareRow {
  labelAr: string;
  labelEn: string;
  ghostkey: { state: CellState; noteAr?: string; noteEn?: string };
  signal: { state: CellState; noteAr?: string; noteEn?: string };
  telegram: { state: CellState; noteAr?: string; noteEn?: string };
  whatsapp: { state: CellState; noteAr?: string; noteEn?: string };
}

const ROWS: CompareRow[] = [
  {
    labelAr: "بدون رقم هاتف أو بريد إلكتروني",
    labelEn: "No Phone Number or Email",
    ghostkey: { state: "yes" },
    signal: { state: "no", noteAr: "يتطلب رقماً", noteEn: "Phone req." },
    telegram: { state: "no", noteAr: "يتطلب رقماً", noteEn: "Phone req." },
    whatsapp: { state: "no", noteAr: "يتطلب رقماً", noteEn: "Phone req." },
  },
  {
    labelAr: "محرك Tor مدمج لإخفاء الـ IP",
    labelEn: "Embedded Tor Engine (IP Hiding)",
    ghostkey: { state: "yes", noteAr: "Arti Rust", noteEn: "Arti Rust" },
    signal: { state: "no" },
    telegram: { state: "no" },
    whatsapp: { state: "no" },
  },
  {
    labelAr: "تخزين صفري على قرص الخادم (RAM Only)",
    labelEn: "Zero Server Disk Storage (RAM Only)",
    ghostkey: { state: "yes" },
    signal: { state: "partial", noteAr: "قوائم انتظار", noteEn: "Queued" },
    telegram: { state: "no", noteAr: "سحابي", noteEn: "Cloud" },
    whatsapp: { state: "partial", noteAr: "قوائم انتظار", noteEn: "Queued" },
  },
  {
    labelAr: "التراسل دون إنترنت (BLE / Wi-Fi Mesh)",
    labelEn: "Off-Grid Mesh (BLE / Wi-Fi Direct)",
    ghostkey: { state: "yes" },
    signal: { state: "no" },
    telegram: { state: "no" },
    whatsapp: { state: "no" },
  },
  {
    labelAr: "تشفير OpenPGP (Ed25519/X25519) + تحقق بـ 30 رقم",
    labelEn: "OpenPGP (Ed25519/X25519) + 30-Digit Safety Code",
    ghostkey: { state: "yes" },
    signal: { state: "partial", noteAr: "Signal Protocol", noteEn: "Signal Proto" },
    telegram: { state: "partial", noteAr: "المحادثة السرية فقط", noteEn: "Secret only" },
    whatsapp: { state: "partial", noteAr: "Signal Protocol", noteEn: "Signal Proto" },
  },
  {
    labelAr: "وسائط RAM المحمية (منع الحفظ افتراضياً) و Fail-Closed DNS/DoH",
    labelEn: "Protected RAM-Only Media (No-Save Default) & Fail-Closed DNS/DoH",
    ghostkey: { state: "yes", noteAr: "RAM-Only + DoH", noteEn: "RAM-Only + DoH" },
    signal: { state: "no" },
    telegram: { state: "no" },
    whatsapp: { state: "no" },
  },
  {
    labelAr: "خصوصية الصورة الشخصية للموثّقين فقط ومشاركة Share Target آمنة",
    labelEn: "Verified-Only Profile Photo Privacy & Safe Share Target",
    ghostkey: { state: "yes" },
    signal: { state: "partial", noteAr: "خيارات محدودة", noteEn: "Basic controls" },
    telegram: { state: "partial", noteAr: "خيارات محدودة", noteEn: "Basic controls" },
    whatsapp: { state: "partial", noteAr: "خيارات محدودة", noteEn: "Basic controls" },
  },
  {
    labelAr: "Panic Wipe و Duress PIN للمسح الفوري",
    labelEn: "Panic Wipe & Silent Duress PIN",
    ghostkey: { state: "yes" },
    signal: { state: "no" },
    telegram: { state: "no" },
    whatsapp: { state: "no" },
  },
  {
    labelAr: "تحصين ضد الخادم المسموم (Anti-Replay seq + إيصالات E2EE + SRI)",
    labelEn: "Zero-Trust Relay Hardening (seq Anti-Replay + E2EE Receipts + SRI)",
    ghostkey: { state: "yes", noteAr: "متعدد الطبقات", noteEn: "Multi-layer" },
    signal: { state: "partial", noteAr: "خادم موحّد", noteEn: "Single operator" },
    telegram: { state: "no" },
    whatsapp: { state: "partial", noteAr: "خادم موحّد", noteEn: "Single operator" },
  },
  {
    labelAr: "استضافة ذاتية بنقرة + تطبيق Ghost Relay بلا VPS",
    labelEn: "1-Click Self-Hosting + Ghost Relay (Zero VPS)",
    ghostkey: { state: "yes", noteAr: "Docker + APK", noteEn: "Docker + APK" },
    signal: { state: "no" },
    telegram: { state: "no" },
    whatsapp: { state: "no" },
  },
  {
    labelAr: "مفتوح المصدر بالكامل (التطبيق + الخادم)",
    labelEn: "100% Open Source (Client + Relay)",
    ghostkey: { state: "yes", noteAr: "MIT", noteEn: "MIT" },
    signal: { state: "yes" },
    telegram: { state: "partial", noteAr: "التطبيق فقط", noteEn: "Client only" },
    whatsapp: { state: "no" },
  },
];

function StatusBadge({
  cell,
  isAr,
  highlight = false,
}: {
  cell: { state: CellState; noteAr?: string; noteEn?: string };
  isAr: boolean;
  highlight?: boolean;
}) {
  const note = isAr ? cell.noteAr : cell.noteEn;
  if (cell.state === "yes") {
    return (
      <span
        className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold ${
          highlight
            ? "bg-ok/20 text-ok border border-ok/35"
            : "bg-ok/10 text-ok"
        }`}
      >
        <Check className="w-3.5 h-3.5" />
        {note && <span>{note}</span>}
      </span>
    );
  }
  if (cell.state === "partial") {
    return (
      <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-warn/15 text-warn">
        <Minus className="w-3 h-3" />
        {note && <span>{note}</span>}
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 px-2 py-1 rounded-full text-[11px] text-muted/75">
      <X className="w-3.5 h-3.5 text-danger/70" />
      {note && <span className="hidden sm:inline">{note}</span>}
    </span>
  );
}

export function ComparisonMatrix() {
  const { lang } = useSite();
  const isAr = lang === "ar";

  return (
    <div className="rounded-3xl bg-surface border border-border overflow-hidden">
      <div className="p-6 sm:p-8 border-b border-border flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-1">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>{isAr ? "مقارنة معمارية شفافة" : "Architectural Comparison"}</span>
          </div>
          <h2 className="text-xl sm:text-2xl font-extrabold text-text">
            {isAr ? "لماذا GhostKey مختلف جذرياً؟" : "How GhostKey Compares"}
          </h2>
        </div>
        <p className="text-xs text-muted max-w-md">
          {isAr
            ? "مقارنة مباشرة للمزايا المعمارية ضد التطبيقات التقليدية بدون مبالغة تسويقية."
            : "An honest architectural comparison against mainstream messengers—no marketing hype."}
        </p>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-start border-collapse text-xs sm:text-sm">
          <thead>
            <tr className="border-b border-border bg-bg/50 text-muted">
              <th className="py-3.5 px-5 text-start font-bold">
                {isAr ? "الميزة الأمنية" : "Security Property"}
              </th>
              <th className="py-3.5 px-4 text-center font-extrabold text-accent bg-accent-soft/60">
                GhostKey
              </th>
              <th className="py-3.5 px-4 text-center font-bold">Signal</th>
              <th className="py-3.5 px-4 text-center font-bold">Telegram</th>
              <th className="py-3.5 px-4 text-center font-bold">WhatsApp</th>
            </tr>
          </thead>
          <tbody>
            {ROWS.map((row) => (
              <tr
                key={row.labelEn}
                className="border-b border-border/60 last:border-b-0 hover:bg-bg/40 transition-colors"
              >
                <td className="py-3.5 px-5 font-semibold text-text">
                  {isAr ? row.labelAr : row.labelEn}
                </td>
                <td className="py-3.5 px-4 text-center bg-accent-soft/25">
                  <StatusBadge cell={row.ghostkey} isAr={isAr} highlight />
                </td>
                <td className="py-3.5 px-4 text-center">
                  <StatusBadge cell={row.signal} isAr={isAr} />
                </td>
                <td className="py-3.5 px-4 text-center">
                  <StatusBadge cell={row.telegram} isAr={isAr} />
                </td>
                <td className="py-3.5 px-4 text-center">
                  <StatusBadge cell={row.whatsapp} isAr={isAr} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
