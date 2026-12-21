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

import android.graphics.Rect
import android.view.View
import android.widget.Toast
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.ShortcutAndWidgetContainer
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.dragndrop.ResizeParams
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.WidgetStackInfo
import com.android.launcher3.util.LauncherBindableItemsContainer
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.PendingAppWidgetHostView
import com.android.launcher3.widget.util.WidgetSizeHandler.Companion.updateSizeRanges

/** What the home screen does with widget stacks. */
object WidgetStacks {

    /** Puts an empty stack on the current page. */
    @JvmStatic
    fun create(launcher: Launcher) {
        if (launcher.isWorkspaceLocked) return
        val workspace = launcher.workspace
        val screenId = workspace.getScreenIdForPageIndex(workspace.currentPage)
        val layout = workspace.getScreenWithId(screenId) ?: return
        val width = minOf(4, layout.countX)
        val cell = IntArray(2)
        val span =
            listOf(width to 2, 2 to 2, width to 1, 2 to 1).firstOrNull {
                layout.findCellForSpan(cell, it.first, it.second)
            }
        if (span == null) {
            Toast.makeText(launcher, R.string.widget_stack_no_room, Toast.LENGTH_SHORT).show()
            return
        }
        AbstractFloatingView.closeAllOpenViews(launcher)
        val info = WidgetStackInfo()
        info.spanX = span.first
        info.spanY = span.second
        launcher.modelWriter.addItemToDatabase(
            info,
            Favorites.CONTAINER_DESKTOP,
            screenId,
            cell[0],
            cell[1],
        )
        val view = launcher.itemInflater.inflateItem(info) as? WidgetStackView ?: return
        workspace.addInScreen(view, info)
        view.post { view.showFrame(launcher) }
    }

    /** The stack under the point of the cell layout, or null. */
    @JvmStatic
    fun stackAt(layout: CellLayout, x: Float, y: Float): WidgetStackView? {
        val cell = IntArray(2)
        layout.pointToCellExact(x.toInt(), y.toInt(), cell)
        return layout.shortcutsAndWidgets.getChildAt(cell[0], cell[1]) as? WidgetStackView
    }

    private fun isWidget(itemType: Int) =
        itemType == Favorites.ITEM_TYPE_APPWIDGET ||
            itemType == Favorites.ITEM_TYPE_CUSTOM_APPWIDGET

    /**
     * Where a stack or widget would be, as cell x, cell y, width and height, once large enough for
     * a widget of the smallest size given: where it is if large enough already, else grown into
     * free cells around it. Null when there is no room.
     */
    private fun regionFor(layout: CellLayout, view: View, params: ResizeParams): IntArray? {
        val item = view.tag as ItemInfo
        val lp = view.layoutParams as CellLayoutLayoutParams
        val width = maxOf(item.spanX, params.minSpanX)
        val height = maxOf(item.spanY, params.minSpanY)
        if (width == item.spanX && height == item.spanY) {
            return intArrayOf(lp.cellX, lp.cellY, width, height)
        }
        if (width > layout.countX || height > layout.countY) return null

        // The grown area has to cover the present one, so that it does not jump elsewhere
        val columns =
            (lp.cellX downTo lp.cellX + item.spanX - width).filter {
                it >= 0 && it + width <= layout.countX
            }
        val rows =
            (lp.cellY downTo lp.cellY + item.spanY - height).filter {
                it >= 0 && it + height <= layout.countY
            }
        layout.markCellsAsUnoccupiedForView(view)
        var found: IntArray? = null
        for (y in rows) {
            val x = columns.firstOrNull { layout.isRegionVacant(it, y, width, height) } ?: continue
            found = intArrayOf(x, y, width, height)
            break
        }
        layout.markCellsAsOccupiedForView(view)
        return found
    }

    /** Makes the stack large enough for a widget of the smallest size given. */
    @JvmStatic
    fun grow(launcher: Launcher, stack: WidgetStackView, params: ResizeParams): Boolean {
        val layout = stack.cellLayout() ?: return false
        val (x, y, width, height) = regionFor(layout, stack, params) ?: return false
        if (width == stack.info.spanX && height == stack.info.spanY) return true
        return resize(launcher, stack, x, y, width, height)
    }

