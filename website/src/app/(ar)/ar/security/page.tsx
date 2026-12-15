import type { Metadata } from "next";
import SecurityClient from "@/components/pages/SecurityClient";
import { buildPairedAlternates, CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "الأمان والمعمارية ونموذج التهديد",
  description:
    "معمارية الأمان في GhostKey من Owly Software (أولي): محرك Tor Arti المدمج بلغة Rust، وتشفير OpenPGP Ed25519/X25519، وخادم RAM أعمى، وشبكة BLE/Wi-Fi Direct بدون إنترنت، ومقارنة تقنية مع Signal وTelegram وWhatsApp.",
  alternates: buildPairedAlternates("/security/", "ar"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/ar/security/`,
    locale: "ar_EG",
    alternateLocale: ["en_US"],
    title: "الأمان والمعمارية · Owly Software (أولي / GhostKey)",
    description:
      "استكشف محرك Tor Arti المدمج، وتشفير OpenPGP Ed25519/X25519، وخوادم RAM العمياء، وشبكة Mesh المحلية في GhostKey من Owly Software (أولي).",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function ArabicSecurityPage() {
  return <SecurityClient />;
}
