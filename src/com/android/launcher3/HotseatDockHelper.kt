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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.ColorUtils
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.views.ActivityContext

/**
 * GraphiumOS helper that draws the redesigned floating dock wrapper & optional border
 * behind [Hotseat]'s icons and drives tactile spring animations when launching/closing
 * apps from the dock.
 *
 * Optimized for zero per-frame allocations in [drawDockBackground]: colors, dimensions,
 * and local-space [LinearGradient] shaders are cached and rebuilt only when size, theme,
 * or user dock preferences change.
 */
class HotseatDockHelper(private val hotseat: Hotseat) {

    private val context: Context
        get() = hotseat.context

    // Local-space rects (0, 0, w, h) — translated via Canvas so cached shaders stay valid
    private val localDockRect = RectF()
    private val localStrokeRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // The glass of folders, used by the default style
    private var glass: Drawable? = null
    private val cellBounds = Rect()
    private val iconBounds = Rect()

    // Cached pixel dimensions
    private var density = 0f
    private var paddingPx = 0f
    private var minEdgeInsetPx = 0f

    // Preference state
    private var wrapperEnabled = true
    private var borderEnabled = true
    private var animationEnabled = true
    private var dockStyle = STYLE_GLASS_FROST
    private var cornerRadiusDp = 28
    private var opacityPercent = 72
    private var borderWidthLevel = 1

    // Shader/color cache keys (avoid per-frame allocations & theme lookups)
    private var cacheDirty = true
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedUiMode = -1
    private var cachedRadiusPx = 0f
    private var cachedStrokeRadiusPx = 0f
    private var cachedBaseFillAlpha = 0
    private var cachedBaseSheenAlpha = 0
    private var cachedBaseBorderAlpha = 0
    private var cachedHasSheen = false
    private var cachedPrimaryColor = 0

    // Animation state
    private var dockScale = 1f
    private var dockTranslateY = 0f
    private var borderGlowProgress = 0f

    private var activeDockAnimator: Animator? = null
    private var pendingReturnAnimation = false
    private var lastLaunchedCellX = -1
    private var lastLaunchedCellY = -1
    private var lastLaunchTimeMs = 0L

    private val prefChangeListener = LauncherPrefChangeListener {
        reloadPrefs()
        hotseat.postInvalidateOnAnimation()
    }

    init {
        refreshDensityCache()
        reloadPrefs()
    }

    private fun refreshDensityCache() {
        val d = context.resources.displayMetrics.density
        if (d != density) {
            density = d
            paddingPx = DOCK_PADDING_DP * d
            minEdgeInsetPx = 16f * d
            cacheDirty = true
        }
    }

    fun onAttachedToWindow() {
        refreshDensityCache()
        reloadPrefs()
        LauncherPrefs.get(context)
            .addListener(
                prefChangeListener,
                LauncherPrefs.DOCK_WRAPPER_ENABLED,
                LauncherPrefs.DOCK_BORDER_ENABLED,
                LauncherPrefs.DOCK_ANIMATION_ENABLED,
                LauncherPrefs.DOCK_STYLE,
                LauncherPrefs.DOCK_CORNER_RADIUS_DP,
                LauncherPrefs.DOCK_OPACITY_PERCENT,
                LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL,
            )
    }

    fun onDetachedFromWindow() {
        LauncherPrefs.get(context)
            .removeListener(
                prefChangeListener,
                LauncherPrefs.DOCK_WRAPPER_ENABLED,
                LauncherPrefs.DOCK_BORDER_ENABLED,
                LauncherPrefs.DOCK_ANIMATION_ENABLED,
                LauncherPrefs.DOCK_STYLE,
                LauncherPrefs.DOCK_CORNER_RADIUS_DP,
                LauncherPrefs.DOCK_OPACITY_PERCENT,
                LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL,
            )
        activeDockAnimator?.cancel()
        activeDockAnimator = null
    }

