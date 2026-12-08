# ProGuard / R8 rules for Ghost Relay (com.ghostkey.relay)

# Strip verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# Standard Kotlin & Coroutines reflection metadata
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# JNI entrypoints for optional Embedded Arti Onion Service (libarti_relay.so)
-keepclasseswithmembers class com.ghostkey.relay.tor.ArtiRelayNative {
    native <methods>;
}

# ZXing Core (QR code encoding only; R8 strips unused formats)
-dontwarn com.google.zxing.**
