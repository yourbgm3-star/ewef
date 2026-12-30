package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppTab
import com.example.ui.theme.EmeThemeTokens

/**
 * Full-bleed atmospheric backdrop giving translucent liquid glass cards subtle light
 * refraction and depth in both Light (Kunduzgi) and Dark (Tungi) themes.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val c = EmeThemeTokens.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(c.bgBase, c.bgBaseAlt, c.bgBase)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top-left luminous ambient orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c.bgOrbPrimary, Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.08f),
                    radius = w * 0.78f
                ),
                center = Offset(w * 0.14f, h * 0.08f),
                radius = w * 0.78f
            )

            // Right-middle subtle cool orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c.bgOrbSecondary, Color.Transparent),
                    center = Offset(w * 0.92f, h * 0.42f),
                    radius = w * 0.68f
                ),
                center = Offset(w * 0.92f, h * 0.42f),
                radius = w * 0.68f
            )

            // Bottom-left horizon glow behind floating navigation dock
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c.bgOrbTertiary, Color.Transparent),
                    center = Offset(w * 0.30f, h * 0.92f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.30f, h * 0.92f),
                radius = w * 0.72f
            )
        }
        content()
    }
}

/**
 * Multi-layered optical glass surface with specular top sheen and directional rim border.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color? = null,
    borderTopColor: Color? = null,
    borderBottomColor: Color? = null,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val c = EmeThemeTokens.colors
    val fillColor = containerColor ?: c.glassSurface
    val rimTop = borderTopColor ?: c.glassRimTop
    val rimBottom = borderBottomColor ?: c.glassRimBottom

    Box(
        modifier = modifier
            .then(
                if (elevation > 0.dp) {
                    Modifier.shadow(
                        elevation = elevation,
                        shape = shape,
                        ambientColor = c.shadowAmbient,
                        spotColor = c.shadowAmbient
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(fillColor)
            .background(
                Brush.verticalGradient(
                    colors = listOf(c.glassSheenTop, c.glassSheenBottom)
                )
            )
            .border(
                width = borderWidth,
                brush = Brush.linearGradient(
                    colors = listOf(rimTop, c.hairline, rimBottom)
                ),
                shape = shape
            ),
        content = content
    )
}

/**
 * Rounded liquid glass card matching the reference layout geometry.
 */
@Composable
fun EmeCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    cornerRadius: Dp = 22.dp,
    content: @Composable () -> Unit
) {
    val c = EmeThemeTokens.colors
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        containerColor = containerColor ?: c.glassSurface,
        borderTopColor = borderColor ?: c.glassRimTop,
        borderBottomColor = borderColor ?: c.glassRimBottom,
        borderWidth = 0.9.dp,
        elevation = if (c.isDark) 0.dp else 6.dp
    ) {
        content()
    }
}

/**
 * Tactile optical glass toggle switch with protruding frosted lens thumb.
 */
@Composable
fun EmeToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val c = EmeThemeTokens.colors
    val trackColor by animateColorAsState(
        targetValue = if (checked) c.primary else c.switchTrackOff,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 23.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switch_thumb"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (checked) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "switch_thumb_scale"
    )

    Box(
        modifier = modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .size(width = 56.dp, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        // Inner capsule track
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(trackColor)
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (checked) 0.35f else 0.16f),
                            Color.Black.copy(alpha = 0.18f)
                        )
                    ),
                    shape = RoundedCornerShape(13.dp)
                )
        )
        // Protruding optical glass lens thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(31.dp)
                .scale(thumbScale)
                .shadow(
                    elevation = 7.dp,
                    shape = CircleShape,
                    ambientColor = if (checked) c.primary.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.45f),
                    spotColor = if (checked) c.primary.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.98f),
                            Color(0xFFEAF2FF).copy(alpha = 0.90f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White, Color.White.copy(alpha = 0.25f))
                    ),
                    shape = CircleShape
                )
        )
    }
}

/**
 * Physical Light/Dark frosted glass pill toggle with overhanging refractive lens thumb
 * and animated Sun/Moon icon.
 */
