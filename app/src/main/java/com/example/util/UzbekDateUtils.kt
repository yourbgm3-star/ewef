package com.example.util

import java.util.Calendar
import java.util.Locale

object UzbekDateUtils {

    val weekDaysShort = listOf("Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya")

    val weekDaysFull = listOf(
        "Dushanba", "Seshanba", "Chorshanba", "Payshanba",
        "Juma", "Shanba", "Yakshanba"
    )

    val monthsFull = listOf(
        "Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun",
        "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr"
    )

    val monthsGenitive = listOf(
        "yanvar", "fevral", "mart", "aprel", "may", "iyun",
        "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr"
    )

    val monthsShort = listOf(
        "yan", "fev", "mar", "apr", "may", "iyn",
        "iyl", "avg", "sen", "okt", "noy", "dek"
    )

    /** Returns 1 = Monday .. 7 = Sunday */
    fun isoDayOfWeek(calendar: Calendar): Int {
        return when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun formatTime(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return "%02d:%02d".format(
            Locale.US,
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
    }

    fun formatDateTimeCompact(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = monthsShort[cal.get(Calendar.MONTH)]
        val time = formatTime(millis)
        return "$day-$month, $time"
    }

    fun formatShortDateLabel(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return when {
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Bugun"
            target.get(Calendar.YEAR) == tomorrow.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == tomorrow.get(Calendar.DAY_OF_YEAR) -> "Ertaga"
            else -> "${target.get(Calendar.DAY_OF_MONTH)}-${monthsShort[target.get(Calendar.MONTH)]}"
        }
    }

    fun formatTime12Hour(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val h24 = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val period = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "%d:%02d %s".format(Locale.US, h12, min, period)
    }

    fun formatDateTimeSummary(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val dateLabel = formatShortDateLabel(millis, nowMillis)
        val time24 = formatTime(millis)
        return "$dateLabel, $time24"
    }

    fun formatHomeSubtitle(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayName = weekDaysFull[isoDayOfWeek(cal) - 1]
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = monthsGenitive[cal.get(Calendar.MONTH)]
        return "$dayName, $day–$month"
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        return "${monthsFull[monthZeroBased]} $year"
    }

    fun formatSelectedDayHeader(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val month = monthsGenitive[monthZeroBased]
        return when {
            today.get(Calendar.YEAR) == year &&
                today.get(Calendar.MONTH) == monthZeroBased &&
                today.get(Calendar.DAY_OF_MONTH) == dayOfMonth ->
                "Bugun · $dayOfMonth–$month"
            tomorrow.get(Calendar.YEAR) == year &&
                tomorrow.get(Calendar.MONTH) == monthZeroBased &&
                tomorrow.get(Calendar.DAY_OF_MONTH) == dayOfMonth ->
                "Ertaga · $dayOfMonth–$month"
            else -> {
                val cal = Calendar.getInstance().apply {
                    set(year, monthZeroBased, dayOfMonth, 12, 0, 0)
                }
                val dayName = weekDaysFull[isoDayOfWeek(cal) - 1]
                "$dayName · $dayOfMonth–$month"
            }
        }
    }

    fun formatTestTimestamp(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val time = formatTime(millis)
        return if (cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        ) {
            "Bugun, $time"
        } else {
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val month = monthsShort[cal.get(Calendar.MONTH)]
            "$day-$month, $time"
        }
    }

    fun isSameDay(millisA: Long, millisB: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = millisA }
        val b = Calendar.getInstance().apply { timeInMillis = millisB }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun isSameDay(millis: Long, year: Int, monthZeroBased: Int, dayOfMonth: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) == year &&
            cal.get(Calendar.MONTH) == monthZeroBased &&
            cal.get(Calendar.DAY_OF_MONTH) == dayOfMonth
    }

    /**
     * Suggests the next clean half-hour slot at least 15 minutes from now
     * (e.g., at 15:36 suggests 16:00, matching the screenshot!).
     */
    fun suggestNextSlotMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MINUTE, 15)
        }
        val min = cal.get(Calendar.MINUTE)
        val roundedMin = when {
            min == 0 -> 0
            min <= 30 -> 30
            else -> {
                cal.add(Calendar.HOUR_OF_DAY, 1)
                0
            }
        }
        cal.set(Calendar.MINUTE, roundedMin)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfDayMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, dayOfMonth, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun daysInMonth(year: Int, monthZeroBased: Int): Int {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    /** 0 = Monday offset .. 6 = Sunday offset */
    fun firstDayOffsetMondayBased(year: Int, monthZeroBased: Int): Int {
        val cal = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1, 12, 0, 0)
        }
        return isoDayOfWeek(cal) - 1
    }
}
