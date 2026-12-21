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

import static com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;

import com.android.app.animation.Interpolators;
import com.android.launcher3.CellLayout;
import com.android.launcher3.DropTarget.DragObject;
import com.android.launcher3.Launcher;
import com.android.launcher3.ShortcutAndWidgetContainer;
import com.android.launcher3.celllayout.CellLayoutLayoutParams;
import com.android.launcher3.dragndrop.DragLayer;
import com.android.launcher3.dragndrop.DragOptions;
import com.android.launcher3.folder.FolderIcon;
import com.android.launcher3.graphics.ThemeManager;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.WorkspaceItemInfo;
import com.android.launcher3.touch.ItemClickHandler;
import com.android.launcher3.touch.ItemLongClickListener;
import com.android.launcher3.views.ActivityContext;

import java.util.ArrayList;
import java.util.List;

/**
 * A home screen folder of 2x2 cells or more, drawn as a tile that its apps are used from directly:
 * tapping an app opens it and long pressing one drags it. A tap on free space does nothing, a long
 * press there drags the folder and shows its frame.
 *
 * <p>{@link FolderIcon} owns one and hands it drawing, touches and drops while
 * {@link #isActive()}. Folders of one cell (hotseat, or no room to grow) stay regular folders.
 */
public final class Gfolder {

    private static final int DROP_DURATION = 300;
    private static final int RESIZE_DURATION = 240;

    /** Where the apps and the glass were when the folder was last resized, while they glide. */
    private GfolderLayout mResizeFrom;
    private float mResizeT;
    private ValueAnimator mResizeAnimator;

    private String mContentScaleKey;
    private float mContentScale = 1f;
    private static final int LOADING_RETRY_DELAY = 500;

    private final FolderIcon mIcon;
    private final GfolderRenderer mRenderer;
    private final Runnable mExpandWhenLoaded = this::expandWhenLoaded;

    private float mTouchX, mTouchY;
    private boolean mHasTouch;
    /** The app not drawn because it is still flying into its place. */
    private ItemInfo mHidden;

    public Gfolder(FolderIcon icon) {
        mIcon = icon;
        mRenderer = new GfolderRenderer(icon);
    }

    public boolean isActive() {
        ItemInfo info = mIcon.mInfo;
        return info != null && info.container == CONTAINER_DESKTOP
                && info.spanX >= GfolderLayout.MIN_SPAN && info.spanY >= GfolderLayout.MIN_SPAN;
    }

    private List<ItemInfo> items() {
        return mIcon.mInfo.getContents();
    }

    private int capacity() {
        return GfolderLayout.capacity(mIcon.mInfo.spanX, mIcon.mInfo.spanY);
    }

    public boolean isFull() {
        return items().size() >= capacity();
    }

    GfolderLayout layoutFor(float width, float height) {
        float iconSize = ActivityContext.lookupContext(mIcon.getContext()).getDeviceProfile()
                .getWorkspaceProfile().getIconSizePx();
        GfolderLayout layout = new GfolderLayout(width, height, mIcon.mInfo.spanX, mIcon.mInfo.spanY,
                Math.min(items().size(), capacity()), iconSize,
                mIcon.getResources().getDisplayMetrics().density);
        layout.shrink(contentScale(layout));
        return layout;
    }

    /** Kept, as finding it is too slow to repeat on every draw. */
    private float contentScale(GfolderLayout layout) {
        Context context = mIcon.getContext();
        String key = ThemeManager.INSTANCE.get(context).getIconState().getFolderShapeKey()
                + layout.glass + layout.slots.size();
        if (!key.equals(mContentScaleKey)) {
            List<RectF> icons = new ArrayList<>();
            for (GfolderLayout.Slot slot : layout.slots) {
                icons.add(slot.icon);
            }
            mContentScale = GfolderShape.contentScale(context, layout.glass, icons);
            mContentScaleKey = key;
        }
        return mContentScale;
    }

    private GfolderLayout layout() {
        return layoutFor(mIcon.getWidth(), mIcon.getHeight());
    }

    /** What is drawn now: the layout, or the way to it while the folder changes its size. */
    private GfolderLayout displayedLayout() {
        GfolderLayout layout = layout();
        return mResizeFrom == null ? layout : GfolderLayout.blend(mResizeFrom, layout, mResizeT);
    }