@Composable
fun EmeThemeGlassToggle(
    isDark: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    lightLabel: String = "Yorug'",
    darkLabel: String = "Tungi",
    testTag: String = "theme_glass_toggle"
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (isDark) 62.dp else (-4).dp,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "theme_lens_offset"
    )
    val trackTop by animateColorAsState(
        targetValue = if (isDark) Color(0xFF0E1420) else Color(0xFFC9D4E6),
        label = "theme_track_top"
    )
    val trackBottom by animateColorAsState(
        targetValue = if (isDark) Color(0xFF1D273B) else Color(0xFFE7EEF9),
        label = "theme_track_bot"
    )
    val textTint by animateColorAsState(
        targetValue = if (isDark) Color.White.copy(alpha = 0.88f) else Color(0xFF0F172A),
        label = "theme_label_tint"
    )

    Box(
        modifier = modifier
            .height(50.dp)
            .width(108.dp)
            .testTag(testTag)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onToggle(!isDark) },
        contentAlignment = Alignment.CenterStart
    ) {
        // Track capsule
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .shadow(
                    elevation = if (isDark) 10.dp else 6.dp,
                    shape = RoundedCornerShape(19.dp),
                    ambientColor = if (isDark) Color.Black.copy(alpha = 0.7f) else Color(0xFF334155).copy(alpha = 0.25f),
                    spotColor = if (isDark) Color.Black.copy(alpha = 0.7f) else Color(0xFF334155).copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(19.dp))
                .background(Brush.verticalGradient(listOf(trackTop, trackBottom)))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.24f else 0.90f),
                            Color.White.copy(alpha = 0.05f)
                        )
                    ),
                    shape = RoundedCornerShape(19.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isDark) Arrangement.Start else Arrangement.End
            ) {
                Text(
                    text = if (isDark) darkLabel else lightLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    ),
                    color = textTint,
                    maxLines = 1
                )
            }
        }

        // Overhanging frosted optical glass lens orb holding animated Sun/Moon
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(48.dp)
                .shadow(
                    elevation = if (isDark) 14.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF64748B).copy(alpha = 0.35f),
                    spotColor = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.9f)
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(
                                Color(0xFF28354E).copy(alpha = 0.84f),
                                Color(0xFF0E1524).copy(alpha = 0.92f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.95f),
                                Color(0xFFDCE6F5).copy(alpha = 0.78f)
                            )
                        }
                    )
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.58f else 0.98f),
                            Color(0xFF60A5FA).copy(alpha = if (isDark) 0.25f else 0.30f),
                            Color.White.copy(alpha = if (isDark) 0.14f else 0.45f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            EmeAnimatedIcon(
                kind = if (isDark) EmeIconKind.MOON else EmeIconKind.SUN,
                size = 21.dp,
                tint = if (isDark) Color.White else Color(0xFF1D4ED8),
                accentTint = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.32f) else Color(0xFF3B82F6).copy(alpha = 0.20f),
                active = true,
                contentDescription = if (isDark) darkLabel else lightLabel
            )
        }
    }
}

/**
 * Rounded square icon badge used in Settings rows with subtle inner sheen.
 */
