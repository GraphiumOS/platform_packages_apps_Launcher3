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
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.android.launcher3.settings.AdditionalSettingsActivity
import com.android.launcher3.util.Themes

/**
 * ColorOS-inspired Smart Sidebar floating edge handle & quick app dock attached to
 * Launcher's DragLayer when [LauncherPrefs.SMART_SIDEBAR_ENABLED] is enabled.
 */
class ColorOsSmartSidebar(context: Context) : FrameLayout(context) {

    private val handleView = View(context)
    private val panelView = LinearLayout(context)
    private var expanded = false

    init {
        val d = resources.displayMetrics.density
        val accent = Themes.getColorAccent(context)
        val surface = Themes.getAttrColor(context, android.R.attr.colorBackgroundFloating)

        handleView.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 4f * d
                setColor(ColorUtils.setAlphaComponent(accent, 190))
            }
        val handleLp =
            LayoutParams((5 * d).toInt(), (48 * d).toInt()).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = (2 * d).toInt()
            }
        handleView.setOnClickListener { togglePanel() }
        addView(handleView, handleLp)

        panelView.orientation = LinearLayout.VERTICAL
        panelView.gravity = Gravity.CENTER_HORIZONTAL
        panelView.setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
        panelView.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 22f * d
                setColor(ColorUtils.setAlphaComponent(surface, 232))
                setStroke((1 * d).toInt(), ColorUtils.setAlphaComponent(accent, 110))
            }
        panelView.elevation = 8f * d
        panelView.visibility = GONE
        val panelLp =
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = (12 * d).toInt()
            }
        addView(panelView, panelLp)
        rebuildItems()
    }

    fun rebuildItems() {
        panelView.removeAllViews()
        val d = resources.displayMetrics.density
        val pm = context.packageManager
        val size = (38 * d).toInt()

        val apps = GraphiumLauncherHelper.getSidebarApps(context)
        for (pkg in apps.take(6)) {
            val icon =
                try {
                    pm.getApplicationIcon(pkg)
                } catch (_: Throwable) {
                    null
                } ?: continue
            val iv =
                ImageView(context).apply {
                    setImageDrawable(icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setOnClickListener {
                        collapse()
                        val launch = pm.getLaunchIntentForPackage(pkg)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launch)
                        }
                    }
                }
            val lp = LinearLayout.LayoutParams(size, size).apply { bottomMargin = (10 * d).toInt() }
            panelView.addView(iv, lp)
        }

        // Built-in Shelf shortcut icon at bottom of sidebar
        val shelfBtn =
            ImageView(context).apply {
                setImageResource(R.drawable.ic_additional_settings)
                setOnClickListener {
                    collapse()
                    context.startActivity(
                        Intent(context, AdditionalSettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        panelView.addView(shelfBtn, LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()))
    }

    private fun togglePanel() {
        if (expanded) collapse() else expand()
    }

    private fun expand() {
        expanded = true
        rebuildItems()
        panelView.visibility = VISIBLE
        panelView.alpha = 0f
        panelView.translationX = 40f
        panelView.animate().alpha(1f).translationX(0f).setDuration(180L).start()
    }

    fun collapse() {
        if (!expanded) return
        expanded = false
        panelView
            .animate()
            .alpha(0f)
            .translationX(40f)
            .setDuration(140L)
            .withEndAction { panelView.visibility = GONE }
            .start()
    }
}
