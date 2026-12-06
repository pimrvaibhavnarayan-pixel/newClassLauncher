package com.classroom.litelauncher;

import android.content.Context;
import android.content.SharedPreferences;

public final class LauncherPrefs {
    private static final String PREFS = "new_class_launcher_prefs";
    private static final String KEY_SLOT_PREFIX = "slot_pkg_";
    private static final String KEY_FIRST_LAUNCH_MS = "first_launch_ms";
    public static final int SLOT_COUNT = 4;
    public static final int APP_DRAWER_INDEX = 2;

    private LauncherPrefs() {}

    private static SharedPreferences p(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static long getOrInitFirstLaunchMs(Context ctx, long nowMs) {
        SharedPreferences sp = p(ctx);
        long first = sp.getLong(KEY_FIRST_LAUNCH_MS, 0L);
        if (first <= 0L) {
            first = nowMs;
            sp.edit().putLong(KEY_FIRST_LAUNCH_MS, first).apply();
        }
        return first;
    }

    public static String getSlotPackage(Context ctx, int index) {
        if (index < 0 || index >= SLOT_COUNT || index == APP_DRAWER_INDEX) return "";
        return p(ctx).getString(KEY_SLOT_PREFIX + index, "");
    }

    public static void setSlotPackage(Context ctx, int index, String pkg) {
        if (index < 0 || index >= SLOT_COUNT || index == APP_DRAWER_INDEX) return;
        p(ctx).edit().putString(KEY_SLOT_PREFIX + index, pkg == null ? "" : pkg.trim()).apply();
    }
}
