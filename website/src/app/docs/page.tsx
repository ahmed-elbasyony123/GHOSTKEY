"use client";

import React, { useMemo, useState } from "react";
import Link from "next/link";
import { AnimatePresence, motion } from "framer-motion";
import {
  BookOpen,
  Check,
  ChevronDown,
  Copy,
  HelpCircle,
  Info,
  QrCode,
  Search,
  Server,
  Smartphone,
  X,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";

export default function DocsPage() {
  const { t, lang } = useSite();
  const isAr = lang === "ar";
  const [openIdx, setOpenIdx] = useState<number | null>(0);
  const [query, setQuery] = useState("");
  const [selfHostTab, setSelfHostTab] = useState<string>(t.docsPage.selfHostTabs[0].id);
  const [copiedSelfHost, setCopiedSelfHost] = useState(false);

  const activeSelfHostTab =
    t.docsPage.selfHostTabs.find((tab) => tab.id === selfHostTab) || t.docsPage.selfHostTabs[0];

  const copySelfHostCode = async () => {
    try {
      await navigator.clipboard.writeText(activeSelfHostTab.code);
      setCopiedSelfHost(true);
      setTimeout(() => setCopiedSelfHost(false), 1800);
    } catch {
      // ignore
    }
  };

  const filteredFaqs = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return t.docsPage.faqs;
    return t.docsPage.faqs.filter(
      (item) => item.q.toLowerCase().includes(q) || item.a.toLowerCase().includes(q)
    );
  }, [query, t.docsPage.faqs]);

  return (
    <div className="bg-cipher-grid">
      <section className="max-w-5xl mx-auto px-4 sm:px-6 py-14 space-y-12">
        <RevealBlock className="space-y-3">
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-surface border border-border text-xs font-bold text-accent">
            <BookOpen className="w-3.5 h-3.5" />
            <span>{t.docsPage.tag}</span>
          </div>
          <h1 className="text-3xl sm:text-4xl font-extrabold text-text">{t.docsPage.title}</h1>
          <p className="text-sm sm:text-base text-muted leading-relaxed max-w-2xl">
            {t.docsPage.sub}
          </p>
        </RevealBlock>

        {/* Quick Start */}
        <div className="space-y-4">
          <h2 className="text-xl font-extrabold text-text">{t.docsPage.quickStartTitle}</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            {t.docsPage.quickStartSteps.map((step, i) => (
              <SpotlightCard key={step.title} delay={i * 0.05} className="space-y-2">
                <div className="inline-flex items-center justify-center w-8 h-8 rounded-xl bg-accent text-white font-mono font-bold text-xs">
                  0{i + 1}
                </div>
                <h3 className="text-base font-extrabold text-text">{step.title}</h3>
                <p className="text-xs sm:text-sm text-muted leading-relaxed">{step.desc}</p>
              </SpotlightCard>
            ))}
          </div>
        </div>

        {/* One-Click Self-Hosted Relay Guide */}
        <RevealBlock
          id="self-host"
          className="scroll-mt-24 rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-6"
        >
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="space-y-2 max-w-2xl">
              <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-accent">
                <Server className="w-3.5 h-3.5" />
                <span>PHASE 2 · DEPLOY/</span>
              </div>
              <h2 className="text-xl sm:text-2xl font-extrabold text-text">
                {t.docsPage.selfHostTitle}
              </h2>
              <p className="text-xs sm:text-sm text-muted leading-relaxed">
                {t.docsPage.selfHostSub}
              </p>
            </div>
            <Link
              href="/relay/"
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold bg-bg border border-border hover:border-accent text-accent transition-colors"
            >
              <QrCode className="w-3.5 h-3.5" />
              <span>{t.nav.relay}</span>
            </Link>
          </div>

          {/* Deployment Stack Tabs */}
          <div className="flex flex-wrap gap-2">
            {t.docsPage.selfHostTabs.map((tab) => {
              const active = tab.id === activeSelfHostTab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setSelfHostTab(tab.id)}
                  className={`px-3.5 py-2 rounded-xl text-xs font-bold border transition-colors ${
                    active
                      ? "bg-accent text-white border-accent"
                      : "bg-bg border-border text-muted hover:text-text"
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>

          <div className="space-y-3">
            <p className="text-xs sm:text-sm text-muted leading-relaxed">
              {activeSelfHostTab.summary}
            </p>
            <div className="relative">
              <button
                type="button"
                onClick={copySelfHostCode}
                className="absolute top-3 end-3 inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-[11px] font-bold bg-[#16263A] hover:bg-[#1E3550] text-sky-200 border border-sky-400/25 transition-colors"
              >
                {copiedSelfHost ? (
                  <>
                    <Check className="w-3.5 h-3.5 text-ok" />
                    <span>{isAr ? "تم النسخ" : "Copied"}</span>
                  </>
                ) : (
                  <>
                    <Copy className="w-3.5 h-3.5" />
                    <span>{isAr ? "نسخ" : "Copy"}</span>
                  </>
                )}
              </button>
              <pre
                dir="ltr"
                className="rounded-2xl bg-[#08131E] text-sky-200 border border-[#253444] p-4 pe-24 font-mono text-xs overflow-x-auto leading-relaxed"
              >
                {activeSelfHostTab.code}
              </pre>
            </div>
          </div>

          {/* Scanning Startup QR Steps */}
          <div className="rounded-2xl bg-bg border border-border p-4 sm:p-5 space-y-2.5">
            <h3 className="text-sm font-extrabold text-text flex items-center gap-2">
              <QrCode className="w-4 h-4 text-owly-gold" />
              <span>{t.docsPage.selfHostScanTitle}</span>
            </h3>
            <ul className="space-y-1.5 text-xs sm:text-sm text-muted leading-relaxed">
              {t.docsPage.selfHostScanSteps.map((step) => (
                <li key={step}>{step}</li>
              ))}
            </ul>
          </div>
        </RevealBlock>

        {/* Ghost Relay Companion App Guide */}
        <RevealBlock
          id="ghost-relay"
          className="scroll-mt-24 rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-6"
        >
          <div className="space-y-2">
            <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-ok">
              <Smartphone className="w-3.5 h-3.5" />
              <span>PHASE 4 · COM.GHOSTKEY.RELAY</span>
            </div>
            <h2 className="text-xl sm:text-2xl font-extrabold text-text">
              {t.docsPage.ghostRelayGuideTitle}
            </h2>
            <p className="text-xs sm:text-sm text-muted leading-relaxed">
              {t.docsPage.ghostRelayGuideSub}
            </p>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {t.docsPage.ghostRelayModes.map((mode) => (
              <div key={mode.title} className="rounded-2xl bg-bg border border-border p-5 space-y-2">
                <h3 className="text-sm sm:text-base font-extrabold text-text">{mode.title}</h3>
                <p className="text-xs sm:text-sm text-muted leading-relaxed">{mode.desc}</p>
              </div>
            ))}
          </div>

          <div className="rounded-2xl bg-bg border border-border p-5 space-y-2.5">
            <h3 className="text-sm font-extrabold text-text">{t.docsPage.ghostRelayFlowTitle}</h3>
            <ul className="space-y-2 text-xs sm:text-sm text-muted leading-relaxed">
              {t.docsPage.ghostRelayFlowPoints.map((pt) => (
                <li key={pt} className="flex items-start gap-2">
                  <span className="mt-1.5 w-1.5 h-1.5 rounded-full bg-ok shrink-0" />
                  <span>{pt}</span>
                </li>
              ))}
            </ul>
          </div>
        </RevealBlock>

        {/* Phase 3 Briar-Style Direct P2P Feasibility Study Note */}
        <RevealBlock
          id="p2p-study"
          className="scroll-mt-24 rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-4"
        >
          <div className="flex items-center gap-2 text-text">
            <Info className="w-5 h-5 text-owly-gold shrink-0" />
            <h2 className="text-lg sm:text-xl font-extrabold">{t.docsPage.p2pStudyTitle}</h2>
          </div>
          <p className="text-xs sm:text-sm text-muted leading-relaxed">{t.docsPage.p2pStudyBody}</p>
          <ul className="space-y-2 text-xs sm:text-sm text-muted leading-relaxed">
            {t.docsPage.p2pStudyPoints.map((pt) => (
              <li key={pt} className="flex items-start gap-2">
                <span className="mt-1.5 w-1.5 h-1.5 rounded-full bg-owly-gold shrink-0" />
                <span>{pt}</span>
              </li>
            ))}
          </ul>
        </RevealBlock>

        {/* Interactive FAQ Accordion with Live Search */}
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="text-xl font-extrabold text-text flex items-center gap-2">
              <HelpCircle className="w-5 h-5 text-accent" />
              <span>{t.docsPage.faqTitle}</span>
            </h2>

            <div className="relative w-full sm:w-72">
              <Search className="w-4 h-4 text-muted absolute top-1/2 -translate-y-1/2 start-3.5 pointer-events-none" />
              <input
                type="text"
                value={query}
                onChange={(e) => {
                  setQuery(e.target.value);
                  setOpenIdx(0);
                }}
                placeholder={isAr ? "ابحث في الأسئلة..." : "Search FAQ..."}
                className="w-full ps-9 pe-8 py-2 rounded-xl bg-surface border border-border text-xs sm:text-sm text-text focus:outline-none focus:border-accent"
              />
              {query && (
                <button
                  type="button"
                  onClick={() => setQuery("")}
                  aria-label={isAr ? "مسح البحث" : "Clear search"}
                  className="absolute top-1/2 -translate-y-1/2 end-2.5 text-muted hover:text-text"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>
          </div>

          {filteredFaqs.length === 0 ? (
            <div className="rounded-2xl bg-surface border border-border p-6 text-center text-xs sm:text-sm text-muted">
              {isAr
                ? "لا توجد نتائج مطابقة لبحثك."
                : "No matching questions found for your search."}
            </div>
          ) : (
            <div className="space-y-3">
              {filteredFaqs.map((item, idx) => {
                const isOpen = openIdx === idx;
                return (
                  <div
                    key={item.q}
                    className="rounded-2xl bg-surface border border-border overflow-hidden"
                  >
                    <button
                      type="button"
                      aria-expanded={isOpen}
                      onClick={() => setOpenIdx(isOpen ? null : idx)}
                      className="w-full px-5 py-4 flex items-center justify-between gap-4 text-start font-bold text-sm text-text hover:text-accent transition-colors"
                    >
                      <span>{item.q}</span>
                      <motion.span
                        animate={{ rotate: isOpen ? 180 : 0 }}
                        transition={{ duration: 0.25 }}
                        className="shrink-0 text-muted"
                      >
                        <ChevronDown className="w-4 h-4" />
                      </motion.span>
                    </button>

                    <AnimatePresence initial={false}>
                      {isOpen && (
                        <motion.div
                          initial={{ height: 0, opacity: 0 }}
                          animate={{ height: "auto", opacity: 1 }}
                          exit={{ height: 0, opacity: 0 }}
                          transition={{ duration: 0.25, ease: "easeInOut" }}
                          className="overflow-hidden"
                        >
                          <div className="px-5 pb-4 text-xs sm:text-sm text-muted leading-relaxed border-t border-border/50 pt-3">
                            {item.a}
                          </div>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
