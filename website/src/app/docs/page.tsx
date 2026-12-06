"use client";

import React, { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { BookOpen, ChevronDown, HelpCircle } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";

export default function DocsPage() {
  const { t } = useSite();
  const [openIdx, setOpenIdx] = useState<number | null>(0);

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

        {/* Interactive FAQ Accordion */}
        <div className="space-y-4">
          <h2 className="text-xl font-extrabold text-text flex items-center gap-2">
            <HelpCircle className="w-5 h-5 text-accent" />
            <span>{t.docsPage.faqTitle}</span>
          </h2>

          <div className="space-y-3">
            {t.docsPage.faqs.map((item, idx) => {
              const isOpen = openIdx === idx;
              return (
                <div
                  key={item.q}
                  className="rounded-2xl bg-surface border border-border overflow-hidden"
                >
                  <button
                    type="button"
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
        </div>
      </section>
    </div>
  );
}
