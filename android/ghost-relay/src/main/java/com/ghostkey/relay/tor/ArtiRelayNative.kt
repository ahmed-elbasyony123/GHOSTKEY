package com.ghostkey.relay.tor

/**
 * Optional JNI bridge to `libarti_relay.so` (Rust `arti-mobile` built with `--features onion-service`).
 *
 * Loads safely without crashing when the native binary is not yet bundled in the APK so the user
 * can seamlessly fall back to Orbot / Tor Bridge or Local Loopback mode.
 */
object ArtiRelayNative {
    @Volatile
    var isNativeLibraryAvailable: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    init {
        try {
            System.loadLibrary("arti_relay")
            isNativeLibraryAvailable = true
            loadError = null
        } catch (t: UnsatisfiedLinkError) {
            isNativeLibraryAvailable = false
            loadError = "libarti_relay.so not bundled in this build"
        } catch (t: SecurityException) {
            isNativeLibraryAvailable = false
            loadError = "Native library loading blocked by security policy"
        }
    }

    external fun startRelayNative(
        stateDir: String,
        cacheDir: String,
        targetPort: Int,
        persistentIdentity: Boolean
    ): Int

    external fun getOnionHostnameNative(): String?

    external fun getBootstrapProgressNative(): Int

    external fun getActiveStreamCountNative(): Int

    external fun getLastErrorNative(): String?

    external fun stopRelayNative()
}
