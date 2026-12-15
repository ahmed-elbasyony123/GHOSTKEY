"use client";

import React from "react";
import Link from "next/link";
import { ExternalLink, ShieldCheck } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyLogoMark } from "@/components/owly/OwlyGuardian";
import { FDROID_METADATA_URL, GITHUB_RELEASES_URL, GITHUB_REPO_URL } from "@/lib/i18n";

export function Footer() {
  const { lang, t, theme } = useSite();
  const isDark = theme === "dark";
  const prefix = lang === "ar" ? "/ar" : "";
  const homeHref = lang === "ar" ? "/ar/" : "/";

  return (
    <footer className="mt-auto border-t border-border bg-surface/60">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 grid grid-cols-1 md:grid-cols-12 gap-8">
        <div className="md:col-span-5 space-y-3">
          <div className="flex items-center gap-2.5">
            <OwlyLogoMark size={30} />
            <div>
              <div className="font-extrabold text-sm text-text">{t.brand}</div>
              <div className="text-xs font-mono text-accent">{t.domain}</div>
            </div>
          </div>
          <p className="text-xs text-muted leading-relaxed max-w-sm">
            {t.footer.tagline}
          </p>
          <div
            className={`inline-flex items-center gap-1.5 text-[11px] font-semibold px-3 py-1 rounded-full border ${
              isDark
                ? "bg-emerald-950/50 text-emerald-300 border-emerald-500/30"
                : "bg-emerald-50 text-emerald-800 border-emerald-300"
            }`}
          >
            <ShieldCheck className="w-3.5 h-3.5 shrink-0" />
            <span>{t.footer.privacyNote}</span>
          </div>
        </div>

        <div className="md:col-span-4">
          <h3 className="text-xs font-bold uppercase tracking-wider text-muted mb-3">
            {t.footer.linksTitle}
          </h3>
          <ul className="space-y-2 text-sm">
            <li>
              <Link href={homeHref} className="text-text/85 hover:text-accent transition-colors">
                {t.nav.home}
              </Link>
            </li>
            <li>
              <Link href={`${prefix}/security/`} className="text-text/85 hover:text-accent transition-colors">
                {t.nav.security}
              </Link>
            </li>
            <li>
              <Link href={`${prefix}/download/`} className="text-text/85 hover:text-accent transition-colors">
                {t.nav.download}
              </Link>
            </li>
            <li>
              <Link href="/pair/" className="text-text/85 hover:text-accent transition-colors">
                {t.nav.pair}
              </Link>
            </li>
            <li>
              <Link href="/relay/" className="text-text/85 hover:text-accent transition-colors">
                {t.nav.relay}
              </Link>
            </li>
            <li>
              <Link href={`${prefix}/docs/`} className="text-text/85 hover:text-accent transition-colors">
                {t.nav.docs}
              </Link>
            </li>
          </ul>
        </div>

        <div className="md:col-span-3">
          <h3 className="text-xs font-bold uppercase tracking-wider text-muted mb-3">
            {t.footer.projectTitle}
          </h3>
          <ul className="space-y-2 text-sm">
            <li>
              <a
                href={GITHUB_REPO_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 text-text/85 hover:text-accent transition-colors"
              >
                <span>GitHub Source</span>
                <ExternalLink className="w-3.5 h-3.5" />
              </a>
            </li>
            <li>
              <a
                href={GITHUB_RELEASES_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 text-text/85 hover:text-accent transition-colors"
              >
                <span>GitHub Releases (APK)</span>
                <ExternalLink className="w-3.5 h-3.5" />
              </a>
            </li>
            <li>
              <a
                href={FDROID_METADATA_URL}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 text-text/85 hover:text-accent transition-colors"
              >
                <span>F-Droid Metadata</span>
                <ExternalLink className="w-3.5 h-3.5" />
              </a>
            </li>
            <li className="text-xs text-muted pt-1">{t.footer.license}</li>
          </ul>
        </div>
      </div>
    </footer>
  );
}
