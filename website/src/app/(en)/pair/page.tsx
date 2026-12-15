import type { Metadata } from "next";
import PairClient from "./PairClient";
import { CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Zero-Knowledge Quick Pair Portal (#pair=)",
  description:
    "Inspect and open GhostKey 5-minute Quick Pair invite codes locally in your browser. URL #pair= fragments never leave your device or touch web servers.",
  alternates: {
    canonical: `${CANONICAL_ORIGIN}/pair/`,
  },
  openGraph: {
    url: `${CANONICAL_ORIGIN}/pair/`,
    title: "Quick Pair Portal · GhostKey (owly.software)",
    description:
      "Zero-knowledge client-side Quick Pair inspector and QR generator for GhostKey encrypted chats.",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function PairPage() {
  return <PairClient />;
}
