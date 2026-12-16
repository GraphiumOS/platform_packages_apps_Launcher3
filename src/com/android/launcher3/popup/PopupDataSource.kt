/*
 * Copyright (C) 2025 The Android Open Source Project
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

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.util.Log
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.DrawableRes
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Flags.enableHomeScreenFilesRenaming
import com.android.launcher3.LauncherConstants
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_APPWIDGET
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_APP_GROUP
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_CUSTOM_APPWIDGET
import com.android.launcher3.LauncherSettings.Favorites.ITEM_TYPE_FOLDER
import android.widget.Toast
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP
import com.android.launcher3.R
import com.android.launcher3.ShortcutAndWidgetContainer
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.homescreenfiles.HomeScreenFilesProvider
import com.android.launcher3.homescreenfiles.HomeScreenFilesRenameDialogFactory
import com.android.launcher3.homescreenfiles.HomeScreenFilesUtils
import com.android.launcher3.homescreenfiles.homeScreenFile
import com.android.launcher3.homescreenfiles.isFileSystemFolderItem
import com.android.launcher3.homescreenfiles.isFileSystemItem
import com.android.launcher3.logging.StatsLogManager.LauncherEvent
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.PendingRequestArgs
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import javax.inject.Inject

object PopupDataSource : PopupDataMapper {

    val removeDataSource =
        PopupData(
            iconResId = R.drawable.ic_remove_no_shadow,
            labelResId = R.string.remove_system_shortcut_label,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            type = "remove",
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            AbstractFloatingView.closeAllOpenViews(activityContext)
            activityContext.activityComponent.itemDeleteHandler.apply {
                prepareToUndoDelete(itemInfo)
                completeDelete(itemInfo, "Item removed using popupMenu")
            }
        }

    /** Resizes a home-screen folder to size x size cells (snap 1 / 4 / 9 apps), if space allows. */
    private fun folderSizeData(size: Int, labelRes: Int) =
        PopupData(
            iconResId = R.drawable.ic_apps,
            labelResId = labelRes,
            category = PopupCategory.SYSTEM_SHORTCUT,
            type = "folder_size_$size",
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            AbstractFloatingView.closeAllOpenViews(activityContext)
            val cl = activityContext.getCellLayout(itemInfo.container, itemInfo.screenId)
            val lp = view.layoutParams as? CellLayoutLayoutParams
            if (cl != null && lp != null) {
                cl.markCellsAsUnoccupiedForView(view)
                val fits =
                    itemInfo.cellX + size <= cl.countX &&
                        itemInfo.cellY + size <= cl.countY &&
                        cl.isRegionVacant(itemInfo.cellX, itemInfo.cellY, size, size)
                if (fits) {
                    itemInfo.spanX = size
                    itemInfo.spanY = size
                    lp.cellHSpan = size
                    lp.cellVSpan = size
                    Launcher.getLauncher(view.context)
                        .modelWriter
                        .modifyItemInDatabase(
                            itemInfo, itemInfo.container, itemInfo.screenId,
                            itemInfo.cellX, itemInfo.cellY, size, size,
                        )
                    (view.parent as? ShortcutAndWidgetContainer)?.measureChild(view)
                } else {
                    Toast.makeText(view.context, R.string.folder_size_no_space, Toast.LENGTH_SHORT).show()
                }
                cl.markCellsAsOccupiedForView(view)
                view.requestLayout()
                view.invalidate()
            }
        }

    private val editFolderData =
        PopupData(
            iconResId = R.drawable.ic_setting,
            labelResId = R.string.folder_edit,
            category = PopupCategory.SYSTEM_SHORTCUT,
            type = "folder_edit",
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            AbstractFloatingView.closeAllOpenViews(activityContext)
            (view as? com.android.launcher3.folder.FolderIcon)?.let {
                it.folder.animateOpen()
                it.folder.startEditingFolderName()
            }
        }

    override fun getPopupDataByItemInfo(itemInfo: ItemInfo): List<PopupData>? {
        return when (itemInfo.itemType) {
            ITEM_TYPE_FOLDER ->
                if (itemInfo.container == CONTAINER_DESKTOP)
                    run {
                        // A size is offered only if it can hold every app (1x1 -> 1, 2x2 -> 4,
                        // 3x3 -> 9) and it differs from the current size.
                        val count = (itemInfo as? com.android.launcher3.model.data.FolderInfo)
                            ?.getContents()?.size ?: 0
                        listOf(
                            folderSizeData(1, R.string.folder_size_small),
                            folderSizeData(2, R.string.folder_size_medium),
                            folderSizeData(3, R.string.folder_size_large),
                        ).filterIndexed { i, _ ->
                            val size = i + 1
                            size != itemInfo.spanX && size * size * 4 >= count
                        } + editFolderData + removeDataSource
                    }
                else listOf(editFolderData, removeDataSource)
            ITEM_TYPE_APP_GROUP,
            ITEM_TYPE_APPWIDGET,
            ITEM_TYPE_CUSTOM_APPWIDGET -> listOf(removeDataSource)
            else -> null
        }
    }
}

