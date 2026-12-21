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

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import com.android.launcher3.AbstractFloatingView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.Launcher;
import com.android.launcher3.R;
import com.android.launcher3.dragndrop.DragLayer;
import com.android.launcher3.dragndrop.DragOptions;
import com.android.launcher3.folder.FolderShapeSheet;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.touch.ItemLongClickListener;
import com.android.launcher3.views.BaseDragLayer;

/**
 * The controls of a Gfolder, shown after a long press: a round handle on its bottom right corner
 * (which resizes both ways) to resize it, and an icon at its top right to remove it. No outline is drawn. Dragging the folder moves it and a tap
 * outside hides the controls.
 */
final class GfolderEditFrame extends AbstractFloatingView {

    private static final int REMOVE_RADIUS_DP = 12;
    private static final int REMOVE_INSET_DP = 10;
    private static final int CORNER_RADIUS_DP = 12;
    private static final int CORNER_HIT_DP = 26;

    private final Launcher mLauncher;
    private final Gfolder mFolder;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDensity;
    private final int mTouchSlop;

    // The handle being dragged, 0 when none
    private int mHandleX, mHandleY;
    private float mDownX, mDownY;
    private int mStartCellX, mStartCellY, mStartSpanX, mStartSpanY;
    private boolean mPressedRemove;
    private boolean mPressedShape;
    private final Drawable mShapeIcon;
    private boolean mPressedInside;
    /** Whether the touch now belongs to a drag started from here. */
    private boolean mForwarding;

    private final Rect mDrawnBounds = new Rect();
    private final ViewTreeObserver.OnPreDrawListener mFollowFolder = this::followFolder;

    private GfolderEditFrame(Launcher launcher, Gfolder folder) {
        super(launcher, null);
        mLauncher = launcher;
        mFolder = folder;
        mDensity = launcher.getResources().getDisplayMetrics().density;
        mTouchSlop = ViewConfiguration.get(launcher).getScaledTouchSlop();
        mShapeIcon = launcher.getDrawable(R.drawable.ic_palette).mutate();
        mShapeIcon.setTint(0xFF202020);
        setWillNotDraw(false);
    }

    /** Redraws the controls when the folder under them moves, as when the home screen settles. */
    private boolean followFolder() {
        if (mFolder.cellLayout() != null && !mDrawnBounds.equals(
                mFolder.boundsInDragLayer(mLauncher.getDragLayer()))) {
            invalidate();
        }
        return true;
    }

    static void show(Launcher launcher, Gfolder folder) {
        if (folder.cellLayout() == null) return;
        AbstractFloatingView.closeAllOpenViews(launcher);
        new GfolderEditFrame(launcher, folder).attach();
    }

    private void attach() {
        BaseDragLayer.LayoutParams lp = new BaseDragLayer.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        // The frame covers the whole drag layer, system bars included, so that it shares its
        // coordinates. A custom position would need a real size here.
        lp.ignoreInsets = true;
        setLayoutParams(lp);
        mLauncher.getDragLayer().addView(this);
        getViewTreeObserver().addOnPreDrawListener(mFollowFolder);
        mIsOpen = true;
    }

    private RectF frame() {
        return new RectF(mFolder.boundsInDragLayer(mLauncher.getDragLayer()));
    }

    /** The glass tile within the bounds of the folder. */
    private RectF glassIn(RectF frame) {
        RectF glass = mFolder.layoutFor(frame.width(), frame.height()).glass;
        glass.offset(frame.left, frame.top);
        return glass;
    }

    /** The round handle on the bottom right corner, which resizes both ways. */
    private static float[] cornerHandle(RectF glass) {
        return new float[] {glass.right, glass.bottom, 1, 1};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mFolder.cellLayout() == null) return;
        mDrawnBounds.set(mFolder.boundsInDragLayer(mLauncher.getDragLayer()));
        RectF glass = glassIn(new RectF(mDrawnBounds));
        mPaint.setStyle(Paint.Style.FILL);

