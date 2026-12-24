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

package com.android.launcher3

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import com.android.launcher3.LauncherPrefs.Companion.ANIMATION_SPEED_SCALE
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_BG_OPACITY
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_CATEGORY_TABS
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_FAST_SCROLLBAR
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_LABELS_HIDDEN
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_MODE
import com.android.launcher3.LauncherPrefs.Companion.DRAWER_SHOW_SUGGESTIONS
import com.android.launcher3.LauncherPrefs.Companion.HIDDEN_APPS
import com.android.launcher3.LauncherPrefs.Companion.ICON_LABEL_SIZE_SCALE
import com.android.launcher3.LauncherPrefs.Companion.INFINITE_SCROLL
import com.android.launcher3.LauncherPrefs.Companion.LOCKED_APPS
import com.android.launcher3.LauncherPrefs.Companion.NOTIFICATION_COUNTERS_ENABLED
import com.android.launcher3.LauncherPrefs.Companion.PAGE_INDICATOR_STYLE
import com.android.launcher3.LauncherPrefs.Companion.PAGE_TRANSITION_EFFECT
import com.android.launcher3.LauncherPrefs.Companion.SMART_SIDEBAR_APPS
import com.android.launcher3.LauncherPrefs.Companion.SPRING_PRESET

/**
 * Central utility for Graphium Launcher's ColorOS-inspired features, preferences,
 * animation scaling, app visibility/lock sets, and system actions.
 */
object GraphiumLauncherHelper {

    const val PAGE_INDICATOR_DOTS = 0
    const val PAGE_INDICATOR_PILL = 1
    const val PAGE_INDICATOR_LINE = 2
    const val PAGE_INDICATOR_HIDDEN = 3

    const val SPRING_SMOOTH = 0
    const val SPRING_SNAPPY = 1
    const val SPRING_COLOROS_BOUNCE = 2

    const val DRAWER_MODE_VERTICAL = 0
    const val DRAWER_MODE_HORIZONTAL = 1

    const val TRANSITION_DEFAULT = 0
    const val TRANSITION_CUBE = 1
    const val TRANSITION_STACK = 2
    const val TRANSITION_FLIP = 3
    const val TRANSITION_ACCORDION = 4
    const val TRANSITION_DEPTH = 5
    const val TRANSITION_FADE = 6

    const val GESTURE_ACTION_NONE = 0
    const val GESTURE_ACTION_NOTIFICATIONS = 1
    const val GESTURE_ACTION_SEARCH = 2
    const val GESTURE_ACTION_SHELF = 3
    const val GESTURE_ACTION_DRAWER = 1
    const val GESTURE_THREE_LOCK = 1
    const val GESTURE_THREE_CUSTOMISE = 2
    const val GESTURE_THREE_HIDDEN = 3

    @JvmStatic
    fun getLabelSizeScale(context: Context): Float =
        LauncherPrefs.get(context).get(ICON_LABEL_SIZE_SCALE).coerceIn(70, 140) / 100f

    @JvmStatic
    fun isDrawerLabelsHidden(context: Context): Boolean =
        LauncherPrefs.get(context).get(DRAWER_LABELS_HIDDEN)

    @JvmStatic
    fun getPageIndicatorStyle(context: Context): Int =
        LauncherPrefs.get(context).get(PAGE_INDICATOR_STYLE)

    @JvmStatic
    fun getAnimationSpeedScale(context: Context): Float =
        LauncherPrefs.get(context).get(ANIMATION_SPEED_SCALE).coerceIn(50, 150) / 100f

    @JvmStatic
    fun scaledDuration(context: Context, baseDurationMs: Long): Long {
        val scale = getAnimationSpeedScale(context)
        return (baseDurationMs / scale).toLong().coerceAtLeast(50L)
    }

    @JvmStatic
    fun getSpringPreset(context: Context): Int = LauncherPrefs.get(context).get(SPRING_PRESET)