    public void draw(Canvas canvas) {
        mRenderer.draw(canvas, displayedLayout(), items(), capacity(), mHidden);
    }

    /**
     * Takes the folder from how it looks now to the layout of its new size: the glass and each
     * app glide to their new places. {@code from} is in the coordinates of the folder before the
     * resize, which is moved by (dx, dy) to the corner of the folder after it.
     */
    private void animateResize(GfolderLayout from, float dx, float dy) {
        if (mResizeAnimator != null) mResizeAnimator.cancel();
        from.offset(dx, dy);
        mResizeFrom = from;
        mResizeT = 0f;
        mResizeAnimator = ValueAnimator.ofFloat(0f, 1f);
        mResizeAnimator.setDuration(RESIZE_DURATION);
        mResizeAnimator.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        mResizeAnimator.addUpdateListener(a -> {
            mResizeT = (float) a.getAnimatedValue();
            mIcon.invalidate();
        });
        mResizeAnimator.addListener(new AnimatorListenerAdapter() {
            private boolean mCancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                mCancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                // A newer resize has taken over when this one is cancelled
                if (mCancelled) return;
                mResizeFrom = null;
                mResizeAnimator = null;
                mIcon.invalidate();
            }
        });
        mResizeAnimator.start();
    }

    GfolderRenderer renderer() {
        return mRenderer;
    }

    FolderIcon icon() {
        return mIcon;
    }

    public void onIconsChanged() {
        mRenderer.invalidateIcons();
        mIcon.invalidate();
    }

    public void onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            mTouchX = event.getX();
            mTouchY = event.getY();
            mHasTouch = true;
        }
    }

    public void onAttached() {
        mIcon.removeCallbacks(mExpandWhenLoaded);
        mIcon.post(mExpandWhenLoaded);
    }

    public void onDetached() {
        mIcon.removeCallbacks(mExpandWhenLoaded);
        if (mResizeAnimator != null) mResizeAnimator.cancel();
        mResizeFrom = null;
        mResizeAnimator = null;
        mRenderer.reset();
    }

    /**
     * Handles a tap. Returns false to open the folder as usual: for one cell folders, app pairs,
     * the "+N" spot and clicks that were not touches.
     */
    public boolean onClick(Launcher launcher) {
        boolean hadTouch = mHasTouch;
        mHasTouch = false;
        if (!isActive() || !hadTouch) return false;

        GfolderLayout.Slot slot = layout().appAt(mTouchX, mTouchY);
        // Free space does nothing
        if (slot == null) return true;
        if (items().size() > capacity() && slot.index == capacity() - 1) return false;
        if (items().get(slot.index) instanceof WorkspaceItemInfo app) {
            ItemClickHandler.onClickAppShortcut(mIcon, app, launcher);
            return true;
        }
        return false;
    }

    /** Drags the app under the finger, or the whole folder from its free space. */
    public void onLongClick(Launcher launcher) {
        mHasTouch = false;
        GfolderLayout.Slot slot = layout().appAt(mTouchX, mTouchY);
        boolean isOverflow = slot != null && items().size() > capacity()
                && slot.index == capacity() - 1;
        if (slot != null && !isOverflow) {
            GfolderDrag.start(launcher, this, items().get(slot.index), slot.icon);
        } else {
            dragFolder(launcher);
        }
    }

    /**
     * Picks the folder up. Moving on from there drags it, and letting go shows its frame, as for a
     * widget.
     */
    private void dragFolder(Launcher launcher) {
        int slop = ViewConfiguration.get(launcher).getScaledTouchSlop();
        DragOptions options = new DragOptions();
        options.preDragCondition = new DragOptions.PreDragCondition() {
            @Override
            public boolean shouldStartDrag(double distanceDragged) {
                return distanceDragged > slop;
            }

            @Override
            public void onPreDragStart(DragObject dragObject, DragOptions dragOptions) {
                mIcon.setVisibility(View.INVISIBLE);
            }

            @Override
            public void onPreDragEnd(DragObject dragObject, boolean dragStarted) {
                // After a drag the workspace shows the frame where the folder lands
                if (!dragStarted) mIcon.post(() -> showFrame(launcher));
            }
        };
        ItemLongClickListener.beginDrag(mIcon, launcher, mIcon.mInfo, options);
    }

    /** Shows the handles to resize the folder and the icon to remove it. */
    public void showFrame(Launcher launcher) {
        if (isActive() && mIcon.isAttachedToWindow()) {
            GfolderEditFrame.show(launcher, this);
        }
    }

    CellLayout cellLayout() {
        return mIcon.getParent() instanceof ShortcutAndWidgetContainer container
                && container.getParent() instanceof CellLayout cellLayout
                ? cellLayout : null;
    }

    private void expandWhenLoaded() {
        if (mIcon.mInfo == null || mIcon.mInfo.container != CONTAINER_DESKTOP || isActive()
                || cellLayout() == null) {
            return;
        }
        Launcher launcher = Launcher.getLauncher(mIcon.getContext());
        // Cells are only known to be free once everything is on the screen
        if (launcher.isWorkspaceLocked() || launcher.getDragController().isDragging()) {
            mIcon.postDelayed(mExpandWhenLoaded, LOADING_RETRY_DELAY);
            return;
        }
        expandToMinimum();
    }

    /** Makes this folder 2x2 around its cell if there is room. */
    public boolean expandToMinimum() {
        int x = mIcon.mInfo.cellX;
        int y = mIcon.mInfo.cellY;
        int span = GfolderLayout.MIN_SPAN;
        return resizeTo(x, y, span, span) || resizeTo(x - 1, y, span, span)
                || resizeTo(x, y - 1, span, span) || resizeTo(x - 1, y - 1, span, span);
    }

    /**
     * Moves and resizes the folder if the cells are free and its apps fit. A folder that already
     * holds more apps than fit can still be made larger.
     */
    boolean resizeTo(int cellX, int cellY, int spanX, int spanY) {
        CellLayout cellLayout = cellLayout();
        if (cellLayout == null || mIcon.mInfo.container != CONTAINER_DESKTOP
                || spanX < GfolderLayout.MIN_SPAN || spanY < GfolderLayout.MIN_SPAN) {
            return false;
        }
        int newCapacity = GfolderLayout.capacity(spanX, spanY);
        if (items().size() > newCapacity && newCapacity < capacity()) return false;
        if (cellX < 0 || cellY < 0 || cellX + spanX > cellLayout.getCountX()
                || cellY + spanY > cellLayout.getCountY()) {
            return false;
        }

        // How it looks now, for the glide to the new size
        ItemInfo info = mIcon.mInfo;
        GfolderLayout before = displayedLayout();
        Rect oldCells = new Rect();
        cellLayout.cellToRect(info.cellX, info.cellY, info.spanX, info.spanY, oldCells);
        int oldSpanX = info.spanX;
        int oldSpanY = info.spanY;
        int oldCellX = info.cellX;
        int oldCellY = info.cellY;

        cellLayout.markCellsAsUnoccupiedForView(mIcon);
        boolean fits = cellLayout.isRegionVacant(cellX, cellY, spanX, spanY);
        if (!fits) {
            // The other items give way, the way they do when a widget is resized
            int[] direction = {
                    spanX == oldSpanX ? 0 : cellX != oldCellX ? -1 : 1,
                    spanY == oldSpanY ? 0 : cellY != oldCellY ? -1 : 1};
            fits = cellLayout.createAreaForResize(cellX, cellY, spanX, spanY, mIcon, direction,
                    true);
        }
        if (fits) {
            CellLayoutLayoutParams lp = (CellLayoutLayoutParams) mIcon.getLayoutParams();
            lp.setCellX(cellX);
            lp.setCellY(cellY);
            lp.setTmpCellX(cellX);
            lp.setTmpCellY(cellY);
            lp.cellHSpan = spanX;
            lp.cellVSpan = spanY;
            Launcher.getLauncher(mIcon.getContext()).getModelWriter().modifyItemInDatabase(
                    mIcon.mInfo, mIcon.mInfo.container, mIcon.mInfo.screenId, cellX, cellY,
                    spanX, spanY);
        }
        cellLayout.markCellsAsOccupiedForView(mIcon);
        if (fits) {
            Rect newCells = new Rect();
            cellLayout.cellToRect(cellX, cellY, spanX, spanY, newCells);
            animateResize(before, oldCells.left - newCells.left, oldCells.top - newCells.top);
            mIcon.requestLayout();
            mIcon.invalidate();
        }
        return fits;
    }

    /** The bounds of the folder in the drag layer, from its cells so it need not be laid out. */
    Rect boundsInDragLayer(DragLayer dragLayer) {
        CellLayout cellLayout = cellLayout();
        Rect cells = new Rect();
        cellLayout.cellToRect(mIcon.mInfo.cellX, mIcon.mInfo.cellY, mIcon.mInfo.spanX,
                mIcon.mInfo.spanY, cells);
        // Two opposite corners, from the coordinates of the cell layout to the drag layer
        float[] corners = {cells.left, cells.top, cells.right, cells.bottom};
        dragLayer.getDescendantCoordRelativeToSelf(cellLayout, corners);
        Rect bounds = new Rect(Math.round(corners[0]), Math.round(corners[1]),
                Math.round(corners[2]), Math.round(corners[3]));
        return bounds;
    }

    /**
     * Takes an app dropped on the folder. One dragged from this folder goes where it was dropped,
     * others take the next free spot.
     *
     * @param returned whether this is a failed drag going back to where it was
     */
    public void onDrop(ItemInfo item, DragObject d, boolean returned) {
        mIcon.animate().cancel();
        mIcon.setScaleX(1f);
        mIcon.setScaleY(1f);

        int count = items().size();
        int index = returned ? item.rank : count;
        if (!returned && d.dragSource == mIcon.getFolder() && d.dragView != null) {
            float[] point = dropPoint(d);
            index = layout().insertIndexAt(point[0], point[1], count);
        }
        index = Math.max(0, Math.min(index, count));
        item.cellX = -1;
        item.cellY = -1;

        boolean animate = d != null && d.dragView != null
                && ActivityContext.lookupContext(mIcon.getContext()) instanceof Launcher;
        mHidden = animate ? item : null;
        mIcon.getFolder().addFolderContent(item, index, false);
        if (!animate) return;

        animateDrop(item, d);
        d.folderNameSuggestionLoader.getSuggestedFolderName(mIcon.mInfo.getAppContents(),
                names -> mIcon.postDelayed(
                        () -> mIcon.setLabelSuggestion(names, d.logInstanceId), DROP_DURATION));
    }

    /** Where the middle of the dragged icon is, in the coordinates of the folder. */
    private float[] dropPoint(DragObject d) {
        int[] location = new int[2];
        d.dragView.getLocationOnScreen(location);
        float[] point = {
                location[0] + d.dragView.getWidth() * d.dragView.getScaleX() / 2,
                location[1] + d.dragView.getHeight() * d.dragView.getScaleY() / 2};
        Matrix toLocal = new Matrix();
        mIcon.transformMatrixToLocal(toLocal);
        toLocal.mapPoints(point);
        return point;
    }

    private void animateDrop(ItemInfo item, DragObject d) {
        Launcher launcher = Launcher.getLauncher(mIcon.getContext());
        DragLayer dragLayer = launcher.getDragLayer();
        launcher.getWorkspace().setFinalTransitionTransform();
        Rect bounds = boundsInDragLayer(dragLayer);
        launcher.getWorkspace().resetTransitionTransform();

        GfolderLayout layout = layoutFor(bounds.width(), bounds.height());
        GfolderLayout.Slot slot = layout.slotOf(items().indexOf(item));
        RectF target = slot != null ? slot.icon : layout.glass;
        float iconSize = launcher.getDeviceProfile().getWorkspaceProfile().getIconSizePx();
        float scale = slot != null ? target.width() / iconSize : 0.3f;

        View dragView = d.dragView;
        Rect to = new Rect();
        to.left = Math.round(bounds.left + target.centerX() - dragView.getMeasuredWidth() / 2f);
        to.top = Math.round(bounds.top + target.centerY() - dragView.getMeasuredHeight() / 2f);
        to.right = to.left + dragView.getMeasuredWidth();
        to.bottom = to.top + dragView.getMeasuredHeight();

        dragLayer.animateView(d.dragView, to, slot != null ? 1f : 0f, scale, scale,
                DROP_DURATION, Interpolators.DECELERATE_2, () -> {
                    mHidden = null;
                    mIcon.invalidate();
                }, DragLayer.ANIMATION_END_DISAPPEAR, null);
    }
}
