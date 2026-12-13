package com.ghostkey.relay.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RelayScheduleTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun sameDayWindow_detectsInsideAndOutsideAccurately() {
        // 2026-06-08 is Monday (dayBit = 1)
        val mondayOnly = 1 shl 1
        val cfg = RelayScheduleConfig(
            enabled = true,
            startHour = 9,
            startMinute = 0,
            endHour = 17,
            endMinute = 30,
            daysMask = mondayOnly
        )

        assertFalse(cfg.crossesMidnight)
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 8, 59), utc))
        assertTrue(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 9, 0), utc))
        assertTrue(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 17, 29), utc))
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 17, 30), utc))
        // Tuesday (dayBit = 2) is excluded
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 9, 12, 0), utc))
    }

    @Test
    fun overnightWindow_handlesMidnightRolloverAndPreviousDayBit() {
        // 2026-06-08 is Monday (bit 1); 2026-06-09 is Tuesday (bit 2)
        val mondayOnly = 1 shl 1
        val cfg = RelayScheduleConfig(
            enabled = true,
            startHour = 22,
            startMinute = 0,
            endHour = 7,
            endMinute = 0,
            daysMask = mondayOnly
        )

        assertTrue(cfg.crossesMidnight)
        // Monday 21:59 -> outside
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 21, 59), utc))
        // Monday 22:00 -> inside
        assertTrue(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 8, 22, 0), utc))
        // Tuesday 03:30 -> inside (belongs to Monday's overnight window)
        assertTrue(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 9, 3, 30), utc))
        // Tuesday 07:00 -> outside (end boundary exclusive)
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 9, 7, 0), utc))
        // Tuesday 22:30 -> outside (Tuesday not in mask)
        assertFalse(cfg.isWithinActiveWindow(utcMillis(2026, Calendar.JUNE, 9, 22, 30), utc))
    }

    @Test
    fun computeNextStartAndStop_selectsCorrectUpcomingTimestamps() {
        val cfg = RelayScheduleConfig(
            enabled = true,
            startHour = 22,
            startMinute = 0,
            endHour = 7,
            endMinute = 0,
            daysMask = RelayScheduleConfig.ALL_DAYS_MASK
        )
        // Monday 2026-06-08 23:00 UTC (currently inside overnight window)
        val now = utcMillis(2026, Calendar.JUNE, 8, 23, 0)
        val nextStart = cfg.computeNextStartMillis(now, utc)
        val nextStop = cfg.computeNextStopMillis(now, utc)

        assertNotNull(nextStart)
        assertNotNull(nextStop)
        // Next stop is Tuesday 07:00
        assertEquals(utcMillis(2026, Calendar.JUNE, 9, 7, 0), nextStop)
        // Next start is Tuesday 22:00
        assertEquals(utcMillis(2026, Calendar.JUNE, 9, 22, 0), nextStart)
    }

    @Test
    fun disabledOrSameStartEnd_returnsNullAndFalse() {
        val disabled = RelayScheduleConfig(enabled = false, startHour = 22, endHour = 7)
        val now = utcMillis(2026, Calendar.JUNE, 8, 23, 0)
        assertFalse(disabled.isWithinActiveWindow(now, utc))
        assertNull(disabled.computeNextStartMillis(now, utc))
        assertNull(disabled.computeNextStopMillis(now, utc))

        val degenerate = RelayScheduleConfig(enabled = true, startHour = 10, startMinute = 15, endHour = 10, endMinute = 15)
        assertFalse(degenerate.isWithinActiveWindow(now, utc))
        assertNull(degenerate.computeNextStartMillis(now, utc))
        assertNull(degenerate.computeNextStopMillis(now, utc))
    }

    @Test
    fun toggleDayAndSanitize_preserveAtLeastOneDayAndClampRanges() {
        val singleDay = RelayScheduleConfig(daysMask = 1 shl 3) // Wednesday only
        // Toggling off the only remaining day must be a no-op
        assertEquals(singleDay.daysMask, singleDay.toggleDay(3).daysMask)
        // Adding Sunday works
        assertTrue(singleDay.toggleDay(0).isDayEnabled(0))

        val dirty = RelayScheduleConfig(
            enabled = true,
            startHour = 99,
            startMinute = -5,
            endHour = -1,
            endMinute = 75,
            daysMask = 0
        ).sanitized()
        assertEquals(23, dirty.startHour)
        assertEquals(0, dirty.startMinute)
        assertEquals(0, dirty.endHour)
        assertEquals(59, dirty.endMinute)
        assertEquals(RelayScheduleConfig.ALL_DAYS_MASK, dirty.daysMask)
        assertEquals("23:00 – 00:59", dirty.formatWindow())
    }
}
