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
        val appCtx = context.applicationContext
        val schedule = RelayPreferences.getSchedule(appCtx).sanitized()

        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            if (schedule.enabled) {
                RelayScheduler.sync(appCtx)
            }
            return
        }

        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        if (schedule.enabled) {
            RelayScheduler.sync(appCtx)
            if (schedule.isWithinActiveWindow(System.currentTimeMillis())) {
                RelayForegroundService.startRelay(
                    context = appCtx,
                    mode = RelayPreferences.getMode(appCtx),
                    backendType = RelayPreferences.getBackendType(appCtx),
                    persistentIdentity = RelayPreferences.isPersistentIdentity(appCtx),
                    orbotOnionHost = RelayPreferences.getOrbotOnionHost(appCtx)
                )
                return
            }
        }

        if (!RelayPreferences.isAutoStartOnBootEnabled(appCtx)) return
        val mode = RelayPreferences.getMode(appCtx)
        if (mode != OnionServiceMode.SPARE_DEVICE) return

        RelayForegroundService.startRelay(
            context = appCtx,
            mode = mode,
            backendType = RelayPreferences.getBackendType(appCtx),
            persistentIdentity = RelayPreferences.isPersistentIdentity(appCtx),
            orbotOnionHost = RelayPreferences.getOrbotOnionHost(appCtx)
        )
    }

    companion object {
        fun syncEnabledState(context: Context) {
            val shouldEnable = RelayPreferences.isAutoStartOnBootEnabled(context) ||
                RelayPreferences.getSchedule(context).enabled
            setEnabled(context, shouldEnable)
        }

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
