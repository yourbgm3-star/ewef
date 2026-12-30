package com.example.timetable

/**
 * Extracts and normalizes group codes, weekdays (Uzbek Latin/Cyrillic, Russian, English),
 * lesson periods (Roman/Arabic), time ranges, subject names, classrooms, teachers,
 * lesson types, and special university events without translating or altering original text.
 */
object GroupAndFieldExtractor {

    private val NON_ALNUM_REGEX = Regex("[\\s\\-_–—./]+")

    // Exact weekday patterns (Latin Uzbek, Cyrillic Uzbek, Russian, English)
    private val WEEKDAY_PATTERNS: List<Pair<Int, List<String>>> = listOf(
        1 to listOf("dushanba", "душанба", "понедельник", "monday", "dush", "душан", "пн"),
        2 to listOf("seshanba", "сешанба", "вторник", "tuesday", "sesh", "сешан", "вт"),
        3 to listOf("chorshanba", "чоршанба", "среда", "wednesday", "chor", "чорш", "ср"),
        4 to listOf("payshanba", "пайшанба", "четверг", "thursday", "paysh", "pay", "пайш", "чт"),
        5 to listOf("juma", "жума", "пятница", "friday", "jum", "пт"),
        6 to listOf("shanba", "шанба", "суббота", "saturday", "shan", "шанб", "сб")
    )

    private val SPECIAL_EVENT_PATTERNS = listOf(
        Regex("kelajak\\s+soati", RegexOption.IGNORE_CASE),
        Regex("келажак\\s+соати", RegexOption.IGNORE_CASE),
        Regex("ma['’`]?rifat\\s+soati", RegexOption.IGNORE_CASE),
        Regex("маърифат\\s+соати", RegexOption.IGNORE_CASE),
        Regex("axborot\\s+soati", RegexOption.IGNORE_CASE),
        Regex("ахборот\\s+соати", RegexOption.IGNORE_CASE),
        Regex("murabbiylik\\s+soati", RegexOption.IGNORE_CASE),
        Regex("кураторский\\s+час", RegexOption.IGNORE_CASE),
        Regex("час\\s+куратора", RegexOption.IGNORE_CASE)
    )

    private val DECORATIVE_OR_BREAK_PATTERNS = listOf(
        Regex("^\\s*(tanaffus|перерыв|tushlik|обед|katta\\s+tanaffus|большой\\s+перерыв|dam\\s+olish)\\s*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*(tasdiqlayman|утверждаю|dekan|декан|rektor|ректор|o['’`]?quv\\s+bo['’`]?limi|учебный\\s+отдел|dars\\s+jadvali|расписание)\\b", RegexOption.IGNORE_CASE),
        Regex("^\\s*(guruh|группа|group|hafta|неделя|kun|день|vaqt|время|soat|пара|№|#|fan|предмет)\\s*[:.]?\\s*$", RegexOption.IGNORE_CASE)
    )

