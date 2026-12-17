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

import android.content.Context;
import static com.android.launcher3.icons.BitmapInfo.FLAG_THEMED;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.android.launcher3.R;
import com.android.launcher3.model.data.AppPairInfo;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.ItemInfoWithIcon;
import com.android.launcher3.views.ActivityContext;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Draws the glass tile of a Gfolder and the icons in it. */
final class GfolderRenderer {

    private static final class CachedIcon {
        Object bitmap;
        Drawable drawable;
    }

    private final View mHost;
    private final ActivityContext mActivity;
    private final float mDensity;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<ItemInfo, CachedIcon> mIcons = new IdentityHashMap<>();
    private Drawable mGlass;
    private final Paint mGlassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    GfolderRenderer(View host) {
        mHost = host;
        mActivity = ActivityContext.lookupContext(host.getContext());
        mDensity = host.getResources().getDisplayMetrics().density;
    }

    void reset() {
        mGlass = null;
        mIcons.clear();
    }

    void draw(Canvas canvas, GfolderLayout layout, List<ItemInfo> items, int capacity,
            ItemInfo hidden) {
        RectF glass = layout.glass;
        drawGlass(canvas, glass);

        for (int i = 0; i < layout.slots.size(); i++) {
            GfolderLayout.Slot slot = layout.slots.get(i);
            // One backing behind each split place
            if (slot.isSplit && (i == 0 || layout.slots.get(i - 1).place != slot.place)) {
                RectF first = slot.hit;
                float side = first.width() * 2;
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setColor(mHost.getContext().getColor(R.color.graphium_glass_pill_fill));
                canvas.drawRoundRect(first.left, first.top, first.left + side, first.top + side,
                        side * 0.25f, side * 0.25f, mPaint);
            }
            if (slot.index < 0) continue;
            ItemInfo item = items.get(slot.index);
            if (items.size() > capacity && slot.index == capacity - 1) {
                drawOverflow(canvas, slot.icon, items.size() - capacity + 1);
            } else if (item != hidden) {
                drawItem(canvas, item, slot.icon);
            }
        }
    }

    private void drawGlass(Canvas canvas, RectF glass) {
        Path outline = GfolderShape.outline(mHost.getContext(), glass);
        if (outline != null) {
            drawShapedGlass(canvas, glass, outline);
            return;
        }
        // Loaded again after a theme change, as that recreates the icon view
        if (mGlass == null) {
            mGlass = mHost.getContext().getDrawable(R.drawable.bg_graphium_glass);
        }
        mGlass.setBounds(Math.round(glass.left), Math.round(glass.top), Math.round(glass.right),
                Math.round(glass.bottom));
        mGlass.draw(canvas);
    }

    /** The same glass as bg_graphium_glass, in the shape the user picked for folders. */
    private void drawShapedGlass(Canvas canvas, RectF glass, Path outline) {
        Context context = mHost.getContext();
        mGlassPaint.setStyle(Paint.Style.FILL);
        mGlassPaint.setColor(0xFF000000);
        mGlassPaint.setShader(new LinearGradient(glass.right, glass.bottom, glass.left, glass.top,
                context.getColor(R.color.graphium_glass_fill_start),
                context.getColor(R.color.graphium_glass_fill_end), Shader.TileMode.CLAMP));
        canvas.drawPath(outline, mGlassPaint);
        mGlassPaint.setShader(null);
        mGlassPaint.setStyle(Paint.Style.STROKE);
        mGlassPaint.setStrokeWidth(1.25f * mDensity);
        mGlassPaint.setColor(context.getColor(R.color.graphium_glass_stroke));
        canvas.drawPath(outline, mGlassPaint);
    }

    private void drawItem(Canvas canvas, ItemInfo item, RectF bounds) {
        if (item instanceof AppPairInfo pair && pair.getContents().size() == 2) {
            float half = bounds.width() / 2;
            float top = bounds.top + half / 2;
            drawIcon(canvas, pair.getContents().get(0), bounds.left, top, half);
            drawIcon(canvas, pair.getContents().get(1), bounds.left + half, top, half);
        } else {
            drawIcon(canvas, item, bounds.left, bounds.top, bounds.width());
        }
        if (mActivity.getDotInfoForItem(item) != null) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(0xFFFFFFFF);
            float dot = bounds.width() * 0.11f;
            canvas.drawCircle(bounds.right - dot, bounds.top + dot, dot, mPaint);
        }
    }

    private void drawIcon(Canvas canvas, ItemInfo item, float left, float top, float size) {
        Drawable drawable = iconOf(item);
        if (drawable == null) return;
        drawable.setBounds(Math.round(left), Math.round(top), Math.round(left + size),
                Math.round(top + size));
        drawable.draw(canvas);
    }

    /** The icon of an app or shortcut, made once for each of its bitmaps. */
    Drawable iconOf(ItemInfo item) {
        if (item instanceof AppPairInfo pair) {
            return pair.getContents().isEmpty() ? null : iconOf(pair.getContents().get(0));
        }
        if (!(item instanceof ItemInfoWithIcon info)) return null;
        CachedIcon cached = mIcons.computeIfAbsent(item, key -> new CachedIcon());
        if (cached.drawable == null || cached.bitmap != info.bitmap) {
            cached.bitmap = info.bitmap;
            cached.drawable = info.newIcon(mHost.getContext(), FLAG_THEMED);
        }
        return cached.drawable;
    }

    /** Forgets icons, for when their state (disabled, downloading) changes. */
    void invalidateIcons() {
        mIcons.clear();
    }

    private void drawOverflow(Canvas canvas, RectF bounds, int more) {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0xB0FFFFFF);
        canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.width() / 2, mPaint);
        mPaint.setColor(0xFF000000);
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setTextSize(bounds.height() * 0.45f);
        canvas.drawText("+" + more, bounds.centerX(),
                bounds.centerY() - (mPaint.ascent() + mPaint.descent()) / 2, mPaint);
    }
}
