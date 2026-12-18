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
package com.android.launcher3.util;
package com.android.launcher3.anim;

import android.app.KeyguardManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import com.android.launcher3.CellLayout;
import com.android.launcher3.Workspace;

/**
 * The home screen zooms in when the device is unlocked: while it is locked, the page is a little
 * smaller and faint, and at the unlock it grows to its size, with its icons, folders and widgets
 * popping in one after the other.
 */
public final class UnlockZoomAnimator {

    private static final float PAGE_START_SCALE = 0.86f;
    private static final float PAGE_START_ALPHA = 0.35f;
    private static final float ITEM_START_SCALE = 0.72f;
    private static final long PAGE_DURATION_MS = 520;
    private static final long ITEM_DURATION_MS = 380;
    private static final long ITEM_STAGGER_MS = 14;
    private static final long MAX_STAGGER_MS = 220;

    private UnlockZoomAnimator() {}

    /** Makes the page small, ready to grow when the device is unlocked. */
    public static void prepare(Workspace<?> workspace) {
        if (workspace == null || workspace.getWidth() == 0) return;
        workspace.animate().cancel();
        workspace.setPivotX(workspace.getWidth() / 2f);
        workspace.setPivotY(workspace.getHeight() / 2f);
        workspace.setScaleX(PAGE_START_SCALE);
        workspace.setScaleY(PAGE_START_SCALE);
        workspace.setAlpha(PAGE_START_ALPHA);
    }

    /** Grows the page, and pops the items in, at the unlock. */
    public static void play(Workspace<?> workspace) {
        if (workspace == null || workspace.getWidth() == 0) return;
        workspace.animate().cancel();
        workspace.setPivotX(workspace.getWidth() / 2f);
        workspace.setPivotY(workspace.getHeight() / 2f);
        workspace.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(PAGE_DURATION_MS)
                .setInterpolator(new PathInterpolator(0.05f, 0.7f, 0.1f, 1f))
                .start();

        View page = workspace.getPageAt(workspace.getCurrentPage());
        if (!(page instanceof CellLayout)) return;
        ViewGroup items = ((CellLayout) page).getShortcutsAndWidgets();
        OvershootInterpolator overshoot = new OvershootInterpolator(1.1f);
        for (int i = 0; i < items.getChildCount(); i++) {
            View item = items.getChildAt(i);
            item.animate().cancel();
            item.setScaleX(ITEM_START_SCALE);
            item.setScaleY(ITEM_START_SCALE);
            item.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(Math.min(i * ITEM_STAGGER_MS, MAX_STAGGER_MS))
                    .setDuration(ITEM_DURATION_MS)
                    .setInterpolator(overshoot)
                    .withEndAction(() -> {
                        item.setScaleX(1f);
                        item.setScaleY(1f);
                    })
                    .start();
        }
    }

    /** Puts the page back at once: the device was not locked, so there is no unlock to wait for. */
    public static void reset(Workspace<?> workspace) {
        if (workspace == null) return;
        workspace.animate().cancel();
        workspace.setScaleX(1f);
        workspace.setScaleY(1f);
        workspace.setAlpha(1f);
    }

    /** Whether the keyguard is up, so that an unlock is still to come. */
    public static boolean isLocked(KeyguardManager keyguardManager) {
        return keyguardManager != null && keyguardManager.isKeyguardLocked();
    }
}
