import React from "react";
import { Cairo, Inter, JetBrains_Mono } from "next/font/google";
import "@/app/globals.css";
import { SiteProvider } from "@/components/providers/SiteProvider";
import { Navbar } from "@/components/layout/Navbar";
import { Footer } from "@/components/layout/Footer";
import { QuickPairHashHandler } from "@/components/pair/QuickPairHashHandler";
import { RelayImportHashHandler } from "@/components/relay/RelayImportHashHandler";
import { ROOT_JSONLD_GRAPH } from "@/lib/seo";
import type { Lang } from "@/lib/i18n";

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

export function RootDocument({
  lang,
  children,
}: {
  lang: Lang;
  children: React.ReactNode;
}) {
  const dir = lang === "ar" ? "rtl" : "ltr";

  return (
    <html
      lang={lang}
      dir={dir}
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
        <SiteProvider initialLang={lang}>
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
