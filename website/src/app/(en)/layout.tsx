import type { Metadata, Viewport } from "next";
import { RootDocument } from "@/components/layout/RootDocument";
import { CANONICAL_ORIGIN, GOOGLE_SITE_VERIFICATION, OG_IMAGE_URL } from "@/lib/seo";

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: dark)", color: "#0F1724" },
    { media: "(prefers-color-scheme: light)", color: "#FFFFFF" },
  ],
};

export const metadata: Metadata = {
  title: {
    default: "Owly Software — GhostKey Encrypted Tor & OpenPGP Messenger",
    template: "%s · Owly Software (GhostKey)",
  },
  description:
    "Owly Software (owly.software) builds GhostKey, an open-source MIT-licensed E2EE Tor messenger for Android & Web with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only dead-drop relays, and off-grid BLE/Wi-Fi Direct mesh.",
  keywords: [
    "Owly Software",
    "Owly",
    "owly.software",
    "GhostKey",
    "أولي",
    "E2EE Tor messenger",
    "OpenPGP messenger",
    "Arti Tor Rust",
    "Android privacy messenger",
    "Blind dead-drop relay",
    "BLE Mesh messenger",
    "Wi-Fi Direct encrypted chat",
  ],
  metadataBase: new URL(CANONICAL_ORIGIN),
  robots: {
    index: true,
    follow: true,
    googleBot: {
      index: true,
      follow: true,
      "max-snippet": -1,
      "max-image-preview": "large",
      "max-video-preview": -1,
    },
  },
  openGraph: {
    type: "website",
    url: `${CANONICAL_ORIGIN}/`,
    siteName: "Owly Software · GhostKey",
    locale: "en_US",
    alternateLocale: ["ar_EG"],
    title: "Owly Software — GhostKey Encrypted Tor & OpenPGP Messenger",
    description:
      "End-to-end encrypted Android & Web messenger by Owly Software powered by embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only relays, and off-grid BLE/Wi-Fi Direct mesh.",
    images: [
      {
        url: OG_IMAGE_URL,
        width: 1200,
        height: 630,
        alt: "Owly Software — GhostKey Embedded Arti Tor & OpenPGP E2EE Messenger",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: "Owly Software — GhostKey Encrypted Tor & OpenPGP Messenger",
    description:
      "Open-source E2EE Tor messenger by Owly Software for Android & Web. Embedded Rust Arti Tor (no Orbot/VPN), blind RAM-only relays, BLE/Wi-Fi Direct mesh & Panic Wipe.",
    images: [OG_IMAGE_URL],
  },
  icons: {
    icon: "/owly-guardian.svg",
  },
  verification: {
    google: GOOGLE_SITE_VERIFICATION,
  },
};

export default function EnglishRootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return <RootDocument lang="en">{children}</RootDocument>;
}
