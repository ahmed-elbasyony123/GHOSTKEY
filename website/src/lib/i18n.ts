export type Lang = "ar" | "en";
export type Theme = "light" | "dark";
export type OwlyMood = "WAVING" | "CURIOUS" | "SHY_PIN" | "KEYGEN" | "VERIFIED" | "LOCKED";

export const GITHUB_REPO_URL = "https://github.com/ahmed-elbasyony123/GHOSTKEY";
export const GITHUB_RELEASES_URL = `${GITHUB_REPO_URL}/releases`;
export const GITHUB_LATEST_API = "https://api.github.com/repos/ahmed-elbasyony123/GHOSTKEY/releases/latest";
export const FDROID_METADATA_URL = `${GITHUB_REPO_URL}/blob/main/metadata/com.ghostkey.app.yml`;
export const FDROID_RELAY_METADATA_URL = `${GITHUB_REPO_URL}/blob/main/metadata/com.ghostkey.relay.yml`;
export const DEPLOY_README_URL = `${GITHUB_REPO_URL}/blob/main/deploy/README.md`;

export const COPY = {
  ar: {
    dir: "rtl" as const,
    brand: "GhostKey",
    domain: "owly.software",
    nav: {
      home: "الرئيسية",
      security: "الأمان والمعمارية",
      download: "التحميل",
      pair: "Quick Pair",
      relay: "استيراد خادم",
      docs: "التوثيق والأسئلة",
      switchLang: "EN",
      switchThemeDark: "الوضع الداكن",
      switchThemeLight: "الوضع الفاتح",
    },
    hero: {
      badge: "\u2066\u200EArti Tor\u200E\u2069 مدمج · خوادم لا يُوثق بها (\u2066\u200EZero-Trust\u200E\u2069) · \u2066\u200EGhost Relay\u200E\u2069",
      titleStart: "Owly Software (أولي) · GhostKey:",
      titleAccent: "تراسل مشفّر بالكامل عبر Tor وOpenPGP بلا أثر.",
      subtitle:
        "يجمع \u2066\u200EGhostKey\u200E\u2069 بين تشفير \u2066\u200EOpenPGP\u200E\u2069 الحديث ومحرك \u2066\u200ETor\u200E\u2069 الرسمي بلغة \u2066\u200ERust (Arti)\u200E\u2069 مدمجاً داخل التطبيق مع حجب \u2066\u200EOS DNS\u200E\u2069 عبر \u2066\u200EDoH\u200E\u2069، ووسائط محمية في \u2066\u200ERAM\u200E\u2069، وخادم أعمى محصّن أو \u2066\u200EGhost Relay\u200E\u2069 بوضعي التشغيل البسيط والاحترافي.",
      ctaDownload: "تحميل \u2066\u200EAPK\u200E\u2069 الموقّع",
      ctaPair: "فتح \u2066\u200EQuick Pair\u200E\u2069",
      ctaRelay: "استيراد خادم (\u2066\u200E.onion\u200E\u2069)",
      ctaSecurity: "استكشف المعمارية",
      owlyStageLabel: "البومة الحارسة — Owly Guardian",
      owlyMoods: {
        WAVING: { label: "ترحيب", desc: "Owly تراقب الاتصال وتحرس مفاتيحك" },
        CURIOUS: { label: "فحص الرابط", desc: "معاينة روابط Quick Pair والخادم محلياً قبل القبول" },
        SHY_PIN: { label: "درع الخصوصية", desc: "تغطية الأرقام السرية وحماية الشاشة" },
        KEYGEN: { label: "توليد المفاتيح", desc: "إنشاء مفاتيح Ed25519 / X25519 على جهازك" },
        VERIFIED: { label: "توقيع موثّق", desc: "تطابق رمز الأمان (30 رقماً) بدون انتحال" },
        LOCKED: { label: "إقفال وتدمير", desc: "قفل فوري أو مسح طارئ عند الخطر" },
      },
    },
    stats: [
      { value: "توجيه \u2066\u200ETor\u200E\u2069 مدمج", label: "محرك \u2066\u200EArti Rust\u200E\u2069 داخل التطبيق" },
      { value: "0 بايت", label: "تخزين على قرص الخادم" },
      { value: "حماية ضد التكرار", label: "عدادات \u2066\u200Eseq\u200E\u2069 وإيصالات \u2066\u200EE2EE\u200E\u2069 موقّعة" },
      { value: "خادم \u2066\u200EGhost Relay\u200E\u2069", label: "خادم \u2066\u200E.onion\u200E\u2069 خاص بلا \u2066\u200EVPS\u200E\u2069" },
    ],
    demos: {
      sectionTag: "تجربة تفاعلية حيّة",
      sectionTitle: "شاهد كيف يحميك GhostKey في اللحظة الحاسمة",
      sectionSub: "اضغط وجرّب الآليات الأمنية الفعلية المصممة لحماية هويتك على الشبكة وعلى جهازك — حتى ضد خادم مخترَق.",
      flightTitle: "مسار الرسالة عبر Tor والخادم الأعمى",
      flightSub: "Sign-then-Encrypt (seq أحادي) ← 3 قفزات Tor ← RAM Queue ← إيصال E2EE وحذف بالـ ACK",
      flightSendBtn: "أرسل رسالة مشفرة",
      flightReplayBtn: "إعادة المحاكاة",
      flightInputPlaceholder: "رسالة سرية...",
      flightSteps: [
        "1. التوقيع والتشفير (Ed25519 + X25519 + seq)",
        "2. حشو عشوائي وتوجيه عبر Arti Tor (مع خادم احتياطي)",
        "3. استلام في RAM بالخادم الأعمى (بدون IP)",
        "4. فك التشفير + تحقق seq + إيصال E2EE ← تدمير",
      ],
      xrayTitle: "عدسة الرؤية الليلية لـ Owly (ISP X-Ray)",
      xraySub: "حرّك المؤشر أو اسحب الشريط لتقارن ما يراه مزوّد الإنترنت في التراسل العادي مقابل GhostKey",
      xrayModeNormal: "تطبيق عادي",
      xrayModeGhost: "بواسطة GhostKey",
      panicTitle: "محاكاة زر الطوارئ (Panic Wipe)",
      panicSub: "ضغطة واحدة تمسح المفاتيح، بيانات Tor، والملفات المؤقتة بالكتابة الصفرية.",
      panicBtn: "جرّب Panic Wipe الآن",
      panicResetBtn: "إعادة تهيئة البيئة التجريبية",
      panicWipedMsg: "0x00 00 00 — تم محو الذاكرة والمفاتيح وتدمير الجلسة 100%.",
      shieldTitle: "درع الخصوصية وحماية الاختلاس (SHY_PIN)",
      shieldSub: "جرّب تفعيل الدرع لترى استجابة Owly وحجب الأرقام الحساسة",
      shieldToggleOn: "تفعيل درع الخصوصية",
      shieldToggleOff: "إظهار البيانات",
      relayGuardTitle: "محاكي الحماية ضد الخادم المسموم (Zero-Trust Relay Guard)",
      relayGuardSub: "اختبر كيف يصد تطبيق GhostKey محاولات التلاعب من أي خادم وسيط مخترَق أو معدّل",
      relayGuardScenarios: [
        {
          id: "replay",
          label: "إعادة بث / إسقاط (Replay)",
          attackTitle: "هجوم خادم مسموم: إعادة حقن حزمة مشفّرة قديمة أو إسقاط رسالة بصمت",
          attackPayload: "RELAY_REPLAY: envelope[seq=41] re-injected (previously seen seq=42)",
          defenseTitle: "دفاع العميل: AntiReplayTracker + إيصالات E2EE موقّعة",
          defenseOutcome:
            "يرفض العميل العداد الأحادي المتكرر (seq <= 41) فوراً، ويكتشف المرسل غياب إيصال التسليم الموقّع (TYPE_RECEIPT) مع التبديل التلقائي للخادم الاحتياطي.",
        },
        {
          id: "keyswap",
          label: "تبديل المفتاح (MITM)",
          attackTitle: "هجوم خادم مسموم: استبدال مفتاح جهة اتصال أثناء التعارف الأول",
          attackPayload: "KEY_MISMATCH: Ed25519 fingerprint shifted [9F4A... -> 3C11...]",
          defenseTitle: "دفاع العميل: رموز الأمان (30 رقماً) + تنبيه تغيّر المفتاح",
          defenseOutcome:
            "يوقف التطبيق الثقة التلقائية ويُطلق تنبيه KEY CHANGE عالي الأولوية، مع فرض مطابقة Safety Code ذي الـ 30 رقماً عبر قناة خارجية.",
        },
        {
          id: "supply",
          label: "تسميم واجهة الويب (Web MITM)",
          attackTitle: "هجوم خادم مسموم: حقن JavaScript خبيث داخل server/public/ لسرقة المفاتيح",
          attackPayload: "GET /index.html -> 404 (GK_SERVE_WEB_UI=0) · SRI sha384 mismatch blocked",
          defenseTitle: "دفاع العميل: فصل حزمة الويب بـ SRI + تحذير واجهات الطرف الثالث",
          defenseOutcome:
            "تُبنى حزمة الويب المستقلة بوسوم Subresource Integrity (SHA-384)، وتُعطّل الخوادم الموصى بها الواجهة (GK_SERVE_WEB_UI=0) مع التحقق من buildSha256.",
        },
      ],
    },
    featuresGrid: {
      tag: "المزايا الأساسية والتحصين الكامل",
      title: "مصمم لسيناريوهات الضغط القصوى — ضد الشبكة والخادم معاً",
      items: [
        {
          id: "arti",
          title: "محرك \u2066Tor Arti\u2069 + \u2066Fail-Closed DNS\u2069 و \u2066DoH\u2069",
          desc: "توجيه بصلّي أصلي عبر \u2066JNI\u2069 مع عزل تام لنظام \u2066OS DNS\u2069، ومحلل \u2066DoH\u2069 للروابط العادية (\u2066Cloudflare\u2069 و \u2066Quad9\u2069)، واتصال \u2066HTTP/1.1 Keep-Alive\u2069 ومخازن \u206632 KiB\u2069 لتسريع الإقلاع.",
        },
        {
          id: "crypto",
          title: "تشفير \u2066OpenPGP\u2069 + رموز أمان وتنبيه تغيّر المفاتيح",
          desc: "توقيع \u2066Ed25519\u2069 وتشفير \u2066X25519\u2069، ومجموعات \u2066AES\u2011256\u2011GCM\u2069، مع رمز أمان 30 رقماً وتنبيهات فورية عند أي تبديل لمفتاح جهة الاتصال.",
        },
        {
          id: "antireplay",
          title: "مقاومة التلاعب + التبديل الاحتياطي للخوادم",
          desc: "عدادات seq أحادية (Anti-Replay)، إيصالات تسليم E2EE موقّعة، وتبديل احتياطي موحّد مع خادم احتياطي بهستيريزا ضربتين والتحقق من بصمة buildSha256.",
        },
        {
          id: "physical",
          title: "وسائط \u2066\u200ERAM\u200E\u2069 المحمية + خصوصية الصورة + \u2066\u200EDuress PIN\u200E\u2069",
          desc: "منع الحفظ التلقائي افتراضياً (\u2066\u200EallowSave=false\u200E\u2069)، إظهار صورة البروفايل لجهات الاتصال الموثّقة فقط، وضع \u2066\u200ERAM\u200E\u2069 المؤقت، \u2066\u200EDuress PIN\u200E\u2069، \u2066\u200EPanic Wipe\u200E\u2069، وتمزيق \u2066\u200EPDF\u200E\u2069 والكاميرا بالكتابة الصفرية.",
        },
        {
          id: "media",
          title: "مشاركة أندرويد مباشرة + رسائل مجدولة ومجلدات",
          desc: "شاشة مشاركة مخصصة خلف القفل (جهات الاتصال والمجموعات عبر روابط \u2066\u200Econtent://\u200E\u2069 الخارجية فقط)، رسائل مجدولة في \u2066\u200ERAM\u200E\u2069، مجلدات محادثات، ردود فعل سريعة مخصصة، وتكبير الخط.",
        },
        {
          id: "selfhost",
          title: "استضافة ذاتية بنقرة + \u2066\u200EGhost Relay\u200E\u2069 بمحرك \u2066\u200EArti\u200E\u2069 مدمج",
          desc: "شغّل خادم \u2066\u200E.onion\u200E\u2069 عبر \u2066\u200EDocker\u200E\u2069 أو \u2066\u200EUmbrel/Start9/CasaOS\u200E\u2069، أو استخدم \u2066\u200EGhost Relay\u200E\u2069 بوضعي التشغيل البسيط والاحترافي وجدولة \u2066\u200EAlarmManager\u200E\u2069 ومحرك \u2066\u200EArti Tor v3\u200E\u2069 مدمج (\u2066\u200Elibarti_relay.so\u200E\u2069) وعميل ويب اختياري مقفول افتراضياً.",
        },
        {
          id: "quickpair",
          title: "روابط Quick Pair و #relay الصفرية",
          desc: "تبادل المفاتيح خلال 5 دقائق (#pair=) واستيراد الخوادم بنقرة (#relay=) — كلاهما يبقى في الـ #fragment داخل متصفحك ولا يُرسل لأي خادم.",
        },
        {
          id: "mesh",
          title: "شبكة Mesh بدون إنترنت وعارض مستندات معزول",
          desc: "اتصال محلي مشفّر بالكامل عند انقطاع الإنترنت عبر BLE Mesh (~100م)، Wi-Fi Direct (~200م)، وLAN mDNS، مع عارض PDF/DOCX/نصوص معزول في الذاكرة.",
        },
        {
          id: "webclient",
          title: "عميل ويب متجاوب وحزمة SRI (SHA-384)",
          desc: "واجهة ويب عصرية تدعم RTL/LTR والتكافؤ الكامل مع التطبيق (منع الحفظ، جدولة RAM، مجلدات، ردود مخصصة، وخصوصية الصورة) مع حزمة مستقلة موقّعة بوسوم SRI.",
        },
      ],
    },
    selfHostSection: {
      tag: "الاستضافة الذاتية أو بدون خادم إطلاقاً",
      title: "شغّل خادمك الخاص خلال دقيقة — أو استغنِ عن الـ VPS تماماً",
      sub: "لا تثق في أي خادم عام. اختر النشر الفوري على خادمك المنزلي/السحابي أو استخدم تطبيق Ghost Relay المرافق على هاتف احتياطي.",
      cards: [
        {
          id: "docker",
          badge: "المرحلة 2 · بنقرة واحدة",
          title: "خادم .onion ذاتي الاستضافة (Docker & Homelab)",
          desc: "حزمة واحدة تدمج خادم Wire v2 (Node.js على 127.0.0.1 فقط) مع خدمة Tor v3 مخفية (HiddenServicePoWDefensesEnabled 1) مع طباعة QR جاهز للمسح في السجلات.",
          bullets: [
            "قوالب جاهزة لـ Umbrel وStart9 وCasaOS وRaspberry Pi",
            "أتمتة سحابية كاملة عبر Cloud-Init وTerraform (Hetzner)",
            "تعطيل واجهة الويب (GK_SERVE_WEB_UI=0) وحفظ هوية .onion فقط",
          ],
          command: "docker compose up -d --build && docker logs ghostkey-relay",
          ctaLabel: "دليل الاستضافة الذاتية",
          ctaHref: "/docs/#self-host",
        },
        {
          id: "ghost-relay",
          badge: "المرحلة 4 · بدون VPS",
          title: "تطبيق Ghost Relay المرافق (للأندرويد)",
          desc: "حوّل أي هاتف أندرويد 8.0+ إلى خادم Tor v3 أعمى في RAM فقط — عبر وضع Simple (تشغيل/إيقاف وجدولة AlarmManager بعد إذن البطارية) أو وضع Pro (الجهاز الاحتياطي + WakeLock/WifiLock وعميل ويب اختياري).",
          bullets: [
            "محرك Arti Tor v3 مدمج (libarti_relay.so) + بديل جسر Orbot بدون إعداد خادم سحابي",
            "وضعان (Simple وPro) وجدولة تلقائية + تقديم عميل الويب اختيارياً (مقفول افتراضياً)",
            "قياس أعمى للمحتوى + بصمتا buildSha256 و webUiSha256 عبر /api/v2/relay-info",
          ],
          command: "ghostkey://relay?url=http%3A%2F%2F<56-char>.onion&name=Ghost%20Relay",
          ctaLabel: "تثبيت وتشغيل Ghost Relay",
          ctaHref: "/download/#ghost-relay",
        },
      ],
      p2pNoteTitle: "ملاحظة المعمارية (المرحلة 3): لماذا الخادم الأعمى + \u2066Ghost Relay\u2069 بدلاً من \u2066Direct P2P\u2069 دائم؟",
      p2pNoteDesc:
        "أثبتت دراسة الجدوى المستندة إلى معمارية \u2066Briar\u2069 أن تشغيل خدمة \u2066.onion\u2069 على مدار الساعة في الهاتف الأساسي يصطدم بحدود \u2066Android Doze\u2069 وسقف 6 ساعات لـ \u2066dataSync\u2069 في \u2066Android 15+\u2069، ويتطلب تزامن الطرفين معاً، كما يكشف أوقات الاتصال (\u2066Online-Presence Probing\u2069) عبر \u2066HSDir\u2069. لذلك يبقى الخادم الأعمى و \u2066Ghost Relay\u2069 هما الأساس غير المتزامن، مع إبقاء \u2066Direct .onion P2P\u2069 خياراً مستقبلياً اختيارياً لجلسات البث المباشر فقط بجانب شبكة \u2066Mesh\u2069 المحلية.",
      p2pNoteLink: "اقرأ تفاصيل الدراسة في التوثيق",
    },
    pairModal: {
      badge: "دعوة Quick Pair صالحة لـ 5 دقائق",
      title: "تلقيت دعوة محادثة مشفّرة عبر GhostKey",
      subtitle:
        "تم التقاط كود الربط محلياً في متصفحك فقط (الجزء بعد # لا يُرسل لأي خادم). افتحه في تطبيق GhostKey لإتمام التبادل عبر شبكة Tor.",
      codeLabel: "كود الدعوة",
      openApp: "فتح في تطبيق GhostKey",
      copyCode: "نسخ الكود",
      copied: "تم النسخ!",
      needApp: "ليس لديك التطبيق بعد؟",
      downloadBtn: "تحميل APK الموقّع",
      dismiss: "تصفح الموقع",
    },
    relayModal: {
      badge: "استيراد خادم بنقرة واحدة · معرفة صفرية",
      title: "استيراد خادم GhostKey الخاص بك",
      subtitle:
        "تمت قراءة عنوان الخادم محلياً في متصفحك فقط من الجزء بعد # — لم يغادر هذا العنوان متصفحك نحو أي خادم استضافة.",
      primaryLabel: "عنوان الخادم الأساسي",
      backupLabel: "خادم احتياطي (Failover)",
      nameLabel: "الاسم التعريفي",
      transportOnion: "Tor v3 (.onion)",
      transportHttps: "HTTPS Clearnet",
      transportLoopback: "اختبار محلي (Loopback)",
      openApp: "فتح في تطبيق GhostKey",
      copyUrl: "نسخ عنوان الخادم",
      copyDeepLink: "نسخ رابط Deep Link",
      copied: "تم النسخ!",
      downloadBtn: "تحميل GhostKey APK",
      dismiss: "إغلاق",
      qrCaption: "امسح رمز الـ QR من داخل تطبيق GhostKey (الإعدادات ← الخادم)",
      trustNoticeTitle: "ما الذي يراه الخادم وما الذي لا يراه؟ (نموذج Zero-Trust)",
      trustNoticeBody:
        "لا يرى الخادم أبداً نصوص رسائلك أو مفاتيحك أو جهات اتصالك (كلها مشفّرة وموقّعة بـ OpenPGP على جهازك)، لكنه يرى معرفات dropId العشوائية، حجم الحزمة المحشوة (512B/16KB)، وتوقيت الإرسال والاستلام. لذلك تحقّق من بصمة buildSha256 ومن رموز الأمان (30 رقماً) مع أصدقائك.",
    },
    relayPage: {
      tag: "بوابة استيراد الخادم · #relay=...",
      title: "استيراد خادم GhostKey الخاص أو Ghost Relay بنقرة واحدة",
      sub: "الصق رابط #relay=... أو ghostkey://relay?... أو عنوان .onion v3 لإنشاء بطاقة استيراد محلية مع زر فتح مباشر ورمز QR عالي التباين — بدون إرسال العنوان لأي خادم.",
      toolTitle: "محلل ومنشئ روابط استيراد الخادم",
      toolDesc:
        "يدعم عناوين Tor v3 (.onion بطول 56 محرفاً)، روابط HTTPS المشفّرة، العناوين المحلية (127.0.0.1 / localhost)، والروابط الكاملة owly.software/#relay=... مع خادم احتياطي واسم اختياري.",
      primaryPlaceholder: "http://<56-char>.onion أو https://relay.example.org أو owly.software/#relay=...",
      backupPlaceholder: "خادم احتياطي اختياري (مثال: http://...onion)",
      labelPlaceholder: "اسم اختياري للخادم (مثال: My Home Relay)",
      sampleBtn: "تجربة مثال .onion",
      invalidUrl:
        "العنوان غير صالح أمنياً. يُسمح فقط بعناوين Tor v3 (.onion بطول 56 حرفاً)، أو HTTPS، أو عناوين Loopback المحلية، مع رفض http:// العادي وuserinfo (@) وjavascript: وdata: وتجاوز 512 حرفاً.",
      copyWebLinkBtn: "نسخ رابط owly.software/#relay=",
      splitTitle: "لماذا لا يعرف موقع owly.software عنوان خادمك الخاص؟",
      splitUrlServer: "يُطلب من خادم الاستضافة لتحميل الصفحة الثابتة فقط",
      splitUrlClient: "يبقى محلياً في المتصفح (Hash Fragment) ولا يُرسل عبر الشبكة أبداً",
      rulesTitle: "قواعد التحقق الصارمة (مطابقة لـ RelayImportParser.kt)",
      rules: [
        "يقبل فقط Tor v3 .onion (56 محرف base32)، أو https://، أو 127.0.0.1 / localhost للاختبار المحلي.",
        "يرفض clearnet http://، ومعلومات المستخدم user:pass@، ومحارف التحكم/CRLF/Bidi.",
        "يرفض javascript: و file: و data: ومسارات .. وأي URL يتجاوز 512 محرفاً.",
      ],
    },
    securityPage: {
      tag: "الهندسة الأمنية ونموذج التهديد",
      title: "أربع ركائز — ونموذج تهديد كامل ضد الخادم المسموم",
      sub: "كل طبقة في GhostKey تفترض أن الشبكة مراقَبة وأن الخادم نفسه قد يكون معادياً أو مخترَقاً.",
      pillars: [
        {
          title: "1. عزل النقل عبر Arti Tor (v3 Onion) و Fail-Closed DNS",
          points: [
            "محرك Arti Rust المدمج مع مخازن 32 KiB وHTTP/1.1 Keep-Alive وتبديل احتياطي موحّد بهستيريزا ضربتين.",
            "FailClosedTorDns يمنع OS DNS تماماً ويرفض .onion. ذات النقطة اللاحقة، بينما يستخدم Clearnet DoH خادمي Cloudflare وQuad9 فقط.",
            "يعمل الخادم نفسه (أو تطبيق Ghost Relay عبر libarti_relay.so) كـ Tor Hidden Service v3 مع دفاعات HiddenServicePoWDefensesEnabled.",
          ],
        },
        {
          title: "2. التشفير الصارم والتحقق من الهوية",
          points: [
            "Sign-then-Encrypt: كل رسالة تُوقّع بمفتاح Ed25519 ثم تُشفّر لـ X25519 مع فرض SEIPD/MDC.",
            "رمز الأمان (Safety Code) من 30 رقماً وتنبيهات Key-Change الإلزامية عند تبدّل أي مفتاح.",
            "بوابة طلبات المراسلة (Message Requests) لعزل أي مرسل غير موثوق قبل القبول.",
          ],
        },
        {
          title: "3. الخادم الأعمى وحشو الحزم والتحصين ضد التلاعب",
          points: [
            "العناوين عبارة عن Drop-ID عشوائي (32 بايت hex)، والخادم يحفظ SHA-256(readToken) في الـ RAM فقط.",
            "حذف فوري للرسائل بمجرد وصول ACK من المستلم، أو تلقائياً عند انتهاء TTL، مع عدادات seq ضد Replay.",
            "توحيد أحجام الحزم إلى 512 بايت و16 كيلوبايت، مع دعم خادم احتياطي وتقسيم التوجيه (Split Routing).",
          ],
        },
        {
          title: "4. مقاومة الفحص الجنائي، وسائط RAM، ومطابقة المشاركة",
          points: [
            "الوسائط المحمية في RAM (allowSave=false افتراضياً) + خصوصية صورة البروفايل (مشاهدة لجهات الاتصال الموثّقة فقط وبمشفّر القبو).",
            "شاشة المشاركة ShareIntentSanitizer تقبل روابط content:// الخارجية فقط، مؤجلة خلف شاشة القفل والتهيئة، مع وضع Ephemeral RAM-Only الكامل.",
            "تخزين مشفّر بـ AES-256-GCM مع Panic Wipe وDuress PIN وتمزيق فوري بالكتابة الصفرية لملفات الكاميرا والصوت ومجلد PDF المؤقت.",
          ],
        },
      ],
      poisonedSection: {
        tag: "تحصين المرحلة 1 · Zero-Trust Relay",
        title: "نموذج تهديد الخادم المسموم أو غير الموثوق (Poisoned Relay)",
        sub: "حتى بدون كسر OpenPGP، يملك الخادم المعدّل 5 قدرات هجومية خطيرة — هكذا يغلقها GhostKey طبقة تلو الأخرى:",
        headers: ["متجه الهجوم على خادم مخترَق", "الخطر الفعلي", "الحماية المطبّقة في GhostKey"],
        rows: [
          [
            "1. تسميم واجهة الويب (Web Console Supply-Chain MITM)",
            "تقديم server/public/app.js معدّل لالتقاط المفاتيح أو تخطي فحص التوقيع في المتصفح.",
            "فصل حزمة الويب المستقلة (npm run build:web-bundle) مع وسوم SRI (SHA-384) في dist-web/، وتعطيل واجهة الخادم افتراضياً (GK_SERVE_WEB_UI=0) مع تحذير صريح من واجهات الطرف الثالث.",
          ],
          [
            "2. هجوم التعارف الأول / تبديل المفاتيح (Key-Swap MITM)",
            "استبدال مفتاح عام لجهة اتصال جديدة أثناء Quick Pair أو التعارف إذا تُخطي التحقق.",
            "إلزام/إبراز رموز الأمان (30 رقماً) والتحقق بالـ QR قبل الوسم كموثوق، وإطلاق تنبيه Key-Change Alert فور تغيّر بصمة أي مرسل.",
          ],
          [
            "3. الإسقاط الانتقائي، التأخير، وإعادة البث (Drop & Replay)",
            "حذف رسائل أو تدوير مفاتيح بصمت، تزييف أخطاء، أو إعادة بث حزم مشفّرة قديمة.",
            "ملاحق AntiReplayTracker بعدادات seq أحادية داخل الحزمة المشفّرة وإزالة التكرار، مع إيصالات تسليم E2EE موقّعة (TYPE_RECEIPT) لكشف الإسقاط الصامت.",
          ],
          [
            "4. تحليل توقيت وارتباط dropId (Traffic Correlation)",
            "مراقبة معرفات dropId وتوقيت الإرسال/الاشتراك وتقدير أحجام الحمولة.",
            "حشو ثابت (512 B / 16 KiB) + دعم الخادم الاحتياطي وتقسيم التوجيه (backupServerBaseUrl + splitRoutingEnabled) لمنع احتكار خادم واحد للترافيك أو الرقابة.",
          ],
          [
            "5. تشغيل كود خادم مجهول أو معدّل (Unverified Server)",
            "عدم قدرة المستخدم على التحقق من أن خادم .onion يشغّل شيفرة GhostKey الأصلية.",
            "بصمة buildSha256 الحتمية عبر /api/v2/relay-info ومقارنتها بملف server/relay-checksums.json، مع شارة ثقة واضحة في التطبيق.",
          ],
        ],
      },
      meshTitle: "العمل في انقطاع الإنترنت (Off-Grid Mesh Radar)",
      meshSub: "عند غياب الإنترنت أو حجب الشبكات، يحافظ GhostKey على نفس التشفير عبر النقل المحلي:",
      meshNodes: [
        { name: "BLE Mesh", range: "~100 متر", desc: "نقل متعدد القفزات (Multi-hop) عبر البلوتوث منخفض الطاقة." },
        { name: "Wi-Fi Direct P2P", range: "~200 متر", desc: "ربط مباشر بين جهازين بدون راوتر أو نقطة وصول." },
        { name: "Wi-Fi LAN Mesh", range: "الشبكة المحلية", desc: "اكتشاف تلقائي للأقران عبر mDNS/NSD على نفس الشبكة." },
      ],
      auditTitle: "جدول الشفافية والمحددات المعروفة",
      auditHeaders: ["المكوّن", "الحالة", "التفاصيل"],
      auditRows: [
        ["نقل Tor و Fail-Closed DNS", "مطبّق", "Tor v3 عبر Arti Rust بدون Orbot، حجب OS DNS، Clearnet DoH، وHTTP/1.1 Keep-Alive."],
        ["التشفير الأساسي", "مُحصّن", "Ed25519 + X25519 + AES-256-GCM مع تحقق SEIPD/MDC."],
        ["مقاومة الخادم المسموم", "مطبّق", "Anti-Replay (seq)، إيصالات E2EE، SRI Web Bundle، خادم احتياطي، وبصمتا buildSha256 و webUiSha256."],
        ["حماية الوسائط والمشاركة", "مُحصّن", "allowSave=false افتراضياً، صورة البروفايل للموثّقين فقط، تمزيق PDF/الكاميرا، وتنقية Share Target خلف القفل."],
        ["Ghost Relay (libarti_relay.so)", "مطبّق", "Arti Tor v3 مدمج في RAM، أوضاع Simple/Pro، جدولة AlarmManager، وعميل ويب اختياري مقفول افتراضياً."],
        ["Forward Secrecy", "جزئي (تنويه)", "تشفير غير متماثل لكل جلسة دون Double Ratchet لكل رسالة فردية."],
        ["بيانات الخادم الوصفية", "تنويه مهم", "لا يقرأ المحتوى، لكن مشغّل الخادم يرى توقيت وحجم النشاط على الـ Drop (خفّفه بالاستضافة الذاتية أو Ghost Relay)."],
      ],
    },
    downloadPage: {
      tag: "التحميل والإصدارات الرسمية",
      title: "احصل على \u2066GhostKey\u2069 و \u2066Ghost Relay\u2069 للأندرويد",
      sub: "تطبيقان أصليان بـ \u2066Kotlin\u2069 و \u2066Jetpack Compose\u2069 مع محرك \u2066Arti\u2069 مدمج. كل إصدار يتم بناؤه وتوقيعه آلياً عبر \u2066GitHub Actions\u2069.",
      latestCardTitle: "تطبيق التراسل \u2066GhostKey (com.ghostkey.app)\u2069",
      loadingRelease: "جارٍ جلب تفاصيل أحدث إصدار من \u2066GitHub\u2069...",
      fallbackNote: "تعذر الاتصال التلقائي بـ \u2066GitHub API\u2069 — يمكنك التحميل مباشرة من صفحة الإصدارات.",
      versionLabel: "الإصدار",
      dateLabel: "تاريخ النشر",
      sizeLabel: "الحجم",
      downloadApkBtn: "تحميل \u2066APK\u2069 الموقّع",
      viewAllReleases: "كل الإصدارات على \u2066GitHub\u2069",
      fdroidTitle: "حالة \u2066\u200EF\u2011Droid\u200E\u2069 والبناء القابل للتحقق",
      fdroidBadge: "وصفات جاهزة للمراجعة",
      fdroidDesc:
        "ملفا تعريف \u2066F\u2011Droid\u2069 (\u2066metadata/com.ghostkey.app.yml\u2069 و \u2066metadata/com.ghostkey.relay.yml\u2069) وقوائم المتجر بالعربية والإنجليزية (\u2066fastlane\u2069) مرفوعة في المستودع مع حذف ملفات \u2066.so\u2069 الجاهزة وبناء \u2066Rust\u2069 دون إنترنت. وحتى الإدراج الرسمي، ثبّت الـ \u2066APK\u2069 الموقّع بمفتاح \u2066RSA\u20114096\u2069 من \u2066GitHub Releases\u2069.",
      fdroidBtn: "وصفة \u2066GhostKey\u2069",
      fdroidRelayBtn: "وصفة \u2066Ghost Relay\u2069",
      ghostRelayCard: {
        badge: "تطبيق مرافق · بدون \u2066VPS\u2069",
        title: "\u2066Ghost Relay\u2069 — خادمك الشخصي (\u2066com.ghostkey.relay\u2069)",
        desc: "تطبيق أندرويد خفيف بشاشة واحدة يحوّل أي هاتف أندرويد 8.0+ احتياطي (أو هاتفك مؤقتاً) إلى خادم \u2066Tor v3\u2069 أعمى يعمل بالذاكرة العشوائية فقط (\u206664 MiB\u2069 افتراضياً / \u2066128 MiB\u2069 للأجهزة الأكبر) — بدون أي مكتبات تشفير \u2066PGP\u2069 أو واجهة محادثات، وبموافقات تامة لـ \u2066Wire Protocol v2\u2069.",
        highlights: [
          "وضعان: بسيط (تشغيل + جدولة بعد إذن البطارية) ومتقدم (الجهاز الاحتياطي + \u2066WakeLock/WifiLock\u2069).",
          "محرك \u2066Arti Tor v3\u2069 مدمج (\u2066libarti_relay.so\u2069) + جسر \u2066Orbot\u2069 + خيار تقديم عميل الويب (مقفول افتراضياً).",
          "بصمة \u2066buildSha256\u2069 حتمية في \u2066/api/v2/relay-info\u2069 للتحقق من الشيفرة.",
        ],
        downloadBtn: "تحميل \u2066Ghost Relay\u2069",
        guideBtn: "دليل التشغيل في التوثيق",
      },
      legacyCard: {
        badge: "أجهزة قديمة والمحاكيات",
        title: "نسخ \u2066APK\u2069 منفصلة للمعالجات الأخرى",
        desc: "النسخة الأساسية على \u2066F\u2011Droid\u2069 و \u2066GitHub\u2069 خفيفة وتدعم \u2066arm64-v8a\u2069 فقط. لأجهزة أندرويد الأقدم (\u206632-bit\u2069) أو المحاكيات (\u2066x86_64 / x86\u2069)، يمكنك تحميل النسخة المطابقة مباشرة:",
        emptyNote: "ستظهر روابط النسخ المنفصلة تلقائياً هنا مع الإصدار القادم، أو افتح \u2066GitHub Releases\u2069.",
      },
      webBundleCard: {
        badge: "المرحلة 1 · حزمة ويب موثّقة",
        title: "حزمة الويب المستقلة بـ \u2066SRI\u2069 وبصمة \u2066buildSha256\u2069",
        desc: "لتجنّب هجمات تسميم واجهة الويب من أي خادم وسيط، ابنِ حزمة الويب الثابتة محلياً مع وسوم \u2066Subresource Integrity (SHA-384)\u2069 في \u2066dist-web/sri-manifest.json\u2069، وتحقق من بصمة الخادم عبر \u2066server/relay-checksums.json\u2069.",
        commands: `cd server
npm run build:web-bundle
npm run checksums`,
      },
      verifyTitle: "البناء من المصدر والتحقق",
      verifySteps: [
        "1. كل إصدار في GitHub Releases موقّع بنفس شهادة التوقيع الثابتة لتحديث التطبيق دون فقدان البيانات.",
        "2. يتطلب البناء محرك Rust (target aarch64-linux-android أو حسب المعالج) وAndroid NDK r27c لبناء libarti_mobile.so (من rust/arti-mobile) و libarti_relay.so (من rust/arti-relay).",
        "3. الشفرة المصدرية الكاملة (التطبيق، Ghost Relay، Rust، الخادم، القوالب، والموقع) متاحة للمراجعة تحت رخصة MIT.",
      ],
    },
    pairPage: {
      tag: "Quick Pair · Zero-Knowledge Rendezvous",
      title: "تبادل المفاتيح في 5 دقائق — بدون كشف هويتك للخادم",
      sub: "شارك رابطاً أو كوداً من 10 أحرف. يتم تشفير بطاقتك محلياً بـ PBKDF2 + AES-256-GCM وتُحذف من الخادم بمجرد القراءة الأولى.",
      toolTitle: "استلام وفتح كود Quick Pair",
      toolDesc: "يتم إنشاء أكواد Quick Pair من داخل تطبيق GhostKey فقط. إذا أرسل لك صديق كوداً من 10 أحرف أو رابطاً، الصقه هنا لفتحه مباشرة في التطبيق أو مسحه بالـ QR.",
      inputPlaceholder: "الصق XXXXX-XXXXX أو رابط الدعوة...",
      sampleBtn: "معاينة بمثال",
      invalidCode: "أدخل كوداً صحيحاً من 10 أحرف (بدون 0, 1, O, I) ليظهر رابط الفتح المباشر ورمز الـ QR.",
      openAppBtn: "فتح في تطبيق GhostKey",
      copyWebLinkBtn: "نسخ رابط الويب",
      qrCaption: "امسح الرمز بكاميرا GhostKey من جهاز آخر",
      splitTitle: "لماذا لا يعرف موقع owly.software كودك؟",
      splitUrlServer: "يُرسل إلى السيرفر لفتح الصفحة",
      splitUrlClient: "يبقى في متصفحك فقط (Hash Fragment) ولا يُرسل أبداً",
      howSteps: [
        { title: "1. اشتقاق معرف أعمى", desc: "يحسب التطبيق slotId = SHA-256(\"gk-rv-id-v1:\" + code) للبحث دون إرسال الكود." },
        { title: "2. تشفير البطاقة", desc: "تُشفّر بطاقة المفتاح بـ PBKDF2 (100,000 دورة) + AES-256-GCM وترفع للـ Onion Relay لمدة 5 دقائق." },
        { title: "3. الاحتراق عند القراءة", desc: "أول طلب قراءة يحصل على البيانات ويُتلف الخانة فوراً من ذاكرة الخادم (Burn-after-reading)." },
      ],
    },
    docsPage: {
      tag: "التوثيق والبدء السريع",
      title: "دليل التشغيل، الاستضافة الذاتية، و \u2066\u200EGhost Relay\u200E\u2069",
      sub: "كل ما تحتاج معرفته للبدء الآمن، أو تشغيل خادم \u2066\u200E.onion\u200E\u2069 خاص بك بنقرة واحدة، أو استخدام هاتف قديم كخادم \u2066\u200EGhost Relay\u200E\u2069.",
      quickStartTitle: "خطوات التشغيل السريع",
      quickStartSteps: [
        { title: "تهيئة من 4 خطوات وأساسيات الأمان", desc: "توليد مفاتيح \u2066\u200EEd25519/X25519\u200E\u2069 محلياً، مراجعة تمهيد الأمان، واختيار التخزين المشفّر أو وضع \u2066\u200ERAM\u200E\u2069 المؤقت." },
        { title: "اتصال \u2066\u200ETor\u200E\u2069 تلقائي ومعالج الخادم", desc: "يعمل محرك \u2066\u200EArti\u200E\u2069 المدمج بـ \u2066\u200EFail-Closed DNS\u200E\u2069، مع معالج لاختيار خادم الهاتف أو الاستضافة الذاتية أو الشبكة المحلية." },
        { title: "أضف صديقك وتحقق من الهوية", desc: "شارك كود \u2066\u200EQuick Pair\u200E\u2069 (5 دقائق) أو \u2066\u200EQR\u200E\u2069، وتحقق من رمز الأمان (30 رقماً) لإظهار صورة البروفايل للموثّقين فقط." },
        { title: "تراسل ومشاركة مباشرة بأمان", desc: "شارك صوراً ونصوصاً من المعرض والتطبيقات إلى جهات الاتصال والمجموعات مع وسائط \u2066\u200ERAM\u200E\u2069 محمية ومجلدات محادثات وجدولة رسائل." },
      ],
      selfHostTitle: "الاستضافة الذاتية بنقرة واحدة (One-Click Self-Hosted Relay)",
      selfHostSub:
        "تشغّل هذه الحزمة خادم Wire Protocol v2 (على 127.0.0.1:8765 فقط) خلف خدمة Tor v3 مخفية مع دفاعات PoW وتعطيل واجهة الويب (GK_SERVE_WEB_UI=0). تبقى الرسائل في الـ RAM فقط وتُحفظ مفاتيح .onion في المجلد المعزول فقط.",
      selfHostTabs: [
        {
          id: "docker",
          label: "Docker Compose / Pi",
          summary: "الطريقة الأسرع على أي خادم Linux / macOS / Windows أو Raspberry Pi (ARM64/ARMv7). يطبع الخادم رمز QR جاهزاً للمسح في السجلات بعد إقلاع Tor خلال 15–45 ثانية.",
          code: `git clone https://github.com/ahmed-elbasyony123/GHOSTKEY.git
cd GHOSTKEY
docker compose up -d --build
docker logs ghostkey-relay`,
        },
        {
          id: "homelab",
          label: "Umbrel / Start9 / CasaOS",
          summary: "قوالب جاهزة لمتاجر السيرفرات المنزلية تحت مجلد deploy/ في المستودع:",
          code: `# UmbrelOS
# انسخ deploy/umbrel/ إلى متجر تطبيقات Umbrel المحلي باسم ghostkey-relay
# يصدر exports.sh متغيرات APP_GHOSTKEY_RELAY_ONION_URL و DEEP_LINK

# Start9 (StartOS)
cd deploy/start9 && start-sdk pack   # ثم Sideload حزمة .s9pk من StartOS

# CasaOS
# App Store -> Custom Install -> Import -> ارفع deploy/casaos/docker-compose.yml`,
        },
        {
          id: "cloud",
          label: "Cloud-Init & Terraform",
          summary: "نشر تلقائي على أي VPS (Hetzner / DigitalOcean / Vultr / AWS) مع جدار ناري UFW يغلق كل المنافذ عدا SSH:",
          code: `# Cloud-Init: الصق محتوى deploy/cloud-init/ghostkey-relay.yaml في حقل User Data
ssh root@<VPS_IP> 'docker logs ghostkey-relay'

# أو عبر Terraform (Hetzner Cloud):
cd deploy/terraform
terraform init
terraform apply -var="hcloud_token=$HCLOUD_TOKEN" \\
  -var="ssh_public_key=$(cat ~/.ssh/id_ed25519.pub)" \\
  -var='ssh_allowed_cidrs=["YOUR.PUBLIC.IP/32"]'
$(terraform output -raw qr_logs_command)`,
        },
      ],
      selfHostScanTitle: "مسح رمز الـ QR من الطرفية في تطبيق GhostKey",
      selfHostScanSteps: [
        "1. نفّذ docker logs ghostkey-relay لعرض عنوان http://<56-char>.onion ورمز الـ QR النصي وبصمة Build SHA256.",
        "2. في GhostKey Android: افتح الإعدادات ← الخادم ← استيراد خادم (أو مسح QR) ووجّه الكاميرا نحو الطرفية.",
        "3. يتحقق التطبيق عبر Arti Tor من /api/v2/ping و /api/v2/relay-info ويعرض buildSha256 لمطابقتها مع سجل الخادم و server/relay-checksums.json.",
      ],
      ghostRelayGuideTitle: "دليل تطبيق Ghost Relay المرافق (المرحلة 4 — Zero VPS)",
      ghostRelayGuideSub:
        "بديل كامل للخوادم السحابية: شغّل خادم Wire v2 أعمى في الذاكرة فقط خلف خدمة Tor v3 مدمجة من داخل تطبيق أندرويد مخصص (com.ghostkey.relay).",
      ghostRelayModes: [
        {
          title: "الوضع البسيط (Simple Mode) — تشغيل سريع وجدولة",
          desc: "بعد منح استثناء البطارية تظهر واجهة نظيفة بزر تشغيل/إيقاف الخادم وزر جدولة AlarmManager تلقائية، مع مؤشر البطارية الحرة (Unrestricted Battery) حتى على نفس الهاتف.",
        },
        {
          title: "الوضع المتقدم (Pro Mode) — الجهاز الاحتياطي 24/7 وخيارات Tor",
          desc: "تحكّم كامل بوضع الهاتف الاحتياطي (specialUse Foreground Service + WakeLock وWifiLock)، التبديل بين محرك Arti Tor v3 المدمج (libarti_relay.so) وجسر Orbot، وتفعيل عميل الويب الاختياري (مقفول افتراضياً) مع فحص webUiSha256.",
        },
      ],
      ghostRelayFlowTitle: "تدفق النسخ والإرسال والمشاركة + القياس الأعمى (Zero-Inspection)",
      ghostRelayFlowPoints: [
        "محرك Arti مدمج أو Orbot: يُقلع خدمة Tor v3 محلياً من libarti_relay.so دون تطبيقات خارجية، ويعرض الأزرار الثلاثة: نسخ، إرسال إلى GhostKey، ومشاركة.",
        "تتبع تشغيلي أعمى تماماً: يعرض التطبيق فقط حالة Tor ووقت التشغيل والاتصالات وحجم الـ RAM (64 أو 128 MiB) مع حماية عميل الويب (CSP + localhost/127.0.0.1 فقط) — بدون أي مكتبة PGP أو سجلات dropId.",
        "حذف فوري من الذاكرة: عند إيقاف الخادم تُمسح مصفوفات UTF-8 ByteArray في الذاكرة وتُلغى كل القوائم، ويُقفل ephemeral keystore تلقائياً.",
      ],
      p2pStudyTitle: "دراسة الجدوى (المرحلة 3): التراسل المباشر P2P بأسلوب Briar مقابل الخادم الأعمى",
      p2pStudyBody:
        "أجرت المعمارية تقييماً هندسياً وأمنياً دقيقاً لإضافة نمط P2P مباشر (حيث يستضيف كل هاتف خدمة .onion دائمة). خلصت الدراسة إلى الإبقاء على الخادم الأعمى وGhost Relay كأساس للتراسل غير المتزامن، وتأجيل Direct .onion P2P كخيار اختياري مستقبلي ('Direct Live Session' فقط) للأسباب التالية:",
      p2pStudyPoints: [
        "قيود بطارية أندرويد: تشغيل 3+ دارات Introduction Points وتحديثات HSDir على الهاتف الأساسي يستهلك البطارية، وتفرض أندرويد 15+ سقف 6 ساعات لخدمات dataSync فضلاً عن قاتلات الخلفية لدى Honor/Xiaomi/Samsung.",
        "شرط التواجد المتزامن: يتطلب P2P المباشر أن يكون الجهازان متصلين معاً في نفس اللحظة، بينما تحل Ghost Relay (مثل Briar Mailbox) والمزامنة المحلية عبر LocalLanMesh وBleMeshEngine وWifiDirectEngine التوصيل عند الغياب.",
        "تسريب حالة الاتصال (Presence Probing): استضافة .onion على هاتف المستخدم تسمح لأي جهة اتصال بفحص HSDir ومعرفة أوقات استيقاظه وسفره بصمت، بخلاف الخادم الأعمى الذي يخفي تواجد الهاتف كلياً.",
      ],
      faqTitle: "الأسئلة الشائعة",
      faqs: [
        {
          q: "هل أحتاج لتثبيت Orbot أو VPN لتشغيل GhostKey؟",
          a: "لا. GhostKey يدمج محرك Tor الرسمي مكتوباً بلغة Rust (Arti) داخل التطبيق نفسه مع توجيه معزول لعناوين .onion.",
        },
        {
          q: "كيف أستورد خادماً خاصاً أو خادم صديق عبر رابط owly.software/#relay=...؟",
          a: "افتح الرابط في أي متصفح أو على صفحة استيراد الخادم (/relay/). يقرأ المتصفح الجزء بعد # محلياً دون إرساله لأي خادم استضافة، ويعرض زر الفتح في GhostKey (ghostkey://relay?url=...) ورمز QR جاهزاً للمسح.",
        },
        {
          q: "كيف أتحقق أن الخادم الذي أتصل به لا يشغّل كوداً معدّلاً (Poisoned Relay)؟",
          a: "افتح تفاصيل الخادم في التطبيق بمقارنة بصمة buildSha256 العائدة من /api/v2/relay-info مع server/relay-checksums.json، وتأكّد من تفعيل رمز الأمان ذي الـ 30 رقماً، واستخدم التوجيه الاحتياطي (Backup Relay) أو شغّل خادمك الخاص.",
        },
        {
          q: "ما الفرق بين GhostKey و Ghost Relay؟",
          a: "GhostKey هو تطبيق التراسل المشفّر للمستخدمين (يحتوي على OpenPGP ومفاتيحك ومحادثاتك). أما Ghost Relay فهو تطبيق مرافق خفيف بلا مفاتيح أو محادثات، وظيفته تحويل هاتف احتياطي إلى خادم .onion أعمى يعمل في RAM لخدمتك أنت ومن تثق بهم.",
        },
        {
          q: "هل يحتفظ الخادم برسائلي بعد استلامها؟",
          a: "لا. الرسائل تُحفظ في الذاكرة العشوائية RAM فقط، وتُحذف فور إرسال تطبيق المستلم إشارة التأكيد (ACK) أو عند انتهاء صلاحيتها.",
        },
        {
          q: "ما الفرق بين Panic Wipe و Duress PIN؟",
          a: "Panic Wipe زر طوارئ يمسح المفاتيح والبيانات وملفات الكاميرا/الصوت المؤقتة فوراً ويغلق التطبيق. أما Duress PIN فهو رمز قفل بديل يبدو عادياً لكنه يقوم بمسح صامت عند إدخاله.",
        },
        {
          q: "هل يعمل GhostKey فعلاً عند انقطاع الإنترنت؟",
          a: "نعم. يدعم التطبيق ثلاث طبقات نقل محلية (BLE Mesh حتى ~100م، Wi-Fi Direct حتى ~200م، وWi-Fi LAN عبر mDNS) بنفس التشفير الكامل End-to-End بدون خادم أو إنترنت.",
        },
        {
          q: "ما هي الوسائط المحمية في RAM وخصوصية الصورة الشخصية والمشاركة المباشرة؟",
          a: "بشكل افتراضي (allowSave=false) لا يمكن للمستلم حفظ الصور أو الصوتيات أو المستندات أو نسخ النصوص خارج التطبيق وتُعرض من الذاكرة فقط. كما يمكنك قصر رؤية صورتك الشخصية على جهات الاتصال الموثّقة فقط، ومشاركة الملفات والنصوص من المعرض إلى GhostKey بأمان خلف شاشة القفل (عبر content:// الخارجي فقط).",
        },
        {
          q: "أي نسخة APK أحملها لهاتفي (arm64-v8a أم النسخ المنفصلة)؟",
          a: "معظم هواتف أندرويد الحديثة تستخدم النسخة الرئيسية arm64-v8a (الأخف والأقرب لإصدار F-Droid). أما للهواتف الأقدم (32-bit) أو محاكيات أندرويد فستجد في صفحة التحميل نسخاً منفصلة لكل من GhostKey وGhost Relay بمعماريات armeabi-v7a وx86_64 وx86.",
        },
        {
          q: "هل هناك تتبع أو إعلانات أو تحليلات على تطبيق أو موقع owly.software؟",
          a: "لا توجد أي إعلانات أو خدمات تتبع أو Google Analytics. موقع owly.software يستضيف الواجهة التعريفية وبوابتي Quick Pair (#pair=) واستيراد الخادم (#relay=) محلياً في المتصفح فقط.",
        },
      ],
    },
    footer: {
      tagline: "تراسل مشفّر بدون وسطاء موثوقين · مبني للخصوصية القصوى.",
      license: "رخصة MIT مفتوحة المصدر",
      linksTitle: "التنقل",
      projectTitle: "المشروع",
      privacyNote: "لا يتضمن هذا الموقع أي ملفات تتبع أو تحليلات أو كوكيز إعلانية.",
    },
  },
  en: {
    dir: "ltr" as const,
    brand: "GhostKey",
    domain: "owly.software",
    nav: {
      home: "Home",
      security: "Security & Architecture",
      download: "Download",
      pair: "Quick Pair",
      relay: "Import Relay",
      docs: "Docs & FAQ",
      switchLang: "عربي",
      switchThemeDark: "Dark Mode",
      switchThemeLight: "Light Mode",
    },
    hero: {
      badge: "Embedded Arti Tor · Zero-Trust Relays · Ghost Relay",
      titleStart: "Owly Software · GhostKey:",
      titleAccent: "End-to-End Encrypted Tor & OpenPGP Messenger.",
      subtitle:
        "GhostKey pairs modern OpenPGP cryptography with The Tor Project's official Rust engine (Arti) built directly in-app with Fail-Closed DNS/DoH and RAM-protected media — backed by hardened RAM-only relays or Ghost Relay with embedded Arti Tor v3.",
      ctaDownload: "Download Signed APK",
      ctaPair: "Open Quick Pair",
      ctaRelay: "Import Relay (.onion)",
      ctaSecurity: "Explore Architecture",
      owlyStageLabel: "Owly Guardian Stage",
      owlyMoods: {
        WAVING: { label: "Greeting", desc: "Owly guards your connection and local keys" },
        CURIOUS: { label: "Inspecting", desc: "Verifying Quick Pair & Relay links locally before trusting" },
        SHY_PIN: { label: "Privacy Shield", desc: "Hiding sensitive numbers and screen previews" },
        KEYGEN: { label: "Key Generation", desc: "Generating Ed25519 / X25519 keys on-device" },
        VERIFIED: { label: "Verified", desc: "30-digit Safety Code confirmed against MITM" },
        LOCKED: { label: "Locked / Wipe", desc: "Hardware-backed lock & instant Panic Wipe" },
      },
    },
    stats: [
      { value: "Arti Rust", label: "Self-contained Tor engine" },
      { value: "0 Bytes", label: "Written to relay disk" },
      { value: "Anti-Replay", label: "Monotonic seq & E2EE receipts" },
      { value: "Ghost Relay", label: "Zero-VPS private .onion relay" },
    ],
    demos: {
      sectionTag: "Interactive Security Lab",
      sectionTitle: "See how GhostKey protects you under pressure",
      sectionSub: "Interact with the cryptographic, physical, and zero-trust relay safeguards built across the suite.",
      flightTitle: "Tor & Hardened Blind Relay Packet Flight",
      flightSub: "Sign-then-Encrypt (monotonic seq) → 3 Tor Hops → RAM Queue → E2EE Receipt & ACK Shred",
      flightSendBtn: "Send Encrypted Message",
      flightReplayBtn: "Replay Simulation",
      flightInputPlaceholder: "Top-secret payload...",
      flightSteps: [
        "1. Sign & Encrypt (Ed25519 + X25519 + seq)",
        "2. Random Padding & Arti Tor Circuit (+ Backup Failover)",
        "3. Stored in Blind Relay RAM (No IP)",
        "4. Decrypted + seq Verified + E2EE Receipt → Purged",
      ],
      xrayTitle: "Owly Night-Vision Lens (ISP X-Ray)",
      xraySub: "Hover or drag across the card to compare standard messengers against GhostKey on the wire",
      xrayModeNormal: "Standard App",
      xrayModeGhost: "With GhostKey",
      panicTitle: "Live Panic Wipe Simulation",
      panicSub: "One tap zeroes out keys, Arti circuits, and temporary media buffers.",
      panicBtn: "Trigger Panic Wipe",
      panicResetBtn: "Restore Demo Sandbox",
      panicWipedMsg: "0x00 00 00 — Keys, circuits & volatile buffers 100% shredded.",
      shieldTitle: "Interactive Privacy Shield (SHY_PIN)",
      shieldSub: "Toggle the privacy veil to watch Owly shield sensitive credentials",
      shieldToggleOn: "Enable Privacy Shield",
      shieldToggleOff: "Reveal Demo Data",
      relayGuardTitle: "Zero-Trust Poisoned Relay Defense Lab",
      relayGuardSub: "Test how GhostKey's client-side defenses defeat tampering, replay, and key-swap attacks from an untrusted relay",
      relayGuardScenarios: [
        {
          id: "replay",
          label: "Replay / Silent Drop",
          attackTitle: "Poisoned Relay Attack: Re-injecting an old envelope or silently dropping a message",
          attackPayload: "RELAY_REPLAY: envelope[seq=41] re-injected (previously seen seq=42)",
          defenseTitle: "Client Mitigation: Monotonic seq Anti-Replay + Signed E2EE Receipts",
          defenseOutcome:
            "AntiReplayTracker rejects duplicate/out-of-order seq <= 41 inside the encrypted payload, while missing signed TYPE_RECEIPT exposes silent drops and triggers backup relay failover.",
        },
        {
          id: "keyswap",
          label: "First-Contact Key-Swap",
          attackTitle: "Poisoned Relay Attack: Substituting a contact's public key during initial pairing",
          attackPayload: "KEY_MISMATCH: Ed25519 fingerprint shifted [9F4A... -> 3C11...]",
          defenseTitle: "Client Mitigation: 30-Digit Safety Numbers + Key-Change Alerts",
          defenseOutcome:
            "Unverified keys require out-of-band 30-digit Safety Number / QR verification before trust, and any sender fingerprint shift triggers an immediate Key-Change Alert.",
        },
        {
          id: "supply",
          label: "Web Console Supply-Chain",
          attackTitle: "Poisoned Relay Attack: Serving altered server/public/ JS to steal keys in browser",
          attackPayload: "GET /index.html -> 404 (GK_SERVE_WEB_UI=0) · SRI sha384 mismatch blocked",
          defenseTitle: "Client Mitigation: SRI-Pinned Standalone Web Bundle + 3rd-Party Warning",
          defenseOutcome:
            "Standalone dist-web/ bundles pin every script with SHA-384 Subresource Integrity, relays default to GK_SERVE_WEB_UI=0, and native clients inspect buildSha256.",
        },
      ],
    },
    featuresGrid: {
      tag: "Core Capabilities & Zero-Trust Hardening",
      title: "Built for hostile networks and untrusted relays alike",
      items: [
        {
          id: "arti",
          title: "Embedded Arti Tor + Fail-Closed DNS & DoH",
          desc: "In-process onion routing via JNI blocking OS DNS completely, Cloudflare/Quad9 DoH for clearnet relays, HTTP/1.1 Keep-Alive, and 32 KiB Arti buffers.",
        },
        {
          id: "crypto",
          title: "OpenPGP + Safety Numbers & Key-Change Alerts",
          desc: "Ed25519 + X25519 DMs and AES-256-GCM groups paired with mandatory 30-digit Safety Number verification and instant key-change alerts.",
        },
        {
          id: "antireplay",
          title: "Anti-Replay, E2EE Receipts & Unified Failover",
          desc: "Monotonic seq counters inside encrypted envelopes, signed delivery receipts, 2-strike hysteresis primary/backup relay failover, and buildSha256 provenance checks.",
        },
        {
          id: "physical",
          title: "RAM-Protected Media, Avatar Privacy & Duress PIN",
          desc: "No-save default (allowSave=false), Verified-Only profile photo visibility, Ephemeral RAM mode, silent Duress PIN, Panic Wipe, and zero-overwrite PDF/camera shredding.",
        },
        {
          id: "media",
          title: "Android Share Target, Folders & Scheduled Send",
          desc: "WhatsApp-style Share Target to Contacts & Groups (deferred behind App Lock, external content:// only), RAM-only scheduled queue, chat folders, custom quick reactions & font sizing.",
        },
        {
          id: "selfhost",
          title: "1-Click Self-Hosting & Ghost Relay (Embedded Arti)",
          desc: "Deploy with Docker / Umbrel / Start9 / CasaOS, or run Ghost Relay with Simple/Pro modes, AlarmManager scheduling, embedded Arti Tor v3 (libarti_relay.so), and opt-in Web Client.",
        },
        {
          id: "quickpair",
          title: "Zero-Knowledge Quick Pair & #relay Links",
          desc: "5-minute #pair= invites and 1-tap #relay= imports stay strictly inside your browser's URL #fragment — never transmitted to web hosts.",
        },
        {
          id: "mesh",
          title: "Off-Grid Mesh & Isolated In-App Viewer",
          desc: "Seamless local E2EE messaging via BLE Mesh (~100m), Wi-Fi Direct (~200m), & LAN mDNS alongside an isolated in-memory PDF, DOCX, and text document viewer.",
        },
        {
          id: "webclient",
          title: "Responsive Web Client & SRI Bundle (SHA-384)",
          desc: "Multi-section RTL/LTR web client matching native protections (allowSave, RAM scheduler, folders, custom reactions & avatar privacy) plus SHA-384 SRI standalone bundle.",
        },
      ],
    },
    selfHostSection: {
      tag: "Self-Host or Go Zero-Server",
      title: "Spin up your own .onion relay in 60 seconds — or skip the VPS completely",
      sub: "Never rely on a single public relay. Deploy a hardened container on your own hardware or run the Ghost Relay companion app on a spare phone.",
      cards: [
        {
          id: "docker",
          badge: "Phase 2 · One-Click Stack",
          title: "Self-Hosted .onion Relay (Docker & Homelab)",
          desc: "Hardened container bundling the Wire v2 Node.js relay (bound strictly to 127.0.0.1) behind a Tor v3 Hidden Service with PoW DoS defenses and a scannable terminal QR on startup.",
          bullets: [
            "Ready-to-run templates for Umbrel, Start9, CasaOS & Raspberry Pi",
            "Automated Cloud-Init & Terraform (Hetzner) VPS provisioning",
            "API-only by default (GK_SERVE_WEB_UI=0) — persists .onion identity only",
          ],
          command: "docker compose up -d --build && docker logs ghostkey-relay",
          ctaLabel: "Read Self-Hosting Guide",
          ctaHref: "/docs/#self-host",
        },
        {
          id: "ghost-relay",
          badge: "Phase 4 · Zero VPS",
          title: "Ghost Relay Companion App (Android)",
          desc: "Turn any Android 8.0+ handset into a private RAM-only Tor v3 blind relay — pick Simple Mode (Start/Stop + AlarmManager Schedule after battery grant) or Pro Mode (Spare Device WakeLock/WifiLock & opt-in Web Client).",
          bullets: [
            "Embedded Arti Tor v3 engine (libarti_relay.so) + Orbot Bridge fallback — zero VPS needed",
            "Simple & Pro Modes + AlarmManager scheduling + opt-in Web Client (OFF by default)",
            "Zero-inspection aggregate telemetry + buildSha256 & webUiSha256 on /api/v2/relay-info",
          ],
          command: "ghostkey://relay?url=http%3A%2F%2F<56-char>.onion&name=Ghost%20Relay",
          ctaLabel: "Get Ghost Relay",
          ctaHref: "/download/#ghost-relay",
        },
      ],
      p2pNoteTitle: "Phase 3 Architecture Note: Why Blind Relay + Ghost Relay beats 24/7 handset P2P",
      p2pNoteDesc:
        "Our Briar-style P2P feasibility study found that hosting a persistent .onion service on a daily-carry phone hits Android 15+ 6-hour dataSync caps, OEM battery killers, simultaneous-online delivery failures, and silent HSDir online-presence probing. GhostKey keeps the Blind Relay + Ghost Relay intact for async delivery and evaluates Direct .onion P2P strictly as a future opt-in live-session mode alongside our existing BLE/Wi-Fi Direct/LAN mesh.",
      p2pNoteLink: "Read full Phase 3 findings in Docs",
    },
    pairModal: {
      badge: "5-Minute Quick Pair Invite",
      title: "You received a GhostKey encrypted chat invite",
      subtitle:
        "This invite code was parsed locally inside your browser (#fragments are never sent to servers). Launch GhostKey to complete pairing over Tor.",
      codeLabel: "Invite Code",
      openApp: "Open in GhostKey App",
      copyCode: "Copy Code",
      copied: "Copied!",
      needApp: "Don't have the app yet?",
      downloadBtn: "Download Signed APK",
      dismiss: "Continue to Site",
    },
    relayModal: {
      badge: "One-Tap Relay Import · Zero-Knowledge",
      title: "Import a Private GhostKey Relay",
      subtitle:
        "This relay address was parsed strictly inside your browser from the URL #fragment — zero bytes were sent to any web server.",
      primaryLabel: "Primary Relay Endpoint",
      backupLabel: "Backup Failover Relay",
      nameLabel: "Relay Label",
      transportOnion: "Tor v3 (.onion)",
      transportHttps: "HTTPS Clearnet",
      transportLoopback: "Local Loopback",
      openApp: "Open in GhostKey",
      copyUrl: "Copy Relay URL",
      copyDeepLink: "Copy Deep Link",
      copied: "Copied!",
      downloadBtn: "Download GhostKey APK",
      dismiss: "Dismiss",
      qrCaption: "Scan with GhostKey (Settings → Relay → Import Relay)",
      trustNoticeTitle: "Zero-Trust Relay Notice: What this relay can & cannot see",
      trustNoticeBody:
        "A relay NEVER sees plaintext messages, PGP keys, or contacts (all encrypted & signed end-to-end on your device). It CAN observe random dropId identifiers, padded bucket sizes (512B/16KB), and send/poll timing. Always verify Safety Numbers (30 digits) with contacts and inspect buildSha256 provenance.",
    },
    relayPage: {
      tag: "One-Tap Relay Import · #relay=...",
      title: "Import a Self-Hosted or Ghost Relay Endpoint",
      sub: "Paste an owly.software/#relay=... link, ghostkey://relay?... URI, or raw v3 .onion address to inspect it locally, generate a scannable QR code, and launch GhostKey in one tap.",
      toolTitle: "Client-Side Relay Link Inspector & QR Builder",
      toolDesc:
        "Validates Tor v3 .onion (56-char base32), HTTPS clearnet hosts, and local loopback addresses (127.0.0.1 / localhost), plus optional backup failover & label.",
      primaryPlaceholder: "http://<56-char>.onion or https://relay.example.org or owly.software/#relay=...",
      backupPlaceholder: "Optional backup relay URL (e.g. http://...onion)",
      labelPlaceholder: "Optional label (e.g. My Home Relay)",
      sampleBtn: "Try .onion Example",
      invalidUrl:
        "Invalid or unsafe relay URL. Only Tor v3 (56-char .onion), HTTPS clearnet hosts, or loopback addresses are permitted; clearnet http://, userinfo (@), javascript:/data: schemes, path traversal, and URLs > 512 chars are rejected.",
      copyWebLinkBtn: "Copy owly.software/#relay= Link",
      splitTitle: "Why owly.software never sees your private relay address",
      splitUrlServer: "Sent to static host to load the page only",
      splitUrlClient: "Stays strictly in your browser (#fragment) — never transmitted",
      rulesTitle: "Strict Security Rules (Matched to RelayImportParser.kt)",
      rules: [
        "Allows only Tor v3 .onion (56 base32 chars), https:// clearnet hosts, or 127.0.0.1 / localhost loopback.",
        "Rejects clearnet http://, embedded userinfo (user:pass@), control/CRLF/bidi characters, and query/fragment injection.",
        "Rejects javascript:, file:, data: schemes, .. traversal, and endpoint URLs exceeding 512 characters.",
      ],
    },
    securityPage: {
      tag: "Security Architecture & Threat Model",
      title: "Four pillars — plus full Poisoned Relay defense",
      sub: "Every layer assumes the network is actively surveilled and the relay infrastructure itself could be compromised.",
      pillars: [
        {
          title: "1. Transport Anonymity via Arti Tor & Fail-Closed DNS",
          points: [
            "Runs The Tor Project's official Rust implementation (Arti) in-process with 32 KiB buffers, HTTP/1.1 Keep-Alive, and unified 2-strike relay failover.",
            "FailClosedTorDns blocks OS DNS completely and rejects trailing-dot .onion. hostnames; ClearnetDoHDns restricts HTTPS relays to Cloudflare & Quad9 DoH.",
            "Relays (including Ghost Relay via libarti_relay.so) run as Tor v3 Onion Services with HiddenServicePoWDefensesEnabled.",
          ],
        },
        {
          title: "2. Cryptographic Integrity & Peer Verification",
          points: [
            "Mandatory Sign-then-Encrypt using Ed25519 + X25519 with strict SEIPD/MDC verification.",
            "30-digit Safety Code comparison + Key-Change Alerts when any sender fingerprint shifts.",
            "Message Requests gate quarantines unknown senders until explicitly accepted.",
          ],
        },
        {
          title: "3. Blind RAM-Only Relay & Anti-Tamper Hardening",
          points: [
            "Mailboxes use random 32-byte hex Drop-IDs; the server stores only SHA-256(readToken) in RAM.",
            "ACK-based deletion, monotonic seq Anti-Replay, and signed E2EE delivery receipts.",
            "Fixed 512 B / 16 KB bucket padding plus optional backup/split relay failover routing.",
          ],
        },
        {
          title: "4. Physical Seizure, Protected RAM Media & Safe Share Target",
          points: [
            "Fail-closed RAM-only media (allowSave=false default) + Verified-Only profile photo visibility (encrypted in SecureStore).",
            "ShareIntentSanitizer accepts strictly external content:// URIs deferred behind LockScreen/Onboarding, alongside zero-persistence Ephemeral RAM mode.",
            "Optional AES-256-GCM hardware-backed keystore, Panic Wipe, silent Duress PIN, FLAG_SECURE, and zero-overwrite camera/audio/PDF cache shredding.",
          ],
        },
      ],
      poisonedSection: {
        tag: "Phase 1 Hardening · Zero-Trust Relay",
        title: "Poisoned / Untrusted Relay Threat Model",
        sub: "Even without breaking OpenPGP, a malicious or compromised relay retains 5 dangerous capabilities. Here is how GhostKey closes each vector:",
        headers: ["Attack Vector on a Poisoned Relay", "Why It Matters", "Implemented GhostKey Mitigation"],
        rows: [
          [
            "1. Web Console Supply-Chain MITM (server/public/)",
            "A poisoned relay could serve modified JavaScript to capture keys, skip signature checks, or exfiltrate browser plaintext.",
            "Standalone SRI-pinned web bundle (npm run build:web-bundle -> dist-web/sri-manifest.json with SHA-384), relays default to API-only (GK_SERVE_WEB_UI=0), and explicit warnings against 3rd-party relay web UIs.",
          ],
          [
            "2. First-Contact / Key-Swap MITM",
            "During initial Quick Pair or contact introduction, an unverified key exchange could be intercepted if fingerprint checks are skipped.",
            "Mandatory/high-visibility 30-digit Safety Numbers and QR verification before marking trusted, paired with instant Key-Change Alerts if a sender fingerprint ever shifts.",
          ],
          [
            "3. Selective Drop, Delay, Reorder & Replay",
            "A modified relay can silently drop messages/ACKs, withhold group rotations, or replay previously captured ciphertexts.",
            "Client AntiReplayTracker enforcing persistent/session msgId deduplication and monotonic seq counters inside encrypted envelopes, plus signed E2EE delivery receipts (TYPE_RECEIPT) so senders detect silent drops.",
          ],
          [
            "4. Traffic & dropId Timing Correlation",
            "Without plaintext, relays still see dropId identifiers, bucket sizes, and send/subscribe timing patterns.",
            "Fixed 512 B / 16 KiB bucket padding plus backupServerBaseUrl & splitRoutingEnabled multi-relay failover so no single relay holds all traffic patterns or censorship power.",
          ],
          [
            "5. Unverified Server Code",
            "Users need a clear way to tell whether a third-party .onion relay runs unmodified GhostKey server code.",
            "Deterministic buildSha256 exposed at /api/v2/relay-info (matched against server/relay-checksums.json) alongside clear in-app relay trust disclosures.",
          ],
        ],
      },
      meshTitle: "Off-Grid Mesh Networking",
      meshSub: "When internet access is down or blocked, GhostKey switches seamlessly to local encrypted hops:",
      meshNodes: [
        { name: "BLE Mesh", range: "~100m", desc: "Bluetooth Low Energy multi-hop relay across nearby peers." },
        { name: "Wi-Fi Direct P2P", range: "~200m", desc: "Direct peer-to-peer link without routers or access points." },
        { name: "Wi-Fi LAN Mesh", range: "Local Subnet", desc: "Automatic mDNS/NSD discovery on local Wi-Fi networks." },
      ],
      auditTitle: "Security Audit Status & Known Limitations",
      auditHeaders: ["Component", "Status", "Details"],
      auditRows: [
        ["Tor Transport & Fail-Closed DNS", "Implemented", "Tor v3 via embedded Arti Rust (no Orbot/VPN), OS DNS blocked, Cloudflare/Quad9 DoH, and HTTP/1.1 Keep-Alive."],
        ["Core Cryptography", "Hardened", "Ed25519 + X25519 + AES-256-GCM with SEIPD/MDC checks."],
        ["Zero-Trust Relay Hardening", "Implemented", "Anti-Replay (seq), E2EE receipts, SRI web bundle, 2-strike failover, buildSha256 & webUiSha256."],
        ["Protected Media & Share Target", "Hardened", "allowSave=false default, Verified-Only avatars, PDF/camera shredding, and lock-gated Share Target sanitization."],
        ["Ghost Relay (libarti_relay.so)", "Implemented", "In-process Arti Tor v3 blind relay, Simple/Pro modes, AlarmManager schedule, and opt-in Web Client (OFF by default)."],
        ["Forward Secrecy", "Partial (Notice)", "OpenPGP asymmetric subkeys; no per-message Double Ratchet."],
        ["Relay Metadata", "Notice", "Relay cannot read payloads, but sees timing and drop activity (mitigate via Self-Hosting or Ghost Relay)."],
      ],
    },
    downloadPage: {
      tag: "Official Downloads & Verification",
      title: "Get GhostKey & Ghost Relay for Android",
      sub: "Native Kotlin + Jetpack Compose apps with embedded Arti Rust Tor. Every release is built, tested, and signed automatically in CI.",
      latestCardTitle: "GhostKey Messenger (com.ghostkey.app)",
      loadingRelease: "Fetching latest release from GitHub...",
      fallbackNote: "Could not reach GitHub API automatically — use the direct Releases page below.",
      versionLabel: "Version",
      dateLabel: "Published",
      sizeLabel: "Size",
      downloadApkBtn: "Download Signed APK",
      viewAllReleases: "All GitHub Releases",
      fdroidTitle: "F-Droid Inclusion & Reproducible Builds",
      fdroidBadge: "Inclusion Metadata Ready",
      fdroidDesc:
        "F-Droid recipes (metadata/com.ghostkey.app.yml and metadata/com.ghostkey.relay.yml) plus bilingual Fastlane listings compile Arti Rust completely offline with NDK r27c and scandelete prebuilt .so verification. Until live in F-Droid, install the RSA-4096 signed APKs from GitHub Releases.",
      fdroidBtn: "GhostKey F\u2011Droid",
      fdroidRelayBtn: "Ghost Relay F\u2011Droid",
      ghostRelayCard: {
        badge: "Companion App · Zero VPS",
        title: "Ghost Relay — Private .onion Relay (com.ghostkey.relay)",
        desc: "A minimal single-screen Android app that turns any spare Android 8.0+ phone (or temporarily your own handset) into a RAM-only Tor v3 blind dead-drop relay (64 MiB default / 128 MiB high-memory profile) with zero PGP libs, zero chat screens, and 100% Wire Protocol v2 parity.",
        highlights: [
          "Simple & Pro Modes: Clean Start/Stop + Schedule after battery grant, or Spare Device WakeLock/WifiLock controls.",
          "Embedded Arti Tor v3 (libarti_relay.so), Orbot Bridge fallback, plus opt-in Web Client serving (OFF by default).",
          "Deterministic buildSha256 & webUiSha256 on /api/v2/relay-info for verifiable code provenance.",
        ],
        downloadBtn: "Download Ghost Relay APK",
        guideBtn: "Read Setup Guide",
      },
      legacyCard: {
        badge: "Legacy Phones & Emulators",
        title: "Separate ABI APKs (32-bit ARM & x86/x86_64)",
        desc: "The primary F-Droid and GitHub APK stays lean for modern arm64-v8a phones only. Need an older 32-bit ARM device or an Android emulator? Download a dedicated ABI build below:",
        emptyNote: "Separate ABI APKs will appear here once the next release finishes building, or browse GitHub Releases.",
      },
      webBundleCard: {
        badge: "Phase 1 · Verifiable Web Client",
        title: "SRI-Pinned Standalone Web Bundle & buildSha256",
        desc: "Avoid Web Console supply-chain MITM on third-party relays: build the standalone static bundle locally with SHA-384 Subresource Integrity hashes (server/dist-web/sri-manifest.json) and verify relay source checksums via server/relay-checksums.json.",
        commands: `cd server
npm run build:web-bundle
npm run checksums`,
      },
      verifyTitle: "Build From Source & Verification",
      verifySteps: [
        "1. Every GitHub Release APK is signed with a stable release keystore for seamless in-place upgrades.",
        "2. Building from source compiles Arti Rust (aarch64-linux-android or target ABI) with Android NDK r27c into libarti_mobile.so (rust/arti-mobile) and libarti_relay.so (rust/arti-relay).",
        "3. Full source code (Android, Ghost Relay, Rust, Relay Server, Deploy Templates, and Website) is auditable under the MIT License.",
      ],
    },
    pairPage: {
      tag: "Quick Pair · Zero-Knowledge Rendezvous",
      title: "Pair in 5 minutes — without telling any server who you are",
      sub: "Share a 10-character code or link. Your contact card is sealed locally with PBKDF2 + AES-256-GCM and burns on first read.",
      toolTitle: "Receive & Open a Quick Pair Invite",
      toolDesc: "Quick Pair codes are generated inside the GhostKey Android app. If a friend sent you a 10-character code or invite link, paste it here to launch the app or scan via QR.",
      inputPlaceholder: "Paste XXXXX-XXXXX or full invite link...",
      sampleBtn: "Try Example",
      invalidCode: "Enter a valid 10-character invite code (excluding 0, 1, O, I) to reveal the App Link and QR code.",
      openAppBtn: "Open in GhostKey App",
      copyWebLinkBtn: "Copy Web Invite Link",
      qrCaption: "Scan with GhostKey camera on another device",
      splitTitle: "Why owly.software never sees your pairing code",
      splitUrlServer: "Sent to host to load the page",
      splitUrlClient: "Stays strictly in your browser (#fragment) — never transmitted",
      howSteps: [
        { title: "1. Blind Slot Derivation", desc: "Derives slotId = SHA-256(\"gk-rv-id-v1:\" + code) so the relay never learns the code." },
        { title: "2. Local Sealed Card", desc: "Contact card is encrypted with PBKDF2 (100k rounds) + AES-256-GCM and stored for 5 minutes on the Onion Relay." },
        { title: "3. Burn After Reading", desc: "The very first fetch retrieves the sealed blob and immediately deletes the slot from relay RAM." },
      ],
    },
    docsPage: {
      tag: "Documentation & Quick Start",
      title: "Guides, One-Click Self-Hosting, Ghost Relay & FAQ",
      sub: "Everything you need to start messaging privately, deploy your own Tor v3 relay in one click, or run Ghost Relay with zero VPS.",
      quickStartTitle: "Quick Start Guide",
      quickStartSteps: [
        { title: "4-Step Onboarding & Security Primer", desc: "Generates Ed25519/X25519 keys locally, walks through privacy choices, and sets encrypted vault or Ephemeral RAM mode." },
        { title: "Tor Transport & Relay Setup Wizard", desc: "Embedded Arti Rust bootstraps with Fail-Closed DNS — or scan a self-hosted QR, Ghost Relay link, or #relay=... URI." },
        { title: "Pair & Verify Safety Numbers", desc: "Exchange keys via 5-minute Quick Pair or QR, then confirm the 30-digit Safety Code (unlocks Verified-Only profile photos)." },
        { title: "Message & Share Directly", desc: "Share from Gallery or any app directly to Contacts & Groups behind App Lock, with RAM-only media, folders & scheduled messages." },
      ],
      selfHostTitle: "One-Click Self-Hosted Relay Setup",
      selfHostSub:
        "Runs the Wire Protocol v2 Node.js relay (bound strictly to 127.0.0.1:8765) behind a Tor v3 Hidden Service with PoW DoS defenses and API-only mode (GK_SERVE_WEB_UI=0). Only the hidden_service/ identity key persists; all mailboxes stay strictly in RAM.",
      selfHostTabs: [
        {
          id: "docker",
          label: "Docker Compose / Pi",
          summary: "Fastest path on Linux, macOS, Windows, or Raspberry Pi (ARM64/ARMv7). Once Tor bootstraps (~15–45s), the container prints your .onion URL, Build SHA256, and scannable terminal QR.",
          code: `git clone https://github.com/ahmed-elbasyony123/GHOSTKEY.git
cd GHOSTKEY
docker compose up -d --build
docker logs ghostkey-relay`,
        },
        {
          id: "homelab",
          label: "Umbrel / Start9 / CasaOS",
          summary: "Pre-wired homelab app-store manifests under deploy/ in the repository:",
          code: `# UmbrelOS
# Copy deploy/umbrel/ into your Umbrel apps directory as ghostkey-relay
# deploy/umbrel/exports.sh exposes APP_GHOSTKEY_RELAY_ONION_URL & DEEP_LINK

# Start9 (StartOS)
cd deploy/start9 && start-sdk pack   # Sideload .s9pk in StartOS -> System

# CasaOS
# App Store -> Custom Install -> Import deploy/casaos/docker-compose.yml`,
        },
        {
          id: "cloud",
          label: "Cloud-Init & Terraform",
          summary: "One-click VPS provisioning (Hetzner, DigitalOcean, Vultr, AWS) with UFW denying all inbound ports except SSH:",
          code: `# Cloud-Init: Paste deploy/cloud-init/ghostkey-relay.yaml into VPS User Data
ssh root@<VPS_IP> 'docker logs ghostkey-relay'

# Or Terraform one-click preset (Hetzner Cloud):
cd deploy/terraform
terraform init
terraform apply -var="hcloud_token=$HCLOUD_TOKEN" \\
  -var="ssh_public_key=$(cat ~/.ssh/id_ed25519.pub)" \\
  -var='ssh_allowed_cidrs=["YOUR.PUBLIC.IP/32"]'
$(terraform output -raw qr_logs_command)`,
        },
      ],
      selfHostScanTitle: "Scanning the Startup Terminal QR into GhostKey",
      selfHostScanSteps: [
        "1. Run docker logs ghostkey-relay on your host or SSH session to print the terminal QR (ghostkey://relay?url=...) and Build SHA256.",
        "2. In GhostKey Android, open Settings → Relay → Import Relay (or Scan QR) and point the camera at the terminal.",
        "3. GhostKey connects over embedded Arti Tor, probes /api/v2/ping and /api/v2/relay-info, and displays buildSha256 so you can verify it against server logs and server/relay-checksums.json.",
      ],
      ghostRelayGuideTitle: "Ghost Relay Companion App Guide (Phase 4 — Zero VPS)",
      ghostRelayGuideSub:
        "Zero-server asynchronous delivery: run a 100% RAM-only Wire Protocol v2 blind relay behind an embedded Tor v3 Hidden Service on Android (com.ghostkey.relay).",
      ghostRelayModes: [
        {
          title: "Simple Mode — Minimal Start/Stop & Schedule",
          desc: "Once battery optimization exemption is granted, Simple Mode reveals a clean Start/Stop toggle and AlarmManager relay scheduler, showing an Unrestricted Battery status badge even in Same-Device mode.",
        },
        {
          title: "Pro Mode — Spare Device 24/7, Arti/Orbot & Opt-In Web Client",
          desc: "Full controls for Spare Device Mode (specialUse Foreground Service + PARTIAL_WAKE_LOCK & WifiLock), switching between Embedded Arti Tor v3 (libarti_relay.so) and Orbot Bridge, plus opt-in Web Client serving (OFF by default) with webUiSha256 verification.",
        },
      ],
      ghostRelayFlowTitle: "Copy / Send / Share Workflow & Zero-Inspection Telemetry",
      ghostRelayFlowPoints: [
        "Built-in Arti Tor v3 (libarti_relay.so) or Orbot: starts a private .onion dead-drop locally with one-tap Copy, Send to GhostKey (ACTION_VIEW), and Share.",
        "Zero-inspection by construction: displays only aggregate Tor state, uptime, WebSockets, and RAM usage (64 / 128 MiB) while locking the optional Web UI with strict CSP & loopback-only binding — zero PGP libs or dropId logs.",
        "Instant RAM wipe on Stop: clears UTF-8 ByteArray queues, shreds active buffers, and cleans up ephemeral Tor keystore state.",
      ],
      p2pStudyTitle: "Phase 3 Feasibility Study: Briar-Style Direct P2P vs. Blind Relay",
      p2pStudyBody:
        "We evaluated adding a Briar-style direct client-to-client .onion mode (where every user's phone hosts a persistent hidden service). The architecture gate keeps the Blind Relay + Ghost Relay intact and defers Direct .onion P2P strictly as a future optional opt-in 'Direct Live Session' mode for three concrete reasons:",
      p2pStudyPoints: [
        "Android Battery & OS Caps: Hosting 3+ persistent Introduction Point circuits and HSDir refreshes drains mobile batteries, hits Android 15's 6h/24h dataSync FGS limit, and gets killed by Honor/Xiaomi/Samsung background managers.",
        "Simultaneous-Online Constraint: Pure direct Tor P2P fails whenever the recipient's phone is asleep or offline, whereas Ghost Relay (like Briar Mailbox) plus our existing LocalLanMesh, BleMeshEngine, and WifiDirectEngine handle async & proximity sync cleanly.",
        "Online-Presence Probing Exposure: Hosting a personal .onion on a user's daily phone lets any peer silently probe HSDir descriptors to track sleep/wake and mobility windows — a risk blind relays completely eliminate.",
      ],
      faqTitle: "Frequently Asked Questions",
      faqs: [
        {
          q: "Do I need Orbot or an external VPN to use GhostKey?",
          a: "No. GhostKey embeds The Tor Project's official Rust engine (Arti) directly inside the Android app with isolated .onion routing.",
        },
        {
          q: "How does one-tap relay import via owly.software/#relay=... work?",
          a: "Opening a #relay= link on owly.software or /relay/ parses the endpoint strictly inside your browser (fragments are never sent to web servers), validates it against strict Tor v3 / HTTPS / loopback rules, and gives you a one-tap Open in GhostKey button plus a QR code.",
        },
        {
          q: "How can I verify a third-party relay isn't running modified ('poisoned') code?",
          a: "Inspect the relay's buildSha256 returned by /api/v2/relay-info against server/relay-checksums.json, verify 30-digit Safety Numbers with every contact, enable backup/split relay failover, or self-host / run Ghost Relay yourself.",
        },
        {
          q: "What is the difference between GhostKey and Ghost Relay?",
          a: "GhostKey (com.ghostkey.app) is the encrypted messenger holding your OpenPGP keys and chats. Ghost Relay (com.ghostkey.relay) is a lightweight companion app with zero crypto keys or chat UI that turns a spare Android device into your personal RAM-only .onion relay.",
        },
        {
          q: "Does the relay server keep my messages?",
          a: "No. Messages sit strictly in volatile RAM until the recipient acknowledges receipt (ACK) or the TTL expires.",
        },
        {
          q: "What is the difference between Panic Wipe and Duress PIN?",
          a: "Panic Wipe immediately destroys keys, circuits, and temporary media buffers and exits the app. Duress PIN looks like a normal unlock code at the lock screen but silently performs a full wipe.",
        },
        {
          q: "Does GhostKey actually work when the internet is completely down?",
          a: "Yes. GhostKey supports multi-hop BLE Mesh (~100m), Wi-Fi Direct P2P (~200m), and local Wi-Fi LAN mDNS discovery using the exact same End-to-End encryption with zero servers required.",
        },
        {
          q: "How do Protected RAM-Only Media, Verified-Only Profile Photos, and Android Share Target work?",
          a: "Media defaults to fail-closed RAM-only viewing (allowSave=false), blocking export and text copy unless explicitly enabled by the sender. You can restrict your profile photo to Verified-Only contacts, and share photos, files, or text directly from your Gallery to Contacts & Groups behind App Lock (external content:// URIs only).",
        },
        {
          q: "Which APK architecture should I download (arm64-v8a vs. separate ABI builds)?",
          a: "Most modern Android phones use the lean arm64-v8a primary build (matching F-Droid). For older 32-bit ARM phones or Android emulators, the Download page automatically lists separate GhostKey and Ghost Relay APKs for armeabi-v7a, x86_64, and x86.",
        },
        {
          q: "Are there ads, trackers, or analytics on owly.software?",
          a: "Zero ads, zero trackers, and zero analytics cookies. owly.software serves only the product site, downloads, and client-side #pair= / #relay= handoffs.",
        },
      ],
    },
    footer: {
      tagline: "Encrypted messaging without trusted intermediaries · Built for absolute privacy.",
      license: "Open Source under MIT License",
      linksTitle: "Navigation",
      projectTitle: "Project",
      privacyNote: "Zero tracking scripts, zero analytics, zero advertising cookies.",
    },
  },
} as const;
