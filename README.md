# newClassLauncher

Ultra-light landscape-locked 3-to-4 box home screen launcher (`com.classroom.litelauncher`) for the **Senses 75IP1000** board (Android 8.0 API 26, ~545 MB free RAM).

- **Landscape-first (`SCREEN_ORIENTATION_LANDSCAPE`)** with `CATEGORY_HOME` + `CATEGORY_DEFAULT` so it runs natively in landscape on the panel.
- **Cool solid slate-teal base (`#243B40`) + 6 slanted diagonal vector lines** (`res/drawable/bg_cool_diagonal.xml`) — 0 MB bitmap wallpaper RAM.
- **Configurable 3 or 4 boxes:** Toggle between `3 Boxes` and `4 Boxes` in the top bar; tap or long-press any box to pick any installed app on the board (saved across reboots).
- **Safe & reversible:** Installs side-by-side without modifying `S-write` or the stock launcher; switch launchers anytime via **Settings → Apps → Default apps → Home app**.
