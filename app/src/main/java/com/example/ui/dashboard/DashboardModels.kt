package com.example.ui.dashboard

import com.example.data.FocusSessionEntity
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import com.example.data.ReminderEntity
import com.example.data.TimetableEntryEntity
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class DashboardPeriod(val label: String) {
    TODAY("Bugun"),
    WEEK("Hafta"),
    MONTH("Oy"),
    SEMESTER("Semestr")
}

enum class DashboardModule(val label: String) {
    FOCUS("Focus rejimi"),
    LIBRARY("Kutubxona"),
    LECTURE("Ma'ruza yozish"),
    NOTES("Eslatmalar"),
    SCHEDULE("Dars jadvali")
}

data class DashboardActivityBucket(
    val label: String,
    val focusMinutes: Float = 0f,
    val libraryUnits: Float = 0f,
    val lectureMinutes: Float = 0f,
    val notesUnits: Float = 0f,
    val scheduleUnits: Float = 0f
) {
    val total: Float
        get() = focusMinutes + libraryUnits + lectureMinutes + notesUnits + scheduleUnits
}

data class ModuleShare(
    val module: DashboardModule,
    val value: Float,
    val percentage: Int
)

data class DashboardSnapshot(
    val period: DashboardPeriod,
    val totalActiveMinutes: Int,
    val activeDeltaPercent: Int?,
    val completionRatePercent: Int,
    val completedReminders: Int,
    val totalReminders: Int,
    val streakDays: Int,
    val smartInsight: String,
    val buckets: List<DashboardActivityBucket>,
    val shares: List<ModuleShare>,
    val focusMinutes: Int,
    val focusSessionCount: Int,
    val focusSparkline: List<Float>,
    val peakFocusRange: String,
    val lectureCount: Int,
    val lectureMinutes: Int,
    val libraryItemCount: Int,
    val libraryCategoryCount: Int,
    val libraryPhotoCount: Int,
    val libraryVideoCount: Int,
    val libraryFileCount: Int,
    val timetableTotalCount: Int,
    val timetableCompletedCount: Int,
    val hasAnyData: Boolean
)

/**
 * Pure, deterministic statistics calculator aggregating real data from E.me's 5 local modules:
 * Focus sessions, Reminders (Eslatmalar), Recorded Lectures, Library (Kutubxona), and Timetable (Dars jadvali).
 */
object DashboardStatsCalculator {

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val MINUTE_MS = 60L * 1000L