        // The round handle on the bottom right corner is the only one: it resizes both ways
        float[] corner = cornerHandle(glass);
        mPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(corner[0], corner[1], CORNER_RADIUS_DP * mDensity, mPaint);
        mPaint.setColor(0xFF4285F4);
        canvas.drawCircle(corner[0], corner[1], (CORNER_RADIUS_DP - 3) * mDensity, mPaint);
        mPaint.setColor(0xFFFFFFFF);
        mPaint.setStrokeWidth(2 * mDensity);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        float a = 4 * mDensity;
        canvas.drawLine(corner[0] - a, corner[1] + a, corner[0] + a, corner[1] - a, mPaint);
        canvas.drawLine(corner[0] + a * 0.1f, corner[1] + a, corner[0] + a,
                corner[1] + a * 0.1f, mPaint);
        mPaint.setStrokeCap(Paint.Cap.BUTT);

        float cx = glass.right - REMOVE_INSET_DP * mDensity;
        float cy = glass.top + REMOVE_INSET_DP * mDensity;
        float cross = 4 * mDensity;
        mPaint.setColor(0xFFE0E0E0);
        canvas.drawCircle(cx, cy, REMOVE_RADIUS_DP * mDensity, mPaint);
        mPaint.setColor(0xFF202020);
        mPaint.setStrokeWidth(2 * mDensity);
        canvas.drawLine(cx - cross, cy - cross, cx + cross, cy + cross, mPaint);
        canvas.drawLine(cx - cross, cy + cross, cx + cross, cy - cross, mPaint);

