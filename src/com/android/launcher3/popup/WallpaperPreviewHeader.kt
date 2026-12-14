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

package com.android.launcher3.popup

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.util.Executors
import com.android.launcher3.util.Themes
import org.xmlpull.v1.XmlPullParser

/**
 * Previews of the built-in wallpapers above the home screen's long-press menu. With four or more:
 * one row, a large one at the left and all the others to its right, each half as wide; the first
 * four fill the menu's width and the rest are a swipe away. With three: a large one and two half as
 * wide under it. A tap opens the wallpaper settings.
 *
 * The wallpapers are the ones Wallpaper & style lists: those of the system app that answers
 * PARTNER_CUSTOMIZATION, from its res/xml/wallpapers.xml.
 */
object WallpaperPreviewHeader {
    private const val TAG = "WallpaperPreviews"
    private const val ACTION_PARTNER_CUSTOMIZATION =
        "com.android.launcher3.action.PARTNER_CUSTOMIZATION"
    private const val MIN_PREVIEWS = 3
    /** From this many on, the previews are one row; this many of them fit the menu's width. */
    private const val ROW_PREVIEWS = 4

    private class Wallpaper(val res: Resources, val image: Int, val thumbnail: Int, val title: Int)

    /** The header for [width] pixels, or null if there is nothing to show. */
    fun create(launcher: Launcher, width: Int): View? =
        try {
            createInternal(launcher, width)
        } catch (t: Throwable) {
            Log.w(TAG, "Cannot create wallpaper previews", t)
            null
        }

