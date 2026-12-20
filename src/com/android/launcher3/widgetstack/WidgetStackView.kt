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
package com.android.launcher3.widgetstack

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.AdapterView
import android.widget.FrameLayout
import com.android.app.animation.Interpolators
import com.android.launcher3.Launcher
import com.android.launcher3.Reorderable
import com.android.launcher3.dragndrop.DraggableView
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.WidgetStackInfo
import com.android.launcher3.popup.WorkspaceLongPressOptions
import com.android.launcher3.touch.ItemLongClickListener
import com.android.launcher3.util.MultiTranslateDelegate
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.RoundedCornerEnforcement
import com.android.launcher3.widget.util.WidgetSizeHandler.Companion.updateSizeRanges
import java.util.function.Predicate
import kotlin.math.abs

/**
 * Shows the widgets of a [WidgetStackInfo] one at a time. Swiping left or right, or up or down,
 * changes the widget, with page dots at the bottom or at the right for a moment. A long press
 * anywhere drags the stack, or shows its frame.
 *
 * Every widget sits in a page of its own, which is what moves while swiping, so that the
 * translations the launcher sets on widget views are left alone.
 */
class WidgetStackView(context: Context) : FrameLayout(context), DraggableView, Reorderable {

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val activityContext: ActivityContext = ActivityContext.lookupContext(context)
    private val widgetPadding: Rect
        get() = activityContext.deviceProfile.workspaceProfile.widgetPadding

    private var current = 0

    // Gesture
    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private var vertical = false
    private var offset = 0f
    private var longPressed = false
    private var moved = false
    private var velocityTracker: VelocityTracker? = null
    private var settleAnimator: ValueAnimator? = null
    private val longPress = Runnable { onLongPressed() }

    // Indicator
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var indicatorAlpha = 0f
    private var indicatorAnimator: ValueAnimator? = null
    private val hideIndicator = Runnable { fadeIndicator() }

    override val translateDelegate = MultiTranslateDelegate(this)

    override var reorderBounceScale = 1f
        set(value) {
            field = value
            scaleX = value
            scaleY = value
        }

    val info: WidgetStackInfo
        get() = tag as WidgetStackInfo

    val pageCount: Int
        get() = childCount

