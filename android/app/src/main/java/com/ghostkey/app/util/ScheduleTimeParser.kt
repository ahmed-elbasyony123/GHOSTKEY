package com.ghostkey.app.util

import java.util.Calendar
import java.util.Locale

data class DetectedScheduleSuggestion(
    val targetMs: Long,
    val matchedText: String,
    val dayOffset: Int,
    val hour: Int,
    val minute: Int
)

/**
 * Lightweight bilingual (EN / AR) parser that detects natural-language scheduling phrases
 * and clock timestamps inside composed chat messages.
 */
object ScheduleTimeParser {
    private val enRelativeRegex = Regex(
        """\bin\s+(\d{1,2})\s*(minutes?|mins?|m|hours?|hrs?|h)\b""",
        RegexOption.IGNORE_CASE
    )
    private val arRelativeRegex = Regex(
        """(?:بعد|خلال)\s+(?:(نصف|نص)\s*ساعة|(ربع)\s*ساعة|(ساعتين)|(ساعة)|(\d{1,2})\s*(دقيقة|دقايق|دقائق|د|ساعة|ساعات|س))"""
    )
    private val tomorrowCueRegex = Regex(
        """\b(?:tomorrow|tmrw)\b|(?:بكرة|بكره|غدا|غداً)""",
        RegexOption.IGNORE_CASE
    )
    private val colonTimeRegex = Regex(
        """\b([01]?\d|2[0-3]):([0-5]\d)\s*(am|pm|ص|م|صباحا|صباحاً|مساء|مساءً)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val en12hRegex = Regex(
        """\b(?:at\s+)?(1[0-2]|0?[1-9])(?::([0-5]\d))?\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE
    )
    private val arClockRegex = Regex(
        """(?:الساعة|الساعه|ساعة)\s+([01]?\d|2[0-3])(?::([0-5]\d)|\s+و(نصف|نص|ربع))?\s*(ص|م|صباحا|صباحاً|مساء|مساءً|بالليل|الظهر|العصر)?"""
    )

    fun detect(text: String, nowMs: Long = System.currentTimeMillis()): DetectedScheduleSuggestion? {
        if (text.isBlank()) return null
        val normalized = normalizeDigits(text)

        detectRelative(normalized, nowMs)?.let { return it }
        return detectExplicitClock(normalized, nowMs)
    }

    fun formatSuggestionLabel(
        suggestion: DetectedScheduleSuggestion,
        isRtl: Boolean,
        todayLabel: String,
        tomorrowLabel: String
    ): String {
        val dayStr = when (suggestion.dayOffset) {
            0 -> todayLabel
            1 -> tomorrowLabel
            else -> if (isRtl) "بعد ${suggestion.dayOffset} أيام" else "+${suggestion.dayOffset}d"
        }
        val timeStr = String.format(Locale.US, "%02d:%02d", suggestion.hour, suggestion.minute)
        return "$dayStr · $timeStr"
    }

    private fun detectRelative(text: String, nowMs: Long): DetectedScheduleSuggestion? {
        enRelativeRegex.find(text)?.let { match ->
            val amount = match.groupValues[1].toIntOrNull() ?: return@let
            val unit = match.groupValues[2].lowercase(Locale.US)
            val addMinutes = if (unit.startsWith("h")) amount * 60 else amount
            if (addMinutes in 1..4320) {
                return buildFromCalOffset(
                    nowMs = nowMs,
                    addMinutes = addMinutes,
                    matchedText = match.value
                )
            }
        }

        arRelativeRegex.find(text)?.let { match ->
            val halfHour = match.groupValues[1].isNotEmpty()
            val quarterHour = match.groupValues[2].isNotEmpty()
            val twoHours = match.groupValues[3].isNotEmpty()
            val oneHour = match.groupValues[4].isNotEmpty()
            val num = match.groupValues[5].toIntOrNull()
            val unit = match.groupValues[6]

            val addMinutes = when {
                halfHour -> 30
                quarterHour -> 15
                twoHours -> 120
                oneHour -> 60
                num != null -> {
                    val isHour = unit == "س" || unit.startsWith("ساع")
                    if (isHour) num * 60 else num
                }
                else -> 0
            }
            if (addMinutes in 1..4320) {
                return buildFromCalOffset(
                    nowMs = nowMs,
                    addMinutes = addMinutes,
                    matchedText = match.value
                )
            }
        }
        return null
    }