    private fun createInternal(launcher: Launcher, width: Int): View? {
        if (!Utilities.isWallpaperAllowed(launcher)) return null
        val wallpapers = load(launcher)
        if (wallpapers.size < MIN_PREVIEWS) return null

        val gap = dp(launcher, 8f)
        val innerWidth = width - 2 * gap
        if (innerWidth <= 0) return null
        val outerRadius = Themes.getDialogCornerRadius(launcher)
        val innerRadius = (outerRadius - gap).coerceAtLeast(0f)

        if (wallpapers.size >= ROW_PREVIEWS) {
            return row(launcher, wallpapers, width, innerWidth, gap, outerRadius, innerRadius)
        }

        val card = createCard(launcher, outerRadius, gap)
        card.addView(
            preview(launcher, wallpapers[0], innerWidth, dp(launcher, 170f), innerRadius),
            LinearLayout.LayoutParams(innerWidth, dp(launcher, 170f)),
        )
        val halfWidth = (innerWidth - gap) / 2
        val row = LinearLayout(launcher)
        for (i in 1 until MIN_PREVIEWS) {
            val lp = LinearLayout.LayoutParams(halfWidth, dp(launcher, 110f))
            if (i > 1) lp.marginStart = innerWidth - 2 * halfWidth
            row.addView(preview(launcher, wallpapers[i], halfWidth, dp(launcher, 110f), innerRadius), lp)
        }
        card.addView(
            row,
            LinearLayout.LayoutParams(innerWidth, dp(launcher, 110f)).apply { topMargin = gap },
        )
        val header = createHeader(launcher, gap)
        header.addView(card, LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT))
        return header
    }

    /** One row: the first large at the left, the others half as wide to its right. */
    private fun row(
        launcher: Launcher,
        wallpapers: List<Wallpaper>,
        width: Int,
        innerWidth: Int,
        gap: Int,
        outerRadius: Float,
        innerRadius: Float,
    ): View {
        // the large one and (ROW_PREVIEWS - 1) half as wide, with the gaps between them, fill innerWidth
        val large = ((innerWidth - (ROW_PREVIEWS - 1) * gap) / (1f + (ROW_PREVIEWS - 1) / 2f)).toInt()
        val small = large / 2
        val height = dp(launcher, 200f)
        val strip = LinearLayout(launcher)
        wallpapers.forEachIndexed { i, wallpaper ->
            val itemWidth = if (i == 0) large else small
            val lp = LinearLayout.LayoutParams(itemWidth, height)
            if (i > 0) lp.marginStart = gap
            strip.addView(preview(launcher, wallpaper, itemWidth, height, innerRadius), lp)
        }
        val scroller = HorizontalScrollView(launcher)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.outlineProvider = roundedOutline(innerRadius)
        scroller.clipToOutline = true
        scroller.addView(strip)
        scroller.layoutParams = LinearLayout.LayoutParams(innerWidth, height)
        val card = createCard(launcher, outerRadius, gap)
        card.addView(scroller)
        val header = createHeader(launcher, gap)
        header.addView(card, LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT))
        return header
    }

    /** Outer wrapper with a bottom gap so ArrowPopup's margin/background pass leaves the card intact. */
    private fun createHeader(launcher: Launcher, bottomGap: Int): LinearLayout =
        LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            // the menu below sits a gap further down
            setPadding(0, 0, 0, bottomGap)
        }

    /** Rounded card matching the popup menu surface with a theme outline border. */
    private fun createCard(launcher: Launcher, cornerRadius: Float, padding: Int): LinearLayout =
        LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            elevation = launcher.resources.getDimension(R.dimen.deep_shortcuts_elevation)
            background =
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    this.cornerRadius = cornerRadius
                    setColor(launcher.getColor(R.color.materialColorSurfaceContainer))
                    setStroke(
                        dp(launcher, 1f).coerceAtLeast(1),
                        launcher.getColor(R.color.materialColorOutline),
                    )
                }
        }

    private fun roundedOutline(radius: Float): ViewOutlineProvider =
        object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, radius)
            }
        }

    private fun preview(
        launcher: Launcher,
        wallpaper: Wallpaper,
        width: Int,
        height: Int,
        radius: Float,
    ): View {
        val view = ImageView(launcher)
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.outlineProvider = roundedOutline(radius)
        view.clipToOutline = true
        // until the picture is decoded
        view.setBackgroundColor(launcher.getColor(R.color.materialColorSurfaceContainerHigh))
        val titleText = runCatching { wallpaper.res.getString(wallpaper.title) }.getOrDefault("")
        view.contentDescription =
            if (titleText.isNotEmpty()) {
                launcher.getString(R.string.wallpaper_preview_description, titleText)
            } else {
                ""
            }
        // the same wallpaper settings as the "Wallpaper & style" entry
        view.setOnClickListener {
            AbstractFloatingView.closeAllOpenViews(launcher)
            WorkspaceLongPressOptions.startWallpaperPicker(launcher, it)
        }
        // Decoded off the main thread, at about the size it is shown
        Executors.THREAD_POOL_EXECUTOR.execute {
            val bitmap = decode(wallpaper, width, height) ?: return@execute
            Executors.MAIN_EXECUTOR.execute { view.setImageBitmap(bitmap) }
        }
        return view
    }

    private fun decode(wallpaper: Wallpaper, width: Int, height: Int): Bitmap? =
        try {
            val resId = if (wallpaper.thumbnail != 0) wallpaper.thumbnail else wallpaper.image
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(wallpaper.res, resId, bounds)
            var sample = 1
            while (
                width > 0 &&
                    height > 0 &&
                    bounds.outWidth / (sample * 2) >= width &&
                    bounds.outHeight / (sample * 2) >= height
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
            }
            BitmapFactory.decodeResource(wallpaper.res, resId, options)
        } catch (t: Throwable) {
            Log.w(TAG, "Cannot show a wallpaper", t)
            null
        }

    /** The wallpapers of the system wallpaper app; empty if there is none. */
    private fun load(context: Context): List<Wallpaper> {
        try {
            val pm = context.packageManager
            val info =
                pm.queryBroadcastReceivers(Intent(ACTION_PARTNER_CUSTOMIZATION), 0).firstOrNull {
                    it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
                } ?: return emptyList()
            val pkg = info.activityInfo.packageName
            val res = pm.getResourcesForApplication(pkg)
            val xml = res.getIdentifier("wallpapers", "xml", pkg)
            if (xml == 0) return emptyList()
            val result = ArrayList<Wallpaper>()
            res.getXml(xml).use { parser ->
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG || parser.name != "static-wallpaper") {
                        continue
                    }
                    val image = parser.getAttributeResourceValue(null, "src", 0)
                    val thumbnail = parser.getAttributeResourceValue(null, "thumbnail", 0)
                    val title = parser.getAttributeResourceValue(null, "title", 0)
                    if (image != 0 && title != 0) result.add(Wallpaper(res, image, thumbnail, title))
                }
            }
            return result
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read the wallpapers", e)
            return emptyList()
        }
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)
            .toInt()
}
