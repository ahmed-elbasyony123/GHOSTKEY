"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { AnimatePresence, motion } from "framer-motion";
import QRCode from "qrcode";
import {
  Check,
  Copy,
  Download,
  ExternalLink,
  Globe,
  Laptop,
  Server,
  Shield,
  ShieldAlert,
  Tag,
  X,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import {
  buildRelayDeepLink,
  parseLocationRelay,
  type ImportedRelayConfig,
} from "@/lib/relayLink";

export function RelayImportHashHandler() {
  const { t, setOwlyMood } = useSite();
  const pathname = usePathname() || "/";
  const [relayConfig, setRelayConfig] = useState<ImportedRelayConfig | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState<string>("");
  const [copiedTarget, setCopiedTarget] = useState<"url" | "deep" | null>(null);

  const isRelayRoute = pathname.startsWith("/relay");

  useEffect(() => {
    const parseCurrent = () => {
      const hash = window.location.hash || "";
      const search = window.location.search || "";
      const hasRelayParam =
        hash.toLowerCase().includes("relay=") || search.toLowerCase().includes("relay=");
      if (!hasRelayParam) return;
      const parsed = parseLocationRelay(hash, search);
      if (parsed) {
        setRelayConfig(parsed);
        setOwlyMood("CURIOUS");
        try {
          window.history.replaceState(null, "", window.location.pathname);
        } catch { /* ignore */ }
      }
    };

    parseCurrent();
    window.addEventListener("hashchange", parseCurrent);
    return () => window.removeEventListener("hashchange", parseCurrent);
  }, [setOwlyMood]);

  const deepLink = relayConfig
    ? buildRelayDeepLink(relayConfig.primaryUrl, relayConfig.backupUrl, relayConfig.label)
    : null;

  useEffect(() => {
    if (!deepLink || isRelayRoute) {
      setQrDataUrl("");
      return;
    }
    QRCode.toDataURL(deepLink, {
      margin: 1,
      width: 156,
      color: { dark: "#08131E", light: "#FFFFFF" },
    })
      .then((url) => setQrDataUrl(url.startsWith("data:image/png;base64,") ? url : ""))
      .catch(() => setQrDataUrl(""));
  }, [deepLink, isRelayRoute]);

  useEffect(() => {
    if (!relayConfig || isRelayRoute) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setRelayConfig(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [relayConfig, isRelayRoute]);

  const copyText = async (value: string, target: "url" | "deep") => {
    try {
      await navigator.clipboard.writeText(value);
      setCopiedTarget(target);
      setTimeout(() => setCopiedTarget(null), 1800);
    } catch {
      // ignore
    }
  };

  const safeDeepLink = deepLink && deepLink.startsWith("ghostkey://relay?") ? deepLink : null;
  const showModal = Boolean(relayConfig && safeDeepLink && !isRelayRoute);

  return (
    <AnimatePresence>
      {showModal && relayConfig && safeDeepLink && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={() => setRelayConfig(null)}
          className="fixed inset-0 z-[92] bg-black/75 backdrop-blur-md flex items-center justify-center p-4 overflow-y-auto"
          role="dialog"
          aria-modal="true"
        >
          <motion.div
            initial={{ scale: 0.92, y: 24, opacity: 0 }}
            animate={{ scale: 1, y: 0, opacity: 1 }}
            exit={{ scale: 0.94, y: 16, opacity: 0 }}
            transition={{ type: "spring", stiffness: 280, damping: 24 }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-xl rounded-3xl bg-bg border border-border shadow-2xl overflow-hidden my-auto"
          >
            <div className="p-6 sm:p-7 space-y-5">
              <div className="flex items-start justify-between gap-4">
                <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-bold bg-accent-soft text-accent">
                  <Shield className="w-3.5 h-3.5" />
                  <span>{t.relayModal.badge}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setRelayConfig(null)}
                  className="p-1.5 rounded-full bg-surface border border-border text-muted hover:text-text"
                  aria-label={t.relayModal.dismiss}
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              <div className="flex flex-col sm:flex-row items-center gap-4">
                <OwlyGuardian mood="CURIOUS" size={104} interactive={false} />
                <div className="space-y-1.5 text-center sm:text-start">
                  <h2 className="text-xl font-extrabold text-text">{t.relayModal.title}</h2>
                  <p className="text-xs text-muted leading-relaxed">{t.relayModal.subtitle}</p>
                </div>
              </div>

              {/* Endpoint & QR Card */}
              <div className="rounded-2xl bg-surface border border-border p-4 flex flex-col sm:flex-row items-center justify-between gap-4">
                <div className="space-y-2.5 min-w-0 flex-1 w-full">
                  <div className="flex flex-wrap items-center gap-2">
                    <span
                      className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                        relayConfig.transportKind === "onion"
                          ? "bg-ok/15 text-ok"
                          : relayConfig.transportKind === "https"
                            ? "bg-accent-soft text-accent"
                            : "bg-warn/15 text-warn"
                      }`}
                    >
                      {relayConfig.transportKind === "onion" ? (
                        <Server className="w-3 h-3" />
                      ) : relayConfig.transportKind === "https" ? (
                        <Globe className="w-3 h-3" />
                      ) : (
                        <Laptop className="w-3 h-3" />
                      )}
                      <span>
                        {relayConfig.transportKind === "onion"
                          ? t.relayModal.transportOnion
                          : relayConfig.transportKind === "https"
                            ? t.relayModal.transportHttps
                            : t.relayModal.transportLoopback}
                      </span>
                    </span>

                    {relayConfig.label && (
                      <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-bg border border-border text-text">
                        <Tag className="w-3 h-3 text-owly-gold" />
                        <span>{relayConfig.label}</span>
                      </span>
                    )}
                  </div>

                  <div>
                    <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                      {t.relayModal.primaryLabel}
                    </div>
                    <div
                      dir="ltr"
                      className="mt-0.5 font-mono text-xs font-bold text-accent break-all bg-bg rounded-xl border border-border px-3 py-2"
                    >
                      {relayConfig.primaryUrl}
                    </div>
                  </div>

                  {relayConfig.backupUrl && (
                    <div>
                      <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                        {t.relayModal.backupLabel}
                      </div>
                      <div
                        dir="ltr"
                        className="mt-0.5 font-mono text-[11px] text-text/85 break-all bg-bg rounded-xl border border-border px-3 py-1.5"
                      >
                        {relayConfig.backupUrl}
                      </div>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2 pt-0.5">
                    <button
                      type="button"
                      onClick={() => copyText(relayConfig.primaryUrl, "url")}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold bg-bg border border-border hover:border-accent text-text transition-colors"
                    >
                      {copiedTarget === "url" ? (
                        <Check className="w-3.5 h-3.5 text-ok" />
                      ) : (
                        <Copy className="w-3.5 h-3.5" />
                      )}
                      <span>
                        {copiedTarget === "url" ? t.relayModal.copied : t.relayModal.copyUrl}
                      </span>
                    </button>

                    <button
                      type="button"
                      onClick={() => copyText(safeDeepLink, "deep")}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold bg-bg border border-border hover:border-accent text-text transition-colors"
                    >
                      {copiedTarget === "deep" ? (
                        <Check className="w-3.5 h-3.5 text-ok" />
                      ) : (
                        <Copy className="w-3.5 h-3.5" />
                      )}
                      <span>
                        {copiedTarget === "deep" ? t.relayModal.copied : t.relayModal.copyDeepLink}
                      </span>
                    </button>
                  </div>
                </div>

                {qrDataUrl && (
                  <div className="flex flex-col items-center gap-1.5 shrink-0">
                    <div className="p-2.5 bg-white rounded-2xl border border-border shadow-sm">
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={qrDataUrl}
                        alt={t.relayModal.qrCaption}
                        width={156}
                        height={156}
                        className="block rounded-lg"
                      />
                    </div>
                    <span className="text-[10px] text-muted text-center max-w-[150px]">
                      {t.relayModal.qrCaption}
                    </span>
                  </div>
                )}
              </div>

              {/* Zero-Trust Relay Notice */}
              <div className="rounded-2xl bg-warn/10 border border-warn/30 p-3.5 flex items-start gap-2.5 text-xs">
                <ShieldAlert className="w-4 h-4 text-owly-gold shrink-0 mt-0.5" />
                <div className="space-y-1">
                  <div className="font-bold text-text">{t.relayModal.trustNoticeTitle}</div>
                  <p className="text-muted leading-relaxed">{t.relayModal.trustNoticeBody}</p>
                </div>
              </div>

              <div className="flex flex-col sm:flex-row gap-2.5">
                <a
                  href={safeDeepLink}
                  className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white transition-colors"
                >
                  <ExternalLink className="w-4 h-4" />
                  <span>{t.relayModal.openApp}</span>
                </a>
                <Link
                  href="/download/"
                  onClick={() => setRelayConfig(null)}
                  className="inline-flex items-center justify-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text transition-colors"
                >
                  <Download className="w-4 h-4 text-accent" />
                  <span>{t.relayModal.downloadBtn}</span>
                </Link>
              </div>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