@Composable
fun SettingsIconBadge(
    icon: ImageVector,
    backgroundColor: Color,
    iconTint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(35.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        backgroundColor.copy(alpha = 0.96f),
                        backgroundColor.copy(alpha = 0.80f)
                    )
                )
            )
            .border(0.6.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Liquid glass segmented control with smooth sliding capsule indicator.
 */
@Composable
fun EmeSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector>? = null,
    animatedIcons: List<EmeIconKind>? = null,
    testTagPrefix: String = "segment"
) {
    val c = EmeThemeTokens.colors
    if (options.isEmpty()) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.segmentTrack)
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(c.glassRimBottom, c.hairline)),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, options.lastIndex),
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "seg_indicator"
        )

        // Sliding liquid glass capsule
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (c.isDark) 0.dp else 4.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = c.shadowAmbient,
                    spotColor = c.shadowAmbient
                )
                .clip(RoundedCornerShape(20.dp))
                .background(c.segmentActive)
                .border(
                    width = 0.7.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (c.isDark) 0.24f else 0.9f), Color.Transparent)
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val tintColor by animateColorAsState(
                    targetValue = if (selected) Color.White else c.textSecondary,
                    label = "seg_text"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(index) }
                        .testTag("${testTagPrefix}_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val animIcon = animatedIcons?.getOrNull(index)
                    val icon = icons?.getOrNull(index)
                    if (animIcon != null) {
                        EmeAnimatedIcon(
                            kind = animIcon,
                            size = 16.dp,
                            tint = tintColor,
                            active = selected
                        )
                        Spacer(Modifier.width(5.dp))
                    } else if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tintColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 13.sp
                        ),
                        color = tintColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Floating translucent optical glass dock with an overhanging refractive sliding lens bubble
 * and separate floating glass '+' sphere.
 */
