"use client";

import React, { useState } from "react";
import Link from "next/link";
import { motion } from "framer-motion";
import {
  Download,
  ExternalLink,
  Lock,
  QrCode,
  Server,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { OwlySticker, type OwlyScene } from "@/components/owly/OwlySticker";
import { CipherScrambleText, RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { AppShowcase } from "@/components/showcase/AppShowcase";
import { BidiText } from "@/components/BidiText";
import { GITHUB_REPO_URL } from "@/lib/i18n";

const CORE_FEATURE_IDS = new Set([
  "arti",
  "crypto",
  "quickpair",
  "mesh",
  "selfhost",
  "physical",
]);

const FEATURE_SCENES: Record<string, OwlyScene> = {
  arti: "tor_stealth",
  crypto: "keygen",
  antireplay: "privacy_burn",
  selfhost: "verified",
  quickpair: "curious",
  physical: "privacy_burn",
  mesh: "mesh_radar",
  media: "locked",
  webclient: "waving",
};

function FeatureOwlyCard({
  item,
  idx,
}: {
  item: { id: string; title: string; desc: string };
  idx: number;
}) {
  const [replayKey, setReplayKey] = useState(0);
  const scene = FEATURE_SCENES[item.id] ?? "waving";

  return (
    <SpotlightCard delay={idx * 0.04} className="p-6 text-center">
      <div
        onMouseEnter={() => setReplayKey((k) => k + 1)}
        onClick={() => setReplayKey((k) => k + 1)}
        className="flex flex-col items-center cursor-pointer"
      >
        <div className="mb-3.5 flex items-center justify-center">
          <OwlySticker
            scene={scene}
            size={136}
            playMode="hover-and-view"
            replayKey={replayKey}
            label={item.title}
          />
        </div>
        <h3 className="text-base font-extrabold text-text mb-1.5">{item.title}</h3>
        <p className="text-xs sm:text-sm text-muted leading-relaxed">
          <BidiText text={item.desc} />
        </p>
      </div>
    </SpotlightCard>
  );
}

export default function HomePage() {
  const { t, lang, theme } = useSite();
  const isAr = lang === "ar";
  const prefix = isAr ? "/ar" : "";
  const isDark = theme === "dark";
  const [showAllFeatures, setShowAllFeatures] = useState(false);

  const visibleFeatures = showAllFeatures
    ? t.featuresGrid.items
    : t.featuresGrid.items.filter((item) => CORE_FEATURE_IDS.has(item.id));
  const extraFeatureCount = Math.max(0, t.featuresGrid.items.length - visibleFeatures.length);

  return (
    <div className="bg-cipher-grid">
      {/* SPACIOUS HERO SECTION */}
      <section className="relative overflow-hidden border-b border-border">
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -top-36 left-1/2 -translate-x-1/2 w-[820px] h-[440px] rounded-full blur-3xl opacity-75"
          style={{
            background:
              "radial-gradient(circle, var(--hero-glow) 0%, var(--gold-glow) 45%, transparent 72%)",
          }}
        />

        <div className="relative max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-16 lg:py-24 grid grid-cols-1 lg:grid-cols-12 gap-7 lg:gap-12 items-center">
          {/* Editorial Copy & Focused CTAs */}
          <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.55, ease: [0.22, 1, 0.36, 1] }}
            className="lg:col-span-7 space-y-4 sm:space-y-6 text-center lg:text-start"
          >
            <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-surface/90 border border-border text-xs sm:text-[13px] font-bold text-accent leading-snug">
              <Sparkles className="w-3.5 h-3.5 text-owly-gold shrink-0" />
              <CipherScrambleText text={t.hero.badge} speedMs={18} />
            </div>

            <h1 className={`text-[1.75rem] sm:text-5xl lg:text-[3.1rem] font-extrabold tracking-tight text-text ${isAr ? "leading-[1.35]" : "leading-[1.18]"}`}>
              {isAr ? (
                <>
                  <span className="block">{t.hero.titleStart}</span>
                  <span
                    className={`block mt-1 bg-gradient-to-r bg-clip-text text-transparent ${
                      isDark
                        ? "from-[#38BDF8] via-[#60A5FA] to-[#34D399]"
                        : "from-[#0284C7] via-[#0369A1] to-[#0F766E]"
                    }`}
                  >
                    {t.hero.titleAccent}
                  </span>
                </>
              ) : (
                <>
                  <span className="block">{t.hero.titleStart}</span>
                  <span
                    className={`block bg-gradient-to-r bg-clip-text text-transparent ${
                      isDark
                        ? "from-[#38BDF8] via-[#60A5FA] to-[#34D399]"
                        : "from-[#0284C7] via-[#0369A1] to-[#0F766E]"
                    }`}
                  >
                    {t.hero.titleAccent}
                  </span>
                </>
              )}
            </h1>

            <p className="text-sm sm:text-lg text-muted leading-relaxed max-w-2xl mx-auto lg:mx-0">
              {t.hero.subtitle}
            </p>

            {/* Primary + Secondary CTA Row */}
            <div className="flex flex-wrap items-center justify-center lg:justify-start gap-3 pt-1">
              <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
                <Link
                  href={`${prefix}/download/`}
                  className="inline-flex items-center gap-2 px-6 py-3 sm:py-3.5 rounded-2xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white shadow-[0_12px_30px_rgba(34,178,245,0.28)] transition-colors"
                >
                  <Download className="w-4 h-4" />
                  <span>{t.hero.ctaDownload}</span>
                </Link>
              </motion.div>

              <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
                <Link
                  href={`${prefix}/security/`}
                  className="inline-flex items-center gap-2 px-6 py-3 sm:py-3.5 rounded-2xl font-bold text-sm bg-surface border border-border hover:border-accent text-text transition-colors"
                >
                  <ShieldCheck className="w-4 h-4 text-accent" />
                  <span>{t.hero.ctaSecurity}</span>
                </Link>
              </motion.div>
            </div>

            {/* Compact Secondary Quick-Action Links */}
            <div className="flex flex-wrap items-center justify-center lg:justify-start gap-x-4 gap-y-1.5 text-xs sm:text-sm font-semibold text-muted">
              <Link
                href="/pair/"
                className="inline-flex items-center gap-1.5 hover:text-accent transition-colors"
              >
                <QrCode className="w-3.5 h-3.5 text-owly-gold" />
                <span>{t.hero.ctaPair}</span>
              </Link>
              <span aria-hidden="true" className="text-border">·</span>
              <Link
                href="/relay/"
                className="inline-flex items-center gap-1.5 hover:text-accent transition-colors"
              >
                <Server className="w-3.5 h-3.5 text-ok" />
                <span><BidiText text={t.hero.ctaRelay} /></span>
              </Link>
            </div>
          </motion.div>

          {/* Clean Open Celestial Stage for Owly */}
          <motion.div
            initial={{ opacity: 0, scale: 0.92 }}
            animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 0.65, delay: 0.08, ease: [0.22, 1, 0.36, 1] }}
            className="lg:col-span-5 flex items-center justify-center relative"
          >
            <div
              aria-hidden="true"
              className="absolute w-60 h-60 sm:w-80 sm:h-80 rounded-full blur-3xl opacity-75"
              style={{
                background:
                  "radial-gradient(circle, rgba(34,178,245,0.48) 0%, rgba(245,166,35,0.22) 65%, transparent 80%)",
              }}
            />
            <div className="w-[225px] h-[225px] sm:w-[310px] sm:h-[310px] lg:w-[370px] lg:h-[370px] flex items-center justify-center">
              <OwlyGuardian mood="WAVING" size={370} interactive perched className="!w-full !h-full" />
            </div>
          </motion.div>
        </div>
      </section>

      {/* STATS BAR */}
      <section className="border-b border-border bg-surface/50">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-9 grid grid-cols-2 lg:grid-cols-4 gap-6">
          {t.stats.map((stat, idx) => (
            <RevealBlock key={stat.value} delay={idx * 0.06} className="text-center space-y-1">
              <div className={`text-lg sm:text-2xl font-extrabold text-accent ${isAr ? "" : "font-mono"}`}>
                {stat.value}
              </div>
              <div className="text-xs sm:text-[13px] font-medium text-muted"><BidiText text={stat.label} /></div>
            </RevealBlock>
          ))}
        </div>
      </section>

      {/* INTERACTIVE ANDROID APP SHOWCASE */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-14 space-y-8 border-b border-border/60">
        <RevealBlock className="max-w-2xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <Smartphone className="w-3.5 h-3.5" />
            <span>{isAr ? "نظرة داخل التطبيق" : "Inside GhostKey Android"}</span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {isAr
              ? "أمان استخباراتي بتجربة استخدام يومية سلسة"
              : "Hardened cryptography with everyday mobile polish"}
          </h2>
          <p className="text-sm text-muted">
            {isAr
              ? "جرّب المحادثة المشفّرة بوسائط RAM المحمية والمشاركة المباشرة، ربط Quick Pair بدون رقم هاتف، وشبكة Mesh وGhost Relay بـ Arti المدمج."
              : "Interact with RAM-protected Arti Tor chat & direct Share Target, phone-free Quick Pair, Off-Grid Mesh, and Embedded Arti Ghost Relay."}
          </p>
        </RevealBlock>

        <AppShowcase />
      </section>

      {/* BENTO FEATURES GRID */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-14 space-y-8">
        <RevealBlock className="max-w-2xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <Lock className="w-3.5 h-3.5" />
            <span>{t.featuresGrid.tag}</span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {t.featuresGrid.title}
          </h2>
        </RevealBlock>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {visibleFeatures.map((item, idx) => (
            <FeatureOwlyCard key={item.id} item={item} idx={idx} />
          ))}
        </div>

        {(extraFeatureCount > 0 || showAllFeatures) && (
          <div className="flex justify-center pt-1">
            <button
              type="button"
              onClick={() => setShowAllFeatures((prev) => !prev)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold bg-surface border border-border hover:border-accent text-muted hover:text-text transition-colors"
            >
              <span>
                {showAllFeatures
                  ? isAr
                    ? "إظهار الميزات الأساسية فقط"
                    : "Show core features only"
                  : isAr
                    ? `عرض كل الميزات (+${extraFeatureCount})`
                    : `Show all features (+${extraFeatureCount})`}
              </span>
            </button>
          </div>
        )}
      </section>

      {/* FINAL CTA BANNER */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 pb-16">
        <RevealBlock
          className={`max-w-4xl mx-auto relative overflow-hidden rounded-3xl bg-surface border p-8 sm:p-10 text-center space-y-5 ${
            isDark ? "border-border" : "border-slate-300/80 shadow-sm"
          }`}
        >
          <div
            aria-hidden="true"
            className="pointer-events-none absolute -top-24 left-1/2 -translate-x-1/2 w-[520px] h-[220px] rounded-full blur-3xl opacity-60"
            style={{
              background:
                "radial-gradient(circle, var(--hero-glow) 0%, var(--gold-glow) 60%, transparent 78%)",
            }}
          />
          <div className="relative space-y-3 max-w-2xl mx-auto">
            <h2 className="text-2xl sm:text-3xl font-extrabold text-text">
              {isAr
                ? "جاهز للتراسل بدون رقم هاتف، وبدون أثر؟"
                : "Ready for untraceable, phone-free messaging?"}
            </h2>
            <p className="text-sm text-muted leading-relaxed">
              {isAr
                ? "حمّل أحدث نسخة APK موقّعة من GitHub Releases، أو راجع الكود المصدري الكامل تحت رخصة MIT."
                : "Install the latest signed Android APK from GitHub Releases, or audit the full MIT-licensed source code yourself."}
            </p>
          </div>
          <div className="relative flex flex-wrap items-center justify-center gap-3.5">
            <Link
              href={`${prefix}/download/`}
              className="inline-flex items-center gap-2 px-6 py-3.5 rounded-2xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white shadow-[0_12px_30px_rgba(34,178,245,0.28)] transition-colors"
            >
              <Download className="w-4 h-4" />
              <span>{t.hero.ctaDownload}</span>
            </Link>
            <a
              href={GITHUB_REPO_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-2 px-6 py-3.5 rounded-2xl font-bold text-sm bg-bg border border-border hover:border-accent text-text transition-colors"
            >
              <span>{isAr ? "مراجعة الكود على GitHub" : "Audit Source on GitHub"}</span>
              <ExternalLink className="w-4 h-4 text-accent" />
            </a>
          </div>
        </RevealBlock>
      </section>
    </div>
  );
}
