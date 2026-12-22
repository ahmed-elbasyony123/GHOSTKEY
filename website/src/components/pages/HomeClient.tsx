"use client";

import React, { useState } from "react";
import Link from "next/link";
import { motion } from "framer-motion";
import {
  ArrowRight,
  Bluetooth,
  Download,
  ExternalLink,
  Flame,
  Globe,
  Info,
  KeyRound,
  Lock,
  Mic,
  QrCode,
  RefreshCw,
  Server,
  Shield,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { CipherScrambleText, RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { AppShowcase } from "@/components/showcase/AppShowcase";
import { BidiText } from "@/components/BidiText";
import { GITHUB_REPO_URL } from "@/lib/i18n";
import { HOME_FAQS_AR, HOME_FAQS_EN, HOME_SPEC_ROWS } from "@/lib/seo";

const CORE_FEATURE_IDS = new Set([
  "arti",
  "crypto",
  "quickpair",
  "mesh",
  "selfhost",
  "physical",
]);

const FEATURE_ICONS: Record<string, React.ComponentType<{ className?: string }>> = {
  arti: Shield,
  crypto: KeyRound,
  antireplay: RefreshCw,
  selfhost: Server,
  quickpair: QrCode,
  physical: Flame,
  mesh: Bluetooth,
  media: Mic,
  webclient: Globe,
};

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
            <div className="w-[205px] h-[205px] sm:w-[290px] sm:h-[290px] lg:w-[360px] lg:h-[360px] flex items-center justify-center">
              <OwlyGuardian mood="WAVING" size={360} interactive className="!w-full !h-full" />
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
          {t.featuresGrid.items.map((item, idx) => {
            const Icon = FEATURE_ICONS[item.id] || Shield;
            const isExtraHidden = !showAllFeatures && !CORE_FEATURE_IDS.has(item.id);
            return (
              <div key={item.id} className={isExtraHidden ? "hidden" : undefined}>
                <SpotlightCard delay={idx * 0.04} className="p-6 h-full">
                  <div className="w-10 h-10 rounded-2xl bg-accent-soft text-accent flex items-center justify-center mb-3.5">
                    <Icon className="w-5 h-5" />
                  </div>
                  <h3 className="text-base font-extrabold text-text mb-1.5">{item.title}</h3>
                  <p className="text-xs sm:text-sm text-muted leading-relaxed"><BidiText text={item.desc} /></p>
                </SpotlightCard>
              </div>
            );
          })}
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

      {/* FACTUAL TECHNICAL SPECIFICATION SUMMARY (STATIC HTML FOR SEARCH & LLMS) */}
      <section
        id="specifications"
        className="max-w-7xl mx-auto px-4 sm:px-6 pb-16 space-y-6"
      >
        <RevealBlock className="max-w-3xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>
              {isAr ? "ملخص تقني موثّق" : "Technical Specification Summary"}
            </span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {isAr
              ? "مواصفات GhostKey من Owly Software (أولي) — حقائق قابلة للمقارنة"
              : "Owly Software GhostKey at a Glance — Verifiable Specs"}
          </h2>
          <p className="text-sm text-muted leading-relaxed">
            {isAr
              ? "ملخص تقني مباشر لمعمارية GhostKey من Owly Software (أولي / owly.software) — مبني على الكود المصدري المفتوح برخصة MIT."
              : "A factual, comparison-ready summary of GhostKey by Owly Software (owly.software) — grounded directly in the MIT-licensed open-source codebase."}
          </p>
        </RevealBlock>

        <div className="overflow-x-auto rounded-3xl bg-surface border border-border">
          <table className="w-full text-start border-collapse text-xs sm:text-sm">
            <thead>
              <tr className="border-b border-border bg-bg/60 text-muted">
                <th className="py-3.5 px-5 text-start font-bold">
                  {isAr ? "المجال" : "Layer"}
                </th>
                <th className="py-3.5 px-5 text-start font-bold">
                  {isAr ? "المعيار المستخدم" : "Implementation"}
                </th>
                <th className="py-3.5 px-5 text-start font-bold">
                  {isAr ? "التفاصيل التقنية" : "Technical Details"}
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border/70">
              {HOME_SPEC_ROWS.map((row) => (
                <tr key={row.categoryEn} className="align-top">
                  <td className="py-4 px-5 font-extrabold text-text whitespace-nowrap">
                    {isAr ? row.categoryAr : row.categoryEn}
                  </td>
                  <td className="py-4 px-5 font-semibold text-accent">
                    <BidiText text={isAr ? row.specAr : row.specEn} />
                  </td>
                  <td className="py-4 px-5 text-muted leading-relaxed">
                    <BidiText text={isAr ? row.detailsAr : row.detailsEn} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* ON-PAGE FAQ (ALL ANSWERS RENDERED DIRECTLY IN RAW STATIC HTML) */}
      <section id="faq" className="max-w-7xl mx-auto px-4 sm:px-6 pb-16 space-y-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <RevealBlock className="max-w-2xl space-y-2">
            <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-owly-gold">
              <Info className="w-3.5 h-3.5" />
              <span>{isAr ? "الأسئلة الشائعة" : "Frequently Asked Questions"}</span>
            </div>
            <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
              {isAr
                ? "إجابات مباشرة حول GhostKey و Owly Software (أولي)"
                : "Key Questions About Owly Software & GhostKey"}
            </h2>
          </RevealBlock>

          <Link
            href={`${prefix}/docs/`}
            className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl text-xs font-bold bg-surface border border-border hover:border-accent text-accent transition-colors"
          >
            <span>{isAr ? "كل التوثيق والأسئلة" : "Full Docs & FAQ"}</span>
            <ArrowRight className={`w-3.5 h-3.5 ${isAr ? "rotate-180" : ""}`} />
          </Link>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {(isAr ? HOME_FAQS_AR : HOME_FAQS_EN).map((item, idx) => (
            <details
              key={item.q}
              open={idx < 2}
              className="group rounded-2xl bg-surface border border-border px-5 py-4"
            >
              <summary className="cursor-pointer list-none flex items-center justify-between gap-3 font-bold text-sm text-text hover:text-accent transition-colors">
                <span><BidiText text={item.q} /></span>
                <span className="shrink-0 text-xs font-mono text-accent group-open:rotate-45 transition-transform">
                  +
                </span>
              </summary>
              <p className="mt-3 pt-3 border-t border-border/60 text-xs sm:text-sm text-muted leading-relaxed">
                <BidiText text={item.a} />
              </p>
            </details>
          ))}
        </div>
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
