package com.example.data

import androidx.annotation.RawRes
import com.example.R

enum class ThemeMode(val id: String, val label: String) {
    LIGHT("light", "Kunduzgi"),
    DARK("dark", "Tungi"),
    SYSTEM("system", "Avto");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class ReminderType(val label: String) {
    LESSON("Dars"),
    REVIEW("Takrorlash"),
    ASSIGNMENT("Topshiriq"),
    EXAM("Imtihon")
}

enum class ReminderPriority(val label: String, val subtitle: String) {
    NORMAL("Oddiy", "Bildirishnoma"),
    IMPORTANT("Muhim", "To'liq ekran"),
    ALARM("Budilnik", "To'liq ekran")
}

enum class RepeatMode(val label: String) {
    ONCE("Bir marta"),
    DAILY("Har kuni"),
    WEEKLY("Hafta kunlari"),
    MONTHLY("Har oy")
}

enum class SchedulingStatus(val id: String, val label: String) {
    PENDING("PENDING", "Kutilmoqda"),
    SCHEDULED_ALARM_CLOCK("SCHEDULED_ALARM_CLOCK", "Aniq budilnik"),
    SCHEDULED_EXACT("SCHEDULED_EXACT", "Aniq signal"),
    SCHEDULED_INEXACT("SCHEDULED_INEXACT", "Taxminiy (ruxsat yo'q)"),
    FAILED_PERMISSION("FAILED_PERMISSION", "Ruxsat berilmagan"),
    FAILED_ERROR("FAILED_ERROR", "Xatolik"),
    DISABLED("DISABLED", "O'chirilgan"),
    COMPLETED("COMPLETED", "Bajarilgan"),
    PAST_DUE("PAST_DUE", "Vaqti o'tgan");

    val isRegisteredWithOs: Boolean
        get() = this == SCHEDULED_ALARM_CLOCK || this == SCHEDULED_EXACT || this == SCHEDULED_INEXACT

    companion object {
        fun fromId(id: String?): SchedulingStatus =
            entries.firstOrNull { it.id == id } ?: PENDING
    }
}

enum class RingtoneOption(
    val id: String,
    val displayName: String,
    @RawRes val rawResId: Int,
    val channelId: String
) {
    RADIAL("radial", "Radial", R.raw.radial, "eme_ringtone_radial_v2"),
    SILK("silk", "Silk", R.raw.silk, "eme_ringtone_silk_v2"),
    SHELTER("shelter", "Shelter", R.raw.shelter, "eme_ringtone_shelter_v2");

    companion object {
        fun fromId(id: String?): RingtoneOption =
            entries.firstOrNull { it.id == id } ?: SILK
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietStartMinute: Int = 0,
    val quietEndHour: Int = 6,
    val quietEndMinute: Int = 30,
    val silentDuringClass: Boolean = false,
    val selectedRingtone: RingtoneOption = RingtoneOption.SILK,
    val lastTestTimestamp: Long? = null,
    val lastTestDurationMs: Long = 0L,
    val lastTestSuccess: Boolean = false,
    val lastTestMode: String = "",
    val lastRecoveryTimestamp: Long? = null,
    val lastRecoveryReason: String = "",
    val lastRecoveryRestoredCount: Int = 0,
    val lastRecoveryErrorCount: Int = 0,
    val lastDeliveryTimestamp: Long? = null,
    val lastDeliveryTitle: String = "",
    val lastDeliveryStatus: String = "",
    val lastSchedulingError: String = ""
) {
    val quietRangeFormatted: String
        get() = "%02d:%02d – %02d:%02d".format(
            quietStartHour, quietStartMinute,
            quietEndHour, quietEndMinute
        )

    fun isWithinQuietHours(hour: Int, minute: Int): Boolean {
        if (!quietHoursEnabled) return false
        val current = hour * 60 + minute
        val start = quietStartHour * 60 + quietStartMinute
        val end = quietEndHour * 60 + quietEndMinute
        return if (start <= end) {
            current in start until end
        } else {
            current >= start || current < end
        }
    }
}

enum class AppTab {
    TODAY, CALENDAR, LECTURE, FOCUS, LIBRARY, SETTINGS
}
