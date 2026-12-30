package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cohesive library of sleek rounded-stroke, duotone glass-layered animated icons.
 * Every icon carries continuous, subtle, semantically meaningful motion matching its function.
 */
enum class EmeIconKind {
    HOME,
    CALENDAR,
    LECTURE_MIC,
    FOCUS_TIMER,
    SETTINGS_GEAR,
    ADD,
    MINUS,
    SEARCH,
    CLOSE,
    CHEVRON_LEFT,
    CHEVRON_RIGHT,
    CHECK,
    CHECK_CIRCLE,
    CIRCLE_OUTLINE,
    BELL,
    BELL_OFF,
    ALARM,
    CLOCK,
    SOUND,
    WAVEFORM,
    MUSIC,
    STOP,
    PLAY,
    PAUSE,
    SKIP,
    REFRESH,
    SHIELD,
    LAYERS,
    EXPAND,
    DIAGNOSTICS,
    BOLT,
    MOON,
    SUN,
    AUTO_THEME,
    SEND,
    TRASH,
    EDIT,
    NOTES,
    DOCUMENT,
    UPLOAD,
    SHARE,
    FOLDER,
    SCHOOL,
    STAR,
    WARNING,
    ERROR,
    LOCATION,
    PERSON,
    EYE,
    PHONE,
    SPA,
    LOCK_CHECK,
    LIBRARY,
    PHOTO,
    VIDEO,
    DASHBOARD
}

