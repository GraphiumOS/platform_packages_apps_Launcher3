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

package com.android.launcher3.taskbar.navbutton

import android.content.Context
import android.net.Uri
import android.provider.Settings
import com.android.launcher3.util.SettingsCache

/**
 * "Compact navigation buttons" (Graphium > Extra features): the three buttons of the 3-button bar
 * sit together in the middle instead of being spread out.
 */
object NavButtonCompact {
    val uri: Uri = Settings.Secure.getUriFor(Settings.Secure.NAV_BAR_COMPACT)

    fun isEnabled(context: Context): Boolean = SettingsCache.INSTANCE.get(context).getValue(uri)
}

/** "Outline navigation icons" (Graphium > Extra features): outlined back, home and recents. */
object NavButtonOutline {
    val uri: Uri = Settings.Secure.getUriFor(Settings.Secure.NAV_BAR_OUTLINE_ICONS)

    fun isEnabled(context: Context): Boolean = SettingsCache.INSTANCE.get(context).getValue(uri)
}
