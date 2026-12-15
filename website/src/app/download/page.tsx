import type { Metadata } from "next";
import DownloadClient from "./DownloadClient";
import { CANONICAL_ORIGIN, OG_IMAGE_URL } from "@/lib/seo";

export const metadata: Metadata = {
  title: "Download Signed Android APKs & Ghost Relay",
  description:
    "Download signed GhostKey and Ghost Relay Android APKs (arm64-v8a, armeabi-v7a, x86_64, x86) from GitHub Releases with zero Google Play Services, plus F-Droid build metadata.",
  alternates: {
    canonical: `${CANONICAL_ORIGIN}/download/`,
  },
  openGraph: {
    url: `${CANONICAL_ORIGIN}/download/`,
    title: "Download GhostKey & Ghost Relay APKs · owly.software",
    description:
      "Get the latest signed Android APKs for GhostKey and Ghost Relay (MIT open source, zero trackers, embedded Arti Tor).",
    images: [{ url: OG_IMAGE_URL, width: 1200, height: 630 }],
  },
};

export default function DownloadPage() {
  return <DownloadClient />;
}
