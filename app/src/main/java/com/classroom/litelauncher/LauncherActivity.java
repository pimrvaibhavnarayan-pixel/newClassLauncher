package com.classroom.litelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * newClassLauncher — Ultra-light landscape-locked 3-to-4 box classroom launcher
 * for Senses 75IP1000 (Android 8.0 API 26, ~545 MB free RAM).
 * - Solid cool slate-teal background with slanted diagonal vector lines (0 MB bitmap RAM).
 * - User-configurable 3 or 4 quick-launch app boxes (tap/long-press to assign any app).
 * - All Apps drawer + quick Settings access.
 */
public final class LauncherActivity extends Activity {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private LinearLayout tilesContainer;
    private TextView txtClock;
    private Button btnBoxCount;
    private AlertDialog activeDialog;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            clockHandler.postDelayed(this, 15_000L);
        }
    };

    private static final class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;

        AppEntry(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        buildUi();
        enterImmersiveMode();
        rebuildTiles();
        updateClock();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
        rebuildTiles();
        updateClock();
        clockHandler.removeCallbacks(clockTick);
        clockHandler.postDelayed(clockTick, 15_000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        clockHandler.removeCallbacks(clockTick);
        dismissDialog();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            dismissDialog();
        }
    }

    @Override
    public void onBackPressed() {
        // Home launcher should not exit on back press; refresh/focus tiles instead
        enterImmersiveMode();
    }

    private void buildUi() {
        int dp = Math.max(1, (int) getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_cool_diagonal);
        root.setPadding(28 * dp, 20 * dp, 28 * dp, 20 * dp);

        // Top bar: IST clock + 3/4 Box toggle + Settings button
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        txtClock = new TextView(this);
        txtClock.setTextColor(Color.WHITE);
        txtClock.setTextSize(20f);
        txtClock.setTypeface(Typeface.DEFAULT_BOLD);
        topBar.addView(txtClock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int curBoxes = LauncherPrefs.getBoxCount(this);
        btnBoxCount = makePillButton(dp, curBoxes + " Boxes", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = LauncherPrefs.getBoxCount(LauncherActivity.this) == 4 ? 3 : 4;
                LauncherPrefs.setBoxCount(LauncherActivity.this, next);
                btnBoxCount.setText(next + " Boxes");
                rebuildTiles();
            }
        });
        topBar.addView(btnBoxCount);

        Button btnSettings = makePillButton(dp, "Settings", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Throwable e) {
                    Toast.makeText(LauncherActivity.this, "Unable to open Settings", Toast.LENGTH_SHORT).show();
                }
            }
        });
        LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 44 * dp);
        setLp.leftMargin = 10 * dp;
        topBar.addView(btnSettings, setLp);

        root.addView(topBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Center quick-launch boxes container
        tilesContainer = new LinearLayout(this);
        tilesContainer.setOrientation(LinearLayout.HORIZONTAL);
        tilesContainer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        centerLp.topMargin = 18 * dp;
        centerLp.bottomMargin = 18 * dp;
        root.addView(tilesContainer, centerLp);

        // Bottom bar: All Apps drawer button + helper hint
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);

        Button btnAllApps = makePillButton(dp, "All Apps", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAllAppsDialog();
            }
        });
        bottomBar.addView(btnAllApps);

        TextView tip = new TextView(this);
        tip.setText("Long-press any box to choose its app");
        tip.setTextColor(0xFFB8CED2);
        tip.setTextSize(13f);
        tip.setGravity(Gravity.END);
        bottomBar.addView(tip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(bottomBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }

    private void rebuildTiles() {
        if (tilesContainer == null) return;
        tilesContainer.removeAllViews();
        int dp = Math.max(1, (int) getResources().getDisplayMetrics().density);
        int count = LauncherPrefs.getBoxCount(this);
        PackageManager pm = getPackageManager();

        for (int i = 0; i < count; i++) {
            final int slotIndex = i;
            String savedPkg = LauncherPrefs.getSlotPackage(this, slotIndex);
            AppEntry resolved = resolveApp(pm, savedPkg);

            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackgroundResource(R.drawable.bg_box_tile);
            tile.setPadding(16 * dp, 20 * dp, 16 * dp, 20 * dp);
            tile.setClickable(true);
            tile.setFocusable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(10 * dp, 8 * dp, 10 * dp, 8 * dp);
            tile.setLayoutParams(lp);

            ImageView iv = new ImageView(this);
            int iconPx = 68 * dp;
            if (resolved != null && resolved.icon != null) {
                iv.setImageDrawable(resolved.icon);
            } else {
                iv.setImageResource(R.drawable.ic_launcher_fg);
            }
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

            TextView tv = new TextView(this);
            tv.setText(resolved != null ? resolved.label : ("Box " + (slotIndex + 1) + " (Tap to set)"));
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(16f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvLp.topMargin = 14 * dp;
            tile.addView(tv, tvLp);

            final AppEntry targetApp = resolved;
            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (targetApp != null) {
                        launchPackage(targetApp.packageName);
                    } else {
                        showPickAppForSlotDialog(slotIndex);
                    }
                }
            });

            tile.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showPickAppForSlotDialog(slotIndex);
                    return true;
                }
            });

            tilesContainer.addView(tile);
        }
    }

    private AppEntry resolveApp(PackageManager pm, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) return null;
            ResolveInfo ri = pm.resolveActivity(launch, 0);
            CharSequence lbl = ri != null ? ri.loadLabel(pm) : pkg;
            Drawable ic = ri != null ? ri.loadIcon(pm) : pm.getApplicationIcon(pkg);
            return new AppEntry(lbl.toString(), pkg, ic);
        } catch (Throwable e) {
            return null;
        }
    }

    private List<AppEntry> queryLaunchableApps() {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(mainIntent, 0);
        List<AppEntry> out = new ArrayList<>();
        String selfPkg = getPackageName();
        if (ris != null) {
            for (ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (selfPkg.equals(pkg)) continue;
                String lbl = ri.loadLabel(pm).toString();
                Drawable ic = ri.loadIcon(pm);
                out.add(new AppEntry(lbl, pkg, ic));
            }
        }
        Collections.sort(out, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void showPickAppForSlotDialog(final int slotIndex) {
        final List<AppEntry> apps = queryLaunchableApps();
        if (apps.isEmpty()) {
            Toast.makeText(this, "No launchable apps found", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[apps.size() + 1];
        labels[0] = "(Clear box)";
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i).label + " (" + apps.get(i).packageName + ")";
        }

        dismissDialog();
        activeDialog = new AlertDialog.Builder(this)
                .setTitle("Assign App to Box " + (slotIndex + 1))
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            LauncherPrefs.setSlotPackage(LauncherActivity.this, slotIndex, "");
                        } else {
                            LauncherPrefs.setSlotPackage(LauncherActivity.this, slotIndex, apps.get(which - 1).packageName);
                        }
                        rebuildTiles();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAllAppsDialog() {
        final List<AppEntry> apps = queryLaunchableApps();
        int dp = Math.max(1, (int) getResources().getDisplayMetrics().density);

        ScrollView sv = new ScrollView(this);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setPadding(16 * dp, 16 * dp, 16 * dp, 16 * dp);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cellW = Math.max(120 * dp, (screenW - 120 * dp) / 4);

        for (int i = 0; i < apps.size(); i++) {
            final AppEntry app = apps.get(i);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(10 * dp, 12 * dp, 10 * dp, 12 * dp);
            item.setClickable(true);

            ImageView iv = new ImageView(this);
            iv.setImageDrawable(app.icon);
            item.addView(iv, new LinearLayout.LayoutParams(48 * dp, 48 * dp));

            TextView tv = new TextView(this);
            tv.setText(app.label);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(13f);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvLp.topMargin = 6 * dp;
            item.addView(tv, tvLp);

            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissDialog();
                    launchPackage(app.packageName);
                }
            });

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cellW;
            glp.setMargins(6 * dp, 6 * dp, 6 * dp, 6 * dp);
            grid.addView(item, glp);
        }
        sv.addView(grid);

        dismissDialog();
        activeDialog = new AlertDialog.Builder(this)
                .setTitle("All Apps")
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
    }

    private void launchPackage(String pkg) {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } else {
                Toast.makeText(this, "App not installed: " + pkg, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            Toast.makeText(this, "Unable to launch app", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateClock() {
        if (txtClock == null) return;
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, dd MMM  |  hh:mm a 'IST'", Locale.US);
        sdf.setTimeZone(IST);
        txtClock.setText(sdf.format(new Date()));
    }

    private Button makePillButton(int dp, String label, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(14f);
        btn.setBackgroundResource(R.drawable.bg_pill_btn);
        btn.setPadding(18 * dp, 8 * dp, 18 * dp, 8 * dp);
        btn.setOnClickListener(listener);
        return btn;
    }

    private void dismissDialog() {
        try {
            if (activeDialog != null && activeDialog.isShowing()) {
                activeDialog.dismiss();
            }
        } catch (Throwable ignored) {
        }
        activeDialog = null;
    }

    private void enterImmersiveMode() {
        try {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        } catch (Throwable ignored) {
        }
    }
}
