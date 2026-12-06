package com.classroom.litelauncher;

import android.app.Activity;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * newClassLauncher v1.3.0-beta2 — Landscape-locked launcher for Senses EDGE Class, 75IP1000.
 *
 * Fixes in beta2:
 * 1. Square-proportioned tiles sized dynamically from screen height/width (~33% screen height)
 *    with large icons so tiles fill the upper-middle band instead of flat thin rectangles.
 * 2. Lower widget (Week-1 tagline OR Post-Week-1 huge Clock + Day + Date) fills the lower-left
 *    region cleanly with proportional typography regardless of display DPI.
 * 3. Fullscreen black-and-white Focus-style App Drawer (and slot picker) using a pure black
 *    background and crisp white ListView with instant search filter — zero primitive AlertDialogs.
 * 4. Proper Unicode curly quotes in DAILY_LEARNING_QUOTES (zero unescaped double-quote syntax bugs).
 */
public final class LauncherActivity extends Activity {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final long FIRST_WEEK_MS = 7L * 24L * 3600_000L;

    private static final String[] DAILY_LEARNING_QUOTES = {
            "\u201CYou don't have to be great to start, but you have to start to be great.\u201D \u2014 Zig Ziglar",
            "\u201CTell me and I forget, teach me and I may remember, involve me and I learn.\u201D \u2014 Benjamin Franklin",
            "\u201CEducation is not the filling of a pail, but the lighting of a fire.\u201D \u2014 William Butler Yeats",
            "\u201CThe beautiful thing about learning is that no one can take it away from you.\u201D \u2014 B.B. King",
            "\u201CLive as if you were to die tomorrow. Learn as if you were to live forever.\u201D \u2014 Mahatma Gandhi",
            "\u201CAn investment in knowledge pays the best interest.\u201D \u2014 Benjamin Franklin",
            "\u201CSmall daily improvements over time lead to stunning results.\u201D \u2014 Robin Sharma"
    };

    private LinearLayout tilesContainer;
    private TextView txtTopClock;
    private TextView txtQuote;

    // Week 1 lower tagline block (fills bottom-left red zone)
    private LinearLayout taglineBlock;

    // Post-Week-1 huge Clock + DayOfWeek + Date widget (fills bottom-left red zone)
    private LinearLayout hugeClockWidget;
    private TextView txtHugeTime;
    private TextView txtHugeAmPm;
    private TextView txtHugeDayDate;

    // Focus-style Fullscreen Black & White App Drawer overlay
    private LinearLayout drawerOverlay;
    private TextView txtDrawerHeader;
    private EditText edtDrawerSearch;
    private ListView drawerListView;
    private DrawerListAdapter drawerAdapter;
    private final List<AppEntry> allLaunchableApps = new ArrayList<>();
    private final List<AppEntry> filteredApps = new ArrayList<>();
    // -1 = normal app drawer (launch app); 0..3 = assign selected app to that home tile slot
    private int drawerPickerSlotIndex = -1;

