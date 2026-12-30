package com.example.timetable

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.EmeApplication
import com.example.MainActivity
import com.example.data.AppSettings
import com.example.data.ThemeMode
import com.example.data.TimetableEntryEntity
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.theme.EmeTheme
import com.example.ui.theme.EmeThemeTokens
import com.example.util.UzbekDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

private data class BriefingUiState(
    val isLoading: Boolean = true,
    val isPreview: Boolean = false,
    val dateHeader: String = "",
    val weekLabel: String = "",
    val weekType: WeekType = WeekType.SURAT,
    val groupCode: String = "",
    val lessons: List<TimetableEntryEntity> = emptyList()
)

/**
 * Full-screen next-day timetable briefing shown at the user's chosen evening time
 * (e.g., 19:00) over apps and the lockscreen, styled to match E.me's optical glass Day/Night theme.
 */
class TimetableBriefingActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TARGET_YEAR = "extra_tt_target_year"
        const val EXTRA_TARGET_MONTH = "extra_tt_target_month"
        const val EXTRA_TARGET_DAY = "extra_tt_target_day"
        const val EXTRA_IS_PREVIEW = "extra_tt_is_preview"
        const val EXTRA_NOTIFICATION_ID = "extra_tt_notification_id"
        const val EXTRA_OPEN_TIMETABLE = "extra_open_timetable"
    }

    private var state by mutableStateOf(BriefingUiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreen()

        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
        val year = intent.getIntExtra(EXTRA_TARGET_YEAR, tomorrow.get(Calendar.YEAR))
        val month = intent.getIntExtra(EXTRA_TARGET_MONTH, tomorrow.get(Calendar.MONTH))
        val day = intent.getIntExtra(EXTRA_TARGET_DAY, tomorrow.get(Calendar.DAY_OF_MONTH))

        val app = application as EmeApplication
        loadTomorrowSchedule(app, year, month, day, isPreview)

        setContent {
            val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val isDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            EmeTheme(darkTheme = isDark) {
                BriefingScreen(
                    state = state,
                    onDismiss = {
                        if (notificationId != -1) {
                            runCatching { NotificationManagerCompat.from(this).cancel(notificationId) }
                        }
                        finish()
                    },
                    onOpenTimetable = {
                        if (notificationId != -1) {
                            runCatching { NotificationManagerCompat.from(this).cancel(notificationId) }
                        }
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_OPEN_TIMETABLE, true)
                        }
                        startActivity(openIntent)
                        finish()
                    }
                )
            }
        }
    }

    private fun loadTomorrowSchedule(
        app: EmeApplication,
        year: Int,
        month: Int,
        day: Int,
        isPreview: Boolean
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            val dao = app.database.timetableDao()
            val doc = dao.getActiveDocumentOnce()
            val isoWeekday = WeekCycleEngine.isoDayOfWeek(year, month, day)
            val weekdayName = TimetableWeekdays.labelForIso(isoWeekday)
            val monthName = UzbekDateUtils.monthsFull.getOrNull(month)?.lowercase() ?: ""
            val dateHeader = "$weekdayName, $day-$monthName"

            if (doc == null) {
                state = BriefingUiState(
                    isLoading = false,
                    isPreview = isPreview,
                    dateHeader = dateHeader,
                    lessons = emptyList()
                )
                return@launch
            }

            val weekType = WeekCycleEngine.resolveWeekType(
                anchorMondayEpochDay = doc.anchorMondayEpochDay,
                initialWeekType = doc.parsedInitialWeekType,
                targetYear = year,
                targetMonthZeroBased = month,
                targetDayOfMonth = day
            )
            val all = dao.getEntriesForDocumentOnce(doc.id)
            val filtered = all.filter {
                it.weekdayIso == isoWeekday &&
                    WeekCycleEngine.lessonAppliesToWeek(it.parsedWeekType, weekType)
            }

            state = BriefingUiState(
                isLoading = false,
                isPreview = isPreview,
                dateHeader = dateHeader,
                weekLabel = weekType.label,
                weekType = weekType,
                groupCode = doc.groupCode,
                lessons = filtered
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun BriefingScreen(
    state: BriefingUiState,
    onDismiss: () -> Unit,
    onOpenTimetable: () -> Unit
) {
    val c = EmeThemeTokens.colors
    val firstStart = state.lessons.firstOrNull { it.startTime.isNotBlank() }?.startTime

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Hero Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(6.dp))

                // Week + Group optical glass badge
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.weekLabel.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = c.primaryContainer,
                            border = BorderStroke(
                                1.dp,
                                Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
                            )
                        ) {
                            Text(
                                text = state.weekLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                ),
                                color = c.primaryBright,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                    if (state.groupCode.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = c.glassSurfaceHigh,
                            border = BorderStroke(
                                0.9.dp,
                                Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
                            )
                        ) {
                            Text(
                                text = state.groupCode,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = c.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = if (state.isPreview) "Ko'rib chiqish · Ertangi jadval" else "Ertangi dars jadvali",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = c.textSecondary
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = state.dateHeader,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp
                    ),
                    color = c.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                if (state.lessons.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHECK_CIRCLE,
                                tint = c.primaryBright,
                                size = 16.dp
                            )
                            Text(
                                text = "${state.lessons.size} ta dars",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = c.textPrimary
                            )
                        }
                        if (!firstStart.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.CLOCK,
                                    tint = c.textSecondary,
                                    size = 16.dp
                                )
                                Text(
                                    text = "Birinchi: $firstStart",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Middle Lesson List
            if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Yuklanmoqda...",
                        color = c.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else if (state.lessons.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmeCard(cornerRadius = 28.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(c.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.SUN,
                                    tint = c.primaryBright,
                                    size = 30.dp
                                )
                            }
                            Text(
                                text = "Ertaga dars yo'q",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                text = "Dam olish kuningiz maroqli o'tsin!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.lessons, key = { it.id }) { lesson ->
                        BriefingLessonCard(lesson = lesson)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("briefing_dismiss_button")
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CHECK,
                        tint = Color.White,
                        size = 20.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Tushundim",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    )
                }

                OutlinedButton(
                    onClick = onOpenTimetable,
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = c.glassSurface,
                        contentColor = c.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("briefing_open_timetable_button")
                ) {
                    EmeAnimatedIcon(
                        kind = EmeIconKind.CALENDAR,
                        tint = c.textPrimary,
                        size = 18.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Jadvalni ochish",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun BriefingLessonCard(lesson: TimetableEntryEntity) {
    val c = EmeThemeTokens.colors
    val isFractionLesson = lesson.parsedWeekType == WeekType.SURAT || lesson.parsedWeekType == WeekType.MAXRAJ

    EmeCard(cornerRadius = 24.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left Time Rail
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = lesson.startTime.ifBlank { "${lesson.periodNumber}-para" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    color = c.primaryBright
                )
                if (lesson.endTime.isNotBlank()) {
                    Text(
                        text = lesson.endTime,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = c.textTertiary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = CircleShape,
                    color = c.glassSurfaceInner
                ) {
                    Text(
                        text = "${lesson.periodNumber}-para",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            // Subtle vertical glass accent line
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(54.dp)
                    .clip(CircleShape)
                    .background(
                        if (lesson.isSpecialEvent) c.warning
                        else if (isFractionLesson) c.primaryBright
                        else c.hairline
                    )
            )

            // Right Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (lesson.isSpecialEvent) {
                        EmeAnimatedIcon(
                            kind = EmeIconKind.STAR,
                            contentDescription = "Maxsus dars",
                            tint = c.warning,
                            size = 16.dp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text(
                        text = lesson.subject,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp
                        ),
                        color = c.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Meta chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (lesson.lessonType.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = c.badgePillBg
                        ) {
                            Text(
                                text = lesson.lessonType,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = c.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (isFractionLesson) {
                        Surface(
                            shape = CircleShape,
                            color = c.primaryContainer
                        ) {
                            Text(
                                text = if (lesson.parsedWeekType == WeekType.SURAT) "Surat" else "Maxraj",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = c.primaryBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (lesson.classroom.isNotBlank() || lesson.teacher.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (lesson.classroom.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.LOCATION,
                                    tint = c.textTertiary,
                                    size = 14.dp
                                )
                                Text(
                                    text = lesson.classroom,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (lesson.teacher.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.PERSON,
                                    tint = c.textTertiary,
                                    size = 14.dp
                                )
                                Text(
                                    text = lesson.teacher,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
