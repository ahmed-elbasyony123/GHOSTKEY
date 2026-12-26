"use client";

import React, { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import QRCode from "qrcode";
import { motion } from "framer-motion";
import {
  Check,
  Copy,
  Download,
  ExternalLink,
  Globe,
  Laptop,
  Lock,
  QrCode,
  Server,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  Tag,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import {
  buildRelayDeepLink,
  buildRelayWebLink,
  parseLocationRelay,
  parseRelayInput,
  type ImportedRelayConfig,
} from "@/lib/relayLink";

const EXAMPLE_ONION = "http://vww6ybal4bd7szmgncyruucpgfkqahzddi37ktceo3ah7ngmcopnpyyd.onion";
const EXAMPLE_BACKUP = "http://2gzyxa5ihm7nsggfxnu52rck2vv4rvmdlkiu3zzui5du4xyclen53wid.onion";

export default function RelayPage() {
  const { t, setOwlyMood } = useSite();
  const [rawInput, setRawInput] = useState("");
  const [backupInput, setBackupInput] = useState("");
  const [labelInput, setLabelInput] = useState("");
  const [qrDataUrl, setQrDataUrl] = useState("");
  const [copiedTarget, setCopiedTarget] = useState<"url" | "deep" | "web" | null>(null);

  // Read #relay=... or ?relay=... strictly client-side on load / hashchange
  useEffect(() => {
    const syncFromLocation = () => {
      const parsed = parseLocationRelay(window.location.hash || "", window.location.search || "");
      if (!parsed) return;
      setRawInput(parsed.primaryUrl);
      setBackupInput(parsed.backupUrl || "");
      setLabelInput(parsed.label || "");
      setOwlyMood("CURIOUS");
      try {
        window.history.replaceState(null, "", window.location.pathname);
      } catch { /* ignore */ }
    };
    syncFromLocation();
    window.addEventListener("hashchange", syncFromLocation);
    return () => window.removeEventListener("hashchange", syncFromLocation);
  }, [setOwlyMood]);

  const parsedPrimary = useMemo(() => parseRelayInput(rawInput), [rawInput]);

  const effectiveConfig: ImportedRelayConfig | null = useMemo(() => {
    if (!parsedPrimary) return null;
    const effectiveBackup = backupInput.trim() || parsedPrimary.backupUrl || "";
    const effectiveLabel = labelInput.trim() || parsedPrimary.label || "";
    const deep = buildRelayDeepLink(parsedPrimary.primaryUrl, effectiveBackup || null, effectiveLabel || null);
    if (!deep) return null;
    return parseRelayInput(deep);
  }, [parsedPrimary, backupInput, labelInput]);

  const deepLink = useMemo(() => {
    if (!effectiveConfig) return null;
    const link = buildRelayDeepLink(
      effectiveConfig.primaryUrl,
      effectiveConfig.backupUrl,
      effectiveConfig.label
    );
    return link && link.startsWith("ghostkey://relay?") ? link : null;
  }, [effectiveConfig]);

  const webLink = useMemo(() => {
    if (!effectiveConfig) return null;
    const link = buildRelayWebLink(
      effectiveConfig.primaryUrl,
      effectiveConfig.backupUrl,
      effectiveConfig.label
    );
    return link && link.startsWith("https://www.owly.software/#relay=") ? link : null;
  }, [effectiveConfig]);

  useEffect(() => {
    if (!deepLink) {
      setQrDataUrl("");
      return;
    }
    QRCode.toDataURL(deepLink, {
      margin: 1,
      width: 192,
      color: { dark: "#08131E", light: "#FFFFFF" },
    })
      .then((url) => setQrDataUrl(url.startsWith("data:image/png;base64,") ? url : ""))
      .catch(() => setQrDataUrl(""));
  }, [deepLink]);

  const copyValue = async (value: string, target: "url" | "deep" | "web") => {
    try {
      await navigator.clipboard.writeText(value);
      setCopiedTarget(target);
      setTimeout(() => setCopiedTarget(null), 1800);
    } catch {
      // ignore
    }
  };

  const loadExample = () => {
    setRawInput(EXAMPLE_ONION);
    setBackupInput(EXAMPLE_BACKUP);
    setLabelInput("Home Ghost Relay");
    setOwlyMood("CURIOUS");
  };

  const hasPrimaryInput = rawInput.trim().length > 0;
  const hasInvalidBackup = Boolean(parsedPrimary && backupInput.trim().length > 0 && !effectiveConfig);

  return (
    <div className="bg-cipher-grid">
      <section className="max-w-6xl mx-auto px-4 sm:px-6 py-14 space-y-12">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
          <RevealBlock className="lg:col-span-8 space-y-3">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-surface border border-border text-xs font-bold text-accent">
              <Server className="w-3.5 h-3.5" />
              <span>{t.relayPage.tag}</span>
            </div>
            <h1 className="text-3xl sm:text-4xl font-extrabold text-text">{t.relayPage.title}</h1>
            <p className="text-sm sm:text-base text-muted leading-relaxed max-w-2xl">
              {t.relayPage.sub}
            </p>
          </RevealBlock>
          <div className="lg:col-span-4 flex justify-center">
            <OwlyGuardian mood={effectiveConfig ? "VERIFIED" : "CURIOUS"} size={185} interactive />
          </div>
        </div>

        {/* Interactive One-Tap Relay Import Inspector & QR Builder */}
        <SpotlightCard className="p-6 sm:p-8 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-xl font-extrabold text-text">{t.relayPage.toolTitle}</h2>
              <p className="text-xs sm:text-sm text-muted mt-1">{t.relayPage.toolDesc}</p>
            </div>
            <button
              type="button"
              onClick={loadExample}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-bold bg-bg border border-border hover:border-accent text-accent"
            >
              <Sparkles className="w-3.5 h-3.5" />
              <span>{t.relayPage.sampleBtn}</span>
            </button>
          </div>

          <div className="space-y-3">
            <input
              type="text"
              dir="ltr"
              value={rawInput}
              onChange={(e) => setRawInput(e.target.value)}
              placeholder={t.relayPage.primaryPlaceholder}
              className="w-full px-4 py-3.5 rounded-2xl bg-bg border border-border font-mono text-xs sm:text-sm text-text focus:outline-none focus:border-accent"
            />

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <input
                type="text"
                dir="ltr"
                value={backupInput}
                onChange={(e) => setBackupInput(e.target.value)}
                placeholder={t.relayPage.backupPlaceholder}
                className="w-full px-4 py-2.5 rounded-2xl bg-bg border border-border font-mono text-xs text-text focus:outline-none focus:border-accent"
              />
              <input
                type="text"
                value={labelInput}
                onChange={(e) => setLabelInput(e.target.value)}
                maxLength={48}
                placeholder={t.relayPage.labelPlaceholder}
                className="w-full px-4 py-2.5 rounded-2xl bg-bg border border-border text-xs sm:text-sm text-text focus:outline-none focus:border-accent"
              />
            </div>
          </div>

          {hasPrimaryInput && (!effectiveConfig || hasInvalidBackup) ? (
            <div className="rounded-2xl bg-danger/10 border border-danger/30 px-4 py-3 text-xs font-semibold text-danger">
              {t.relayPage.invalidUrl}
            </div>
          ) : effectiveConfig && deepLink ? (
            <div className="space-y-5">
              <div className="grid grid-cols-1 md:grid-cols-12 gap-6 items-center rounded-2xl bg-bg border border-border p-5">
                <div className="md:col-span-8 space-y-4 min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span
                      className={`inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold ${
                        effectiveConfig.transportKind === "onion"
                          ? "bg-ok/15 text-ok"
                          : effectiveConfig.transportKind === "https"
                            ? "bg-accent-soft text-accent"
                            : "bg-warn/15 text-warn"
                      }`}
                    >
                      {effectiveConfig.transportKind === "onion" ? (
                        <Server className="w-3.5 h-3.5" />
                      ) : effectiveConfig.transportKind === "https" ? (
                        <Globe className="w-3.5 h-3.5" />
                      ) : (
                        <Laptop className="w-3.5 h-3.5" />
                      )}
                      <span>
                        {effectiveConfig.transportKind === "onion"
                          ? t.relayModal.transportOnion
                          : effectiveConfig.transportKind === "https"
                            ? t.relayModal.transportHttps
                            : t.relayModal.transportLoopback}
                      </span>
                    </span>

                    {effectiveConfig.label && (
                      <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-semibold bg-surface border border-border text-text">
                        <Tag className="w-3.5 h-3.5 text-owly-gold" />
                        <span>{effectiveConfig.label}</span>
                      </span>
                    )}
                  </div>

                  <div className="space-y-2">
                    <div>
                      <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                        {t.relayModal.primaryLabel}
                      </div>
                      <div
                        dir="ltr"
                        className="mt-1 font-mono text-xs sm:text-sm font-bold text-accent break-all rounded-xl bg-surface border border-border px-3 py-2"
                      >
                        {effectiveConfig.primaryUrl}
                      </div>
                    </div>

                    {effectiveConfig.backupUrl && (
                      <div>
                        <div className="text-[11px] font-bold uppercase tracking-wider text-muted">
                          {t.relayModal.backupLabel}
                        </div>
                        <div
                          dir="ltr"
                          className="mt-1 font-mono text-xs text-text/90 break-all rounded-xl bg-surface border border-border px-3 py-2"
                        >
                          {effectiveConfig.backupUrl}
                        </div>
                      </div>
                    )}
                  </div>

                  <div className="flex flex-wrap gap-2.5 pt-1">
                    <motion.a
                      whileHover={{ scale: 1.02 }}
                      whileTap={{ scale: 0.97 }}
                      href={deepLink}
                      className="inline-flex items-center gap-2 px-5 py-3 rounded-xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white"
                    >
                      <ExternalLink className="w-4 h-4" />
                      <span>{t.relayModal.openApp}</span>
                    </motion.a>

                    <button
                      type="button"
                      onClick={() => copyValue(effectiveConfig.primaryUrl, "url")}
                      className="inline-flex items-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text"
                    >
                      {copiedTarget === "url" ? (
                        <Check className="w-4 h-4 text-ok" />
                      ) : (
                        <Copy className="w-4 h-4" />
                      )}
                      <span>
                        {copiedTarget === "url" ? t.relayModal.copied : t.relayModal.copyUrl}
                      </span>
                    </button>

                    <button
                      type="button"
                      onClick={() => copyValue(deepLink, "deep")}
                      className="inline-flex items-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text"
                    >
                      {copiedTarget === "deep" ? (
                        <Check className="w-4 h-4 text-ok" />
                      ) : (
                        <Copy className="w-4 h-4" />
                      )}
                      <span>
                        {copiedTarget === "deep" ? t.relayModal.copied : t.relayModal.copyDeepLink}
                      </span>
                    </button>

                    {webLink && (
                      <button
                        type="button"
                        onClick={() => copyValue(webLink, "web")}
                        className="inline-flex items-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text"
                      >
                        {copiedTarget === "web" ? (
                          <Check className="w-4 h-4 text-ok" />
                        ) : (
                          <QrCode className="w-4 h-4 text-owly-gold" />
                        )}
                        <span>
                          {copiedTarget === "web"
                            ? t.relayModal.copied
                            : t.relayPage.copyWebLinkBtn}
                        </span>
                      </button>
                    )}

                    <Link
                      href="/download/"
                      className="inline-flex items-center gap-2 px-4 py-3 rounded-xl font-semibold text-sm bg-surface border border-border hover:border-accent text-text"
                    >
                      <Download className="w-4 h-4 text-accent" />
                      <span>{t.relayModal.downloadBtn}</span>
                    </Link>
                  </div>
                </div>

                <div className="md:col-span-4 flex flex-col items-center gap-2">
                  {qrDataUrl && (
                    <div className="p-3 bg-white rounded-2xl border border-border shadow-sm">
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={qrDataUrl}
                        alt={t.relayModal.qrCaption}
                        width={192}
                        height={192}
                        className="block rounded-lg"
                      />
                    </div>
                  )}
                  <span className="text-[11px] text-muted text-center max-w-[200px]">
                    {t.relayModal.qrCaption}
                  </span>
                </div>
              </div>

              {/* Zero-Trust Relay Notice */}
              <div className="rounded-2xl bg-warn/10 border border-warn/30 p-4 flex items-start gap-3 text-xs sm:text-sm">
                <ShieldAlert className="w-5 h-5 text-owly-gold shrink-0 mt-0.5" />
                <div className="space-y-1">
                  <div className="font-extrabold text-text">{t.relayModal.trustNoticeTitle}</div>
                  <p className="text-muted leading-relaxed">{t.relayModal.trustNoticeBody}</p>
                </div>
              </div>
            </div>
          ) : null}
        </SpotlightCard>

        {/* Zero-Knowledge Fragment Visual + Security Validation Rules */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-5">
          <h2 className="text-xl font-extrabold text-text flex items-center gap-2">
            <Lock className="w-5 h-5 text-owly-gold" />
            <span>{t.relayPage.splitTitle}</span>
          </h2>

          <div
            dir="ltr"
            className="rounded-2xl bg-[#08131E] border border-[#253444] p-4 sm:p-5 font-mono text-xs sm:text-sm flex flex-col sm:flex-row items-stretch sm:items-center gap-3"
          >
            <div className="flex-1 rounded-xl bg-sky-500/10 border border-sky-400/30 p-3">
              <div className="text-sky-300 font-bold">https://www.owly.software/</div>
              <div className="text-[11px] text-sky-200/70 mt-1">{t.relayPage.splitUrlServer}</div>
            </div>
            <div className="text-center font-extrabold text-[#F5A623] px-1">||</div>
            <div className="flex-1 rounded-xl bg-amber-500/15 border border-amber-400/50 p-3 overflow-hidden">
              <div className="text-[#F5A623] font-bold truncate">
                #relay={effectiveConfig ? encodeURIComponent(effectiveConfig.primaryUrl) : "http%3A%2F%2F...onion"}
              </div>
              <div className="text-[11px] text-amber-200/80 mt-1">{t.relayPage.splitUrlClient}</div>
            </div>
          </div>

          <div className="space-y-2.5 pt-2">
            <h3 className="text-sm font-extrabold text-text flex items-center gap-2">
              <ShieldCheck className="w-4 h-4 text-ok" />
              <span>{t.relayPage.rulesTitle}</span>
            </h3>
            <ul className="grid grid-cols-1 md:grid-cols-3 gap-4">
              {t.relayPage.rules.map((rule) => (
                <li
                  key={rule}
                  className="rounded-2xl bg-bg border border-border p-4 text-xs text-muted leading-relaxed"
                >
                  {rule}
                </li>
              ))}
            </ul>
          </div>
        </RevealBlock>
      </section>
    </div>
  );
}
