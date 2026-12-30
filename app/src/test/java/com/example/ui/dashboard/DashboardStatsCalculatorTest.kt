package com.example.ui.dashboard

import com.example.data.FocusSessionEntity
import com.example.data.LectureEntity
import com.example.data.LectureStatus
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import com.example.data.ReminderEntity
import com.example.data.TimetableEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DashboardStatsCalculatorTest {

    private val dayMs = 24L * 60L * 60L * 1000L

    private fun noonMillisDaysAgo(daysAgo: Int, hour: Int = 14): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun emptyDatasetProducesSafeZeroesAndOnboardingInsight() {
        val now = noonMillisDaysAgo(0)
        DashboardPeriod.entries.forEach { period ->
            val snap = DashboardStatsCalculator.calculate(
                period = period,
                nowMillis = now,
                reminders = emptyList(),
                focusSessions = emptyList(),
                lectures = emptyList(),
                categories = emptyList(),
                libraryItems = emptyList(),
                timetableEntries = emptyList()
            )
            assertEquals(0, snap.totalActiveMinutes)
            assertEquals(0, snap.completionRatePercent)
            assertEquals(0, snap.streakDays)
            assertFalse(snap.hasAnyData)
            assertEquals(5, snap.shares.size)
            assertTrue(snap.shares.all { it.percentage == 0 })
            assertTrue(snap.smartInsight.isNotBlank())
        }
    }

    @Test
    fun aggregatesAllFiveModulesAcrossPeriodsAndComputesStreakAndPeakHour() {
        val now = noonMillisDaysAgo(0, hour = 15)
        val focusSessions = listOf(
            FocusSessionEntity(
                id = 1, taskTitle = "Biokimyo", plannedMinutes = 50,
                actualSeconds = 3000, presetLabel = "50/10",
                startedAtMillis = noonMillisDaysAgo(0, hour = 15),
                completedAtMillis = noonMillisDaysAgo(0, hour = 16)
            ),
            FocusSessionEntity(
                id = 2, taskTitle = "Anatomiya", plannedMinutes = 50,
                actualSeconds = 3000, presetLabel = "50/10",
                startedAtMillis = noonMillisDaysAgo(1, hour = 16),
                completedAtMillis = noonMillisDaysAgo(1, hour = 17)
            ),
            // Previous week session (for delta calculation)
            FocusSessionEntity(
                id = 3, taskTitle = "Old", plannedMinutes = 25,
                actualSeconds = 1500, presetLabel = "25/5",
                startedAtMillis = noonMillisDaysAgo(9, hour = 10),
                completedAtMillis = noonMillisDaysAgo(9, hour = 11)
            )
        )
        val reminders = listOf(
            ReminderEntity(id = 1, title = "A", triggerTimeMillis = noonMillisDaysAgo(0), isCompleted = true),
            ReminderEntity(id = 2, title = "B", triggerTimeMillis = noonMillisDaysAgo(1), isCompleted = true),
            ReminderEntity(id = 3, title = "C", triggerTimeMillis = noonMillisDaysAgo(2), isCompleted = true),
            ReminderEntity(id = 4, title = "D", triggerTimeMillis = noonMillisDaysAgo(0), isCompleted = false)
        )
        val lectures = listOf(
            LectureEntity(
                id = 1, title = "Fizika", startTimeMillis = noonMillisDaysAgo(0, 9),
                endTimeMillis = noonMillisDaysAgo(0, 10), status = LectureStatus.COMPLETED.name,
                durationSeconds = 3600
            )
        )
        val categories = listOf(
            LibraryCategorySummary(1, "Fizika", "Fizika_1", 0, now, 2, 1, 0, 1)
        )
        val items = listOf(
            LibraryItemEntity(1, 1, "doska.jpg", "image/jpeg", LibraryItemType.PHOTO.name, "content://1", addedAtMillis = noonMillisDaysAgo(0)),
            LibraryItemEntity(2, 1, "kitob.pdf", "application/pdf", LibraryItemType.FILE.name, "content://2", addedAtMillis = noonMillisDaysAgo(1))
        )
        val timetable = listOf(
            TimetableEntryEntity(
                id = 1, documentId = 1, weekdayIso = 1, weekdayLabel = "Dushanba",
                periodNumber = 1, periodLabel = "1-para", startTime = "08:30", endTime = "09:50",
                subject = "Matematika", classroom = "101", teacher = "Ali", lessonType = "Ma'ruza",
                weekType = "BOTH", confidence = "HIGH", isAmbiguous = false, ambiguityReason = "", isSpecialEvent = false
            )
        )

        val week = DashboardStatsCalculator.calculate(
            period = DashboardPeriod.WEEK,
            nowMillis = now,
            reminders = reminders,
            focusSessions = focusSessions,
            lectures = lectures,
            categories = categories,
            libraryItems = items,
            timetableEntries = timetable
        )
        assertTrue(week.hasAnyData)
        assertEquals(100, week.focusMinutes)
        assertEquals(60, week.lectureMinutes)
        assertEquals(160, week.totalActiveMinutes)
        assertEquals(75, week.completionRatePercent)
        assertEquals(3, week.streakDays)
        assertEquals("15:00 – 18:00", week.peakFocusRange)
        assertEquals(100, week.shares.sumOf { it.percentage })
        assertTrue(week.activeDeltaPercent != null && week.activeDeltaPercent!! > 0)
        assertEquals(2, week.libraryItemCount)
        assertEquals(1, week.libraryPhotoCount)
        assertEquals(7, week.buckets.size)

        val today = DashboardStatsCalculator.calculate(
            period = DashboardPeriod.TODAY,
            nowMillis = now,
            reminders = reminders,
            focusSessions = focusSessions,
            lectures = lectures,
            categories = categories,
            libraryItems = items,
            timetableEntries = timetable
        )
        assertEquals(50, today.focusMinutes)
        assertEquals(60, today.lectureMinutes)
        assertEquals(110, today.totalActiveMinutes)
        assertEquals(6, today.buckets.size)
        assertEquals(50, today.completionRatePercent)
    }

    @Test
    fun durationFormattingProducesConciseUzbekLabels() {
        assertEquals("0d", DashboardStatsCalculator.formatDurationUz(0))
        assertEquals("45d", DashboardStatsCalculator.formatDurationUz(45))
        assertEquals("2s", DashboardStatsCalculator.formatDurationUz(120))
        assertEquals("14s 20d", DashboardStatsCalculator.formatDurationUz(14 * 60 + 20))
        assertEquals("30 daq", DashboardStatsCalculator.formatHoursOrMinutesUz(30))
        assertEquals("9 soat", DashboardStatsCalculator.formatHoursOrMinutesUz(540))
    }
}
