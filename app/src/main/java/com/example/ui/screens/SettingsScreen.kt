package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.RingtoneOption
import com.example.data.ThemeMode
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeThemeGlassToggle
import com.example.ui.components.EmeToggleSwitch
import com.example.ui.components.LiquidGlassQuietHoursDialog
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.PermissionStatus
import com.example.util.UzbekDateUtils

@Composable
fun SettingsScreen(
    settings: AppSettings,
    permissionStatus: PermissionStatus,
    playingAudioId: String?,
    isRingtoneExpanded: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onQuietRangeChanged: (Int, Int, Int, Int) -> Unit,
    onToggleSilentDuringClass: (Boolean) -> Unit,
    onToggleRingtoneExpanded: () -> Unit,
    onSelectRingtone: (RingtoneOption) -> Unit,
    onBatterySettingsClick: () -> Unit,
    onAlarmPermissionClick: () -> Unit,
    onNotificationPermissionClick: () -> Unit = onAlarmPermissionClick,
    onExactAlarmPermissionClick: () -> Unit = onAlarmPermissionClick,
    onOverlayPermissionClick: () -> Unit,
    onFullScreenPermissionClick: () -> Unit,
    onDiagnosticsClick: () -> Unit,
    diagnosticsWarningCount: Int = 0,
    focusDndEnabled: Boolean = false,
    focusDndGranted: Boolean = false,
    onToggleFocusDnd: (Boolean) -> Unit = {},
    onOpenDndSettings: () -> Unit = {},
    lectureMicGranted: Boolean = false,
    lectureStorageGranted: Boolean = false,
    onRequestLecturePermissions: () -> Unit = {},
    onPreviewCurrentAudio: () -> Unit,
    onTestSignalClick: () -> Unit,
    onTelegramClick: () -> Unit,
    isSharingApp: Boolean = false,
    onShareAppClick: () -> Unit = {},
    profileDisplayName: String = "",
    profileUsername: String = "",
    profileAvatarUrl: String = "",
    profileAvatarLocalPath: String = "",
    profileAvatarUpdatedAt: Long = 0L,
    isProfileSignedIn: Boolean = false,
    onOpenProfileClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    var showQuietRangeDialog by remember { mutableStateOf(false) }

    val selectedRingtone = settings.selectedRingtone

    val ringtoneChevronRotation by animateFloatAsState(
        targetValue = if (isRingtoneExpanded) 90f else 0f,
        label = "ringtone_chevron"
    )

    val readinessGrantedCount = remember(
        permissionStatus.notificationsEnabled,
        permissionStatus.exactAlarmAllowed,
        permissionStatus.overlayAllowed,
        permissionStatus.fullScreenIntentAllowed
    ) {
        listOf(
            permissionStatus.notificationsEnabled,
            permissionStatus.exactAlarmAllowed,
            permissionStatus.overlayAllowed,
            permissionStatus.fullScreenIntentAllowed
        ).count { it }
    }

    val lastTestSummary = remember(
        settings.lastTestTimestamp,
        settings.lastTestSuccess,
        settings.lastTestMode
    ) {
        val ts = settings.lastTestTimestamp
        if (ts == null || ts <= 0L) {
            ""
        } else {
            val stateLabel = if (settings.lastTestSuccess) "Tayyor" else "Xatolik"
            val modePart = if (settings.lastTestMode.isNotBlank()) " · ${settings.lastTestMode}" else ""
            "$stateLabel (${UzbekDateUtils.formatTime(ts)})$modePart"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.8).sp
                        ),
                        color = c.textPrimary
                    )
                    StatusPill(
                        label = if (readinessGrantedCount == 4) "Barchasi tayyor" else "$readinessGrantedCount/4 tayyor",
                        color = if (readinessGrantedCount == 4) c.success else c.warning,
                        softBg = if (readinessGrantedCount == 4) c.successSoft else c.warningSoft
                    )
                }
            }

            // 0. PROFIL (Google Sign-In & Profile Settings)
            item { CompactSectionLabel(stringResource(R.string.section_profile)) }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 66.dp)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenProfileClick()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("row_profile_settings"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isProfileSignedIn) {
                            com.example.ui.profile.ProfileAvatarImage(
                                avatarUrl = profileAvatarUrl,
                                localPath = profileAvatarLocalPath,
                                displayName = profileDisplayName.ifBlank { "E.me" },
                                palette = com.example.ui.profile.profilePalette(c.isDark),
                                size = 44.dp,
                                cacheKeySeed = profileAvatarUpdatedAt
                            )
                        } else {
                            EmeAnimatedIconBadge(
                                kind = EmeIconKind.PERSON,
                                backgroundColor = Color(0xFF3B82F6),
                                iconTint = Color.White,
                                badgeSize = 42.dp,
                                iconSize = 20.dp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isProfileSignedIn && profileDisplayName.isNotBlank()) {
                                    profileDisplayName
                                } else {
                                    stringResource(R.string.profile_entry_title)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp
                                ),
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isProfileSignedIn) {
                                    if (profileUsername.isNotBlank()) "@$profileUsername" else "Profilni tahrirlash"
                                } else {
                                    stringResource(R.string.profile_entry_signed_out)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = if (isProfileSignedIn && profileUsername.isNotBlank()) c.primaryBright else c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        EmeAnimatedIcon(
                            kind = EmeIconKind.CHEVRON_RIGHT,
                            tint = c.textTertiary,
                            size = 16.dp
                        )
                    }
                }
            }

            // 1. KO'RINISH (Theme Mode)
            item { CompactSectionLabel(stringResource(R.string.section_appearance)) }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmeAnimatedIconBadge(
                                kind = if (c.isDark) EmeIconKind.MOON else EmeIconKind.SUN,
                                backgroundColor = if (c.isDark) c.primary else Color(0xFF0A1020),
                                iconTint = Color.White,
                                badgeSize = 34.dp,
                                iconSize = 18.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setting_theme),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = when (settings.themeMode) {
                                        ThemeMode.LIGHT -> "Yorug' oq va ko'k"
                                        ThemeMode.DARK -> "To'q qora va ko'k"
                                        ThemeMode.SYSTEM -> "Tizimga mos"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = c.textSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            EmeThemeGlassToggle(
                                isDark = c.isDark,
                                onToggle = { wantDark ->
                                    onSelectThemeMode(if (wantDark) ThemeMode.DARK else ThemeMode.LIGHT)
                                }
                            )
                        }
                    }
                }
            }

            // 2. OVOZ VA VAQT (Quiet Hours, Silent During Class [default OFF], Ringtone picker)
            item { CompactSectionLabel(stringResource(R.string.section_sound_time)) }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Quiet hours toggle
                        SettingsToggleRow(
                            iconKind = EmeIconKind.MOON,
                            badgeColor = Color(0xFF1E3A8A),
                            title = stringResource(R.string.setting_quiet_hours),
                            subtitle = if (settings.quietHoursEnabled) {
                                "Tungi osoyishtalik"
                            } else {
                                "O'chirilgan"
                            },
                            checked = settings.quietHoursEnabled,
                            onCheckedChange = onToggleQuietHours,
                            testTag = "switch_quiet_hours"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Quiet hours range
                        SettingsActionRow(
                            iconKind = EmeIconKind.CLOCK,
                            badgeColor = c.primary,
                            title = stringResource(R.string.setting_time_range),
                            trailingText = settings.quietRangeFormatted,
                            trailingColor = if (settings.quietHoursEnabled) c.primaryBright else c.textSecondary,
                            onClick = { showQuietRangeDialog = true },
                            testTag = "row_quiet_range"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Silent during class toggle (default OFF — ringtone mode active)
                        SettingsToggleRow(
                            iconKind = if (settings.silentDuringClass) EmeIconKind.BELL_OFF else EmeIconKind.BELL,
                            badgeColor = if (settings.silentDuringClass) c.warning else c.primary,
                            title = stringResource(R.string.setting_silent_class),
                            subtitle = if (settings.silentDuringClass) {
                                "Darsda ovozsiz rejim faol"
                            } else {
                                "Odatiy rington rejimi faol"
                            },
                            checked = settings.silentDuringClass,
                            onCheckedChange = onToggleSilentDuringClass,
                            testTag = "switch_silent_class"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Collapsible Ringtone selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleRingtoneExpanded()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("row_ringtone_header"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmeAnimatedIconBadge(
                                kind = if (playingAudioId != null) EmeIconKind.WAVEFORM else EmeIconKind.MUSIC,
                                backgroundColor = c.primary,
                                iconTint = Color.White,
                                badgeSize = 34.dp,
                                iconSize = 18.dp,
                                active = playingAudioId != null || !settings.silentDuringClass
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setting_ringtone),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.5.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = selectedRingtone.displayName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = c.primaryBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (playingAudioId != null) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.WAVEFORM,
                                    tint = c.primaryBright,
                                    size = 18.dp
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHEVRON_RIGHT,
                                tint = c.textTertiary,
                                size = 16.dp,
                                modifier = Modifier.rotate(ringtoneChevronRotation)
                            )
                        }

                        AnimatedVisibility(
                            visible = isRingtoneExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RingtoneOption.entries.forEach { ringtone ->
                                    val isSelected = ringtone == settings.selectedRingtone
                                    val isPlaying = playingAudioId == ringtone.id
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) c.primaryContainer else c.glassSurfaceInner,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.dp else 0.6.dp,
                                            color = if (isSelected) c.primaryBorder else c.hairline
                                        ),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectRingtone(ringtone)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("ringtone_option_${ringtone.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            EmeAnimatedIcon(
                                                kind = if (isPlaying) EmeIconKind.WAVEFORM else EmeIconKind.SOUND,
                                                tint = if (isSelected) c.primaryBright else c.textSecondary,
                                                size = 18.dp,
                                                active = isPlaying
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = ringtone.displayName,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 14.5.sp
                                                ),
                                                color = if (isSelected) c.primaryBright else c.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSelected) {
                                                EmeAnimatedIcon(
                                                    kind = EmeIconKind.CHECK_CIRCLE,
                                                    tint = c.primaryBright,
                                                    size = 19.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. DARS VA DIQQAT (Focus DND + Lecture Mic/Storage Readiness)
            item { CompactSectionLabel("Dars va Diqqat") }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsToggleRow(
                            iconKind = EmeIconKind.FOCUS_TIMER,
                            badgeColor = Color(0xFF0B1F4D),
                            title = "Fokus payti DND rejimi",
                            subtitle = if (!focusDndGranted) {
                                "Bezovta qilmaslik ruxsati kerak"
                            } else if (focusDndEnabled) {
                                "Bildirishnomalar fokusda kamayadi"
                            } else {
                                "O'chirilgan"
                            },
                            checked = focusDndEnabled && focusDndGranted,
                            onCheckedChange = { enabled ->
                                if (!focusDndGranted) {
                                    onOpenDndSettings()
                                } else {
                                    onToggleFocusDnd(enabled)
                                }
                            },
                            testTag = "switch_focus_dnd"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        val lectureReady = lectureMicGranted && lectureStorageGranted
                        SettingsActionRow(
                            iconKind = EmeIconKind.LECTURE_MIC,
                            badgeColor = if (lectureReady) c.success else c.warning,
                            title = "Ma'ruza mikrofoni va xotira",
                            subtitle = if (lectureReady) {
                                "Tayyor"
                            } else {
                                "Mikrofon yoki xotira ruxsati kerak"
                            },
                            trailingPillText = if (lectureReady) "Tayyor" else "Ruxsat",
                            trailingPillColor = if (lectureReady) c.success else c.warning,
                            trailingPillBg = if (lectureReady) c.successSoft else c.warningSoft,
                            onClick = onRequestLecturePermissions,
                            testTag = "row_lecture_permissions"
                        )
                    }
                }
            }

            // 4. ISHONCHLILIK VA RUXSATLAR (Every permission separated + clearly verifiable)
            item { CompactSectionLabel(stringResource(R.string.section_reliability)) }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Notifications permission (separate row)
                        SettingsActionRow(
                            iconKind = EmeIconKind.BELL,
                            badgeColor = if (permissionStatus.notificationsEnabled) c.success else c.warning,
                            title = "Bildirishnomalar",
                            subtitle = if (permissionStatus.notificationsEnabled) "Yoqilgan" else "Ruxsat berish kerak",
                            trailingPillText = if (permissionStatus.notificationsEnabled) "Yoqilgan" else "Ruxsat",
                            trailingPillColor = if (permissionStatus.notificationsEnabled) c.success else c.warning,
                            trailingPillBg = if (permissionStatus.notificationsEnabled) c.successSoft else c.warningSoft,
                            onClick = onNotificationPermissionClick,
                            testTag = "row_notification_permission"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Exact alarm permission (separate row, keeping legacy testTag)
                        SettingsActionRow(
                            iconKind = EmeIconKind.ALARM,
                            badgeColor = if (permissionStatus.exactAlarmAllowed) c.success else c.warning,
                            title = "Aniq budilnik",
                            subtitle = if (permissionStatus.exactAlarmAllowed) "Faol · O'z vaqtida" else "Ruxsat berish kerak",
                            trailingPillText = if (permissionStatus.exactAlarmAllowed) "Faol" else "Sozlash",
                            trailingPillColor = if (permissionStatus.exactAlarmAllowed) c.success else c.warning,
                            trailingPillBg = if (permissionStatus.exactAlarmAllowed) c.successSoft else c.warningSoft,
                            onClick = onExactAlarmPermissionClick,
                            testTag = "row_alarm_permission"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Overlay permission
                        SettingsActionRow(
                            iconKind = EmeIconKind.LAYERS,
                            badgeColor = if (permissionStatus.overlayAllowed) c.success else c.warning,
                            title = stringResource(R.string.setting_overlay_perm),
                            subtitle = if (permissionStatus.overlayAllowed) "Yoqilgan" else "To'liq ekran uchun kerak",
                            trailingPillText = if (permissionStatus.overlayAllowed) "Yoqilgan" else "Yoqish",
                            trailingPillColor = if (permissionStatus.overlayAllowed) c.success else c.warning,
                            trailingPillBg = if (permissionStatus.overlayAllowed) c.successSoft else c.warningSoft,
                            onClick = onOverlayPermissionClick,
                            testTag = "row_overlay_permission"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Full-screen intent permission
                        SettingsActionRow(
                            iconKind = EmeIconKind.EXPAND,
                            badgeColor = if (permissionStatus.fullScreenIntentAllowed) c.success else c.warning,
                            title = stringResource(R.string.setting_fullscreen_perm),
                            subtitle = if (permissionStatus.fullScreenIntentAllowed) "Qulf ekranida ochiladi" else "Sozlash kerak",
                            trailingPillText = if (permissionStatus.fullScreenIntentAllowed) "Faol" else "Sozlash",
                            trailingPillColor = if (permissionStatus.fullScreenIntentAllowed) c.success else c.warning,
                            trailingPillBg = if (permissionStatus.fullScreenIntentAllowed) c.successSoft else c.warningSoft,
                            onClick = onFullScreenPermissionClick,
                            testTag = "row_fullscreen_permission"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Battery optimization
                        SettingsActionRow(
                            iconKind = EmeIconKind.BOLT,
                            badgeColor = if (permissionStatus.batteryUnrestricted) c.success else c.warning,
                            title = stringResource(R.string.setting_battery),
                            subtitle = if (permissionStatus.batteryUnrestricted) "Cheklovsiz ishlaydi" else "Tejamkorlikni o'chiring",
                            trailingPillText = if (permissionStatus.batteryUnrestricted) "Tayyor" else "Sozlash",
                            trailingPillColor = if (permissionStatus.batteryUnrestricted) c.success else c.warning,
                            trailingPillBg = if (permissionStatus.batteryUnrestricted) c.successSoft else c.warningSoft,
                            onClick = onBatterySettingsClick,
                            testTag = "row_battery_optimization"
                        )

                        HorizontalDivider(
                            color = c.hairline,
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(start = 60.dp)
                        )

                        // Diagnostics
                        SettingsActionRow(
                            iconKind = EmeIconKind.DIAGNOSTICS,
                            badgeColor = if (diagnosticsWarningCount == 0) c.primary else c.warning,
                            title = "Diagnostika va tiklash",
                            subtitle = if (diagnosticsWarningCount == 0) {
                                "Barcha budilniklar tekshirilgan"
                            } else {
                                "$diagnosticsWarningCount ta signalni qayta tiklash"
                            },
                            trailingPillText = if (diagnosticsWarningCount == 0) "OK" else "$diagnosticsWarningCount",
                            trailingPillColor = if (diagnosticsWarningCount == 0) c.primaryBright else c.warning,
                            trailingPillBg = if (diagnosticsWarningCount == 0) c.primaryContainer else c.warningSoft,
                            onClick = onDiagnosticsClick,
                            testTag = "row_diagnostics"
                        )
                    }
                }
            }

            // 5. TEKSHIRISH VA ALOQA (Compact test panel + contact)
            item { CompactSectionLabel("Tekshirish va aloqa") }
            item {
                EmeCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EmeAnimatedIconBadge(
                                kind = if (playingAudioId != null) EmeIconKind.STOP else EmeIconKind.SOUND,
                                backgroundColor = if (playingAudioId != null) c.danger else c.primary,
                                iconTint = Color.White,
                                badgeSize = 34.dp,
                                iconSize = 18.dp,
                                active = playingAudioId != null
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.section_test_signal),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = if (lastTestSummary.isNotBlank()) {
                                        lastTestSummary
                                    } else {
                                        "Ovoz va bildirishnomani sinash"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = if (lastTestSummary.isNotBlank() && settings.lastTestSuccess) c.success else c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = c.glassSurfaceInner,
                                border = BorderStroke(0.8.dp, c.hairline),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPreviewCurrentAudio()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("button_preview_audio")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    EmeAnimatedIcon(
                                        kind = if (playingAudioId != null) EmeIconKind.STOP else EmeIconKind.PLAY,
                                        tint = if (playingAudioId != null) c.danger else c.textPrimary,
                                        size = 16.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (playingAudioId != null) "To'xtatish" else "Eshitish",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp
                                        ),
                                        color = if (playingAudioId != null) c.danger else c.textPrimary
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTestSignalClick()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(48.dp)
                                    .testTag("button_test_signal")
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.BELL,
                                    tint = Color.White,
                                    size = 17.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_test_signal),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        HorizontalDivider(color = c.hairline, thickness = 0.7.dp)

                        // Telegram Contact Row inside the same compact card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onTelegramClick)
                                .padding(horizontal = 4.dp, vertical = 7.dp)
                                .testTag("row_contact_telegram"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmeAnimatedIconBadge(
                                kind = EmeIconKind.SEND,
                                backgroundColor = Color(0xFF0A1020),
                                iconTint = Color.White,
                                badgeSize = 34.dp,
                                iconSize = 17.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.contact_telegram),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "Savol va takliflar uchun",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = c.textSecondary
                                )
                            }
                            EmeAnimatedIcon(
                                kind = EmeIconKind.CHEVRON_RIGHT,
                                tint = c.textTertiary,
                                size = 16.dp
                            )
                        }

                        HorizontalDivider(color = c.hairline, thickness = 0.7.dp)

                        // Clean APK Share Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isSharingApp) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShareAppClick()
                                }
                                .padding(horizontal = 4.dp, vertical = 7.dp)
                                .testTag("row_share_app"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmeAnimatedIconBadge(
                                kind = EmeIconKind.SHARE,
                                backgroundColor = c.primary,
                                iconTint = Color.White,
                                badgeSize = 34.dp,
                                iconSize = 17.dp,
                                active = !isSharingApp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.share_app_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = if (isSharingApp) {
                                        stringResource(R.string.share_app_preparing)
                                    } else {
                                        stringResource(R.string.share_app_subtitle)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSharingApp) {
                                CircularProgressIndicator(
                                    color = c.primaryBright,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.CHEVRON_RIGHT,
                                    tint = c.textTertiary,
                                    size = 16.dp
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.footer_text),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                )
            }
        }
    }

    if (showQuietRangeDialog) {
        LiquidGlassQuietHoursDialog(
            initialStartHour = settings.quietStartHour,
            initialStartMinute = settings.quietStartMinute,
            initialEndHour = settings.quietEndHour,
            initialEndMinute = settings.quietEndMinute,
            onDismiss = { showQuietRangeDialog = false },
            onSave = { sh, sm, eh, em ->
                onQuietRangeChanged(sh, sm, eh, em)
                showQuietRangeDialog = false
            }
        )
    }
}

