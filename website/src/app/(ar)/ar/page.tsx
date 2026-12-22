import type { Metadata } from "next";
import HomeClient from "@/components/pages/HomeClient";
import {
  buildFaqJsonLd,
  buildPairedAlternates,
  CANONICAL_ORIGIN,
  HOME_FAQS_AR,
  OG_IMAGE_URL,
} from "@/lib/seo";

export const metadata: Metadata = {
  title: {
    absolute: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor وOpenPGP",
  },
  description:
    "تطبيق GhostKey من Owly Software (أولي / owly.software): مراسلة مشفّرة بالكامل ومفتوحة المصدر (MIT) لأندرويد والويب مع محرك Tor Arti المدمج بلغة Rust بدون Orbot أو VPN، وتشفير OpenPGP Ed25519/X25519، وخوادم RAM عمياء، وشبكة BLE/Wi-Fi Direct بدون إنترنت.",
  alternates: buildPairedAlternates("/", "ar"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/ar/`,
    locale: "ar_EG",
    alternateLocale: ["en_US"],
    title: "Owly Software (أولي / GhostKey) — تطبيق مراسلة مشفر عبر Tor وOpenPGP",
    description:
      "مراسلة مشفّرة بالكامل لأندرويد والويب من Owly Software (أولي) بمحرك Tor Arti المدمج بلغة Rust بدون Orbot، وتشفير OpenPGP، وخوادم RAM عمياء، وشبكة Mesh محلية.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function ArabicHomePage() {
  const faqJsonLd = buildFaqJsonLd(HOME_FAQS_AR, `${CANONICAL_ORIGIN}/ar/`);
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
