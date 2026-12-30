package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.AlarmReceiver
import com.example.alarm.ReminderRecoveryManager
import com.example.data.AppSettings
import com.example.data.ReminderEntity
import com.example.data.SchedulingStatus
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.PermissionStatus
import com.example.util.UzbekDateUtils

@Composable
fun DiagnosticsScreen(
    settings: AppSettings,
    reminders: List<ReminderEntity>,
    registeredAlarmIds: Set<Long>,
    permissionStatus: PermissionStatus,
    isRecovering: Boolean,
    nowMillis: Long,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRunRecovery: () -> Unit,
    onRetryReminder: (ReminderEntity) -> Unit,
    onToggleEnabled: (ReminderEntity) -> Unit,
    onOpenReminder: (ReminderEntity) -> Unit,
    onNotificationPermissionClick: () -> Unit,
    onExactAlarmPermissionClick: () -> Unit,
    onBatterySettingsClick: () -> Unit,
    onOverlayPermissionClick: () -> Unit,
    onFullScreenPermissionClick: () -> Unit
) {
    val c = EmeThemeTokens.colors
    BackHandler(onBack = onBack)

    val activeFuture = reminders.filter { !it.isCompleted && it.isEnabled && it.triggerTimeMillis > nowMillis }
    val pastDue = reminders.filter { !it.isCompleted && it.isEnabled && it.triggerTimeMillis <= nowMillis }
    val disabledList = reminders.filter { !it.isCompleted && !it.isEnabled }
    val unregisteredActive = activeFuture.filter { it.id !in registeredAlarmIds }
    val nextReminder = activeFuture.minByOrNull { it.triggerTimeMillis }
    val issueOrActiveList = (unregisteredActive + pastDue + activeFuture.filter { it.id in registeredAlarmIds })
        .distinctBy { it.id }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassCircleButton(
                    iconKind = EmeIconKind.CHEVRON_LEFT,
                    contentDescription = "Orqaga",
                    onClick = onBack,
                    testTag = "diagnostics_back_button"
                )
                Text(
                    text = stringResource(R.string.diag_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = c.textPrimary
                )
                GlassCircleButton(
                    iconKind = EmeIconKind.REFRESH,
                    contentDescription = "Yangilash",
                    onClick = onRefresh,
                    testTag = "diagnostics_refresh_button"
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Status Hero Banner
                item {
                    val hasIssues = unregisteredActive.isNotEmpty() ||
                        !permissionStatus.notificationsEnabled ||
                        !permissionStatus.exactAlarmAllowed
                    val bannerColor = if (hasIssues) c.warningSoft else c.successSoft
                    val accentColor = if (hasIssues) c.amber else c.success

                    EmeCard(
                        cornerRadius = 24.dp,
                        containerColor = bannerColor,
                        borderColor = accentColor.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmeAnimatedIcon(
                                kind = if (hasIssues) EmeIconKind.WARNING else EmeIconKind.CHECK_CIRCLE,
                                contentDescription = null,
                                tint = accentColor,
                                size = 30.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasIssues) {
                                        "Tekshirish talab etiladi"
                                    } else {
                                        "Tizim to'liq ishonchli"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    ),
                                    color = c.textPrimary
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        !permissionStatus.notificationsEnabled ->
                                            "Bildirishnoma ruxsati o'chirilgan."
                                        !permissionStatus.exactAlarmAllowed ->
                                            "Aniq budilnik ruxsati o'chirilgan."
                                        unregisteredActive.isNotEmpty() ->
                                            "${unregisteredActive.size} ta faol eslatma tizimda ro'yxatdan o'tmagan."
                                        else ->
                                            "Barcha faol eslatmalar (${activeFuture.size} ta) tizimda ro'yxatga olingan."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textSecondary
                                )
                            }
                        }
                    }
                }

                // Counts & Recovery Button
                item {
                    DiagSectionTitle(stringResource(R.string.diag_section_alarms))
                    Spacer(Modifier.height(8.dp))
                    EmeCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatMiniTile(
                                    label = "Faol",
                                    value = activeFuture.size.toString(),
                                    color = c.primaryBright,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = "OS da",
                                    value = registeredAlarmIds.size.toString(),
                                    color = if (registeredAlarmIds.size >= activeFuture.size) c.success else c.amber,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = "O'tgan",
                                    value = pastDue.size.toString(),
                                    color = if (pastDue.isEmpty()) c.textSecondary else c.danger,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = "O'chiq",
                                    value = disabledList.size.toString(),
                                    color = c.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                            DiagInfoRow(
                                label = "Keyingi rejalashtirilgan",
                                value = if (nextReminder != null) {
                                    "${nextReminder.title} · ${UzbekDateUtils.formatDateTimeSummary(nextReminder.triggerTimeMillis)}"
                                } else {
                                    "Faol eslatma yo'q"
                                }
                            )

                            Button(
                                onClick = onRunRecovery,
                                enabled = !isRecovering,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("diagnostics_restore_button"),
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.primary,
                                    contentColor = Color.White
                                )
                            ) {
                                if (isRecovering) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.REFRESH,
                                        contentDescription = null,
                                        tint = Color.White,
                                        size = 20.dp
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.diag_action_restore),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                )
                            }
                        }
                    }
                }

                // Permissions Card
                item {
                    DiagSectionTitle(stringResource(R.string.diag_section_permissions))
                    Spacer(Modifier.height(8.dp))
                    EmeCard(cornerRadius = 24.dp) {
                        Column {
                            DiagPermRow(
                                iconKind = EmeIconKind.BELL,
                                title = "Bildirishnomalar",
                                ok = permissionStatus.notificationsEnabled,
                                okText = "Yoqilgan",
                                badText = "O'chirilgan",
                                onClick = onNotificationPermissionClick,
                                testTag = "diag_perm_notifications"
                            )
                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                            DiagPermRow(
                                iconKind = EmeIconKind.ALARM,
                                title = "Aniq budilnik",
                                ok = permissionStatus.exactAlarmAllowed,
                                okText = "Yoqilgan",
                                badText = "O'chirilgan",
                                onClick = onExactAlarmPermissionClick,
                                testTag = "diag_perm_exact_alarm"
                            )
                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                            DiagPermRow(
                                iconKind = EmeIconKind.SHIELD,
                                title = "Batareya tejash",
                                ok = permissionStatus.batteryUnrestricted,
                                okText = "Cheklanmagan",
                                badText = "Cheklangan",
                                onClick = onBatterySettingsClick,
                                testTag = "diag_perm_battery"
                            )
                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                            DiagPermRow(
                                iconKind = EmeIconKind.LAYERS,
                                title = "Ilovalar ustidan ko'rsatish",
                                ok = permissionStatus.overlayAllowed,
                                okText = "Yoqilgan",
                                badText = "O'chirilgan",
                                onClick = onOverlayPermissionClick,
                                testTag = "diag_perm_overlay"
                            )
                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                            DiagPermRow(
                                iconKind = EmeIconKind.EXPAND,
                                title = "To'liq ekran ruxsati",
                                ok = permissionStatus.fullScreenIntentAllowed,
                                okText = "Yoqilgan",
                                badText = "O'chirilgan",
                                onClick = onFullScreenPermissionClick,
                                testTag = "diag_perm_fullscreen"
                            )
                        }
                    }
                }

                // Recent Activity Card
                item {
                    DiagSectionTitle(stringResource(R.string.diag_section_activity))
                    Spacer(Modifier.height(8.dp))
                    EmeCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val delTs = settings.lastDeliveryTimestamp
                            DiagInfoRow(
                                label = "Oxirgi yetkazilgan signal",
                                value = if (delTs != null) {
                                    val stLabel = when (settings.lastDeliveryStatus) {
                                        AlarmReceiver.STATUS_DELIVERED -> "Yetkazildi"
                                        AlarmReceiver.STATUS_BLOCKED_PERMISSION -> "Ruxsat bloklagan"
                                        AlarmReceiver.STATUS_ERROR -> "Xatolik"
                                        else -> settings.lastDeliveryStatus
                                    }
                                    "${settings.lastDeliveryTitle} · ${UzbekDateUtils.formatTestTimestamp(delTs)} ($stLabel)"
                                } else {
                                    "Hali signal yuborilmagan"
                                }
                            )

                            HorizontalDivider(color = c.hairline, thickness = 0.8.dp)

                            val recTs = settings.lastRecoveryTimestamp
                            DiagInfoRow(
                                label = "Oxirgi tiklash amali",
                                value = if (recTs != null) {
                                    val reasonText = ReminderRecoveryManager.formatReasonLabel(settings.lastRecoveryReason)
                                    "$reasonText · ${UzbekDateUtils.formatTestTimestamp(recTs)} (${settings.lastRecoveryRestoredCount} tiklandi, ${settings.lastRecoveryErrorCount} xato)"
                                } else {
                                    "Hali bajarilmagan"
                                }
                            )

                            if (settings.lastSchedulingError.isNotBlank()) {
                                HorizontalDivider(color = c.hairline, thickness = 0.8.dp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    EmeAnimatedIcon(
                                        kind = EmeIconKind.ERROR,
                                        contentDescription = null,
                                        tint = c.danger,
                                        size = 18.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Oxirgi xatolik: ${settings.lastSchedulingError}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.danger
                                    )
                                }
                            }
                        }
                    }
                }

                // Active & Problematic Reminders
                if (issueOrActiveList.isNotEmpty()) {
                    item {
                        DiagSectionTitle(stringResource(R.string.diag_section_issues))
                    }
                    items(issueOrActiveList, key = { it.id }) { item ->
                        val isRegistered = item.id in registeredAlarmIds
                        val isFuture = item.triggerTimeMillis > nowMillis
                        val needsRetry = isFuture && !isRegistered
                        val badgeColor = when {
                            item.parsedSchedulingStatus == SchedulingStatus.FAILED_ERROR ||
                                item.parsedSchedulingStatus == SchedulingStatus.FAILED_PERMISSION -> c.danger
                            needsRetry || item.parsedSchedulingStatus == SchedulingStatus.SCHEDULED_INEXACT -> c.amber
                            !isFuture -> c.danger
                            else -> c.success
                        }

                        EmeCard(
                            cornerRadius = 20.dp,
                            modifier = Modifier.clickable { onOpenReminder(item) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 15.sp
                                            ),
                                            color = c.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${UzbekDateUtils.formatDateTimeSummary(item.triggerTimeMillis)} · ${item.repeat.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = badgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = when {
                                                needsRetry -> "Ro'yxatda yo'q"
                                                else -> item.parsedSchedulingStatus.label
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (item.lastErrorMessage.isNotBlank()) {
                                    Text(
                                        text = item.lastErrorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.danger
                                    )
                                }

                                if (needsRetry || !isFuture) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { onToggleEnabled(item) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(
                                                text = if (item.isEnabled) "O'chirish" else "Yoqish",
                                                color = c.textSecondary
                                            )
                                        }
                                        TextButton(
                                            onClick = { onRetryReminder(item) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("diag_retry_${item.id}")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.diag_action_retry),
                                                color = c.primaryBright,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // OEM Background Restriction Guide
                item {
                    DiagSectionTitle(stringResource(R.string.diag_section_oem))
                    Spacer(Modifier.height(8.dp))
                    EmeCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EmeAnimatedIconBadge(
                                    kind = EmeIconKind.PHONE,
                                    backgroundColor = c.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Fon rejimida cheklovsiz ishlash",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    ),
                                    color = c.textPrimary
                                )
                            }
                            OemHintLine("Xiaomi / Redmi / POCO", "Avtostartni yoqing va Batareya tejashni 'Cheklovsiz' qiling.")
                            OemHintLine("Samsung", "Ilova batareyasi → 'Cheklanmagan' (Unrestricted) ni tanlang.")
                            OemHintLine("Huawei / Honor", "Ilova ishga tushishi → Qo'lda boshqarish (barchasini yoqing).")
                            OemHintLine("Oppo / Realme / Vivo", "Fon faoliyatiga ruxsat bering va avto-ishga tushishni yoqing.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagSectionTitle(text: String) {
    val c = EmeThemeTokens.colors
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        ),
        color = c.textPrimary
    )
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.glassSurfaceInner)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            ),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary
        )
    }
}

@Composable
private fun DiagInfoRow(label: String, value: String) {
    val c = EmeThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = c.textPrimary
        )
    }
}

@Composable
private fun DiagPermRow(
    iconKind: EmeIconKind,
    title: String,
    ok: Boolean,
    okText: String,
    badText: String,
    onClick: () -> Unit,
    testTag: String
) {
    val c = EmeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmeAnimatedIconBadge(
            kind = iconKind,
            backgroundColor = if (ok) c.success else c.danger
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            color = c.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (ok) okText else badText,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            color = if (ok) c.success else c.danger
        )
        Spacer(Modifier.width(4.dp))
        EmeAnimatedIcon(
            kind = EmeIconKind.CHEVRON_RIGHT,
            contentDescription = null,
            tint = c.textTertiary,
            size = 18.dp
        )
    }
}

@Composable
private fun OemHintLine(brand: String, tip: String) {
    val c = EmeThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = brand,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = c.primaryBright
        )
        Text(
            text = tip,
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary
        )
    }
}
