"use client";

import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import { usePathname } from "next/navigation";
import { AnimatePresence, motion } from "framer-motion";
import { COPY, type Lang, type OwlyMood, type Theme } from "@/lib/i18n";
import { OwlyFlyingSwoop, type SwoopDirection } from "@/components/owly/OwlyFlyingSwoop";

interface SiteContextValue {
  lang: Lang;
  theme: Theme;
  t: (typeof COPY)["en"] | (typeof COPY)["ar"];
  owlyMood: OwlyMood;
  setOwlyMood: (mood: OwlyMood) => void;
  toggleTheme: () => void;
  toggleLang: () => void;
  isSwooping: boolean;
}

const SiteContext = createContext<SiteContextValue | null>(null);

export function useSite() {
  const ctx = useContext(SiteContext);
  if (!ctx) throw new Error("useSite must be used inside SiteProvider");
  return ctx;
}

interface SwoopSession {
  id: number;
  direction: SwoopDirection;
  accent: string;
}

const SWOOP_DURATION_MS = 920;

const PAIRED_EN_TO_AR: Record<string, string> = {
  "/": "/ar/",
  "/security": "/ar/security/",
  "/download": "/ar/download/",
  "/docs": "/ar/docs/",
};

const PAIRED_AR_TO_EN: Record<string, string> = {
  "/ar": "/",
  "/ar/security": "/security/",
  "/ar/download": "/download/",
  "/ar/docs": "/docs/",
};

function normalizePath(p: string): string {
  if (!p || p === "/") return "/";
  return p.replace(/\/+$/, "");
}

function getPairedRouteTarget(pathname: string, targetLang: Lang): string | null {
  const norm = normalizePath(pathname);
  if (targetLang === "ar") {
    return PAIRED_EN_TO_AR[norm] ?? null;
  }
  return PAIRED_AR_TO_EN[norm] ?? null;
}

function isPairedStaticRoute(pathname: string): boolean {
  const norm = normalizePath(pathname);
  return norm in PAIRED_EN_TO_AR || norm in PAIRED_AR_TO_EN;
}