    private val LESSON_TYPE_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("\\(\\s*(ma['’`]?ruza|maruza|маъруза|лекция|лек\\.?|lec\\.?|lecture)\\s*\\)", RegexOption.IGNORE_CASE) to "Ma'ruza",
        Regex("(?<![\\p{L}\\p{N}])(ma['’`]?ruza|маъруза|лекция|лек\\.)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) to "Ma'ruza",
        Regex("\\(\\s*(amaliyot|amaliy|амалий|практика|практ\\.?|practice)\\s*\\)", RegexOption.IGNORE_CASE) to "Amaliy",
        Regex("(?<![\\p{L}\\p{N}])(amaliyot|amaliy|амалий|практика|практ\\.)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) to "Amaliy",
        Regex("\\(\\s*(laboratoriya|lab\\.?|лаборатория|лаб\\.?)\\s*\\)", RegexOption.IGNORE_CASE) to "Laboratoriya",
        Regex("(?<![\\p{L}\\p{N}])(laboratoriya|lab\\.|лаборатория|лаб\\.)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) to "Laboratoriya",
        Regex("\\(\\s*(seminar|семинар|сем\\.?)\\s*\\)", RegexOption.IGNORE_CASE) to "Seminar",
        Regex("(?<![\\p{L}\\p{N}])(seminar|семинар)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) to "Seminar"
    )

    private val TIME_RANGE_REGEX = Regex(
        "\\b([0-2]?\\d)[:.]([0-5]\\d)\\s*[-–—/]+\\s*([0-2]?\\d)[:.]([0-5]\\d)\\b"
    )
    private val SINGLE_TIME_REGEX = Regex("\\b([0-2]?\\d)[:.]([0-5]\\d)\\b")

    private val ROMAN_NUMERALS = mapOf(
        "I" to 1, "II" to 2, "III" to 3, "IV" to 4,
        "V" to 5, "VI" to 6, "VII" to 7, "VIII" to 8
    )

    private val ROOM_PATTERNS = listOf(
        Regex("(?:ауд\\.?|xona|хона|aud\\.?|room|kab\\.?|каб\\.?)\\s*[:.-]?\\s*([0-9a-zA-Zа-яА-ЯёЁ/\\-]+)", RegexOption.IGNORE_CASE),
        Regex("([0-9]+\\s*-?\\s*(?:bino|бино|korpus|корпус)[,\\s]*[0-9a-zA-Z/\\-]+)", RegexOption.IGNORE_CASE),
        Regex("([0-9]{2,4}[a-zA-Zа-яА-Я]?)\\s*-?\\s*(?:xona|хона|ауд\\.?|aud\\.?)", RegexOption.IGNORE_CASE),
        Regex("\\b([1-9]\\s*/\\s*[0-9]{2,4}[a-zA-Z]?)\\b"),
        Regex("\\b([A-Za-z]-\\d{2,4}|\\d{2,4}-[A-Za-z])\\b"),
        Regex("(?:,\\s*|\\s+)(\\d{3,4}[a-zA-Z]?)\\s*$")
    )

    private val TEACHER_PREFIX_REGEX = Regex(
        "(?<![\\p{L}\\p{N}])(prof\\.?|dots\\.?|dotsent|ass\\.?|katta\\s+o['’`]?qituvchi|o['’`]?qit\\.?|o['’`]?qituvchi|доц\\.?|проф\\.?|преп\\.?|асс\\.?|ст\\.?\\s*преп\\.?|к\\.\\s*преп\\.?)\\s*([A-ZА-ЯЁЎҚҒҲa-zа-яёўқғҳ\\s.']{2,40})",
        RegexOption.IGNORE_CASE
    )
    private val TEACHER_INITIALS_REGEX = Regex(
        "([A-ZА-ЯЁЎҚҒҲ][a-zа-яёўқғҳ'’`]{2,}\\s+[A-ZА-ЯЁЎҚҒҲ](?:\\.[A-ZА-ЯЁЎҚҒҲ]\\.?|\\s+[A-ZА-ЯЁЎҚҒҲ]\\.?|\\.))"
    )

    fun normalizeGroupCode(input: String): String {
        return input
            .trim()
            .uppercase()
            .replace(NON_ALNUM_REGEX, "")
    }

    /**
     * Checks whether a table header cell contains the exact requested group code.
     * Supports harmless spacing/dash differences ("4D 24", "4d-24", "102 A" <-> "102-A"),
     * and STRICTLY prevents substring false matches ("4D24" MUST NOT match "14D24", "24D24", "4D240").
     */
    fun headerMatchesGroup(headerText: String, requestedGroupRaw: String): Boolean {
        val targetNorm = normalizeGroupCode(requestedGroupRaw)
        if (targetNorm.isEmpty()) return false

        val cleanHeader = headerText.replace('\n', ' ').trim()
        if (cleanHeader.isEmpty()) return false

        // Split header into candidate group segments separated by commas, semicolons, slashes, parens, pipes
        val majorParts = cleanHeader.split(Regex("[,;|()\\[\\]]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (part in majorParts) {
            // Strip leading descriptive prefixes like "Guruh:" / "Группа"
            val stripped = part.replace(
                Regex("^(guruh|группа|group|gr\\.?|гр\\.?)\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE),
                ""
            ).replace(
                Regex("\\s*[-–—]?\\s*(guruh|группа|group|kunduzgi|sirtqi|kechki)\\s*$", RegexOption.IGNORE_CASE),
                ""
            ).trim()

            // Direct normalized equality (handles "4D 24" == "4D24", "102-A" == "102 A")
            if (normalizeGroupCode(stripped) == targetNorm) return true

            // Sliding word-window token check for headers containing extra labels like "1-kurs 4D 24"
            val tokens = stripped.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.size >= 2) {
                for (start in tokens.indices) {
                    var combined = ""
                    for (end in start until minOf(tokens.size, start + 3)) {
                        val nextPiece = normalizeGroupCode(tokens[end])
                        if (nextPiece.isEmpty()) continue
                        combined += nextPiece
                        if (combined == targetNorm) {
                            // Verify boundaries aren't glued alphanumerics
                            val prev = tokens.getOrNull(start - 1)
                            val next = tokens.getOrNull(end + 1)
                            val isStandalone = (prev == null || !prev.last().isLetterOrDigit() || prev.length > 2) &&
                                (next == null || !next.first().isLetterOrDigit() || next.length > 2)
                            if (isStandalone) return true
                        }
                    }
                }
            }

            // Check strict regex boundary on raw part for compact tokens like "4D24" or "102-A"
            val rawPattern = buildStrictBoundaryPattern(requestedGroupRaw)
            if (rawPattern.containsMatchIn(part)) return true
        }
        return false
    }

    private fun buildStrictBoundaryPattern(requestedGroupRaw: String): Regex {
        val compact = normalizeGroupCode(requestedGroupRaw)
        val spaced = compact.map { Regex.escape(it.toString()) }.joinToString("[\\s\\-_–—]?")
        return Regex("(?<![A-Za-zА-Яа-яЁё0-9])$spaced(?![A-Za-zА-Яа-яЁё0-9])", RegexOption.IGNORE_CASE)
    }

    /**
     * Detects weekday ISO number (1 = Dushanba .. 6 = Shanba) from a cell label,
     * including vertical/letter-spaced labels like "D U S H A N B A".
     */
    fun detectWeekday(text: String): Int? {
        val raw = text.trim()
        if (raw.isEmpty() || raw.length > 60) return null

        val normalized = raw
            .lowercase()
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .replace(Regex("[^a-zа-яёўқғҳ\\s]"), " ")
            .trim()

        val squashed = normalized.replace(" ", "")
        if (squashed.isEmpty()) return null

        // Exact or prefix match for full names first
        for ((iso, aliases) in WEEKDAY_PATTERNS) {
            for (alias in aliases) {
                if (alias.length >= 4) {
                    if (squashed == alias || squashed.startsWith(alias) || normalized.contains(alias)) {
                        return iso
                    }
                }
            }
        }
        // Short 2-3 letter abbreviations ONLY on exact word match
        val words = normalized.split(" ").filter { it.isNotEmpty() }
        if (words.size == 1) {
            val w = words[0]
            for ((iso, aliases) in WEEKDAY_PATTERNS) {
                if (aliases.any { it.length <= 3 && w == it }) return iso
            }
        }
        return null
    }

    fun detectPeriodNumber(text: String): Int? {
        val raw = text.trim()
        if (raw.isEmpty() || raw.length > 40) return null

        // First look at the leading token (ignore times like "08:30-09:50")
        val withoutTimes = raw.replace(TIME_RANGE_REGEX, " ").replace(SINGLE_TIME_REGEX, " ").trim()
        if (withoutTimes.isEmpty()) return null

        val romanMatch = Regex("^(VIII|VII|VI|IV|V|III|II|I)(?:\\s*[.):\\-–—]|\\s+(?:para|juftlik|dars|пара)|$)", RegexOption.IGNORE_CASE)
            .find(withoutTimes)
        if (romanMatch != null) {
            return ROMAN_NUMERALS[romanMatch.groupValues[1].uppercase()]
        }

        val digitMatch = Regex("^([1-8])(?:\\s*[.):\\-–—]|\\s+(?:para|juftlik|dars|soat|пара)|$)", RegexOption.IGNORE_CASE)
            .find(withoutTimes)
        if (digitMatch != null) {
            return digitMatch.groupValues[1].toIntOrNull()
        }

        return null
    }

    fun extractTimeRange(text: String): Pair<String, String>? {
        val raw = text.trim()
        if (raw.isEmpty()) return null

        val rangeMatch = TIME_RANGE_REGEX.find(raw)
        if (rangeMatch != null) {
            val sh = rangeMatch.groupValues[1].toIntOrNull() ?: return null
            val sm = rangeMatch.groupValues[2].toIntOrNull() ?: return null
            val eh = rangeMatch.groupValues[3].toIntOrNull() ?: return null
            val em = rangeMatch.groupValues[4].toIntOrNull() ?: return null
            if (isValidClock(sh, sm) && isValidClock(eh, em)) {
                return "%02d:%02d".format(sh, sm) to "%02d:%02d".format(eh, em)
            }
        }

        // Stacked two lines ("08:30\n09:50")
        val singles = SINGLE_TIME_REGEX.findAll(raw).toList()
        if (singles.size >= 2) {
            val sh = singles[0].groupValues[1].toIntOrNull() ?: return null
            val sm = singles[0].groupValues[2].toIntOrNull() ?: return null
            val eh = singles[1].groupValues[1].toIntOrNull() ?: return null
            val em = singles[1].groupValues[2].toIntOrNull() ?: return null
            if (isValidClock(sh, sm) && isValidClock(eh, em)) {
                return "%02d:%02d".format(sh, sm) to "%02d:%02d".format(eh, em)
            }
        }
        return null
    }

    fun isValidClock(hour: Int, minute: Int): Boolean = hour in 0..23 && minute in 0..59

    fun isSpecialEvent(text: String): Boolean {
        return SPECIAL_EVENT_PATTERNS.any { it.containsMatchIn(text) }
    }

    fun isDecorativeOrBreakText(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return true
        if (clean.all { it in "─━—–-_=*•·.,:;!?()[]{}/\\|" }) return true
        return DECORATIVE_OR_BREAK_PATTERNS.any { it.containsMatchIn(clean) }
    }

    data class ParsedLessonFields(
        val subject: String,
        val classroom: String,
        val teacher: String,
        val lessonType: String,
        val inlineTimeRange: Pair<String, String>?,
        val isSpecialEvent: Boolean
    )

    /**
     * Parses subject, classroom, teacher, lesson type, and optional inline time from a cell segment.
     * Preserves original script/language verbatim.
     */
    fun parseLessonFields(rawSegmentText: String): ParsedLessonFields {
        val text = rawSegmentText.trim()
        val special = isSpecialEvent(text)
        val inlineTime = extractTimeRange(text)

        var working = text
        if (inlineTime != null) {
            working = TIME_RANGE_REGEX.replace(working, " ").trim()
        }

        // Extract lesson type
        var lessonType = ""
        for ((pattern, label) in LESSON_TYPE_PATTERNS) {
            if (pattern.containsMatchIn(working)) {
                lessonType = label
                break
            }
        }

        // Extract teacher
        var teacher = ""
        val teacherPrefixMatch = TEACHER_PREFIX_REGEX.find(working)
        if (teacherPrefixMatch != null) {
            teacher = teacherPrefixMatch.value.trim().trimEnd(',', ';', '.')
            working = working.removeRange(teacherPrefixMatch.range).trim()
        } else {
            val initMatch = TEACHER_INITIALS_REGEX.find(working)
            if (initMatch != null) {
                teacher = initMatch.value.trim().trimEnd(',', ';')
                working = working.removeRange(initMatch.range).trim()
            }
        }

        // Extract classroom
        var classroom = ""
        for (roomRegex in ROOM_PATTERNS) {
            val m = roomRegex.find(working)
            if (m != null) {
                classroom = m.groupValues.getOrNull(1)?.trim().orEmpty().ifBlank { m.value.trim() }
                working = working.removeRange(m.range).trim()
                break
            }
        }

        // Clean leftover separator punctuation around subject name while preserving inner slashes/script
        val subjectLines = working
            .lines()
            .map { it.trim().trim(',', ';', '-', '–', '—') }
            .filter { it.isNotBlank() && !isDecorativeOrBreakText(it) }

        val subject = subjectLines.joinToString(" ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .ifBlank { text.lines().firstOrNull()?.trim().orEmpty() }

        return ParsedLessonFields(
            subject = subject,
            classroom = classroom,
            teacher = teacher,
            lessonType = lessonType,
            inlineTimeRange = inlineTime,
            isSpecialEvent = special
        )
    }
}
