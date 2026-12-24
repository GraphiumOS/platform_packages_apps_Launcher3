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
import android.net.Uri
import com.android.launcher3.graphics.ThemeManager
import org.json.JSONObject

/**
 * Exports and restores Graphium Launcher preferences as a portable JSON file via
 * Storage Access Framework URIs.
 */
object GraphiumBackupHelper {

    private const val BACKUP_VERSION = 1

    private val boolPrefs =
        listOf(
            LauncherPrefs.LOCK_HOME_LAYOUT,
            LauncherPrefs.WORKSPACE_ITEMS_LABEL_HIDDEN,
            LauncherPrefs.DRAWER_LABELS_HIDDEN,
            LauncherPrefs.DOCK_WRAPPER_ENABLED,
            LauncherPrefs.DOCK_BORDER_ENABLED,
            LauncherPrefs.DOCK_ANIMATION_ENABLED,
            LauncherPrefs.SHOW_QSB_ON_HOMESCREEN,
            LauncherPrefs.AT_A_GLANCE_ENABLED,
            LauncherPrefs.DRAWER_CATEGORY_TABS,
            LauncherPrefs.DRAWER_SHOW_SUGGESTIONS,
            LauncherPrefs.DRAWER_FAST_SCROLLBAR,
            LauncherPrefs.INFINITE_SCROLL,
            LauncherPrefs.GESTURE_DOUBLE_TAP_LOCK,
            LauncherPrefs.SMART_SIDEBAR_ENABLED,
            LauncherPrefs.SHELF_ENABLED,
            LauncherPrefs.ONE_HANDED_MODE_ENABLED,
            LauncherPrefs.NOTIFICATION_COUNTERS_ENABLED,
        )

    private val intPrefs =
        listOf(
            LauncherPrefs.ICON_LABEL_SIZE_SCALE,
            LauncherPrefs.PAGE_INDICATOR_STYLE,
            LauncherPrefs.ANIMATION_SPEED_SCALE,
            LauncherPrefs.SPRING_PRESET,
            LauncherPrefs.LAUNCHER_THEME_MODE,
            LauncherPrefs.WORKSPACE_PADDING_SCALE,
            LauncherPrefs.DOCK_STYLE,
            LauncherPrefs.DOCK_CORNER_RADIUS_DP,
            LauncherPrefs.DOCK_OPACITY_PERCENT,
            LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL,
            LauncherPrefs.DRAWER_BLUR_PERCENT,
            LauncherPrefs.DRAWER_MODE,
            LauncherPrefs.DRAWER_BG_OPACITY,
            LauncherPrefs.PAGE_TRANSITION_EFFECT,
            LauncherPrefs.SEARCH_BAR_STYLE,
            LauncherPrefs.GESTURE_SWIPE_DOWN,
            LauncherPrefs.GESTURE_SWIPE_UP,
            LauncherPrefs.GESTURE_THREE_FINGER_SWIPE,
        )

    private val stringPrefs =
        listOf(
            LauncherPrefs.ICON_SCALE,
            LauncherPrefs.DRAWER_SORT,
            LauncherPrefs.ICON_PACK,
            LauncherPrefs.HIDDEN_APPS,
            LauncherPrefs.LOCKED_APPS,
            LauncherPrefs.SMART_SIDEBAR_APPS,
            LauncherPrefs.ACTIVE_PROFILE_NAME,
            ThemeManager.PREF_ICON_SHAPE,
            ThemeManager.PREF_FOLDER_SHAPE,
        )

    @JvmStatic
    fun exportToUri(context: Context, uri: Uri): Boolean {
        return try {
            val prefs = LauncherPrefs.get(context)
            val root = JSONObject()
            root.put("version", BACKUP_VERSION)
            val data = JSONObject()
            boolPrefs.forEach { item -> data.put(item.sharedPrefKey, prefs.get(item)) }
            intPrefs.forEach { item -> data.put(item.sharedPrefKey, prefs.get(item)) }
            stringPrefs.forEach { item -> data.put(item.sharedPrefKey, prefs.get(item)) }
            root.put("prefs", data)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false
            true
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun importFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val raw =
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                } ?: return false
            val root = JSONObject(raw)
            val data = root.optJSONObject("prefs") ?: return false
            val prefs = LauncherPrefs.get(context)

            boolPrefs.forEach { item ->
                if (data.has(item.sharedPrefKey)) {
                    prefs.put(item, data.getBoolean(item.sharedPrefKey))
                }
            }
            intPrefs.forEach { item ->
                if (data.has(item.sharedPrefKey)) {
                    prefs.put(item, data.getInt(item.sharedPrefKey))
                }
            }
            stringPrefs.forEach { item ->
                if (data.has(item.sharedPrefKey)) {
                    prefs.put(item, data.getString(item.sharedPrefKey))
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }
}
