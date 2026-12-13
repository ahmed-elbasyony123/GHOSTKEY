package com.ghostkey.relay.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Manages Android [AlarmManager] start/stop wakeups for [RelayScheduleConfig].
 *
 * Uses `setExactAndAllowWhileIdle` only when exact-alarm permission is already granted,
 * cleanly falling back to `setAndAllowWhileIdle` (no scary special-permission dialog required).
 */
object RelayScheduler {

    const val ACTION_SCHEDULE_START = "com.ghostkey.relay.action.SCHEDULE_START"
    const val ACTION_SCHEDULE_STOP = "com.ghostkey.relay.action.SCHEDULE_STOP"

    private const val REQ_CODE_START = 4101
    private const val REQ_CODE_STOP = 4102

    fun sync(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val config = RelayPreferences.getSchedule(appCtx).sanitized()

        cancelAlarm(appCtx, am, ACTION_SCHEDULE_START, REQ_CODE_START)
        cancelAlarm(appCtx, am, ACTION_SCHEDULE_STOP, REQ_CODE_STOP)

        if (!config.enabled) return

        config.computeNextStartMillis(nowMillis)?.let { triggerAt ->
            scheduleAlarm(appCtx, am, ACTION_SCHEDULE_START, REQ_CODE_START, triggerAt)
        }
        config.computeNextStopMillis(nowMillis)?.let { triggerAt ->
            scheduleAlarm(appCtx, am, ACTION_SCHEDULE_STOP, REQ_CODE_STOP, triggerAt)
        }
    }

    fun cancelAll(context: Context) {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAlarm(appCtx, am, ACTION_SCHEDULE_START, REQ_CODE_START)
        cancelAlarm(appCtx, am, ACTION_SCHEDULE_STOP, REQ_CODE_STOP)
    }

    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        action: String,
        requestCode: Int,
        triggerAtMillis: Long
    ) {
        val pending = buildPendingIntent(context, action, requestCode)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        }
    }

    private fun cancelAlarm(
        context: Context,
        alarmManager: AlarmManager,
        action: String,
        requestCode: Int
    ) {
        val pending = buildPendingIntent(context, action, requestCode)
        runCatching { alarmManager.cancel(pending) }
    }

    private fun buildPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, RelayScheduleReceiver::class.java).apply {
            this.action = action
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}

/**
 * Non-exported broadcast receiver triggered by [RelayScheduler] alarms to start or stop
 * [RelayForegroundService] on the operator's chosen schedule.
 */
class RelayScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext
        val schedule = RelayPreferences.getSchedule(appCtx).sanitized()
        if (!schedule.enabled) {
            RelayScheduler.cancelAll(appCtx)
            return
        }

        when (action) {
            RelayScheduler.ACTION_SCHEDULE_START -> {
                RelayForegroundService.startRelay(
                    context = appCtx,
                    mode = RelayPreferences.getMode(appCtx),
                    backendType = RelayPreferences.getBackendType(appCtx),
                    persistentIdentity = RelayPreferences.isPersistentIdentity(appCtx),
                    orbotOnionHost = RelayPreferences.getOrbotOnionHost(appCtx)
                )
            }

            RelayScheduler.ACTION_SCHEDULE_STOP -> {
                RelayForegroundService.stopRelay(appCtx)
            }
        }

        // Re-arm next start/stop occurrence (add 1s skew so we don't re-match the exact same minute)
        RelayScheduler.sync(appCtx, nowMillis = System.currentTimeMillis() + 1_500L)
    }
}
