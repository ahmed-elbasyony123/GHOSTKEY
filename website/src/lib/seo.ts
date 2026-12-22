export const CANONICAL_ORIGIN = "https://www.owly.software";
export const GITHUB_REPO_URL = "https://github.com/ahmed-elbasyony123/GHOSTKEY";
export const GITHUB_RELEASES_URL = `${GITHUB_REPO_URL}/releases`;
export const OG_IMAGE_URL = `${CANONICAL_ORIGIN}/og-card.png`;
export const INDEXNOW_KEY = "8bbd1f6fc3c3dbddcd42357902097fec";

export interface FaqEntry {
  q: string;
  a: string;
}

export interface SpecRow {
  categoryEn: string;
  categoryAr: string;
  specEn: string;
  specAr: string;
  detailsEn: string;
  detailsAr: string;
}

export const HOME_SPEC_ROWS: SpecRow[] = [
  {
    categoryEn: "Tor Onion Routing",
    categoryAr: "توجيه Tor المدمج",
    specEn: "Embedded Arti (Rust) in-process",
    specAr: "محرك Arti (Rust) مدمج ذاتياً",
    detailsEn:
      "Runs The Tor Project's official Rust client via JNI with zero external Orbot or VPN dependency, plus Fail-Closed Tor DNS and Cloudflare/Quad9 DoH.",
    detailsAr:
      "يعمل محرك Tor الرسمي بلغة Rust داخل التطبيق عبر JNI بدون Orbot أو VPN، مع حجب OS DNS عبر DoH (Cloudflare وQuad9).",
  },
  {
    categoryEn: "End-to-End Cryptography",
    categoryAr: "التشفير الشامل (E2EE)",
    specEn: "OpenPGP Ed25519 + X25519 & AES-256-GCM",
    specAr: "OpenPGP Ed25519 + X25519 وAES-256-GCM",
    detailsEn:
      "Sign-then-Encrypt with mandatory SEIPD/MDC integrity checks, 30-digit Safety Numbers, monotonic seq anti-replay, and signed E2EE delivery receipts.",
    detailsAr:
      "توقيع ثم تشفير مع تحقق SEIPD/MDC، ورموز أمان من 30 رقماً، وعدّادات seq ضد إعادة البث، وإيصالات تسليم موقّعة.",
  },
  {
    categoryEn: "Relay Architecture",
    categoryAr: "معمارية الخادم الأعمى",
    specEn: "Blind Dead-Drop Relay (RAM-Only)",
    specAr: "خادم أعمى في الذاكرة (RAM فقط)",
    detailsEn:
      "Random 32-byte dropId mailboxes with SHA-256(readToken) auth, fixed bucket padding (512 B / 16 KB), ACK-based deletion, and self-hosting via Docker or Ghost Relay.",
    detailsAr:
      "صناديق بـ dropId عشوائي وتوثيق SHA-256(readToken)، وحشو ثابت (512B/16KB)، وحذف فوري بعد ACK، مع استضافة ذاتية عبر Docker أو Ghost Relay.",
  },
  {
    categoryEn: "Off-Grid Mesh",
    categoryAr: "الشبكة المحلية بدون إنترنت",
    specEn: "BLE Mesh (~100m), Wi-Fi Direct (~200m), LAN mDNS",
    specAr: "BLE Mesh (~100م)، Wi-Fi Direct (~200م)، وLAN",
    detailsEn:
      "Communicate when the internet or Tor is unreachable using the exact same Wire Protocol v2 and OpenPGP encryption with zero servers.",
    detailsAr:
      "تواصل مشفّر بالكامل عند انقطاع الإنترنت بنفس بروتوكول Wire v2 وتشفير OpenPGP بدون أي خادم.",
  },
  {
    categoryEn: "Local Anti-Forensics",
    categoryAr: "الحماية المادية ومكافحة التتبع",
    specEn: "Android Keystore, Duress PIN, Panic Wipe",
    specAr: "Android Keystore وDuress PIN وPanic Wipe",
    detailsEn:
      "Hardware-backed AES-256-GCM storage, Ephemeral RAM-only Identity, Protected RAM-only Media (allowSave=false default), FLAG_SECURE, and zero-overwrite temp shredding.",
    detailsAr:
      "تخزين مشفّر بـ AES-256-GCM عبر Keystore، وهوية مؤقتة في RAM، ووسائط محمية في الذاكرة، وحظر لقطات الشاشة FLAG_SECURE، ومسح صفري للملفات المؤقتة.",
  },
  {
    categoryEn: "Platforms, Languages & License",
    categoryAr: "المنصات واللغات والرخصة",
    specEn: "Android + Web · English & Arabic · MIT License",
    specAr: "أندرويد + ويب · العربية والإنجليزية · رخصة MIT",
    detailsEn:
      "Native Kotlin/Compose Android app (zero Google Play Services, zero telemetry), self-hosted OpenPGP.js Web Client (SHA-384 SRI), 100% bilingual EN/AR.",
    detailsAr:
      "تطبيق أندرويد أصلي بـ Kotlin/Compose بدون خدمات Google أو تتبع، وعميل ويب مستقل بـ OpenPGP.js، ودعم كامل للعربية والإنجليزية.",
  },
];

