import type { Metadata } from "next";
import RelayClient from "./RelayClient";
import { CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Zero-Knowledge Relay Import Portal (#relay=)",
  description:
    "Parse, validate, and generate one-tap GhostKey Tor v3 (.onion) or HTTPS blind relay import links and QR codes strictly client-side via #relay= URL fragments.",
  alternates: {
    canonical: `${CANONICAL_ORIGIN}/relay/`,
  },
  openGraph: {
    url: `${CANONICAL_ORIGIN}/relay/`,
    title: "Relay Import Portal · GhostKey (owly.software)",
    description:
      "Import self-hosted Tor v3 .onion or Ghost Relay endpoints into GhostKey without sending relay addresses to any server.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function RelayPage() {
  return <RelayClient />;
}
