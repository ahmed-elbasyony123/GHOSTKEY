"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { motion } from "framer-motion";
import {
  ArrowLeft,
  ArrowRight,
  Check,
  Copy,
  Download,
  ExternalLink,
  Languages,
  Menu,
  Moon,
  Shield,
  Sun,
  X,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyLogoMark } from "@/components/owly/OwlyGuardian";

export function Navbar() {
  const { lang, theme, t, toggleLang, toggleTheme } = useSite();
  const pathname = usePathname() || "/";
  const [mobileOpen, setMobileOpen] = useState(false);
  const [scrollProgress, setScrollProgress] = useState(0);

  useEffect(() => {
    const onScroll = () => {
      const h = document.documentElement;
      const max = h.scrollHeight - h.clientHeight;
      setScrollProgress(max > 0 ? Math.min(1, window.scrollY / max) : 0);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  const links = [
    { href: "/", label: t.nav.home },
    { href: "/security/", label: t.nav.security },
    { href: "/download/", label: t.nav.download },
    { href: "/docs/", label: t.nav.docs },
  ];

  const isActive = (href: string) => {
    if (href === "/") return pathname === "/" || pathname === "";
    return pathname.startsWith(href.replace(/\/$/, ""));
  };

  return (
    <header className="sticky top-0 z-50 backdrop-blur-xl bg-[var(--frosted)] border-b border-border">
      {/* Scroll progress indicator */}
      <div
        className="h-[2px] bg-gradient-to-r from-[#22B2F5] via-[#F5A623] to-[#22B2F5] transition-all duration-75"
        style={{ width: `${scrollProgress * 100}%` }}
      />

      <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-3">
        {/* Brand */}
        <Link href="/" className="flex items-center gap-2.5 group shrink-0">
          <motion.div whileHover={{ rotate: [-4, 4, 0] }} transition={{ duration: 0.35 }}>
            <OwlyLogoMark size={34} />
          </motion.div>
          <div className="flex flex-col leading-tight">
            <span className="font-extrabold text-base tracking-tight text-text">
              {t.brand}
            </span>
            <span className="text-[11px] font-mono text-accent">{t.domain}</span>
          </div>
        </Link>

        {/* Desktop Nav */}
        <nav className="hidden lg:flex items-center gap-1 bg-surface/80 border border-border rounded-full p-1">
          {links.map((item) => {
            const active = isActive(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`relative px-3.5 py-1.5 rounded-full text-xs font-semibold transition-colors ${
                  active ? "text-white" : "text-muted hover:text-text"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="nav-active-pill"
                    transition={{ type: "spring", stiffness: 380, damping: 30 }}
                    className="absolute inset-0 rounded-full bg-accent shadow-sm"
                  />
                )}
                <span className="relative z-10">{item.label}</span>
              </Link>
            );
          })}
        </nav>

        {/* Action Toggles (Trigger Owly Swoop!) */}
        <div className="flex items-center gap-2">
          <motion.button
            type="button"
            whileTap={{ scale: 0.94 }}
            onClick={toggleLang}
            title={lang === "ar" ? "Switch to English" : "التبديل إلى العربية"}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-bold bg-surface border border-border hover:border-accent text-text transition-colors"
          >
            <Languages className="w-3.5 h-3.5 text-accent" />
            <span>{t.nav.switchLang}</span>
          </motion.button>

          <motion.button
            type="button"
            whileTap={{ scale: 0.94 }}
            onClick={toggleTheme}
            title={theme === "dark" ? t.nav.switchThemeLight : t.nav.switchThemeDark}
            aria-label={theme === "dark" ? t.nav.switchThemeLight : t.nav.switchThemeDark}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold bg-surface border border-border hover:border-accent text-text transition-colors"
          >
            {theme === "dark" ? (
              <Sun className="w-3.5 h-3.5 text-owly-gold" />
            ) : (
              <Moon className="w-3.5 h-3.5 text-accent" />
            )}
            <span className="hidden sm:inline">
              {theme === "dark" ? t.nav.switchThemeLight : t.nav.switchThemeDark}
            </span>
          </motion.button>

          <button
            type="button"
            onClick={() => setMobileOpen((v) => !v)}
            aria-label="Toggle Menu"
            className="lg:hidden p-2 rounded-xl bg-surface border border-border text-text"
          >
            {mobileOpen ? <X className="w-4 h-4" /> : <Menu className="w-4 h-4" />}
          </button>
        </div>
      </div>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <motion.div
          initial={{ opacity: 0, y: -10 }}
          animate={{ opacity: 1, y: 0 }}
          className="lg:hidden border-t border-border bg-bg px-4 py-3 flex flex-col gap-1.5"
        >
          {links.map((item) => {
            const active = isActive(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                onClick={() => setMobileOpen(false)}
                className={`px-3.5 py-2.5 rounded-xl text-sm font-semibold ${
                  active
                    ? "bg-accent text-white"
                    : "bg-surface text-text hover:border-accent"
                }`}
              >
                {item.label}
              </Link>
            );
          })}
        </motion.div>
      )}
    </header>
  );
}

export { ArrowLeft, ArrowRight, Check, Copy, Download, ExternalLink, Shield };
