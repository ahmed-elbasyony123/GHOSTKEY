"use client";

import React from "react";
import { Check, Minus, ShieldCheck, X } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";

type CellState = "yes" | "partial" | "no" | "na";

interface CompareRow {
  labelAr: string;
  labelEn: string;
  ghostkey: { state: CellState; noteAr?: string; noteEn?: string };
  briar: { state: CellState; noteAr?: string; noteEn?: string };
  signal: { state: CellState; noteAr?: string; noteEn?: string };
  telegram: { state: CellState; noteAr?: string; noteEn?: string };
}

const ROWS: CompareRow[] = [
  {
    labelAr: "ما زال مُطوَّرًا",
    labelEn: "Still Maintained",
    ghostkey: { state: "yes" },
    briar: { state: "no", noteAr: "وضع صيانة منذ يوليو 2026؛ إصدار 1.5.24 في أكتوبر 2026", noteEn: "Maintenance since Jul 2026; 1.5.24 Oct 2026" },
    signal: { state: "yes" },
    telegram: { state: "yes" },
  },
  {
    labelAr: "إضافة جهة اتصال دون وجود الطرفين معًا",
    labelEn: "Add a Contact Without Both Online",
    ghostkey: { state: "yes", noteAr: "QR أو كود أو طلب", noteEn: "QR, code, request" },
    briar: { state: "no", noteAr: "يلزم الطرفان", noteEn: "Both online" },
    signal: { state: "yes", noteAr: "برقم هاتف", noteEn: "Phone number" },
    telegram: { state: "yes", noteAr: "برقم هاتف", noteEn: "Phone number" },
  },
  {
    labelAr: "بدون رقم هاتف أو بريد إلكتروني",
    labelEn: "No Phone Number or Email",
    ghostkey: { state: "yes" },
    briar: { state: "yes" },
    signal: { state: "no", noteAr: "رقم مطلوب", noteEn: "Phone req." },
    telegram: { state: "no", noteAr: "رقم مطلوب", noteEn: "Phone req." },
  },
  {
    labelAr: "إرسال مرفقات (حتى 15 MB)",
    labelEn: "Send Attachments (Up to 15 MB)",
    ghostkey: { state: "yes", noteAr: "حتى 15 MB مع إزالة البيانات الوصفية", noteEn: "Up to 15 MB, metadata stripped" },
    briar: { state: "partial", noteAr: "صور فقط (مضغوطة)", noteEn: "Images only (compressed)" },
    signal: { state: "yes" },
    telegram: { state: "yes" },
  },
  {
    labelAr: "نسخة احتياطية مشفّرة للهوية تملكها أنت",
    labelEn: "Encrypted Backup You Hold",
    ghostkey: { state: "yes", noteAr: "عبارة مرور + AES-GCM", noteEn: "Passphrase + AES-GCM" },
    briar: { state: "no", noteAr: "لا يوجد", noteEn: "None" },
    signal: { state: "partial", noteAr: "ملف محلي", noteEn: "Local file" },
    telegram: { state: "no" },
  },
  {
    labelAr: "ما يراه الريلاي",
    labelEn: "What the Relay Sees",
    ghostkey: {
      state: "yes",
      noteAr: "لا محتوى ولا هوية ولا IP",
      noteEn: "No content, ID or IP",
    },
    briar: { state: "na", noteAr: "لا يوجد ريلاي", noteEn: "No relay" },
    signal: { state: "no", noteAr: "رقم الهاتف والشبكة", noteEn: "Phone + graph" },
    telegram: { state: "no", noteAr: "سحابي كامل", noteEn: "Full cloud" },
  },
  {
    labelAr: "يعمل بدون إنترنت إطلاقًا",
    labelEn: "Works With No Internet at All",
    ghostkey: { state: "yes", noteAr: "Wi-Fi/Hotspot", noteEn: "Wi-Fi/hotspot" },
    briar: { state: "yes", noteAr: "Bluetooth/Wi-Fi", noteEn: "Bluetooth/Wi-Fi" },
    signal: { state: "no" },
    telegram: { state: "no" },
  },
  {
    labelAr: "بدون جهاز ثانٍ للتسليم أثناء الغياب",
    labelEn: "No Second Device for Offline Delivery",
    ghostkey: { state: "yes", noteAr: "ريلاي مشترك", noteEn: "Shared relay" },
    briar: { state: "no", noteAr: "Briar Mailbox", noteEn: "Mailbox device" },
    signal: { state: "yes" },
    telegram: { state: "yes" },
  },
  {
    labelAr: "عميل في المتصفح بدون تثبيت",
    labelEn: "Browser Client, No Install",
    ghostkey: { state: "yes" },
    briar: { state: "no" },
    signal: { state: "no" },
    telegram: { state: "yes" },
  },
  {
    labelAr: "المصدر مفتوح للعميل والخادم",
    labelEn: "Open Source Client and Server",
    ghostkey: { state: "yes", noteAr: "MIT", noteEn: "MIT" },
    briar: { state: "na", noteAr: "لا خادم؛ العميل GPLv3", noteEn: "No server; client GPLv3" },
    signal: { state: "yes" },
    telegram: { state: "partial", noteAr: "العميل فقط", noteEn: "Client only" },
  },
  {
    labelAr: "لا خادم يحتفظ برسائلك",
    labelEn: "No Server Keeps Your Messages",
    ghostkey: {
      state: "yes",
      noteAr: "السجل لا يُحفظ إطلاقًا؛ الريلاي الأعمى يحتفظ بالنص المشفّر في الذاكرة فقط",
      noteEn: "History never persisted; blind relay holds ciphertext in RAM only",
    },
    briar: { state: "yes", noteAr: "لا خوادم؛ جهاز لجهاز عبر Tor", noteEn: "No servers; device to device over Tor" },
    signal: { state: "no", noteAr: "الخوادم تحتفظ بالنص المشفّر حتى التسليم", noteEn: "Servers queue ciphertext until delivery" },
    telegram: { state: "no", noteAr: "سحابي افتراضيًا", noteEn: "Cloud by default" },
  },
];