        // The button for the shape of folders, opposite of the one to remove
        int shapeX = Math.round(glass.left + REMOVE_INSET_DP * mDensity);
        int shapeY = Math.round(cy);
        int icon = Math.round(8 * mDensity);
        mPaint.setColor(0xFFE0E0E0);
        canvas.drawCircle(shapeX, shapeY, REMOVE_RADIUS_DP * mDensity, mPaint);
        mShapeIcon.setBounds(shapeX - icon, shapeY - icon, shapeX + icon, shapeY + icon);
        mShapeIcon.draw(canvas);
    }

    private boolean isOnShape(float x, float y) {
        RectF glass = glassIn(frame());
        return Math.hypot(x - (glass.left + REMOVE_INSET_DP * mDensity),
                y - (glass.top + REMOVE_INSET_DP * mDensity))
                <= (REMOVE_RADIUS_DP + 6) * mDensity;
    }

    private boolean isOnRemove(float x, float y) {
        RectF glass = glassIn(frame());
        return Math.hypot(x - (glass.right - REMOVE_INSET_DP * mDensity),
                y - (glass.top + REMOVE_INSET_DP * mDensity))
                <= (REMOVE_RADIUS_DP + 6) * mDensity;
    }

    @Override
    public boolean onControllerInterceptTouchEvent(MotionEvent ev) {
        if (!mIsOpen) return false;
        // Leave "Undo" of a removed app usable
        AbstractFloatingView snackbar =
                AbstractFloatingView.getOpenView(mLauncher, TYPE_SNACKBAR);
        return snackbar == null || !mLauncher.getDragLayer().isEventOverView(snackbar, ev);
    }

    @Override
    public boolean onControllerTouchEvent(MotionEvent ev) {
        if (mForwarding) {
            mLauncher.getDragController().onControllerTouchEvent(ev);
            return true;
        }
        return handleTouch(ev);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        return onControllerTouchEvent(ev);
    }

    private boolean handleTouch(MotionEvent ev) {
        if (mFolder.cellLayout() == null) {
            close(false);
            return true;
        }
        float x = ev.getX();
        float y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onDown(ev);
                break;
            case MotionEvent.ACTION_MOVE:
                if (mHandleX != 0 || mHandleY != 0) {
                    onResize(x - mDownX, y - mDownY);
                } else if (Math.hypot(x - mDownX, y - mDownY) > mTouchSlop) {
                    mPressedRemove = false;
                    mPressedShape = false;
                    if (mPressedInside) {
                        startDrag();
                        mLauncher.getDragController().onControllerTouchEvent(ev);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
                if (mPressedRemove && isOnRemove(x, y)) {
                    remove();
                } else if (mPressedShape && isOnShape(x, y)) {
                    close(false);
                    new FolderShapeSheet(mLauncher).show();
                }
                // fall through
            case MotionEvent.ACTION_CANCEL:
                mHandleX = mHandleY = 0;
                mPressedRemove = false;
                mPressedShape = false;
                mPressedInside = false;
                invalidate();
                break;
            default:
                break;
        }
        return true;
    }

    private void onDown(MotionEvent ev) {
        // The drag controller does not see this touch, but needs to know where it began
        mLauncher.getDragController().onControllerInterceptTouchEvent(ev);
        mDownX = ev.getX();
        mDownY = ev.getY();
        mHandleX = mHandleY = 0;
        mPressedRemove = isOnRemove(mDownX, mDownY);
        mPressedInside = false;
        mPressedShape = isOnShape(mDownX, mDownY);
        if (mPressedRemove || mPressedShape) return;

        RectF glass = glassIn(frame());
        float[][] all = {cornerHandle(glass)};
        for (float[] handle : all) {
            if (Math.hypot(mDownX - handle[0], mDownY - handle[1]) <= CORNER_HIT_DP * mDensity) {
                mHandleX = (int) handle[2];
                mHandleY = (int) handle[3];
                mStartCellX = mFolder.icon().mInfo.cellX;
                mStartCellY = mFolder.icon().mInfo.cellY;
                mStartSpanX = mFolder.icon().mInfo.spanX;
                mStartSpanY = mFolder.icon().mInfo.spanY;
                return;
            }
        }

        mPressedInside = glass.contains(mDownX, mDownY);
        if (!mPressedInside) close(true);
    }

    private void onResize(float dx, float dy) {
        CellLayout cellLayout = mFolder.cellLayout();
        Rect one = new Rect();
        Rect next = new Rect();
        cellLayout.cellToRect(0, 0, 1, 1, one);
        cellLayout.cellToRect(1, 1, 1, 1, next);
        int spanX = clampSpan(mStartSpanX + mHandleX * dx / (next.left - one.left),
                cellLayout.getCountX());
        int spanY = clampSpan(mStartSpanY + mHandleY * dy / (next.top - one.top),
                cellLayout.getCountY());
        // The side opposite the handle stays where it is
        int cellX = mHandleX < 0 ? mStartCellX + mStartSpanX - spanX : mStartCellX;
        int cellY = mHandleY < 0 ? mStartCellY + mStartSpanY - spanY : mStartCellY;

        ItemInfo info = mFolder.icon().mInfo;
        // A size that does not fit leaves the folder as it is
        if ((cellX != info.cellX || cellY != info.cellY || spanX != info.spanX
                || spanY != info.spanY) && mFolder.resizeTo(cellX, cellY, spanX, spanY)) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
        }
    }

    private static int clampSpan(float span, int max) {
        return Math.max(GfolderLayout.MIN_SPAN, Math.min(max, Math.round(span)));
    }

    /** Gives way to dragging the folder. The frame comes back where it is dropped. */
    private void startDrag() {
        mPressedInside = false;
        close(false);
        mForwarding = true;
        ItemLongClickListener.beginDrag(mFolder.icon(), mLauncher, mFolder.icon().mInfo,
                new DragOptions());
    }

    /** Removes the folder the same way as "Remove" of the home screen, which can be undone. */
    private void remove() {
        ItemInfo info = mFolder.icon().mInfo;
        var deleteHandler = mLauncher.getActivityComponent().getItemDeleteHandler();
        close(false);
        deleteHandler.prepareToUndoDelete(info);
        deleteHandler.completeDelete(info, "removed with the icon of the folder frame");
    }

    @Override
    protected void handleClose(boolean animate) {
        mIsOpen = false;
        getViewTreeObserver().removeOnPreDrawListener(mFollowFolder);
        DragLayer dragLayer = mLauncher.getDragLayer();
        dragLayer.removeView(this);
    }

    @Override
    protected boolean isOfType(int type) {
        return (type & TYPE_WIDGET_RESIZE_FRAME) != 0;
    }
}
