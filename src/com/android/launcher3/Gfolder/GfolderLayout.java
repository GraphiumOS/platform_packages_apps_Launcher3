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

import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/**
 * Where everything goes inside a Gfolder of a given size. It follows the Quick Settings folder:
 * one place per home screen cell the folder covers, and no labels, so a place can be split in four.
 *
 * <p>The first apps take one place each, in reading order. Later apps split a place in four,
 * starting with the last place. In a 2x2 folder, apps 5 to 7 join app 4, apps 8 to 10 join app 3,
 * apps 11 to 13 join app 2 and apps 14 to 16 join app 1.
 */
public final class GfolderLayout {

    /** A folder is large from two cells on: 1x2, 2x1 or bigger. A single cell is a plain folder. */
    public static final int MIN_SPAN = 1;
    public static final int MIN_CELLS = 2;
    public static final int APPS_PER_PLACE = 4;

    /** A spot of the folder that an app is, or can be, drawn in. */
    public static final class Slot {
        public final int place;
        /** Index in the folder contents, or -1 for an empty place. */
        public final int index;
        public final boolean isSplit;
        /** The area that reacts to touches. */
        public final RectF hit = new RectF();
        /** The area the icon is drawn in. */
        public final RectF icon = new RectF();

        private Slot(int place, int index, boolean isSplit) {
            this.place = place;
            this.index = index;
            this.isSplit = isSplit;
        }
    }

    public final RectF glass = new RectF();
    public final List<Slot> slots = new ArrayList<>();

    public static boolean isLargeSpan(int spanX, int spanY) {
        return spanX >= MIN_SPAN && spanY >= MIN_SPAN && spanX * spanY >= MIN_CELLS;
    }

    public static int capacity(int spanX, int spanY) {
        return spanX * spanY * APPS_PER_PLACE;
    }

    /** The index in the folder contents of the app shown at {@code position} of {@code place}. */
    public static int indexAt(int place, int position, int places) {
        return position == 0
                ? place
                : places + (places - 1 - place) * (APPS_PER_PLACE - 1) + position - 1;
    }

    private GfolderLayout() {}

    /**
     * The layout a fraction {@code t} (0 to 1) of the way from {@code from} to {@code to}: the
     * glass and every app are between their places in the two. An app that is only in {@code to}
     * is already in its place.
     */
    static GfolderLayout blend(GfolderLayout from, GfolderLayout to, float t) {
        GfolderLayout out = new GfolderLayout();
        lerp(out.glass, from.glass, to.glass, t);
        for (Slot target : to.slots) {
            Slot slot = new Slot(target.place, target.index, target.isSplit);
            Slot start = target.index >= 0 ? from.slotOf(target.index) : null;
            if (start == null) {
                slot.hit.set(target.hit);
                slot.icon.set(target.icon);
            } else {
                lerp(slot.hit, start.hit, target.hit, t);
                lerp(slot.icon, start.icon, target.icon, t);
            }
            out.slots.add(slot);
        }
        return out;
    }

    private static void lerp(RectF out, RectF a, RectF b, float t) {
        out.set(a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t,
                a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t);
    }

    /** Moves everything, to follow the corner of the folder it is drawn in. */
    void offset(float dx, float dy) {
        glass.offset(dx, dy);
        for (Slot slot : slots) {
            slot.hit.offset(dx, dy);
            slot.icon.offset(dx, dy);
        }
    }

    public GfolderLayout(float width, float height, int spanX, int spanY, int count,
            float iconSize, float density) {
        float margin = 4 * density;
        float padding = 6 * density;
        glass.set(margin, margin, width - margin, height - margin);

        int places = spanX * spanY;
        float cellWidth = (glass.width() - 2 * padding) / spanX;
        float cellHeight = (glass.height() - 2 * padding) / spanY;
        float cell = Math.min(cellWidth, cellHeight);
        float single = Math.min(iconSize, cell * 0.8f);
        float split = Math.min(iconSize * 1.2f, cell * 0.92f) / 2;

        for (int place = 0; place < places; place++) {
            float cx = glass.left + padding + (place % spanX + 0.5f) * cellWidth;
            float cy = glass.top + padding + (place / spanX + 0.5f) * cellHeight;
            boolean isSplit = indexAt(place, 1, places) < count;
            if (!isSplit) {
                Slot slot = new Slot(place, place < count ? place : -1, false);
                slot.icon.set(cx - single / 2, cy - single / 2, cx + single / 2, cy + single / 2);
                slot.hit.set(slot.icon);
                slots.add(slot);
                continue;
            }
            for (int position = 0; position < APPS_PER_PLACE; position++) {
                int index = indexAt(place, position, places);
                Slot slot = new Slot(place, index < count ? index : -1, true);
                float left = cx + (position % 2 - 1) * split;
                float top = cy + (position / 2 - 1) * split;
                slot.hit.set(left, top, left + split, top + split);
                slot.icon.set(slot.hit);
                slot.icon.inset(split * 0.08f, split * 0.08f);
                slots.add(slot);
            }
        }
    }

    /** Shrinks the places towards the middle of the glass, leaving the glass as it is. */
    void shrink(float scale) {
        for (Slot slot : slots) {
            shrink(slot.hit, scale);
            shrink(slot.icon, scale);
        }
    }

    private void shrink(RectF rect, float scale) {
        float x = glass.centerX();
        float y = glass.centerY();
        rect.set(x + (rect.left - x) * scale, y + (rect.top - y) * scale,
                x + (rect.right - x) * scale, y + (rect.bottom - y) * scale);
    }

    /** The slot holding an app under the point, or null if it is free space. */
    public Slot appAt(float x, float y) {
        for (Slot slot : slots) {
            if (slot.index >= 0 && slot.hit.contains(x, y)) return slot;
        }
        return null;
    }

    public Slot slotOf(int index) {
        for (Slot slot : slots) {
            if (slot.index == index) return slot;
        }
        return null;
    }

    /** Where in the contents an app dropped on the point goes. {@code count} is without it. */
    public int insertIndexAt(float x, float y, int count) {
        for (Slot slot : slots) {
            if (!slot.hit.contains(x, y)) continue;
            int index = slot.index >= 0 ? slot.index : slot.place;
            return Math.min(index, count);
        }
        return count;
    }
}
