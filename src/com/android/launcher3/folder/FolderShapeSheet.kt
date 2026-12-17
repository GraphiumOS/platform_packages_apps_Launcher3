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

package com.android.launcher3.folder

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.shapes.FolderShape
import com.android.launcher3.shapes.FolderShapes
import com.android.launcher3.shapes.ShapesProvider
import com.android.launcher3.util.Themes

private const val PREVIEW_ICON_COUNT = 4

/** A bottom sheet to pick the shape of folder icons, with a preview of the picked one above. */
class FolderShapeSheet(private val launcher: Launcher) {

    private val prefs = LauncherPrefs.get(launcher)
    private var selected = FolderShapes.find(prefs.get(ThemeManager.PREF_FOLDER_SHAPE))

    private val textColor = Themes.getAttrColor(launcher, android.R.attr.textColorPrimary)
    private val accentColor = Themes.getColorAccent(launcher)

    fun show() {
        val dialog = Dialog(launcher)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val preview = PreviewView(launcher, previewIcons())
        preview.setShape(delegateOf(selected), animate = false)

        val chips = LinearLayout(launcher)
        fun updateSelection() {
            for (i in 0 until chips.childCount) {
                val chip = chips.getChildAt(i) as ShapeChip
                chip.isSelected = chip.shape.key == selected.key
                chip.invalidate()
            }
        }
        FolderShapes.all.forEach { shape ->
            val chip = ShapeChip(launcher, shape)
            chip.setOnClickListener {
                selected = shape
                preview.setShape(delegateOf(shape), animate = true)
                updateSelection()
            }
            chips.addView(chip, LinearLayout.LayoutParams(dp(76), WRAP_CONTENT))
        }
        updateSelection()

        val content =
            LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(16), dp(20), dp(16), dp(16))
                background =
                    GradientDrawable().apply {
                        setColor(
                            Themes.getAttrColor(launcher, android.R.attr.colorBackgroundFloating)
                        )
                        val r = dp(28).toFloat()
                        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                    }
            }
        content.addView(
            TextView(launcher).apply {
                setText(R.string.folder_shape_title)
                setTextColor(textColor)
                textSize = 18f
                gravity = Gravity.CENTER
            },
            MATCH_PARENT,
            WRAP_CONTENT,
        )
        content.addView(preview, LinearLayout.LayoutParams(dp(140), dp(140)).apply {
            topMargin = dp(16)
            bottomMargin = dp(16)
        })
        content.addView(
            HorizontalScrollView(launcher).apply {
                isHorizontalScrollBarEnabled = false
                addView(chips)
            },
            MATCH_PARENT,
            WRAP_CONTENT,
        )
        content.addView(
            Button(launcher, null, 0, android.R.style.Widget_DeviceDefault_Button_Colored).apply {
                setText(R.string.folder_shape_apply)
                setOnClickListener {
                    prefs.put(ThemeManager.PREF_FOLDER_SHAPE, selected.key)
                    dialog.dismiss()
                }
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) },
        )
        // Keep the button above the navigation bar
        content.fitsSystemWindows = false
        content.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(dp(16), dp(20), dp(16), dp(16) + insets.systemWindowInsetBottom)
            insets
        }

        dialog.setContentView(content)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        dialog.show()
    }

    private fun delegateOf(shape: FolderShape): ShapeDelegate =
        shape.create?.invoke()
            ?: run {
                // What folders get when they follow the icon shape
                val key = prefs.get(ThemeManager.PREF_ICON_SHAPE)
                val radius =
                    ShapesProvider.iconShapes.firstOrNull { it.key == key }?.folderRadiusRatio ?: 1f
                if (radius == 1f) ShapeDelegate.Circle() else ShapeDelegate.RoundedSquare(radius)
            }

    /** Icons of the first folder, filled up with other icons from the home screen. */
    private fun previewIcons(): List<Drawable> {
        val fromFolders = mutableListOf<ItemInfoWithIcon>()
        val others = mutableListOf<ItemInfoWithIcon>()
        launcher.workspace.mapOverItems { info, _ ->
            if (info is FolderInfo && fromFolders.isEmpty()) {
                fromFolders.addAll(info.getContents().filterIsInstance<ItemInfoWithIcon>())
            } else if (info is ItemInfoWithIcon) {
                others.add(info)
            }
            false
        }
        return (fromFolders + others).take(PREVIEW_ICON_COUNT).map { it.newIcon(launcher) }
    }

    private fun dp(value: Int) = Utilities.dpToPx(value.toFloat())

    /** A folder icon of the given shape, laid out as on the home screen. */
    private inner class PreviewView(context: Context, private val icons: List<Drawable>) :
        View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private var shape: ShapeDelegate = ShapeDelegate.Circle()
        private var scale = 1f
        private var contentScale = 1f
        private var animator: ValueAnimator? = null

        fun setShape(newShape: ShapeDelegate, animate: Boolean) {
            shape = newShape
            contentScale =
                FolderShapes.contentScale(newShape, ThemeManager.INSTANCE.get(context).iconShape)
            animator?.cancel()
            if (animate) {
                animator =
                    ValueAnimator.ofFloat(.85f, 1f).apply {
                        duration = 250
                        interpolator = OvershootInterpolator()
                        addUpdateListener {
                            scale = it.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val size = minOf(width, height)
            // Room for the overshoot of the animation
            val folderSize = (size * .92f).toInt()
            canvas.scale(scale, scale, width / 2f, height / 2f)
            canvas.translate((width - folderSize) / 2f, (height - folderSize) / 2f)

            val attrs = context.theme.obtainStyledAttributes(R.styleable.FolderIconPreview)
            paint.color = attrs.getColor(R.styleable.FolderIconPreview_folderPreviewColor, 0)
            attrs.recycle()
            path.reset()
            shape.addToPath(path, 0f, 0f, folderSize / 2f)
            canvas.drawPath(path, paint)

            if (icons.isEmpty()) return
            canvas.clipPath(path)
            val iconSize = launcher.deviceProfile.workspaceProfile.iconSizePx
            val rule = ClippedFolderIconLayoutRule()
            rule.setContentScale(contentScale)
            rule.init(
                folderSize,
                iconSize.toFloat(),
                Utilities.isRtl(resources),
                launcher.deviceProfile.folderProfile.numColumns,
            )
            icons.forEachIndexed { index, icon ->
                val params = rule.computePreviewItemDrawingParams(index, icons.size, null)
                val save = canvas.save()
                canvas.translate(params.transX, params.transY)
                canvas.scale(params.scale, params.scale)
                icon.setBounds(0, 0, iconSize, iconSize)
                icon.draw(canvas)
                canvas.restoreToCount(save)
            }
        }
    }

    /** One choice of the sheet: the outline of the shape above its name. */
    private inner class ShapeChip(context: Context, val shape: FolderShape) :
        LinearLayout(context) {
        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isFocusable = true
            setPadding(0, dp(4), 0, dp(4))
            val delegate = delegateOf(shape)
            val swatch =
                object : View(context) {
                    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val path = Path()

                    override fun onDraw(canvas: Canvas) {
                        val chosen = this@ShapeChip.isSelected
                        paint.color = if (chosen) accentColor else textColor
                        paint.alpha = if (chosen) 255 else 60
                        path.reset()
                        delegate.addToPath(path, 0f, 0f, width / 2f)
                        canvas.drawPath(path, paint)
                    }
                }
            addView(swatch, dp(48), dp(48))
            addView(
                TextView(context).apply {
                    setText(shape.titleId)
                    setTextColor(textColor)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    maxLines = 1
                },
                MATCH_PARENT,
                WRAP_CONTENT,
            )
        }

        override fun setSelected(selected: Boolean) {
            super.setSelected(selected)
            getChildAt(0)?.invalidate()
        }
    }
}
