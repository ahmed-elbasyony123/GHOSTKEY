"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { motion } from "framer-motion";
import {
  BookOpen,
  Check,
  CheckCircle2,
  Copy,
  Download,
  ExternalLink,
  FileCode2,
  Package,
  Server,
  ShieldCheck,
  Smartphone,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { RevealBlock, SpotlightCard } from "@/components/motion/MotionPrimitives";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import {
  FDROID_METADATA_URL,
  FDROID_RELAY_METADATA_URL,
  GITHUB_LATEST_API,
  GITHUB_RELEASES_URL,
} from "@/lib/i18n";

interface AbiAssetLink {
  name: string;
  url: string;
  sizeMb: string;
  appLabel: string;
  abiLabel: string;
}

interface ReleaseData {
  tag: string;
  publishedAt: string;
  apkUrl: string;
  apkName: string;
  apkSizeMb: string;
  relayApkUrl?: string;
  relayApkSizeMb?: string;
  legacyApks: AbiAssetLink[];
  notes?: string;
  changelogUrl?: string;
}

function parseReleaseNotes(rawBody: unknown): { summary?: string; changelogUrl?: string } {
  if (typeof rawBody !== "string" || !rawBody.trim()) return {};
  const urlMatch = rawBody.match(/https:\/\/github\.com\/[^\s)\]]+/);
  const changelogUrl = urlMatch ? sanitizeSafeReleaseAssetUrl(urlMatch[0]) : undefined;
  const cleanedLines = rawBody
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
    .filter((line) => !/^\*{0,2}Full Changelog\*{0,2}\s*:/i.test(line))
    .map((line) =>
      line
        .replace(/^#+\s*/, "")
        .replace(/^[-*]\s+/, "")
        .replace(/\*\*(.*?)\*\*/g, "$1")
        .replace(/`([^`]+)`/g, "$1")
        .replace(/https?:\/\/\S+/g, "")
        .trim()
    )
    .filter((line) => line.length > 0);
  const summary = cleanedLines.length > 0 ? cleanedLines.slice(0, 2).join(" · ").slice(0, 200) : undefined;
  return { summary, changelogUrl };
}

const WEB_BUNDLE_PATH_REGEX = /[\u2066\u2069]*((?:server\/)?dist-web\/sri-manifest\.json|server\/relay-checksums\.json)[\u2066\u2069]*/g;

function renderWebBundleDesc(text: string): React.ReactNode {
  const parts: React.ReactNode[] = [];
  let lastIndex = 0;
  let match: RegExpExecArray | null;
  WEB_BUNDLE_PATH_REGEX.lastIndex = 0;
  while ((match = WEB_BUNDLE_PATH_REGEX.exec(text)) !== null) {
    if (match.index > lastIndex) {
      parts.push(text.slice(lastIndex, match.index));
    }
    const token = match[1];
    parts.push(
      <code
        key={`${match.index}-${token}`}
        dir="ltr"
        style={{ unicodeBidi: "isolate" }}
        className="px-1.5 py-0.5 rounded bg-bg border border-border font-mono text-[11px] text-text"
      >
        {token}
      </code>
    );
    lastIndex = match.index + match[0].length;
  }
  if (lastIndex < text.length) {
    parts.push(text.slice(lastIndex));
  }
  return parts;
}

const BUILD_COMMANDS = `git clone https://github.com/ahmed-elbasyony123/GHOSTKEY.git
cd GHOSTKEY/android
./gradlew assembleRelease`;

const ALLOWED_GITHUB_RELEASE_HOSTS = new Set([
  "github.com",
  "objects.githubusercontent.com",
  "release-assets.githubusercontent.com",
  "github-releases.githubusercontent.com",
]);

function sanitizeSafeReleaseAssetUrl(raw: unknown): string {
  if (typeof raw !== "string") return GITHUB_RELEASES_URL;
  try {
    const parsed = new URL(raw);
    if (parsed.protocol !== "https:") return GITHUB_RELEASES_URL;
    if (parsed.username || parsed.password) return GITHUB_RELEASES_URL;
    if (!ALLOWED_GITHUB_RELEASE_HOSTS.has(parsed.hostname.toLowerCase())) {
      return GITHUB_RELEASES_URL;
    }
    return parsed.toString();
  } catch {
    return GITHUB_RELEASES_URL;
  }
}

export default function DownloadPage() {
  const { t, lang, theme } = useSite();
  const isDark = theme === "dark";
  const [release, setRelease] = useState<ReleaseData | null>(null);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [copiedCmd, setCopiedCmd] = useState(false);
  const [copiedWebCmd, setCopiedWebCmd] = useState(false);

  const copyBuildCommands = async () => {
    try {
      await navigator.clipboard.writeText(BUILD_COMMANDS);
      setCopiedCmd(true);
      setTimeout(() => setCopiedCmd(false), 1800);
    } catch {
      // ignore
    }
  };

  const copyWebBundleCommands = async () => {
    try {
      await navigator.clipboard.writeText(t.downloadPage.webBundleCard.commands);
      setCopiedWebCmd(true);
      setTimeout(() => setCopiedWebCmd(false), 1800);
    } catch {
      // ignore
    }
  };

  useEffect(() => {
    let active = true;
    fetch(GITHUB_LATEST_API, { headers: { Accept: "application/vnd.github+json" } })
      .then((r) => {
        if (!r.ok) throw new Error(`HTTP ${r.status}`);
        return r.json();
      })
      .then((json) => {
        if (!active) return;
        const assets: Array<{ name: string; browser_download_url: string; size: number }> =
          Array.isArray(json.assets) ? json.assets : [];
        const apk =
          assets.find((a) => a.name.toLowerCase() === "app-release.apk") ||
          assets.find(
            (a) => {
              const lower = a.name.toLowerCase();
              return (
                lower.endsWith(".apk") &&
                !lower.includes("relay") &&
                !lower.includes("armeabi-v7a") &&
                !lower.includes("x86")
              );
            }
          ) ||
          assets.find((a) => a.name.toLowerCase().endsWith(".apk")) ||
          assets[0];
        if (!apk) throw new Error("No APK asset");
        const relayApk =
          assets.find((a) => a.name.toLowerCase() === "ghostrelay-arm64-v8a.apk") ||
          assets.find((a) => {
            const lower = a.name.toLowerCase();
            return (
              lower.endsWith(".apk") &&
              lower.includes("relay") &&
              !lower.includes("armeabi-v7a") &&
              !lower.includes("x86")
            );
          });
        const legacyApks: AbiAssetLink[] = assets
          .filter((a) => {
            const lower = a.name.toLowerCase();
            return (
              lower.endsWith(".apk") &&
              (lower.includes("armeabi-v7a") || lower.includes("x86_64") || lower.includes("-x86.apk"))
            );
          })
          .map((a) => {
            const lower = a.name.toLowerCase();
            const appLabel = lower.includes("relay") ? "Ghost Relay" : "GhostKey";
            const abiLabel = lower.includes("armeabi-v7a")
              ? "armeabi-v7a"
              : lower.includes("x86_64")
                ? "x86_64"
                : "x86";
            return {
              name: a.name,
              url: sanitizeSafeReleaseAssetUrl(a.browser_download_url),
              sizeMb: `${(a.size / (1024 * 1024)).toFixed(1)} MB`,
              appLabel,
              abiLabel,
            };
          })
          .sort((a, b) => {
            if (a.appLabel !== b.appLabel) return a.appLabel === "GhostKey" ? -1 : 1;
            const order = ["armeabi-v7a", "x86_64", "x86"];
            return order.indexOf(a.abiLabel) - order.indexOf(b.abiLabel);
          });
        const parsedNotes = parseReleaseNotes(json.body);
        setRelease({
          tag: json.tag_name || "latest",
          publishedAt: json.published_at
            ? new Date(json.published_at).toISOString().slice(0, 10)
            : "-",
          apkUrl: sanitizeSafeReleaseAssetUrl(apk.browser_download_url),
          apkName: apk.name,
          apkSizeMb: `${(apk.size / (1024 * 1024)).toFixed(1)} MB`,
          relayApkUrl: relayApk ? sanitizeSafeReleaseAssetUrl(relayApk.browser_download_url) : undefined,
          relayApkSizeMb: relayApk ? `${(relayApk.size / (1024 * 1024)).toFixed(1)} MB` : undefined,
          legacyApks,
          notes: parsedNotes.summary,
          changelogUrl: parsedNotes.changelogUrl || (typeof json.html_url === "string" ? sanitizeSafeReleaseAssetUrl(json.html_url) : GITHUB_RELEASES_URL),
        });
        setLoading(false);
      })
      .catch(() => {
        if (!active) return;
        setFailed(true);
        setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [lang]);

  return (
    <div className="bg-cipher-grid">
      <section className="max-w-6xl mx-auto px-4 sm:px-6 py-14 space-y-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
          <RevealBlock className="lg:col-span-8 space-y-3">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-surface border border-border text-xs font-bold text-accent">
              <Download className="w-3.5 h-3.5" />
              <span>{t.downloadPage.tag}</span>
            </div>
            <h1 className="text-3xl sm:text-4xl font-extrabold text-text">
              {t.downloadPage.title}
            </h1>
            <p className="text-sm sm:text-base text-muted leading-relaxed max-w-2xl">
              {t.downloadPage.sub}
            </p>
          </RevealBlock>
          <div className="lg:col-span-4 flex justify-center">
            <OwlyGuardian mood="KEYGEN" size={185} interactive />
          </div>
        </div>

        {/* Main Release Card + F-Droid Card */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <SpotlightCard className="space-y-5 flex flex-col justify-between">
            <div className="space-y-4">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-lg font-extrabold text-text flex items-center gap-2">
                  <Package className="w-5 h-5 text-accent" />
                  <span>{t.downloadPage.latestCardTitle}</span>
                </h2>
                <span className="px-2.5 py-0.5 rounded-full text-[11px] font-mono font-bold bg-ok/15 text-ok whitespace-nowrap shrink-0">
                  arm64-v8a
                </span>
              </div>

              {loading && (
                <div className="rounded-2xl bg-bg border border-border p-4 text-xs text-muted animate-pulse">
                  {t.downloadPage.loadingRelease}
                </div>
              )}

              {!loading && release && (
                <div className="space-y-3">
                  <div className="grid grid-cols-3 gap-3">
                    <div className="rounded-xl bg-bg border border-border p-3">
                      <div className="text-[11px] text-muted">{t.downloadPage.versionLabel}</div>
                      <div dir="ltr" className="font-mono font-bold text-sm text-accent mt-0.5">
                        {release.tag}
                      </div>
                    </div>
                    <div className="rounded-xl bg-bg border border-border p-3">
                      <div className="text-[11px] text-muted">{t.downloadPage.sizeLabel}</div>
                      <div dir="ltr" className="font-mono font-bold text-sm text-text mt-0.5">
                        {release.apkSizeMb}
                      </div>
                    </div>
                    <div className="rounded-xl bg-bg border border-border p-3">
                      <div className="text-[11px] text-muted">{t.downloadPage.dateLabel}</div>
                      <div dir="ltr" className="font-mono font-bold text-sm text-text mt-0.5">
                        {release.publishedAt}
                      </div>
                    </div>
                  </div>
                  <div className="rounded-xl bg-bg/70 border border-border p-3.5 flex flex-wrap items-center justify-between gap-2.5">
                    <p className="text-xs text-muted leading-relaxed flex-1 min-w-[200px]">
                      {release.notes ||
                        (lang === "ar"
                          ? "إصدار موقّع يتضمن أحدث تحسينات محرك \u2066Arti Tor\u2069 والأمان والخصوصية."
                          : "Signed release build with the latest Arti Tor transport and security updates.")}
                    </p>
                    {release.changelogUrl && (
                      <a
                        href={release.changelogUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-1.5 text-xs font-bold text-accent hover:underline shrink-0 whitespace-nowrap"
                      >
                        <span>{lang === "ar" ? "عرض سجل التغييرات الكامل" : "View full changelog"}</span>
                        <ExternalLink className="w-3.5 h-3.5" />
                      </a>
                    )}
                  </div>
                </div>
              )}

              {!loading && failed && (
                <div className="rounded-2xl bg-bg border border-border p-4 text-xs text-muted">
                  {t.downloadPage.fallbackNote}
                </div>
              )}
            </div>

            <div className="flex flex-col sm:flex-row gap-3 pt-2">
              <motion.a
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.98 }}
                href={release?.apkUrl || GITHUB_RELEASES_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="flex-1 inline-flex items-center justify-center gap-2 px-5 py-3.5 rounded-2xl font-bold text-sm bg-accent hover:bg-[var(--accent-strong)] text-white shadow-lg transition-colors"
              >
                <Download className="w-4 h-4" />
                <span>{t.downloadPage.downloadApkBtn}</span>
              </motion.a>
              <a
                href={GITHUB_RELEASES_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center justify-center gap-2 px-4 py-3.5 rounded-2xl font-semibold text-sm bg-bg border border-border hover:border-accent text-text transition-colors"
              >
                <span>{t.downloadPage.viewAllReleases}</span>
                <ExternalLink className="w-4 h-4" />
              </a>
            </div>
          </SpotlightCard>

          {/* F-Droid Inclusion Card */}
          <SpotlightCard delay={0.08} className="space-y-4 flex flex-col justify-between">
            <div className="space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-lg font-extrabold text-text flex items-center gap-2">
                  <ShieldCheck className="w-5 h-5 text-owly-gold shrink-0" />
                  <span>{t.downloadPage.fdroidTitle}</span>
                </h2>
                <span
                  className={`whitespace-nowrap shrink-0 px-3 py-1 rounded-full text-[11px] font-bold border ${
                    isDark
                      ? "bg-amber-400/15 text-amber-300 border-amber-400/30"
                      : "bg-amber-50 text-amber-800 border-amber-300"
                  }`}
                >
                  {t.downloadPage.fdroidBadge}
                </span>
              </div>
              <p className="text-xs sm:text-sm text-muted leading-relaxed">
                {lang === "ar" ? (
                  <>
                    ملفا تعريف{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }}>
                      F&#8209;Droid
                    </span>{" "}
                    <code
                      dir="ltr"
                      style={{ unicodeBidi: "isolate" }}
                      className="px-1.5 py-0.5 rounded bg-bg border border-border font-mono text-[11px] text-text"
                    >
                      metadata/com.ghostkey.app.yml
                    </code>{" "}
                    و{" "}
                    <code
                      dir="ltr"
                      style={{ unicodeBidi: "isolate" }}
                      className="px-1.5 py-0.5 rounded bg-bg border border-border font-mono text-[11px] text-text"
                    >
                      metadata/com.ghostkey.relay.yml
                    </code>{" "}
                    وقوائم المتجر بالعربية والإنجليزية مرفوعة في المستودع مع حذف ملفات{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }} className="font-mono text-text/90">
                      .so
                    </span>{" "}
                    الجاهزة وبناء{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }}>
                      Rust
                    </span>{" "}
                    دون إنترنت. وحتى الإدراج الرسمي، ثبّت الـ{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }}>
                      APK
                    </span>{" "}
                    الموقّع بمفتاح{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }}>
                      RSA&#8209;4096
                    </span>{" "}
                    من{" "}
                    <span dir="ltr" style={{ unicodeBidi: "isolate" }}>
                      GitHub Releases
                    </span>
                    .
                  </>
                ) : (
                  t.downloadPage.fdroidDesc
                )}
              </p>
              <ul className="space-y-1.5 text-xs text-muted pt-1">
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-3.5 h-3.5 text-ok shrink-0 mt-0.5" />
                  <span>
                    {lang === "ar"
                      ? "تُبنى مكتبات Rust بدون إنترنت ومن المصدر الكامل."
                      : "Rust libraries built offline from full source."}
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-3.5 h-3.5 text-ok shrink-0 mt-0.5" />
                  <span>
                    {lang === "ar"
                      ? "قوائم المتجر بالعربية والإنجليزية جاهزة للمراجعة."
                      : "Bilingual EN/AR Fastlane store metadata included."}
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="w-3.5 h-3.5 text-ok shrink-0 mt-0.5" />
                  <span>
                    {lang === "ar"
                      ? "بدون أي ملفات ثنائية جاهزة أو متعقبات خارجية."
                      : "Zero prebuilt binaries or third-party trackers."}
                  </span>
                </li>
              </ul>
            </div>

            <div className="flex flex-col sm:flex-row gap-2.5">
              <a
                href={FDROID_METADATA_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-2xl font-bold text-xs sm:text-sm bg-bg border border-border hover:border-accent text-text transition-colors whitespace-nowrap"
              >
                <FileCode2 className="w-4 h-4 text-accent shrink-0" />
                <span>{t.downloadPage.fdroidBtn}</span>
                <ExternalLink className="w-3.5 h-3.5 shrink-0" />
              </a>
              <a
                href={FDROID_RELAY_METADATA_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-2xl font-bold text-xs sm:text-sm bg-bg border border-border hover:border-ok text-text transition-colors whitespace-nowrap"
              >
                <FileCode2 className="w-4 h-4 text-ok shrink-0" />
                <span>{t.downloadPage.fdroidRelayBtn}</span>
                <ExternalLink className="w-3.5 h-3.5 shrink-0" />
              </a>
            </div>
          </SpotlightCard>
        </div>

        {/* Ghost Relay Companion App + Verifiable SRI Web Bundle */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <SpotlightCard
            id="ghost-relay"
            className="scroll-mt-24 space-y-4 flex flex-col justify-between border-ok/35"
          >
            <div className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-ok/15 text-ok">
                  {t.downloadPage.ghostRelayCard.badge}
                </span>
                <Smartphone className="w-5 h-5 text-ok" />
              </div>
              <h2 className="text-lg font-extrabold text-text flex items-center gap-2">
                <Server className="w-5 h-5 text-ok shrink-0" />
                <span>{t.downloadPage.ghostRelayCard.title}</span>
              </h2>
              <p className="text-xs sm:text-sm text-muted leading-relaxed">
                {t.downloadPage.ghostRelayCard.desc}
              </p>
              <ul className="space-y-2 text-xs text-muted">
                {t.downloadPage.ghostRelayCard.highlights.map((item) => (
                  <li key={item} className="flex items-start gap-2">
                    <span className="mt-1.5 w-1.5 h-1.5 rounded-full bg-ok shrink-0" />
                    <span>{item}</span>
                  </li>
                ))}
              </ul>
            </div>

            <div className="flex flex-col sm:flex-row gap-2.5 pt-2">
              <a
                href={release?.relayApkUrl || GITHUB_RELEASES_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-3 rounded-2xl font-bold text-xs sm:text-sm bg-ok hover:bg-ok/90 text-[#08131E] shadow-lg shadow-ok/20 transition-colors"
              >
                <Download className="w-4 h-4" />
                <span>
                  {release?.relayApkSizeMb
                    ? `${t.downloadPage.ghostRelayCard.downloadBtn} (${release.relayApkSizeMb})`
                    : t.downloadPage.ghostRelayCard.downloadBtn}
                </span>
              </a>
              <Link
                href="/docs/#ghost-relay"
                className="inline-flex items-center justify-center gap-2 px-4 py-3 rounded-2xl font-semibold text-xs sm:text-sm bg-bg border border-border hover:border-accent text-text transition-colors"
              >
                <BookOpen className="w-4 h-4 text-accent" />
                <span>{t.downloadPage.ghostRelayCard.guideBtn}</span>
              </Link>
            </div>
          </SpotlightCard>

          <SpotlightCard delay={0.08} className="space-y-4 flex flex-col justify-between">
            <div className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-accent-soft text-accent">
                  {t.downloadPage.webBundleCard.badge}
                </span>
                <ShieldCheck className="w-5 h-5 text-accent" />
              </div>
              <h2 className="text-lg font-extrabold text-text">
                {t.downloadPage.webBundleCard.title}
              </h2>
              <p className="text-xs sm:text-sm text-muted leading-relaxed">
                {renderWebBundleDesc(t.downloadPage.webBundleCard.desc)}
              </p>
            </div>

            <div className="relative">
              <button
                type="button"
                onClick={copyWebBundleCommands}
                className="absolute top-2.5 end-2.5 inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-[11px] font-bold bg-[#16263A] hover:bg-[#1E3550] text-sky-200 border border-sky-400/25 transition-colors"
              >
                {copiedWebCmd ? (
                  <>
                    <Check className="w-3.5 h-3.5 text-ok" />
                    <span>{lang === "ar" ? "تم النسخ" : "Copied"}</span>
                  </>
                ) : (
                  <>
                    <Copy className="w-3.5 h-3.5" />
                    <span>{lang === "ar" ? "نسخ" : "Copy"}</span>
                  </>
                )}
              </button>
              <pre
                dir="ltr"
                className="rounded-2xl bg-[#08131E] text-sky-200 border border-[#253444] p-4 pe-24 font-mono text-xs overflow-x-auto"
              >
                {t.downloadPage.webBundleCard.commands}
              </pre>
            </div>
          </SpotlightCard>
        </div>

        {/* Separate Legacy & Emulator ABI APKs */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-lg font-extrabold text-text flex items-center gap-2">
              <Package className="w-5 h-5 text-accent" />
              <span>{t.downloadPage.legacyCard.title}</span>
            </h2>
            <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-accent-soft text-accent">
              {t.downloadPage.legacyCard.badge}
            </span>
          </div>
          <p className="text-xs sm:text-sm text-muted leading-relaxed">
            {t.downloadPage.legacyCard.desc}
          </p>
          {release && release.legacyApks.length > 0 ? (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              {release.legacyApks.map((item) => (
                <a
                  key={item.name}
                  href={item.url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="flex items-center justify-between gap-3 rounded-2xl bg-bg border border-border hover:border-accent px-4 py-3 transition-colors"
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span
                        className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                          item.appLabel === "Ghost Relay"
                            ? "bg-ok/15 text-ok"
                            : "bg-accent-soft text-accent"
                        }`}
                      >
                        {item.appLabel}
                      </span>
                      <span
                        dir="ltr"
                        className="px-2 py-0.5 rounded-full text-[10px] font-mono font-bold bg-surface border border-border text-muted"
                      >
                        {item.abiLabel}
                      </span>
                    </div>
                    <div dir="ltr" className="font-mono text-xs font-bold text-text truncate">
                      {item.name}
                    </div>
                    <div dir="ltr" className="text-[11px] text-muted">
                      {item.sizeMb}
                    </div>
                  </div>
                  <Download className="w-4 h-4 text-accent shrink-0" />
                </a>
              ))}
            </div>
          ) : (
            <p className="text-xs text-muted">{t.downloadPage.legacyCard.emptyNote}</p>
          )}
        </RevealBlock>

        {/* Build from Source & Verification */}
        <RevealBlock className="rounded-3xl bg-surface border border-border p-6 sm:p-8 space-y-4">
          <h2 className="text-lg font-extrabold text-text flex items-center gap-2">
            <CheckCircle2 className="w-5 h-5 text-ok" />
            <span>{t.downloadPage.verifyTitle}</span>
          </h2>
          <ul className="space-y-2.5 text-xs sm:text-sm text-muted leading-relaxed">
            {t.downloadPage.verifySteps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ul>
          <div className="relative">
            <button
              type="button"
              onClick={copyBuildCommands}
              className="absolute top-3 end-3 inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-[11px] font-bold bg-[#16263A] hover:bg-[#1E3550] text-sky-200 border border-sky-400/25 transition-colors"
            >
              {copiedCmd ? (
                <>
                  <Check className="w-3.5 h-3.5 text-ok" />
                  <span>{lang === "ar" ? "تم النسخ" : "Copied"}</span>
                </>
              ) : (
                <>
                  <Copy className="w-3.5 h-3.5" />
                  <span>{lang === "ar" ? "نسخ الأوامر" : "Copy"}</span>
                </>
              )}
            </button>
            <pre
              dir="ltr"
              className="rounded-2xl bg-[#08131E] text-sky-200 border border-[#253444] p-4 pe-24 font-mono text-xs overflow-x-auto"
            >
              {BUILD_COMMANDS}
            </pre>
          </div>
        </RevealBlock>
      </section>
    </div>
  );
}
