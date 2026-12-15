import type { Metadata } from "next";
import SecurityClient from "@/components/pages/SecurityClient";
import { buildPairedAlternates, CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Security Architecture, Threat Model & Comparison",
  description:
    "Owly Software GhostKey security architecture: Embedded Rust Arti Tor, OpenPGP Ed25519/X25519, Blind RAM-only Dead-Drop Relay, BLE & Wi-Fi Direct off-grid mesh, anti-forensics, and comparison vs Signal, Telegram, and WhatsApp.",
  alternates: buildPairedAlternates("/security/", "en"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/security/`,
    locale: "en_US",
    alternateLocale: ["ar_EG"],
    title: "Security Architecture & Threat Model · Owly Software (GhostKey)",
    description:
      "Inspect GhostKey's embedded Arti Tor routing, OpenPGP Ed25519/X25519 cryptography, blind RAM-only relays, and off-grid mesh security.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function SecurityPage() {
  return <SecurityClient />;
}
