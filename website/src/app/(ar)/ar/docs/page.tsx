import type { Metadata } from "next";
import DocsClient from "@/components/pages/DocsClient";
import { COPY } from "@/lib/i18n";
import { buildFaqJsonLd, buildPairedAlternates, CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "التوثيق والاستضافة الذاتية والأسئلة الشائعة",
  description:
    "توثيق GhostKey من Owly Software (أولي): دليل البدء السريع، الاستضافة الذاتية لخادم Tor v3 الأعمى عبر Docker وUmbrel وStart9 وCasaOS وTerraform، دليل Ghost Relay، ودراسة جدوى P2P والأسئلة الشائعة.",
  alternates: buildPairedAlternates("/docs/", "ar"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/ar/docs/`,
    locale: "ar_EG",
    alternateLocale: ["en_US"],
    title: "التوثيق والأسئلة الشائعة · Owly Software (أولي / GhostKey)",
    description:
      "دليل التشغيل والاستضافة الذاتية لخادم Tor v3 الأعمى وتطبيق Ghost Relay والأسئلة الشائعة لتطبيق GhostKey من Owly Software (أولي).",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function ArabicDocsPage() {
  const faqJsonLd = buildFaqJsonLd(COPY.ar.docsPage.faqs, `${CANONICAL_ORIGIN}/ar/docs/`);
  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(faqJsonLd) }}
      />
      <DocsClient />
    </>
  );
}
