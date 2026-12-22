"use client";

import React, { useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { AnimatePresence, motion, useScroll, useSpring } from "framer-motion";
import {
  Download,
  Languages,
  Menu,
  Moon,
  Sun,
  X,
} from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyLogoMark } from "@/components/owly/OwlyGuardian";

export function Navbar() {
  const { lang, theme, t, toggleLang, toggleTheme } = useSite();
  const pathname = usePathname() || "/";
  const [mobileOpen, setMobileOpen] = useState(false);

  const { scrollYProgress } = useScroll();
  const scaleX = useSpring(scrollYProgress, {
    stiffness: 220,
    damping: 32,
    restDelta: 0.001,
  });

  const prefix = lang === "ar" ? "/ar" : "";
  const homeHref = lang === "ar" ? "/ar/" : "/";

  const links = [
    { href: homeHref, label: t.nav.home },
    { href: `${prefix}/security/`, label: t.nav.security },
    { href: "/pair/", label: t.nav.pair },
    { href: "/relay/", label: t.nav.relay },
    { href: `${prefix}/download/`, label: t.nav.download },
    { href: `${prefix}/docs/`, label: t.nav.docs },
  ];

  const isActive = (href: string) => {
    const normPath = pathname.replace(/\/+$/, "") || "/";
    const normHref = href.replace(/\/+$/, "") || "/";
    if (normHref === "/" || normHref === "/ar") return normPath === normHref;
    return normPath === normHref || normPath.startsWith(`${normHref}/`);
  };

  return (
    <header className="sticky top-0 z-50 backdrop-blur-xl bg-[var(--frosted)] border-b border-border">
      {/* GPU-accelerated scroll progress indicator */}
      <motion.div
        style={{ scaleX, transformOrigin: lang === "ar" ? "100% 50%" : "0% 50%" }}
        className="h-[2px] w-full bg-gradient-to-r from-[#22B2F5] via-[#F5A623] to-[#22B2F5]"
      />

      <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-3">
        {/* Brand */}
        <Link href={homeHref} className="flex items-center gap-2.5 group shrink-0">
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
        <nav
          aria-label="Main Navigation"
          className="hidden lg:flex items-center gap-1 bg-surface/80 border border-border rounded-full p-1"
        >
          {links.map((item) => {
            const active = isActive(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? "page" : undefined}
                className={`relative px-3.5 py-1.5 rounded-full text-[13.5px] font-semibold transition-colors ${
                  active ? "text-accent font-bold" : "text-muted hover:text-text"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="nav-active-pill"
                    transition={{ type: "spring", stiffness: 380, damping: 30 }}
                    className="absolute inset-0 rounded-full bg-accent/20 border border-accent/40"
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

          {!isActive("/download/") && (
            <Link
              href="/download/"
              className="hidden xl:inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-bold bg-accent hover:bg-[var(--accent-strong)] text-white shadow-[0_6px_18px_rgba(34,178,245,0.28)] transition-colors"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{t.nav.download}</span>
            </Link>
          )}

          <button
            type="button"
            onClick={() => setMobileOpen((v) => !v)}
            aria-label="Toggle Menu"
            aria-expanded={mobileOpen}
            className="lg:hidden p-2 rounded-xl bg-surface border border-border text-text"
          >
            {mobileOpen ? <X className="w-4 h-4" /> : <Menu className="w-4 h-4" />}
          </button>
        </div>
      </div>

      {/* Animated Mobile Drawer */}
      <AnimatePresence>
        {mobileOpen && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.22, ease: "easeOut" }}
            className="lg:hidden overflow-hidden border-t border-border bg-bg"
          >
            <div className="px-4 py-3 flex flex-col gap-1.5">
              {links.map((item) => {
                const active = isActive(item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    onClick={() => setMobileOpen(false)}
                    className={`px-3.5 py-2.5 rounded-xl text-sm font-semibold transition-colors ${
                      active
                        ? "bg-accent text-white"
                        : "bg-surface text-text hover:border-accent"
                    }`}
                  >
                    {item.label}
                  </Link>
                );
              })}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </header>
  );
}
