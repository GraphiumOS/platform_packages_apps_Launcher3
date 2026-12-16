/*
 * Copyright (C) 2026 GraphiumOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.launcher3.HotseatDockHelper
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Futuristic Additional Settings studio launched from the App Drawer settings icon
 * (and accessible from Home Settings). Controls optional dock wrapper, dock border,
 * dock open/close animations, surface material, corner geometry, and opacity.
 */
class AdditionalSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val nightModeFlags =
            resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        val isNight = nightModeFlags == android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }

        setContent {
            val isDark = isSystemInDarkTheme()
            val colorScheme =
                if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colorScheme) {
                AdditionalSettingsScreen(
                    isDark = isDark,
                    onBack = { finish() },
                    onOpenHomeSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                )
            }
        }
    }
}

private data class DockStyleOption(
    val id: Int,
    val title: String,
    val subtitle: String,
    val previewStart: Color,
    val previewEnd: Color,
)

@Composable
private fun AdditionalSettingsScreen(
    isDark: Boolean,
    onBack: () -> Unit,
    onOpenHomeSettings: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { LauncherPrefs.get(context) }

    var wrapperEnabled by remember { mutableStateOf(prefs.get(LauncherPrefs.DOCK_WRAPPER_ENABLED)) }
    var borderEnabled by remember { mutableStateOf(prefs.get(LauncherPrefs.DOCK_BORDER_ENABLED)) }
    var animationEnabled by remember {
        mutableStateOf(prefs.get(LauncherPrefs.DOCK_ANIMATION_ENABLED))
    }
    var dockStyle by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_STYLE)) }
    var cornerRadiusDp by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_CORNER_RADIUS_DP).coerceIn(12, 36))
    }
    var opacityPercent by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_OPACITY_PERCENT).coerceIn(20, 100))
    }
    var borderWidthLevel by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL).coerceIn(0, 2))
    }
    var drawerBlurPercent by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.DRAWER_BLUR_PERCENT).coerceIn(0, 150))
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val canvasBg = if (isDark) Color(0xFF070A10) else Color(0xFFF2F5FA)
    val cardBg = if (isDark) Color(0xFF101521).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.92f)
    val cardBorder =
        if (isDark) Color.White.copy(alpha = 0.09f) else Color(0xFF0F172A).copy(alpha = 0.08f)
    val textPrimary = if (isDark) Color(0xFFF3F6FC) else Color(0xFF0B1220)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF526075)

    val styleOptions =
        remember(primary, tertiary) {
            listOf(
                DockStyleOption(
                    id = HotseatDockHelper.STYLE_GLASS_FROST,
                    title = "Glass Frost",
                    subtitle = "Translucent sheen",
                    previewStart = Color(0xFF8AA4C8),
                    previewEnd = Color(0xFF334155),
                ),
                DockStyleOption(
                    id = HotseatDockHelper.STYLE_NEON_PRISM,
                    title = "Neon Prism",
                    subtitle = "Dual accent halo",
                    previewStart = primary,
                    previewEnd = tertiary,
                ),
                DockStyleOption(
                    id = HotseatDockHelper.STYLE_TONAL,
                    title = "Tonal Surface",
                    subtitle = "Adaptive Monet",
                    previewStart = primary.copy(alpha = 0.7f),
                    previewEnd = Color(0xFF64748B),
                ),
                DockStyleOption(
                    id = HotseatDockHelper.STYLE_STEALTH,
                    title = "Stealth Dark",
                    subtitle = "Smoked obsidian",
                    previewStart = Color(0xFF1E293B),
                    previewEnd = Color(0xFF090C12),
                ),
            )
        }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(canvasBg)
    ) {
        // Subtle futuristic radial ambient aura at the top of the screen
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = if (isDark) 0.16f else 0.11f), Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.08f),
                        radius = size.width * 0.72f,
                    ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.22f, size.height * 0.08f),
            )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(tertiary.copy(alpha = if (isDark) 0.12f else 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.22f),
                        radius = size.width * 0.65f,
                    ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.85f, size.height * 0.22f),
            )
        }

        Column(
            modifier =
                Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Futuristic top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.dp, cardBorder, CircleShape)
                                .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(6.dp)
                                        .clip(CircleShape)
                                        .background(primary)
                            )
                            Text(
                                text = "GRAPHIUM // STUDIO",
                                color = primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.6.sp,
                            )
                        }
                        Text(
                            text = "Additional Settings",
                            color = textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp,
                        )
                    }
                }

                // Quick Home Settings chip
                Row(
                    modifier =
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(primary.copy(alpha = if (isDark) 0.16f else 0.12f))
                            .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenHomeSettings)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_setting),
                        contentDescription = "Home settings",
                        tint = primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Home",
                        color = primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Live Interactive Dock Stage Preview
            LiveDockPreviewCard(
                isDark = isDark,
                wrapperEnabled = wrapperEnabled,
                borderEnabled = borderEnabled,
                animationEnabled = animationEnabled,
                dockStyle = dockStyle,
                cornerRadiusDp = cornerRadiusDp,
                opacityPercent = opacityPercent,
                borderWidthLevel = borderWidthLevel,
                primary = primary,
                tertiary = tertiary,
                cardBorder = cardBorder,
                textSecondary = textSecondary,
            )

            // Section 1: Core Dock Modules
            SectionLabel(text = "CORE MODULES", accent = primary)
            GlassPanel(cardBg = cardBg, cardBorder = cardBorder) {
                FuturisticToggleRow(
                    title = "Floating Dock Wrapper",
                    subtitle = "Sculpted glass capsule behind dock icons",
                    checked = wrapperEnabled,
                    accent = primary,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onCheckedChange = {
                        wrapperEnabled = it
                        prefs.put(LauncherPrefs.DOCK_WRAPPER_ENABLED, it)
                    },
                )
                PanelDivider(cardBorder)
                FuturisticToggleRow(
                    title = "Luminous Dock Border",
                    subtitle = "Crisp adaptive rim around the dock",
                    checked = borderEnabled,
                    accent = primary,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onCheckedChange = {
                        borderEnabled = it
                        prefs.put(LauncherPrefs.DOCK_BORDER_ENABLED, it)
                    },
                )
                PanelDivider(cardBorder)
                FuturisticToggleRow(
                    title = "Open & Close Dock Motion",
                    subtitle = "Spring launch wave & smooth return settle",
                    checked = animationEnabled,
                    accent = primary,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onCheckedChange = {
                        animationEnabled = it
                        prefs.put(LauncherPrefs.DOCK_ANIMATION_ENABLED, it)
                    },
                )
            }

            // Section 2: Surface Architecture
            SectionLabel(text = "DOCK SURFACE STYLE", accent = primary)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                styleOptions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { option ->
                            val selected = dockStyle == option.id
                            val borderColor by
                                animateColorAsState(
                                    targetValue = if (selected) primary else cardBorder,
                                    animationSpec = tween(220),
                                    label = "styleBorder",
                                )
                            Box(
                                modifier =
                                    Modifier.weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (selected) primary.copy(alpha = if (isDark) 0.14f else 0.10f)
                                            else cardBg
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(20.dp),
                                        )
                                        .clickable {
                                            dockStyle = option.id
                                            prefs.put(LauncherPrefs.DOCK_STYLE, option.id)
                                        }
                                        .padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier.size(30.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(option.previewStart, option.previewEnd)
                                                    )
                                                )
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.25f),
                                                    RoundedCornerShape(10.dp),
                                                )
                                    )
                                    Column {
                                        Text(
                                            text = option.title,
                                            color = textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = option.subtitle,
                                            color = textSecondary,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Precision Geometry
            SectionLabel(text = "PRECISION GEOMETRY", accent = primary)
            GlassPanel(cardBg = cardBg, cardBorder = cardBorder) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Corner Radius",
                            color = textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TelemetryBadge(text = "${cornerRadiusDp}dp", accent = primary, isDark = isDark)
                    }
                    Slider(
                        value = cornerRadiusDp.toFloat(),
                        onValueChange = {
                            val v = it.roundToInt().coerceIn(12, 36)
                            cornerRadiusDp = v
                            prefs.put(LauncherPrefs.DOCK_CORNER_RADIUS_DP, v)
                        },
                        valueRange = 12f..36f,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = primary,
                                activeTrackColor = primary,
                                inactiveTrackColor = cardBorder,
                            ),
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val opacityAlpha = if (wrapperEnabled) 1f else 0.45f
                    Column(modifier = Modifier.alpha(opacityAlpha)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Wrapper Opacity",
                                color = textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            TelemetryBadge(
                                text = "${opacityPercent}%",
                                accent = primary,
                                isDark = isDark,
                            )
                        }
                        Slider(
                            value = opacityPercent.toFloat(),
                            enabled = wrapperEnabled,
                            onValueChange = {
                                val v = it.roundToInt().coerceIn(20, 100)
                                opacityPercent = v
                                prefs.put(LauncherPrefs.DOCK_OPACITY_PERCENT, v)
                            },
                            valueRange = 20f..100f,
                            colors =
                                SliderDefaults.colors(
                                    thumbColor = primary,
                                    activeTrackColor = primary,
                                    inactiveTrackColor = cardBorder,
                                ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val borderAlpha = if (borderEnabled) 1f else 0.45f
                    Column(modifier = Modifier.alpha(borderAlpha)) {
                        Text(
                            text = "Border Weight",
                            color = textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val weights = listOf("Subtle", "Crisp", "Bold")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            weights.forEachIndexed { index, label ->
                                val selected = borderWidthLevel == index
                                Box(
                                    modifier =
                                        Modifier.weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (selected) primary.copy(alpha = if (isDark) 0.22f else 0.14f)
                                                else Color.Transparent
                                            )
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) primary else cardBorder,
                                                shape = RoundedCornerShape(14.dp),
                                            )
                                            .clickable(enabled = borderEnabled) {
                                                borderWidthLevel = index
                                                prefs.put(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL, index)
                                            }
                                            .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) primary else textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SectionLabel(text = "APP DRAWER", accent = primary)
            GlassPanel(cardBg = cardBg, cardBorder = cardBorder) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Background Blur",
                            color = textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TelemetryBadge(
                            text = "${drawerBlurPercent}%",
                            accent = primary,
                            isDark = isDark,
                        )
                    }
                    Slider(
                        value = drawerBlurPercent.toFloat(),
                        onValueChange = {
                            val v = it.roundToInt().coerceIn(0, 150)
                            drawerBlurPercent = v
                            prefs.put(LauncherPrefs.DRAWER_BLUR_PERCENT, v)
                        },
                        valueRange = 0f..150f,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = primary,
                                activeTrackColor = primary,
                                inactiveTrackColor = cardBorder,
                            ),
                    )
                    Text(
                        text = "0% turns blur off, 100% is the system default",
                        color = textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }

            // Section 4: System Actions
            GlassPanel(cardBg = cardBg, cardBorder = cardBorder) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable(onClick = onOpenHomeSettings)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Classic Home Settings",
                            color = textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Notification dots, auto-add icons & grid preferences",
                            color = textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = textSecondary,
                    )
                }
                PanelDivider(cardBorder)
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable {
                                wrapperEnabled = true
                                borderEnabled = true
                                animationEnabled = true
                                dockStyle = HotseatDockHelper.STYLE_GLASS_FROST
                                cornerRadiusDp = 28
                                opacityPercent = 72
                                borderWidthLevel = 1
                                prefs.put(LauncherPrefs.DOCK_WRAPPER_ENABLED, true)
                                prefs.put(LauncherPrefs.DOCK_BORDER_ENABLED, true)
                                prefs.put(LauncherPrefs.DOCK_ANIMATION_ENABLED, true)
                                prefs.put(LauncherPrefs.DOCK_STYLE, HotseatDockHelper.STYLE_GLASS_FROST)
                                prefs.put(LauncherPrefs.DOCK_CORNER_RADIUS_DP, 28)
                                prefs.put(LauncherPrefs.DOCK_OPACITY_PERCENT, 72)
                                prefs.put(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL, 1)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "RESET DOCK DEFAULTS",
                        color = primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LiveDockPreviewCard(
    isDark: Boolean,
    wrapperEnabled: Boolean,
    borderEnabled: Boolean,
    animationEnabled: Boolean,
    dockStyle: Int,
    cornerRadiusDp: Int,
    opacityPercent: Int,
    borderWidthLevel: Int,
    primary: Color,
    tertiary: Color,
    cardBorder: Color,
    textSecondary: Color,
) {
    var activeIconIndex by remember { mutableIntStateOf(-1) }
    var launchPulse by remember { mutableStateOf(false) }

    LaunchedEffect(activeIconIndex) {
        if (activeIconIndex >= 0) {
            launchPulse = true
            delay(180L)
            launchPulse = false
            delay(280L)
            activeIconIndex = -1
        }
    }

    val dockScale by
        animateFloatAsState(
            targetValue = if (launchPulse && animationEnabled) 1.03f else 1f,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            label = "previewDockScale",
        )

    val previewIcons =
        remember(primary, tertiary) {
            listOf(
                Color(0xFF38BDF8),
                Color(0xFF818CF8),
                primary,
                Color(0xFF34D399),
                tertiary,
            )
        }

    val surfaceFill =
        when (dockStyle) {
            HotseatDockHelper.STYLE_NEON_PRISM -> Color(0xFF10141E)
            HotseatDockHelper.STYLE_TONAL ->
                if (isDark) Color(0xFF1F2735) else Color(0xFFE4ECF7)
            HotseatDockHelper.STYLE_STEALTH -> Color(0xFF0A0C10)
            else -> if (isDark) Color(0xFF1C2331) else Color(0xFFF6F9FF)
        }.copy(alpha = (opacityPercent / 100f).coerceIn(0.2f, 1f))

    val strokeWidthDp =
        when (borderWidthLevel) {
            0 -> 1.dp
            2 -> 2.25.dp
            else -> 1.5.dp
        }

    val borderBrush =
        when (dockStyle) {
            HotseatDockHelper.STYLE_NEON_PRISM -> Brush.linearGradient(listOf(primary, tertiary))
            HotseatDockHelper.STYLE_GLASS_FROST ->
                Brush.linearGradient(
                    listOf(
                        if (isDark) Color.White.copy(alpha = 0.65f) else primary.copy(alpha = 0.7f),
                        Color.Gray.copy(alpha = 0.35f),
                    )
                )
            HotseatDockHelper.STYLE_STEALTH ->
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.28f), primary.copy(alpha = 0.28f))
                )
            else -> Brush.linearGradient(listOf(primary.copy(alpha = 0.45f), primary.copy(alpha = 0.25f)))
        }

    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(188.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        colors =
                            if (isDark) listOf(Color(0xFF0E1629), Color(0xFF1A1230), Color(0xFF091420))
                            else listOf(Color(0xFFDCE8FF), Color(0xFFE8DCFA), Color(0xFFD5F0F5))
                    )
                )
                .border(1.dp, cardBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Futuristic mini grid accent overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridColor = if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
            val step = 28.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        // Top live status strip
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "LIVE DOCK STAGE",
                color = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF1E293B),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.4.sp,
            )
            Text(
                text = if (animationEnabled) "TAP ICON TO PREVIEW" else "MOTION DISABLED",
                color = primary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
        }

        // Bottom cluster: tight workspace silhouette + tight page indicator + redesigned dock
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Subtle workspace bottom row silhouette showing tight spacing above page indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.alpha(0.32f),
            ) {
                repeat(4) {
                    Box(
                        modifier =
                            Modifier.size(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isDark) Color.White else Color(0xFF1E293B))
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Tight page indicator dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier.width(12.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(primary)
                )
                repeat(2) {
                    Box(
                        modifier =
                            Modifier.size(4.dp)
                                .clip(CircleShape)
                                .background(textSecondary.copy(alpha = 0.45f))
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Live Dock Pill
            val scaledCorner = (cornerRadiusDp * 0.85f).dp
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .graphicsLayer {
                            scaleX = dockScale
                            scaleY = dockScale
                        }
                        .clip(RoundedCornerShape(scaledCorner))
                        .then(
                            if (wrapperEnabled) Modifier.background(surfaceFill)
                            else Modifier
                        )
                        .then(
                            if (borderEnabled) {
                                Modifier.border(
                                    width = strokeWidthDp,
                                    brush = borderBrush,
                                    shape = RoundedCornerShape(scaledCorner),
                                )
                            } else Modifier
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    previewIcons.forEachIndexed { idx, tint ->
                        val dist = if (activeIconIndex >= 0) abs(idx - activeIconIndex) else 99
                        val targetScale =
                            when {
                                !animationEnabled || !launchPulse -> 1f
                                dist == 0 -> 1.18f
                                dist == 1 -> 0.92f
                                dist == 2 -> 0.96f
                                else -> 1f
                            }
                        val targetOffsetY =
                            when {
                                !animationEnabled || !launchPulse -> 0.dp
                                dist == 0 -> (-6).dp
                                dist == 1 -> 2.dp
                                else -> 0.dp
                            }

                        val animScale by
                            animateFloatAsState(
                                targetValue = targetScale,
                                animationSpec =
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                label = "iconScale$idx",
                            )
                        val animOffsetY by
                            animateDpAsState(
                                targetValue = targetOffsetY,
                                animationSpec =
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                label = "iconOffset$idx",
                            )

                        Box(
                            modifier =
                                Modifier.size(38.dp)
                                    .offset(y = animOffsetY)
                                    .graphicsLayer {
                                        scaleX = animScale
                                        scaleY = animScale
                                    }
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(tint, tint.copy(alpha = 0.7f))
                                        )
                                    )
                                    .border(
                                        0.8.dp,
                                        Color.White.copy(alpha = 0.28f),
                                        RoundedCornerShape(13.dp),
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        activeIconIndex = idx
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.size(16.dp)) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.92f),
                                    topLeft = Offset(2f, 2f),
                                    size = Size(size.width - 4f, size.height - 4f),
                                    cornerRadius = CornerRadius(4.dp.toPx()),
                                    style = Stroke(width = 1.8.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Gesture nav pill indicator (very tight below dock!)
            Box(
                modifier =
                    Modifier.width(74.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDark) Color.White.copy(alpha = 0.35f)
                            else Color(0xFF0F172A).copy(alpha = 0.3f)
                        )
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    ) {
        Box(
            modifier =
                Modifier.width(12.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(accent)
        )
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.5.sp,
        )
    }
}

@Composable
private fun GlassPanel(
    cardBg: Color,
    cardBorder: Color,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
    ) {
        content()
    }
}

@Composable
private fun PanelDivider(color: Color) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(1.dp)
                .background(color)
    )
}

@Composable
private fun TelemetryBadge(text: String, accent: Color, isDark: Boolean) {
    Box(
        modifier =
            Modifier.clip(RoundedCornerShape(999.dp))
                .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun FuturisticToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    val trackColor by
        animateColorAsState(
            targetValue =
                if (checked) accent else textSecondary.copy(alpha = 0.25f),
            animationSpec = tween(220),
            label = "switchTrack",
        )
    val thumbOffset by
        animateDpAsState(
            targetValue = if (checked) 22.dp else 2.dp,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            label = "switchThumb",
        )

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    color = textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (checked) "ON" else "OFF",
                    color = if (checked) accent else textSecondary.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = textSecondary,
                fontSize = 12.sp,
            )
        }

        // Custom futuristic capsule toggle
        Box(
            modifier =
                Modifier.width(48.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(trackColor)
                    .border(
                        width = 1.dp,
                        color = if (checked) accent else Color.Transparent,
                        shape = CircleShape,
                    ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier =
                    Modifier.offset(x = thumbOffset)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White)
            )
        }
    }
}
