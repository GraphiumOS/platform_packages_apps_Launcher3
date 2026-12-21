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
package com.android.launcher3.anim;

import android.app.KeyguardManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import com.android.launcher3.CellLayout;
import com.android.launcher3.Launcher;
import com.android.launcher3.Workspace;

import java.util.ArrayList;
import java.util.List;

/**
 * The home screen comes back at the unlock: the page jumps to the default home screen, and its
 * icons, folders and widgets (and the dock) fly in from the outside of the screen to their own
 * place, getting smaller and clearer on the way.
 */
public final class UnlockZoomAnimator {

    /** How big an item starts, as a multiple of its own size. */
    private static final float ITEM_START_SCALE = 1.7f;
    private static final float ITEM_START_ALPHA = 0f;
    /** How far from its place an item starts, as a part of its distance from the screen centre. */
    private static final float ITEM_START_OFFSET = 0.45f;
    private static final long ITEM_DURATION_MS = 480;
    private static final long ITEM_STAGGER_MS = 12;
    private static final long MAX_STAGGER_MS = 160;
    private static final PathInterpolator INTERPOLATOR = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);

    private UnlockZoomAnimator() {}

    /**
     * Shows the default home screen and hides its items, ready to fly in when the device is
     * unlocked. The screen is off, so the page change is not seen.
     */
    public static void prepare(Launcher launcher) {
        Workspace<?> workspace = launcher.getWorkspace();
        if (workspace == null || workspace.getWidth() == 0) return;
        workspace.setCurrentPage(Workspace.DEFAULT_PAGE);
        for (View item : collectItems(launcher)) {
            applyStart(item, workspace);
        }
    }

    /** Flies the items of the default home screen and of the dock to their places. */
    public static void play(Launcher launcher) {
        Workspace<?> workspace = launcher.getWorkspace();
        if (workspace == null || workspace.getWidth() == 0) return;
        if (workspace.getCurrentPage() != Workspace.DEFAULT_PAGE) {
            workspace.setCurrentPage(Workspace.DEFAULT_PAGE);
        }
        List<View> items = collectItems(launcher);
        for (int i = 0; i < items.size(); i++) {
            View item = items.get(i);
            // Items already hidden by prepare() keep their start state; any other one gets it now
            if (item.getAlpha() != ITEM_START_ALPHA) {
                applyStart(item, workspace);
            }
            item.animate().cancel();
            item.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setStartDelay(Math.min(i * ITEM_STAGGER_MS, MAX_STAGGER_MS))
                    .setDuration(ITEM_DURATION_MS)
                    .setInterpolator(INTERPOLATOR)
                    .withEndAction(() -> restore(item))
                    .start();
        }
    }

    /** Puts everything back at once: the device was not locked, so there is no unlock to wait for. */
    public static void reset(Launcher launcher) {
        Workspace<?> workspace = launcher.getWorkspace();
        if (workspace == null) return;
        workspace.animate().cancel();
        workspace.setScaleX(1f);
        workspace.setScaleY(1f);
        workspace.setAlpha(1f);
        for (View item : collectItems(launcher)) {
            item.animate().cancel();
            restore(item);
        }
    }

    /** Whether the keyguard is up, so that an unlock is still to come. */
    public static boolean isLocked(KeyguardManager keyguardManager) {
        return keyguardManager != null && keyguardManager.isKeyguardLocked();
    }

    private static List<View> collectItems(Launcher launcher) {
        List<View> items = new ArrayList<>();
        Workspace<?> workspace = launcher.getWorkspace();
        View page = workspace.getPageAt(Workspace.DEFAULT_PAGE);
        if (page instanceof CellLayout) {
            addChildren(items, ((CellLayout) page).getShortcutsAndWidgets());
        }
        if (launcher.getHotseat() != null) {
            addChildren(items, launcher.getHotseat().getShortcutsAndWidgets());
        }
        return items;
    }

    private static void addChildren(List<View> items, ViewGroup container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            items.add(container.getChildAt(i));
        }
    }

    /** Moves the item away from its place, towards the outside of the screen, big and faint. */
    private static void applyStart(View item, Workspace<?> workspace) {
        item.animate().cancel();
        item.setTranslationX(0f);
        item.setTranslationY(0f);
        int[] location = new int[2];
        item.getLocationInWindow(location);
        int[] workspaceLocation = new int[2];
        workspace.getLocationInWindow(workspaceLocation);
        float dx = location[0] + item.getWidth() / 2f
                - (workspaceLocation[0] + workspace.getWidth() / 2f);
        float dy = location[1] + item.getHeight() / 2f
                - (workspaceLocation[1] + workspace.getHeight() / 2f);
        item.setTranslationX(dx * ITEM_START_OFFSET);
        item.setTranslationY(dy * ITEM_START_OFFSET);
        item.setScaleX(ITEM_START_SCALE);
        item.setScaleY(ITEM_START_SCALE);
        item.setAlpha(ITEM_START_ALPHA);
    }

    private static void restore(View item) {
        item.setTranslationX(0f);
        item.setTranslationY(0f);
        item.setScaleX(1f);
        item.setScaleY(1f);
        item.setAlpha(1f);
    }
}
