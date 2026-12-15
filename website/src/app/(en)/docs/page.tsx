import type { Metadata } from "next";
import DocsClient from "@/components/pages/DocsClient";
import { COPY } from "@/lib/i18n";
import { buildFaqJsonLd, buildPairedAlternates, CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Documentation, Self-Hosting & FAQ",
  description:
    "Owly Software GhostKey documentation: Quick Start, Docker/Umbrel/Start9/CasaOS/Terraform Tor v3 blind relay self-hosting, Ghost Relay Android guide, Briar P2P feasibility study, and full FAQ.",
  alternates: buildPairedAlternates("/docs/", "en"),
  openGraph: {
    url: `${CANONICAL_ORIGIN}/docs/`,
    locale: "en_US",
    alternateLocale: ["ar_EG"],
    title: "Documentation, Self-Hosting & FAQ · Owly Software (GhostKey)",
    description:
      "Self-host a RAM-only Tor v3 blind relay with Docker or Ghost Relay, explore the P2P feasibility study, and read the full GhostKey FAQ.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function DocsPage() {
  const faqJsonLd = buildFaqJsonLd(COPY.en.docsPage.faqs, `${CANONICAL_ORIGIN}/docs/`);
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
