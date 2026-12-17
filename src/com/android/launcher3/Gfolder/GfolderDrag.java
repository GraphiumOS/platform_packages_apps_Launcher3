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
package com.android.launcher3.Gfolder;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.android.launcher3.Launcher;
import com.android.launcher3.dragndrop.DraggableView;
import com.android.launcher3.dragndrop.DragOptions;
import com.android.launcher3.graphics.DragPreviewProvider;
import com.android.launcher3.icons.BitmapRenderer;
import com.android.launcher3.icons.FastBitmapDrawable;
import com.android.launcher3.model.data.ItemInfo;

/**
 * Drags an app out of the tile. The app has no view of its own there, so this makes the preview.
 * The regular folder is the drag source, which takes care of removing the app, putting it back
 * after a failed drop and dissolving a folder with one app left.
 */
final class GfolderDrag {

    private GfolderDrag() { }

    /** @param bounds where the app is drawn, in the coordinates of the folder */
    static void start(Launcher launcher, Gfolder folder, ItemInfo item, RectF bounds) {
        Drawable icon = folder.renderer().iconOf(item);
        if (icon == null) return;

        float[] center = {bounds.centerX(), bounds.centerY()};
        launcher.getDragLayer().getDescendantCoordRelativeToSelf(folder.icon(), center);
        // The same size as an icon on the home screen
        int size = launcher.getDeviceProfile().getWorkspaceProfile().getIconSizePx();

        // Stands for the app where the drag machinery wants a view
        View proxy = new View(launcher);
        proxy.setTag(item);

        DraggableView draggable = new DraggableView() {
            @Override
            public int getViewType() {
                return DRAGGABLE_ICON;
            }

            @Override
            public void getWorkspaceVisualDragBounds(Rect out) {
                out.set(0, 0, size, size);
            }
        };

        DragPreviewProvider preview = new DragPreviewProvider(proxy) {
            @Override
            public Drawable createDrawable() {
                Drawable copy = icon.getConstantState() != null
                        ? icon.getConstantState().newDrawable() : icon;
                Bitmap bitmap = BitmapRenderer.createHardwareBitmap(size, size, canvas -> {
                    copy.setBounds(0, 0, size, size);
                    copy.draw(canvas);
                });
                return new FastBitmapDrawable(bitmap);
            }

            @Override
            public float getScaleAndPosition(Drawable drawable, int[] outPos) {
                outPos[0] = Math.round(center[0] - size / 2f);
                outPos[1] = Math.round(center[1] - size / 2f);
                return 1f;
            }
        };

        folder.icon().getFolder().startDragFromIcon(
                proxy, draggable, preview, item, new DragOptions());
    }
}