export const HOME_FAQS_EN: FaqEntry[] = [
  {
    q: "What is GhostKey (owly.software) and how is it different from other 'Owly' apps?",
    a: "GhostKey by Owly Software (https://www.owly.software/) is an open-source (MIT License) end-to-end encrypted messenger for Android and Web with an embedded Rust Arti Tor engine, OpenPGP cryptography, blind RAM-only relays, and off-grid mesh networking. It is unrelated to other apps named Owly such as screen-awake utilities or parenting tools.",
  },
  {
    q: "Does GhostKey require Orbot or an external VPN to route over Tor?",
    a: "No. GhostKey embeds The Tor Project's official Rust Tor implementation (Arti) directly in-process via JNI, routing traffic over Tor v3 onion circuits with Fail-Closed DNS and Cloudflare/Quad9 DoH — no Orbot or external VPN is needed.",
  },
  {
    q: "How does the Blind Dead-Drop Relay protect privacy?",
    a: "The Node.js relay holds encrypted envelopes strictly in volatile RAM indexed by random 32-byte dropIds and SHA-256 hashed readTokens. Messages use fixed bucket padding (512 B / 16 KB) and are deleted immediately upon recipient ACK or TTL expiry. You can also self-host via Docker/Umbrel/Start9/CasaOS or run the companion Ghost Relay Android app.",
  },
  {
    q: "Can GhostKey send messages without an internet connection?",
    a: "Yes. GhostKey includes three local off-grid transports — multi-hop BLE Mesh (~100m), Wi-Fi Direct P2P (~200m), and local Wi-Fi LAN mDNS — all using the same Wire Protocol v2 and OpenPGP end-to-end encryption.",
  },
  {
    q: "What cryptography does GhostKey use, and what are its known limitations?",
    a: "GhostKey uses standard OpenPGP (Bouncy Castle 1.78 on Android, OpenPGP.js v6 on Web) with Ed25519 signing keys, X25519 encryption subkeys, SEIPD/MDC integrity checks, AES-256-GCM group encryption, and 30-digit Safety Numbers. As documented in the security audit table, forward secrecy is partial (OpenPGP asymmetric subkeys rather than a per-message Double Ratchet), and relay operators can observe random dropId timing/size metadata unless mitigated with self-hosting or split/backup relays.",
  },
  {
    q: "Which platforms and languages does GhostKey support?",
    a: "GhostKey is MIT-licensed open-source software supporting native Android (signed APKs for arm64-v8a, armeabi-v7a, x86_64, x86 on GitHub Releases with zero Google Play Services) and a self-hosted Web Client, with 100% bilingual English and Arabic (RTL) support.",
  },
];