export function SiteProvider({
  children,
  initialLang = "en",
}: {
  children: React.ReactNode;
  initialLang?: Lang;
}) {
  const pathname = usePathname() || "/";
  const [lang, setLang] = useState<Lang>(initialLang);
  const [theme, setTheme] = useState<Theme>("dark");
  const [owlyMood, setOwlyMood] = useState<OwlyMood>("WAVING");
  const [swoop, setSwoop] = useState<SwoopSession | null>(null);
  const [bootVisible, setBootVisible] = useState(false);

  const shellRef = useRef<HTMLDivElement | null>(null);
  const cloneHostRef = useRef<HTMLDivElement | null>(null);
  const swoopTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const idCounter = useRef(0);

  // Paired routes (/, /ar/, /security/, /ar/security/, etc.) strictly follow their static route language.
  // Unpaired utility routes (/pair/, /relay/) restore saved preference without losing URL hash fragments.
  useEffect(() => {
    try {
      if (!isPairedStaticRoute(pathname)) {
        const savedLang = window.localStorage.getItem("owly_lang");
        if (savedLang === "ar" || savedLang === "en") {
          setLang(savedLang);
        }
      } else {
        setLang(initialLang);
      }

      const savedTheme = window.localStorage.getItem("owly_theme");
      if (savedTheme === "dark" || savedTheme === "light") {
        setTheme(savedTheme);
      } else {
        const prefersDark = window.matchMedia?.("(prefers-color-scheme: dark)").matches;
        setTheme(prefersDark ? "dark" : "light");
      }
    } catch {
      // keep defaults
    }
  }, [initialLang, pathname]);

  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute("data-theme", theme);
    root.setAttribute("lang", lang);
    root.setAttribute("dir", COPY[lang].dir);
  }, [lang, theme]);

  const runSwoopTransition = useCallback(
    (direction: SwoopDirection, accent: string, commitChange: () => void) => {
      const reduceMotion = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
      if (reduceMotion || !shellRef.current) {
        commitChange();
        return;
      }

      if (swoopTimerRef.current) clearTimeout(swoopTimerRef.current);

      const oldShell = shellRef.current;
      const cloned = oldShell.cloneNode(true) as HTMLElement;
      const oldRootStyles = getComputedStyle(document.documentElement);
      const oldBodyStyles = getComputedStyle(document.body);
      const snapshotWrapper = document.createElement("div");
      snapshotWrapper.setAttribute("data-theme", theme);
      snapshotWrapper.setAttribute("dir", COPY[lang].dir);
      snapshotWrapper.style.backgroundColor = oldRootStyles.getPropertyValue("--bg");
      snapshotWrapper.style.color = oldRootStyles.getPropertyValue("--text");
      snapshotWrapper.style.fontFamily = oldBodyStyles.fontFamily;
      snapshotWrapper.style.width = "100%";
      snapshotWrapper.style.minHeight = "100vh";
      snapshotWrapper.style.transform = `translateY(-${window.scrollY}px)`;
      snapshotWrapper.appendChild(cloned);

      commitChange();

      const swoopId = ++idCounter.current;
      setSwoop({ id: swoopId, direction, accent });

      requestAnimationFrame(() => {
        const host = cloneHostRef.current;
        if (!host) return;
        host.innerHTML = "";
        host.appendChild(snapshotWrapper);

        const keyframes: Keyframe[] =
          direction === "down"
            ? [
                { clipPath: "polygon(0% 0%, 100% 0%, 100% 100%, 50% 100%, 0% 100%)" },
                { clipPath: "polygon(0% 42%, 50% 54%, 100% 42%, 100% 100%, 0% 100%)" },
                { clipPath: "polygon(0% 100%, 50% 108%, 100% 100%, 100% 100%, 0% 100%)" },
              ]
            : direction === "rtl-sweep"
              ? [
                  { clipPath: "polygon(0% 0%, 100% 0%, 100% 50%, 100% 100%, 0% 100%)" },
                  { clipPath: "polygon(0% 0%, 56% 0%, 44% 50%, 56% 100%, 0% 100%)" },
                  { clipPath: "polygon(0% 0%, 0% 0%, -8% 50%, 0% 100%, 0% 100%)" },
                ]
              : [
                  { clipPath: "polygon(0% 0%, 100% 0%, 100% 100%, 0% 100%, 0% 50%)" },
                  { clipPath: "polygon(44% 0%, 100% 0%, 100% 100%, 44% 100%, 56% 50%)" },
                  { clipPath: "polygon(100% 0%, 100% 0%, 100% 100%, 100% 100%, 108% 50%)" },
                ];

        host.animate(keyframes, {
          duration: SWOOP_DURATION_MS,
          easing: "cubic-bezier(0.22, 1, 0.36, 1)",
          fill: "forwards",
        });
      });

      swoopTimerRef.current = setTimeout(() => {
        if (cloneHostRef.current) cloneHostRef.current.innerHTML = "";
        setSwoop(null);
      }, SWOOP_DURATION_MS + 40);
    },
    [lang, theme]
  );

  const toggleTheme = useCallback(() => {
    const next: Theme = theme === "dark" ? "light" : "dark";
    runSwoopTransition("down", next === "dark" ? "#3FA9F5" : "#F5A623", () => {
      setTheme(next);
      try {
        window.localStorage.setItem("owly_theme", next);
      } catch {
        // ignore
      }
    });
  }, [runSwoopTransition, theme]);

  const toggleLang = useCallback(() => {
    const next: Lang = lang === "ar" ? "en" : "ar";
    try {
      window.localStorage.setItem("owly_lang", next);
    } catch {
      // ignore
    }

    const pairedTarget = getPairedRouteTarget(pathname, next);
    if (pairedTarget) {
      const hash = typeof window !== "undefined" ? window.location.hash : "";
      window.location.assign(`${pairedTarget}${hash}`);
      return;
    }

    runSwoopTransition(next === "ar" ? "rtl-sweep" : "ltr-sweep", "#22B2F5", () => {
      setLang(next);
    });
  }, [lang, pathname, runSwoopTransition]);

  return (
    <SiteContext.Provider
      value={{
        lang,
        theme,
        t: COPY[lang],
        owlyMood,
        setOwlyMood,
        toggleTheme,
        toggleLang,
        isSwooping: Boolean(swoop),
      }}
    >
      <AnimatePresence>
        {bootVisible && (
          <motion.div
            key="owly-boot"
            initial={{ opacity: 1 }}
            exit={{ opacity: 0, scale: 1.04 }}
            transition={{ duration: 0.36, ease: "easeOut" }}
            onClick={() => setBootVisible(false)}
            className="fixed inset-0 z-[120] bg-[#08131E] flex flex-col items-center justify-center gap-4 cursor-pointer"
          >
            <svg width="130" height="70" viewBox="0 0 130 70" aria-hidden="true">
              <motion.path
                d="M15 35 Q36 14 54 35 Q36 46 15 35 Z"
                fill="#F5A623"
                initial={{ scaleY: 0.05, opacity: 0 }}
                animate={{ scaleY: [0.05, 1, 1], opacity: [0, 1, 1] }}
                transition={{ duration: 0.45, ease: "easeOut" }}
                style={{ transformOrigin: "35px 35px" }}
              />
              <motion.circle
                cx="35"
                cy="34"
                r="7"
                fill="#08131E"
                initial={{ scale: 0 }}
                animate={{ scale: 1 }}
                transition={{ delay: 0.15, duration: 0.25 }}
              />
              <motion.path
                d="M76 35 Q94 14 115 35 Q94 46 76 35 Z"
                fill="#F5A623"
                initial={{ scaleY: 0.05, opacity: 0 }}
                animate={{ scaleY: [0.05, 1, 1], opacity: [0, 1, 1] }}
                transition={{ duration: 0.45, ease: "easeOut" }}
                style={{ transformOrigin: "95px 35px" }}
              />
              <motion.circle
                cx="95"
                cy="34"
                r="7"
                fill="#08131E"
                initial={{ scale: 0 }}
                animate={{ scale: 1 }}
                transition={{ delay: 0.15, duration: 0.25 }}
              />
            </svg>
            <motion.span
              initial={{ opacity: 0, letterSpacing: "0.3em" }}
              animate={{ opacity: 0.85, letterSpacing: "0.18em" }}
              transition={{ delay: 0.2, duration: 0.4 }}
              className="text-xs font-mono uppercase text-[#22B2F5]"
            >
              OWLY.SOFTWARE · GHOSTKEY
            </motion.span>
          </motion.div>
        )}
      </AnimatePresence>

      <div ref={shellRef} id="site-shell" className="min-h-screen flex flex-col bg-bg text-text">
        {children}
      </div>

      {swoop && (
        <div
          key={swoop.id}
          aria-hidden="true"
          className="fixed inset-0 z-[100] pointer-events-none overflow-hidden"
        >
          <div ref={cloneHostRef} className="fixed inset-0 overflow-hidden" />

          {swoop.direction === "down" ? (
            <motion.div
              initial={{ y: "-24vh" }}
              animate={{ y: "112vh" }}
              transition={{ duration: SWOOP_DURATION_MS / 1000, ease: [0.22, 1, 0.36, 1] }}
              className="fixed inset-x-0 top-0 flex flex-col items-center"
            >
              <div
                className="w-full h-[3px] blur-[1px]"
                style={{
                  background: `linear-gradient(90deg, transparent, ${swoop.accent}, #F5A623, ${swoop.accent}, transparent)`,
                  boxShadow: `0 0 28px 6px ${swoop.accent}66`,
                }}
              />
              <div className="-mt-20">
                <OwlyFlyingSwoop direction="down" accentColor={swoop.accent} />
              </div>
            </motion.div>
          ) : (
            <motion.div
              initial={{ x: swoop.direction === "rtl-sweep" ? "112vw" : "-26vw" }}
              animate={{ x: swoop.direction === "rtl-sweep" ? "-26vw" : "112vw" }}
              transition={{ duration: SWOOP_DURATION_MS / 1000, ease: [0.22, 1, 0.36, 1] }}
              className="fixed inset-y-0 left-0 flex items-center"
            >
              <div
                className="h-full w-[3px] blur-[1px]"
                style={{
                  background: `linear-gradient(180deg, transparent, ${swoop.accent}, #F5A623, ${swoop.accent}, transparent)`,
                  boxShadow: `0 0 28px 6px ${swoop.accent}66`,
                }}
              />
              <div className={swoop.direction === "rtl-sweep" ? "-ml-24" : "-ml-36"}>
                <OwlyFlyingSwoop direction={swoop.direction} accentColor={swoop.accent} />
              </div>
            </motion.div>
          )}
        </div>
      )}
    </SiteContext.Provider>
  );
}
