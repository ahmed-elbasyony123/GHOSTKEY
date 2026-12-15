"use client";

import React from "react";
import { CheckCircle2, Lock, Network, Shield, ShieldAlert, Sparkles } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { MeshRadar } from "@/components/labs/MeshRadar";
import { UnifiedSecurityStage } from "@/components/labs/UnifiedSecurityStage";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { ComparisonMatrix } from "@/components/showcase/ComparisonMatrix";

export default function SecurityPage() {
  const { t } = useSite();

  return (
    <div className="bg-cipher-grid">
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-14 space-y-12">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
          <RevealBlock className="lg:col-span-8 space-y-3">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-surface border border-border text-xs font-bold text-accent">
              <Shield className="w-3.5 h-3.5" />
              <span>{t.securityPage.tag}</span>
            </div>
            <h1 className="text-3xl sm:text-4xl font-extrabold text-text">
              {t.securityPage.title}
            </h1>
            <p className="text-sm sm:text-base text-muted leading-relaxed max-w-2xl">
              {t.securityPage.sub}
            </p>
          </RevealBlock>
          <div className="lg:col-span-4 flex justify-center">
            <OwlyGuardian mood="VERIFIED" size={190} interactive />
          </div>
        </div>

        {/* Four Pillars */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {t.securityPage.pillars.map((pillar, idx) => (
            <SpotlightCard key={pillar.title} delay={idx * 0.06} className="space-y-4">
              <div className="flex items-start gap-2.5">
                <div className="w-9 h-9 mt-0.5 shrink-0 rounded-xl bg-accent-soft text-accent flex items-center justify-center">
                  {idx === 0 ? (
                    <Network className="w-4 h-4" />
                  ) : idx === 1 ? (
                    <CheckCircle2 className="w-4 h-4" />
                  ) : idx === 2 ? (
                    <Shield className="w-4 h-4" />
                  ) : (
                    <Lock className="w-4 h-4" />
                  )}
                </div>
                <h2 className="text-base sm:text-lg font-extrabold text-text">{pillar.title}</h2>
              </div>
              <ul className="space-y-2.5 text-xs sm:text-sm text-muted leading-relaxed">
                {pillar.points.map((pt) => (
                  <li key={pt} className="flex items-start gap-2">
                    <span className="mt-1.5 w-1.5 h-1.5 rounded-full bg-accent shrink-0" />
                    <span>{pt}</span>
                  </li>
                ))}
              </ul>
            </SpotlightCard>
          ))}
        </div>

        {/* Off-Grid Mesh Radar */}
        <RevealBlock>
          <MeshRadar />
        </RevealBlock>

        {/* Poisoned / Untrusted Relay Threat Model (Phase 1 Zero-Trust Mitigations) */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-5">
          <div className="space-y-2">
            <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-bg border border-border text-xs font-bold text-owly-gold">
              <ShieldAlert className="w-3.5 h-3.5" />
              <span>{t.securityPage.poisonedSection.tag}</span>
            </div>
            <h2 className="text-xl sm:text-2xl font-extrabold text-text">
              {t.securityPage.poisonedSection.title}
            </h2>
            <p className="text-xs sm:text-sm text-muted leading-relaxed max-w-3xl">
              {t.securityPage.poisonedSection.sub}
            </p>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-start border-collapse text-xs sm:text-sm">
              <thead>
                <tr className="border-b border-border text-muted">
                  {t.securityPage.poisonedSection.headers.map((h) => (
                    <th key={h} className="py-3 px-4 text-start font-bold">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {t.securityPage.poisonedSection.rows.map((row) => (
                  <tr key={row[0]} className="border-b border-border/60 last:border-b-0 align-top">
                    <td className="py-3.5 px-4 font-bold text-text min-w-[210px]">{row[0]}</td>
                    <td className="py-3.5 px-4 text-muted min-w-[220px] leading-relaxed">{row[1]}</td>
                    <td className="py-3.5 px-4 text-text/90 min-w-[260px] leading-relaxed">{row[2]}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </RevealBlock>

        {/* Transparent Comparison Matrix */}
        <RevealBlock>
          <ComparisonMatrix />
        </RevealBlock>

        {/* Audit & Threat Model Table */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-4">
          <div className="flex items-center gap-2 text-text">
            <ShieldAlert className="w-5 h-5 text-owly-gold" />
            <h2 className="text-xl font-extrabold">{t.securityPage.auditTitle}</h2>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-start border-collapse text-xs sm:text-sm">
              <thead>
                <tr className="border-b border-border text-muted">
                  {t.securityPage.auditHeaders.map((h) => (
                    <th key={h} className="py-3 px-4 text-start font-bold">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {t.securityPage.auditRows.map((row) => (
                  <tr key={row[0]} className="border-b border-border/60 last:border-b-0">
                    <td className="py-3.5 px-4 font-bold text-text">{row[0]}</td>
                    <td className="py-3.5 px-4">
                      <span className="inline-flex px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-accent-soft text-accent">
                        {row[1]}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 text-muted">{row[2]}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </RevealBlock>
      </section>

      {/* UNIFIED INTERACTIVE SECURITY STAGE */}
      <section id="interactive-lab" className="max-w-7xl mx-auto px-4 sm:px-6 pb-20 space-y-8">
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
    </div>
  );
}