    @JvmStatic
    fun getSpringInterpolator(context: Context): Interpolator {
        return when (getSpringPreset(context)) {
            SPRING_SNAPPY -> PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)
            SPRING_COLOROS_BOUNCE -> OvershootInterpolator(1.35f)
            else -> DecelerateInterpolator(1.5f)
        }
    }

    @JvmStatic
    fun getDrawerMode(context: Context): Int = LauncherPrefs.get(context).get(DRAWER_MODE)

    @JvmStatic
    fun isDrawerCategoryTabsEnabled(context: Context): Boolean =
        LauncherPrefs.get(context).get(DRAWER_CATEGORY_TABS)

    @JvmStatic
    fun isDrawerSuggestionsEnabled(context: Context): Boolean =
        LauncherPrefs.get(context).get(DRAWER_SHOW_SUGGESTIONS)

    @JvmStatic
    fun getDrawerBgOpacity(context: Context): Int =
        LauncherPrefs.get(context).get(DRAWER_BG_OPACITY).coerceIn(30, 100)

    @JvmStatic
    fun isDrawerFastScrollbarEnabled(context: Context): Boolean =
        LauncherPrefs.get(context).get(DRAWER_FAST_SCROLLBAR)

    @JvmStatic
    fun isInfiniteScrollEnabled(context: Context): Boolean =
        LauncherPrefs.get(context).get(INFINITE_SCROLL)

    @JvmStatic
    fun getPageTransitionEffect(context: Context): Int =
        LauncherPrefs.get(context).get(PAGE_TRANSITION_EFFECT)

    @JvmStatic
    fun isNotificationCountersEnabled(context: Context): Boolean =
        LauncherPrefs.get(context).get(NOTIFICATION_COUNTERS_ENABLED)

    @JvmStatic
    fun getHiddenApps(context: Context): Set<String> =
        parsePackageSet(LauncherPrefs.get(context).get(HIDDEN_APPS))

    @JvmStatic
    fun isAppHidden(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrEmpty()) return false
        return getHiddenApps(context).contains(packageName)
    }

    @JvmStatic
    fun setAppHidden(context: Context, packageName: String, hidden: Boolean) {
        val updated = getHiddenApps(context).toMutableSet()
        if (hidden) updated.add(packageName) else updated.remove(packageName)
        LauncherPrefs.get(context).put(HIDDEN_APPS, updated.joinToString(","))
    }

    @JvmStatic
    fun getLockedApps(context: Context): Set<String> =
        parsePackageSet(LauncherPrefs.get(context).get(LOCKED_APPS))

    @JvmStatic
    fun isAppLocked(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrEmpty()) return false
        return getLockedApps(context).contains(packageName)
    }

    @JvmStatic
    fun setAppLocked(context: Context, packageName: String, locked: Boolean) {
        val updated = getLockedApps(context).toMutableSet()
        if (locked) updated.add(packageName) else updated.remove(packageName)
        LauncherPrefs.get(context).put(LOCKED_APPS, updated.joinToString(","))
    }

    @JvmStatic
    fun getSidebarApps(context: Context): List<String> =
        LauncherPrefs.get(context)
            .get(SMART_SIDEBAR_APPS)
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    @JvmStatic
    fun setSidebarApps(context: Context, packages: List<String>) {
        LauncherPrefs.get(context).put(SMART_SIDEBAR_APPS, packages.joinToString(","))
    }

    private fun parsePackageSet(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    /**
     * Attempts to lock the screen using PowerManager.goToSleep (system/privileged) or
     * falls back cleanly without crashing on unprivileged builds.
     */
    @JvmStatic
    fun lockScreen(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(PowerManager::class.java)
            if (pm != null) {
                val method =
                    PowerManager::class.java.getMethod(
                        "goToSleep",
                        Long::class.javaPrimitiveType,
                    )
                method.invoke(pm, SystemClock.uptimeMillis())
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    /** Expands the system notification shade via StatusBarManager reflection. */
    @JvmStatic
    fun expandNotificationsPanel(context: Context) {
        try {
            val service = context.getSystemService("statusbar") ?: return
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expand = statusBarManager.getMethod("expandNotificationsPanel")
            expand.invoke(service)
        } catch (_: Throwable) {
            // Ignore if permission is not granted on non-system builds.
        }
    }

    /** Discovers installed icon packs by standard launcher theme intent filters. */
    @JvmStatic
    fun queryIconPacks(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val actions =
            listOf(
                "org.adw.launcher.THEMES",
                "com.novalauncher.THEME",
                "com.gau.go.launcherex.theme",
            )
        val seen = linkedMapOf<String, String>()
        for (action in actions) {
            val intent = Intent(action)
            val resolved =
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (!seen.containsKey(pkg)) {
                    seen[pkg] = ri.loadLabel(pm)?.toString() ?: pkg
                }
            }
        }
        return seen.entries.map { it.key to it.value }.sortedBy { it.second.lowercase() }
    }

    @JvmStatic
    fun openAppInfo(context: Context, packageName: String) {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(intent)
    }
}
