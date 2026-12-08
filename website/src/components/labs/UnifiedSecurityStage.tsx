"use client";

import React, { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Eye, Lock, Radio, ShieldAlert } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";
import { OwlyGuardian } from "@/components/owly/OwlyGuardian";
import {
  OwlyNightVisionXRay,
  PanicWipeAndShieldLabs,
  PoisonedRelayDefenseLab,
  TorPacketFlightLab,
} from "@/components/labs/SecurityLabs";

type LabTab = "flight" | "xray" | "vault" | "relay";

export function UnifiedSecurityStage() {
  const { lang, owlyMood } = useSite();
  const [tab, setTab] = useState<LabTab>("flight");

  const tabs: Array<{ id: LabTab; labelAr: string; labelEn: string; icon: React.ComponentType<{ className?: string }> }> = [
    { id: "flight", labelAr: "مسار Tor والرسالة", labelEn: "Tor Packet Flight", icon: Radio },
    { id: "relay", labelAr: "صد الخادم المسموم", labelEn: "Zero-Trust Relay Guard", icon: ShieldAlert },
    { id: "xray", labelAr: "عدسة الرؤية الليلية", labelEn: "Night-Vision X-Ray", icon: Eye },
    { id: "vault", labelAr: "درع الشاشة و Panic Wipe", labelEn: "Shield & Panic Wipe", icon: Lock },
  ];

  return (
    <div className="space-y-6">
      {/* Clean Animated Tab Switcher */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="inline-flex flex-wrap gap-1.5 p-1.5 rounded-2xl bg-surface border border-border">
          {tabs.map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={`relative inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-colors ${
                  active ? "text-white" : "text-muted hover:text-text"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="lab-tab-pill"
                    transition={{ type: "spring", stiffness: 360, damping: 28 }}
                    className="absolute inset-0 rounded-xl bg-accent shadow-sm"
                  />
                )}
                <Icon className="w-3.5 h-3.5 relative z-10" />
                <span className="relative z-10">
                  {lang === "ar" ? item.labelAr : item.labelEn}
                </span>
              </button>
            );
          })}
        </div>

        {/* Contextual Reactive Owly Mini-Companion inside the Lab */}
        {tab === "vault" && (
          <motion.div
            initial={{ opacity: 0, scale: 0.9 }}
            animate={{ opacity: 1, scale: 1 }}
            className="flex items-center gap-3 px-4 py-1.5 rounded-2xl bg-surface border border-border"
          >
            <OwlyGuardian mood={owlyMood} size={52} interactive={false} />
            <div className="text-xs">
              <div className="font-bold text-text">
                {lang === "ar" ? "استجابة Owly المباشرة" : "Live Owly Reaction"}
              </div>
              <div className="font-mono text-[11px] text-accent">{owlyMood}</div>
            </div>
          </motion.div>
        )}
      </div>

      {/* Smooth Animated Stage Panel */}
      <AnimatePresence mode="wait">
        <motion.div
          key={tab}
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -10 }}
          transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
        >
          {tab === "flight" && <TorPacketFlightLab />}
          {tab === "relay" && <PoisonedRelayDefenseLab />}
          {tab === "xray" && <OwlyNightVisionXRay />}
          {tab === "vault" && <PanicWipeAndShieldLabs />}
        </motion.div>
      </AnimatePresence>
    </div>
  );
}
