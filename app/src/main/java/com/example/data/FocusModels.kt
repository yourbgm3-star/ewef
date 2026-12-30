package com.example.data

import com.example.util.UzbekDateUtils
import java.util.Calendar

enum class FocusPreset(
    val id: String,
    val label: String,
    val defaultFocusMinutes: Int,
    val defaultBreakMinutes: Int
) {
    CLASSIC_25_5("classic_25_5", "25/5", 25, 5),
    DEEP_50_10("deep_50_10", "50/10", 50, 10),
    CUSTOM("custom", "Maxsus", 40, 8);

    companion object {
        fun fromId(id: String?): FocusPreset =
            entries.firstOrNull { it.id == id } ?: CLASSIC_25_5
    }
}

enum class FocusPhase(val label: String) {
    FOCUS("Diqqat"),
    SHORT_BREAK("Qisqa tanaffus"),
    LONG_BREAK("Uzun tanaffus")
}

data class FocusPreferences(
    val selectedPreset: FocusPreset = FocusPreset.CLASSIC_25_5,
    val customFocusMinutes: Int = 40,
    val customBreakMinutes: Int = 8,
    val longBreakMinutes: Int = 15,
    val reduceDistractions: Boolean = true,
    val dailyGoalMinutes: Int = 120
) {
    val activeFocusMinutes: Int
        get() = when (selectedPreset) {
            FocusPreset.CLASSIC_25_5 -> 25
            FocusPreset.DEEP_50_10 -> 50
            FocusPreset.CUSTOM -> customFocusMinutes.coerceIn(5, 180)
        }

    val activeBreakMinutes: Int
        get() = when (selectedPreset) {
            FocusPreset.CLASSIC_25_5 -> 5
            FocusPreset.DEEP_50_10 -> 10
            FocusPreset.CUSTOM -> customBreakMinutes.coerceIn(1, 60)
        }

    val activePresetDisplay: String
        get() = when (selectedPreset) {
            FocusPreset.CLASSIC_25_5 -> "25/5"
            FocusPreset.DEEP_50_10 -> "50/10"
            FocusPreset.CUSTOM -> "${activeFocusMinutes}/${activeBreakMinutes}"
        }
}

data class DailyFocusBar(
    val dayShortLabel: String,
    val minutes: Int,
    val isToday: Boolean,
    val dayStartMillis: Long
)

data class TaskDurationSummary(
    val taskTitle: String,
    val taskType: String,
    val totalSeconds: Int,
    val sessionCount: Int
)

data class FocusStats(
    val todayMinutes: Int = 0,
    val todaySessions: Int = 0,
    val streakDays: Int = 0,
    val totalMinutes: Int = 0,
    val totalSessions: Int = 0,
    val weeklyBars: List<DailyFocusBar> = emptyList(),
    val taskSummaries: List<TaskDurationSummary> = emptyList()
) {
    companion object {
        fun compute(
            sessions: List<FocusSessionEntity>,
            nowMillis: Long = System.currentTimeMillis()
        ): FocusStats {
            val todayCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val todayStart = todayCal.timeInMillis

            val todayList = sessions.filter { it.completedAtMillis >= todayStart }
            val todaySeconds = todayList.sumOf { it.actualSeconds }
            val totalSeconds = sessions.sumOf { it.actualSeconds }

            // Compute active day streak ending today (or yesterday if nothing yet today)
            val activeDayKeys = sessions
                .filter { it.actualSeconds >= 60 }
                .map { dayKey(it.completedAtMillis) }
                .toSet()

            var streak = 0
            val cursor = Calendar.getInstance().apply { timeInMillis = todayStart }
            if (dayKey(cursor.timeInMillis) !in activeDayKeys) {
                cursor.add(Calendar.DAY_OF_YEAR, -1)
            }
            while (dayKey(cursor.timeInMillis) in activeDayKeys) {
                streak++
                cursor.add(Calendar.DAY_OF_YEAR, -1)
            }

            // Build current Monday–Sunday weekly bar chart
            val weekStart = Calendar.getInstance().apply {
                timeInMillis = todayStart
                val offset = UzbekDateUtils.isoDayOfWeek(this) - 1
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val bars = (0..6).map { idx ->
                val dayCal = Calendar.getInstance().apply {
                    timeInMillis = weekStart.timeInMillis
                    add(Calendar.DAY_OF_YEAR, idx)
                }
                val start = dayCal.timeInMillis
                val end = start + 86_400_000L
                val secs = sessions
                    .filter { it.completedAtMillis in start until end }
                    .sumOf { it.actualSeconds }
                DailyFocusBar(
                    dayShortLabel = UzbekDateUtils.weekDaysShort[idx],
                    minutes = secs / 60,
                    isToday = start == todayStart,
                    dayStartMillis = start
                )
            }

            // Aggregate duration per task title
            val taskGroups = sessions
                .filter { it.actualSeconds > 0 }
                .groupBy { it.taskTitle.trim().ifEmpty { "Erkin diqqat" } }
                .map { (title, list) ->
                    TaskDurationSummary(
                        taskTitle = title,
                        taskType = list.first().taskType,
                        totalSeconds = list.sumOf { it.actualSeconds },
                        sessionCount = list.size
                    )
                }
                .sortedByDescending { it.totalSeconds }

            return FocusStats(
                todayMinutes = todaySeconds / 60,
                todaySessions = todayList.size,
                streakDays = streak,
                totalMinutes = totalSeconds / 60,
                totalSessions = sessions.size,
                weeklyBars = bars,
                taskSummaries = taskGroups
            )
        }

        private fun dayKey(millis: Long): Int {
            val c = Calendar.getInstance().apply { timeInMillis = millis }
            return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
        }
    }
}

fun formatDurationUz(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    return when {
        hours > 0 && minutes > 0 -> "$hours s $minutes daq"
        hours > 0 -> "$hours s"
        minutes > 0 -> "$minutes daq"
        else -> "$seconds son"
    }
}