const BODY_EN = [
  "GhostKey keeps the parts of Briar's design that matter and removes the parts that made it hard to live with. There is no phone number and no email; contacts are added by QR in person, by a five-minute code, or by a request that the other person can accept hours later. Messages go through a blind relay that stores ciphertext in RAM, keyed by a hash of a token it cannot reverse, and keeps nothing else but a timestamp, a size and a TTL. That is the whole privacy claim: no content, no identities, no IP addresses — timing, volume and message size remain visible.",
  "Briar got the hard part right first, and it is fair to say so. What it could not solve, by its own account, was everyday use: battery, background reliability, backing up an account, sending a file, and adding a contact without a shared moment online. GhostKey answers the last three in code — passphrase-encrypted backup of identity and contacts, 15 MB attachments with metadata stripped before encryption, and asynchronous contact requests. On battery we are honest: the app still runs Tor continuously behind a foreground service, which is the same fundamental cost Briar carried. What changed is that offline delivery no longer needs a second device.",
  "GhostKey is not finished, and one of the gaps is deliberate. Real-time voice and video calls do not work well over Tor: Tor carries TCP only, has no UDP path, and adds hundreds of milliseconds of jitter, so a call would be a bad experience rather than a private one. That is why the app ships voice notes instead. Still missing: no iOS app, group messages use one shared AES-256-GCM key distributed pairwise rather than a per-sender ratchet, and the backup covers identity, contacts and groups but not message history. Every claim on this page is checked against the source, which is public.",
];

const BODY_AR = [
  "يحتفظ GhostKey بالجزء الصحيح من تصميم Briar ويُزيل ما جعله صعب الاستخدام اليومي. لا رقم هاتف ولا بريد إلكتروني؛ تُضاف جهات الاتصال عبر QR شخصيًا، أو كود صالح لخمس دقائق، أو طلب يمكن للطرف الآخر قبوله بعد ساعات. تمرّ الرسائل عبر ريلاي أعمى يحتفظ بالنص المشفّر في الذاكرة فقط، مفتاحه بصمة لا يمكن عكسها، ولا يحفظ سوى توقيت وحجم ومدة صلاحية. هذا هو الادعاء كاملًا: لا محتوى، ولا هويات، ولا عناوين IP — ويبقى التوقيت والحجم وعدد الرسائل مرئيًا.",
  "أنجز Briar الجزء الصعب أولًا، ومن الإنصاف قول ذلك. أما ما لم يستطع حلّه، بحسب إعلانه هو، فهو الاستخدام اليومي: البطارية، واستمرار العمل في الخلفية، ونسخ الحساب احتياطيًا، وإرسال ملف، وإضافة جهة اتصال دون لحظة تواجد مشتركة. يعالج GhostKey الثلاثة الأخيرة في الشيفرة — نسخة احتياطية مشفّرة بعبارة مرور للهوية وجهات الاتصال، ومرفقات حتى 15 ميجابايت مع إزالة البيانات الوصفية قبل التشفير، وطلبات اتصال غير متزامنة. أما البطارية فنقولها بصراحة: التطبيق ما زال يشغّل Tor باستمرار خلف خدمة أمامية، وهي نفس الكلفة الأساسية التي حملها Briar. ما تغيّر أن التسليم أثناء الغياب لم يعد يحتاج جهازًا ثانيًا.",
  "GhostKey لم يكتمل، وأحد النواقص قرار معماري لا سهو. المكالمات الصوتية والمرئية الحقيقية لا تعمل جيدًا عبر Tor: فهو ينقل TCP فقط، بلا مسار UDP، ويضيف مئات الأجزاء من الثانية من التذبذب، فتصبح المكالمة تجربة سيئة لا تجربة خاصة. لذلك يقدّم التطبيق الرسائل الصوتية بدلًا منها. ويبقى ناقصًا: لا تطبيق iOS، ورسائل المجموعات تستخدم مفتاح AES-256-GCM مشتركًا يُوزَّع فرديًا وليس ratchet لكل مُرسل، والنسخة الاحتياطية تشمل الهوية وجهات الاتصال والمجموعات لكن ليس سجل الرسائل. كل ما في هذه الصفحة مُتحقَّق منه في الشيفرة، وهي منشورة.",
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
        <Check className="w-3.5 h-3.5 shrink-0" />
        {note && <span>{note}</span>}
      </span>
    );
  }
  if (cell.state === "partial") {
    return (
      <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-warn/15 text-warn">
        <Minus className="w-3 h-3 shrink-0" />
        {note && <span>{note}</span>}
      </span>
    );
  }
  if (cell.state === "na") {
    return (
      <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] text-muted/70 bg-muted/10">
        <Minus className="w-3 h-3 shrink-0 opacity-60" />
        {note && <span>{note}</span>}
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 px-2 py-1 rounded-full text-[11px] text-muted/75">
      <X className="w-3.5 h-3.5 text-danger/70 shrink-0" />
      {note && <span className="hidden sm:inline">{note}</span>}
    </span>
  );
}