class AppWidgetSystemShortcuts @Inject constructor(private val activity: ActivityContext) :
    PopupDataMapper {

    // Popup data for widget settings shortcut.
    private val widgetSettingsPopupData =
        PopupData(
            iconResId = R.drawable.ic_setting,
            labelResId = R.string.widget_settings,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            type = "widget_configure",
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            if (view is LauncherAppWidgetHostView) {
                activityContext.setWaitingForResult(
                    PendingRequestArgs.forWidgetInfo(
                        view.appWidgetId,
                        // Widget add handler is null since we're reconfiguring an existing widget.
                        /* widgetHandler= */ null,
                        itemInfo,
                    )
                )

                activityContext.appWidgetHolder?.also {
                    it.startConfigActivity(
                        ActivityContext.lookupContext(view.context),
                        view.appWidgetId,
                        LauncherConstants.ActivityCodes.REQUEST_RECONFIGURE_APPWIDGET,
                    )
                } ?: Log.e(TAG, "appWidgetHolder is null, cannot start config activity.")
            }
        }

    override fun getPopupDataByItemInfo(itemInfo: ItemInfo): List<PopupData>? {
        if (itemInfo.itemType != ITEM_TYPE_APPWIDGET) return null
        val widgetInfo =
            (activity.content.getViewByItemId(itemInfo.id) as? AppWidgetHostView)?.appWidgetInfo
                as? LauncherAppWidgetProviderInfo ?: return null
        return if (widgetInfo.isReconfigurable) listOf(widgetSettingsPopupData) else null
    }

    companion object {
        private const val TAG = "AppWidgetSystemShortcuts"
    }
}

class FileSystemShortcuts
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val renameDialogFactory: HomeScreenFilesRenameDialogFactory,
) : PopupDataMapper {

    private val openHomeScreenFile =
        PopupData(
            iconResId = R.drawable.ic_home_screen_files_context_menu_open_in_app,
            labelResId = R.string.home_screen_files_context_menu_open_in_app_label,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            eventId = LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_OPEN_VIA_CONTEXT_MENU,
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            activityContext.startActivitySafely(view, itemInfo.intent, itemInfo)
        }

    private val pasteFileSystemItem =
        PopupData(
            iconResId = R.drawable.ic_home_screen_files_context_menu_paste,
            labelResId = R.string.home_screen_files_context_menu_paste_label,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            eventId = LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_PASTE_VIA_CONTEXT_MENU,
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, _: View ->
            HomeScreenFilesUtils.pasteFromClipboard(activityContext, itemInfo)
        }

    private val renameFileSystemItem =
        PopupData(
            iconResId = R.drawable.ic_home_screen_files_context_menu_rename,
            labelResId = R.string.home_screen_files_context_menu_rename_label,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            eventId = LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_RENAME_VIA_CONTEXT_MENU,
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, view: View ->
            val file = itemInfo.homeScreenFile ?: return@PopupData
            renameDialogFactory
                .create(
                    activityContext,
                    file,
                    onDismiss = {
                        if (view.isAttachedToWindow && view.tag == itemInfo) {
                            view.requestFocus()
                            view.performAccessibilityAction(
                                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
                                null,
                            )
                        }
                    },
                )
                .show()
        }

    private fun createCopyFileSystemItemPopupData(@DrawableRes iconResId: Int): PopupData {
        return PopupData(
            iconResId = iconResId,
            labelResId = R.string.home_screen_files_context_menu_copy_label,
            category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
            eventId = LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_COPY_VIA_CONTEXT_MENU,
        ) { activityContext: ActivityContext, itemInfo: ItemInfo, _: View ->
            val file = itemInfo.homeScreenFile ?: return@PopupData
            HomeScreenFilesUtils.copyToClipboard(activityContext.asContext(), file)
        }
    }

    override fun getPopupDataByItemInfo(itemInfo: ItemInfo): List<PopupData>? =
        if (itemInfo.isFileSystemItem() && !itemInfo.isDisabled) {
            buildList {
                add(openHomeScreenFile)

                if (HomeScreenFilesProvider.INSTANCE[context].canCopyToHomeScreen()) {
                    if (itemInfo.isFileSystemFolderItem()) {
                        add(
                            createCopyFileSystemItemPopupData(
                                R.drawable.ic_home_screen_files_context_menu_copy_folder
                            )
                        )
                    } else {
                        add(
                            createCopyFileSystemItemPopupData(
                                R.drawable.ic_home_screen_files_context_menu_copy_file
                            )
                        )
                    }
                    if (HomeScreenFilesUtils.canPasteFromClipboard(context, itemInfo)) {
                        add(pasteFileSystemItem)
                    }
                }

                if (enableHomeScreenFilesRenaming()) {
                    add(renameFileSystemItem)
                }

                add(
                    PopupData(
                        iconResId = R.drawable.ic_home_screen_files_context_menu_move_to_trash,
                        labelResId =
                            if (HomeScreenFilesUtils.isTrashingEnabled())
                                R.string.home_screen_files_context_menu_move_to_trash_label
                            else R.string.home_screen_files_context_menu_delete_permanently_label,
                        category = PopupCategory.SYSTEM_SHORTCUT_FIXED,
                        eventId = LauncherEvent.LAUNCHER_HOME_SCREEN_FILES_DELETE_VIA_CONTEXT_MENU,
                        popupAction = PopupDataSource.removeDataSource.popupAction,
                    )
                )
            }
        } else {
            null
        }
}
