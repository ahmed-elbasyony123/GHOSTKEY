import type { Metadata } from "next";
import SecurityClient from "./SecurityClient";
import { CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Security Architecture, Threat Model & Comparison",
  description:
    "GhostKey security architecture: Embedded Rust Arti Tor, OpenPGP Ed25519/X25519, Blind RAM-only Dead-Drop Relay, BLE & Wi-Fi Direct off-grid mesh, anti-forensics, and comparison vs Signal, Telegram, and WhatsApp.",
  alternates: {
    canonical: `${CANONICAL_ORIGIN}/security/`,
  },
  openGraph: {
    url: `${CANONICAL_ORIGIN}/security/`,
    title: "Security Architecture & Threat Model · GhostKey (owly.software)",
    description:
      "Inspect GhostKey's embedded Arti Tor routing, OpenPGP Ed25519/X25519 cryptography, blind RAM-only relays, and off-grid mesh security.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function SecurityPage() {
  return <SecurityClient />;
}