    fun reloadPrefs() {
        val prefs = LauncherPrefs.get(context)
        val newWrapper = prefs.get(LauncherPrefs.DOCK_WRAPPER_ENABLED)
        val newBorder = prefs.get(LauncherPrefs.DOCK_BORDER_ENABLED)
        val newAnim = prefs.get(LauncherPrefs.DOCK_ANIMATION_ENABLED)
        val newStyle = prefs.get(LauncherPrefs.DOCK_STYLE)
        val newRadius = prefs.get(LauncherPrefs.DOCK_CORNER_RADIUS_DP).coerceIn(12, 36)
        val newOpacity = prefs.get(LauncherPrefs.DOCK_OPACITY_PERCENT).coerceIn(20, 100)
        val newBorderWidth = prefs.get(LauncherPrefs.DOCK_BORDER_WIDTH_LEVEL).coerceIn(0, 2)

        val changed =
            newWrapper != wrapperEnabled ||
                newBorder != borderEnabled ||
                newStyle != dockStyle ||
                newRadius != cornerRadiusDp ||
                newOpacity != opacityPercent ||
                newBorderWidth != borderWidthLevel

        wrapperEnabled = newWrapper
        borderEnabled = newBorder
        animationEnabled = newAnim
        dockStyle = newStyle
        cornerRadiusDp = newRadius
        opacityPercent = newOpacity
        borderWidthLevel = newBorderWidth
        if (changed) {
            cacheDirty = true
        }
    }

    fun isWrapperOrBorderEnabled(): Boolean = wrapperEnabled || borderEnabled

    /**
     * Extra top headroom needed inside [Hotseat]'s bounds (above the icons row) so the dock
     * wrapper, border, glow, and launch/close spring never paint at negative Y and get clipped
     * when QuickstepTransitionManager promotes [Hotseat] to LAYER_TYPE_HARDWARE.
     */
    fun getRequiredTopHeadroomPx(): Int {
        refreshDensityCache()
        return kotlin.math.ceil(12f * density).toInt()
    }