    fun formatDurationUz(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours == 0 -> "${minutes}d"
            minutes == 0 -> "${hours}s"
            else -> "${hours}s ${minutes}d"
        }
    }

    fun formatHoursOrMinutesUz(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        if (safe < 60) return "$safe daq"
        val hours = safe / 60f
        return if (safe % 60 == 0) {
            "${safe / 60} soat"
        } else {
            String.format(Locale.US, "%.1f soat", hours)
        }
    }

    private fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun periodRange(period: DashboardPeriod, nowMillis: Long): Pair<Long, Long> {
        val todayStart = startOfDayMillis(nowMillis)
        val todayEnd = todayStart + DAY_MS - 1L
        return when (period) {
            DashboardPeriod.TODAY -> todayStart to todayEnd
            DashboardPeriod.WEEK -> (todayStart - 6L * DAY_MS) to todayEnd
            DashboardPeriod.MONTH -> (todayStart - 29L * DAY_MS) to todayEnd
            DashboardPeriod.SEMESTER -> (todayStart - 119L * DAY_MS) to todayEnd
        }
    }

    private fun previousRange(start: Long, end: Long): Pair<Long, Long> {
        val span = (end - start).coerceAtLeast(DAY_MS)
        return (start - span - 1L) to (start - 1L)
    }

    fun calculate(
        period: DashboardPeriod,
        nowMillis: Long,
        reminders: List<ReminderEntity>,
        focusSessions: List<FocusSessionEntity>,
        lectures: List<LectureEntity>,
        categories: List<LibraryCategorySummary>,
        libraryItems: List<LibraryItemEntity>,
        timetableEntries: List<TimetableEntryEntity>
    ): DashboardSnapshot {
        val (start, end) = periodRange(period, nowMillis)
        val (prevStart, prevEnd) = previousRange(start, end)

        // Focus sessions
        val curFocus = focusSessions.filter { it.startedAtMillis in start..end }
        val prevFocus = focusSessions.filter { it.startedAtMillis in prevStart..prevEnd }
        val curFocusSeconds = curFocus.sumOf { it.actualSeconds.coerceAtLeast(0) }
        val prevFocusSeconds = prevFocus.sumOf { it.actualSeconds.coerceAtLeast(0) }
        val curFocusMin = curFocusSeconds / 60
        val prevFocusMin = prevFocusSeconds / 60

        // Recorded lectures
        val completedLectures = lectures.filter { it.lectureStatus == LectureStatus.COMPLETED }
        val curLectures = completedLectures.filter { it.startTimeMillis in start..end }
        val prevLectures = completedLectures.filter { it.startTimeMillis in prevStart..prevEnd }
        val curLectureMin = curLectures.sumOf { it.durationSeconds.coerceAtLeast(0) } / 60
        val prevLectureMin = prevLectures.sumOf { it.durationSeconds.coerceAtLeast(0) } / 60

        // Reminders (Eslatmalar)
        val curReminders = reminders.filter { it.triggerTimeMillis in start..end }
        val completedRemCount = curReminders.count { it.isCompleted }
        val totalRemCount = curReminders.size
        val completionPct = if (totalRemCount == 0) 0 else {
            ((completedRemCount.toFloat() / totalRemCount) * 100f).roundToInt().coerceIn(0, 100)
        }

        // Library items (Kutubxona)
        val curLibraryItems = libraryItems.filter { it.addedAtMillis in start..end }
        val libraryPhotos = curLibraryItems.count { it.type == LibraryItemType.PHOTO }
        val libraryVideos = curLibraryItems.count { it.type == LibraryItemType.VIDEO }
        val libraryFiles = curLibraryItems.count { it.type == LibraryItemType.FILE }

        // Timetable lessons (Dars jadvali)
        val dayCountInPeriod = when (period) {
            DashboardPeriod.TODAY -> 1
            DashboardPeriod.WEEK -> 7
            DashboardPeriod.MONTH -> 30
            DashboardPeriod.SEMESTER -> 120
        }
        val todayCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayIso = when (todayCal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
        val distinctLessonsPerWeek = timetableEntries.size
        val timetableTotal: Int
        val timetableDone: Int
        if (distinctLessonsPerWeek == 0) {
            timetableTotal = 0
            timetableDone = 0
        } else if (period == DashboardPeriod.TODAY) {
            val todayLessons = timetableEntries.filter { it.weekdayIso == todayIso }
            timetableTotal = todayLessons.size
            val nowMinutes = todayCal.get(Calendar.HOUR_OF_DAY) * 60 + todayCal.get(Calendar.MINUTE)
            timetableDone = todayLessons.count { entry ->
                val endMin = parseTimeMinutes(entry.endTime)
                endMin != null && endMin <= nowMinutes
            }
        } else {
            val weeks = (dayCountInPeriod / 7f)
            timetableTotal = (distinctLessonsPerWeek * weeks).roundToInt().coerceAtLeast(distinctLessonsPerWeek)
            val elapsedFraction = when (period) {
                DashboardPeriod.WEEK -> (todayIso.toFloat() / 7f).coerceIn(0f, 1f)
                DashboardPeriod.MONTH -> (todayCal.get(Calendar.DAY_OF_MONTH).toFloat() / 30f).coerceIn(0f, 1f)
                DashboardPeriod.SEMESTER -> 0.55f
                else -> 0f
            }
            timetableDone = (timetableTotal * elapsedFraction).roundToInt().coerceIn(0, timetableTotal)
        }

        // Honest measured active minutes (Focus + Recorded Lectures)
        val totalActiveMin = curFocusMin + curLectureMin
        val prevActiveMin = prevFocusMin + prevLectureMin
        val activeDeltaPct = if (prevActiveMin > 0) {
            (((totalActiveMin - prevActiveMin).toFloat() / prevActiveMin) * 100f).roundToInt()
        } else {
            null
        }

        // Streak across all real activity timestamps
        val streakDays = computeStreakDays(
            nowMillis = nowMillis,
            reminders = reminders,
            focusSessions = focusSessions,
            lectures = completedLectures,
            libraryItems = libraryItems
        )

        // Peak focus productivity window (3-hour bucket)
        val peakFocusRange = computePeakFocusWindow(curFocus.ifEmpty { focusSessions })

        // Buckets for stacked bar chart
        val buckets = buildBuckets(
            period = period,
            nowMillis = nowMillis,
            focusSessions = curFocus,
            lectures = curLectures,
            reminders = curReminders,
            libraryItems = curLibraryItems,
            timetableEntries = timetableEntries
        )

        // Mini sparkline from focus buckets
        val sparkline = buckets.map { it.focusMinutes }

        // Effort shares (weighted visual distribution across all 5 modules)
        val focusWeight = curFocusMin.toFloat()
        val lectureWeight = curLectureMin.toFloat()
        val notesWeight = (completedRemCount * 10f) + ((totalRemCount - completedRemCount).coerceAtLeast(0) * 3f)
        val libraryWeight = curLibraryItems.size * 8f
        val scheduleWeight = timetableDone * 12f

        val rawWeights = listOf(
            DashboardModule.FOCUS to focusWeight,
            DashboardModule.LIBRARY to libraryWeight,
            DashboardModule.LECTURE to lectureWeight,
            DashboardModule.NOTES to notesWeight,
            DashboardModule.SCHEDULE to scheduleWeight
        )
        val totalWeight = rawWeights.sumOf { it.second.toDouble() }.toFloat()
        val shares = if (totalWeight <= 0f) {
            rawWeights.map { ModuleShare(it.first, 0f, 0) }
        } else {
            val floored = rawWeights.map { (mod, w) ->
                mod to ((w / totalWeight) * 100f)
            }
            val rounded = floored.map { (mod, pct) -> mod to pct.toInt() }.toMutableList()
            val remainder = 100 - rounded.sumOf { it.second }
            if (remainder != 0) {
                val bestIdx = floored.indices.maxByOrNull { floored[it].second - floored[it].second.toInt() } ?: 0
                rounded[bestIdx] = rounded[bestIdx].first to (rounded[bestIdx].second + remainder).coerceAtLeast(0)
            }
            rawWeights.mapIndexed { idx, (mod, w) ->
                ModuleShare(mod, w, rounded[idx].second)
            }
        }

        val smartInsight = buildSmartInsight(
            period = period,
            curFocusMin = curFocusMin,
            prevFocusMin = prevFocusMin,
            completedRem = completedRemCount,
            totalRem = totalRemCount,
            lectureCount = curLectures.size,
            libraryCount = curLibraryItems.size,
            streakDays = streakDays
        )

        val hasAnyData = totalActiveMin > 0 || totalRemCount > 0 || curLibraryItems.isNotEmpty() || timetableTotal > 0

        return DashboardSnapshot(
            period = period,
            totalActiveMinutes = totalActiveMin,
            activeDeltaPercent = activeDeltaPct,
            completionRatePercent = completionPct,
            completedReminders = completedRemCount,
            totalReminders = totalRemCount,
            streakDays = streakDays,
            smartInsight = smartInsight,
            buckets = buckets,
            shares = shares,
            focusMinutes = curFocusMin,
            focusSessionCount = curFocus.size,
            focusSparkline = sparkline,
            peakFocusRange = peakFocusRange,
            lectureCount = curLectures.size,
            lectureMinutes = curLectureMin,
            libraryItemCount = curLibraryItems.size,
            libraryCategoryCount = categories.size,
            libraryPhotoCount = libraryPhotos,
            libraryVideoCount = libraryVideos,
            libraryFileCount = libraryFiles,
            timetableTotalCount = timetableTotal,
            timetableCompletedCount = timetableDone,
            hasAnyData = hasAnyData
        )
    }

    private fun parseTimeMinutes(time: String): Int? {
        val parts = time.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun computeStreakDays(
        nowMillis: Long,
        reminders: List<ReminderEntity>,
        focusSessions: List<FocusSessionEntity>,
        lectures: List<LectureEntity>,
        libraryItems: List<LibraryItemEntity>
    ): Int {
        val activeDays = mutableSetOf<Long>()
        reminders.filter { it.isCompleted }.forEach { activeDays.add(startOfDayMillis(it.triggerTimeMillis)) }
        focusSessions.forEach { activeDays.add(startOfDayMillis(it.startedAtMillis)) }
        lectures.forEach { activeDays.add(startOfDayMillis(it.startTimeMillis)) }
        libraryItems.forEach { activeDays.add(startOfDayMillis(it.addedAtMillis)) }
        if (activeDays.isEmpty()) return 0

        val today = startOfDayMillis(nowMillis)
        val anchor = when {
            activeDays.contains(today) -> today
            activeDays.contains(today - DAY_MS) -> today - DAY_MS
            else -> return 0
        }
        var streak = 0
        var cursor = anchor
        while (activeDays.contains(cursor)) {
            streak++
            cursor -= DAY_MS
        }
        return streak
    }

    private fun computePeakFocusWindow(sessions: List<FocusSessionEntity>): String {
        if (sessions.isEmpty()) return "Hali sessiya yo'q"
        val buckets = IntArray(8) // 3-hour blocks: 0-3, 3-6, ..., 21-24
        sessions.forEach { s ->
            val hour = Calendar.getInstance().apply { timeInMillis = s.startedAtMillis }.get(Calendar.HOUR_OF_DAY)
            val idx = (hour / 3).coerceIn(0, 7)
            buckets[idx] += s.actualSeconds.coerceAtLeast(60)
        }
        val bestIdx = buckets.indices.maxByOrNull { buckets[it] } ?: return "Hali sessiya yo'q"
        if (buckets[bestIdx] <= 0) return "Hali sessiya yo'q"
        val startH = bestIdx * 3
        val endH = (startH + 3).coerceAtMost(24)
        return String.format(Locale.US, "%02d:00 – %02d:00", startH, endH)
    }

    private fun buildBuckets(
        period: DashboardPeriod,
        nowMillis: Long,
        focusSessions: List<FocusSessionEntity>,
        lectures: List<LectureEntity>,
        reminders: List<ReminderEntity>,
        libraryItems: List<LibraryItemEntity>,
        timetableEntries: List<TimetableEntryEntity>
    ): List<DashboardActivityBucket> {
        val todayStart = startOfDayMillis(nowMillis)
        return when (period) {
            DashboardPeriod.TODAY -> {
                // 6 4-hour blocks: 00, 04, 08, 12, 16, 20
                (0 until 6).map { block ->
                    val bStart = todayStart + block * 4L * 60L * MINUTE_MS
                    val bEnd = bStart + 4L * 60L * MINUTE_MS - 1L
                    val label = String.format(Locale.US, "%02d:00", block * 4)
                    bucketForRange(label, bStart, bEnd, focusSessions, lectures, reminders, libraryItems, timetableEntries, includeSchedule = false)
                }
            }

            DashboardPeriod.WEEK -> {
                val shortDays = arrayOf("Yak", "Du", "Se", "Ch", "Pa", "Ju", "Sh")
                (6 downTo 0).map { daysAgo ->
                    val dStart = todayStart - daysAgo * DAY_MS
                    val dEnd = dStart + DAY_MS - 1L
                    val cal = Calendar.getInstance().apply { timeInMillis = dStart }
                    val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
                    val iso = if (dow == 0) 7 else dow
                    val schedUnits = timetableEntries.count { it.weekdayIso == iso } * 12f
                    val base = bucketForRange(shortDays[dow], dStart, dEnd, focusSessions, lectures, reminders, libraryItems, timetableEntries, includeSchedule = false)
                    base.copy(scheduleUnits = schedUnits)
                }
            }

            DashboardPeriod.MONTH -> {
                // 6 5-day intervals
                (5 downTo 0).map { chunk ->
                    val cStart = todayStart - (chunk * 5L + 4L) * DAY_MS
                    val cEnd = todayStart - (chunk * 5L) * DAY_MS + DAY_MS - 1L
                    val cal = Calendar.getInstance().apply { timeInMillis = cStart }
                    val label = "${cal.get(Calendar.DAY_OF_MONTH)}"
                    val schedUnits = (timetableEntries.size * (5f / 7f)) * 10f
                    val base = bucketForRange(label, cStart, cEnd, focusSessions, lectures, reminders, libraryItems, timetableEntries, includeSchedule = false)
                    base.copy(scheduleUnits = if (timetableEntries.isEmpty()) 0f else schedUnits)
                }
            }

            DashboardPeriod.SEMESTER -> {
                val monthShort = arrayOf("Yan", "Fev", "Mar", "Apr", "May", "Iyn", "Iyl", "Avg", "Sen", "Okt", "Noy", "Dek")
                // 4 monthly blocks covering last 120 days
                (3 downTo 0).map { mAgo ->
                    val mStart = todayStart - (mAgo * 30L + 29L) * DAY_MS
                    val mEnd = todayStart - (mAgo * 30L) * DAY_MS + DAY_MS - 1L
                    val cal = Calendar.getInstance().apply { timeInMillis = mStart }
                    val label = monthShort[cal.get(Calendar.MONTH)]
                    val schedUnits = (timetableEntries.size * 4f) * 8f
                    val base = bucketForRange(label, mStart, mEnd, focusSessions, lectures, reminders, libraryItems, timetableEntries, includeSchedule = false)
                    base.copy(scheduleUnits = if (timetableEntries.isEmpty()) 0f else schedUnits)
                }
            }
        }
    }

    private fun bucketForRange(
        label: String,
        start: Long,
        end: Long,
        focusSessions: List<FocusSessionEntity>,
        lectures: List<LectureEntity>,
        reminders: List<ReminderEntity>,
        libraryItems: List<LibraryItemEntity>,
        timetableEntries: List<TimetableEntryEntity>,
        includeSchedule: Boolean
    ): DashboardActivityBucket {
        val fMin = focusSessions.filter { it.startedAtMillis in start..end }.sumOf { it.actualSeconds.coerceAtLeast(0) } / 60f
        val lMin = lectures.filter { it.startTimeMillis in start..end }.sumOf { it.durationSeconds.coerceAtLeast(0) } / 60f
        val nUnits = reminders.count { it.triggerTimeMillis in start..end && it.isCompleted } * 10f
        val libUnits = libraryItems.count { it.addedAtMillis in start..end } * 8f
        val schedUnits = if (includeSchedule) timetableEntries.size * 8f else 0f
        return DashboardActivityBucket(
            label = label,
            focusMinutes = fMin,
            libraryUnits = libUnits,
            lectureMinutes = lMin,
            notesUnits = nUnits,
            scheduleUnits = schedUnits
        )
    }

    private fun buildSmartInsight(
        period: DashboardPeriod,
        curFocusMin: Int,
        prevFocusMin: Int,
        completedRem: Int,
        totalRem: Int,
        lectureCount: Int,
        libraryCount: Int,
        streakDays: Int
    ): String {
        val periodName = when (period) {
            DashboardPeriod.TODAY -> "kechagiga"
            DashboardPeriod.WEEK -> "o'tgan haftaga"
            DashboardPeriod.MONTH -> "o'tgan oyga"
            DashboardPeriod.SEMESTER -> "oldingi davrga"
        }
        return when {
            prevFocusMin > 0 && curFocusMin > prevFocusMin -> {
                val pct = (((curFocusMin - prevFocusMin).toFloat() / prevFocusMin) * 100f).roundToInt()
                "${periodName.replaceFirstChar { it.uppercase() }} qaraganda Focus rejimida $pct% ko'proq vaqt o'tkazdingiz. Ajoyib natija!"
            }
            totalRem > 0 && completedRem == totalRem -> {
                "Barcha $totalRem ta eslatma muvaffaqiyatli bajarildi — samaradorligingiz yuqori!"
            }
            streakDays >= 3 -> {
                "$streakDays kunlik faol zanjir davom etmoqda. Shu tempni saqlab qoling!"
            }
            lectureCount > 0 -> {
                "$lectureCount ta ma'ruza yozib olingan. Bilimlarni mustahkamlash uchun Focus rejimidan foydalaning."
            }
            libraryCount > 0 -> {
                "Kutubxonaga $libraryCount ta yangi material qo'shildi. Tartib — muvaffaqiyat kaliti!"
            }
            else -> {
                "Birinchi eslatma yoki Focus sessiyasini boshlang — barcha statistika shu yerda jamlanadi."
            }
        }
    }
}
