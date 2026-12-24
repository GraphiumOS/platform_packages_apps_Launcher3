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

package com.android.launcher3.allapps

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.android.launcher3.util.Themes

/**
 * ColorOS-inspired horizontal category filter bar for the App Drawer.
 */
class ColorOsDrawerCategoryBar(
    context: Context,
    private val onCategorySelected: (String?) -> Unit,
) : HorizontalScrollView(context) {

    private data class CategoryChip(val key: String?, val label: String)

    private val categories =
        listOf(
            CategoryChip(null, "All"),
            CategoryChip("games", "Games"),
            CategoryChip("social", "Social"),
            CategoryChip("media", "Media"),
            CategoryChip("productivity", "Productivity"),
            CategoryChip("tools", "Tools"),
        )

    private val container = LinearLayout(context)
    private val chipViews = mutableListOf<Pair<CategoryChip, TextView>>()
    private var selectedKey: String? = null

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER

        val d = resources.displayMetrics.density
        val padH = (16 * d).toInt()
        val padV = (8 * d).toInt()
        container.orientation = LinearLayout.HORIZONTAL
        container.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        container.setPadding(padH, padV, padH, padV)
        addView(
            container,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.START),
        )

        for (cat in categories) {
            val tv =
                TextView(context).apply {
                    text = cat.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding((11 * d).toInt(), (5 * d).toInt(), (11 * d).toInt(), (5 * d).toInt())
                    setOnClickListener {
                        if (selectedKey != cat.key) {
                            selectedKey = cat.key
                            refreshChips()
                            onCategorySelected(cat.key)
                        }
                    }
                }
            val lp =
                LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                    .apply { marginEnd = (6 * d).toInt() }
            container.addView(tv, lp)
            chipViews.add(cat to tv)
        }
        refreshChips()
        post { scrollTo(0, 0) }
    }

    fun refreshChips() {
        val d = resources.displayMetrics.density
        val accent = Themes.getColorAccent(context)
        val textColor = Themes.getAttrColor(context, android.R.attr.textColorPrimary)
        val inactiveBg = ColorUtils.setAlphaComponent(textColor, 20)
        val activeBg = ColorUtils.setAlphaComponent(accent, 42)
        val radius = 18f * d

        for ((cat, tv) in chipViews) {
            val selected = cat.key == selectedKey
            val bg =
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radius
                    setColor(if (selected) activeBg else inactiveBg)
                    if (selected) {
                        setStroke((1 * d).toInt(), ColorUtils.setAlphaComponent(accent, 140))
                    }
                }
            tv.background = bg
            tv.setTextColor(if (selected) accent else ColorUtils.setAlphaComponent(textColor, 210))
            tv.setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
    }
}
