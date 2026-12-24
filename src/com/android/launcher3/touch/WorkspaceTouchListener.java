/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.launcher3.touch;

import static android.view.MotionEvent.ACTION_CANCEL;
import static android.view.MotionEvent.ACTION_DOWN;
import static android.view.MotionEvent.ACTION_MOVE;
import static android.view.MotionEvent.ACTION_POINTER_UP;
import static android.view.MotionEvent.ACTION_UP;

import static com.android.launcher3.Flags.doubleTapToSleep;
import static com.android.launcher3.Flags.enableWorkspaceSelection;
import static com.android.launcher3.LauncherState.ALL_APPS;
import static com.android.launcher3.LauncherState.NORMAL;
import static com.android.launcher3.Utilities.shouldEnableMouseInteractionChanges;
import static com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_ALLAPPS_CLOSE_TAP_OUTSIDE;
import static com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_SPLIT_SELECTION_EXIT_INTERRUPTED;
import static com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_WORKSPACE_LONGPRESS;

import android.content.Context;
import android.content.Intent;
import android.graphics.PointF;
import android.graphics.Rect;
import android.net.Uri;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnTouchListener;
import android.view.ViewConfiguration;

import com.android.internal.R;
import com.android.launcher3.AbstractFloatingView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.DeviceProfile;
import com.android.launcher3.GraphiumHiddenAppsActivity;
import com.android.launcher3.GraphiumLauncherHelper;
import com.android.launcher3.GraphiumShelfActivity;
import com.android.launcher3.Launcher;
import com.android.launcher3.LauncherPrefs;
import com.android.launcher3.Workspace;
import com.android.launcher3.settings.AdditionalSettingsActivity;
import com.android.launcher3.dragndrop.DragLayer;
import com.android.launcher3.logger.LauncherAtom;
import com.android.launcher3.selection.BoxSelectionHelper;
import com.android.launcher3.testing.TestLogging;
import com.android.launcher3.testing.shared.TestProtocol;
import com.android.launcher3.util.SettingsCache;
import com.android.launcher3.util.TouchUtil;

/**
 * Helper class to handle touch on empty space in workspace and show options popup on long press
 */
