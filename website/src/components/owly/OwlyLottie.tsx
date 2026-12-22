"use client";

import React, { useEffect, useRef, useState } from "react";
import type { AnimationItem } from "lottie-web";

export type OwlyScene =
  | "waving"
  | "curious"
  | "shy_pin"
  | "keygen"
  | "verified"
  | "locked"
  | "tor_stealth"
  | "mesh_radar"
  | "ram_ghost";

interface OwlyLottieProps {
  scene: OwlyScene;
  size?: number;
  /**
   * "loop": continuous gentle loop (Hero, dialogs, stages).
   * "hover-and-view": Telegram-style — plays once when scrolled into view,
   * and replays cleanly on hover or click so feature grids stay calm.
   */
  playMode?: "loop" | "hover-and-view";
  /** Optional external trigger counter to replay from frame 0 */
  replayKey?: number;
  className?: string;
  label?: string;
}

const jsonCache = new Map<string, Promise<object>>();

function loadSceneJson(scene: OwlyScene): Promise<object> {
  const url = `/lottie/owly_${scene}.json`;
  const cached = jsonCache.get(url);
  if (cached) return cached;
  const promise = fetch(url).then((res) => {
    if (!res.ok) throw new Error(`Failed to load ${url}: ${res.status}`);
    return res.json();
  });
  jsonCache.set(url, promise);
  return promise;
}

export function OwlyLottie({
  scene,
  size = 120,
  playMode = "loop",
  replayKey = 0,
  className = "",
  label = "Owly mascot animation",
}: OwlyLottieProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const animRef = useRef<AnimationItem | null>(null);
  const [inView, setInView] = useState(playMode === "loop");
  const [reducedMotion, setReducedMotion] = useState(false);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const mq = window.matchMedia("(prefers-reduced-motion: reduce)");
    setReducedMotion(mq.matches);
    const onChange = (e: MediaQueryListEvent) => setReducedMotion(e.matches);
    mq.addEventListener("change", onChange);
    return () => mq.removeEventListener("change", onChange);
  }, []);

  useEffect(() => {
    if (playMode !== "hover-and-view" || !containerRef.current) {
      setInView(true);
      return;
    }
    const el = containerRef.current;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          setInView(true);
          observer.disconnect();
        }
      },
      { rootMargin: "40px 0px", threshold: 0.15 }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [playMode]);

  useEffect(() => {
    let cancelled = false;
    const container = containerRef.current;
    if (!container) return;

    Promise.all([
      import("lottie-web/build/player/lottie_svg").then((m) => m.default ?? m),
      loadSceneJson(scene),
    ])
      .then(([lottie, animationData]) => {
        if (cancelled || !containerRef.current) return;
        animRef.current?.destroy();

        const anim = lottie.loadAnimation({
          container: containerRef.current,
          renderer: "svg",
          loop: playMode === "loop" && !reducedMotion,
          autoplay: !reducedMotion && (playMode === "loop" || inView),
          animationData: structuredClone(animationData),
          rendererSettings: {
            preserveAspectRatio: "xMidYMid meet",
            progressiveLoad: false,
          },
        });

        if (reducedMotion) {
          anim.goToAndStop(0, true);
        }

        animRef.current = anim;
      })
      .catch(() => {
        // Silent fallback: container remains clean if network aborted during unmount
      });

    return () => {
      cancelled = true;
      animRef.current?.destroy();
      animRef.current = null;
    };
  }, [scene, playMode, reducedMotion]);

  // Trigger first play when entering viewport in hover-and-view mode
  useEffect(() => {
    if (playMode === "hover-and-view" && inView && !reducedMotion && animRef.current) {
      animRef.current.goToAndPlay(0, true);
    }
  }, [inView, playMode, reducedMotion]);

  // Trigger replay when parent increments replayKey (e.g. card hover or click)
  useEffect(() => {
    if (replayKey > 0 && !reducedMotion && animRef.current) {
      animRef.current.goToAndPlay(0, true);
    }
  }, [replayKey, reducedMotion]);

  const handleReplay = () => {
    if (reducedMotion || !animRef.current) return;
    animRef.current.goToAndPlay(0, true);
  };

  return (
    <div
      ref={containerRef}
      role="img"
      aria-label={label}
      onClick={handleReplay}
      onMouseEnter={playMode === "hover-and-view" ? handleReplay : undefined}
      style={{ width: size, height: size }}
      className={`relative select-none flex items-center justify-center cursor-pointer [&_svg]:w-full [&_svg]:h-full ${className}`}
    />
  );
}
