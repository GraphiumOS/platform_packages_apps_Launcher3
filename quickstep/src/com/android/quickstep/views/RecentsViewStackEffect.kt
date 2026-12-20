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
package com.android.quickstep.views

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewTreeObserver
import java.util.function.Consumer
import java.util.function.Supplier
import kotlin.math.abs

/**
 * Lays the cards of the overview carousel one over another. A newer card covers the older one beside
 * it, older cards are gathered under the middle one, and each card slides out as it is scrolled to.
 *
 * Positions follow the scroll and every other movement of the cards, as they are worked out before
 * each frame is drawn.
 *
 * @param strength how much of the effect to show, from 0 to 1
 * @param onTaskMoved called when a card was moved by the effect
 */
class RecentsViewStackEffect(
    private val recentsView: RecentsView<*, *>,
    private val strength: Supplier<Float>,
    private val onTaskMoved: Consumer<TaskView>,
) : ViewTreeObserver.OnPreDrawListener {

    /** Whether cards overlap now, which also means that newer cards are drawn last. */
    var isStacked = false
        private set

    private val shadowWidth = SHADOW_WIDTH_DP * recentsView.resources.displayMetrics.density
    private val shadowPaint =
        Paint().apply {
            // Fades out leftwards from x = 0
            shader =
                LinearGradient(
                    0f,
                    0f,
                    -shadowWidth,
                    0f,
                    SHADOW_COLOR,
                    0,
                    Shader.TileMode.CLAMP,
                )
        }
    private var shadowAlpha = 0f
    private var shadowState = 0

    override fun onPreDraw(): Boolean {
        val handler = recentsView.pagedOrientationHandler
        // Not in the sideways overview of a launcher which does not rotate
        val amount = if (handler.getPrimaryValue(1, 0) == 1) strength.get().coerceIn(0f, 1f) else 0f
        val newerSide =
            if (handler.getRecentsRtlSetting(recentsView.resources)) 1f else -1f
        val wasStacked = isStacked
        isStacked = amount > 0f
        shadowAlpha = amount
        var state = 0
        for (i in 0 until recentsView.childCount) {
            val task = recentsView.getChildAt(i) as? TaskView ?: continue
            val step = (task.width + recentsView.pageSpacing).toFloat()
            var shift = 0f
            if (amount > 0f && step > 0f) {
                // Where the card would be from the middle of the screen without this effect
                val position =
                    recentsView.getScrollForPage(i) - recentsView.scrollX +
                        task.translationX - task.stackTranslationX - task.nonGridTranslationX
                val cards = position * newerSide / step
                shift = (place(cards, task.width.toFloat(), step) - cards * step) *
                    newerSide * amount
            }
            if (abs(task.stackTranslationX - shift) > .5f || (shift == 0f &&
                    task.stackTranslationX != 0f)) {
                task.stackTranslationX = shift
                onTaskMoved.accept(task)
            }
            for (value in floatArrayOf(task.x, task.y, task.scaleX, task.alpha)) {
                state = 31 * state + value.toBits()
            }
        }
        // The shadows are drawn by the parent, which a card moving by itself does not redraw
        if (wasStacked != isStacked || (isStacked && state != shadowState)) {
            recentsView.invalidate()
        }
        shadowState = state
        return true
    }

    /**
     * Where a card belongs, from the middle of the screen towards the newer side.
     *
     * @param cards distance in cards from the middle, positive on the newer side
     */
    private fun place(cards: Float, width: Float, step: Float): Float =
        when {
            cards > 1f -> NEWER_OFFSET * width + (cards - 1f) * step
            cards >= 0f -> cards * NEWER_OFFSET * width
            cards >= -1f -> cards * OLDER_OFFSET * width
            else -> (-OLDER_OFFSET + (cards + 1f) * OLDEST_OFFSET) * width
        }

    /** A shadow which a card casts on the older cards under it. */
    fun drawShadow(canvas: Canvas, child: View) {
        if (!isStacked || child !is TaskView || child.visibility != View.VISIBLE) return
        val top = child.snapshotViews.firstOrNull()?.top ?: return
        val olderSideIsLeft =
            recentsView.pagedOrientationHandler.getRecentsRtlSetting(recentsView.resources)
        shadowPaint.alpha = (255 * shadowAlpha * child.alpha).toInt()

        val saved = canvas.save()
        canvas.translate(child.left.toFloat(), child.top.toFloat())
        canvas.concat(child.matrix)
        if (!olderSideIsLeft) canvas.scale(-1f, 1f, child.width / 2f, 0f)
        canvas.drawRect(
            -shadowWidth,
            top + shadowWidth,
            0f,
            child.height - shadowWidth,
            shadowPaint,
        )
        canvas.restoreToCount(saved)
    }

    private companion object {
        // Distances between cards, as parts of the card width
        const val NEWER_OFFSET = .82f
        const val OLDER_OFFSET = .3f
        const val OLDEST_OFFSET = .2f

        const val SHADOW_WIDTH_DP = 18
        const val SHADOW_COLOR = 0x59000000
    }
}
