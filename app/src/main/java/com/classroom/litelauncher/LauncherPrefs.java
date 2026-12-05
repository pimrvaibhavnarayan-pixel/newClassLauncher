package com.classroom.litelauncher;

import android.content.Context;
import android.content.SharedPreferences;

public final class LauncherPrefs {
    private static final String PREFS = "new_class_launcher_prefs";
    private static final String KEY_SLOT_PREFIX = "slot_pkg_";
    public static final int SLOT_COUNT = 4;
    public static final int APP_DRAWER_INDEX = 2; // 3rd box (0-based index 2) is App Drawer

    private LauncherPrefs() {}

    private static SharedPreferences p(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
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