    /** Stacks and set up widgets of the page, other than the one being dragged. */
    private fun targets(layout: CellLayout, dragged: View?, itemType: Int, params: ResizeParams) =
        if (!isWidget(itemType)) emptyList()
        else
            (0 until layout.shortcutsAndWidgets.childCount)
                .map { layout.shortcutsAndWidgets.getChildAt(it) }
                .filter {
                    val item = it.tag
                    it !== dragged &&
                        (it is WidgetStackView ||
                            (it is LauncherAppWidgetHostView && it !is PendingAppWidgetHostView)) &&
                        item is ItemInfo &&
                        regionFor(layout, it, params) != null
                }

    private fun cellsOf(layout: CellLayout, view: View): Rect {
        val item = view.tag as ItemInfo
        val lp = view.layoutParams as CellLayoutLayoutParams
        val rect = Rect()
        layout.cellToRect(lp.cellX, lp.cellY, item.spanX, item.spanY, rect)
        return rect
    }

    /** The widget whose middle is under the point, for a new stack of it and the dragged one. */
    @JvmStatic
    fun widgetToStackWith(
        layout: CellLayout,
        x: Float,
        y: Float,
        dragged: View?,
        itemType: Int,
        params: ResizeParams,
    ): View? =
        targets(layout, dragged, itemType, params).firstOrNull {
            if (it is WidgetStackView) return@firstOrNull false
            val rect = cellsOf(layout, it)
            // Nearer the edges the widget is moved aside as before
            rect.inset(rect.width() / 5, rect.height() / 5)
            rect.contains(x.toInt(), y.toInt())
        }

    /** Whether the point is on, or within a cell of, something the widget could stack with. */
    @JvmStatic
    fun isNearStackTarget(
        layout: CellLayout,
        x: Float,
        y: Float,
        dragged: View?,
        itemType: Int,
        params: ResizeParams,
    ): Boolean {
        val cell = Rect()
        layout.cellToRect(0, 0, 1, 1, cell)
        return targets(layout, dragged, itemType, params).any {
            val rect = cellsOf(layout, it)
            rect.inset(-cell.width() / 2, -cell.height() / 2)
            rect.contains(x.toInt(), y.toInt())
        }
    }

    /**
     * Replaces a widget of the home screen with a stack which holds it, large enough for a second
     * widget of the smallest size given.
     */
    @JvmStatic
    fun createAround(launcher: Launcher, widget: View, params: ResizeParams): WidgetStackView {
        val item = widget.tag as LauncherAppWidgetInfo
        val layout = widget.parent.parent as CellLayout
        // Only widgets with room are offered as a place to drop
        val (cellX, cellY, width, height) =
            regionFor(layout, widget, params)
                ?: intArrayOf(item.cellX, item.cellY, item.spanX, item.spanY)
        val info = WidgetStackInfo()
        info.spanX = width
        info.spanY = height
        launcher.modelWriter.addItemToDatabase(
            info,
            Favorites.CONTAINER_DESKTOP,
            item.screenId,
            cellX,
            cellY,
        )
        val stack = launcher.itemInflater.inflateItem(info) as WidgetStackView
        layout.removeView(widget)
        launcher.workspace.addInScreen(stack, info)
        moveInto(launcher, stack, widget, item)
        return stack
    }

    /** Saves a new order of the widgets of the stack. */
    fun setOrder(
        launcher: Launcher,
        stack: WidgetStackView,
        widgets: List<LauncherAppWidgetInfo>,
    ) {
        val changed = widgets.withIndex().filter { (rank, widget) -> widget.rank != rank }
        if (changed.isEmpty()) return
        changed.forEach { (rank, widget) ->
            widget.rank = rank
            launcher.modelWriter.updateItemInDatabase(widget)
        }
        stack.info.sortByRank()
        stack.applyOrder()
    }

    /** Whether the dragged item is a widget which the stack holds or can grow to hold. */
    @JvmStatic
    fun canAccept(stack: WidgetStackView, itemType: Int, params: ResizeParams): Boolean {
        val layout = stack.cellLayout() ?: return false
        return isWidget(itemType) && regionFor(layout, stack, params) != null
    }

    /** Moves a widget of the home screen into the stack. */
    @JvmStatic
    fun moveInto(
        launcher: Launcher,
        stack: WidgetStackView,
        view: View,
        item: LauncherAppWidgetInfo,
    ) {
        (view.parent as? ShortcutAndWidgetContainer)?.removeView(view)
        grow(launcher, stack, ResizeParams.forView(view))
        val info = stack.info
        item.rank = info.getContents().size
        item.spanX = info.spanX
        item.spanY = info.spanY
        launcher.modelWriter.modifyItemInDatabase(
            item,
            info.id,
            info.screenId,
            0,
            0,
            info.spanX,
            info.spanY,
        )
        launcher.modelWriter.updateItemInDatabase(item)
        stack.addWidget(view, item)
    }

