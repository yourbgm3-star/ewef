package com.example.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.profile.ProfileValidator
import com.example.profile.UserProfile
import com.example.util.UzbekDateUtils
import java.io.File

@Immutable
internal data class ProfilePalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val cardMuted: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val warningSoft: Color
)

internal fun profilePalette(isDark: Boolean): ProfilePalette = if (isDark) {
    ProfilePalette(
        isDark = true,
        bg = Color(0xFF070C17),
        card = Color(0xFF10192B),
        cardMuted = Color(0xFF16223A),
        border = Color(0xFF22314F),
        textPrimary = Color(0xFFF3F6FC),
        textSecondary = Color(0xFFA7B4CC),
        textTertiary = Color(0xFF7282A0),
        accent = Color(0xFF3B82F6),
        accentSoft = Color(0xFF142A54),
        success = Color(0xFF34D399),
        successSoft = Color(0xFF0C2E26),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0xFF3A161C),
        warning = Color(0xFFFBBF24),
        warningSoft = Color(0xFF34270D)
    )
} else {
    ProfilePalette(
        isDark = false,
        bg = Color(0xFFF5F7FA),
        card = Color(0xFFFFFFFF),
        cardMuted = Color(0xFFF0F4FA),
        border = Color(0xFFE3E9F2),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        textTertiary = Color(0xFF94A3B8),
        accent = Color(0xFF3B82F6),
        accentSoft = Color(0xFFEFF6FF),
        success = Color(0xFF10B981),
        successSoft = Color(0xFFECFDF5),
        danger = Color(0xFFEF4444),
        dangerSoft = Color(0xFFFEF2F2),
        warning = Color(0xFFF59E0B),
        warningSoft = Color(0xFFFFFBEB)
    )
}

@Composable
internal fun ProfileBentoCard(
    palette: ProfilePalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.then(
            if (!palette.isDark) {
                Modifier.shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color(0x140F172A),
                    spotColor = Color(0x100F172A)
                )
            } else {
                Modifier
            }
        ),
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
        content = content
    )
}

@Composable
internal fun ProfileAvatarImage(
    avatarUrl: String,
    localPath: String,
    displayName: String,
    palette: ProfilePalette,
    size: Dp,
    cacheKeySeed: Long = 0L,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val initials = displayName.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "E" }

    val model: Any? = when {
        localPath.isNotBlank() && File(localPath).exists() -> {
            ImageRequest.Builder(context)
                .data(File(localPath))
                .memoryCacheKey("${localPath}_$cacheKeySeed")
                .crossfade(true)
                .build()
        }
        ProfileValidator.isValidHttpsUrl(avatarUrl) -> {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .crossfade(true)
                .build()
        }
        avatarUrl.isNotBlank() && File(avatarUrl).exists() -> {
            ImageRequest.Builder(context)
                .data(File(avatarUrl))
                .memoryCacheKey("${avatarUrl}_$cacheKeySeed")
                .crossfade(true)
                .build()
        }
        else -> null
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        palette.accent,
                        Color(0xFF1D4ED8)
                    )
                )
            )
            .border(
                width = 2.dp,
                color = palette.card,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.34f).sp
        )
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = "Profil rasmi",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun GoogleLogoBadge(size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.2f
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -140f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 135f,
            sweepAngle = 85f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -40f,
            sweepAngle = 85f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(this.size.width * 0.52f, this.size.height * 0.5f),
            end = Offset(this.size.width - inset * 0.4f, this.size.height * 0.5f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
internal fun PublicProfilePreviewCard(
    profile: UserProfile,
    isDemoMode: Boolean,
    realtimeConnected: Boolean,
    pulseMillis: Long,
    palette: ProfilePalette,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "realtime_dot")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    val liveActive = realtimeConnected || isDemoMode
    val statusLabel = when {
        isDemoMode -> "Jonli ko'rinish · Demo"
        realtimeConnected -> "Jonli · Realtime"
        else -> "Ulanmoqda..."
    }
    val updatedLabel = if (profile.updatedAt > 0L) {
        UzbekDateUtils.formatTime(profile.updatedAt)
    } else {
        "Hozirgina"
    }

    ProfileBentoCard(palette = palette, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle cover banner matching Linear / Notion minimalist card look
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .background(
                        Brush.linearGradient(
                            colors = if (palette.isDark) {
                                listOf(Color(0xFF1D4ED8), Color(0xFF0F2958), Color(0xFF0D1B34))
                            } else {
                                listOf(Color(0xFF3B82F6), Color(0xFF2563EB), Color(0xFF60A5FA))
                            }
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Boshqalar sizni shunday ko'radi",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.22f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (liveActive) {
                                            Color(0xFF34D399).copy(alpha = dotAlpha)
                                        } else {
                                            Color(0xFFFBBF24)
                                        }
                                    )
                            )
                            Text(
                                text = statusLabel,
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                AnimatedContent(
                    targetState = Triple(profile.fullName, profile.username, profile.bio),
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    label = "preview_profile_content"
                ) { (name, username, bio) ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ProfileAvatarImage(
                                avatarUrl = profile.avatarUrl,
                                localPath = if (isDemoMode) profile.avatarUrl else "",
                                displayName = name.ifBlank { "E.me" },
                                palette = palette,
                                size = 64.dp,
                                cacheKeySeed = pulseMillis
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name.ifBlank { "Foydalanuvchi" },
                                    color = palette.textPrimary,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (username.isNotBlank()) "@$username" else "@username_tanlanmagan",
                                    color = palette.accent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.cardMuted,
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Text(
                                text = bio.ifBlank {
                                    "Bio hali yozilmagan. O'zingiz haqingizda qisqacha ma'lumot qo'shing."
                                },
                                color = if (bio.isBlank()) palette.textTertiary else palette.textSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "e.me · Ommaviy profil",
                        color = palette.textTertiary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Yangilandi: $updatedLabel",
                        color = palette.textTertiary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