@Composable
private fun CompactSectionLabel(title: String) {
    val c = EmeThemeTokens.colors
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            letterSpacing = 0.8.sp
        ),
        color = c.primaryBright,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun SettingsToggleRow(
    iconKind: EmeIconKind,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val c = EmeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmeAnimatedIconBadge(
            kind = iconKind,
            backgroundColor = badgeColor,
            iconTint = Color.White,
            badgeSize = 34.dp,
            iconSize = 18.dp,
            active = checked
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp
                ),
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        EmeToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            testTag = testTag
        )
    }
}

@Composable
private fun SettingsActionRow(
    iconKind: EmeIconKind,
    badgeColor: Color,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    trailingColor: Color? = null,
    trailingPillText: String? = null,
    trailingPillColor: Color? = null,
    trailingPillBg: Color? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val c = EmeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmeAnimatedIconBadge(
            kind = iconKind,
            backgroundColor = badgeColor,
            iconTint = Color.White,
            badgeSize = 34.dp,
            iconSize = 18.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp
                ),
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailingPillText != null && trailingPillColor != null && trailingPillBg != null) {
            StatusPill(
                label = trailingPillText,
                color = trailingPillColor,
                softBg = trailingPillBg
            )
            Spacer(Modifier.width(6.dp))
        } else if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = trailingColor ?: c.textSecondary
            )
            Spacer(Modifier.width(6.dp))
        }
        EmeAnimatedIcon(
            kind = EmeIconKind.CHEVRON_RIGHT,
            tint = c.textTertiary,
            size = 15.dp
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    color: Color,
    softBg: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(softBg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = color,
            maxLines = 1
        )
    }
}
