import type { Metadata, Viewport } from "next";
import { Cairo, Inter, JetBrains_Mono } from "next/font/google";
import "./globals.css";
import { SiteProvider } from "@/components/providers/SiteProvider";
import { Navbar } from "@/components/layout/Navbar";
import { Footer } from "@/components/layout/Footer";
import { QuickPairHashHandler } from "@/components/pair/QuickPairHashHandler";
import { RelayImportHashHandler } from "@/components/relay/RelayImportHashHandler";

import { CANONICAL_ORIGIN, OG_IMAGE_URL, ROOT_JSONLD_GRAPH } from "@/lib/seo";

const inter = Inter({
  subsets: ["latin"],
  variable: "--font-sans",
  display: "swap",
});

const cairo = Cairo({
  subsets: ["arabic", "latin"],
  variable: "--font-arabic",
  display: "swap",
});

const jetbrainsMono = JetBrains_Mono({
  subsets: ["latin"],
  variable: "--font-mono",
  display: "swap",
});

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: dark)", color: "#0F1724" },
    { media: "(prefers-color-scheme: light)", color: "#FFFFFF" },
  ],
};

export const metadata: Metadata = {
  title: {
    default: "GhostKey by Owly Software (owly.software) — Open-Source E2EE Tor & OpenPGP Messenger",
    template: "%s · GhostKey (owly.software)",
  },
  description:
    "GhostKey (owly.software) is an open-source MIT-licensed E2EE Tor messenger for Android & Web with embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only dead-drop relays, and off-grid BLE/Wi-Fi Direct mesh.",
  keywords: [
    "GhostKey",
    "owly.software",
    "Owly Software",
    "E2EE Tor messenger",
    "OpenPGP messenger",
    "Arti Tor Rust",
    "Android privacy messenger",
    "Blind dead-drop relay",
    "BLE Mesh messenger",
    "Wi-Fi Direct encrypted chat",
    "Zero-knowledge Quick Pair",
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
    siteName: "GhostKey · Owly Software (owly.software)",
    locale: "en_US",
    alternateLocale: ["ar_EG"],
    title: "GhostKey (owly.software) — Open-Source E2EE Tor & OpenPGP Messenger",
    description:
      "End-to-end encrypted Android & Web messenger powered by embedded Arti Tor in Rust (no Orbot/VPN), OpenPGP Ed25519/X25519, blind RAM-only relays, and off-grid BLE/Wi-Fi Direct mesh.",
    images: [
      {
        url: OG_IMAGE_URL,
        width: 1200,
        height: 630,
        alt: "GhostKey by Owly Software (owly.software) — Embedded Arti Tor & OpenPGP E2EE Messenger",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: "GhostKey (owly.software) — Embedded Arti Tor & OpenPGP E2EE Messenger",
    description:
      "Open-source E2EE Tor messenger for Android & Web. Embedded Rust Arti Tor (no Orbot/VPN), blind RAM-only relays, BLE/Wi-Fi Direct mesh & Panic Wipe.",
    images: [OG_IMAGE_URL],
  },
  icons: {
    icon: "/owly-guardian.svg",
  },
  verification: {
    google: "WWWZRi3f0J73v1Dzb5SNV4E5H864qH6X3wxpQTdsxYU",
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html
      lang="en"
      dir="ltr"
      data-theme="dark"
      suppressHydrationWarning
      className={`${inter.variable} ${cairo.variable} ${jetbrainsMono.variable}`}
    >
      <head>
        <script
          type="application/ld+json"
          dangerouslySetInnerHTML={{ __html: JSON.stringify(ROOT_JSONLD_GRAPH) }}
        />
      </head>
      <body>
        <SiteProvider>
          <Navbar />
          <QuickPairHashHandler />
          <RelayImportHashHandler />
          <main className="flex-1">{children}</main>
          <Footer />
        </SiteProvider>
      </body>
    </html>
  );
}