export const HOME_FAQS_AR: FaqEntry[] = [
  {
    q: "ما هو GhostKey (owly.software) وكيف يختلف عن تطبيقات أخرى تحمل اسم Owly؟",
    a: "GhostKey من تطوير Owly Software (https://www.owly.software/) هو تطبيق تراسل مفتوح المصدر (رخصة MIT) مشفّر بالكامل لأندرويد والويب مع محرك Tor Arti المدمج بلغة Rust وتشفير OpenPGP وخوادم RAM عمياء وشبكة Mesh محلية. لا يرتبط بأي تطبيقات أخرى تحمل اسم Owly مثل أدوات إبقاء الشاشة مضاءة أو التطبيقات التعليمية.",
  },
  {
    q: "هل يحتاج GhostKey إلى تطبيق Orbot أو VPN خارجي للعمل عبر Tor؟",
    a: "لا. يدمج GhostKey محرك Tor الرسمي بلغة Rust (Arti) مباشرة داخل التطبيق عبر JNI مع عزل DNS وCloudflare/Quad9 DoH، دون الحاجة لتثبيت Orbot أو أي VPN خارجي.",
  },
  {
    q: "كيف يحمي الخادم الأعمى (Blind Dead-Drop Relay) خصوصيتك؟",
    a: "يحتفظ الخادم بالرسائل المشفرة في الذاكرة العشوائية (RAM) فقط تحت معرفات dropId عشوائية وتوثيق SHA-256(readToken) مع حشو ثابت (512B/16KB)، ويحذفها فور تأكيد الاستلام (ACK). يمكنك أيضاً استضافة خادمك عبر Docker أو استخدام تطبيق Ghost Relay على أندرويد.",
  },
  {
    q: "هل يعمل GhostKey عند انقطاع الإنترنت بالكامل؟",
    a: "نعم. يدعم ثلاث طبقات نقل محلية بدون خادم أو إنترنت: BLE Mesh (~100م)، Wi-Fi Direct (~200م)، وWi-Fi LAN عبر mDNS بنفس التشفير الشامل OpenPGP.",
  },
  {
    q: "ما هو التشفير المستخدم وما هي القيود الأمنية المعلنة بشفافية؟",
    a: "يستخدم GhostKey تشفير OpenPGP القياسي بمفاتيح Ed25519 للتوقيع وX25519 للتشفير مع AES-256-GCM للمجموعات ورموز أمان من 30 رقماً. وكما هو موثق بشفافية، فإن السرية الأمامية جزئية (مفاتيح OpenPGP فرعية وليست Double Ratchet لكل رسالة)، ويمكن لمشغل الخادم ملاحظة توقيت وأحجام الحزم المحشوة ما لم تستضف خادمك أو تستخدم خادماً احتياطياً.",
  },
  {
    q: "ما هي المنصات واللغات المدعومة في GhostKey؟",
    a: "تطبيق GhostKey مفتوح المصدر تحت رخصة MIT ويعمل على أندرويد (نسخ APK موقّعة لمعماريات arm64-v8a وarmeabi-v7a وx86_64 وx86 بدون خدمات Google) مع عميل ويب ذاتي الاستضافة، ويدعم اللغتين العربية (RTL) والإنجليزية بالكامل.",
  },
];

export const GOOGLE_SITE_VERIFICATION = "WWWZRi3f0J73v1Dzb5SNV4E5H864qH6X3wxpQTdsxYU";

export function buildPairedAlternates(enPath: "/" | "/security/" | "/download/" | "/docs/", lang: "en" | "ar") {
  const enUrl = `${CANONICAL_ORIGIN}${enPath}`;
  const arUrl = `${CANONICAL_ORIGIN}${enPath === "/" ? "/ar/" : `/ar${enPath}`}`;
  return {
    canonical: lang === "ar" ? arUrl : enUrl,
    languages: {
      en: enUrl,
      ar: arUrl,
      "x-default": enUrl,
    },
  };
}

