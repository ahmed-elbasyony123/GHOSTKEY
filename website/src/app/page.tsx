import type { Metadata } from "next";
import HomeClient from "./HomeClient";
import { buildFaqJsonLd, CANONICAL_ORIGIN, HOME_FAQS_EN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "GhostKey by Owly Software (owly.software) — Open-Source E2EE Tor & OpenPGP Messenger",
  description:
    "GhostKey (owly.software) is an open-source MIT-licensed E2EE Tor messenger for Android & Web with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only dead-drop relays, and off-grid BLE/Wi-Fi Direct mesh.",
  alternates: {
    canonical: `${CANONICAL_ORIGIN}/`,
  },
  openGraph: {
    url: `${CANONICAL_ORIGIN}/`,
    title: "GhostKey (owly.software) — Open-Source E2EE Tor & OpenPGP Messenger",
    description:
      "End-to-end encrypted Android & Web messenger with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only relays, and off-grid BLE/Wi-Fi Direct mesh.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function HomePage() {
  const faqJsonLd = buildFaqJsonLd(HOME_FAQS_EN, `${CANONICAL_ORIGIN}/`);
  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(faqJsonLd) }}
      />
      <HomeClient />
    </>
  );
}