@Composable
fun EmeAnimatedIcon(
    kind: EmeIconKind,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = Color.White,
    accentTint: Color = tint.copy(alpha = 0.28f),
    active: Boolean = true,
    contentDescription: String? = null
) {
    val transition = rememberInfiniteTransition(label = "eme_icon_${kind.name}")

    // Smooth continuous shared phase values driving semantic motion
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val strokeW = (s * 0.088f).coerceAtLeast(1.4f)
        val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val softFill = accentTint
        val speedBoost = if (active) 1f else 0.45f
        val sway = sin(wave) * speedBoost

        when (kind) {
            EmeIconKind.HOME -> drawHome(cx, cy, s, tint, softFill, stroke, sway, pulse, active)
            EmeIconKind.CALENDAR -> drawCalendar(cx, cy, s, tint, softFill, stroke, pulse, active)
            EmeIconKind.LECTURE_MIC -> drawLectureMic(cx, cy, s, tint, softFill, stroke, wave, active)
            EmeIconKind.FOCUS_TIMER -> drawFocusTimer(cx, cy, s, tint, softFill, stroke, spin, pulse, active)
            EmeIconKind.SETTINGS_GEAR -> drawSettingsGear(cx, cy, s, tint, softFill, stroke, spin, active)
            EmeIconKind.ADD -> drawPlus(cx, cy, s, tint, stroke, pulse, active)
            EmeIconKind.MINUS -> drawMinus(cx, cy, s, tint, stroke, pulse)
            EmeIconKind.SEARCH -> drawSearch(cx, cy, s, tint, softFill, stroke, sway, sweep)
            EmeIconKind.CLOSE -> drawClose(cx, cy, s, tint, stroke, pulse)
            EmeIconKind.CHEVRON_LEFT -> drawChevron(cx, cy, s, tint, stroke, left = true, offsetX = -sway * s * 0.045f)
            EmeIconKind.CHEVRON_RIGHT -> drawChevron(cx, cy, s, tint, stroke, left = false, offsetX = sway * s * 0.045f)
            EmeIconKind.CHECK -> drawCheck(cx, cy, s, tint, stroke, pulse)
            EmeIconKind.CHECK_CIRCLE -> drawCheckCircle(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.CIRCLE_OUTLINE -> drawCircleOutline(cx, cy, s, tint, stroke, spin)
            EmeIconKind.BELL -> drawBell(cx, cy, s, tint, softFill, stroke, sway, sweep)
            EmeIconKind.BELL_OFF -> drawBellOff(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.ALARM -> drawAlarm(cx, cy, s, tint, softFill, stroke, spin, sway)
            EmeIconKind.CLOCK -> drawClock(cx, cy, s, tint, softFill, stroke, spin)
            EmeIconKind.SOUND -> drawSound(cx, cy, s, tint, softFill, stroke, sweep)
            EmeIconKind.WAVEFORM -> drawWaveform(cx, cy, s, tint, strokeW, wave)
            EmeIconKind.MUSIC -> drawMusic(cx, cy, s, tint, softFill, stroke, sway, pulse)
            EmeIconKind.STOP -> drawStop(cx, cy, s, tint, softFill, pulse)
            EmeIconKind.PLAY -> drawPlay(cx, cy, s, tint, softFill, pulse)
            EmeIconKind.PAUSE -> drawPause(cx, cy, s, tint, pulse)
            EmeIconKind.SKIP -> drawSkip(cx, cy, s, tint, softFill, stroke, sweep)
            EmeIconKind.REFRESH -> drawRefresh(cx, cy, s, tint, stroke, spin)
            EmeIconKind.SHIELD -> drawShield(cx, cy, s, tint, softFill, stroke, sweep)
            EmeIconKind.LAYERS -> drawLayers(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.EXPAND -> drawExpand(cx, cy, s, tint, stroke, pulse)
            EmeIconKind.DIAGNOSTICS -> drawDiagnostics(cx, cy, s, tint, softFill, stroke, sweep)
            EmeIconKind.BOLT -> drawBolt(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.MOON -> drawMoon(cx, cy, s, tint, softFill, stroke, sway, pulse)
            EmeIconKind.SUN -> drawSun(cx, cy, s, tint, softFill, stroke, spin, pulse)
            EmeIconKind.AUTO_THEME -> drawAutoTheme(cx, cy, s, tint, softFill, stroke, spin)
            EmeIconKind.SEND -> drawSend(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.TRASH -> drawTrash(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.EDIT -> drawEdit(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.NOTES -> drawNotes(cx, cy, s, tint, stroke, sweep)
            EmeIconKind.DOCUMENT -> drawDocument(cx, cy, s, tint, softFill, stroke, sweep)
            EmeIconKind.UPLOAD -> drawUpload(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.SHARE -> drawShare(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.FOLDER -> drawFolder(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.SCHOOL -> drawSchool(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.STAR -> drawStar(cx, cy, s, tint, softFill, stroke, spin, pulse)
            EmeIconKind.WARNING -> drawWarning(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.ERROR -> drawError(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.LOCATION -> drawLocation(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.PERSON -> drawPerson(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.EYE -> drawEye(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.PHONE -> drawPhone(cx, cy, s, tint, softFill, stroke, sway)
            EmeIconKind.SPA -> drawSpa(cx, cy, s, tint, softFill, stroke, sway, pulse)
            EmeIconKind.LOCK_CHECK -> drawLockCheck(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.LIBRARY -> drawLibrary(cx, cy, s, tint, softFill, stroke, pulse, active)
            EmeIconKind.PHOTO -> drawPhoto(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.VIDEO -> drawVideo(cx, cy, s, tint, softFill, stroke, pulse)
            EmeIconKind.DASHBOARD -> drawDashboard(cx, cy, s, tint, softFill, stroke, wave, active)
        }
    }
}

/**
 * Modern squircle glass badge for Settings, Diagnostics, and feature rows with animated icon.
 */
@Composable
fun EmeAnimatedIconBadge(
    kind: EmeIconKind,
    backgroundColor: Color,
    iconTint: Color = Color.White,
    badgeSize: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    active: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(badgeSize * 0.30f)
    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        backgroundColor.copy(alpha = 0.98f),
                        backgroundColor.copy(alpha = 0.72f)
                    )
                )
            )
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.08f))
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        EmeAnimatedIcon(
            kind = kind,
            size = iconSize,
            tint = iconTint,
            accentTint = iconTint.copy(alpha = 0.25f),
            active = active
        )
    }
}

private fun DrawScope.drawHome(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, pulse: Float, active: Boolean
) {
    val yBob = sway * s * 0.032f
    val popScale = if (active) 0.98f + 0.04f * pulse else 1f
    scale(popScale, pivot = Offset(cx, cy)) {
        translate(top = yBob) {
            val house = Path().apply {
                moveTo(cx, cy - s * 0.37f)
                lineTo(cx + s * 0.38f, cy - s * 0.04f)
                lineTo(cx + s * 0.30f, cy - s * 0.04f)
                lineTo(cx + s * 0.30f, cy + s * 0.34f)
                quadraticTo(cx + s * 0.30f, cy + s * 0.38f, cx + s * 0.24f, cy + s * 0.38f)
                lineTo(cx - s * 0.24f, cy + s * 0.38f)
                quadraticTo(cx - s * 0.30f, cy + s * 0.38f, cx - s * 0.30f, cy + s * 0.34f)
                lineTo(cx - s * 0.30f, cy - s * 0.04f)
                lineTo(cx - s * 0.38f, cy - s * 0.04f)
                close()
            }
            if (active) {
                drawPath(house, color = tint.copy(alpha = 0.22f + 0.14f * pulse))
            }
            drawPath(house, color = tint, style = stroke)
            // Breathing glowing doorway arch
            val doorAlpha = if (active) 0.72f + 0.28f * pulse else 0.50f
            drawRoundRect(
                color = tint.copy(alpha = doorAlpha),
                topLeft = Offset(cx - s * 0.095f, cy + s * 0.11f),
                size = Size(s * 0.19f, s * 0.27f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f)
            )
            // Subtle chimney puff when active
            if (active) {
                drawCircle(
                    color = tint.copy(alpha = 0.35f + 0.45f * pulse),
                    radius = s * 0.042f,
                    center = Offset(cx + s * 0.20f, cy - s * (0.28f + 0.06f * pulse))
                )
            }
        }
    }
}

private fun DrawScope.drawCalendar(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    pulse: Float, active: Boolean
) {
    val left = cx - s * 0.35f
    val top = cy - s * 0.26f
    val w = s * 0.70f
    val h = s * 0.62f
    val corner = CornerRadius(s * 0.15f, s * 0.15f)
    if (active) {
        drawRoundRect(color = tint.copy(alpha = 0.16f + 0.10f * pulse), topLeft = Offset(left, top), size = Size(w, h), cornerRadius = corner)
    }
    drawRoundRect(color = tint, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = corner, style = stroke)
    // Header band
    drawLine(tint, Offset(left + s * 0.03f, top + s * 0.20f), Offset(left + w - s * 0.03f, top + s * 0.20f), stroke.width, StrokeCap.Round)
    // Animated binding rings popping slightly
    val pinLift = if (active) s * 0.028f * pulse else 0f
    drawLine(tint, Offset(cx - s * 0.17f, top - s * 0.09f - pinLift), Offset(cx - s * 0.17f, top + s * 0.05f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(cx + s * 0.17f, top - s * 0.09f - pinLift), Offset(cx + s * 0.17f, top + s * 0.05f), stroke.width, StrokeCap.Round)
    // 3x2 Grid Ripple dot matrix (inspired by Grid Ripple micro-interaction)
    val dotXs = listOf(cx - s * 0.17f, cx, cx + s * 0.17f)
    val dotYs = listOf(cy + s * 0.07f, cy + s * 0.21f)
    dotYs.forEachIndexed { r, dy ->
        dotXs.forEachIndexed { col, dx ->
            val phaseShift = ((r * 3 + col) / 6f)
            val ripple = (sin((pulse + phaseShift) * PI.toFloat()).coerceIn(0f, 1f))
            val isToday = r == 1 && col == 2
            val dotR = s * if (isToday) (0.052f + 0.022f * pulse) else (0.034f + 0.015f * ripple)
            if (isToday && active) {
                drawCircle(color = tint.copy(alpha = 0.28f), radius = dotR * 1.9f, center = Offset(dx, dy))
            }
            drawCircle(
                color = tint.copy(alpha = if (isToday) 1f else 0.35f + 0.55f * ripple),
                radius = dotR,
                center = Offset(dx, dy)
            )
        }
    }
}

private fun DrawScope.drawLectureMic(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    wave: Float, active: Boolean
) {
    // Glowing diaphragm capsule
    val capW = s * 0.27f
    val capH = s * 0.44f
    val capTop = cy - s * 0.35f
    val micPulse = (sin(wave * 2f) + 1f) / 2f
    if (active) {
        drawRoundRect(
            color = tint.copy(alpha = 0.20f + 0.20f * micPulse),
            topLeft = Offset(cx - capW / 2f, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capW / 2f, capW / 2f)
        )
    }
    drawRoundRect(
        color = tint,
        topLeft = Offset(cx - capW / 2f, capTop),
        size = Size(capW, capH),
        cornerRadius = CornerRadius(capW / 2f, capW / 2f),
        style = stroke
    )
    // Cradle arc
    drawArc(
        color = tint,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.24f, cy - s * 0.12f),
        size = Size(s * 0.48f, s * 0.34f),
        style = stroke
    )
    // Stand
    drawLine(tint, Offset(cx, cy + s * 0.22f), Offset(cx, cy + s * 0.37f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(cx - s * 0.15f, cy + s * 0.37f), Offset(cx + s * 0.15f, cy + s * 0.37f), stroke.width, StrokeCap.Round)

    // Rhythmic Pulse Bars flanking capsule (inspired by Pulse Bars & Equalizer)
    val b1 = (0.30f + 0.70f * ((sin(wave * 2.4f) + 1f) / 2f)) * s * 0.22f
    val b2 = (0.30f + 0.70f * ((sin(wave * 2.4f + 1.9f) + 1f) / 2f)) * s * 0.22f
    val b3 = (0.25f + 0.75f * ((sin(wave * 2.4f + 3.2f) + 1f) / 2f)) * s * 0.13f
    val xOff = s * 0.33f
    val xFar = s * 0.43f
    val barY = cy - s * 0.12f
    val barW = stroke.width * 0.78f
    drawLine(tint.copy(alpha = if (active) 0.90f else 0.55f), Offset(cx - xOff, barY - b1 / 2f), Offset(cx - xOff, barY + b1 / 2f), barW, StrokeCap.Round)
    drawLine(tint.copy(alpha = if (active) 0.90f else 0.55f), Offset(cx + xOff, barY - b2 / 2f), Offset(cx + xOff, barY + b2 / 2f), barW, StrokeCap.Round)
    if (active) {
        drawLine(tint.copy(alpha = 0.52f), Offset(cx - xFar, barY - b3 / 2f), Offset(cx - xFar, barY + b3 / 2f), barW * 0.85f, StrokeCap.Round)
        drawLine(tint.copy(alpha = 0.52f), Offset(cx + xFar, barY - b3 / 2f), Offset(cx + xFar, barY + b3 / 2f), barW * 0.85f, StrokeCap.Round)
    }
}

private fun DrawScope.drawFocusTimer(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    spin: Float, pulse: Float, active: Boolean
) {
    val r = s * 0.35f
    if (active) drawCircle(color = fill.copy(alpha = 0.18f), radius = r, center = Offset(cx, cy))
    // Outer track ring
    drawCircle(color = tint.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy), style = stroke)
    // Comet Ring trailing arc + bright luminous head dot
    val sweepAngle = if (active) 135f else 90f
    val start = spin - 90f
    drawArc(
        color = tint.copy(alpha = 0.45f),
        startAngle = start,
        sweepAngle = sweepAngle * 0.55f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = stroke
    )
    drawArc(
        color = tint,
        startAngle = start + sweepAngle * 0.45f,
        sweepAngle = sweepAngle * 0.55f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = stroke
    )
    val headRad = ((start + sweepAngle) * PI / 180.0).toFloat()
    val headX = cx + cos(headRad) * r
    val headY = cy + sin(headRad) * r
    drawCircle(color = tint.copy(alpha = 0.35f), radius = s * 0.095f, center = Offset(headX, headY))
    drawCircle(color = tint, radius = s * 0.052f, center = Offset(headX, headY))

    // Breathing inner target core
    val coreR = s * (0.095f + 0.036f * pulse)
    drawCircle(color = tint.copy(alpha = 0.26f), radius = coreR * 1.65f, center = Offset(cx, cy))
    drawCircle(color = tint, radius = coreR, center = Offset(cx, cy))
    // Top crown button
    drawLine(tint, Offset(cx - s * 0.11f, cy - r - s * 0.085f), Offset(cx + s * 0.11f, cy - r - s * 0.085f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawSettingsGear(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    spin: Float, active: Boolean
) {
    rotate(degrees = if (active) spin else spin * 0.35f, pivot = Offset(cx, cy)) {
        val outerR = s * 0.38f
        val innerR = s * 0.27f
        val teeth = 8
        val path = Path()
        for (i in 0 until teeth * 2) {
            val angle = (i * PI / teeth).toFloat()
            val rad = if (i % 2 == 0) outerR else innerR
            val x = cx + cos(angle) * rad
            val y = cy + sin(angle) * rad
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (active) drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
    }
    drawCircle(color = tint, radius = s * 0.12f, center = Offset(cx, cy), style = stroke)
}

private fun DrawScope.drawPlus(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, pulse: Float, active: Boolean
) {
    val sc = if (active) 0.94f + 0.10f * pulse else 1f
    scale(sc, pivot = Offset(cx, cy)) {
        val arm = s * 0.32f
        val w = stroke.width * 1.25f
        drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), w, StrokeCap.Round)
        drawLine(tint, Offset(cx, cy - arm), Offset(cx, cy + arm), w, StrokeCap.Round)
    }
}

private fun DrawScope.drawMinus(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, pulse: Float
) {
    val arm = s * (0.28f + 0.04f * pulse)
    drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), stroke.width * 1.25f, StrokeCap.Round)
}

private fun DrawScope.drawSearch(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, sweep: Float
) {
    translate(left = sway * s * 0.025f, top = -sway * s * 0.015f) {
        val r = s * 0.25f
        val lcx = cx - s * 0.06f
        val lcy = cy - s * 0.06f
        drawCircle(color = fill, radius = r, center = Offset(lcx, lcy))
        drawCircle(color = tint, radius = r, center = Offset(lcx, lcy), style = stroke)
        // Subtle lens glint
        drawArc(
            color = tint.copy(alpha = 0.65f),
            startAngle = sweep * 360f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = Offset(lcx - r * 0.62f, lcy - r * 0.62f),
            size = Size(r * 1.24f, r * 1.24f),
            style = Stroke(stroke.width * 0.65f, cap = StrokeCap.Round)
        )
        drawLine(
            tint,
            Offset(lcx + r * 0.72f, lcy + r * 0.72f),
            Offset(cx + s * 0.34f, cy + s * 0.34f),
            stroke.width * 1.15f,
            StrokeCap.Round
        )
    }
}

private fun DrawScope.drawClose(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, pulse: Float
) {
    val a = s * (0.24f + 0.03f * pulse)
    drawLine(tint, Offset(cx - a, cy - a), Offset(cx + a, cy + a), stroke.width * 1.1f, StrokeCap.Round)
    drawLine(tint, Offset(cx + a, cy - a), Offset(cx - a, cy + a), stroke.width * 1.1f, StrokeCap.Round)
}

private fun DrawScope.drawChevron(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, left: Boolean, offsetX: Float
) {
    translate(left = offsetX) {
        val dx = s * 0.14f
        val dy = s * 0.25f
        val path = Path().apply {
            if (left) {
                moveTo(cx + dx * 0.6f, cy - dy)
                lineTo(cx - dx, cy)
                lineTo(cx + dx * 0.6f, cy + dy)
            } else {
                moveTo(cx - dx * 0.6f, cy - dy)
                lineTo(cx + dx, cy)
                lineTo(cx - dx * 0.6f, cy + dy)
            }
        }
        drawPath(path, color = tint, style = Stroke(stroke.width * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawCheck(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, pulse: Float
) {
    scale(0.95f + 0.09f * pulse, pivot = Offset(cx, cy)) {
        val path = Path().apply {
            moveTo(cx - s * 0.28f, cy + s * 0.01f)
            lineTo(cx - s * 0.07f, cy + s * 0.22f)
            lineTo(cx + s * 0.30f, cy - s * 0.20f)
        }
        drawPath(path, color = tint, style = Stroke(stroke.width * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawCheckCircle(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val r = s * 0.35f
    val pop = 0.96f + 0.06f * pulse
    scale(pop, pivot = Offset(cx, cy)) {
        drawCircle(color = fill.copy(alpha = 0.22f + 0.18f * pulse), radius = r * (1.0f + 0.06f * pulse), center = Offset(cx, cy))
        drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)
        // Check Morph subtle stroke pop
        val path = Path().apply {
            moveTo(cx - s * 0.16f, cy + s * 0.01f)
            lineTo(cx - s * 0.03f, cy + s * 0.14f)
            lineTo(cx + s * 0.18f, cy - s * 0.12f)
        }
        drawPath(path, color = tint, style = Stroke(stroke.width * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawCircleOutline(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, spin: Float
) {
    val r = s * 0.33f
    // Comet Ring spinner
    drawCircle(color = tint.copy(alpha = 0.22f), radius = r, center = Offset(cx, cy), style = stroke)
    drawArc(
        color = tint.copy(alpha = 0.55f),
        startAngle = spin,
        sweepAngle = 60f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = stroke
    )
    drawArc(
        color = tint,
        startAngle = spin + 50f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = stroke
    )
    val rad = ((spin + 105f) * PI / 180.0).toFloat()
    drawCircle(color = tint, radius = s * 0.052f, center = Offset(cx + cos(rad) * r, cy + sin(rad) * r))
}

private fun DrawScope.drawBell(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, sweep: Float
) {
    rotate(degrees = sway * 9f, pivot = Offset(cx, cy - s * 0.30f)) {
        val path = Path().apply {
            moveTo(cx, cy - s * 0.32f)
            cubicTo(cx + s * 0.22f, cy - s * 0.32f, cx + s * 0.24f, cy - s * 0.04f, cx + s * 0.30f, cy + s * 0.16f)
            lineTo(cx - s * 0.30f, cy + s * 0.16f)
            cubicTo(cx - s * 0.24f, cy - s * 0.04f, cx - s * 0.22f, cy - s * 0.32f, cx, cy - s * 0.32f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
        // Clapper
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - s * 0.08f, cy + s * 0.16f),
            size = Size(s * 0.16f, s * 0.14f),
            style = stroke
        )
        // Top knob
        drawCircle(tint, s * 0.045f, Offset(cx, cy - s * 0.36f))
    }
    // Radiating notification arcs
    val arcAlpha = (1f - sweep).coerceIn(0f, 1f) * 0.7f
    val arcOffset = s * (0.28f + sweep * 0.16f)
    drawArc(tint.copy(alpha = arcAlpha), -45f, 40f, false, Offset(cx - arcOffset, cy - s * 0.30f), Size(arcOffset * 2f, s * 0.35f), style = Stroke(stroke.width * 0.65f, cap = StrokeCap.Round))
    drawArc(tint.copy(alpha = arcAlpha), 185f, 40f, false, Offset(cx - arcOffset, cy - s * 0.30f), Size(arcOffset * 2f, s * 0.35f), style = Stroke(stroke.width * 0.65f, cap = StrokeCap.Round))
}

private fun DrawScope.drawBellOff(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    rotate(degrees = sway * 3f, pivot = Offset(cx, cy)) {
        val path = Path().apply {
            moveTo(cx, cy - s * 0.30f)
            cubicTo(cx + s * 0.21f, cy - s * 0.30f, cx + s * 0.22f, cy - s * 0.04f, cx + s * 0.28f, cy + s * 0.15f)
            lineTo(cx - s * 0.28f, cy + s * 0.15f)
            cubicTo(cx - s * 0.22f, cy - s * 0.04f, cx - s * 0.21f, cy - s * 0.30f, cx, cy - s * 0.30f)
            close()
        }
        drawPath(path, color = fill.copy(alpha = 0.55f))
        drawPath(path, color = tint.copy(alpha = 0.78f), style = stroke)
        drawCircle(tint, s * 0.05f, Offset(cx, cy + s * 0.25f))
        // Diagonal slash
        drawLine(tint, Offset(cx - s * 0.33f, cy - s * 0.32f), Offset(cx + s * 0.33f, cy + s * 0.32f), stroke.width * 1.15f, StrokeCap.Round)
    }
}

private fun DrawScope.drawAlarm(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    spin: Float, sway: Float
) {
    val r = s * 0.30f
    rotate(degrees = sway * 4f, pivot = Offset(cx, cy)) {
        drawCircle(color = fill, radius = r, center = Offset(cx, cy + s * 0.04f))
        drawCircle(color = tint, radius = r, center = Offset(cx, cy + s * 0.04f), style = stroke)
        // Twin bells
        drawLine(tint, Offset(cx - s * 0.30f, cy - s * 0.22f), Offset(cx - s * 0.18f, cy - s * 0.32f), stroke.width * 1.15f, StrokeCap.Round)
        drawLine(tint, Offset(cx + s * 0.18f, cy - s * 0.32f), Offset(cx + s * 0.30f, cy - s * 0.22f), stroke.width * 1.15f, StrokeCap.Round)
    }
    // Sweeping hands
    val handRad = (spin * PI / 180.0).toFloat()
    val cyClock = cy + s * 0.04f
    drawLine(tint, Offset(cx, cyClock), Offset(cx, cyClock - r * 0.52f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(cx, cyClock), Offset(cx + cos(handRad) * r * 0.50f, cyClock + sin(handRad) * r * 0.50f), stroke.width * 0.85f, StrokeCap.Round)
}

private fun DrawScope.drawClock(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, spin: Float
) {
    val r = s * 0.35f
    drawCircle(color = fill, radius = r, center = Offset(cx, cy))
    drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)
    val rad = (spin * PI / 180.0).toFloat()
    drawLine(tint, Offset(cx, cy), Offset(cx, cy - r * 0.54f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(cx, cy), Offset(cx + cos(rad) * r * 0.48f, cy + sin(rad) * r * 0.48f), stroke.width * 0.85f, StrokeCap.Round)
    drawCircle(tint, s * 0.04f, Offset(cx, cy))
}

private fun DrawScope.drawSound(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sweep: Float
) {
    val speaker = Path().apply {
        moveTo(cx - s * 0.33f, cy - s * 0.12f)
        lineTo(cx - s * 0.16f, cy - s * 0.12f)
        lineTo(cx + s * 0.02f, cy - s * 0.28f)
        lineTo(cx + s * 0.02f, cy + s * 0.28f)
        lineTo(cx - s * 0.16f, cy + s * 0.12f)
        lineTo(cx - s * 0.33f, cy + s * 0.12f)
        close()
    }
    drawPath(speaker, color = fill)
    drawPath(speaker, color = tint, style = stroke)
    val a1 = 0.35f + 0.65f * sin(sweep * 2f * PI.toFloat()).coerceAtLeast(0f)
    val a2 = 0.35f + 0.65f * sin((sweep + 0.35f) * 2f * PI.toFloat()).coerceAtLeast(0f)
    drawArc(tint.copy(alpha = a1), -45f, 90f, false, Offset(cx - s * 0.08f, cy - s * 0.18f), Size(s * 0.30f, s * 0.36f), style = stroke)
    drawArc(tint.copy(alpha = a2), -45f, 90f, false, Offset(cx - s * 0.12f, cy - s * 0.30f), Size(s * 0.50f, s * 0.60f), style = stroke)
}

private fun DrawScope.drawWaveform(
    cx: Float, cy: Float, s: Float, tint: Color, strokeW: Float, wave: Float
) {
    val xs = listOf(-0.30f, -0.15f, 0f, 0.15f, 0.30f)
    xs.forEachIndexed { idx, frac ->
        val phase = wave * 2.2f + idx * 1.15f
        val baseAmp = if (idx == 2) 0.34f else if (idx == 1 || idx == 3) 0.25f else 0.16f
        val amp = (0.35f + 0.65f * ((sin(phase) + 1f) / 2f)) * s * baseAmp
        drawLine(
            tint,
            Offset(cx + s * frac, cy - amp),
            Offset(cx + s * frac, cy + amp),
            strokeW * 1.08f,
            StrokeCap.Round
        )
    }
}

private fun DrawScope.drawMusic(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, pulse: Float
) {
    translate(top = sway * s * 0.03f) {
        drawLine(tint, Offset(cx + s * 0.04f, cy + s * 0.20f), Offset(cx + s * 0.04f, cy - s * 0.30f), stroke.width * 1.05f, StrokeCap.Round)
        val flag = Path().apply {
            moveTo(cx + s * 0.04f, cy - s * 0.30f)
            cubicTo(cx + s * 0.28f, cy - s * 0.26f, cx + s * 0.30f, cy - s * 0.06f, cx + s * 0.20f, cy + s * 0.02f)
        }
        drawPath(flag, color = tint, style = stroke)
        val headR = s * (0.125f + 0.015f * pulse)
        drawCircle(color = fill, radius = headR * 1.1f, center = Offset(cx - s * 0.08f, cy + s * 0.22f))
        drawCircle(color = tint, radius = headR, center = Offset(cx - s * 0.08f, cy + s * 0.22f), style = stroke)
    }
}

private fun DrawScope.drawStop(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, pulse: Float
) {
    val side = s * (0.50f + 0.05f * pulse)
    drawRoundRect(
        color = fill,
        topLeft = Offset(cx - side / 2f, cy - side / 2f),
        size = Size(side, side),
        cornerRadius = CornerRadius(s * 0.12f, s * 0.12f)
    )
    drawRoundRect(
        color = tint,
        topLeft = Offset(cx - side / 2f, cy - side / 2f),
        size = Size(side, side),
        cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
        style = Stroke(s * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawPlay(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, pulse: Float
) {
    scale(0.95f + 0.08f * pulse, pivot = Offset(cx, cy)) {
        val path = Path().apply {
            moveTo(cx - s * 0.18f, cy - s * 0.28f)
            lineTo(cx + s * 0.28f, cy)
            lineTo(cx - s * 0.18f, cy + s * 0.28f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = Stroke(s * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawPause(
    cx: Float, cy: Float, s: Float, tint: Color, pulse: Float
) {
    val h = s * (0.52f + 0.05f * pulse)
    val w = s * 0.14f
    drawRoundRect(tint, Offset(cx - s * 0.22f, cy - h / 2f), Size(w, h), CornerRadius(w / 2f, w / 2f))
    drawRoundRect(tint, Offset(cx + s * 0.08f, cy - h / 2f), Size(w, h), CornerRadius(w / 2f, w / 2f))
}

private fun DrawScope.drawSkip(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sweep: Float
) {
    translate(left = (sweep - 0.5f) * s * 0.06f) {
        val tri = Path().apply {
            moveTo(cx - s * 0.28f, cy - s * 0.24f)
            lineTo(cx + s * 0.08f, cy)
            lineTo(cx - s * 0.28f, cy + s * 0.24f)
            close()
        }
        drawPath(tri, color = fill)
        drawPath(tri, color = tint, style = stroke)
    }
    drawLine(tint, Offset(cx + s * 0.22f, cy - s * 0.24f), Offset(cx + s * 0.22f, cy + s * 0.24f), stroke.width * 1.1f, StrokeCap.Round)
}

private fun DrawScope.drawRefresh(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, spin: Float
) {
    rotate(degrees = spin, pivot = Offset(cx, cy)) {
        val r = s * 0.30f
        drawArc(tint, 20f, 290f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = stroke)
        // Arrow head
        val tipX = cx + r * cos((-50f * PI / 180.0).toFloat())
        val tipY = cy + r * sin((-50f * PI / 180.0).toFloat())
        val head = Path().apply {
            moveTo(tipX - s * 0.14f, tipY - s * 0.02f)
            lineTo(tipX + s * 0.02f, tipY + s * 0.02f)
            lineTo(tipX + s * 0.02f, tipY - s * 0.15f)
        }
        drawPath(head, color = tint, style = stroke)
    }
}

private fun DrawScope.drawShield(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sweep: Float
) {
    val path = Path().apply {
        moveTo(cx, cy - s * 0.38f)
        lineTo(cx + s * 0.32f, cy - s * 0.24f)
        lineTo(cx + s * 0.28f, cy + s * 0.06f)
        cubicTo(cx + s * 0.25f, cy + s * 0.26f, cx, cy + s * 0.38f, cx, cy + s * 0.38f)
        cubicTo(cx, cy + s * 0.38f, cx - s * 0.25f, cy + s * 0.26f, cx - s * 0.28f, cy + s * 0.06f)
        lineTo(cx - s * 0.32f, cy - s * 0.24f)
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = tint, style = stroke)
    // Vertical scanning sheen line
    val yScan = cy - s * 0.24f + sweep * s * 0.50f
    drawLine(tint.copy(alpha = 0.55f), Offset(cx - s * 0.18f, yScan), Offset(cx + s * 0.18f, yScan), stroke.width * 0.65f, StrokeCap.Round)
}

private fun DrawScope.drawLayers(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    val sep = sway * s * 0.035f
    // Top floating diamond
    translate(top = -sep) {
        val top = Path().apply {
            moveTo(cx, cy - s * 0.34f)
            lineTo(cx + s * 0.34f, cy - s * 0.14f)
            lineTo(cx, cy + s * 0.04f)
            lineTo(cx - s * 0.34f, cy - s * 0.14f)
            close()
        }
        drawPath(top, color = fill)
        drawPath(top, color = tint, style = stroke)
    }
    // Middle layer
    val mid = Path().apply {
        moveTo(cx - s * 0.32f, cy + s * 0.04f)
        lineTo(cx, cy + s * 0.22f)
        lineTo(cx + s * 0.32f, cy + s * 0.04f)
    }
    drawPath(mid, color = tint.copy(alpha = 0.8f), style = stroke)
    // Bottom layer
    translate(top = sep) {
        val bot = Path().apply {
            moveTo(cx - s * 0.30f, cy + s * 0.20f)
            lineTo(cx, cy + s * 0.36f)
            lineTo(cx + s * 0.30f, cy + s * 0.20f)
        }
        drawPath(bot, color = tint.copy(alpha = 0.55f), style = stroke)
    }
}

private fun DrawScope.drawExpand(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, pulse: Float
) {
    val off = s * (0.28f + 0.05f * pulse)
    val arm = s * 0.16f
    // Top-right corner
    drawPath(Path().apply {
        moveTo(cx + off - arm, cy - off)
        lineTo(cx + off, cy - off)
        lineTo(cx + off, cy - off + arm)
    }, tint, style = stroke)
    drawLine(tint, Offset(cx + s * 0.06f, cy - s * 0.06f), Offset(cx + off, cy - off), stroke.width, StrokeCap.Round)
    // Bottom-left corner
    drawPath(Path().apply {
        moveTo(cx - off + arm, cy + off)
        lineTo(cx - off, cy + off)
        lineTo(cx - off, cy + off - arm)
    }, tint, style = stroke)
    drawLine(tint, Offset(cx - s * 0.06f, cy + s * 0.06f), Offset(cx - off, cy + off), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawDiagnostics(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sweep: Float
) {
    drawRoundRect(fill, Offset(cx - s * 0.35f, cy - s * 0.30f), Size(s * 0.70f, s * 0.60f), CornerRadius(s * 0.14f, s * 0.14f))
    drawRoundRect(tint.copy(alpha = 0.55f), Offset(cx - s * 0.35f, cy - s * 0.30f), Size(s * 0.70f, s * 0.60f), CornerRadius(s * 0.14f, s * 0.14f), style = stroke)
    val path = Path().apply {
        moveTo(cx - s * 0.28f, cy)
        lineTo(cx - s * 0.12f, cy)
        lineTo(cx - s * 0.04f, cy - s * 0.20f)
        lineTo(cx + s * 0.06f, cy + s * 0.20f)
        lineTo(cx + s * 0.14f, cy)
        lineTo(cx + s * 0.28f, cy)
    }
    drawPath(path, color = tint, style = stroke)
    // Traveling heartbeat dot
    val px = cx - s * 0.28f + sweep * s * 0.56f
    drawCircle(tint, s * 0.05f, Offset(px, cy))
}

private fun DrawScope.drawBolt(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    scale(0.95f + 0.08f * pulse, pivot = Offset(cx, cy)) {
        val path = Path().apply {
            moveTo(cx + s * 0.06f, cy - s * 0.36f)
            lineTo(cx - s * 0.24f, cy + s * 0.04f)
            lineTo(cx - s * 0.02f, cy + s * 0.04f)
            lineTo(cx - s * 0.08f, cy + s * 0.36f)
            lineTo(cx + s * 0.24f, cy - s * 0.04f)
            lineTo(cx + s * 0.02f, cy - s * 0.04f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
    }
}

private fun DrawScope.drawMoon(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, pulse: Float
) {
    rotate(degrees = sway * 7f, pivot = Offset(cx, cy)) {
        val moon = Path().apply {
            moveTo(cx + s * 0.08f, cy - s * 0.33f)
            cubicTo(cx - s * 0.32f, cy - s * 0.32f, cx - s * 0.36f, cy + s * 0.28f, cx + s * 0.10f, cy + s * 0.33f)
            cubicTo(cx + s * 0.28f, cy + s * 0.34f, cx + s * 0.34f, cy + s * 0.16f, cx + s * 0.30f, cy + s * 0.12f)
            cubicTo(cx + s * 0.04f, cy + s * 0.18f, cx - s * 0.12f, cy - s * 0.08f, cx + s * 0.08f, cy - s * 0.33f)
            close()
        }
        drawPath(moon, color = fill)
        drawPath(moon, color = tint, style = stroke)
    }
    // Twinkling companion star
    drawCircle(tint.copy(alpha = 0.35f + 0.65f * pulse), s * (0.04f + 0.02f * pulse), Offset(cx + s * 0.26f, cy - s * 0.22f))
}

private fun DrawScope.drawSun(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    spin: Float, pulse: Float
) {
    val r = s * (0.18f + 0.02f * pulse)
    drawCircle(color = fill, radius = r, center = Offset(cx, cy))
    drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)
    rotate(degrees = spin, pivot = Offset(cx, cy)) {
        for (i in 0 until 8) {
            val a = (i * PI / 4.0).toFloat()
            val p1 = Offset(cx + cos(a) * s * 0.28f, cy + sin(a) * s * 0.28f)
            val p2 = Offset(cx + cos(a) * s * 0.38f, cy + sin(a) * s * 0.38f)
            drawLine(tint, p1, p2, stroke.width * 0.9f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawAutoTheme(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, spin: Float
) {
    val r = s * 0.34f
    rotate(degrees = spin * 0.5f, pivot = Offset(cx, cy)) {
        drawCircle(tint, r, Offset(cx, cy), style = stroke)
        drawArc(fill, -90f, 180f, true, Offset(cx - r, cy - r), Size(r * 2f, r * 2f))
        drawArc(tint, -90f, 180f, true, Offset(cx - r, cy - r), Size(r * 2f, r * 2f))
    }
}

private fun DrawScope.drawSend(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    translate(left = sway * s * 0.035f, top = -sway * s * 0.035f) {
        val path = Path().apply {
            moveTo(cx + s * 0.34f, cy - s * 0.30f)
            lineTo(cx - s * 0.34f, cy - s * 0.02f)
            lineTo(cx - s * 0.04f, cy + s * 0.08f)
            lineTo(cx + s * 0.08f, cy + s * 0.34f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
        drawLine(tint, Offset(cx - s * 0.04f, cy + s * 0.08f), Offset(cx + s * 0.32f, cy - s * 0.28f), stroke.width * 0.85f, StrokeCap.Round)
    }
}

private fun DrawScope.drawTrash(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    // Lid pops up & tilts open like Video 4 Trash micro-interaction
    val lift = pulse * s * 0.085f
    val tilt = -pulse * 14f
    rotate(degrees = tilt, pivot = Offset(cx - s * 0.26f, cy - s * 0.18f - lift)) {
        translate(top = -lift) {
            drawLine(tint, Offset(cx - s * 0.31f, cy - s * 0.17f), Offset(cx + s * 0.31f, cy - s * 0.17f), stroke.width * 1.05f, StrokeCap.Round)
            drawLine(tint, Offset(cx - s * 0.11f, cy - s * 0.30f), Offset(cx + s * 0.11f, cy - s * 0.30f), stroke.width, StrokeCap.Round)
            drawLine(tint, Offset(cx - s * 0.11f, cy - s * 0.30f), Offset(cx - s * 0.13f, cy - s * 0.17f), stroke.width * 0.85f, StrokeCap.Round)
            drawLine(tint, Offset(cx + s * 0.11f, cy - s * 0.30f), Offset(cx + s * 0.13f, cy - s * 0.17f), stroke.width * 0.85f, StrokeCap.Round)
        }
    }
    val body = Path().apply {
        moveTo(cx - s * 0.23f, cy - s * 0.09f)
        lineTo(cx - s * 0.18f, cy + s * 0.33f)
        lineTo(cx + s * 0.18f, cy + s * 0.33f)
        lineTo(cx + s * 0.23f, cy - s * 0.09f)
    }
    drawPath(body, color = fill)
    drawPath(body, color = tint, style = stroke)
    drawLine(tint, Offset(cx - s * 0.07f, cy + s * 0.03f), Offset(cx - s * 0.06f, cy + s * 0.23f), stroke.width * 0.82f, StrokeCap.Round)
    drawLine(tint, Offset(cx + s * 0.07f, cy + s * 0.03f), Offset(cx + s * 0.06f, cy + s * 0.23f), stroke.width * 0.82f, StrokeCap.Round)
}

private fun DrawScope.drawEdit(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    rotate(degrees = sway * 5f, pivot = Offset(cx - s * 0.24f, cy + s * 0.28f)) {
        val path = Path().apply {
            moveTo(cx + s * 0.14f, cy - s * 0.32f)
            lineTo(cx + s * 0.32f, cy - s * 0.14f)
            lineTo(cx - s * 0.12f, cy + s * 0.30f)
            lineTo(cx - s * 0.30f, cy + s * 0.30f)
            lineTo(cx - s * 0.30f, cy + s * 0.12f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
    }
}

private fun DrawScope.drawNotes(
    cx: Float, cy: Float, s: Float, tint: Color, stroke: Stroke, sweep: Float
) {
    val ys = listOf(-0.22f, 0f, 0.22f)
    ys.forEachIndexed { idx, frac ->
        val endX = if (idx == 2) 0.12f else 0.30f
        val alpha = 0.55f + 0.45f * sin((sweep + idx * 0.25f) * 2f * PI.toFloat()).coerceAtLeast(0f)
        drawLine(tint.copy(alpha = alpha), Offset(cx - s * 0.30f, cy + s * frac), Offset(cx + s * endX, cy + s * frac), stroke.width * 1.05f, StrokeCap.Round)
    }
}

private fun DrawScope.drawDocument(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sweep: Float
) {
    drawRoundRect(fill, Offset(cx - s * 0.26f, cy - s * 0.35f), Size(s * 0.52f, s * 0.70f), CornerRadius(s * 0.10f, s * 0.10f))
    drawRoundRect(tint, Offset(cx - s * 0.26f, cy - s * 0.35f), Size(s * 0.52f, s * 0.70f), CornerRadius(s * 0.10f, s * 0.10f), style = stroke)
    val a1 = 0.45f + 0.55f * sin(sweep * 2f * PI.toFloat()).coerceAtLeast(0f)
    drawLine(tint.copy(alpha = a1), Offset(cx - s * 0.14f, cy - s * 0.10f), Offset(cx + s * 0.14f, cy - s * 0.10f), stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.75f), Offset(cx - s * 0.14f, cy + s * 0.08f), Offset(cx + s * 0.14f, cy + s * 0.08f), stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.55f), Offset(cx - s * 0.14f, cy + s * 0.22f), Offset(cx + s * 0.04f, cy + s * 0.22f), stroke.width * 0.85f, StrokeCap.Round)
}

private fun DrawScope.drawUpload(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    // Tray
    drawPath(Path().apply {
        moveTo(cx - s * 0.32f, cy + s * 0.14f)
        lineTo(cx - s * 0.32f, cy + s * 0.32f)
        lineTo(cx + s * 0.32f, cy + s * 0.32f)
        lineTo(cx + s * 0.32f, cy + s * 0.14f)
    }, tint, style = stroke)
    // Floating upward arrow
    translate(top = sway * s * 0.045f) {
        drawLine(tint, Offset(cx, cy + s * 0.16f), Offset(cx, cy - s * 0.30f), stroke.width * 1.1f, StrokeCap.Round)
        drawPath(Path().apply {
            moveTo(cx - s * 0.18f, cy - s * 0.12f)
            lineTo(cx, cy - s * 0.32f)
            lineTo(cx + s * 0.18f, cy - s * 0.12f)
        }, tint, style = stroke)
    }
    drawCircle(fill, s * 0.08f, Offset(cx, cy + s * 0.22f))
}

private fun DrawScope.drawShare(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val left = Offset(cx - s * 0.24f, cy)
    val tr = Offset(cx + s * 0.22f, cy - s * 0.24f)
    val br = Offset(cx + s * 0.22f, cy + s * 0.24f)
    drawLine(tint.copy(alpha = 0.7f), left, tr, stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.7f), left, br, stroke.width * 0.85f, StrokeCap.Round)
    val r = s * (0.09f + 0.018f * pulse)
    drawCircle(fill, r * 1.25f, left)
    drawCircle(tint, r, left)
    drawCircle(tint, r, tr)
    drawCircle(tint, r, br)
}

private fun DrawScope.drawFolder(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    // Back folder tab
    val back = Path().apply {
        moveTo(cx - s * 0.34f, cy - s * 0.23f)
        lineTo(cx - s * 0.09f, cy - s * 0.23f)
        lineTo(cx + s * 0.01f, cy - s * 0.13f)
        lineTo(cx + s * 0.34f, cy - s * 0.13f)
        lineTo(cx + s * 0.34f, cy + s * 0.27f)
        lineTo(cx - s * 0.34f, cy + s * 0.27f)
        close()
    }
    drawPath(back, color = fill.copy(alpha = 0.20f))
    drawPath(back, color = tint, style = stroke)
    // Peeking inner sheet sliding up gently (like Open/Folder micro-interaction)
    val peek = pulse * s * 0.065f
    drawLine(tint.copy(alpha = 0.55f + 0.45f * pulse), Offset(cx - s * 0.20f, cy - s * 0.02f - peek), Offset(cx + s * 0.20f, cy - s * 0.02f - peek), stroke.width * 0.8f, StrokeCap.Round)
    // Front opening flap
    val frontY = cy + s * (0.04f + 0.04f * pulse)
    val front = Path().apply {
        moveTo(cx - s * 0.34f, cy + s * 0.27f)
        lineTo(cx - s * 0.27f, frontY)
        lineTo(cx + s * 0.37f, frontY)
        lineTo(cx + s * 0.34f, cy + s * 0.27f)
        close()
    }
    drawPath(front, color = fill.copy(alpha = 0.38f + 0.20f * pulse))
    drawPath(front, color = tint, style = stroke)
}

private fun DrawScope.drawSchool(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    translate(top = sway * s * 0.025f) {
        val cap = Path().apply {
            moveTo(cx, cy - s * 0.28f)
            lineTo(cx + s * 0.38f, cy - s * 0.08f)
            lineTo(cx, cy + s * 0.12f)
            lineTo(cx - s * 0.38f, cy - s * 0.08f)
            close()
        }
        drawPath(cap, color = fill)
        drawPath(cap, color = tint, style = stroke)
        drawPath(Path().apply {
            moveTo(cx - s * 0.22f, cy + s * 0.02f)
            lineTo(cx - s * 0.22f, cy + s * 0.22f)
            quadraticTo(cx, cy + s * 0.34f, cx + s * 0.22f, cy + s * 0.22f)
            lineTo(cx + s * 0.22f, cy + s * 0.02f)
        }, tint, style = stroke)
    }
}

private fun DrawScope.drawStar(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    spin: Float, pulse: Float
) {
    rotate(degrees = sin(spin * PI.toFloat() / 180f) * 8f, pivot = Offset(cx, cy)) {
        scale(0.92f + 0.12f * pulse, pivot = Offset(cx, cy)) {
            val outer = s * 0.35f
            val inner = s * 0.15f
            val path = Path()
            for (i in 0 until 10) {
                val a = (i * PI / 5.0 - PI / 2.0).toFloat()
                val rad = if (i % 2 == 0) outer else inner
                val x = cx + cos(a) * rad
                val y = cy + sin(a) * rad
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = fill)
            drawPath(path, color = tint, style = stroke)
        }
    }
}

private fun DrawScope.drawWarning(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    scale(0.95f + 0.08f * pulse, pivot = Offset(cx, cy)) {
        val tri = Path().apply {
            moveTo(cx, cy - s * 0.34f)
            lineTo(cx + s * 0.36f, cy + s * 0.30f)
            lineTo(cx - s * 0.36f, cy + s * 0.30f)
            close()
        }
        drawPath(tri, color = fill)
        drawPath(tri, color = tint, style = stroke)
        drawLine(tint, Offset(cx, cy - s * 0.10f), Offset(cx, cy + s * 0.10f), stroke.width * 1.1f, StrokeCap.Round)
        drawCircle(tint, s * 0.045f, Offset(cx, cy + s * 0.21f))
    }
}

private fun DrawScope.drawError(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val r = s * (0.34f + 0.02f * pulse)
    drawCircle(color = fill, radius = r, center = Offset(cx, cy))
    drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)
    drawLine(tint, Offset(cx, cy - s * 0.16f), Offset(cx, cy + s * 0.04f), stroke.width * 1.1f, StrokeCap.Round)
    drawCircle(tint, s * 0.045f, Offset(cx, cy + s * 0.17f))
}

private fun DrawScope.drawLocation(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    translate(top = sway * s * 0.035f) {
        val path = Path().apply {
            moveTo(cx, cy + s * 0.36f)
            cubicTo(cx - s * 0.30f, cy + s * 0.10f, cx - s * 0.30f, cy - s * 0.32f, cx, cy - s * 0.34f)
            cubicTo(cx + s * 0.30f, cy - s * 0.32f, cx + s * 0.30f, cy + s * 0.10f, cx, cy + s * 0.36f)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = tint, style = stroke)
        drawCircle(tint, s * 0.10f, Offset(cx, cy - s * 0.08f), style = stroke)
    }
}

private fun DrawScope.drawPerson(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    drawCircle(fill, s * 0.15f, Offset(cx, cy - s * 0.16f))
    drawCircle(tint, s * 0.14f, Offset(cx, cy - s * 0.16f), style = stroke)
    drawArc(
        tint,
        startAngle = 190f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.30f, cy + s * (0.04f - 0.015f * pulse)),
        size = Size(s * 0.60f, s * 0.56f),
        style = stroke
    )
}

private fun DrawScope.drawEye(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val path = Path().apply {
        moveTo(cx - s * 0.36f, cy)
        quadraticTo(cx, cy - s * 0.30f, cx + s * 0.36f, cy)
        quadraticTo(cx, cy + s * 0.30f, cx - s * 0.36f, cy)
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = tint, style = stroke)
    drawCircle(tint, s * (0.10f + 0.025f * pulse), Offset(cx, cy))
}

private fun DrawScope.drawPhone(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, sway: Float
) {
    rotate(degrees = sway * 5f, pivot = Offset(cx, cy)) {
        drawRoundRect(fill, Offset(cx - s * 0.21f, cy - s * 0.35f), Size(s * 0.42f, s * 0.70f), CornerRadius(s * 0.10f, s * 0.10f))
        drawRoundRect(tint, Offset(cx - s * 0.21f, cy - s * 0.35f), Size(s * 0.42f, s * 0.70f), CornerRadius(s * 0.10f, s * 0.10f), style = stroke)
        drawLine(tint, Offset(cx - s * 0.08f, cy + s * 0.24f), Offset(cx + s * 0.08f, cy + s * 0.24f), stroke.width * 0.85f, StrokeCap.Round)
    }
}

private fun DrawScope.drawSpa(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    sway: Float, pulse: Float
) {
    rotate(degrees = sway * 6f, pivot = Offset(cx, cy + s * 0.22f)) {
        val center = Path().apply {
            moveTo(cx, cy - s * 0.32f)
            cubicTo(cx + s * 0.20f, cy - s * 0.10f, cx + s * 0.16f, cy + s * 0.20f, cx, cy + s * 0.26f)
            cubicTo(cx - s * 0.16f, cy + s * 0.20f, cx - s * 0.20f, cy - s * 0.10f, cx, cy - s * 0.32f)
            close()
        }
        drawPath(center, color = fill.copy(alpha = 0.28f + 0.18f * pulse))
        drawPath(center, color = tint, style = stroke)
        drawArc(tint, 190f, 110f, false, Offset(cx - s * 0.38f, cy - s * 0.08f), Size(s * 0.44f, s * 0.38f), style = stroke)
        drawArc(tint, -120f, 110f, false, Offset(cx - s * 0.06f, cy - s * 0.08f), Size(s * 0.44f, s * 0.38f), style = stroke)
    }
}

private fun DrawScope.drawLockCheck(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val r = s * 0.34f
    drawCircle(fill.copy(alpha = 0.22f + 0.18f * pulse), r * (1.0f + 0.06f * pulse), Offset(cx, cy))
    // Animated lifting shackle (inspired by Unlock micro-interaction)
    val lift = pulse * s * 0.06f
    translate(top = -lift) {
        drawArc(tint, 180f, 180f, false, Offset(cx - s * 0.16f, cy - s * 0.34f), Size(s * 0.32f, s * 0.34f), style = stroke)
    }
    drawRoundRect(tint, Offset(cx - s * 0.26f, cy - s * 0.05f), Size(s * 0.52f, s * 0.39f), CornerRadius(s * 0.11f, s * 0.11f), style = stroke)
    drawLine(tint, Offset(cx - s * 0.09f, cy + s * 0.15f), Offset(cx - s * 0.01f, cy + s * 0.22f), stroke.width * 0.95f, StrokeCap.Round)
    drawLine(tint, Offset(cx - s * 0.01f, cy + s * 0.22f), Offset(cx + s * 0.12f, cy + s * 0.09f), stroke.width * 0.95f, StrokeCap.Round)
}

private fun DrawScope.drawLibrary(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    pulse: Float, active: Boolean
) {
    // Sleek 3-spine shelf / archive icon with subtle breathing book lift when active
    val baseTop = cy - s * 0.30f
    val bookH = s * 0.60f
    val corner = CornerRadius(s * 0.06f, s * 0.06f)
    val leftLift = if (active) pulse * s * 0.045f else 0f
    val midLift = if (active) (1f - pulse) * s * 0.03f else 0f

    // Left book spine
    val b1X = cx - s * 0.33f
    val b1W = s * 0.16f
    if (active) {
        drawRoundRect(fill.copy(alpha = 0.26f), Offset(b1X, baseTop - leftLift), Size(b1W, bookH), corner)
    }
    drawRoundRect(tint, Offset(b1X, baseTop - leftLift), Size(b1W, bookH), corner, style = stroke)

    // Middle book spine
    val b2X = cx - s * 0.10f
    val b2W = s * 0.16f
    drawRoundRect(fill.copy(alpha = if (active) 0.36f else 0.18f), Offset(b2X, baseTop + s * 0.05f - midLift), Size(b2W, bookH - s * 0.05f), corner)
    drawRoundRect(tint, Offset(b2X, baseTop + s * 0.05f - midLift), Size(b2W, bookH - s * 0.05f), corner, style = stroke)

    // Right tilted book spine
    rotate(degrees = if (active) -11f - pulse * 5f else -10f, pivot = Offset(cx + s * 0.22f, cy + s * 0.29f)) {
        val b3X = cx + s * 0.14f
        val b3W = s * 0.16f
        drawRoundRect(fill.copy(alpha = if (active) 0.24f else 0.12f), Offset(b3X, baseTop + s * 0.04f), Size(b3W, bookH - s * 0.04f), corner)
        drawRoundRect(tint, Offset(b3X, baseTop + s * 0.04f), Size(b3W, bookH - s * 0.04f), corner, style = stroke)
    }

    // Subtle shelf base line
    drawLine(tint.copy(alpha = 0.72f), Offset(cx - s * 0.38f, cy + s * 0.35f), Offset(cx + s * 0.38f, cy + s * 0.35f), stroke.width * 0.9f, StrokeCap.Round)
}

private fun DrawScope.drawPhoto(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val left = cx - s * 0.34f
    val top = cy - s * 0.28f
    val w = s * 0.68f
    val h = s * 0.56f
    val corner = CornerRadius(s * 0.12f, s * 0.12f)
    drawRoundRect(fill.copy(alpha = 0.25f), Offset(left, top), Size(w, h), corner)
    drawRoundRect(tint, Offset(left, top), Size(w, h), corner, style = stroke)
    // Glowing sun dot
    drawCircle(tint.copy(alpha = 0.70f + 0.30f * pulse), s * (0.065f + 0.012f * pulse), Offset(left + w * 0.28f, top + h * 0.30f))
    // Mountain ridge
    val ridge = Path().apply {
        moveTo(left + s * 0.05f, top + h - s * 0.06f)
        lineTo(left + w * 0.42f, top + h * 0.48f)
        lineTo(left + w * 0.64f, top + h * 0.72f)
        lineTo(left + w * 0.78f, top + h * 0.56f)
        lineTo(left + w - s * 0.05f, top + h - s * 0.06f)
    }
    drawPath(ridge, color = tint, style = stroke)
}

private fun DrawScope.drawVideo(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke, pulse: Float
) {
    val left = cx - s * 0.35f
    val top = cy - s * 0.26f
    val w = s * 0.70f
    val h = s * 0.52f
    val corner = CornerRadius(s * 0.13f, s * 0.13f)
    drawRoundRect(fill.copy(alpha = 0.24f), Offset(left, top), Size(w, h), corner)
    drawRoundRect(tint, Offset(left, top), Size(w, h), corner, style = stroke)
    scale(0.95f + 0.10f * pulse, pivot = Offset(cx, cy)) {
        val play = Path().apply {
            moveTo(cx - s * 0.08f, cy - s * 0.12f)
            lineTo(cx + s * 0.14f, cy)
            lineTo(cx - s * 0.08f, cy + s * 0.12f)
            close()
        }
        drawPath(play, color = tint)
    }
}

private fun DrawScope.drawDashboard(
    cx: Float, cy: Float, s: Float, tint: Color, fill: Color, stroke: Stroke,
    wave: Float, active: Boolean
) {
    val barW = s * 0.17f
    val corner = CornerRadius(s * 0.06f, s * 0.06f)
    val base = cy + s * 0.34f
    val p1 = if (active) (0.75f + 0.25f * sin(wave)) else 0.8f
    val p2 = if (active) (0.75f + 0.25f * sin(wave + 1.5f)) else 1f
    val p3 = if (active) (0.75f + 0.25f * sin(wave + 3.0f)) else 0.9f
    val h1 = s * 0.34f * p1
    val h2 = s * 0.64f * p2
    val h3 = s * 0.48f * p3
    drawRoundRect(fill.copy(alpha = 0.35f), Offset(cx - s * 0.33f, base - h1), Size(barW, h1), corner)
    drawRoundRect(tint, Offset(cx - s * 0.33f, base - h1), Size(barW, h1), corner, style = stroke)
    drawRoundRect(fill.copy(alpha = 0.45f), Offset(cx - barW / 2f, base - h2), Size(barW, h2), corner)
    drawRoundRect(tint, Offset(cx - barW / 2f, base - h2), Size(barW, h2), corner, style = stroke)
    drawRoundRect(fill.copy(alpha = 0.35f), Offset(cx + s * 0.16f, base - h3), Size(barW, h3), corner)
    drawRoundRect(tint, Offset(cx + s * 0.16f, base - h3), Size(barW, h3), corner, style = stroke)
}