    init {
        setWillNotDraw(false)
        clipChildren = true
        val radius = RoundedCornerEnforcement.computeEnforcedRadius(context)
        outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val pad = widgetPadding
                    outline.setRoundRect(
                        pad.left,
                        pad.top,
                        view.width - pad.right,
                        view.height - pad.bottom,
                        radius,
                    )
                }
            }
        clipToOutline = true
    }

    // The container pads icons to center them, which must not shrink the widgets
    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {}

    // Widgets

    private fun page(index: Int) = getChildAt(index) as FrameLayout

    private fun widgetAt(index: Int): View = page(index).getChildAt(0)

    fun widgetViews(): List<View> = (0 until childCount).map { widgetAt(it) }

    fun currentWidgetView(): View? = if (current < childCount) widgetAt(current) else null

    /** Adds the view of a widget which is already, or is about to be, in the contents. */
    fun addWidget(view: View, item: LauncherAppWidgetInfo) {
        endSettle()
        info.add(item)
        (view.parent as? ViewGroup)?.removeView(view)
        view.setOnLongClickListener(null)
        view.visibility = VISIBLE
        view.translationX = 0f
        view.translationY = 0f
        if (view is LauncherAppWidgetHostView) view.scaleToFit = 1f

        val order = info.getContents().map { it.id }
        val position = order.indexOf(item.id)
        var index = 0
        while (index < childCount && order.indexOf((widgetAt(index).tag as ItemInfo).id) < position) {
            index++
        }
        val page = FrameLayout(context)
        page.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(page, index, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        current = index
        updateWidgetSize(view)
        resetPages()
    }

    /** Puts the pages in the order of the contents, keeping the same widget in view. */
    fun applyOrder() {
        endSettle()
        val shown = currentWidgetView() ?: return
        val order = info.getContents().map { it.id }
        val pages =
            (0 until childCount)
                .map { getChildAt(it) as FrameLayout }
                .sortedBy { order.indexOf((it.getChildAt(0).tag as ItemInfo).id) }
        pages.forEach { it.bringToFront() }
        current = pages.indexOfFirst { it.getChildAt(0) === shown }.coerceAtLeast(0)
        resetPages()
        requestLayout()
    }

    /** Removes the view of the widget, leaving the contents as they are. */
    fun removeWidgetView(item: ItemInfo): View? {
        endSettle()
        for (index in 0 until childCount) {
            val view = widgetAt(index)
            if ((view.tag as ItemInfo).id != item.id) continue
            page(index).removeView(view)
            removeViewAt(index)
            if (current > index || current >= childCount) current = maxOf(0, current - 1)
            resetPages()
            return view
        }
        return null
    }

    /** Drops widgets which no longer exist, as when their app is uninstalled. */
    fun removeMatching(matcher: Predicate<ItemInfo>) {
        info.getWidgets().filter { matcher.test(it) }.forEach {
            removeWidgetView(it)
            info.remove(it)
        }
    }

    fun updateWidgetSizes() = widgetViews().forEach { updateWidgetSize(it) }

    private fun updateWidgetSize(view: View) {
        if (view is LauncherAppWidgetHostView && isAttachedToWindow) {
            view.updateSizeRanges(info.spanX, info.spanY)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateWidgetSizes()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(longPress)
        removeCallbacks(hideIndicator)
        endSettle()
        indicatorAnimator?.cancel()
        indicatorAlpha = 0f
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val pad = widgetPadding
        val childWidth =
            MeasureSpec.makeMeasureSpec(maxOf(0, width - pad.left - pad.right), MeasureSpec.EXACTLY)
        val childHeight =
            MeasureSpec.makeMeasureSpec(maxOf(0, height - pad.top - pad.bottom), MeasureSpec.EXACTLY)
        for (index in 0 until childCount) {
            getChildAt(index).measure(childWidth, childHeight)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val pad = widgetPadding
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            child.layout(
                pad.left,
                pad.top,
                pad.left + child.measuredWidth,
                pad.top + child.measuredHeight,
            )
        }
        if (changed) invalidateOutline()
    }

    private fun resetPages() {
        for (index in 0 until childCount) {
            val page = getChildAt(index)
            page.translationX = 0f
            page.translationY = 0f
            page.visibility = if (index == current) VISIBLE else INVISIBLE
        }
        invalidate()
    }

    // Touch

    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                endSettle()
                downX = event.x
                downY = event.y
                swiping = false
                longPressed = false
                moved = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                // Keep the home screen from paging or opening All Apps while the stack is swiped
                if (childCount > 1) parent.requestDisallowInterceptTouchEvent(true)
                super.dispatchTouchEvent(event)
                postDelayed(longPress, (ViewConfiguration.getLongPressTimeout() * 0.75f).toLong())
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressed) return true
                velocityTracker?.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY
                if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    moved = true
                    removeCallbacks(longPress)
                    startSwipe(event, abs(dy) > abs(dx))
                }
                if (swiping) {
                    val size = pageSize()
                    offset = (if (vertical) dy else dx).coerceIn(-size, size)
                    positionPages()
                    showIndicator(false)
                    return true
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                val wasLongPressed = longPressed
                if (swiping) {
                    velocityTracker?.addMovement(event)
                    settle(event.actionMasked == MotionEvent.ACTION_CANCEL)
                }
                val handled = swiping || wasLongPressed
                swiping = false
                longPressed = false
                velocityTracker?.recycle()
                velocityTracker = null
                if (handled) return true
                if (event.actionMasked == MotionEvent.ACTION_UP && !moved && childCount == 0) {
                    performClick()
                    WorkspaceLongPressOptions.openWidgetPicker(context, info.id)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> removeCallbacks(longPress)
        }
        super.dispatchTouchEvent(event)
        return true
    }

    /** Touches which no widget took end here. The long press is timed above. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    private fun startSwipe(event: MotionEvent, isVertical: Boolean) {
        if (childCount < 2) return
        // A list in the widget keeps vertical swipes for itself
        if (isVertical && currentWidgetView()?.let { scrollsVertically(it) } == true) return
        swiping = true
        vertical = isVertical
        parent.requestDisallowInterceptTouchEvent(true)
        cancelChildTouch(event)
    }

    private fun cancelChildTouch(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private fun scrollsVertically(view: View): Boolean {
        if (view is AdapterView<*>) return true
        if (view.canScrollVertically(1) || view.canScrollVertically(-1)) return true
        if (view !is ViewGroup) return false
        val x = downX - widgetPadding.left
        val y = downY - widgetPadding.top
        return (0 until view.childCount).any {
            val child = view.getChildAt(it)
            child.visibility == VISIBLE && containsPoint(view, child, x, y) && scrollsVertically(child)
        }
    }

    /** Whether the point, in the coordinates of the widget, is on the child of the parent. */
    private fun containsPoint(parent: ViewGroup, child: View, x: Float, y: Float): Boolean {
        var left = child.left
        var top = child.top
        var view: View = parent
        while (view !is LauncherAppWidgetHostView) {
            left += view.left - view.scrollX
            top += view.top - view.scrollY
            view = view.parent as? View ?: break
        }
        return x >= left && x < left + child.width && y >= top && y < top + child.height
    }

    private fun onLongPressed() {
        if (!isAttachedToWindow || !hasWindowFocus()) return
        longPressed = true
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        // The drag layer takes over the rest of the touch
        parent?.requestDisallowInterceptTouchEvent(false)
        if (ItemLongClickListener.INSTANCE_WORKSPACE.onLongClick(this)) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    override fun cancelLongPress() {
        super.cancelLongPress()
        removeCallbacks(longPress)
    }

    // Paging

    private fun pageSize(): Float {
        val pad = widgetPadding
        val size =
            if (vertical) height - pad.top - pad.bottom else width - pad.left - pad.right
        return maxOf(1, size).toFloat()
    }

    /** The page coming in: the next one when swiping left or up, else the previous one. */
    private fun neighbor(): Int = (current + (if (offset < 0) 1 else childCount - 1)) % childCount

    private fun positionPages() {
        val incoming = neighbor()
        val incomingOffset = if (offset < 0) offset + pageSize() else offset - pageSize()
        for (index in 0 until childCount) {
            val page = getChildAt(index)
            val translation =
                when (index) {
                    current -> offset
                    incoming -> incomingOffset
                    else -> null
                }
            page.visibility = if (translation == null) INVISIBLE else VISIBLE
            page.translationX = if (vertical) 0f else translation ?: 0f
            page.translationY = if (vertical) translation ?: 0f else 0f
        }
    }

    private fun settle(cancelled: Boolean) {
        val velocity =
            velocityTracker?.let {
                it.computeCurrentVelocity(1000)
                if (vertical) it.yVelocity else it.xVelocity
            } ?: 0f
        val flung = abs(velocity) > minFlingVelocity * 4 && velocity * offset > 0
        val change = !cancelled && offset != 0f && (flung || abs(offset) > pageSize() * 0.3f)
        val target = if (change) neighbor() else current
        val end = if (change) pageSize() * (if (offset < 0) -1 else 1) else 0f
        // Keeps the direction while the offset runs to zero
        val direction = if (offset < 0) -0.001f else 0.001f

        settleAnimator =
            ValueAnimator.ofFloat(offset, end).apply {
                duration = SETTLE_MILLIS
                interpolator = Interpolators.DECELERATE_2
                addUpdateListener {
                    val value = it.animatedValue as Float
                    offset = if (value == 0f) direction else value
                    positionPages()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            current = target
                            offset = 0f
                            resetPages()
                            showIndicator(true)
                        }
                    }
                )
                start()
            }
    }

    private fun endSettle() {
        settleAnimator?.end()
        settleAnimator = null
    }

    // Indicator

    private fun showIndicator(hideLater: Boolean) {
        indicatorAnimator?.cancel()
        removeCallbacks(hideIndicator)
        indicatorAlpha = 1f
        if (hideLater) postDelayed(hideIndicator, INDICATOR_MILLIS)
        invalidate()
    }

    private fun fadeIndicator() {
        indicatorAnimator =
            ValueAnimator.ofFloat(indicatorAlpha, 0f).apply {
                duration = INDICATOR_FADE_MILLIS
                addUpdateListener {
                    indicatorAlpha = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val count = childCount
        if (count == 0) {
            drawEmpty(canvas)
            return
        }
        if (indicatorAlpha <= 0f || count < 2) return

        val shown = if (swiping && abs(offset) > pageSize() / 2) neighbor() else current
        val pad = widgetPadding
        val gap = minOf(12 * density, (pageSize() - 16 * density) / count)
        val radius = 3 * density
        val length = gap * (count - 1)
        val inset = 10 * density
        val x = if (vertical) width - pad.right - inset else (width - length) / 2f
        val y = if (vertical) (height - length) / 2f else height - pad.bottom - inset

        // A dark backing keeps the dots visible on light widgets
        dotPaint.color = 0x66000000
        dotPaint.alpha = (0x66 * indicatorAlpha).toInt()
        val backing = 3 * radius
        canvas.drawRoundRect(
            x - backing,
            y - backing,
            (if (vertical) x else x + length) + backing,
            (if (vertical) y + length else y) + backing,
            backing,
            backing,
            dotPaint,
        )
        for (index in 0 until count) {
            dotPaint.color = -1
            dotPaint.alpha = (indicatorAlpha * if (index == shown) 255 else 100).toInt()
            canvas.drawCircle(
                if (vertical) x else x + index * gap,
                if (vertical) y + index * gap else y,
                radius,
                dotPaint,
            )
        }
    }

    private fun drawEmpty(canvas: Canvas) {
        val pad = widgetPadding
        val radius = RoundedCornerEnforcement.computeEnforcedRadius(context)
        dotPaint.color = 0x55000000
        canvas.drawRoundRect(
            pad.left.toFloat(),
            pad.top.toFloat(),
            (width - pad.right).toFloat(),
            (height - pad.bottom).toFloat(),
            radius,
            radius,
            dotPaint,
        )
        dotPaint.color = -1
        dotPaint.textAlign = Paint.Align.CENTER
        dotPaint.textSize = 13 * density
        canvas.drawText(
            resources.getString(com.android.launcher3.R.string.widget_stack_empty),
            width / 2f,
            height / 2f - (dotPaint.ascent() + dotPaint.descent()) / 2,
            dotPaint,
        )
    }

    // Dragging

    fun showFrame(launcher: Launcher) {
        if (isAttachedToWindow) WidgetStackEditFrame.show(launcher, this)
    }

    override fun getViewType(): Int = DraggableView.DRAGGABLE_WIDGET

    override fun getWorkspaceVisualDragBounds(bounds: Rect) {
        bounds.set(0, 0, width, height)
    }

    private companion object {
        const val SETTLE_MILLIS = 220L
        const val INDICATOR_MILLIS = 1200L
        const val INDICATOR_FADE_MILLIS = 300L
    }
}
