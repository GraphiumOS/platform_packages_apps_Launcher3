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

package com.android.launcher3.settings.customisation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.launcher3.GraphiumBackupHelper
import com.android.launcher3.GraphiumLauncherHelper
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.shapes.ShapesProvider
import kotlin.math.roundToInt

private enum class CustomisationTab(val label: String) {
    ICONS("Icons & Labels"),
    HOME("Home & Grid"),
    DOCK("Dock & Blur"),
    DRAWER("App Drawer"),
    GESTURES("Gestures & Edge"),
    SYSTEM("Physics & Backup"),
}

@Composable
fun CustomisationCentreScreen(
    isDark: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { LauncherPrefs.get(context) }
    val idp = remember { InvariantDeviceProfile.INSTANCE.get(context) }
    val themeManager = remember { ThemeManager.INSTANCE.get(context) }

    val accent = MaterialTheme.colorScheme.primary
    val bgColor = if (isDark) Color(0xFF0A0D14) else Color(0xFFF3F6FB)
    val cardColor = if (isDark) Color(0xFF141923) else Color.White
    val borderColor = if (isDark) Color(0xFF232B3A) else Color(0xFFE1E8F2)
    val textPrimary = if (isDark) Color(0xFFF4F7FC) else Color(0xFF111827)
    val textSecondary = if (isDark) Color(0xFF9AA6BA) else Color(0xFF5B6577)

    var selectedTab by remember { mutableStateOf(CustomisationTab.ICONS) }

    // Phase 1: Icons & Labels state
    var iconShapeKey by remember { mutableStateOf(prefs.get(ThemeManager.PREF_ICON_SHAPE)) }
    var iconScale by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.ICON_SCALE).toIntOrNull() ?: 100)
    }
    var iconPack by remember { mutableStateOf(prefs.get(LauncherPrefs.ICON_PACK)) }
    var themedIcons by remember { mutableStateOf(themeManager.isMonoThemeEnabled) }
    var hideHomeLabels by remember {
        mutableStateOf(prefs.get(LauncherPrefs.WORKSPACE_ITEMS_LABEL_HIDDEN))
    }
    var hideDrawerLabels by remember {
        mutableStateOf(prefs.get(LauncherPrefs.DRAWER_LABELS_HIDDEN))
    }
    var labelSizeScale by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.ICON_LABEL_SIZE_SCALE))
    }

    // Home & Grid state
    val gridOptions = remember { idp.parseAllGridOptions(context) }
    var currentGridName by remember { mutableStateOf(prefs.get(LauncherPrefs.GRID_NAME) ?: "") }
    var lockHomeLayout by remember { mutableStateOf(prefs.get(LauncherPrefs.LOCK_HOME_LAYOUT)) }
    var infiniteScroll by remember { mutableStateOf(prefs.get(LauncherPrefs.INFINITE_SCROLL)) }
    var pageTransition by remember { mutableIntStateOf(prefs.get(LauncherPrefs.PAGE_TRANSITION_EFFECT)) }
    var pageIndicatorStyle by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.PAGE_INDICATOR_STYLE))
    }
    var searchBarStyle by remember { mutableIntStateOf(prefs.get(LauncherPrefs.SEARCH_BAR_STYLE)) }
    var showQsb by remember { mutableStateOf(prefs.get(LauncherPrefs.SHOW_QSB_ON_HOMESCREEN)) }
    var atAGlance by remember { mutableStateOf(prefs.get(LauncherPrefs.AT_A_GLANCE_ENABLED)) }

    // Dock & Blur state
    var dockWrapper by remember { mutableStateOf(prefs.get(LauncherPrefs.DOCK_WRAPPER_ENABLED)) }
    var dockBorder by remember { mutableStateOf(prefs.get(LauncherPrefs.DOCK_BORDER_ENABLED)) }
    var dockAnim by remember { mutableStateOf(prefs.get(LauncherPrefs.DOCK_ANIMATION_ENABLED)) }
    var dockStyle by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_STYLE)) }
    var dockRadius by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_CORNER_RADIUS_DP)) }
    var dockOpacity by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_OPACITY_PERCENT)) }
    var dockBorderWidth by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL))
    }
    var drawerBlur by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DRAWER_BLUR_PERCENT)) }

    // Drawer state
    var drawerMode by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DRAWER_MODE)) }
    var drawerSort by remember { mutableStateOf(prefs.get(LauncherPrefs.DRAWER_SORT)) }
    var drawerCategoryTabs by remember {
        mutableStateOf(prefs.get(LauncherPrefs.DRAWER_CATEGORY_TABS))
    }
    var drawerSuggestions by remember {
        mutableStateOf(prefs.get(LauncherPrefs.DRAWER_SHOW_SUGGESTIONS))
    }
    var drawerFastScroll by remember {
        mutableStateOf(prefs.get(LauncherPrefs.DRAWER_FAST_SCROLLBAR))
    }
    var drawerBgOpacity by remember { mutableIntStateOf(prefs.get(LauncherPrefs.DRAWER_BG_OPACITY)) }

    // Gestures & Sidebar state
    var doubleTapLock by remember {
        mutableStateOf(prefs.get(LauncherPrefs.GESTURE_DOUBLE_TAP_LOCK))
    }
    var swipeDownAction by remember { mutableIntStateOf(prefs.get(LauncherPrefs.GESTURE_SWIPE_DOWN)) }
    var swipeUpAction by remember { mutableIntStateOf(prefs.get(LauncherPrefs.GESTURE_SWIPE_UP)) }
    var threeFingerAction by remember {
        mutableIntStateOf(prefs.get(LauncherPrefs.GESTURE_THREE_FINGER_SWIPE))
    }
    var smartSidebar by remember { mutableStateOf(prefs.get(LauncherPrefs.SMART_SIDEBAR_ENABLED)) }
    var shelfEnabled by remember { mutableStateOf(prefs.get(LauncherPrefs.SHELF_ENABLED)) }
    var oneHandedMode by remember {
        mutableStateOf(prefs.get(LauncherPrefs.ONE_HANDED_MODE_ENABLED))
    }

    // Physics, Counters & Backup state
    var animSpeed by remember { mutableIntStateOf(prefs.get(LauncherPrefs.ANIMATION_SPEED_SCALE)) }
    var springPreset by remember { mutableIntStateOf(prefs.get(LauncherPrefs.SPRING_PRESET)) }
    var notifCounters by remember {
        mutableStateOf(prefs.get(LauncherPrefs.NOTIFICATION_COUNTERS_ENABLED))
    }

    // Dialogs for App Pickers (Hidden Apps, Locked Apps, Sidebar Apps, Icon Pack)
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var showLockedAppsDialog by remember { mutableStateOf(false) }
    var showSidebarAppsDialog by remember { mutableStateOf(false) }
    var showIconPackDialog by remember { mutableStateOf(false) }

    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri: Uri? ->
            if (uri != null) {
                val ok = GraphiumBackupHelper.exportToUri(context, uri)
                Toast.makeText(
                        context,
                        if (ok) "Graphium backup exported" else "Backup export failed",
                        Toast.LENGTH_SHORT,
                    )
                    .show()
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val ok = GraphiumBackupHelper.importFromUri(context, uri)
                Toast.makeText(
                        context,
                        if (ok) "Backup restored — restart launcher to apply all changes"
                        else "Invalid backup file",
                        Toast.LENGTH_LONG,
                    )
                    .show()
                if (ok && context is Activity) {
                    context.recreate()
                }
            }
        }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(bgColor)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.size(40.dp)
                        .clip(CircleShape)
                        .background(cardColor)
                        .border(1.dp, borderColor, CircleShape)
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
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Graphium Customisation",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                Text(
                    text = "ColorOS-inspired live studio",
                    fontSize = 12.sp,
                    color = textSecondary,
                )
            }
        }

        // Live Interactive Preview Card
        LiveStudioPreviewCard(
            accent = accent,
            isDark = isDark,
            iconShapeKey = iconShapeKey,
            iconScale = iconScale,
            hideLabels = hideHomeLabels,
            labelScale = labelSizeScale,
            pageIndicatorStyle = pageIndicatorStyle,
            dockWrapper = dockWrapper,
            dockBorder = dockBorder,
            dockRadius = dockRadius,
            dockOpacity = dockOpacity,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Category Tabs
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CustomisationTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val chipBg by
                    animateColorAsState(
                        if (selected) accent else cardColor,
                        label = "tabBg",
                    )
                val chipText = if (selected) Color.White else textPrimary
                Box(
                    modifier =
                        Modifier.clip(RoundedCornerShape(20.dp))
                            .background(chipBg)
                            .border(
                                1.dp,
                                if (selected) accent else borderColor,
                                RoundedCornerShape(20.dp),
                            )
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = chipText,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable Tab Content
        Column(
            modifier =
                Modifier.weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                CustomisationTab.ICONS -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Icon Shape", textPrimary)
                        val shapes =
                            listOf(
                                ShapesProvider.CIRCLE_KEY to "Circle",
                                ShapesProvider.SQUARE_KEY to "Squircle",
                                ShapesProvider.FOUR_SIDED_COOKIE_KEY to "Cookie",
                                ShapesProvider.SEVEN_SIDED_COOKIE_KEY to "Flower",
                                ShapesProvider.ARCH_KEY to "Arch",
                            )
                        ChoiceChipGroup(
                            options = shapes,
                            selected = iconShapeKey,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = { key ->
                                iconShapeKey = key
                                prefs.put(ThemeManager.PREF_ICON_SHAPE, key)
                            },
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        SliderSettingRow(
                            title = "Icon Size",
                            valueText = "$iconScale%",
                            value = iconScale.toFloat(),
                            range = 75f..125f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = { v ->
                                val rounded = (v / 5f).roundToInt() * 5
                                iconScale = rounded
                                prefs.put(LauncherPrefs.ICON_SCALE, rounded.toString())
                            },
                        )

                        ActionSettingRow(
                            title = "Icon Pack",
                            subtitle = if (iconPack.isEmpty()) "System Default" else iconPack,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { showIconPackDialog = true },
                        )

                        ToggleSettingRow(
                            title = "Themed Icons (Material You)",
                            subtitle = "Tint supported icons with wallpaper palette",
                            checked = themedIcons,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = { enabled ->
                                themedIcons = enabled
                                themeManager.isMonoThemeEnabled = enabled
                            },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Icon Labels", textPrimary)
                        ToggleSettingRow(
                            title = "Hide Home Screen Labels",
                            subtitle = "Clean minimal icons on workspace",
                            checked = hideHomeLabels,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                hideHomeLabels = it
                                prefs.put(LauncherPrefs.WORKSPACE_ITEMS_LABEL_HIDDEN, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Hide App Drawer Labels",
                            subtitle = "Hide text labels inside the app drawer",
                            checked = hideDrawerLabels,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                hideDrawerLabels = it
                                prefs.put(LauncherPrefs.DRAWER_LABELS_HIDDEN, it)
                            },
                        )
                        SliderSettingRow(
                            title = "Label Font Scale",
                            valueText = "$labelSizeScale%",
                            value = labelSizeScale.toFloat(),
                            range = 75f..135f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = { v ->
                                val rounded = (v / 5f).roundToInt() * 5
                                labelSizeScale = rounded
                                prefs.put(LauncherPrefs.ICON_LABEL_SIZE_SCALE, rounded)
                            },
                        )
                    }
                }

                CustomisationTab.HOME -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Grid & Layout", textPrimary)
                        val gridPairs =
                            gridOptions.map { it.name to "${it.numColumns}×${it.numRows}" }
                        ChoiceChipGroup(
                            options = gridPairs,
                            selected = currentGridName,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = { name ->
                                currentGridName = name
                                idp.setCurrentGrid(name)
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ToggleSettingRow(
                            title = "Lock Home Screen Layout",
                            subtitle = "Prevent accidental icon or widget moves",
                            checked = lockHomeLayout,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                lockHomeLayout = it
                                prefs.put(LauncherPrefs.LOCK_HOME_LAYOUT, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Infinite Looping Pages",
                            subtitle = "Wrap seamlessly from last page back to first",
                            checked = infiniteScroll,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                infiniteScroll = it
                                prefs.put(LauncherPrefs.INFINITE_SCROLL, it)
                            },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Page Transitions & Indicators", textPrimary)
                        val transitions =
                            listOf(
                                0 to "Default",
                                1 to "Cube",
                                2 to "Stack",
                                3 to "Flip",
                                4 to "Accordion",
                                5 to "Depth",
                                6 to "Fade",
                            )
                        ChoiceChipGroup(
                            options = transitions,
                            selected = pageTransition,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                pageTransition = it
                                prefs.put(LauncherPrefs.PAGE_TRANSITION_EFFECT, it)
                            },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val indicators =
                            listOf(
                                0 to "Dots",
                                1 to "Pill",
                                2 to "Line",
                                3 to "Hidden",
                            )
                        ChoiceChipGroup(
                            options = indicators,
                            selected = pageIndicatorStyle,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                pageIndicatorStyle = it
                                prefs.put(LauncherPrefs.PAGE_INDICATOR_STYLE, it)
                            },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Search Bar & At a Glance", textPrimary)
                        ToggleSettingRow(
                            title = "Show Home Search Bar",
                            subtitle = "Display quick search bar in dock area",
                            checked = showQsb,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                showQsb = it
                                prefs.put(LauncherPrefs.SHOW_QSB_ON_HOMESCREEN, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "At a Glance Smart Space",
                            subtitle = "Show contextual date, weather & events",
                            checked = atAGlance,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                atAGlance = it
                                prefs.put(LauncherPrefs.AT_A_GLANCE_ENABLED, it)
                            },
                        )
                        val searchStyles =
                            listOf(0 to "Pill", 1 to "Rounded", 2 to "Glass", 3 to "Minimal")
                        ChoiceChipGroup(
                            options = searchStyles,
                            selected = searchBarStyle,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                searchBarStyle = it
                                prefs.put(LauncherPrefs.SEARCH_BAR_STYLE, it)
                            },
                        )
                    }
                }

                CustomisationTab.DOCK -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Floating Dock", textPrimary)
                        ToggleSettingRow(
                            title = "Dock Background Pill",
                            subtitle = "ColorOS-style translucent dock container",
                            checked = dockWrapper,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                dockWrapper = it
                                prefs.put(LauncherPrefs.DOCK_WRAPPER_ENABLED, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Dock Border Highlight",
                            subtitle = "Crisp luminous edge around dock",
                            checked = dockBorder,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                dockBorder = it
                                prefs.put(LauncherPrefs.DOCK_BORDER_ENABLED, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Dock Spring Animations",
                            subtitle = "Tactile bounce on app launch & return",
                            checked = dockAnim,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                dockAnim = it
                                prefs.put(LauncherPrefs.DOCK_ANIMATION_ENABLED, it)
                            },
                        )
                        val dockStyles =
                            listOf(0 to "Glass Frost", 1 to "Material Pill", 2 to "Neon Edge")
                        ChoiceChipGroup(
                            options = dockStyles,
                            selected = dockStyle,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                dockStyle = it
                                prefs.put(LauncherPrefs.DOCK_STYLE, it)
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SliderSettingRow(
                            title = "Dock Corner Radius",
                            valueText = "${dockRadius}dp",
                            value = dockRadius.toFloat(),
                            range = 8f..40f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = it.roundToInt()
                                dockRadius = r
                                prefs.put(LauncherPrefs.DOCK_CORNER_RADIUS_DP, r)
                            },
                        )
                        SliderSettingRow(
                            title = "Dock Opacity",
                            valueText = "$dockOpacity%",
                            value = dockOpacity.toFloat(),
                            range = 10f..100f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = it.roundToInt()
                                dockOpacity = r
                                prefs.put(LauncherPrefs.DOCK_OPACITY_PERCENT, r)
                            },
                        )
                        SliderSettingRow(
                            title = "Border Thickness",
                            valueText = when (dockBorderWidth) {
                                0 -> "Thin"
                                2 -> "Bold"
                                else -> "Medium"
                            },
                            value = dockBorderWidth.toFloat(),
                            range = 0f..2f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = it.roundToInt()
                                dockBorderWidth = r
                                prefs.put(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL, r)
                            },
                        )
                        SliderSettingRow(
                            title = "Drawer & Panel Blur",
                            valueText = "$drawerBlur%",
                            value = drawerBlur.toFloat(),
                            range = 0f..150f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = it.roundToInt()
                                drawerBlur = r
                                prefs.put(LauncherPrefs.DRAWER_BLUR_PERCENT, r)
                            },
                        )
                    }
                }

                CustomisationTab.DRAWER -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("ColorOS App Drawer", textPrimary)
                        val modes = listOf(0 to "Vertical Scroll", 1 to "Horizontal Paged")
                        ChoiceChipGroup(
                            options = modes,
                            selected = drawerMode,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                drawerMode = it
                                prefs.put(LauncherPrefs.DRAWER_MODE, it)
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val sorts =
                            listOf("name" to "A–Z", "recent" to "Newest", "category" to "Category")
                        ChoiceChipGroup(
                            options = sorts,
                            selected = drawerSort,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                drawerSort = it
                                prefs.put(LauncherPrefs.DRAWER_SORT, it)
                            },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ToggleSettingRow(
                            title = "Smart Category Tabs",
                            subtitle = "Filter apps by All, Games, Social, Media & Tools",
                            checked = drawerCategoryTabs,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                drawerCategoryTabs = it
                                prefs.put(LauncherPrefs.DRAWER_CATEGORY_TABS, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Smart Suggestions & Recent",
                            subtitle = "Show recommended apps at the top of drawer",
                            checked = drawerSuggestions,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                drawerSuggestions = it
                                prefs.put(LauncherPrefs.DRAWER_SHOW_SUGGESTIONS, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "Alphabetical Fast Scrollbar",
                            subtitle = "Quick A–Z jump thumb on drawer edge",
                            checked = drawerFastScroll,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                drawerFastScroll = it
                                prefs.put(LauncherPrefs.DRAWER_FAST_SCROLLBAR, it)
                            },
                        )
                        SliderSettingRow(
                            title = "Drawer Background Opacity",
                            valueText = "$drawerBgOpacity%",
                            value = drawerBgOpacity.toFloat(),
                            range = 30f..100f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = it.roundToInt()
                                drawerBgOpacity = r
                                prefs.put(LauncherPrefs.DRAWER_BG_OPACITY, r)
                            },
                        )
                        ActionSettingRow(
                            title = "Hidden Apps Space",
                            subtitle = "${GraphiumLauncherHelper.getHiddenApps(context).size} apps hidden",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { showHiddenAppsDialog = true },
                        )
                    }
                }

                CustomisationTab.GESTURES -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Home Screen Gestures", textPrimary)
                        ToggleSettingRow(
                            title = "Double-Tap to Lock Screen",
                            subtitle = "Double tap empty home space to sleep",
                            checked = doubleTapLock,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                doubleTapLock = it
                                prefs.put(LauncherPrefs.GESTURE_DOUBLE_TAP_LOCK, it)
                            },
                        )
                        Text(
                            text = "Swipe Down Action",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = textPrimary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                        )
                        ChoiceChipGroup(
                            options =
                                listOf(
                                    0 to "None",
                                    1 to "Notifications",
                                    2 to "Quick Search",
                                    3 to "Shelf",
                                ),
                            selected = swipeDownAction,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                swipeDownAction = it
                                prefs.put(LauncherPrefs.GESTURE_SWIPE_DOWN, it)
                            },
                        )
                        Text(
                            text = "Swipe Up Action",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = textPrimary,
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                        ChoiceChipGroup(
                            options = listOf(0 to "None", 1 to "App Drawer", 2 to "Quick Search"),
                            selected = swipeUpAction,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                swipeUpAction = it
                                prefs.put(LauncherPrefs.GESTURE_SWIPE_UP, it)
                            },
                        )
                        Text(
                            text = "Three-Finger Swipe",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = textPrimary,
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                        ChoiceChipGroup(
                            options =
                                listOf(
                                    0 to "None",
                                    1 to "Lock Screen",
                                    2 to "Customise",
                                    3 to "Hidden Apps",
                                ),
                            selected = threeFingerAction,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                threeFingerAction = it
                                prefs.put(LauncherPrefs.GESTURE_THREE_FINGER_SWIPE, it)
                            },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Smart Sidebar, Shelf & Reachability", textPrimary)
                        ToggleSettingRow(
                            title = "ColorOS Smart Sidebar",
                            subtitle = "Floating edge handle for instant app shortcuts",
                            checked = smartSidebar,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                smartSidebar = it
                                prefs.put(LauncherPrefs.SMART_SIDEBAR_ENABLED, it)
                            },
                        )
                        ActionSettingRow(
                            title = "Configure Sidebar Apps",
                            subtitle = "${GraphiumLauncherHelper.getSidebarApps(context).size} pinned apps",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { showSidebarAppsDialog = true },
                        )
                        ToggleSettingRow(
                            title = "ColorOS Shelf Panel",
                            subtitle = "Quick cards for device status, notes & widgets",
                            checked = shelfEnabled,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                shelfEnabled = it
                                prefs.put(LauncherPrefs.SHELF_ENABLED, it)
                            },
                        )
                        ToggleSettingRow(
                            title = "One-Handed Reachability",
                            subtitle = "Pull down top workspace icons within thumb reach",
                            checked = oneHandedMode,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                oneHandedMode = it
                                prefs.put(LauncherPrefs.ONE_HANDED_MODE_ENABLED, it)
                            },
                        )
                    }
                }

                CustomisationTab.SYSTEM -> {
                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Animation & Spring Physics", textPrimary)
                        SliderSettingRow(
                            title = "Animation Speed",
                            valueText = "$animSpeed%",
                            value = animSpeed.toFloat(),
                            range = 50f..150f,
                            accent = accent,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onValueChange = {
                                val r = (it / 5f).roundToInt() * 5
                                animSpeed = r
                                prefs.put(LauncherPrefs.ANIMATION_SPEED_SCALE, r)
                            },
                        )
                        ChoiceChipGroup(
                            options = listOf(0 to "Smooth", 1 to "Snappy", 2 to "ColorOS Bounce"),
                            selected = springPreset,
                            accent = accent,
                            textPrimary = textPrimary,
                            borderColor = borderColor,
                            onSelect = {
                                springPreset = it
                                prefs.put(LauncherPrefs.SPRING_PRESET, it)
                            },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Badges & App Lock", textPrimary)
                        ToggleSettingRow(
                            title = "Numeric Notification Counters",
                            subtitle = "Show unread count inside notification badges",
                            checked = notifCounters,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onCheckedChange = {
                                notifCounters = it
                                prefs.put(LauncherPrefs.NOTIFICATION_COUNTERS_ENABLED, it)
                            },
                        )
                        ActionSettingRow(
                            title = "App Lock",
                            subtitle = "${GraphiumLauncherHelper.getLockedApps(context).size} apps protected",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { showLockedAppsDialog = true },
                        )
                    }

                    StudioSectionCard(cardColor, borderColor) {
                        SectionHeader("Backup & Restore", textPrimary)
                        ActionSettingRow(
                            title = "Export Launcher Configuration",
                            subtitle = "Save all Graphium preferences to JSON",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { exportLauncher.launch("graphium_launcher_backup.json") },
                        )
                        ActionSettingRow(
                            title = "Restore Launcher Configuration",
                            subtitle = "Import settings from a Graphium backup file",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            accent = accent,
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showHiddenAppsDialog) {
        AppMultiSelectDialog(
            title = "Hidden Apps",
            selectedPackages = GraphiumLauncherHelper.getHiddenApps(context),
            onDismiss = { showHiddenAppsDialog = false },
            onToggle = { pkg, checked ->
                GraphiumLauncherHelper.setAppHidden(context, pkg, checked)
            },
        )
    }

    if (showLockedAppsDialog) {
        AppMultiSelectDialog(
            title = "Locked Apps",
            selectedPackages = GraphiumLauncherHelper.getLockedApps(context),
            onDismiss = { showLockedAppsDialog = false },
            onToggle = { pkg, checked ->
                GraphiumLauncherHelper.setAppLocked(context, pkg, checked)
            },
        )
    }

    if (showSidebarAppsDialog) {
        AppMultiSelectDialog(
            title = "Smart Sidebar Apps",
            selectedPackages = GraphiumLauncherHelper.getSidebarApps(context).toSet(),
            onDismiss = { showSidebarAppsDialog = false },
            onToggle = { pkg, checked ->
                val list = GraphiumLauncherHelper.getSidebarApps(context).toMutableList()
                if (checked && !list.contains(pkg)) list.add(pkg) else list.remove(pkg)
                GraphiumLauncherHelper.setSidebarApps(context, list)
            },
        )
    }

    if (showIconPackDialog) {
        val packs = remember { GraphiumLauncherHelper.queryIconPacks(context) }
        AlertDialog(
            onDismissRequest = { showIconPackDialog = false },
            title = { Text("Select Icon Pack") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    iconPack = ""
                                    prefs.put(LauncherPrefs.ICON_PACK, "")
                                    showIconPackDialog = false
                                }
                                .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("System Default", fontWeight = FontWeight.Medium)
                    }
                    packs.forEach { (pkg, label) ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        iconPack = pkg
                                        prefs.put(LauncherPrefs.ICON_PACK, pkg)
                                        showIconPackDialog = false
                                    }
                                    .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIconPackDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun LiveStudioPreviewCard(
    accent: Color,
    isDark: Boolean,
    iconShapeKey: String,
    iconScale: Int,
    hideLabels: Boolean,
    labelScale: Int,
    pageIndicatorStyle: Int,
    dockWrapper: Boolean,
    dockBorder: Boolean,
    dockRadius: Int,
    dockOpacity: Int,
    modifier: Modifier = Modifier,
) {
    val bgBrush =
        Brush.linearGradient(
            colors =
                if (isDark) listOf(Color(0xFF17223B), Color(0xFF0E1525))
                else listOf(Color(0xFFD9E6FF), Color(0xFFEFF4FF)),
        )
    val animatedScale by
        animateFloatAsState(
            targetValue = iconScale / 100f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "iconScale",
        )
    val cornerRadius =
        when (iconShapeKey) {
            ShapesProvider.CIRCLE_KEY -> 20.dp
            ShapesProvider.SQUARE_KEY -> 10.dp
            ShapesProvider.ARCH_KEY -> 14.dp
            else -> 12.dp
        }
    val dockCorner by
        animateDpAsState(targetValue = (dockRadius * 0.6f).dp, label = "dockRadius")

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(bgBrush)
                .padding(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val sampleColors =
                    listOf(
                        accent,
                        Color(0xFF34C759),
                        Color(0xFFFF9500),
                        Color(0xFFAF52DE),
                    )
                val sampleNames = listOf("Photos", "Music", "Notes", "Clock")
                sampleColors.forEachIndexed { idx, color ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier =
                                Modifier.size(34.dp)
                                    .graphicsLayer {
                                        scaleX = animatedScale
                                        scaleY = animatedScale
                                    }
                                    .clip(RoundedCornerShape(cornerRadius))
                                    .background(color),
                        )
                        if (!hideLabels) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = sampleNames[idx],
                                fontSize = (10f * (labelScale / 100f)).sp,
                                color = if (isDark) Color.White else Color(0xFF1A2233),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Live Page Indicator Preview
            if (pageIndicatorStyle != GraphiumLauncherHelper.PAGE_INDICATOR_HIDDEN) {
                Canvas(modifier = Modifier.width(64.dp).height(8.dp)) {
                    when (pageIndicatorStyle) {
                        GraphiumLauncherHelper.PAGE_INDICATOR_LINE -> {
                            drawRoundRect(
                                color = accent.copy(alpha = 0.3f),
                                cornerRadius = CornerRadius(4f, 4f),
                            )
                            drawRoundRect(
                                color = accent,
                                size = Size(size.width * 0.35f, size.height),
                                cornerRadius = CornerRadius(4f, 4f),
                            )
                        }
                        GraphiumLauncherHelper.PAGE_INDICATOR_PILL -> {
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(4f, 1f),
                                size = Size(18f, 6f),
                                cornerRadius = CornerRadius(3f, 3f),
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.45f),
                                radius = 3f,
                                center = Offset(34f, 4f),
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.45f),
                                radius = 3f,
                                center = Offset(48f, 4f),
                            )
                        }
                        else -> {
                            drawCircle(color = accent, radius = 3.5f, center = Offset(18f, 4f))
                            drawCircle(
                                color = accent.copy(alpha = 0.4f),
                                radius = 3f,
                                center = Offset(32f, 4f),
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.4f),
                                radius = 3f,
                                center = Offset(46f, 4f),
                            )
                        }
                    }
                }
            }

            // Live Dock Preview
            val dockBg =
                if (dockWrapper) {
                    (if (isDark) Color(0xFF1F293D) else Color.White)
                        .copy(alpha = dockOpacity / 100f)
                } else {
                    Color.Transparent
                }
            Row(
                modifier =
                    Modifier.fillMaxWidth(0.78f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(dockCorner))
                        .background(dockBg)
                        .then(
                            if (dockWrapper && dockBorder) {
                                Modifier.border(
                                    1.dp,
                                    accent.copy(alpha = 0.55f),
                                    RoundedCornerShape(dockCorner),
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) {
                    Box(
                        modifier =
                            Modifier.size(18.dp)
                                .clip(RoundedCornerShape(cornerRadius * 0.6f))
                                .background(accent.copy(alpha = 0.85f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSectionCard(
    cardColor: Color,
    borderColor: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                .padding(16.dp),
        content = content,
    )
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        text = title,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier.padding(bottom = 10.dp),
    )
}

@Composable
private fun <T> ChoiceChipGroup(
    options: List<Pair<T, String>>,
    selected: T,
    accent: Color,
    textPrimary: Color,
    borderColor: Color,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier =
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (isSelected) accent else borderColor,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) accent else textPrimary,
                )
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textPrimary)
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textPrimary)
            Text(
                text = valueText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
        )
    }
}

@Composable
private fun ActionSettingRow(
    title: String,
    subtitle: String,
    textPrimary: Color,
    textSecondary: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textPrimary)
            Text(text = subtitle, fontSize = 12.sp, color = textSecondary)
        }
        Text(text = "Edit", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = accent)
    }
}

@Composable
private fun AppMultiSelectDialog(
    title: String,
    selectedPackages: Set<String>,
    onDismiss: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val apps = remember { queryLaunchableApps(context) }
    var currentSelection by remember { mutableStateOf(selectedPackages) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState()),
            ) {
                apps.forEach { (pkg, label) ->
                    val checked = currentSelection.contains(pkg)
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    val next = !checked
                                    currentSelection =
                                        if (next) currentSelection + pkg else currentSelection - pkg
                                    onToggle(pkg, next)
                                }
                                .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { next ->
                                currentSelection =
                                    if (next) currentSelection + pkg else currentSelection - pkg
                                onToggle(pkg, next)
                            },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

private fun queryLaunchableApps(context: Context): List<Pair<String, String>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        .mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString() ?: pkg
            pkg to label
        }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
}