@Composable
fun EmeFloatingBottomBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val tabIndex = AppTab.entries.indexOf(currentTab)
    val fabInteraction = remember { MutableInteractionSource() }
    val fabPressed by fabInteraction.collectIsPressedAsState()
    val fabScale by animateFloatAsState(
        targetValue = if (fabPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "fab_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Floating Optical Glass Pill Dock (outer Box allows refractive lens to slightly overhang vertically)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(66.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val tabCount = AppTab.entries.size.coerceAtLeast(1)
            val pillWidth = (maxWidth - 6.dp) / tabCount.toFloat()
            val lensWidth = pillWidth + 6.dp
            val pillOffset by animateDpAsState(
                targetValue = (pillWidth * tabIndex).coerceAtLeast(0.dp),
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "dock_pill_offset"
            )

            // Frosted Glass Track Background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .shadow(
                        elevation = if (c.isDark) 22.dp else 16.dp,
                        shape = RoundedCornerShape(31.dp),
                        ambientColor = c.glassBarShadow,
                        spotColor = c.glassBarShadow
                    )
                    .clip(RoundedCornerShape(31.dp))
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(c.glassBarBgTop, c.glassBarBgBottom)
                        )
                    )
                    .border(
                        width = 1.15.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                c.glassRimTop,
                                c.hairline,
                                c.glassRimBottom
                            )
                        ),
                        shape = RoundedCornerShape(31.dp)
                    )
            )

            // Subtle top specular highlight streak across bar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 3.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (c.isDark) 0.42f else 0.90f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Overhanging Refractive Glass Lens Bubble gliding beneath the active tab
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(lensWidth)
                    .height(66.dp)
                    .shadow(
                        elevation = if (c.isDark) 16.dp else 10.dp,
                        shape = RoundedCornerShape(33.dp),
                        ambientColor = c.primary.copy(alpha = if (c.isDark) 0.55f else 0.30f),
                        spotColor = c.primary.copy(alpha = if (c.isDark) 0.65f else 0.35f)
                    )
                    .clip(RoundedCornerShape(33.dp))
                    .background(
                        Brush.radialGradient(
                            colors = if (c.isDark) {
                                listOf(
                                    Color(0xFF3B82F6).copy(alpha = 0.36f),
                                    Color(0xFF1D4ED8).copy(alpha = 0.24f),
                                    Color(0xFF0F172A).copy(alpha = 0.50f)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.92f),
                                    Color(0xFFDBEAFE).copy(alpha = 0.68f)
                                )
                            }
                        )
                    )
                    .border(
                        width = 1.25.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (c.isDark) 0.62f else 0.98f),
                                Color(0xFF60A5FA).copy(alpha = if (c.isDark) 0.42f else 0.38f),
                                Color.White.copy(alpha = if (c.isDark) 0.16f else 0.55f)
                            )
                        ),
                        shape = RoundedCornerShape(33.dp)
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 3.dp)
            ) {
                BottomNavItem(
                    label = "Bugun",
                    selected = currentTab == AppTab.TODAY,
                    iconKind = EmeIconKind.HOME,
                    testTag = "nav_today",
                    onClick = { onTabSelected(AppTab.TODAY) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = "Kalendar",
                    selected = currentTab == AppTab.CALENDAR,
                    iconKind = EmeIconKind.CALENDAR,
                    testTag = "nav_calendar",
                    onClick = { onTabSelected(AppTab.CALENDAR) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = "Lecture",
                    selected = currentTab == AppTab.LECTURE,
                    iconKind = EmeIconKind.LECTURE_MIC,
                    testTag = "nav_lecture",
                    onClick = { onTabSelected(AppTab.LECTURE) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = "Diqqat",
                    selected = currentTab == AppTab.FOCUS,
                    iconKind = EmeIconKind.FOCUS_TIMER,
                    testTag = "nav_focus",
                    onClick = { onTabSelected(AppTab.FOCUS) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = "Kutubxona",
                    selected = currentTab == AppTab.LIBRARY,
                    iconKind = EmeIconKind.LIBRARY,
                    testTag = "nav_library",
                    onClick = { onTabSelected(AppTab.LIBRARY) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = "Sozlama",
                    selected = currentTab == AppTab.SETTINGS,
                    iconKind = EmeIconKind.SETTINGS_GEAR,
                    testTag = "nav_settings",
                    onClick = { onTabSelected(AppTab.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Circular Frosted Optical Glass '+' Sphere FAB
        Surface(
            modifier = Modifier
                .size(52.dp)
                .scale(fabScale)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = c.primary.copy(alpha = 0.55f),
                    spotColor = c.primary.copy(alpha = 0.65f)
                )
                .testTag("fab_add_reminder"),
            shape = CircleShape,
            color = c.fabContainer,
            border = BorderStroke(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.72f),
                        Color(0xFF60A5FA).copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            ),
            interactionSource = fabInteraction,
            onClick = onAddClick
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(24f, 18f),
                            radius = 90f
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.ADD,
                    contentDescription = "Qo'shish",
                    tint = c.fabContent,
                    size = 28.dp,
                    active = true
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selected: Boolean,
    iconKind: EmeIconKind,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            if (c.isDark) Color.White else c.primaryBright
        } else {
            c.textPrimary.copy(alpha = 0.68f)
        },
        label = "nav_color"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 0.96f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "nav_icon_scale"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(28.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.scale(iconScale)) {
            EmeAnimatedIcon(
                kind = iconKind,
                contentDescription = label,
                tint = contentColor,
                accentTint = if (selected) c.primaryBright.copy(alpha = 0.34f) else contentColor.copy(alpha = 0.08f),
                active = selected,
                size = 21.dp
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 8.sp,
                letterSpacing = (-0.25).sp
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Circular optical glass icon button matching header search and back buttons.
 */
@Composable
fun GlassCircleButton(
    iconKind: EmeIconKind,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
    tint: Color? = null
) {
    val c = EmeThemeTokens.colors
    Surface(
        modifier = modifier
            .size(48.dp)
            .shadow(
                elevation = if (c.isDark) 0.dp else 6.dp,
                shape = CircleShape,
                ambientColor = c.shadowAmbient,
                spotColor = c.shadowAmbient
            )
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        shape = CircleShape,
        color = c.glassSurfaceHigh,
        border = BorderStroke(
            0.95.dp,
            Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
        ),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            EmeAnimatedIcon(
                kind = iconKind,
                contentDescription = contentDescription,
                tint = tint ?: c.textPrimary,
                size = 21.dp
            )
        }
    }
}

@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val c = EmeThemeTokens.colors
    Surface(
        modifier = modifier
            .size(48.dp)
            .shadow(
                elevation = if (c.isDark) 0.dp else 6.dp,
                shape = CircleShape,
                ambientColor = c.shadowAmbient,
                spotColor = c.shadowAmbient
            )
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        shape = CircleShape,
        color = c.glassSurfaceHigh,
        border = BorderStroke(
            0.95.dp,
            Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
        ),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = c.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