    private int screenW;
    private int screenH;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClockQuoteAndFooter();
            clockHandler.postDelayed(this, 10_000L);
        }
    };

    private static final class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;
        final boolean isClearOption;

        AppEntry(String label, String packageName, Drawable icon, boolean isClearOption) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isClearOption = isClearOption;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        screenH = Math.min(dm.widthPixels, dm.heightPixels);

        LauncherPrefs.getOrInitFirstLaunchMs(this, System.currentTimeMillis());
        buildUi();
        enterImmersiveMode();
        rebuildTiles();
        updateClockQuoteAndFooter();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
        rebuildTiles();
        updateClockQuoteAndFooter();
        clockHandler.removeCallbacks(clockTick);
        clockHandler.postDelayed(clockTick, 10_000L);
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
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && !isDrawerOpen()) {
            allLaunchableApps.clear();
            filteredApps.clear();
        }
    }

    @Override
    public void onBackPressed() {
        if (isDrawerOpen()) {
            closeDrawerOverlay();
            return;
        }
        enterImmersiveMode();
    }

    private void buildUi() {
        int padX = Math.max(24, (int) (screenW * 0.032f));
        int padTop = Math.max(16, (int) (screenH * 0.030f));
        int padBottom = Math.max(20, (int) (screenH * 0.042f));

        FrameLayout frameRoot = new FrameLayout(this);

        // ============================================================
        // Layer 1: Main Home Screen
        // ============================================================
        LinearLayout homeRoot = new LinearLayout(this);
        homeRoot.setOrientation(LinearLayout.VERTICAL);
        homeRoot.setBackgroundResource(R.drawable.bg_cool_diagonal);
        homeRoot.setPadding(padX, padTop, padX, padBottom);

        // 1) Top Row: IST Date/Time (left) + Settings button (right)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        txtTopClock = new TextView(this);
        txtTopClock.setTextColor(0xFFD8E8EC);
        txtTopClock.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.024f);
        topBar.addView(txtTopClock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnSettings = makePillButton("Settings", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Throwable e) {
                    Toast.makeText(LauncherActivity.this, "Unable to open Settings", Toast.LENGTH_SHORT).show();
                }
            }
        });
        topBar.addView(btnSettings);
        homeRoot.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2) Header Block: Board Title + Daily Learning Quote
        LinearLayout headerBlock = new LinearLayout(this);
        headerBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hbLp.topMargin = (int) (screenH * 0.018f);
        homeRoot.addView(headerBlock, hbLp);

        TextView txtTitle = new TextView(this);
        txtTitle.setText("Senses EDGE Class, 75IP1000");
        txtTitle.setTextColor(Color.WHITE);
        txtTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.044f);
        txtTitle.setTypeface(Typeface.DEFAULT_BOLD);
        headerBlock.addView(txtTitle);

        txtQuote = new TextView(this);
        txtQuote.setTextColor(0xFFD4E6EA);
        txtQuote.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.027f);
        txtQuote.setMaxLines(2);
        txtQuote.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qLp.topMargin = (int) (screenH * 0.008f);
        headerBlock.addView(txtQuote, qLp);

        // 3) Center Row: 4 Square-Proportioned Tiles (filling the yellow boxes band)
        tilesContainer = new LinearLayout(this);
        tilesContainer.setOrientation(LinearLayout.HORIZONTAL);
        tilesContainer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = (int) (screenH * 0.032f);
        homeRoot.addView(tilesContainer, rowLp);

        // 4) Lower Region (fills the red rectangle area cleanly at the bottom-left)
        LinearLayout footerRow = new LinearLayout(this);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        footerLp.topMargin = (int) (screenH * 0.035f);
        homeRoot.addView(footerRow, footerLp);

        FrameLayout lowerWidgetContainer = new FrameLayout(this);
        LinearLayout.LayoutParams lwcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        footerRow.addView(lowerWidgetContainer, lwcLp);

        // Lower Widget A (First 7 Days): Large Tagline filling the red rectangle
        taglineBlock = new LinearLayout(this);
        taglineBlock.setOrientation(LinearLayout.VERTICAL);
        taglineBlock.setGravity(Gravity.BOTTOM | Gravity.START);
        FrameLayout.LayoutParams tagLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lowerWidgetContainer.addView(taglineBlock, tagLp);

        TextView txtBoldLine = new TextView(this);
        txtBoldLine.setText("Smarter. Faster. Better.");
        txtBoldLine.setTextColor(Color.WHITE);
        txtBoldLine.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.068f);
        txtBoldLine.setTypeface(Typeface.DEFAULT_BOLD);
        txtBoldLine.setIncludeFontPadding(false);
        taglineBlock.addView(txtBoldLine);

        TextView txtSubLine = new TextView(this);
        txtSubLine.setText("Elevate Learning with Senses.");
        txtSubLine.setTextColor(0xFFD4E6EA);
        txtSubLine.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.048f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = (int) (screenH * 0.014f);
        taglineBlock.addView(txtSubLine, subLp);

        // Lower Widget B (After 7 Days): Huge Clock + DayOfWeek + Date filling the red rectangle
        hugeClockWidget = new LinearLayout(this);
        hugeClockWidget.setOrientation(LinearLayout.VERTICAL);
        hugeClockWidget.setGravity(Gravity.BOTTOM | Gravity.START);
        FrameLayout.LayoutParams hcLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lowerWidgetContainer.addView(hugeClockWidget, hcLp);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.BOTTOM);

        txtHugeTime = new TextView(this);
        txtHugeTime.setTextColor(Color.WHITE);
        txtHugeTime.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.135f);
        txtHugeTime.setTypeface(Typeface.DEFAULT_BOLD);
        txtHugeTime.setIncludeFontPadding(false);
        timeRow.addView(txtHugeTime);

        txtHugeAmPm = new TextView(this);
        txtHugeAmPm.setTextColor(0xFF2EC4B6);
        txtHugeAmPm.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.044f);
        txtHugeAmPm.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams ampmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ampmLp.leftMargin = (int) (screenW * 0.012f);
        ampmLp.bottomMargin = (int) (screenH * 0.016f);
        timeRow.addView(txtHugeAmPm, ampmLp);

        hugeClockWidget.addView(timeRow);

        txtHugeDayDate = new TextView(this);
        txtHugeDayDate.setTextColor(0xFFD4E6EA);
        txtHugeDayDate.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.044f);
        LinearLayout.LayoutParams ddLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ddLp.topMargin = (int) (screenH * 0.008f);
        hugeClockWidget.addView(txtHugeDayDate, ddLp);

        // Subtle bottom-right sparkle anchor
        int sparkleSize = Math.max(28, (int) (screenH * 0.050f));
        ImageView sparkleIcon = new ImageView(this);
        sparkleIcon.setImageResource(R.drawable.ic_sparkle);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(sparkleSize, sparkleSize);
        spLp.leftMargin = (int) (screenW * 0.02f);
        footerRow.addView(sparkleIcon, spLp);

        frameRoot.addView(homeRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ============================================================
        // Layer 2: Fullscreen Black & White Focus-Style App Drawer
        // ============================================================
        buildFocusDrawerOverlay(frameRoot);

        setContentView(frameRoot);
    }

    private void buildFocusDrawerOverlay(FrameLayout frameRoot) {
        int padX = Math.max(32, (int) (screenW * 0.055f));
        int padY = Math.max(24, (int) (screenH * 0.040f));

        drawerOverlay = new LinearLayout(this);
        drawerOverlay.setOrientation(LinearLayout.VERTICAL);
        drawerOverlay.setBackgroundColor(Color.BLACK);
        drawerOverlay.setPadding(padX, padY, padX, padY);
        drawerOverlay.setVisibility(View.GONE);
        drawerOverlay.setClickable(true);
        drawerOverlay.setFocusable(true);

        // Minimal monochrome header row: Title on left + clean "Close" on right
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        txtDrawerHeader = new TextView(this);
        txtDrawerHeader.setText("All Apps");
        txtDrawerHeader.setTextColor(Color.WHITE);
        txtDrawerHeader.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.042f);
        txtDrawerHeader.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        topRow.addView(txtDrawerHeader, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnClose = new TextView(this);
        btnClose.setText("\u2715");
        btnClose.setTextColor(Color.WHITE);
        btnClose.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.040f);
        int closePad = Math.max(12, (int) (screenH * 0.015f));
        btnClose.setPadding(closePad * 2, closePad, closePad, closePad);
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawerOverlay();
            }
        });
        topRow.addView(btnClose);
        drawerOverlay.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Clean minimalist search field (white text on pure black)
        edtDrawerSearch = new EditText(this);
        edtDrawerSearch.setHint("Search apps...");
        edtDrawerSearch.setHintTextColor(0xFF777777);
        edtDrawerSearch.setTextColor(Color.WHITE);
        edtDrawerSearch.setBackgroundColor(Color.TRANSPARENT);
        edtDrawerSearch.setSingleLine(true);
        edtDrawerSearch.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.032f);
        int searchPadV = Math.max(10, (int) (screenH * 0.016f));
        edtDrawerSearch.setPadding(0, searchPadV, 0, searchPadV);
        edtDrawerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyDrawerFilter(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = (int) (screenH * 0.010f);
        drawerOverlay.addView(edtDrawerSearch, searchLp);

        // Subtle crisp 1px monochrome divider
        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 2);
        divLp.bottomMargin = (int) (screenH * 0.014f);
        drawerOverlay.addView(divider, divLp);

        // Focus-style pure black-and-white vertical ListView
        drawerListView = new ListView(this);
        drawerListView.setBackgroundColor(Color.BLACK);
        drawerListView.setCacheColorHint(Color.BLACK);
        drawerListView.setDivider(new ColorDrawable(0x18FFFFFF));
        drawerListView.setDividerHeight(1);
        drawerListView.setVerticalScrollBarEnabled(true);
        drawerListView.setFastScrollEnabled(true);

        drawerAdapter = new DrawerListAdapter();
        drawerListView.setAdapter(drawerAdapter);
        drawerListView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= filteredApps.size()) return;
                AppEntry chosen = filteredApps.get(position);
                int slot = drawerPickerSlotIndex;
                closeDrawerOverlay();
                if (slot >= 0) {
                    if (chosen.isClearOption) {
                        LauncherPrefs.setSlotPackage(LauncherActivity.this, slot, "");
                    } else {
                        LauncherPrefs.setSlotPackage(LauncherActivity.this, slot, chosen.packageName);
                    }
                    rebuildTiles();
                } else {
                    launchPackage(chosen.packageName);
                }
            }
        });

        drawerOverlay.addView(drawerListView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        frameRoot.addView(drawerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void openDrawerOverlay(int pickerSlotIndex) {
        drawerPickerSlotIndex = pickerSlotIndex;
        allLaunchableApps.clear();
        if (pickerSlotIndex >= 0) {
            txtDrawerHeader.setText("Choose App for Box " + (pickerSlotIndex + 1));
            allLaunchableApps.add(new AppEntry("Clear Box " + (pickerSlotIndex + 1), "", null, true));
        } else {
            txtDrawerHeader.setText("All Apps");
        }
        allLaunchableApps.addAll(queryLaunchableApps());
        edtDrawerSearch.setText("");
        applyDrawerFilter("");
        drawerOverlay.setVisibility(View.VISIBLE);
        drawerListView.setSelection(0);
    }

    private void closeDrawerOverlay() {
        hideKeyboard();
        if (drawerOverlay != null) {
            drawerOverlay.setVisibility(View.GONE);
        }
        drawerPickerSlotIndex = -1;
        enterImmersiveMode();
    }

    private boolean isDrawerOpen() {
        return drawerOverlay != null && drawerOverlay.getVisibility() == View.VISIBLE;
    }

    private void applyDrawerFilter(String query) {
        String q = query.trim().toLowerCase(Locale.US);
        filteredApps.clear();
        for (int i = 0; i < allLaunchableApps.size(); i++) {
            AppEntry e = allLaunchableApps.get(i);
            if (q.isEmpty() || e.isClearOption || e.label.toLowerCase(Locale.US).contains(q)) {
                filteredApps.add(e);
            }
        }
        if (drawerAdapter != null) {
            drawerAdapter.notifyDataSetChanged();
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && edtDrawerSearch != null) {
                imm.hideSoftInputFromWindow(edtDrawerSearch.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private final class DrawerListAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return filteredApps.size();
        }

        @Override
        public Object getItem(int position) {
            return filteredApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            TextView tv;
            if (convertView instanceof TextView) {
                tv = (TextView) convertView;
            } else {
                tv = new TextView(LauncherActivity.this);
                int padV = Math.max(16, (int) (screenH * 0.024f));
                int padH = Math.max(8, (int) (screenW * 0.008f));
                tv.setPadding(padH, padV, padH, padV);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.036f);
                tv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            }
            AppEntry entry = filteredApps.get(position);
            tv.setText(entry.label);
            tv.setTextColor(entry.isClearOption ? 0xFF999999 : Color.WHITE);
            return tv;
        }
    }

    private void rebuildTiles() {
        if (tilesContainer == null) return;
        tilesContainer.removeAllViews();
        PackageManager pm = getPackageManager();

        // Compute square-proportioned tile dimensions matching the yellow boxes (~34% of screen height)
        int tileHeight = (int) (screenH * 0.34f);
        int marginH = Math.max(8, (int) (screenW * 0.008f));
        int tilePad = Math.max(12, (int) (tileHeight * 0.08f));
        int iconPx = Math.max(56, (int) (tileHeight * 0.34f));
        float labelPx = Math.max(16f, tileHeight * 0.095f);

        for (int i = 0; i < LauncherPrefs.SLOT_COUNT; i++) {
            final int slotIndex = i;
            boolean isDrawerBox = (i == LauncherPrefs.APP_DRAWER_INDEX);

            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackgroundResource(R.drawable.bg_box_tile);
            tile.setPadding(tilePad, tilePad, tilePad, tilePad);
            tile.setClickable(true);
            tile.setFocusable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, tileHeight, 1f);
            lp.setMargins(i == 0 ? 0 : marginH, 0, i == LauncherPrefs.SLOT_COUNT - 1 ? 0 : marginH, 0);
            tile.setLayoutParams(lp);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);

            TextView tv = new TextView(this);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, labelPx);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvLp.topMargin = (int) (tileHeight * 0.075f);

            if (isDrawerBox) {
                iv.setImageResource(R.drawable.ic_app_drawer);
                tv.setText("App Drawer");
                tile.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));
                tile.addView(tv, tvLp);
                tile.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openDrawerOverlay(-1);
                    }
                });
            } else {
                String savedPkg = LauncherPrefs.getSlotPackage(this, slotIndex);
                final AppEntry resolved = resolveApp(pm, savedPkg);
                if (resolved != null && resolved.icon != null) {
                    iv.setImageDrawable(resolved.icon);
                } else {
                    iv.setImageResource(R.drawable.ic_launcher_fg);
                }
                tv.setText(resolved != null ? resolved.label : ("Box " + (slotIndex + 1)));

                tile.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));
                tile.addView(tv, tvLp);

                tile.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (resolved != null) {
                            launchPackage(resolved.packageName);
                        } else {
                            openDrawerOverlay(slotIndex);
                        }
                    }
                });

                tile.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        openDrawerOverlay(slotIndex);
                        return true;
                    }
                });
            }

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
            return new AppEntry(lbl.toString(), pkg, ic, false);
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
                out.add(new AppEntry(lbl, pkg, null, false));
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

    private void updateClockQuoteAndFooter() {
        long now = System.currentTimeMillis();
        Date nowDate = new Date(now);
        Calendar cal = Calendar.getInstance(IST);
        cal.setTimeInMillis(now);

        if (txtTopClock != null) {
            SimpleDateFormat topFmt = new SimpleDateFormat("EEE, dd MMM  |  hh:mm a 'IST'", Locale.US);
            topFmt.setTimeZone(IST);
            txtTopClock.setText(topFmt.format(nowDate));
        }
        if (txtQuote != null) {
            int dayOfYear = Math.max(0, cal.get(Calendar.DAY_OF_YEAR) - 1);
            txtQuote.setText(DAILY_LEARNING_QUOTES[dayOfYear % DAILY_LEARNING_QUOTES.length]);
        }

        long firstLaunchMs = LauncherPrefs.getOrInitFirstLaunchMs(this, now);
        boolean withinFirstWeek = (now - firstLaunchMs) <= FIRST_WEEK_MS;

        if (taglineBlock != null) {
            taglineBlock.setVisibility(withinFirstWeek ? View.VISIBLE : View.GONE);
        }
        if (hugeClockWidget != null) {
            hugeClockWidget.setVisibility(withinFirstWeek ? View.GONE : View.VISIBLE);
            if (!withinFirstWeek) {
                SimpleDateFormat timeFmt = new SimpleDateFormat("hh:mm", Locale.US);
                timeFmt.setTimeZone(IST);
                SimpleDateFormat ampmFmt = new SimpleDateFormat("a 'IST'", Locale.US);
                ampmFmt.setTimeZone(IST);
                SimpleDateFormat dayDateFmt = new SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US);
                dayDateFmt.setTimeZone(IST);

                if (txtHugeTime != null) txtHugeTime.setText(timeFmt.format(nowDate));
                if (txtHugeAmPm != null) txtHugeAmPm.setText(ampmFmt.format(nowDate));
                if (txtHugeDayDate != null) txtHugeDayDate.setText(dayDateFmt.format(nowDate));
            }
        }
    }

    private Button makePillButton(String label, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH * 0.022f);
        btn.setBackgroundResource(R.drawable.bg_pill_btn);
        int padH = Math.max(18, (int) (screenW * 0.016f));
        int padV = Math.max(8, (int) (screenH * 0.012f));
        btn.setPadding(padH, padV, padH, padV);
        btn.setOnClickListener(listener);
        return btn;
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
