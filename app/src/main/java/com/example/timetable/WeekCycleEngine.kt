package com.example.timetable

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure Kotlin/JDK calendar-driven SURAT / MAXRAJ alternating week engine.
 * Automatically resolves which fraction week applies to ANY calendar date (API 24+, offline)
 * based on the upload week's anchor Monday and the detected initial week type.
 *
 * Example:
 * - User uploads a DOCX saying "Maxraj hafta" on Friday, Dec 25, 2026.
 * - Anchor Monday = Monday, Dec 21, 2026 (epoch day).
 * - Dec 25 (Fri), Dec 26 (Sat), Dec 27 (Sun): same ISO week (diff = 0) -> MAXRAJ.
 * - Dec 28 (Mon): next ISO week (diff = 1) -> automatically flips to SURAT!
 * - Jan 4, 2027 (Mon): next ISO week (diff = 2) -> automatically flips back to MAXRAJ!
 */
object WeekCycleEngine {

    /**
     * Converts a Gregorian date (year, 0-based month, dayOfMonth) into a stable integer epoch day
     * using Howard Hinnant's civil-from-days / days-from-civil algorithm (exact, DST-free, API 1+).
     */
    fun toEpochDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val m = monthZeroBased + 1L
        val y = year.toLong() - if (m <= 2L) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val mp = m + if (m > 2L) -3L else 9L
        val doy = (153L * mp + 2L) / 5L + dayOfMonth.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    /**
     * Returns ISO weekday (1 = Monday .. 7 = Sunday) from epoch day.
     * Unix epoch 1970-01-01 (day 0) was Thursday (4).
     */
    fun isoDayOfWeek(epochDay: Long): Int {
        val mod = Math.floorMod(epochDay + 3L, 7L)
        return mod.toInt() + 1
    }

    fun isoDayOfWeek(year: Int, monthZeroBased: Int, dayOfMonth: Int): Int =
        isoDayOfWeek(toEpochDay(year, monthZeroBased, dayOfMonth))

    /**
     * Returns the epoch day of the Monday starting the ISO week containing the given date.
     */
    fun mondayEpochDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val day = toEpochDay(year, monthZeroBased, dayOfMonth)
        return day - (isoDayOfWeek(day) - 1)
    }

    fun mondayEpochDayFromMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return mondayEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochDayFromMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return toEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Automatically resolves whether the target date falls in SURAT or MAXRAJ week.
     * Falls back cleanly to SURAT if anchorWeekType is not SURAT/MAXRAJ.
     */
    fun resolveWeekType(
        anchorMondayEpochDay: Long,
        initialWeekType: WeekType,
        targetYear: Int,
        targetMonthZeroBased: Int,
        targetDayOfMonth: Int
    ): WeekType {
        val base = if (initialWeekType == WeekType.MAXRAJ) WeekType.MAXRAJ else WeekType.SURAT
        if (anchorMondayEpochDay == 0L) return base

        val targetMonday = mondayEpochDay(targetYear, targetMonthZeroBased, targetDayOfMonth)
        val weeksDiff = Math.floorDiv(targetMonday - anchorMondayEpochDay, 7L)
        val isEvenOffset = Math.floorMod(weeksDiff, 2L) == 0L

        return if (isEvenOffset) base else base.opposite()
    }

    fun resolveWeekTypeForMillis(
        anchorMondayEpochDay: Long,
        initialWeekType: WeekType,
        targetMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WeekType {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = targetMillis }
        return resolveWeekType(
            anchorMondayEpochDay = anchorMondayEpochDay,
            initialWeekType = initialWeekType,
            targetYear = cal.get(Calendar.YEAR),
            targetMonthZeroBased = cal.get(Calendar.MONTH),
            targetDayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun WeekType.opposite(): WeekType = when (this) {
        WeekType.SURAT -> WeekType.MAXRAJ
        WeekType.MAXRAJ -> WeekType.SURAT
        else -> WeekType.SURAT
    }

    /**
     * Checks whether a given lesson weekType is active during the resolved calendar week.
     */
    fun lessonAppliesToWeek(lessonWeekType: WeekType, activeWeek: WeekType): Boolean {
        return when (lessonWeekType) {
            WeekType.BOTH -> true
            WeekType.SURAT -> activeWeek == WeekType.SURAT
            WeekType.MAXRAJ -> activeWeek == WeekType.MAXRAJ
            WeekType.UNCERTAIN -> true
        }
    }

    /**
     * Scans document headers, footers, and introductory paragraphs (and optional table banners)
     * to detect whether the uploaded DOCX explicitly states "Maxraj hafta" or "Surat hafta".
     * Ignores strings containing BOTH labels (e.g. a legend like "Surat / Maxraj hafta").
     */
    fun detectDocumentInitialWeekType(
        headersText: List<String>,
        footersText: List<String>,
        bodyTopText: List<String>,
        extraBannerLines: List<String> = emptyList()
    ): WeekType? {
        val maxrajRegex = Regex(
            "(?<![\\p{L}\\p{N}])(maxraj|mahraj|махраж|знаменатель|juft\\s*hafta|pastki\\s*hafta|denominator)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        val suratRegex = Regex(
            "(?<![\\p{L}\\p{N}])(surat|сурат|числитель|toq\\s*hafta|yuqori\\s*hafta|numerator)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )

        val candidates = headersText + bodyTopText + extraBannerLines + footersText
        for (raw in candidates) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val hasMaxraj = maxrajRegex.containsMatchIn(clean)
            val hasSurat = suratRegex.containsMatchIn(clean)
            if (hasMaxraj && !hasSurat) return WeekType.MAXRAJ
            if (hasSurat && !hasMaxraj) return WeekType.SURAT
        }
        return null
    }
}
