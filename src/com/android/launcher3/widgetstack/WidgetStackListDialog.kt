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
import android.app.AlertDialog
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.widget.LauncherAppWidgetHostView
import java.util.Collections

/**
 * The widgets of a stack in their order. A row is dragged to reorder, swiped away to remove its
 * widget, and has a button which takes the widget out of the stack.
 */
internal object WidgetStackListDialog {

    fun show(launcher: Launcher, stack: WidgetStackView) {
        val list = RecyclerView(launcher)
        val dialog =
            AlertDialog.Builder(launcher, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.widget_stack_edit_widgets)
                .setMessage(R.string.widget_stack_edit_hint)
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .create()
        val adapter = Adapter(launcher, stack, dialog)
        list.layoutManager = LinearLayoutManager(dialog.context)
        list.adapter = adapter
        adapter.touchHelper.attachToRecyclerView(list)
        dialog.show()
    }

    private class Holder(
        val row: LinearLayout,
        val handle: TextView,
        val label: TextView,
        val takeOut: TextView,
    ) : RecyclerView.ViewHolder(row) {
        val actions = mutableListOf<Int>()
    }

    private class Adapter(
        private val launcher: Launcher,
        private val stack: WidgetStackView,
        private val dialog: AlertDialog,
    ) : RecyclerView.Adapter<Holder>() {

        private val widgets = stack.widgetViews().toMutableList()

        val touchHelper =
            ItemTouchHelper(
                object :
                    ItemTouchHelper.SimpleCallback(
                        ItemTouchHelper.UP or ItemTouchHelper.DOWN,
                        ItemTouchHelper.START or ItemTouchHelper.END,
                    ) {
                    override fun onMove(
                        list: RecyclerView,
                        from: RecyclerView.ViewHolder,
                        to: RecyclerView.ViewHolder,
                    ): Boolean {
                        move(from.bindingAdapterPosition, to.bindingAdapterPosition)
                        return true
                    }

                    override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) =
                        remove(holder.bindingAdapterPosition)

                    // The order is saved once, when the row is let go
                    override fun clearView(list: RecyclerView, holder: RecyclerView.ViewHolder) {
                        super.clearView(list, holder)
                        saveOrder()
                    }
                }
            )

        private fun move(from: Int, to: Int) {
            if (from !in widgets.indices || to !in widgets.indices) return
            Collections.swap(widgets, from, to)
            notifyItemMoved(from, to)
        }

        private fun saveOrder() =
            WidgetStacks.setOrder(launcher, stack, widgets.map { it.tag as LauncherAppWidgetInfo })

        /** Removes the same way as "Remove" of the home screen, which can be undone. */
        private fun remove(position: Int) {
            if (position !in widgets.indices) return
            val item = widgets.removeAt(position).tag as LauncherAppWidgetInfo
            notifyItemRemoved(position)
            val deleteHandler = launcher.activityComponent.itemDeleteHandler
            deleteHandler.prepareToUndoDelete(item)
            deleteHandler.completeDelete(item, "widget removed from a widget stack")
            if (widgets.isEmpty()) dialog.dismiss()
        }

        private fun takeOut(position: Int) {
            val view = widgets.getOrNull(position) ?: return
            // Free cells are needed, and a message says if there are none
            WidgetStacks.takeOut(launcher, stack, view)
            if (view in stack.widgetViews()) return
            widgets.removeAt(position)
            notifyItemRemoved(position)
            if (widgets.isEmpty()) dialog.dismiss()
        }

        override fun getItemCount() = widgets.size

        @SuppressLint("ClickableViewAccessibility")
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val context = parent.context
            val density = context.resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            fun glyph(value: String) =
                TextView(context).apply {
                    text = value
                    textSize = 20f
                    gravity = Gravity.CENTER
                }

            val row =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), 0, dp(12), 0)
                    layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                }
            val handle = glyph("≡")
            val label =
                TextView(context).apply {
                    textSize = 16f
                    maxLines = 2
                    setPadding(dp(8), 0, dp(8), 0)
                }
            val takeOutButton =
                glyph("↗").apply {
                    contentDescription = launcher.getString(R.string.widget_stack_take_out)
                }
            row.addView(handle, LinearLayout.LayoutParams(dp(44), dp(56)))
            row.addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            row.addView(takeOutButton, LinearLayout.LayoutParams(dp(44), dp(56)))

            val holder = Holder(row, handle, label, takeOutButton)
            // The handle drags at once, the rest of the row after a long press
            handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) touchHelper.startDrag(holder)
                false
            }
            takeOutButton.setOnClickListener { takeOut(holder.bindingAdapterPosition) }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val view = widgets[position]
            holder.label.text = label(view)
            // A swiped row which is used again starts in place
            holder.row.translationX = 0f
            holder.row.alpha = 1f

            // Dragging and swiping are not possible with a screen reader
            holder.actions.forEach { ViewCompat.removeAccessibilityAction(holder.row, it) }
            holder.actions.clear()
            fun action(label: Int, run: (Int) -> Unit) {
                holder.actions.add(
                    ViewCompat.addAccessibilityAction(holder.row, launcher.getString(label)) { _, _
                        ->
                        run(holder.bindingAdapterPosition)
                        true
                    }
                )
            }
            holder.row.isFocusable = true
            action(R.string.widget_stack_move_up) {
                move(it, it - 1)
                saveOrder()
            }
            action(R.string.widget_stack_move_down) {
                move(it, it + 1)
                saveOrder()
            }
            action(R.string.widget_stack_remove_widget) { remove(it) }
        }

        private fun label(view: View): String {
            val item = view.tag as LauncherAppWidgetInfo
            return (view as? LauncherAppWidgetHostView)
                ?.appWidgetInfo
                ?.loadLabel(launcher.packageManager)
                ?.takeIf { it.isNotEmpty() } ?: item.providerName.shortClassName
        }
    }
}
