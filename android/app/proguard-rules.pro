# Proguard / R8 rules for GhostKey
# Retain only the BouncyCastle JCA/OpenPGP classes actually required (PQC/X509 are stripped)
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jce.spec.** { *; }
-keep class org.bouncycastle.jcajce.spec.** { *; }
-keep class org.bouncycastle.jcajce.provider.config.** { *; }
-keep class org.bouncycastle.jcajce.provider.util.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EdEC** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.edec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.ec.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.PBE** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA** { *; }
-keep class org.bouncycastle.jcajce.provider.drbg.** { *; }
-keep class org.bouncycastle.openpgp.** { *; }
-keep class org.bouncycastle.bcpg.** { *; }
# Retain core primitives used by Ed25519/X25519/AES/SHA while allowing R8 to strip unused ciphers
-keep class org.bouncycastle.crypto.digests.SHA* { *; }
-keep class org.bouncycastle.crypto.engines.AES* { *; }
-keep class org.bouncycastle.crypto.modes.GCM* { *; }
-keep class org.bouncycastle.crypto.modes.CFB* { *; }
-keep class org.bouncycastle.crypto.paddings.** { *; }
-keep class org.bouncycastle.crypto.generators.** { *; }
-keep class org.bouncycastle.crypto.params.** { *; }
-keep class org.bouncycastle.crypto.signers.Ed25519* { *; }
-keep class org.bouncycastle.crypto.agreement.X25519* { *; }
-dontwarn org.bouncycastle.**

# Standard Kotlin & Coroutines reflection metadata
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# JNI entrypoints for Embedded Arti Tor (Rust)
-keepclasseswithmembers class com.ghostkey.app.net.ArtiTorManager {
    native <methods>;
}

# ZXing Core (QR code generation & scanning — R8 strips unused 1D/2D formats)
-dontwarn com.google.zxing.**

# Strip verbose/debug/info logs in release builds to avoid leaking metadata to logcat
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