    private fun buildFromCalOffset(
        nowMs: Long,
        addMinutes: Int,
        matchedText: String
    ): DetectedScheduleSuggestion? {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, addMinutes)
        }
        val targetMs = cal.timeInMillis
        val dayOffset = computeDayOffset(nowMs, cal)
        if (dayOffset !in 0..3 || targetMs <= nowMs + 55_000L) return null
        return DetectedScheduleSuggestion(
            targetMs = targetMs,
            matchedText = matchedText,
            dayOffset = dayOffset,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE)
        )
    }

    private fun detectExplicitClock(text: String, nowMs: Long): DetectedScheduleSuggestion? {
        val explicitTomorrow = tomorrowCueRegex.containsMatchIn(text)

        // Prefer colon time when it is NOT already consumed by arClock (or handle both cleanly)
        colonTimeRegex.find(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull()
            val minute = match.groupValues[2].toIntOrNull()
            val meridiem = match.groupValues[3]
            if (rawHour != null && minute != null) {
                val hasMeridiem = meridiem.isNotBlank()
                return resolveClockCandidate(
                    nowMs = nowMs,
                    rawHour = rawHour,
                    minute = minute,
                    meridiem = meridiem,
                    allowAmbiguousHalfDay = !hasMeridiem && rawHour in 1..11,
                    explicitTomorrow = explicitTomorrow,
                    matchedText = match.value
                )
            }
        }

        en12hRegex.find(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val meridiem = match.groupValues[3]
            return resolveClockCandidate(
                nowMs = nowMs,
                rawHour = rawHour,
                minute = minute,
                meridiem = meridiem,
                allowAmbiguousHalfDay = false,
                explicitTomorrow = explicitTomorrow,
                matchedText = match.value
            )
        }

        arClockRegex.find(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull() ?: return@let
            val colonMin = match.groupValues[2].toIntOrNull()
            val fraction = match.groupValues[3]
            val minute = when {
                colonMin != null -> colonMin
                fraction == "ربع" -> 15
                fraction.isNotEmpty() -> 30
                else -> 0
            }
            val meridiem = match.groupValues[4]
            return resolveClockCandidate(
                nowMs = nowMs,
                rawHour = rawHour,
                minute = minute,
                meridiem = meridiem,
                allowAmbiguousHalfDay = meridiem.isBlank() && rawHour in 1..11,
                explicitTomorrow = explicitTomorrow,
                matchedText = match.value
            )
        }

        return null
    }

    private fun resolveClockCandidate(
        nowMs: Long,
        rawHour: Int,
        minute: Int,
        meridiem: String,
        allowAmbiguousHalfDay: Boolean,
        explicitTomorrow: Boolean,
        matchedText: String
    ): DetectedScheduleSuggestion? {
        val mLower = meridiem.lowercase(Locale.US)
        val isPm = mLower == "pm" || mLower == "م" || mLower.startsWith("مساء") || mLower == "بالليل" || mLower == "العصر"
        val isAm = mLower == "am" || mLower == "ص" || mLower.startsWith("صباح")

        val resolvedHour = when {
            isPm && rawHour in 1..11 -> rawHour + 12
            isAm && rawHour == 12 -> 0
            isPm && rawHour > 12 -> rawHour
            isAm && rawHour <= 11 -> rawHour
            else -> rawHour
        }
        if (resolvedHour !in 0..23 || minute !in 0..59) return null

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (explicitTomorrow) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
            set(Calendar.HOUR_OF_DAY, resolvedHour)
            set(Calendar.MINUTE, minute)
        }

        if (!explicitTomorrow && cal.timeInMillis <= nowMs + 55_000L) {
            if (allowAmbiguousHalfDay && resolvedHour in 1..11) {
                val pmCandidate = (cal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, resolvedHour + 12)
                }
                if (pmCandidate.timeInMillis > nowMs + 55_000L) {
                    cal.set(Calendar.HOUR_OF_DAY, resolvedHour + 12)
                } else {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
            } else {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val targetMs = cal.timeInMillis
        val dayOffset = computeDayOffset(nowMs, cal)
        if (dayOffset !in 0..3 || targetMs <= nowMs + 55_000L) return null

        return DetectedScheduleSuggestion(
            targetMs = targetMs,
            matchedText = matchedText,
            dayOffset = dayOffset,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE)
        )
    }

    private fun computeDayOffset(nowMs: Long, targetCal: Calendar): Int {
        val todayStart = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val targetStart = (targetCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return ((targetStart - todayStart) / 86_400_000L).toInt()
    }

    private fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