    private fun ensureRenderCache(width: Float, height: Float) {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (!cacheDirty && width == cachedWidth && height == cachedHeight && uiMode == cachedUiMode) {
            return
        }

        cachedWidth = width
        cachedHeight = height
        cachedUiMode = uiMode
        cacheDirty = false

        val maxRadius = minOf(width, height) * 0.5f
        cachedRadiusPx = (cornerRadiusDp * density).coerceAtMost(maxRadius)
        localDockRect.set(0f, 0f, width, height)

        val isDark = uiMode == Configuration.UI_MODE_NIGHT_YES
        val primaryColor = context.getColor(R.color.materialColorPrimary)
        val tertiaryColor = context.getColor(R.color.materialColorTertiary)
        val surfaceContainer = context.getColor(R.color.materialColorSurfaceContainer)
        val surfaceContainerHigh = context.getColor(R.color.materialColorSurfaceContainerHigh)
        val outlineColor = context.getColor(R.color.materialColorOutline)
        cachedPrimaryColor = primaryColor

        // Exactly the folder's glass: the dock's radius, opacity and border settings do not
        // change it
        glass =
            if (dockStyle == STYLE_GLASS_FROST) {
                context.getDrawable(R.drawable.bg_graphium_glass)!!.mutate().apply {
                    setBounds(0, 0, width.toInt(), height.toInt())
                }
            } else {
                null
            }

        // Fill paint cache
        val baseFillColor =
            when (dockStyle) {
                STYLE_NEON_PRISM ->
                    if (isDark) Color.rgb(16, 20, 30)
                    else ColorUtils.blendARGB(surfaceContainer, primaryColor, 0.08f)
                STYLE_TONAL -> surfaceContainerHigh
                STYLE_STEALTH ->
                    if (isDark) Color.rgb(10, 12, 16) else Color.rgb(24, 28, 36)
                else -> surfaceContainer
            }
        fillPaint.shader = null
        fillPaint.color = baseFillColor
        cachedBaseFillAlpha = ((opacityPercent / 100f) * 255f).toInt().coerceIn(0, 255)

        // Sheen shader cache (local coordinates 0..width, 0..height*0.55)
        cachedHasSheen = dockStyle == STYLE_GLASS_FROST || dockStyle == STYLE_NEON_PRISM
        if (cachedHasSheen) {
            val sheenTint = if (dockStyle == STYLE_NEON_PRISM) primaryColor else Color.WHITE
            sheenPaint.shader =
                LinearGradient(
                    0f,
                    0f,
                    0f,
                    height * 0.55f,
                    sheenTint,
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            cachedBaseSheenAlpha =
                ((if (isDark) 36 else 95) * (opacityPercent / 100f)).toInt().coerceIn(0, 255)
        } else {
            sheenPaint.shader = null
            cachedBaseSheenAlpha = 0
        }

        // Border stroke & shader cache (local coordinates)
        val strokeDp =
            when (borderWidthLevel) {
                0 -> 1.0f
                2 -> 2.25f
                else -> 1.5f
            }
        val strokePx = strokeDp * density
        val halfStroke = strokePx * 0.5f
        localStrokeRect.set(halfStroke, halfStroke, width - halfStroke, height - halfStroke)
        cachedStrokeRadiusPx = (cachedRadiusPx - halfStroke).coerceAtLeast(0f)

        borderPaint.strokeWidth = strokePx
        glowPaint.strokeWidth = strokePx * 3.0f
        glowPaint.color = primaryColor
        cachedBaseBorderAlpha = if (dockStyle == STYLE_NEON_PRISM) 235 else 185

        when (dockStyle) {
            STYLE_NEON_PRISM -> {
                borderPaint.shader =
                    LinearGradient(
                        localStrokeRect.left,
                        localStrokeRect.top,
                        localStrokeRect.right,
                        localStrokeRect.bottom,
                        primaryColor,
                        tertiaryColor,
                        Shader.TileMode.CLAMP,
                    )
            }
            STYLE_GLASS_FROST -> {
                val topEdge = if (isDark) Color.WHITE else primaryColor
                val bottomEdge = ColorUtils.setAlphaComponent(outlineColor, 165)
                borderPaint.shader =
                    LinearGradient(
                        localStrokeRect.left,
                        localStrokeRect.top,
                        localStrokeRect.right,
                        localStrokeRect.bottom,
                        topEdge,
                        bottomEdge,
                        Shader.TileMode.CLAMP,
                    )
            }
            STYLE_STEALTH -> {
                borderPaint.shader = null
                borderPaint.color = ColorUtils.blendARGB(Color.WHITE, primaryColor, 0.35f)
                cachedBaseBorderAlpha = 112
            }
            else -> {
                borderPaint.shader = null
                borderPaint.color = ColorUtils.blendARGB(outlineColor, primaryColor, 0.3f)
            }
        }
    }

    /** Draws the floating dock wrapper and/or border behind the hotseat icon container. */
    fun drawDockBackground(canvas: Canvas) {
        if (!wrapperEnabled && !borderEnabled) return
        val icons = hotseat.shortcutsAndWidgets ?: return
        if (icons.visibility != View.VISIBLE || icons.width <= 0 || icons.height <= 0) return

        val containerAlpha = icons.alpha
        if (containerAlpha <= 0.01f) return

        // The bounds of the icons in the first and last cells, then the same space around them
        val activity: ActivityContext = ActivityContext.lookupContext(context)
        val iconSize = activity.deviceProfile.workspaceProfile.iconSizePx
        hotseat.cellToRect(0, 0, 1, 1, cellBounds)
        var topInCell = (cellBounds.height() - iconSize) / 2
        val firstIcon = icons.getChildAt(0)
        if (firstIcon is BubbleTextView) {
            firstIcon.getIconBounds(iconBounds)
            topInCell = iconBounds.top
        }
        val iconLeft = cellBounds.left + (cellBounds.width() - iconSize) / 2f
        val iconTop = (cellBounds.top + topInCell).toFloat()
        hotseat.cellToRect(hotseat.countX - 1, hotseat.countY - 1, 1, 1, cellBounds)
        val iconRight = cellBounds.right - (cellBounds.width() - iconSize) / 2f
        val iconBottom = (cellBounds.top + topInCell + iconSize).toFloat()

        // Less than asked for only where the hotseat has no more room, and then on all sides
        val padding =
            minOf(
                    paddingPx,
                    iconLeft - minEdgeInsetPx,
                    hotseat.width - minEdgeInsetPx - iconRight,
                    minOf(iconTop, hotseat.height - iconBottom),
                )
                .coerceAtLeast(0f)

        val baseLeft = iconLeft - padding
        val baseRight = iconRight + padding
        val baseTop = iconTop - padding
        val baseBottom = iconBottom + padding

        val width = baseRight - baseLeft
        val height = baseBottom - baseTop
        if (width <= 0f || height <= 0f) return

        ensureRenderCache(width, height)

        val alphaScale = containerAlpha.coerceIn(0f, 1f)
        val saveCount = canvas.save()
        canvas.translate(baseLeft + icons.translationX, baseTop + icons.translationY + dockTranslateY)
        if (dockScale != 1f) {
            canvas.scale(dockScale, dockScale, width * 0.5f, height * 0.5f)
        }

        val glassDrawable = glass
        if (wrapperEnabled && glassDrawable != null) {
            glassDrawable.alpha = (255 * alphaScale).toInt().coerceIn(0, 255)
            glassDrawable.draw(canvas)
        } else if (wrapperEnabled) {
            fillPaint.alpha = (cachedBaseFillAlpha * alphaScale).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(localDockRect, cachedRadiusPx, cachedRadiusPx, fillPaint)

            if (cachedHasSheen) {
                sheenPaint.alpha = (cachedBaseSheenAlpha * alphaScale).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(localDockRect, cachedRadiusPx, cachedRadiusPx, sheenPaint)
            }
        }

        if (borderEnabled) {
            val baseGlow = if (dockStyle == STYLE_NEON_PRISM) 0.24f else 0f
            val totalGlow = (baseGlow + borderGlowProgress * 0.45f).coerceIn(0f, 0.72f)
            if (totalGlow > 0.01f) {
                glowPaint.alpha = (totalGlow * 128f * alphaScale).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(
                    localStrokeRect,
                    cachedStrokeRadiusPx,
                    cachedStrokeRadiusPx,
                    glowPaint,
                )
            }

            val borderAlpha =
                (cachedBaseBorderAlpha + (borderGlowProgress * 60f).toInt()).coerceAtMost(255)
            borderPaint.alpha = (borderAlpha * alphaScale).toInt().coerceIn(0, 255)
            if (glassDrawable == null || !wrapperEnabled) {
                canvas.drawRoundRect(
                    localStrokeRect,
                    cachedStrokeRadiusPx,
                    cachedStrokeRadiusPx,
                    borderPaint,
                )
            }
        }

        canvas.restoreToCount(saveCount)
    }

    /** Plays a crisp spring launch & neighbor wave animation when opening an app from the dock. */
    fun animateAppLaunch(launchedView: View?) {
        if (!animationEnabled) return

        val icons = hotseat.shortcutsAndWidgets ?: return
        var targetCellX = -1
        var targetCellY = -1
        if (launchedView?.layoutParams is CellLayoutLayoutParams) {
            val lp = launchedView.layoutParams as CellLayoutLayoutParams
            targetCellX = lp.cellX
            targetCellY = lp.cellY
        }

        lastLaunchedCellX = targetCellX
        lastLaunchedCellY = targetCellY
        lastLaunchTimeMs = SystemClock.uptimeMillis()
        pendingReturnAnimation = true

        if (launchedView != null) {
            launchedView.animate().cancel()
            launchedView
                .animate()
                .scaleX(1.12f)
                .scaleY(1.12f)
                .translationY(-dp(6f))
                .setDuration(110L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    launchedView
                        .animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setDuration(220L)
                        .setInterpolator(OvershootInterpolator(1.5f))
                        .start()
                }
                .start()
        }

        if (targetCellX >= 0) {
            val count = icons.childCount
            for (i in 0 until count) {
                val child = icons.getChildAt(i)
                if (child === launchedView) continue
                val lp = child.layoutParams as? CellLayoutLayoutParams ?: continue
                val dist =
                    if (hotseat.isHasVerticalHotseat) kotlin.math.abs(lp.cellY - targetCellY)
                    else kotlin.math.abs(lp.cellX - targetCellX)
                if (dist in 1..2) {
                    val pushScale = if (dist == 1) 0.95f else 0.975f
                    val liftY = if (dist == 1) dp(2.5f) else dp(1.2f)
                    child.animate().cancel()
                    child
                        .animate()
                        .scaleX(pushScale)
                        .scaleY(pushScale)
                        .translationY(liftY)
                        .setStartDelay((dist * 16L))
                        .setDuration(115L)
                        .setInterpolator(DecelerateInterpolator())
                        .withEndAction {
                            child
                                .animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .translationY(0f)
                                .setDuration(210L)
                                .setInterpolator(OvershootInterpolator(1.25f))
                                .start()
                        }
                        .start()
                }
            }
        }

        activeDockAnimator?.cancel()
        val pulseAnim =
            ValueAnimator.ofFloat(0f, 1f, 0f).apply {
                duration = 280L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    val v = anim.animatedValue as Float
                    dockScale = 1f + 0.02f * v
                    dockTranslateY = -dp(2f) * v
                    borderGlowProgress = v
                    hotseat.postInvalidateOnAnimation()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            dockScale = 1f
                            dockTranslateY = 0f
                            borderGlowProgress = 0f
                            hotseat.postInvalidateOnAnimation()
                        }
                    }
                )
            }
        activeDockAnimator = pulseAnim
        pulseAnim.start()
    }

    /**
     * Called on [Launcher.onResume]: reloads dock customization preferences immediately and plays
     * a smooth spring settle animation when returning/closing an app launched from the dock.
     */
    fun onLauncherResumed() {
        reloadPrefs()
        hotseat.postInvalidateOnAnimation()

        if (!animationEnabled || !pendingReturnAnimation) {
            pendingReturnAnimation = false
            return
        }
        pendingReturnAnimation = false

        if (SystemClock.uptimeMillis() - lastLaunchTimeMs > 30 * 60 * 1000L) {
            return
        }

        activeDockAnimator?.cancel()

        val dockSettle =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 300L
                interpolator = OvershootInterpolator(1.3f)
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    dockScale = 0.96f + 0.04f * t
                    dockTranslateY = dp(7f) * (1f - t)
                    hotseat.postInvalidateOnAnimation()
                }
            }

        val glowFade =
            ValueAnimator.ofFloat(0.75f, 0f).apply {
                duration = 320L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    borderGlowProgress = anim.animatedValue as Float
                    hotseat.postInvalidateOnAnimation()
                }
            }

        val set =
            AnimatorSet().apply {
                playTogether(dockSettle, glowFade)
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            dockScale = 1f
                            dockTranslateY = 0f
                            borderGlowProgress = 0f
                            hotseat.postInvalidateOnAnimation()
                        }
                    }
                )
            }

        val returningView =
            if (lastLaunchedCellX >= 0 && lastLaunchedCellY >= 0) {
                hotseat.getChildAt(lastLaunchedCellX, lastLaunchedCellY)
            } else {
                null
            }
        if (returningView != null) {
            returningView.animate().cancel()
            returningView.scaleX = 1.1f
            returningView.scaleY = 1.1f
            returningView.translationY = -dp(4f)
            val sx = ObjectAnimator.ofFloat(returningView, View.SCALE_X, 1.1f, 1f)
            val sy = ObjectAnimator.ofFloat(returningView, View.SCALE_Y, 1.1f, 1f)
            val ty = ObjectAnimator.ofFloat(returningView, View.TRANSLATION_Y, -dp(4f), 0f)
            sx.duration = 280L
            sy.duration = 280L
            ty.duration = 280L
            sx.interpolator = OvershootInterpolator(1.35f)
            sy.interpolator = OvershootInterpolator(1.35f)
            ty.interpolator = OvershootInterpolator(1.35f)
            set.playTogether(sx, sy, ty)
        }

        activeDockAnimator = set
        set.start()
    }

    private fun dp(value: Float): Float =
        if (density > 0f) value * density
        else TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics,
        )

    companion object {
        /** How far the dock's background reaches around its icons, where there is room. */
        const val DOCK_PADDING_DP = 12
        const val STYLE_GLASS_FROST = 0
        const val STYLE_NEON_PRISM = 1
        const val STYLE_TONAL = 2
        const val STYLE_STEALTH = 3
    }
}
