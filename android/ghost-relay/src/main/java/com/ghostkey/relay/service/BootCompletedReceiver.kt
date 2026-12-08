package com.ghostkey.relay.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.ghostkey.relay.tor.OnionServiceMode

/**
 * Optional boot receiver (disabled in AndroidManifest by default).
 *
 * Automatically resumes the RAM-only relay after reboot only when the operator explicitly enabled
 * Spare Device auto-start.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        if (!RelayPreferences.isAutoStartOnBootEnabled(context)) return
        val mode = RelayPreferences.getMode(context)
        if (mode != OnionServiceMode.SPARE_DEVICE) return

        RelayForegroundService.startRelay(
            context = context,
            mode = mode,
            backendType = RelayPreferences.getBackendType(context),
            persistentIdentity = RelayPreferences.isPersistentIdentity(context),
            orbotOnionHost = RelayPreferences.getOrbotOnionHost(context)
        )
    }

    companion object {
        fun setEnabled(context: Context, enabled: Boolean) {
            val component = ComponentName(context.applicationContext, BootCompletedReceiver::class.java)
            val newState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                context.applicationContext.packageManager.setComponentEnabledSetting(
                    component,
                    newState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
