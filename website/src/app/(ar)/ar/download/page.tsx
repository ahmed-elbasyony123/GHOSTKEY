import type { Metadata } from "next";
import DownloadClient from "@/components/pages/DownloadClient";
import { buildPairedAlternates, CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "تحميل تطبيق GhostKey و Ghost Relay APK الموقّع",
  description:
    "حمّل أحدث نسخ APK الموقّعة لتطبيق GhostKey وتطبيق Ghost Relay من Owly Software (أولي) عبر GitHub Releases لمعماريات arm64-v8a وarmeabi-v7a وx86_64 وx86 بدون خدمات Google وبدون تتبع.",
  alternates: buildPairedAlternates("/download/", "ar"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/ar/download/`,
    locale: "ar_EG",
    alternateLocale: ["en_US"],
    title: "تحميل GhostKey و Ghost Relay APK · Owly Software (أولي)",
    description:
      "تحميل نسخ أندرويد الموقّعة لتطبيق المراسلة المشفرة GhostKey وGhost Relay من Owly Software (أولي) برخصة MIT.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function ArabicDownloadPage() {
  return <DownloadClient />;
}
