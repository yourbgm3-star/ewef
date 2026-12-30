package com.example.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FocusSessionEntity
import com.example.data.LectureEntity
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.ReminderEntity
import com.example.data.ThemeMode
import com.example.data.TimetableEntryEntity
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.components.GlassCircleButton
import com.example.ui.theme.EmeThemeTokens

@Composable
fun DashboardScreen(
    isDark: Boolean,
    nowMillis: Long,
    reminders: List<ReminderEntity>,
    focusSessions: List<FocusSessionEntity>,
    lectures: List<LectureEntity>,
    libraryCategories: List<LibraryCategorySummary>,
    libraryItems: List<LibraryItemEntity>,
    timetableEntries: List<TimetableEntryEntity>,
    onToggleTheme: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    var selectedPeriod by remember { mutableStateOf(DashboardPeriod.WEEK) }

    val snapshot = remember(
        selectedPeriod,
        nowMillis / 60_000L,
        reminders,
        focusSessions,
        lectures,
        libraryCategories,
        libraryItems,
        timetableEntries
    ) {
        DashboardStatsCalculator.calculate(
            period = selectedPeriod,
            nowMillis = nowMillis,
            reminders = reminders,
            focusSessions = focusSessions,
            lectures = lectures,
            categories = libraryCategories,
            libraryItems = libraryItems,
            timetableEntries = timetableEntries
        )
    }

    val screenBg = if (c.isDark) c.bgBase else Color(0xFFF5F7FA)

    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isWide = maxWidth >= 600.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Header with Back, Title, Subtitle & Dark/Light toggle
                item(key = "dash_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassCircleButton(
                            iconKind = EmeIconKind.CHEVRON_LEFT,
                            contentDescription = "Orqaga",
                            onClick = onBack,
                            testTag = "dashboard_back_button"
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "e.me",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 26.sp,
                                    letterSpacing = (-0.6).sp
                                ),
                                color = c.textPrimary
                            )
                            Text(
                                text = "Statistika va Samaradorlik",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary
                            )
                        }
                        GlassCircleButton(
                            iconKind = if (isDark) EmeIconKind.SUN else EmeIconKind.MOON,
                            contentDescription = if (isDark) "Kunduzgi rejim" else "Tungi rejim",
                            onClick = {
                                onToggleTheme(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                            },
                            tint = if (isDark) Color(0xFFFBBF24) else DashboardColors.Focus,
                            testTag = "dashboard_theme_toggle"
                        )
                    }
                }

                // Time Filter Segmented Control
                item(key = "dash_period_filter") {
                    EmeSegmentedControl(
                        options = DashboardPeriod.entries.map { it.label },
                        selectedIndex = DashboardPeriod.entries.indexOf(selectedPeriod),
                        onSelect = { idx ->
                            selectedPeriod = DashboardPeriod.entries[idx]
                        },
                        testTagPrefix = "dashboard_period"
                    )
                }

                // 2. Smart Insight Banner
                item(key = "dash_insight") {
                    BentoCard(
                        containerColor = if (c.isDark) {
                            DashboardColors.Focus.copy(alpha = 0.14f)
                        } else {
                            Color(0xFFEFF6FF)
                        },
                        borderColor = DashboardColors.Focus.copy(alpha = if (c.isDark) 0.35f else 0.22f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            EmeAnimatedIconBadge(
                                kind = EmeIconKind.STAR,
                                backgroundColor = DashboardColors.Focus,
                                badgeSize = 36.dp,
                                iconSize = 18.dp
                            )
                            AnimatedContent(
                                targetState = snapshot.smartInsight,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "insight_text",
                                modifier = Modifier.weight(1f)
                            ) { text ->
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 19.sp
                                    ),
                                    color = c.textPrimary
                                )
                            }
                        }
                    }
                }

                // 3. Top KPI Cards (3-column Bento row)
                item(key = "dash_kpis") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Total Active Time
                        BentoCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Umumiy faollik",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = DashboardStatsCalculator.formatDurationUz(snapshot.totalActiveMinutes),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = c.textPrimary,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(6.dp))
                                val delta = snapshot.activeDeltaPercent
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        delta == null -> c.glassSurfaceInner
                                        delta >= 0 -> DashboardColors.Library.copy(alpha = 0.16f)
                                        else -> c.dangerSoft
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            delta == null -> selectedPeriod.label
                                            delta >= 0 -> "+$delta%"
                                            else -> "$delta%"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = when {
                                            delta == null -> c.textSecondary
                                            delta >= 0 -> DashboardColors.Library
                                            else -> c.danger
                                        },
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        // Completion Rate
                        BentoCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Bajarilish",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "${snapshot.completionRatePercent}%",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = c.textPrimary,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { (snapshot.completionRatePercent / 100f).coerceIn(0f, 1f) },
                                    color = DashboardColors.Notes,
                                    trackColor = if (c.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }

                        // Active Streak
                        BentoCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Faol zanjir",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "${snapshot.streakDays} kun",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = c.textPrimary,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DashboardColors.Schedule.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = if (snapshot.streakDays > 0) "Faol" else "Boshlang",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = DashboardColors.Schedule,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Main Visualization Section (asymmetric 2-col on wide, stacked on compact)
                item(key = "dash_charts") {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ActivityChartCard(
                                buckets = snapshot.buckets,
                                period = selectedPeriod,
                                modifier = Modifier.weight(1.45f)
                            )
                            DistributionChartCard(
                                snapshot = snapshot,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ActivityChartCard(buckets = snapshot.buckets, period = selectedPeriod)
                            DistributionChartCard(snapshot = snapshot)
                        }
                    }
                }

                // 5. Module-Specific Bento Cards (5 individual cards)
                item(key = "dash_modules_title") {
                    Text(
                        text = "Bo'limlar bo'yicha",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary,
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                    )
                }

                item(key = "dash_modules_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Row 1: Focus + Eslatmalar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Focus Mode Card
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ModuleCardHeader(
                                        title = "Focus rejimi",
                                        iconKind = EmeIconKind.FOCUS_TIMER,
                                        color = DashboardColors.Focus
                                    )
                                    Text(
                                        text = DashboardStatsCalculator.formatDurationUz(snapshot.focusMinutes),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 22.sp
                                        ),
                                        color = c.textPrimary
                                    )
                                    FocusMiniSparkline(
                                        values = snapshot.focusSparkline,
                                        color = DashboardColors.Focus
                                    )
                                    Text(
                                        text = "Eng samarali: ${snapshot.peakFocusRange}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Notes / To-Do Card
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ModuleCardHeader(
                                        title = "Eslatmalar",
                                        iconKind = EmeIconKind.CHECK_CIRCLE,
                                        color = DashboardColors.Notes
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        BentoProgressRing(
                                            progress = snapshot.completionRatePercent / 100f,
                                            color = DashboardColors.Notes,
                                            label = "${snapshot.completionRatePercent}%"
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = "${snapshot.completedReminders} / ${snapshot.totalReminders}",
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 19.sp
                                                ),
                                                color = c.textPrimary
                                            )
                                            Text(
                                                text = "Bajarildi",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.textSecondary
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (snapshot.totalReminders == 0) {
                                            "Bu davrda eslatma yo'q"
                                        } else {
                                            "Bajarildi: ${snapshot.completedReminders} / ${snapshot.totalReminders}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Row 2: Ma'ruza yozish + Kutubxona
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Lecture Recording Card
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ModuleCardHeader(
                                        title = "Ma'ruza",
                                        iconKind = EmeIconKind.LECTURE_MIC,
                                        color = DashboardColors.Lecture
                                    )
                                    Text(
                                        text = "${snapshot.lectureCount} ta ma'ruza",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp
                                        ),
                                        color = c.textPrimary
                                    )
                                    Text(
                                        text = DashboardStatsCalculator.formatHoursOrMinutesUz(snapshot.lectureMinutes),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = DashboardColors.Lecture
                                    )
                                }
                            }

                            // Library Card
                            BentoCard(modifier = Modifier.weight(1f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ModuleCardHeader(
                                        title = "Kutubxona",
                                        iconKind = EmeIconKind.LIBRARY,
                                        color = DashboardColors.Library
                                    )
                                    Text(
                                        text = "${snapshot.libraryItemCount} ta material",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp
                                        ),
                                        color = c.textPrimary
                                    )
                                    Text(
                                        text = "${snapshot.libraryCategoryCount} kategoriya · ${snapshot.libraryPhotoCount} rasm",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DashboardColors.Library,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Row 3: Dars jadvali (full-width card with progress bar)
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ModuleCardHeader(
                                        title = "Dars jadvali",
                                        iconKind = EmeIconKind.CALENDAR,
                                        color = DashboardColors.Schedule
                                    )
                                    Text(
                                        text = if (snapshot.timetableTotalCount == 0) {
                                            "Jadval yuklanmagan"
                                        } else {
                                            "${snapshot.timetableCompletedCount} / ${snapshot.timetableTotalCount} dars"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = DashboardColors.Schedule
                                    )
                                }
                                val schedProgress = if (snapshot.timetableTotalCount == 0) 0f else {
                                    (snapshot.timetableCompletedCount.toFloat() / snapshot.timetableTotalCount).coerceIn(0f, 1f)
                                }
                                LinearProgressIndicator(
                                    progress = { schedProgress },
                                    color = DashboardColors.Schedule,
                                    trackColor = if (c.isDark) Color.White.copy(alpha = 0.10f) else DashboardColors.Schedule.copy(alpha = 0.15f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    text = if (snapshot.timetableTotalCount == 0) {
                                        "Kalendar → Jadval bo'limida dars jadvalingizni qo'shing"
                                    } else {
                                        "O'tilgan: ${snapshot.timetableCompletedCount} / ${snapshot.timetableTotalCount} dars"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityChartCard(
    buckets: List<DashboardActivityBucket>,
    period: DashboardPeriod,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    BentoCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kunlik faollik",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Text(
                    text = period.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary
                )
            }
            Spacer(Modifier.height(12.dp))
            StackedActivityBarChart(buckets = buckets)
        }
    }
}

@Composable
private fun DistributionChartCard(
    snapshot: DashboardSnapshot,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    BentoCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Taqsimot",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary
            )
            Spacer(Modifier.height(12.dp))
            ModuleDonutChart(
                shares = snapshot.shares,
                centerValue = DashboardStatsCalculator.formatDurationUz(snapshot.totalActiveMinutes),
                centerLabel = "Faol vaqt"
            )
        }
    }
}

@Composable
private fun ModuleCardHeader(
    title: String,
    iconKind: EmeIconKind,
    color: Color
) {
    val c = EmeThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EmeAnimatedIconBadge(
            kind = iconKind,
            backgroundColor = color,
            badgeSize = 30.dp,
            iconSize = 16.dp
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            ),
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BentoCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit
) {
    val c = EmeThemeTokens.colors
    val shape = RoundedCornerShape(20.dp)
    val bg = containerColor ?: if (c.isDark) c.glassSurface else Color.White
    val border = borderColor ?: if (c.isDark) c.glassRimTop.copy(alpha = 0.25f) else Color(0xFFE5E7EB)
    Surface(
        modifier = modifier
            .shadow(
                elevation = if (c.isDark) 0.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            ),
        shape = shape,
        color = bg,
        border = BorderStroke(0.9.dp, border)
    ) {
        content()
    }
}