export const ROOT_JSONLD_GRAPH = {
  "@context": "https://schema.org",
  "@graph": [
    {
      "@type": "Organization",
      "@id": `${CANONICAL_ORIGIN}/#organization`,
      name: "Owly Software",
      alternateName: ["Owly", "owly.software", "GhostKey", "أولي", "أولي سوفت وير"],
      url: `${CANONICAL_ORIGIN}/`,
      logo: {
        "@type": "ImageObject",
        url: `${CANONICAL_ORIGIN}/owly-guardian.svg`,
      },
      sameAs: [GITHUB_REPO_URL],
      description:
        "Owly Software (أولي / owly.software) develops GhostKey, an open-source MIT-licensed end-to-end encrypted Tor (Arti Rust) and OpenPGP messenger for Android and Web.",
    },
    {
      "@type": "WebSite",
      "@id": `${CANONICAL_ORIGIN}/#website`,
      name: "Owly Software",
      alternateName: ["Owly", "owly.software", "GhostKey", "أولي"],
      url: `${CANONICAL_ORIGIN}/`,
      inLanguage: ["en", "ar"],
      publisher: {
        "@id": `${CANONICAL_ORIGIN}/#organization`,
      },
    },
    {
      "@type": "SoftwareApplication",
      "@id": `${CANONICAL_ORIGIN}/#software`,
      name: "GhostKey by Owly Software",
      alternateName: ["GhostKey", "Owly Software", "Owly", "أولي", "GhostKey E2EE Tor Messenger"],
      url: `${CANONICAL_ORIGIN}/`,
      applicationCategory: "CommunicationApplication",
      applicationSubCategory: "Encrypted Messenger",
      softwareVersion: "3.0.52",
      operatingSystem: "Android 8.0+, Web",
      softwareRequirements: "No Google Play Services, no Orbot, and no external VPN required.",
      license: "https://opensource.org/licenses/MIT",
      isAccessibleForFree: true,
      offers: {
        "@type": "Offer",
        price: "0",
        priceCurrency: "USD",
      },
      inLanguage: ["en", "ar"],
      downloadUrl: GITHUB_RELEASES_URL,
      installUrl: `${CANONICAL_ORIGIN}/download/`,
      codeRepository: GITHUB_REPO_URL,
      sameAs: [GITHUB_REPO_URL],
      image: OG_IMAGE_URL,
      publisher: {
        "@id": `${CANONICAL_ORIGIN}/#organization`,
      },
      featureList: [
        "Embedded Arti Tor onion routing in Rust (no Orbot or VPN required)",
        "OpenPGP Ed25519 signing and X25519 encryption with AES-256-GCM group chats",
        "Blind RAM-only Dead-Drop Relay with ACK-based deletion and fixed bucket padding",
        "Off-grid BLE Mesh, Wi-Fi Direct P2P, and Wi-Fi LAN mDNS transports",
        "Zero-knowledge Quick Pair (#pair=) and one-tap Relay Import (#relay=) links",
        "Hardware Android Keystore, Protected RAM-only Media, in-app PDF/PPTX viewers, scheduled messages, Duress PIN, and Panic Wipe",
        "Self-hostable Docker/Homelab Tor v3 relay and Ghost Relay companion Android app",
        "Bilingual English and Arabic (RTL) interface under MIT License",
      ],
      description:
        "Owly Software's GhostKey is an open-source end-to-end encrypted Tor and OpenPGP messenger for Android and Web featuring embedded Arti Tor in Rust, blind RAM-only relays, off-grid BLE/Wi-Fi Direct mesh, and anti-forensics controls.",
    },
  ],
};

export function buildFaqJsonLd(faqs: readonly FaqEntry[], pageUrl: string) {
  return {
    "@context": "https://schema.org",
    "@type": "FAQPage",
    "@id": `${pageUrl}#faq`,
    url: pageUrl,
    mainEntity: faqs.map((item) => ({
      "@type": "Question",
      name: item.q,
      acceptedAnswer: {
        "@type": "Answer",
        text: item.a,
      },
    })),
  };
}
