"use client";

import React from "react";
import Link from "next/link";
import { motion } from "framer-motion";
import {
  Bluetooth,
  Download,
  ExternalLink,
  Flame,
  KeyRound,
  Lock,
  Mic,
  QrCode,
  Shield,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { CipherScrambleText, RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { UnifiedSecurityStage } from "@/components/labs/UnifiedSecurityStage";
import { AppShowcase } from "@/components/showcase/AppShowcase";
import { GITHUB_REPO_URL } from "@/lib/i18n";

const FEATURE_ICONS: Record<string, React.ComponentType<{ className?: string }>> = {
  arti: Shield,
  crypto: KeyRound,
  quickpair: QrCode,
  physical: Flame,
  mesh: Bluetooth,
  media: Mic,
};

export default function HomePage() {
  const { t, lang } = useSite();
  const isAr = lang === "ar";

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

        <div className="relative max-w-7xl mx-auto px-4 sm:px-6 py-16 sm:py-24 grid grid-cols-1 lg:grid-cols-12 gap-12 items-center">
          {/* Editorial Copy & Focused CTAs */}
          <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.55, ease: [0.22, 1, 0.36, 1] }}
            className="lg:col-span-7 space-y-7 text-center lg:text-start"
          >
            <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-surface/90 border border-border text-xs font-bold text-accent">
              <Sparkles className="w-3.5 h-3.5 text-owly-gold" />
              <CipherScrambleText text={t.hero.badge} speedMs={18} />
            </div>

            <h1 className="text-3xl sm:text-5xl lg:text-[3.35rem] font-extrabold tracking-tight leading-[1.18] text-text">
              {t.hero.titleStart}{" "}
              <span className="bg-gradient-to-r from-[#22B2F5] via-[#3FA9F5] to-[#F5A623] bg-clip-text text-transparent">
                {t.hero.titleAccent}
              </span>
            </h1>

            <p className="text-sm sm:text-lg text-muted leading-relaxed max-w-2xl mx-auto lg:mx-0">
              {t.hero.subtitle}
            </p>

            <div className="flex flex-wrap items-center justify-center lg:justify-start gap-3.5 pt-1">
              <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
                <Link
                  href="/download/"
                  className="inline-flex items-center gap-2 px-6 py-3.5 rounded-2xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white shadow-[0_12px_30px_rgba(34,178,245,0.28)] transition-colors"
                >
                  <Download className="w-4 h-4" />
                  <span>{t.hero.ctaDownload}</span>
                </Link>
              </motion.div>

              <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
                <Link
                  href="/security/"
                  className="inline-flex items-center gap-2 px-6 py-3.5 rounded-2xl font-bold text-sm bg-surface border border-border hover:border-accent text-text transition-colors"
                >
                  <ShieldCheck className="w-4 h-4 text-accent" />
                  <span>{t.hero.ctaSecurity}</span>
                </Link>
              </motion.div>

              <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
                <Link
                  href="/pair/"
                  className="inline-flex items-center gap-2 px-5 py-3.5 rounded-2xl font-bold text-sm bg-surface/60 border border-border hover:border-owly-gold text-text transition-colors"
                >
                  <QrCode className="w-4 h-4 text-owly-gold" />
                  <span>{t.hero.ctaPair}</span>
                </Link>
              </motion.div>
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
              className="absolute w-72 h-72 rounded-full blur-3xl opacity-45"
              style={{
                background:
                  "radial-gradient(circle, rgba(34,178,245,0.42) 0%, rgba(245,166,35,0.18) 65%, transparent 80%)",
              }}
            />
            <OwlyGuardian mood="WAVING" size={320} interactive />
          </motion.div>
        </div>
      </section>

      {/* STATS BAR */}
      <section className="border-b border-border bg-surface/50">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-9 grid grid-cols-2 lg:grid-cols-4 gap-6">
          {t.stats.map((stat, idx) => (
            <RevealBlock key={stat.value} delay={idx * 0.06} className="text-center space-y-1">
              <div className="text-xl sm:text-2xl font-extrabold font-mono text-accent">
                {stat.value}
              </div>
              <div className="text-xs font-medium text-muted">{stat.label}</div>
            </RevealBlock>
          ))}
        </div>
      </section>

      {/* INTERACTIVE ANDROID APP SHOWCASE */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-20 space-y-10 border-b border-border/60">
        <RevealBlock className="max-w-2xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <Smartphone className="w-3.5 h-3.5" />
            <span>{isAr ? "نظرة داخل التطبيق" : "Inside GhostKey Android"}</span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {isAr
              ? "أمان بمستوى استخباراتي، بتجربة استخدام يومية سلسة"
              : "Hardened cryptography with everyday mobile polish"}
          </h2>
          <p className="text-sm text-muted">
            {isAr
              ? "جرّب المحادثة المشفّرة عبر Tor، ربط Quick Pair بدون رقم هاتف، وشبكة Mesh دون إنترنت مباشرة من هنا."
              : "Interact with embedded Arti Tor chat, phone-free Quick Pair, and off-grid Mesh networking right here."}
          </p>
        </RevealBlock>

        <AppShowcase />
      </section>

      {/* BENTO FEATURES GRID */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-20 space-y-10">
        <RevealBlock className="max-w-2xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
            <Lock className="w-3.5 h-3.5" />
            <span>{t.featuresGrid.tag}</span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {t.featuresGrid.title}
          </h2>
        </RevealBlock>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {t.featuresGrid.items.map((item, idx) => {
            const Icon = FEATURE_ICONS[item.id] || Shield;
            return (
              <SpotlightCard key={item.id} delay={idx * 0.05} className="p-7">
                <div className="w-11 h-11 rounded-2xl bg-accent-soft text-accent flex items-center justify-center mb-4">
                  <Icon className="w-5 h-5" />
                </div>
                <h3 className="text-base font-extrabold text-text mb-2">{item.title}</h3>
                <p className="text-xs sm:text-sm text-muted leading-relaxed">{item.desc}</p>
              </SpotlightCard>
            );
          })}
        </div>
      </section>

      {/* UNIFIED INTERACTIVE SECURITY STAGE */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 pb-20 space-y-8">
        <RevealBlock className="max-w-2xl space-y-2.5">
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-owly-gold">
            <Sparkles className="w-3.5 h-3.5" />
            <span>{t.demos.sectionTag}</span>
          </div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-text leading-snug">
            {t.demos.sectionTitle}
          </h2>
          <p className="text-sm text-muted">{t.demos.sectionSub}</p>
        </RevealBlock>

        <UnifiedSecurityStage />
      </section>

      {/* FINAL CTA BANNER */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 pb-24">
        <RevealBlock className="relative overflow-hidden rounded-3xl bg-surface border border-border p-8 sm:p-12 text-center space-y-6">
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
              href="/download/"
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