public class WorkspaceTouchListener extends GestureDetector.SimpleOnGestureListener
        implements OnTouchListener {

    /**
     * STATE_PENDING_PARENT_INFORM is the state between longPress performed & the next motionEvent.
     * This next event is used to send an ACTION_CANCEL to Workspace, to that it clears any
     * temporary scroll state. After that, the state is set to COMPLETED, and we just eat up all
     * subsequent motion events.
     */
    private static final int STATE_CANCELLED = 0;
    private static final int STATE_REQUESTED = 1;
    private static final int STATE_PENDING_PARENT_INFORM = 2;
    private static final int STATE_COMPLETED = 3;

    private final Rect mTempRect = new Rect();
    private final Launcher mLauncher;
    private final Workspace<?> mWorkspace;
    private final PointF mTouchDownPoint = new PointF();
    private final float mTouchSlop;

    private int mLongPressState = STATE_CANCELLED;

    private static final Uri DOUBLE_TAP_TO_SLEEP_URI =
            Settings.Secure.getUriFor(Settings.Secure.DOUBLE_TAP_TO_SLEEP);

    private final GestureDetector mGestureDetector;
    private final BoxSelectionHelper mBoxSelectionHelper;
    private final SettingsCache mSettingsCache;
    private final PowerManager mPowerManager;
    private final boolean mSupportDoubleTapSleep;

    public WorkspaceTouchListener(Launcher launcher, Workspace<?> workspace) {
        mLauncher = launcher;
        mWorkspace = workspace;
        // Use twice the touch slop as we are looking for long press which is more
        // likely to cause movement.
        mTouchSlop = 2 * ViewConfiguration.get(launcher).getScaledTouchSlop();
        mGestureDetector = new GestureDetector(workspace.getContext(), this);
        mBoxSelectionHelper = enableWorkspaceSelection()
                ? new BoxSelectionHelper(launcher, workspace)
                : null;
        mSettingsCache = SettingsCache.INSTANCE.get(workspace.getContext());
        mPowerManager = workspace.getContext().getSystemService(PowerManager.class);
        mSupportDoubleTapSleep = workspace.getContext().getResources().getBoolean(
                R.bool.config_supportDoubleTapSleep);
        if (mSupportDoubleTapSleep) {
            mSettingsCache.getListenableRef(DOUBLE_TAP_TO_SLEEP_URI);
        }
    }

    @Override
    public boolean onTouch(View view, MotionEvent ev) {
        // TODO(http://b/465503610): Unify touch delegation logic into CustomEventsTouchHandler
        if (mBoxSelectionHelper != null) {
            mBoxSelectionHelper.onTouchEvent(ev);
        }

        mGestureDetector.onTouchEvent(ev);

        if (ev.getPointerCount() == 3
                && ev.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
            handleThreeFingerGesture();
        }

        int action = ev.getActionMasked();
        if (action == ACTION_DOWN) {
            // Check if we can handle long press.
            boolean handleLongPress = canHandleLongPress();

            if (handleLongPress) {
                // Check if the event is not near the edges
                DeviceProfile dp = mLauncher.getDeviceProfile();
                DragLayer dl = mLauncher.getDragLayer();
                Rect insets = dp.getInsets();

                mTempRect.set(insets.left, insets.top, dl.getWidth() - insets.right,
                        dl.getHeight() - insets.bottom);
                mTempRect.inset(dp.getWorkspaceProfile().getEdgeMarginPx(),
                        dp.getWorkspaceProfile().getEdgeMarginPx());
                handleLongPress = mTempRect.contains((int) ev.getX(), (int) ev.getY());
            }

            if (handleLongPress) {
                mLongPressState = STATE_REQUESTED;
                mTouchDownPoint.set(ev.getX(), ev.getY());
                // Mouse right button's ACTION_DOWN should immediately show menu
                if (TouchUtil.isMouseRightClickDownOrMove(ev)) {
                    maybeShowMenu();
                    return true;
                }
            }

            mWorkspace.onTouchEvent(ev);
            // Return true to keep receiving touch events
            return true;
        }

        if (mLongPressState == STATE_PENDING_PARENT_INFORM) {
            // Inform the workspace to cancel touch handling
            ev.setAction(ACTION_CANCEL);
            mWorkspace.onTouchEvent(ev);

            ev.setAction(action);
            mLongPressState = STATE_COMPLETED;
        }

        boolean isInAllAppsBottomSheet = mLauncher.isInState(ALL_APPS);

        final boolean result;
        if (mLongPressState == STATE_COMPLETED) {
            // We have handled the touch, so workspace does not need to know anything anymore.
            result = true;
        } else if (mLongPressState == STATE_REQUESTED) {
            mWorkspace.onTouchEvent(ev);
            if (mWorkspace.isHandlingTouch()) {
                cancelLongPress();
            } else if (action == ACTION_MOVE && PointF.length(
                    mTouchDownPoint.x - ev.getX(), mTouchDownPoint.y - ev.getY()) > mTouchSlop) {
                cancelLongPress();
            }

            result = true;
        } else {
            // We don't want to handle touch unless we're in AllApps bottom sheet, let workspace
            // handle it as usual. Also, let workspace handle cancel/up events to settle correctly.
            result = isInAllAppsBottomSheet && action != ACTION_CANCEL && action != ACTION_UP;
        }

        if (action == ACTION_UP || action == ACTION_POINTER_UP) {
            if (!mWorkspace.isHandlingTouch()) {
                final CellLayout currentPage =
                        (CellLayout) mWorkspace.getChildAt(mWorkspace.getCurrentPage());
                if (currentPage != null) {
                    mWorkspace.onWallpaperTap(ev);
                }
            }
        }

        if (action == ACTION_UP || action == ACTION_CANCEL) {
            cancelLongPress();
        }
        if (action == ACTION_UP && isInAllAppsBottomSheet) {
            mLauncher.getStateManager().goToState(NORMAL);
            mLauncher.getStatsLogManager().logger()
                    .withSrcState(ALL_APPS.statsLogOrdinal)
                    .withDstState(NORMAL.statsLogOrdinal)
                    .withContainerInfo(LauncherAtom.ContainerInfo.newBuilder()
                            .setWorkspace(
                                    LauncherAtom.WorkspaceContainer.newBuilder()
                                            .setPageIndex(
                                                    mLauncher.getWorkspace().getCurrentPage()))
                            .build())
                    .log(LAUNCHER_ALLAPPS_CLOSE_TAP_OUTSIDE);
        }

        return result;
    }

    private boolean canHandleLongPress() {
        return AbstractFloatingView.getTopOpenView(mLauncher) == null
                && mLauncher.isInState(NORMAL);
    }

    private void cancelLongPress() {
        mLongPressState = STATE_CANCELLED;
    }

    @Override
    public void onLongPress(MotionEvent event) {
        if (event.getSource() == InputDevice.SOURCE_MOUSE && shouldEnableMouseInteractionChanges(
                mWorkspace.getContext())) {
            // Stop mouse long press events from showing the menu.
            return;
        }
        maybeShowMenu();
    }

    private void maybeShowMenu() {
        if (mLongPressState == STATE_REQUESTED) {
            TestLogging.recordEvent(TestProtocol.SEQUENCE_MAIN, "Workspace.longPress");
            if (canHandleLongPress()) {
                mLongPressState = STATE_PENDING_PARENT_INFORM;
                mWorkspace.getParent().requestDisallowInterceptTouchEvent(true);

                mWorkspace.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                        HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
                mLauncher.getStatsLogManager().logger().log(LAUNCHER_WORKSPACE_LONGPRESS);
                mLauncher.showDefaultOptions(mTouchDownPoint.x, mTouchDownPoint.y);
                if (mLauncher.isSplitSelectionActive()) {
                    mLauncher.dismissSplitSelection(LAUNCHER_SPLIT_SELECTION_EXIT_INTERRUPTED);
                }
            } else {
                cancelLongPress();
            }
        }
    }

    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
        if (e1 == null || e2 == null || !mLauncher.isInState(NORMAL)) {
            return false;
        }
        float dy = e2.getY() - e1.getY();
        float dx = e2.getX() - e1.getX();
        if (Math.abs(dy) <= Math.abs(dx) * 1.2f || Math.abs(dy) < mTouchSlop * 2f) {
            return false;
        }
        Context ctx = mWorkspace.getContext();
        if (dy > 0) {
            int action = LauncherPrefs.get(ctx).get(LauncherPrefs.GESTURE_SWIPE_DOWN);
            if (action == GraphiumLauncherHelper.GESTURE_ACTION_NOTIFICATIONS) {
                GraphiumLauncherHelper.expandNotificationsPanel(ctx);
                return true;
            } else if (action == GraphiumLauncherHelper.GESTURE_ACTION_SEARCH) {
                mLauncher.getStateManager().goToState(ALL_APPS);
                mLauncher.getAppsView().getSearchUiManager().getEditText().requestFocus();
                return true;
            } else if (action == GraphiumLauncherHelper.GESTURE_ACTION_SHELF) {
                if (LauncherPrefs.get(ctx).get(LauncherPrefs.SHELF_ENABLED)) {
                    ctx.startActivity(new Intent(ctx, GraphiumShelfActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return true;
                }
            }
        } else {
            int action = LauncherPrefs.get(ctx).get(LauncherPrefs.GESTURE_SWIPE_UP);
            if (action == GraphiumLauncherHelper.GESTURE_ACTION_DRAWER) {
                mLauncher.getStateManager().goToState(ALL_APPS);
                return true;
            } else if (action == GraphiumLauncherHelper.GESTURE_ACTION_SEARCH) {
                mLauncher.getStateManager().goToState(ALL_APPS);
                mLauncher.getAppsView().getSearchUiManager().getEditText().requestFocus();
                return true;
            }
        }
        return false;
    }

    private void handleThreeFingerGesture() {
        Context ctx = mWorkspace.getContext();
        int action = LauncherPrefs.get(ctx).get(LauncherPrefs.GESTURE_THREE_FINGER_SWIPE);
        if (action == GraphiumLauncherHelper.GESTURE_THREE_LOCK) {
            GraphiumLauncherHelper.lockScreen(ctx);
        } else if (action == GraphiumLauncherHelper.GESTURE_THREE_CUSTOMISE) {
            ctx.startActivity(new Intent(ctx, AdditionalSettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (action == GraphiumLauncherHelper.GESTURE_THREE_HIDDEN) {
            ctx.startActivity(new Intent(ctx, GraphiumHiddenAppsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    @Override
    public boolean onDoubleTapEvent(MotionEvent event) {
        if (event.getActionMasked() == ACTION_UP
                && mLongPressState != STATE_PENDING_PARENT_INFORM
                && mLongPressState != STATE_COMPLETED) {
            Context ctx = mWorkspace.getContext();
            if (mSupportDoubleTapSleep
                    && mPowerManager != null && doubleTapToSleep()
                    && mSettingsCache.getValue(DOUBLE_TAP_TO_SLEEP_URI)) {
                mLauncher.onDoubleTapToSleep((int) event.getRawX(), (int) event.getRawY());
                mPowerManager.goToSleep(SystemClock.uptimeMillis(),
                        PowerManager.GO_TO_SLEEP_REASON_DOUBLE_TAP, 0);
                cancelLongPress();
                return true;
            } else if (LauncherPrefs.get(ctx).get(LauncherPrefs.GESTURE_DOUBLE_TAP_LOCK)) {
                if (GraphiumLauncherHelper.lockScreen(ctx)) {
                    cancelLongPress();
                    return true;
                }
            }
        }
        return false;
    }
}
