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
package com.android.launcher3.model.data

import com.android.launcher3.LauncherSettings.Favorites
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A home screen container of several widgets, one shown at a time. The widgets are rows of their
 * own, with the id of the stack as their container and their position in it as their rank.
 */
class WidgetStackInfo : CollectionInfo() {

    // Changed on the main thread and by model tasks
    private val contents = CopyOnWriteArrayList<ItemInfo>()

    init {
        itemType = Favorites.ITEM_TYPE_WIDGET_STACK
    }

    override fun add(item: ItemInfo) {
        require(item is LauncherAppWidgetInfo) { "Only widgets can be in a widget stack: $item" }
        if (contents.none { it.id == item.id }) contents.add(item)
    }

    fun remove(item: ItemInfo) {
        contents.removeAll { it.id == item.id }
    }

    override fun getContents(): List<ItemInfo> = contents

    override fun getAppContents(): List<WorkspaceItemInfo> = emptyList()

    fun getWidgets(): List<LauncherAppWidgetInfo> = contents.filterIsInstance<LauncherAppWidgetInfo>()

    /** Orders the widgets as saved, closing gaps in the ranks. */
    fun sortByRank() {
        val sorted = contents.sortedBy { it.rank }
        sorted.forEachIndexed { rank, item -> item.rank = rank }
        contents.clear()
        contents.addAll(sorted)
    }
}
