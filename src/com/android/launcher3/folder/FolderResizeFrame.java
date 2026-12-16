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
package com.android.launcher3.folder;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewGroup;

import com.android.launcher3.AbstractFloatingView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.Launcher;
import com.android.launcher3.dragndrop.DragLayer;
import com.android.launcher3.views.BaseDragLayer;

/**
 * Overlay shown after long-pressing a large folder. Shows handles at the corners; dragging a
 * handle snaps the folder to 1x1 / 2x2 / 3x3 cell sizes, regrouping the apps live.
 */
public class FolderResizeFrame extends AbstractFloatingView {

    private final Launcher mLauncher;
    private final FolderIcon mFolder;
    private final CellLayout mCellLayout;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float mDp;

    private float mOriginX, mOriginY, mCellW, mCellH;
    private int mX, mY, mSize;

    // Active drag state.
    private int mHx, mHy; // handle direction, 0 when no handle is being dragged
    private float mDownX, mDownY;
    private int mStartX, mStartY, mStartSize;
    private final RectF mGhost = new RectF();
    private boolean mShowGhost;
    private float mDownX0, mDownY0;
    private final Runnable mMoveRunnable;
    private FolderResizeFrame(Launcher launcher, FolderIcon folder, CellLayout cl) {
        super(launcher, null);
        mLauncher = launcher;
        mFolder = folder;
        mCellLayout = cl;
        mDp = launcher.getResources().getDisplayMetrics().density;
        
        mMoveRunnable = () -> {
        FolderIcon f = this.mFolder;
        close(false);
        com.android.launcher3.touch.ItemLongClickListener.beginDrag(f, this.mLauncher, f.mInfo,
                new com.android.launcher3.dragndrop.DragOptions());
    };

        setWillNotDraw(false);
    }

    /** Shows the resize frame around the given large folder. */
    public static void show(Launcher launcher, FolderIcon folder) {
        if (!(folder.getParent() instanceof ViewGroup)
                || !(folder.getParent().getParent() instanceof CellLayout)) {
            return;
        }
        AbstractFloatingView.closeAllOpenViews(launcher);
        DragLayer dl = launcher.getDragLayer();
        FolderResizeFrame f = new FolderResizeFrame(launcher, folder,
                (CellLayout) folder.getParent().getParent());
        Rect r = new Rect();
        dl.getViewRectRelativeToSelf(folder, r);
        f.mSize = folder.mInfo.spanX;
        f.mX = folder.mInfo.cellX;
        f.mY = folder.mInfo.cellY;
        f.mCellW = r.width() / (float) f.mSize;
        f.mCellH = r.height() / (float) f.mSize;
        f.mOriginX = r.left - f.mX * f.mCellW;
        f.mOriginY = r.top - f.mY * f.mCellH;
        BaseDragLayer.LayoutParams lp = new BaseDragLayer.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.customPosition = true;
        f.setLayoutParams(lp);
        dl.addView(f);
        f.mIsOpen = true;
    }

    private void frameRect(int x, int y, int size, RectF out) {
        out.set(mOriginX + x * mCellW, mOriginY + y * mCellH,
                mOriginX + (x + size) * mCellW, mOriginY + (y + size) * mCellH);
    }

    @Override
    protected void onDraw(Canvas c) {
        RectF r = new RectF();
        frameRect(mX, mY, mSize, r);
        float rad = Math.min(r.width(), r.height()) * 0.18f;
        if (mShowGhost) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(0x30FF4444);
            c.drawRoundRect(mGhost, rad, rad, mPaint);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(2 * mDp);
            mPaint.setColor(0xCCFF4444);
            c.drawRoundRect(mGhost, rad, rad, mPaint);
        }
        // Snap grid guide: faint cell lines inside the frame.
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(mDp);
        mPaint.setColor(0x55FFFFFF);
        for (int i = 1; i < mSize; i++) {
            c.drawLine(r.left + i * mCellW, r.top + 8 * mDp, r.left + i * mCellW,
                    r.bottom - 8 * mDp, mPaint);
            c.drawLine(r.left + 8 * mDp, r.top + i * mCellH, r.right - 8 * mDp,
                    r.top + i * mCellH, mPaint);
        }
        mPaint.setStrokeWidth(2 * mDp);
        mPaint.setColor(0xFFFFFFFF);
        c.drawRoundRect(r, rad, rad, mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        for (int hx = -1; hx <= 1; hx += 2) {
            for (int hy = -1; hy <= 1; hy += 2) {
                float cx = hx < 0 ? r.left : r.right;
                float cy = hy < 0 ? r.top : r.bottom;
                mPaint.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, 9 * mDp, mPaint);
                mPaint.setColor(0xFF4285F4);
                c.drawCircle(cx, cy, 6 * mDp, mPaint);
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onControllerInterceptTouchEvent(MotionEvent ev) {
        return true;
    }

    @Override
    public boolean onControllerTouchEvent(MotionEvent ev) {
        return onTouchEvent(ev);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                RectF r = new RectF();
                frameRect(mX, mY, mSize, r);
                float slop = 28 * mDp;
                mHx = 0;
                mHy = 0;
                mDownX0 = ev.getX();
                mDownY0 = ev.getY();
                for (int hx = -1; hx <= 1; hx += 2) {
                    for (int hy = -1; hy <= 1; hy += 2) {
                        float cx = hx < 0 ? r.left : r.right;
                        float cy = hy < 0 ? r.top : r.bottom;
                        if (Math.hypot(ev.getX() - cx, ev.getY() - cy) <= slop) {
                            mHx = hx;
                            mHy = hy;
                        }
                    }
                }
                if (mHx == 0) {
                    if (r.contains(ev.getX(), ev.getY())) {
                        postDelayed(mMoveRunnable,
                                android.view.ViewConfiguration.getLongPressTimeout());
                    } else {
                        close(true);
                    }
                    return true;
                }
                mDownX = ev.getX();
                mDownY = ev.getY();
                mStartX = mX;
                mStartY = mY;
                mStartSize = mSize;
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (mHx == 0) {
                    if (Math.hypot(ev.getX() - mDownX0, ev.getY() - mDownY0) > 24 * mDp) {
                        removeCallbacks(mMoveRunnable);
                    }
                    return true;
                }
                float grow = Math.max(mHx * (ev.getX() - mDownX) / mCellW,
                        mHy * (ev.getY() - mDownY) / mCellH);
                int ns = Math.max(1, Math.min(3, Math.round(mStartSize + grow)));
                int nx = mHx < 0 ? mStartX + mStartSize - ns : mStartX;
                int ny = mHy < 0 ? mStartY + mStartSize - ns : mStartY;
                if (ns == mSize && nx == mX && ny == mY) {
                    mShowGhost = false;
                } else if (mFolder.resizeTo(nx, ny, ns)) {
                    mX = nx;
                    mY = ny;
                    mSize = ns;
                    mShowGhost = false;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else {
                    frameRect(nx, ny, ns, mGhost);
                    mShowGhost = true;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(mMoveRunnable);
                mHx = 0;
                mHy = 0;
                mShowGhost = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void handleClose(boolean animate) {
        mLauncher.getDragLayer().removeView(this);
    }

    @Override
    protected boolean isOfType(int type) {
        return (type & TYPE_WIDGET_RESIZE_FRAME) != 0;
    }
}
