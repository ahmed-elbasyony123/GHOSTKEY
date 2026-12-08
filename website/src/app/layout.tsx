import type { Metadata, Viewport } from "next";
import { Cairo, Inter, JetBrains_Mono } from "next/font/google";
import "./globals.css";
import { SiteProvider } from "@/components/providers/SiteProvider";
import { Navbar } from "@/components/layout/Navbar";
import { Footer } from "@/components/layout/Footer";
import { QuickPairHashHandler } from "@/components/pair/QuickPairHashHandler";
import { RelayImportHashHandler } from "@/components/relay/RelayImportHashHandler";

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
    default: "GhostKey · owly.software — Embedded Tor & OpenPGP E2EE Messaging",
    template: "%s · GhostKey (owly.software)",
  },
  description:
    "End-to-end encrypted messaging powered by OpenPGP (Ed25519/X25519), embedded Arti Tor (Rust), blind RAM-only relays, off-grid Mesh, zero-leak in-app PDF viewer, and zero-knowledge Quick Pair.",
  keywords: [
    "GhostKey",
    "owly.software",
    "OpenPGP",
    "Arti Tor",
    "Rust Tor",
    "E2EE messaging",
    "Android privacy messenger",
    "BLE Mesh",
    "Zero-knowledge Quick Pair",
  ],
  metadataBase: new URL("https://www.owly.software"),
  openGraph: {
    type: "website",
    url: "https://www.owly.software",
    siteName: "GhostKey · owly.software",
    title: "GhostKey — Embedded Tor & OpenPGP E2EE Messaging",
    description:
      "Zero trace. Zero trust relays. Native Android messaging with embedded Rust Arti Tor, OpenPGP Ed25519/X25519, off-grid Mesh, and zero-leak media.",
  },
  twitter: {
    card: "summary_large_image",
    title: "GhostKey · owly.software",
    description:
      "Embedded Arti Tor + OpenPGP E2EE messaging for Android. Blind RAM-only relays, off-grid Mesh & Panic Wipe.",
  },
  icons: {
    icon: "/owly-guardian.svg",
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html
      lang="ar"
      dir="rtl"
      data-theme="dark"
      suppressHydrationWarning
      className={`${inter.variable} ${cairo.variable} ${jetbrainsMono.variable}`}
    >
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
