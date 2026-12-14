package com.android.launcher3.model;

import android.app.prediction.AppTarget;
import android.app.prediction.AppTargetId;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserHandle;
import android.os.UserManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The apps the user opened from the launcher most recently, newest first, kept across restarts.
 * It feeds the top row of the app drawer, which the system's app prediction service leaves empty
 * on this system.
 */
public final class RecentAppsStore {
    private static final String PREFS = "recent_apps";
    private static final String KEY = "mru";
    private static final String SEP = "\n";
    private static final int MAX = 24;

    private RecentAppsStore() {}

    /** Puts [component] of [user] first. */
    public static synchronized void record(Context context, ComponentName component,
            UserHandle user) {
        UserManager um = context.getSystemService(UserManager.class);
        if (um == null) return;
        String entry = component.flattenToString() + "|" + um.getSerialNumberForUser(user);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> list = read(prefs);
        list.remove(entry);
        list.add(0, entry);
        if (list.size() > MAX) list = new ArrayList<>(list.subList(0, MAX));
        prefs.edit().putString(KEY, String.join(SEP, list)).apply();
    }

    /** Up to [max] recent apps as prediction targets, newest first. */
    public static synchronized List<AppTarget> targets(Context context, int max) {
        UserManager um = context.getSystemService(UserManager.class);
        List<AppTarget> out = new ArrayList<>();
        if (um == null) return out;
        android.content.pm.LauncherApps launcherApps =
                context.getSystemService(android.content.pm.LauncherApps.class);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> entries = read(prefs);
        List<String> gone = new ArrayList<>();
        for (String entry : entries) {
            if (out.size() >= max) break;
            int bar = entry.lastIndexOf('|');
            if (bar < 0) continue;
            ComponentName cn = ComponentName.unflattenFromString(entry.substring(0, bar));
            UserHandle user;
            try {
                user = um.getUserForSerialNumber(Long.parseLong(entry.substring(bar + 1)));
            } catch (NumberFormatException e) {
                continue;
            }
            if (cn == null || user == null) continue;
            // An app that was uninstalled, disabled or lost its launcher entry leaves the row.
            if (!isLaunchable(launcherApps, cn, user)) {
                gone.add(entry);
                continue;
            }
            out.add(new AppTarget.Builder(new AppTargetId("recent:" + cn.flattenToShortString()),
                    cn.getPackageName(), user).setClassName(cn.getClassName()).build());
        }
        if (!gone.isEmpty()) {
            entries.removeAll(gone);
            prefs.edit().putString(KEY, String.join(SEP, entries)).apply();
        }
        return out;
    }

    private static boolean isLaunchable(android.content.pm.LauncherApps launcherApps,
            ComponentName cn, UserHandle user) {
        if (launcherApps == null) return true;
        try {
            return launcherApps.isActivityEnabled(cn, user);
        } catch (RuntimeException e) {
            // The package or the user no longer exists.
            return false;
        }
    }

    private static List<String> read(SharedPreferences prefs) {
        String raw = prefs.getString(KEY, "");
        List<String> list = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return list;
        for (String s : raw.split(SEP)) if (!s.isEmpty()) list.add(s);
        return list;
    }
}
