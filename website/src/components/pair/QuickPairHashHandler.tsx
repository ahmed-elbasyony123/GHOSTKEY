"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { AnimatePresence, motion } from "framer-motion";
import QRCode from "qrcode";
import { Check, Copy, Download, ExternalLink, Shield, X } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import { buildAppPairLink, extractQuickPairCode } from "@/lib/quickPair";

export function QuickPairHashHandler() {
  const { t, setOwlyMood } = useSite();
  const [pairCode, setPairCode] = useState<string | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState<string>("");
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    const parseHash = () => {
      const hash = window.location.hash || "";
      if (!hash.toLowerCase().includes("pair=")) return;
      const code = extractQuickPairCode(hash);
      if (code) {
        setPairCode(code);
        setOwlyMood("CURIOUS");
        try {
          window.history.replaceState(null, "", window.location.pathname + window.location.search);
        } catch { /* ignore */ }
      }
    };

    parseHash();
    window.addEventListener("hashchange", parseHash);
    return () => window.removeEventListener("hashchange", parseHash);
  }, [setOwlyMood]);

  useEffect(() => {
    if (!pairCode) {
      setQrDataUrl("");
      return;
    }
    QRCode.toDataURL(buildAppPairLink(pairCode), {
      margin: 1,
      width: 140,
      color: { dark: "#08131E", light: "#FFFFFF" },
    })
      .then((url) => setQrDataUrl(url.startsWith("data:image/png;base64,") ? url : ""))
      .catch(() => setQrDataUrl(""));
  }, [pairCode]);

  useEffect(() => {
    if (!pairCode) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setPairCode(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [pairCode]);

  const handleCopy = async () => {
    if (!pairCode) return;
    try {
      await navigator.clipboard.writeText(pairCode);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore
    }
  };

  return (
    <AnimatePresence>
      {pairCode && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={() => setPairCode(null)}
          className="fixed inset-0 z-[90] bg-black/70 backdrop-blur-md flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <motion.div
            initial={{ scale: 0.9, y: 24, opacity: 0 }}
            animate={{ scale: 1, y: 0, opacity: 1 }}
            exit={{ scale: 0.92, y: 16, opacity: 0 }}
            transition={{ type: "spring", stiffness: 280, damping: 24 }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-lg rounded-3xl bg-bg border border-border shadow-2xl overflow-hidden"
          >
            <div className="p-6 sm:p-7 space-y-5">
              <div className="flex items-start justify-between gap-4">
                <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-bold bg-accent-soft text-accent">
                  <Shield className="w-3.5 h-3.5" />
                  <span>{t.pairModal.badge}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setPairCode(null)}
                  className="p-1.5 rounded-full bg-surface border border-border text-muted hover:text-text"
                  aria-label={t.pairModal.dismiss}
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              <div className="flex flex-col sm:flex-row items-center gap-4">
                <OwlyGuardian mood="CURIOUS" size={112} interactive={false} />
                <div className="space-y-1.5 text-center sm:text-start">
                  <h2 className="text-xl font-extrabold text-text">{t.pairModal.title}</h2>
                  <p className="text-xs text-muted leading-relaxed">{t.pairModal.subtitle}</p>
                </div>
              </div>

              <div className="rounded-2xl bg-surface border border-border p-4 flex flex-col sm:flex-row items-center justify-between gap-4">
                <div className="space-y-1.5 text-center sm:text-start">
                  <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                    {t.pairModal.codeLabel}
                  </div>
                  <div
                    dir="ltr"
                    className="text-2xl font-mono font-extrabold tracking-widest text-accent"
                  >
                    {pairCode}
                  </div>
                  <button
                    type="button"
                    onClick={handleCopy}
                    className="inline-flex items-center gap-1.5 text-xs font-semibold text-text hover:text-accent"
                  >
                    {copied ? <Check className="w-3.5 h-3.5 text-ok" /> : <Copy className="w-3.5 h-3.5" />}
                    <span>{copied ? t.pairModal.copied : t.pairModal.copyCode}</span>
                  </button>
                </div>

                {qrDataUrl && (
                  <div className="p-2 bg-white rounded-xl border border-border shrink-0">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={qrDataUrl}
                      alt={t.pairModal.codeLabel}
                      width={140}
                      height={140}
                      className="block rounded-md"
                    />
                  </div>
                )}
              </div>

              <div className="flex flex-col sm:flex-row gap-2.5">
                <a
                  href={buildAppPairLink(pairCode)}
                  className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white transition-colors"
                >
                  <ExternalLink className="w-4 h-4" />
                  <span>{t.pairModal.openApp}</span>
                </a>
                <Link
                  href="/download/"
                  onClick={() => setPairCode(null)}
                  className="inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text transition-colors"
                >
                  <Download className="w-4 h-4 text-accent" />
                  <span>{t.pairModal.downloadBtn}</span>
                </Link>
              </div>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
