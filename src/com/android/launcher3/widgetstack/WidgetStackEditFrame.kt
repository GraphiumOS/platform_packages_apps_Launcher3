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

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherConstants.ActivityCodes
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.popup.WorkspaceLongPressOptions
import com.android.launcher3.touch.ItemLongClickListener
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widgetstack.WidgetStacks.cellLayout
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The controls of a widget stack, shown after a long press: a handle on each side and a round one
 * on the bottom right corner (which resizes both ways) to resize it, and buttons to remove the stack, remove or take out the widget shown, and add one. Dragging the stack
 * moves it and a tap outside hides the controls.
 */
@SuppressLint("ViewConstructor")
internal class WidgetStackEditFrame
private constructor(private val launcher: Launcher, private val stack: WidgetStackView) :
    AbstractFloatingView(launcher, null) {

    private enum class Button(val glyph: String) {
        REMOVE_STACK("×"),
        REMOVE_WIDGET("−"),
        TAKE_OUT("↗"),
        SETTINGS("⚙"),
        ADD("+"),
        /** A labelled button under the frame, unlike the others. */
        LIST(""),
    }

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(launcher).scaledTouchSlop
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The handle being dragged, both 0 when none
    private var handleX = 0
    private var handleY = 0
    private var downX = 0f
    private var downY = 0f
    private var startCellX = 0
    private var startCellY = 0
    private var startSpanX = 0
    private var startSpanY = 0
    private var pressed: Button? = null
    private var pressedInside = false
    /** Whether the touch now belongs to a drag started from here. */
    private var forwarding = false

    private val drawnBounds = Rect()
    private val followStack =
        ViewTreeObserver.OnPreDrawListener {
            if (stack.cellLayout() != null && drawnBounds != bounds()) invalidate()
            true
        }

    init {
        setWillNotDraw(false)
    }

    private fun attach() {
        val lp =
            BaseDragLayer.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        lp.ignoreInsets = true
        layoutParams = lp
        launcher.dragLayer.addView(this)
        viewTreeObserver.addOnPreDrawListener(followStack)
        mIsOpen = true
    }

    /** The bounds of the stack in the drag layer, from its cells so it need not be laid out. */
    private fun bounds(): Rect {
        val layout = stack.cellLayout() ?: return Rect()
        val info = stack.info
        val cells = Rect()
        layout.cellToRect(info.cellX, info.cellY, info.spanX, info.spanY, cells)
        val corners =
            floatArrayOf(
                cells.left.toFloat(),
                cells.top.toFloat(),
                cells.right.toFloat(),
                cells.bottom.toFloat(),
            )
        launcher.dragLayer.getDescendantCoordRelativeToSelf(layout, corners)
        return Rect(
            corners[0].roundToInt(),
            corners[1].roundToInt(),
            corners[2].roundToInt(),
            corners[3].roundToInt(),
        )
    }

    private fun frame() = RectF(bounds()).apply { inset(4 * density, 4 * density) }

    /** The middles of the left, right, top and bottom sides, with the way each one resizes. */
    private fun handles(frame: RectF) =
        listOf(
            Triple(frame.left to frame.centerY(), -1, 0),
            Triple(frame.right to frame.centerY(), 1, 0),
            Triple(frame.centerX() to frame.top, 0, -1),
            Triple(frame.centerX() to frame.bottom, 0, 1),
        )

    /** The round handle on the bottom right corner, which resizes both width and height. */
    private fun cornerHandle(frame: RectF) = Triple(frame.right to frame.bottom, 1, 1)

    private fun buttons(frame: RectF): List<Pair<Button, Pair<Float, Float>>> {
        val inset = BUTTON_INSET_DP * density
        val hasWidget = stack.pageCount > 0
        return listOfNotNull(
            Button.REMOVE_STACK to (frame.right - inset to frame.top + inset),
            (Button.REMOVE_WIDGET to (frame.left + inset to frame.top + inset)).takeIf { hasWidget },
            (Button.TAKE_OUT to (frame.left + inset to frame.bottom - inset)).takeIf { hasWidget },
            Button.ADD to (frame.right - inset to frame.bottom - inset),
            (Button.SETTINGS to (frame.right - inset - 36 * density to frame.top + inset))
                .takeIf { reconfigurableWidget() != null },
        )
    }

    /** The widget shown, if it has settings which can be changed. */
    private fun reconfigurableWidget(): LauncherAppWidgetHostView? {
        val view = stack.currentWidgetView() as? LauncherAppWidgetHostView ?: return null
        val info = view.appWidgetInfo ?: return null
        val reconfigurable =
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
        return view.takeIf { reconfigurable && info.configure != null }
    }

    /** Under the stack, or above it at the bottom of the screen. */
    private fun listButton(frame: RectF): RectF? {
        if (stack.pageCount == 0) return null
        paint.textSize = 14 * density
        val half = paint.measureText(launcher.getString(R.string.widget_stack_edit_widgets)) / 2 + 16 * density
        val height = 36 * density
        val gap = 12 * density
        val x = frame.centerX().coerceIn(half, maxOf(half, width - half))
        val below = frame.bottom + gap
        val top = if (below + height < launcher.dragLayer.height - 48 * density) below else frame.top - gap - height
        return RectF(x - half, top, x + half, top + height)
    }

    private fun buttonAt(x: Float, y: Float): Button? {
        if (listButton(frame())?.contains(x, y) == true) return Button.LIST
        return buttons(frame())
            .firstOrNull { hypot(x - it.second.first, y - it.second.second) <= 20 * density }
            ?.first
    }

    override fun onDraw(canvas: Canvas) {
        if (stack.cellLayout() == null) return
        drawnBounds.set(bounds())
        val frame = frame()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * density
        paint.color = 0xAAFFFFFF.toInt()
        canvas.drawRoundRect(frame, 20 * density, 20 * density, paint)

        paint.style = Paint.Style.FILL
        handles(frame).forEach { (center, _, _) ->
            paint.color = -1
            canvas.drawCircle(center.first, center.second, 9 * density, paint)
            paint.color = 0xFF4285F4.toInt()
            canvas.drawCircle(center.first, center.second, 6 * density, paint)
        }
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 18 * density
        buttons(frame).forEach { (button, center) ->
            paint.color = 0xFFE0E0E0.toInt()
            canvas.drawCircle(center.first, center.second, 13 * density, paint)
            paint.color = 0xFF202020.toInt()
            canvas.drawText(
                button.glyph,
                center.first,
                center.second - (paint.ascent() + paint.descent()) / 2,
                paint,
            )
        }
        // The corner handle is bigger than the others, so it shows it takes both ways
        cornerHandle(frame).first.let { (x, y) ->
            paint.color = -1
            canvas.drawCircle(x, y, CORNER_RADIUS_DP * density, paint)
            paint.color = 0xFF4285F4.toInt()
            canvas.drawCircle(x, y, (CORNER_RADIUS_DP - 3) * density, paint)
            paint.color = -1
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * density
            paint.strokeCap = Paint.Cap.ROUND
            val a = 4 * density
            canvas.drawLine(x - a, y + a, x + a, y - a, paint)
            canvas.drawLine(x + a * 0.1f, y + a, x + a, y + a * 0.1f, paint)
            paint.style = Paint.Style.FILL
        }
        listButton(frame)?.let {
            paint.textSize = 14 * density
            paint.color = 0xFFE0E0E0.toInt()
            canvas.drawRoundRect(it, it.height() / 2, it.height() / 2, paint)
            paint.color = 0xFF202020.toInt()
            canvas.drawText(
                launcher.getString(R.string.widget_stack_edit_widgets),
                it.centerX(),
                it.centerY() - (paint.ascent() + paint.descent()) / 2,
                paint,
            )
        }
    }

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!mIsOpen) return false
        // Leave "Undo" of a removed widget usable
        val snackbar: AbstractFloatingView? = getOpenView(launcher, AbstractFloatingView.TYPE_SNACKBAR)
        return snackbar == null || !launcher.dragLayer.isEventOverView(snackbar, ev)
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (forwarding) {
            launcher.dragController.onControllerTouchEvent(ev)
            return true
        }
        return handleTouch(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean = onControllerTouchEvent(ev)

    private fun handleTouch(ev: MotionEvent): Boolean {
        if (stack.cellLayout() == null) {
            close(false)
            return true
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(ev)
            MotionEvent.ACTION_MOVE ->
                if (handleX != 0 || handleY != 0) {
                    onResize(ev.x - downX, ev.y - downY)
                } else if (hypot(ev.x - downX, ev.y - downY) > touchSlop) {
                    pressed = null
                    if (pressedInside) {
                        startDrag()
                        launcher.dragController.onControllerTouchEvent(ev)
                    }
                }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                val button = pressed
                if (ev.actionMasked == MotionEvent.ACTION_UP && button != null &&
                    buttonAt(ev.x, ev.y) == button
                ) {
                    onButton(button)
                }
                handleX = 0
                handleY = 0
                pressed = null
                pressedInside = false
                invalidate()
            }
        }
        return true
    }

    private fun onDown(ev: MotionEvent) {
        // The drag controller does not see this touch, but needs to know where it began
        launcher.dragController.onControllerInterceptTouchEvent(ev)
        downX = ev.x
        downY = ev.y
        handleX = 0
        handleY = 0
        pressedInside = false
        val frame = frame()
        // The corner handle comes first: the "add" button is close to it, inside the frame
        val corner = cornerHandle(frame)
        val cornerTouched =
            hypot(downX - corner.first.first, downY - corner.first.second) <=
                CORNER_HIT_DP * density
        pressed = if (cornerTouched) null else buttonAt(downX, downY)
        if (pressed != null) return

        val handle =
            if (cornerTouched) {
                corner
            } else {
                handles(frame).firstOrNull {
                    hypot(downX - it.first.first, downY - it.first.second) <= 24 * density
                }
            }
        if (handle != null) {
            handleX = handle.second
            handleY = handle.third
            startCellX = stack.info.cellX
            startCellY = stack.info.cellY
            startSpanX = stack.info.spanX
            startSpanY = stack.info.spanY
            return
        }
        pressedInside = frame.contains(downX, downY)
        if (!pressedInside) close(true)
    }

    private fun onResize(dx: Float, dy: Float) {
        val layout = stack.cellLayout() ?: return
        val one = Rect()
        val next = Rect()
        layout.cellToRect(0, 0, 1, 1, one)
        layout.cellToRect(1, 1, 1, 1, next)
        val spanX =
            (startSpanX + handleX * dx / (next.left - one.left)).roundToInt()
                .coerceIn(1, layout.countX)
        val spanY =
            (startSpanY + handleY * dy / (next.top - one.top)).roundToInt()
                .coerceIn(1, layout.countY)
        // The side opposite the handle stays where it is
        val cellX = if (handleX < 0) startCellX + startSpanX - spanX else startCellX
        val cellY = if (handleY < 0) startCellY + startSpanY - spanY else startCellY

        val info = stack.info
        val changed =
            cellX != info.cellX || cellY != info.cellY || spanX != info.spanX || spanY != info.spanY
        if (changed && WidgetStacks.resize(launcher, stack, cellX, cellY, spanX, spanY)) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            invalidate()
        }
    }

    private fun onButton(button: Button) {
        val view = stack.currentWidgetView()
        when (button) {
            Button.SETTINGS -> {
                val widget = reconfigurableWidget() ?: return
                close(false)
                launcher.appWidgetHolder?.startConfigActivity(
                    launcher,
                    widget.appWidgetId,
                    ActivityCodes.REQUEST_RECONFIGURE_APPWIDGET,
                )
            }
            Button.REMOVE_STACK -> remove(stack.info, "widget stack removed from its frame")
            Button.REMOVE_WIDGET ->
                (view?.tag as? LauncherAppWidgetInfo)?.let {
                    remove(it, "widget removed from a widget stack")
                }
            Button.TAKE_OUT -> {
                close(false)
                if (view != null) WidgetStacks.takeOut(launcher, stack, view)
            }
            Button.LIST -> {
                close(false)
                WidgetStackListDialog.show(launcher, stack)
            }
            Button.ADD -> {
                close(false)
                WorkspaceLongPressOptions.openWidgetPicker(launcher, stack.info.id)
            }
        }
    }

    /** Removes the same way as "Remove" of the home screen, which can be undone. */
    private fun remove(item: com.android.launcher3.model.data.ItemInfo, reason: String) {
        val deleteHandler = launcher.activityComponent.itemDeleteHandler
        close(false)
        deleteHandler.prepareToUndoDelete(item)
        deleteHandler.completeDelete(item, reason)
    }

    /** Gives way to dragging the stack. The frame comes back where it is dropped. */
    private fun startDrag() {
        pressedInside = false
        close(false)
        forwarding = true
        ItemLongClickListener.beginDrag(stack, launcher, stack.info, DragOptions())
    }

    override fun handleClose(animate: Boolean) {
        mIsOpen = false
        viewTreeObserver.removeOnPreDrawListener(followStack)
        launcher.dragLayer.removeView(this)
    }

    override fun isOfType(type: Int): Boolean = type and AbstractFloatingView.TYPE_WIDGET_RESIZE_FRAME != 0

    companion object {
        private const val BUTTON_INSET_DP = 18
        private const val CORNER_RADIUS_DP = 12
        private const val CORNER_HIT_DP = 22

        fun show(launcher: Launcher, stack: WidgetStackView) {
            if (stack.cellLayout() == null) return
            AbstractFloatingView.closeAllOpenViews(launcher)
            WidgetStackEditFrame(launcher, stack).attach()
        }
    }
}