    /** Puts a widget of the stack on free cells of the same page. */
    fun takeOut(launcher: Launcher, stack: WidgetStackView, view: View) {
        val layout = stack.cellLayout() ?: return
        val item = view.tag as LauncherAppWidgetInfo
        val info = stack.info
        val min = ResizeParams.forView(view)
        val cell = IntArray(2)
        val span =
            listOf(info.spanX to info.spanY, min.minSpanX to min.minSpanY).firstOrNull {
                layout.findCellForSpan(cell, it.first, it.second)
            }
        if (span == null) {
            Toast.makeText(launcher, R.string.widget_stack_no_room, Toast.LENGTH_SHORT).show()
            return
        }
        stack.removeWidgetView(item)
        info.remove(item)
        item.rank = 0
        launcher.modelWriter.modifyItemInDatabase(
            item,
            Favorites.CONTAINER_DESKTOP,
            info.screenId,
            cell[0],
            cell[1],
            span.first,
            span.second,
        )
        launcher.modelWriter.updateItemInDatabase(item)
        launcher.workspace.addInScreen(view, item)
        if (view is LauncherAppWidgetHostView) {
            view.updateSizeRanges(span.first, span.second)
        }
    }

    /** The view of a widget which is on the home screen itself or in a stack. */
    @JvmStatic
    fun findWidget(container: LauncherBindableItemsContainer, appWidgetId: Int): View? {
        var found: View? = null
        fun matches(view: View) = (view.tag as? LauncherAppWidgetInfo)?.appWidgetId == appWidgetId
        container.mapOverItems { _, view ->
            found =
                if (view is WidgetStackView) view.widgetViews().firstOrNull { matches(it) }
                else view.takeIf { matches(it) }
            found != null
        }
        return found
    }

    fun WidgetStackView.cellLayout(): CellLayout? {
        val container = parent as? ShortcutAndWidgetContainer ?: return null
        return container.parent as? CellLayout
    }

    /**
     * Moves and resizes the stack if the cells are free and every widget can be that size.
     */
    fun resize(
        launcher: Launcher,
        stack: WidgetStackView,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
    ): Boolean {
        val layout = stack.cellLayout() ?: return false
        val info = stack.info
        val minimums = stack.widgetViews().map { ResizeParams.forView(it) }
        val minSpanX = maxOf(1, minimums.maxOfOrNull { minOf(it.minSpanX, info.spanX) } ?: 2)
        val minSpanY = maxOf(1, minimums.maxOfOrNull { minOf(it.minSpanY, info.spanY) } ?: 1)
        if (spanX < minSpanX || spanY < minSpanY) return false
        if (cellX < 0 || cellY < 0 || cellX + spanX > layout.countX || cellY + spanY > layout.countY) {
            return false
        }

        layout.markCellsAsUnoccupiedForView(stack)
        var fits = layout.isRegionVacant(cellX, cellY, spanX, spanY)
        if (!fits) {
            // The other items give way, the way they do when a widget is resized
            val direction =
                intArrayOf(
                    if (spanX == info.spanX) 0 else if (cellX != info.cellX) -1 else 1,
                    if (spanY == info.spanY) 0 else if (cellY != info.cellY) -1 else 1,
                )
            fits = layout.createAreaForResize(cellX, cellY, spanX, spanY, stack, direction, true)
        }
        if (fits) {
            val lp = stack.layoutParams as CellLayoutLayoutParams
            lp.cellX = cellX
            lp.cellY = cellY
            lp.tmpCellX = cellX
            lp.tmpCellY = cellY
            lp.cellHSpan = spanX
            lp.cellVSpan = spanY
            launcher.modelWriter.modifyItemInDatabase(
                info,
                info.container,
                info.screenId,
                cellX,
                cellY,
                spanX,
                spanY,
            )
            // The widgets are saved with the size of the stack
            info.getWidgets().forEach {
                launcher.modelWriter.modifyItemInDatabase(
                    it,
                    info.id,
                    info.screenId,
                    0,
                    0,
                    spanX,
                    spanY,
                )
            }
        }
        layout.markCellsAsOccupiedForView(stack)
        if (fits) {
            stack.requestLayout()
            stack.updateWidgetSizes()
        }
        return fits
    }
}
