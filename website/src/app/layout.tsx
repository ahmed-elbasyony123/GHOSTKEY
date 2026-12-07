import type { Metadata } from "next";
import { Cairo, Inter, JetBrains_Mono } from "next/font/google";
import "./globals.css";
import { SiteProvider } from "@/components/providers/SiteProvider";
import { Navbar } from "@/components/layout/Navbar";
import { Footer } from "@/components/layout/Footer";
import { QuickPairHashHandler } from "@/components/pair/QuickPairHashHandler";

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

export const metadata: Metadata = {
  title: "GhostKey · owly.software — Embedded Tor & OpenPGP E2EE Messaging",
  description:
    "End-to-end encrypted messaging powered by OpenPGP (Ed25519/X25519), embedded Arti Tor (Rust), blind RAM-only relays, off-grid Mesh, and zero-knowledge Quick Pair.",
  metadataBase: new URL("https://www.owly.software"),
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
          <main className="flex-1">{children}</main>
          <Footer />
        </SiteProvider>
      </body>
    </html>
  );
}
