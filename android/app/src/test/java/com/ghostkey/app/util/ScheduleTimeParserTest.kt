package com.ghostkey.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class ScheduleTimeParserTest {
    private fun fixedNowMs(year: Int = 2026, month: Int = Calendar.DECEMBER, day: Int = 15, hour: Int = 14, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun detectsEnglishPmTime() {
        val result = ScheduleTimeParser.detect("Let's talk at 5pm", fixedNowMs())
        assertNotNull(result)
        assertEquals(0, result!!.dayOffset)
        assertEquals(17, result.hour)
        assertEquals(0, result.minute)
    }

    @Test
    fun detects24HourClockTime() {
        val result = ScheduleTimeParser.detect("Remind me at 21:30", fixedNowMs())
        assertNotNull(result)
        assertEquals(0, result!!.dayOffset)
        assertEquals(21, result.hour)
        assertEquals(30, result.minute)
    }

    @Test
    fun detectsTomorrowMorningTime() {
        val result = ScheduleTimeParser.detect("Send tomorrow 9am", fixedNowMs())
        assertNotNull(result)
        assertEquals(1, result!!.dayOffset)
        assertEquals(9, result.hour)
        assertEquals(0, result.minute)
    }

    @Test
    fun detectsEnglishRelativeMinutes() {
        val result = ScheduleTimeParser.detect("Check in 30 min", fixedNowMs())
        assertNotNull(result)
        assertEquals(0, result!!.dayOffset)
        assertEquals(14, result.hour)
        assertEquals(30, result.minute)
    }

    @Test
    fun detectsArabicEveningClock() {
        val result = ScheduleTimeParser.detect("نتقابل الساعة 8 مساءً", fixedNowMs())
        assertNotNull(result)
        assertEquals(0, result!!.dayOffset)
        assertEquals(20, result.hour)
        assertEquals(0, result.minute)
    }

    @Test
    fun detectsArabicTomorrowHalfPast() {
        val result = ScheduleTimeParser.detect("بكرة الساعة 10 ونص", fixedNowMs())
        assertNotNull(result)
        assertEquals(1, result!!.dayOffset)
        assertEquals(10, result.hour)
        assertEquals(30, result.minute)
    }

    @Test
    fun detectsArabicRelativeTwoHours() {
        val result = ScheduleTimeParser.detect("فكرني بعد ساعتين", fixedNowMs())
        assertNotNull(result)
        assertEquals(0, result!!.dayOffset)
        assertEquals(16, result.hour)
        assertEquals(0, result.minute)
    }

    @Test
    fun returnsNullForPlainGreeting() {
        assertNull(ScheduleTimeParser.detect("مرحبا كيف حالك", fixedNowMs()))
        assertNull(ScheduleTimeParser.detect("Hello there!", fixedNowMs()))
    }
}
