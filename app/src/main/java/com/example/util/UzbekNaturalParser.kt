package com.example.util

import com.example.data.ReminderType
import java.util.Calendar
import java.util.Locale

data class ParsedReminderInput(
    val cleanTitle: String,
    val triggerTimeMillis: Long?,
    val detectedType: ReminderType?
)

/**
 * Enhanced Uzbek natural-language parser supporting:
 * - "Biokimyo, ertaga 19:00"
 * - "Fizika imtihon dushanba 09:30"
 * - "Ingliz tili indin kechqurun 20"
 * - "Takrorlash yarim soatdan keyin"
 * - "Topshiriq 2 soatdan keyin"
 * - "Matematika 28-dekabr 14:15"
 * - "Tarix keyingi hafta 10:00"
 */
object UzbekNaturalParser {

    private val timeColonRegex = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val timeDotRegex = Regex("""\b([01]?\d|2[0-3])\.([0-5]\d)\b""")
    private val timeHourRegex = Regex("""\b(?:soat\s+)?([01]?\d|2[0-3])\s*(?:da|ga)?\b""", RegexOption.IGNORE_CASE)
    private val inHoursRegex = Regex("""\b(\d{1,2})\s*soat(?:dan)?\s*keyin\b""", RegexOption.IGNORE_CASE)
    private val inMinutesRegex = Regex("""\b(\d{1,3})\s*(?:daqiqa|daq|minut)(?:dan)?\s*keyin\b""", RegexOption.IGNORE_CASE)
    private val dateMonthRegex = Regex(
        """\b(\d{1,2})[\s\-–]+(yanvar|fevral|mart|aprel|may|iyun|iyul|avgust|sentabr|sentyabr|oktabr|oktyabr|noyabr|dekabr)\b""",
        RegexOption.IGNORE_CASE
    )
    private val dateNumericRegex = Regex("""\b(\d{1,2})\.(\d{1,2})(?:\.(\d{4}))?\b""")

    private val weekdayMap = mapOf(
        "dushanba" to 1,
        "seshanba" to 2,
        "chorshanba" to 3,
        "payshanba" to 4,
        "juma" to 5,
        "shanba" to 6,
        "yakshanba" to 7
    )

    private val monthMap = mapOf(
        "yanvar" to 0, "fevral" to 1, "mart" to 2, "aprel" to 3,
        "may" to 4, "iyun" to 5, "iyul" to 6, "avgust" to 7,
        "sentabr" to 8, "sentyabr" to 8, "oktabr" to 9, "oktyabr" to 9,
        "noyabr" to 10, "dekabr" to 11
    )

    fun parse(rawInput: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminderInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedReminderInput("", null, null)
        }

        val lower = trimmed.lowercase(Locale.ROOT)
        var workingTitle = trimmed
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        var hasDate = false
        var hasTime = false

        // 0. Relative duration expressions ("yarim soatdan keyin", "2 soatdan keyin", "20 daqiqadan keyin")
        if (lower.contains("yarim soatdan keyin")) {
            cal.add(Calendar.MINUTE, 30)
            hasDate = true
            hasTime = true
            workingTitle = workingTitle.replace(Regex("""\byarim\s+soatdan\s+keyin\b""", RegexOption.IGNORE_CASE), "")
        } else {
            inHoursRegex.find(workingTitle)?.let { match ->
                val hours = match.groupValues[1].toIntOrNull()
                if (hours != null && hours in 1..72) {
                    cal.add(Calendar.HOUR_OF_DAY, hours)
                    hasDate = true
                    hasTime = true
                    workingTitle = workingTitle.replace(match.value, "")
                }
            }
            inMinutesRegex.find(workingTitle)?.let { match ->
                val mins = match.groupValues[1].toIntOrNull()
                if (mins != null && mins in 1..360) {
                    cal.add(Calendar.MINUTE, mins)
                    hasDate = true
                    hasTime = true
                    workingTitle = workingTitle.replace(match.value, "")
                }
            }
        }

        // 1. Relative date keywords
        if (!hasDate) {
            when {
                lower.contains("keyingi hafta") -> {
                    cal.add(Calendar.DAY_OF_YEAR, 7)
                    hasDate = true
                    workingTitle = workingTitle.replace(Regex("""\bkeyingi\s+hafta\b""", RegexOption.IGNORE_CASE), "")
                }
                lower.contains("indinga") || lower.contains("indin") -> {
                    cal.add(Calendar.DAY_OF_YEAR, 2)
                    hasDate = true
                    workingTitle = workingTitle.replace(Regex("""\bindinga?\b""", RegexOption.IGNORE_CASE), "")
                }
                lower.contains("ertaga") -> {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    hasDate = true
                    workingTitle = workingTitle.replace(Regex("""\bertaga\b""", RegexOption.IGNORE_CASE), "")
                }
                lower.contains("bugun") -> {
                    hasDate = true
                    workingTitle = workingTitle.replace(Regex("""\bbugun\b""", RegexOption.IGNORE_CASE), "")
                }
            }
        }

