"use client";

import React, { useEffect, useState } from "react";
import QRCode from "qrcode";
import { motion } from "framer-motion";
import { Check, Copy, ExternalLink, Lock, QrCode, Sparkles } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { buildAppPairLink, buildWebPairLink, extractQuickPairCode } from "@/lib/quickPair";

export default function PairPage() {
  const { t } = useSite();
  const [rawInput, setRawInput] = useState("");
  const [qrDataUrl, setQrDataUrl] = useState("");
  const [copiedWeb, setCopiedWeb] = useState(false);

  const hasInput = rawInput.trim().length > 0;
  const validCode = extractQuickPairCode(rawInput);

  useEffect(() => {
    if (!validCode) {
      setQrDataUrl("");
      return;
    }
    QRCode.toDataURL(buildAppPairLink(validCode), {
      margin: 1,
      width: 176,
      color: { dark: "#08131E", light: "#FFFFFF" },
    })
      .then((url) => setQrDataUrl(url.startsWith("data:image/png;base64,") ? url : ""))
      .catch(() => setQrDataUrl(""));
  }, [validCode]);

  const copyWebLink = async () => {
    if (!validCode) return;
    try {
      await navigator.clipboard.writeText(buildWebPairLink(validCode));
      setCopiedWeb(true);
      setTimeout(() => setCopiedWeb(false), 1800);
    } catch {
      // ignore
    }
  };

  return (
    <div className="bg-cipher-grid">
      <section className="max-w-6xl mx-auto px-4 sm:px-6 py-14 space-y-12">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
          <RevealBlock className="lg:col-span-8 space-y-3">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-surface border border-border text-xs font-bold text-accent">
              <QrCode className="w-3.5 h-3.5" />
              <span>{t.pairPage.tag}</span>
            </div>
            <h1 className="text-3xl sm:text-4xl font-extrabold text-text">
              {t.pairPage.title}
            </h1>
            <p className="text-sm sm:text-base text-muted leading-relaxed max-w-2xl">
              {t.pairPage.sub}
            </p>
          </RevealBlock>
          <div className="lg:col-span-4 flex justify-center">
            <OwlyGuardian mood="CURIOUS" size={185} interactive />
          </div>
        </div>

        {/* Interactive Quick Pair Inspector */}
        <SpotlightCard className="p-6 sm:p-8 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-xl font-extrabold text-text">{t.pairPage.toolTitle}</h2>
              <p className="text-xs sm:text-sm text-muted mt-1">{t.pairPage.toolDesc}</p>
            </div>
            <button
              type="button"
              onClick={() => setRawInput("7K9MP-X4Q2Z")}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-bold bg-bg border border-border hover:border-accent text-accent"
            >
              <Sparkles className="w-3.5 h-3.5" />
              <span>{t.pairPage.sampleBtn}</span>
            </button>
          </div>

          <input
            type="text"
            dir="ltr"
            value={rawInput}
            onChange={(e) => setRawInput(e.target.value)}
            placeholder={t.pairPage.inputPlaceholder}
            className="w-full px-4 py-3.5 rounded-2xl bg-bg border border-border font-mono text-sm text-text focus:outline-none focus:border-accent"
          />

          {!hasInput ? null : !validCode ? (
            <div className="rounded-2xl bg-danger/10 border border-danger/30 px-4 py-3 text-xs font-semibold text-danger">
              {t.pairPage.invalidCode}
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-12 gap-6 items-center rounded-2xl bg-bg border border-border p-5">
              <div className="md:col-span-8 space-y-4">
                <div>
                  <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                    {t.pairModal.codeLabel}
                  </div>
                  <div
                    dir="ltr"
                    className="text-3xl font-mono font-extrabold tracking-widest text-accent mt-1"
                  >
                    {validCode}
                  </div>
                </div>

                <div className="flex flex-wrap gap-3">
                  <motion.a
                    whileHover={{ scale: 1.02 }}
                    whileTap={{ scale: 0.97 }}
                    href={buildAppPairLink(validCode)}
                    className="inline-flex items-center gap-2 px-5 py-3 rounded-xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white"
                  >
                    <ExternalLink className="w-4 h-4" />
                    <span>{t.pairPage.openAppBtn}</span>
                  </motion.a>
                  <button
                    type="button"
                    onClick={copyWebLink}
                    className="inline-flex items-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text"
                  >
                    {copiedWeb ? <Check className="w-4 h-4 text-ok" /> : <Copy className="w-4 h-4" />}
                    <span>{copiedWeb ? t.pairModal.copied : t.pairPage.copyWebLinkBtn}</span>
                  </button>
                </div>
              </div>

              <div className="md:col-span-4 flex flex-col items-center gap-2">
                {qrDataUrl && (
                  <div className="p-3 bg-white rounded-2xl border border-border shadow-sm">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={qrDataUrl}
                      alt={t.pairPage.qrCaption}
                      width={176}
                      height={176}
                      className="block rounded-lg"
                    />
                  </div>
                )}
                <span className="text-[11px] text-muted text-center">{t.pairPage.qrCaption}</span>
              </div>
            </div>
          )}
        </SpotlightCard>

        {/* Zero-Knowledge URL Fragment Split Visual */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-5">
          <h2 className="text-xl font-extrabold text-text flex items-center gap-2">
            <Lock className="w-5 h-5 text-owly-gold" />
            <span>{t.pairPage.splitTitle}</span>
          </h2>

          <div
            dir="ltr"
            className="rounded-2xl bg-[#08131E] border border-[#253444] p-4 sm:p-5 font-mono text-xs sm:text-sm flex flex-col sm:flex-row items-stretch sm:items-center gap-3"
          >
            <div className="flex-1 rounded-xl bg-sky-500/10 border border-sky-400/30 p-3">
              <div className="text-sky-300 font-bold">https://www.owly.software/</div>
              <div className="text-[11px] text-sky-200/70 mt-1">{t.pairPage.splitUrlServer}</div>
            </div>
            <div className="text-center font-extrabold text-[#F5A623] px-1">||</div>
            <div className="flex-1 rounded-xl bg-amber-500/15 border border-amber-400/50 p-3">
              <div className="text-[#F5A623] font-bold">#pair={validCode || "XXXXX-XXXXX"}</div>
              <div className="text-[11px] text-amber-200/80 mt-1">{t.pairPage.splitUrlClient}</div>
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-2">
            {t.pairPage.howSteps.map((st) => (
              <div key={st.title} className="rounded-2xl bg-bg border border-border p-4 space-y-1.5">
                <div className="font-bold text-sm text-text">{st.title}</div>
                <p className="text-xs text-muted leading-relaxed">{st.desc}</p>
              </div>
            ))}
          </div>
        </RevealBlock>
      </section>
    </div>
  );
}
