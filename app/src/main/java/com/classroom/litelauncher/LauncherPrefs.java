package com.classroom.litelauncher;

import android.content.Context;
import android.content.SharedPreferences;

public final class LauncherPrefs {
    private static final String PREFS = "new_class_launcher_prefs";
    private static final String KEY_BOX_COUNT = "box_count";
    private static final String KEY_SLOT_PREFIX = "slot_pkg_";

    private LauncherPrefs() {}

    private static SharedPreferences p(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int getBoxCount(Context ctx) {
        int c = p(ctx).getInt(KEY_BOX_COUNT, 4);
        return (c == 3 || c == 4) ? c : 4;
    }

    public static void setBoxCount(Context ctx, int count) {
        int valid = (count == 3) ? 3 : 4;
        p(ctx).edit().putInt(KEY_BOX_COUNT, valid).apply();
    }

    public static String getSlotPackage(Context ctx, int index) {
        return p(ctx).getString(KEY_SLOT_PREFIX + index, "");
    }

    public static void setSlotPackage(Context ctx, int index, String pkg) {
        p(ctx).edit().putString(KEY_SLOT_PREFIX + index, pkg == null ? "" : pkg.trim()).apply();
    }
}