        // 2. Weekday names
        if (!hasDate) {
            for ((name, isoDay) in weekdayMap) {
                val regex = Regex("""\b$name(?:da|ga)?\b""", RegexOption.IGNORE_CASE)
                if (regex.containsMatchIn(workingTitle)) {
                    val todayIso = UzbekDateUtils.isoDayOfWeek(cal)
                    var diff = isoDay - todayIso
                    if (diff <= 0) diff += 7
                    cal.add(Calendar.DAY_OF_YEAR, diff)
                    hasDate = true
                    workingTitle = workingTitle.replace(regex, "")
                    break
                }
            }
        }

        // 3. Explicit month name date (e.g., "28-dekabr")
        dateMonthRegex.find(workingTitle)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = monthMap[match.groupValues[2].lowercase(Locale.ROOT)]
            if (day != null && month != null && day in 1..31) {
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, day)
                if (cal.timeInMillis < nowMillis - 86_400_000L) {
                    cal.add(Calendar.YEAR, 1)
                }
                hasDate = true
                workingTitle = workingTitle.replace(match.value, "")
            }
        }

        // 4. Explicit numeric date (e.g., "28.12")
        if (!hasDate) {
            dateNumericRegex.find(workingTitle)?.let { match ->
                val day = match.groupValues[1].toIntOrNull()
                val month = match.groupValues[2].toIntOrNull()
                val year = match.groupValues.getOrNull(3)?.toIntOrNull()
                if (day != null && month != null && day in 1..31 && month in 1..12) {
                    if (year != null && year >= 2024) cal.set(Calendar.YEAR, year)
                    cal.set(Calendar.MONTH, month - 1)
                    cal.set(Calendar.DAY_OF_MONTH, day)
                    if (year == null && cal.timeInMillis < nowMillis - 86_400_000L) {
                        cal.add(Calendar.YEAR, 1)
                    }
                    hasDate = true
                    workingTitle = workingTitle.replace(match.value, "")
                }
            }
        }

        // 5. Explicit time (if not already resolved by relative duration)
        if (!hasTime) {
            val colonMatch = timeColonRegex.find(workingTitle)
            if (colonMatch != null) {
                val h = colonMatch.groupValues[1].toInt()
                val m = colonMatch.groupValues[2].toInt()
                cal.set(Calendar.HOUR_OF_DAY, h)
                cal.set(Calendar.MINUTE, m)
                hasTime = true
                workingTitle = workingTitle.replace(colonMatch.value, "")
            } else {
                val dotMatch = timeDotRegex.find(workingTitle)
                if (dotMatch != null && !hasDate) {
                    val h = dotMatch.groupValues[1].toInt()
                    val m = dotMatch.groupValues[2].toInt()
                    cal.set(Calendar.HOUR_OF_DAY, h)
                    cal.set(Calendar.MINUTE, m)
                    hasTime = true
                    workingTitle = workingTitle.replace(dotMatch.value, "")
                } else if (
                    hasDate || lower.contains("soat") || lower.contains("ertalab") ||
                    lower.contains("tushda") || lower.contains("kechqurun") || lower.contains("kechasi")
                ) {
                    timeHourRegex.find(workingTitle)?.let { match ->
                        val h = match.groupValues[1].toIntOrNull()
                        if (h != null && h in 0..23) {
                            var hour = h
                            if ((lower.contains("kechqurun") || lower.contains("kechasi")) && hour in 1..11) {
                                hour += 12
                            }
                            cal.set(Calendar.HOUR_OF_DAY, hour)
                            cal.set(Calendar.MINUTE, 0)
                            hasTime = true
                            workingTitle = workingTitle.replace(match.value, "")
                        }
                    }
                }
            }
        }

        // Clean leftover time modifiers & punctuation
        workingTitle = workingTitle
            .replace(Regex("""\b(ertalab|kunduzi|tushda|kechqurun|kechasi|soat)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[,;\s]+$"""), "")
            .replace(Regex("""^[,;\s]+"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        if (hasTime && !hasDate && cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (hasDate && !hasTime) {
            cal.set(Calendar.HOUR_OF_DAY, if (lower.contains("kechqurun")) 19 else 9)
            cal.set(Calendar.MINUTE, 0)
        }

        val detectedType = when {
            lower.contains("imtihon") || lower.contains("exam") || lower.contains("oraliq") || lower.contains("yakuniy") -> ReminderType.EXAM
            lower.contains("topshiriq") || lower.contains("vazifa") || lower.contains("uyga") || lower.contains("referat") -> ReminderType.ASSIGNMENT
            lower.contains("takror") || lower.contains("qaytar") || lower.contains("konspekt") -> ReminderType.REVIEW
            lower.contains("dars") || lower.contains("leksiya") || lower.contains("amaliyot") || lower.contains("seminar") -> ReminderType.LESSON
            else -> null
        }

        val finalTime = if (hasDate || hasTime) cal.timeInMillis else null
        return ParsedReminderInput(
            cleanTitle = workingTitle.ifBlank { trimmed },
            triggerTimeMillis = finalTime,
            detectedType = detectedType
        )
    }
}