export function ComparisonMatrix() {
  const { lang } = useSite();
  const isAr = lang === "ar";
  const body = isAr ? BODY_AR : BODY_EN;

  return (
    <div className="rounded-3xl bg-surface border border-border overflow-hidden">
      <div className="p-6 sm:p-8 border-b border-border flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-1">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>{isAr ? "مقارنة معمارية شفافة" : "Architectural Comparison"}</span>
          </div>
          <h2 className="text-xl sm:text-2xl font-extrabold text-text">
            {isAr
              ? "GhostKey وBriar وSignal وTelegram: ما الفرق الحقيقي"
              : "GhostKey, Briar, Signal, Telegram: what actually differs"}
          </h2>
        </div>
        <p className="text-xs text-muted max-w-md">
          {isAr
            ? "سؤالان يحسمان المقارنة: ماذا يرى الريلاي، وهل المشروع ما زال قائمًا."
            : "Two questions decide it: what the relay can see, and whether the project still exists."}
        </p>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-start border-collapse text-xs sm:text-sm">
          <thead>
            <tr className="border-b border-border bg-bg/50 text-muted">
              <th className="py-3.5 px-4 sm:px-5 text-start font-bold">
                {isAr ? "الميزة" : "Property"}
              </th>
              <th className="py-3.5 px-3 sm:px-4 text-center font-extrabold text-accent bg-accent/15">
                GhostKey
              </th>
              <th className="py-3.5 px-3 sm:px-4 text-center font-bold">Briar</th>
              <th className="py-3.5 px-3 sm:px-4 text-center font-bold">Signal</th>
              <th className="py-3.5 px-3 sm:px-4 text-center font-bold">Telegram</th>
            </tr>
          </thead>
          <tbody>
            {ROWS.map((row) => (
              <tr
                key={row.labelEn}
                className="border-b border-border/60 last:border-b-0 hover:bg-bg/40 transition-colors align-top"
              >
                <td className="py-3.5 px-4 sm:px-5 font-semibold text-text min-w-[190px] sm:min-w-[240px]">
                  {isAr ? row.labelAr : row.labelEn}
                </td>
                <td className="py-3.5 px-3 sm:px-4 text-center bg-accent/10">
                  <StatusBadge cell={row.ghostkey} isAr={isAr} highlight />
                </td>
                <td className="py-3.5 px-3 sm:px-4 text-center">
                  <StatusBadge cell={row.briar} isAr={isAr} />
                </td>
                <td className="py-3.5 px-3 sm:px-4 text-center">
                  <StatusBadge cell={row.signal} isAr={isAr} />
                </td>
                <td className="py-3.5 px-3 sm:px-4 text-center">
                  <StatusBadge cell={row.telegram} isAr={isAr} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="p-6 sm:p-8 border-t border-border space-y-4">
        {body.map((paragraph, index) => (
          <p
            key={index}
            className="text-sm sm:text-[15px] leading-relaxed text-muted"
            dir={isAr ? "rtl" : "ltr"}
          >
            {paragraph}
          </p>
        ))}
      </div>
    </div>
  );
}
