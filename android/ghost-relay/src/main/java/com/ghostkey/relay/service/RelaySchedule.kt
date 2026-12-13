package com.ghostkey.relay.service

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Operator UI complexity mode for Ghost Relay.
 */
enum class RelayUiMode {
    SIMPLE,
    PRO
}

/**
 * Pure-Kotlin daily/weekly schedule configuration for automatically starting and stopping
 * the RAM-only Ghost Relay service.
 *
 * Days bitmask convention (matches [Calendar.DAY_OF_WEEK] - 1):
 * - bit 0 (1): Sunday
 * - bit 1 (2): Monday
 * - bit 2 (4): Tuesday
 * - bit 3 (8): Wednesday
 * - bit 4 (16): Thursday
 * - bit 5 (32): Friday
 * - bit 6 (64): Saturday
 */
data class RelayScheduleConfig(
    val enabled: Boolean = false,
    val startHour: Int = 22,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 0,
    val daysMask: Int = ALL_DAYS_MASK
) {
    val startTotalMinutes: Int get() = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
    val endTotalMinutes: Int get() = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)

    /** True when stop time falls on the following calendar day (e.g. 22:00 -> 07:00). */
    val crossesMidnight: Boolean get() = endTotalMinutes <= startTotalMinutes

    fun sanitized(): RelayScheduleConfig = copy(
        startHour = startHour.coerceIn(0, 23),
        startMinute = startMinute.coerceIn(0, 59),
        endHour = endHour.coerceIn(0, 23),
        endMinute = endMinute.coerceIn(0, 59),
        daysMask = (daysMask and ALL_DAYS_MASK).let { if (it == 0) ALL_DAYS_MASK else it }
    )

    fun isDayEnabled(dayIndexZeroSun: Int): Boolean {
        if (dayIndexZeroSun !in 0..6) return false
        return (daysMask and (1 shl dayIndexZeroSun)) != 0
    }

    fun toggleDay(dayIndexZeroSun: Int): RelayScheduleConfig {
        if (dayIndexZeroSun !in 0..6) return this
        val nextMask = daysMask xor (1 shl dayIndexZeroSun)
        // Always keep at least one day active
        return if (nextMask and ALL_DAYS_MASK == 0) this else copy(daysMask = nextMask and ALL_DAYS_MASK)
    }

    fun formatStartTime(): String = formatHm(startHour, startMinute)
    fun formatEndTime(): String = formatHm(endHour, endMinute)
    fun formatWindow(): String = "${formatStartTime()} – ${formatEndTime()}"

    /**
     * Returns true if [nowMillis] falls inside an active scheduled window.
     */
    fun isWithinActiveWindow(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val cfg = sanitized()
        if (!cfg.enabled) return false
        if (cfg.startTotalMinutes == cfg.endTotalMinutes) return false

        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val todayBit = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0..6 (Sun..Sat)
        val yesterdayBit = (todayBit + 6) % 7
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return if (!cfg.crossesMidnight) {
            cfg.isDayEnabled(todayBit) &&
                nowMinutes >= cfg.startTotalMinutes &&
                nowMinutes < cfg.endTotalMinutes
        } else {
            val inLateSegmentToday = cfg.isDayEnabled(todayBit) && nowMinutes >= cfg.startTotalMinutes
            val inEarlySegmentFromYesterday = cfg.isDayEnabled(yesterdayBit) && nowMinutes < cfg.endTotalMinutes
            inLateSegmentToday || inEarlySegmentFromYesterday
        }
    }

    /**
     * Computes the next future epoch timestamp (strictly greater than [nowMillis]) when the
     * relay should be started, or null if disabled / degenerate.
     */
    fun computeNextStartMillis(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val cfg = sanitized()
        if (!cfg.enabled || cfg.startTotalMinutes == cfg.endTotalMinutes) return null

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, cfg.startHour)
            set(Calendar.MINUTE, cfg.startMinute)
        }

        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dayBit = candidate.get(Calendar.DAY_OF_WEEK) - 1
            if (cfg.isDayEnabled(dayBit) && candidate.timeInMillis > nowMillis) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    /**
     * Computes the next future epoch timestamp (strictly greater than [nowMillis]) when the
     * relay should be stopped, or null if disabled / degenerate.
     *
     * For overnight schedules (e.g. 22:00 -> 07:00), a stop at 07:00 belongs to the window
     * that started on the previous calendar day.
     */
    fun computeNextStopMillis(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val cfg = sanitized()
        if (!cfg.enabled || cfg.startTotalMinutes == cfg.endTotalMinutes) return null

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, cfg.endHour)
            set(Calendar.MINUTE, cfg.endMinute)
        }

        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val stopDayBit = candidate.get(Calendar.DAY_OF_WEEK) - 1
            val owningStartDayBit = if (cfg.crossesMidnight) (stopDayBit + 6) % 7 else stopDayBit
            if (cfg.isDayEnabled(owningStartDayBit) && candidate.timeInMillis > nowMillis) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    companion object {
        const val ALL_DAYS_MASK: Int = 0b1111111 // 127 (Sun..Sat)

        fun formatHm(hour: Int, minute: Int): String =
            String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }
}
