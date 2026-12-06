"use client";

import React from "react";
import { motion } from "framer-motion";
import { Bluetooth, Radio, Wifi, WifiOff } from "lucide-react";
import { useSite } from "@/components/providers/SiteProvider";

export function MeshRadar() {
  const { t } = useSite();

  return (
    <div className="rounded-3xl bg-surface border border-border p-6 sm:p-8 grid grid-cols-1 lg:grid-cols-2 gap-8 items-center">
      {/* Animated Radar Visualization */}
      <div className="relative mx-auto w-64 h-64 sm:w-72 sm:h-72 rounded-full bg-[#08131E] border border-[#22B2F5]/35 flex items-center justify-center overflow-hidden shadow-inner">
        {[1, 2, 3].map((ring) => (
          <motion.div
            key={ring}
            animate={{ scale: [0.4, 1.15], opacity: [0.65, 0] }}
            transition={{
              duration: 3,
              repeat: Infinity,
              delay: ring * 0.9,
              ease: "easeOut",
            }}
            className="absolute inset-4 rounded-full border border-[#22B2F5]/60"
          />
        ))}

        {/* Rotating Radar Sweep */}
        <motion.div
          animate={{ rotate: 360 }}
          transition={{ duration: 5, repeat: Infinity, ease: "linear" }}
          className="absolute inset-0 rounded-full"
          style={{
            background:
              "conic-gradient(from 0deg, rgba(34,178,245,0.28) 0deg, rgba(34,178,245,0) 68deg, transparent 360deg)",
          }}
        />

        {/* Center Offline Badge */}
        <div className="relative z-10 w-14 h-14 rounded-2xl bg-[#10243A] border border-[#F5A623]/60 flex flex-col items-center justify-center text-[#F5A623] shadow-lg">
          <WifiOff className="w-5 h-5" />
          <span className="text-[9px] font-mono mt-0.5">NO NET</span>
        </div>

        {/* Peer Nodes */}
        <motion.div
          animate={{ y: [-3, 3, -3] }}
          transition={{ duration: 2.6, repeat: Infinity }}
          className="absolute top-10 left-12 px-2 py-1 rounded-lg bg-[#10243A] border border-[#22B2F5]/50 text-[10px] font-mono text-[#22B2F5]"
        >
          BLE ~100m
        </motion.div>
        <motion.div
          animate={{ y: [3, -3, 3] }}
          transition={{ duration: 3.1, repeat: Infinity }}
          className="absolute bottom-12 right-8 px-2 py-1 rounded-lg bg-[#10243A] border border-[#30D158]/50 text-[10px] font-mono text-[#30D158]"
        >
          P2P ~200m
        </motion.div>
        <motion.div
          animate={{ x: [-2, 2, -2] }}
          transition={{ duration: 2.2, repeat: Infinity }}
          className="absolute top-16 right-10 px-2 py-1 rounded-lg bg-[#10243A] border border-[#F5A623]/50 text-[10px] font-mono text-[#F5A623]"
        >
          LAN mDNS
        </motion.div>
      </div>

      {/* Mesh Transports List */}
      <div className="space-y-4">
        <div>
          <h3 className="text-2xl font-extrabold text-text">{t.securityPage.meshTitle}</h3>
          <p className="text-sm text-muted mt-1">{t.securityPage.meshSub}</p>
        </div>

        <div className="space-y-3">
          {t.securityPage.meshNodes.map((node, i) => {
            const Icon = i === 0 ? Bluetooth : i === 1 ? Radio : Wifi;
            return (
              <div
                key={node.name}
                className="rounded-2xl bg-bg border border-border p-4 flex items-start gap-3.5"
              >
                <div className="w-10 h-10 rounded-xl bg-accent-soft text-accent flex items-center justify-center shrink-0">
                  <Icon className="w-5 h-5" />
                </div>
                <div className="space-y-0.5">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-sm text-text">{node.name}</span>
                    <span className="text-[11px] font-mono px-2 py-0.5 rounded-full bg-surface border border-border text-accent">
                      {node.range}
                    </span>
                  </div>
                  <p className="text-xs text-muted leading-relaxed">{node.desc}</p>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
