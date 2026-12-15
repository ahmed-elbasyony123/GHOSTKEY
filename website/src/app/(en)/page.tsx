import type { Metadata } from "next";
import HomeClient from "@/components/pages/HomeClient";
import {
  buildFaqJsonLd,
  buildPairedAlternates,
  CANONICAL_ORIGIN,
  HOME_FAQS_EN,
  OG_IMAGE_URL,
} from "@/lib/seo";

export const metadata: Metadata = {
  title: {
    absolute: "Owly Software — GhostKey Encrypted Tor & OpenPGP Messenger",
  },
  description:
    "Owly Software (owly.software) builds GhostKey, an open-source MIT-licensed E2EE Tor messenger for Android & Web with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only dead-drop relays, and off-grid BLE/Wi-Fi Direct mesh.",
  alternates: buildPairedAlternates("/", "en"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/`,
    locale: "en_US",
    alternateLocale: ["ar_EG"],
    title: "Owly Software — GhostKey Encrypted Tor & OpenPGP Messenger",
    description:
      "End-to-end encrypted Android & Web messenger by Owly Software with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only relays, and off-grid BLE/Wi-Fi Direct mesh.",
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
