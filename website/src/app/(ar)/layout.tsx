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
    default: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor وOpenPGP",
    template: "%s · Owly Software (أولي / GhostKey)",
  },
  description:
    "تطبيق GhostKey من Owly Software (أولي / owly.software): مراسلة مشفّرة بالكامل ومفتوحة المصدر (MIT) لأندرويد والويب مع محرك Tor Arti المدمج بلغة Rust بدون Orbot أو VPN، وتشفير OpenPGP Ed25519/X25519، وخوادم RAM عمياء، وشبكة BLE/Wi-Fi Direct بدون إنترنت.",
  keywords: [
    "Owly Software",
    "Owly",
    "أولي",
    "owly.software",
    "GhostKey",
    "تطبيق مراسلة مشفر",
    "تراسل مشفر عبر Tor",
    "OpenPGP",
    "Arti Tor",
    "شبكة Mesh بدون إنترنت",
    "مراسلة خاصة أندرويد",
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
    url: `${CANONICAL_ORIGIN}/ar/`,
    siteName: "Owly Software (أولي) · GhostKey",
    locale: "ar_EG",
    alternateLocale: ["en_US"],
    title: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor وOpenPGP",
    description:
      "مراسلة مشفّرة بالكامل لأندرويد والويب من Owly Software (أولي) بمحرك Tor Arti المدمج بلغة Rust بدون Orbot، وتشفير OpenPGP، وخوادم RAM عمياء، وشبكة Mesh محلية.",
    images: [
      {
        url: OG_IMAGE_URL,
        width: 1200,
        height: 630,
        alt: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor وOpenPGP",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor",
    description:
      "تطبيق تراسل مشفّر مفتوح المصدر من Owly Software (أولي) مع محرك Tor Arti مدمج وخوادم RAM عمياء وشبكة Mesh بدون إنترنت.",
    images: [OG_IMAGE_URL],
  },
  icons: {
    icon: "/owly-guardian.svg",
  },
  verification: {
    google: GOOGLE_SITE_VERIFICATION,
  },
};

export default function ArabicRootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return <RootDocument lang="ar">{children}</RootDocument>;
}
