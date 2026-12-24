package com.godot.game;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

public final class TabletGamePageLayout {
    private static final WeakHashMap<View, HeroStatsSync> HERO_STATS = new WeakHashMap<>();
    private static volatile Boolean sLastNoGame = null;
    // v1.5.4: 首页状态卡片按 profileId 缓存（重建/切换配置时不闪「加载中…」）
    private static final java.util.HashMap<String, String> CACHED_MODS_VAL = new java.util.HashMap<>();
    private static final java.util.HashMap<String, String> CACHED_SAVES_VAL = new java.util.HashMap<>();
    private static final java.util.HashMap<String, String> CACHED_SAVES_SUB = new java.util.HashMap<>();
    private static final String DEFAULT_PROFILE_KEY = "__default__";
    // 缓存右上角 Steam 胶囊文本，防止重建 GamePage 时由 "Steam" 异步跳变为 "登录 Steam" 导致左侧按钮位移误触
    private static volatile String sCachedSteamChipLabel = null;

    public static void cacheSteamChipLabel(CharSequence label) {
        if (label == null) {
            return;
        }
        String s = label.toString().trim();
        if (!s.isEmpty()) {
            sCachedSteamChipLabel = s;
        }
    }

    private static void applyCachedSteamChipLabel(Context context, View steamBtn) {
        if (context == null || !(steamBtn instanceof ViewGroup)) {
            return;
        }
        try {
            String target = sCachedSteamChipLabel;
            if (target == null || target.isEmpty()) {
                int loginId = context.getResources().getIdentifier("game_steam_login", "string", context.getPackageName());
                if (loginId != 0) {
                    target = context.getString(loginId);
                }
            }
            if (target == null || target.isEmpty()) {
                return;
            }
            ViewGroup vg = (ViewGroup) steamBtn;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof TextView) {
                    ((TextView) c).setText(target);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String profileKey(String profileId) {
        return (profileId == null || profileId.isEmpty()) ? DEFAULT_PROFILE_KEY : profileId;
    }

    public static void cacheModsValue(String profileId, CharSequence value) {
        if (value == null) {
            return;
        }
        String s = value.toString();
        if (s.isEmpty() || s.contains("加载中") || s.contains("載入中") || s.contains("Loading")) {
            return;
        }
        synchronized (CACHED_MODS_VAL) {
            CACHED_MODS_VAL.put(profileKey(profileId), s);
        }
    }

    public static void cacheSavesValue(String profileId, CharSequence value, CharSequence subtitle) {
        if (value == null) {
            return;
        }
        String s = value.toString();
        if (s.isEmpty() || s.contains("加载中") || s.contains("載入中") || s.contains("Loading")) {
            return;
        }
        String key = profileKey(profileId);
        synchronized (CACHED_SAVES_VAL) {
            CACHED_SAVES_VAL.put(key, s);
            CACHED_SAVES_SUB.put(key, subtitle != null ? subtitle.toString() : "");
        }
    }

    public static boolean applyCachedStatusIfPresent(
        String profileId,
        TextView modsVal,
        TextView savesVal,
        TextView savesSub
    ) {
        String key = profileKey(profileId);
        String mods;
        String saves;
        String sub;
        synchronized (CACHED_MODS_VAL) {
            mods = CACHED_MODS_VAL.get(key);
        }
        synchronized (CACHED_SAVES_VAL) {
            saves = CACHED_SAVES_VAL.get(key);
            sub = CACHED_SAVES_SUB.get(key);
        }
        if (mods == null || saves == null) {
            return false;
        }
        if (modsVal != null) {
            modsVal.setText(mods);
        }
        if (savesVal != null) {
            savesVal.setText(saves);
        }
        if (savesSub != null && sub != null) {
            savesSub.setText(sub);
        }
        return true;
    }

    private TabletGamePageLayout() {
    }

    /** 启动游戏卡片：纯色背景（移除渐变流光动画），与卡片内文字/按钮配色保持一致。 */
    public static GradientDrawable buildSolidHeroBackground(Context context) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setColor(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER);
        background.setCornerRadius(ExtraSettingsUi.dp(context, 24));
        return background;
    }

    public static void populateWide(
        Context context,
        LinearLayout content,
        View heroCard,
        View statusRow,
        TextView maintTitle,
        View maintGrid,
        TextView advTitle,
        View advGrid
    ) {
        // 方案B：启动卡片改为横向两栏（左侧版本信息+启动按钮，右侧纵向迷你统计），
        // 卡片按内容自适应高度；下方不再塞大块状态卡，工具区改为左右两栏并排。
        LinearLayout page = ExtraSettingsUi.vertical(context);
        page.setBaselineAligned(false);

        restructureHeroForWide(context, heroCard, statusRow);
        // 主题切换重建期间同步预插引导卡，消除 350ms 延迟弹卡跳变；常规冷启动也在首帧和 180ms 各复核一次
        if (TabletThemeManager.isThemeRecreating() && Boolean.TRUE.equals(sLastNoGame)) {
            fillHeroEmptyArea(context, heroCard, maintGrid, true);
        }
        heroCard.post(new Runnable() {
            @Override
            public void run() {
                fillHeroEmptyArea(context, heroCard, maintGrid, false);
            }
        });
        heroCard.postDelayed(new Runnable() {
            @Override
            public void run() {
                fillHeroEmptyArea(context, heroCard, maintGrid, false);
            }
        }, 180);
        installHeroGuideSelfHeal(context, heroCard, maintGrid);
        page.addView(heroCard, matchWrap(context, 0));
        if (statusRow != null) {
            statusRow.setVisibility(View.GONE);
        }

        // 工具区：游戏维护与高级工具左右并排，每个分区内部仍是 2x2 横向图标卡片
        restyleActionGridForLandscape(context, maintGrid);
        restyleActionGridForLandscape(context, advGrid);

        LinearLayout toolsRow = ExtraSettingsUi.horizontal(context);
        toolsRow.setGravity(Gravity.TOP);
        toolsRow.setBaselineAligned(false);
        LinearLayout maintCol = ExtraSettingsUi.vertical(context);
        LinearLayout advCol = ExtraSettingsUi.vertical(context);
        maintCol.addView(maintTitle, matchWrap(context, 0));
        maintCol.addView(maintGrid, matchWrap(context, 10));
        advCol.addView(advTitle, matchWrap(context, 0));
        advCol.addView(advGrid, matchWrap(context, 10));
        LinearLayout.LayoutParams maintLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toolsRow.addView(maintCol, maintLp);
        LinearLayout.LayoutParams advLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        advLp.setMarginStart(ExtraSettingsUi.dp(context, 20));
        toolsRow.addView(advCol, advLp);

        page.addView(toolsRow, matchWrap(context, 12));
        content.addView(page, matchWrap(context, 4));
        // 页面已挂到壳上，此时补齐顶部标题栏的状态栏内边距
        TabletUiHelper.padPageTopHeader(context, content, 4);
        centerDashboardInScrollViewport(context, content);
        fitDashboardToViewport(context, content, heroCard, maintGrid, advGrid);
    }

    /**
     * 首页一屏化：压缩 Hero 与工具区尺寸后，若内容仍高于 ScrollView 视口，
     * 再逐级收紧行距 / 磁贴高度；全部失败时保留滚动兜底。
     */
    private static void fitDashboardToViewport(
        Context context,
        LinearLayout content,
        View heroCard,
        View maintGrid,
        View advGrid
    ) {
        View scrollParent = null;
        ViewParent parent = content.getParent();
        if (parent instanceof FrameLayout && parent.getParent() instanceof View) {
            scrollParent = (View) parent.getParent();
        } else if (parent instanceof View) {
            scrollParent = (View) parent;
        }
        if (!(scrollParent instanceof ScrollView)) {
            return;
        }
        final ScrollView scrollView = (ScrollView) scrollParent;
        scrollView.setFillViewport(true);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content.post(new Runnable() {
            @Override
            public void run() {
                int viewport = scrollView.getHeight()
                    - scrollView.getPaddingTop()
                    - scrollView.getPaddingBottom();
                if (viewport <= 0) {
                    return;
                }
                int contentHeight = content.getHeight();
                if (contentHeight <= viewport) {
                    scrollView.setVerticalScrollBarEnabled(false);
                    return;
                }
                // 二级压缩：收紧磁贴高度与网格间距
                int tileMin = ExtraSettingsUi.dp(scrollView.getContext(), 52);
                shrinkTiles(maintGrid, tileMin);
                shrinkTiles(advGrid, tileMin);
                content.post(new Runnable() {
                    @Override
                    public void run() {
                        int secondHeight = content.getHeight();
                        if (secondHeight <= viewport) {
                            scrollView.setVerticalScrollBarEnabled(false);
                        }
                    }
                });
            }
        });
    }

    private static void shrinkTiles(View grid, int minHeight) {
        if (!(grid instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) grid;
        for (int r = 0; r < group.getChildCount(); r++) {
            View rowView = group.getChildAt(r);
            if (rowView instanceof ViewGroup) {
                ViewGroup row = (ViewGroup) rowView;
                for (int c = 0; c < row.getChildCount(); c++) {
                    View tile = row.getChildAt(c);
                    if (tile instanceof FrameLayout) {
                        tile.setMinimumHeight(minHeight);
                        if (tile.getLayoutParams() != null) {
                            tile.getLayoutParams().height = minHeight;
                            tile.requestLayout();
                        }
                    }
                }
            }
        }
    }

    /** 首页顶栏：标题下方显示版本号；竖屏保持两行（标题独占一行），横屏保持单行。 */
    public static void applyHomeTopBarLayout(Context context, LinearLayout bar, View title, View steamBtn) {
        if (context == null || bar == null || title == null) {
            return;
        }
        if ("tablet_home_topbar_ready".equals(bar.getTag())) {
            return;
        }
        ViewGroup titleParent = title.getParent() instanceof ViewGroup ? (ViewGroup) title.getParent() : null;
        int titleIndex = titleParent != null ? titleParent.indexOfChild(title) : -1;
        View titleBlock = buildVersionedTitle(context, title);

        if (ExtraSettingsUi.isWideLayout(context)) {
            // 横屏：原位替换标题为「标题 + 版本号」竖排块，保持原来的位置与权重
            if (titleParent == bar && titleIndex >= 0) {
                bar.addView(titleBlock, titleIndex, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                bar.addView(titleBlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            bar.setTag("tablet_home_topbar_ready");
            return;
        }

        View quickActions = bar.findViewWithTag("tablet_home_quick_actions");
        try {
            bar.removeAllViews();
            bar.setOrientation(LinearLayout.VERTICAL);
            bar.setGravity(Gravity.START);
            bar.setTag("tablet_home_topbar_ready");

            LinearLayout titleRow = ExtraSettingsUi.horizontal(context);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            titleRow.addView(titleBlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bar.addView(titleRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout actionRow = ExtraSettingsUi.horizontal(context);
            actionRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            actionRow.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
            if (quickActions != null) {
                actionRow.addView(quickActions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            if (steamBtn != null) {
                LinearLayout.LayoutParams steamLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                steamLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
                actionRow.addView(steamBtn, steamLp);
            }
            LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actionLp.topMargin = ExtraSettingsUi.dp(context, 6);
            bar.addView(actionRow, actionLp);
        } catch (Throwable ignored) {
        }
    }

    /** 把标题包进竖排块，并在下方补一行小字版本号。 */
    private static View buildVersionedTitle(Context context, View title) {
        if (title.getParent() instanceof ViewGroup) {
            ((ViewGroup) title.getParent()).removeView(title);
        }
        LinearLayout column = ExtraSettingsUi.vertical(context);
        column.setTag("tablet_home_title_col");
        if (title instanceof TextView) {
            TextView tv = (TextView) title;
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
        }
        column.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String version = readVersionName(context);
        if (!TextUtils.isEmpty(version)) {
            TextView versionView = ExtraSettingsUi.text(
                context,
                "v" + version,
                11.5f,
                ExtraSettingsUi.COLOR_MUTED,
                Typeface.NORMAL
            );
            versionView.setTag("tablet_home_version");
            LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vLp.topMargin = ExtraSettingsUi.dp(context, 2);
            column.addView(versionView, vLp);
        }
        return column;
    }

    private static String readVersionName(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "" : info.versionName.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 在首页右上角「登录 Steam」左侧补充轻量「检查更新」与「白天/深色切换」圆形图标按钮（由 GamePage.buildTopAppBar 直连）。 */
    public static void attachTopRightQuickActionsToHeader(final Context context, LinearLayout headerBar, View steamBtn) {
        if (context == null || headerBar == null || steamBtn == null || !(context instanceof GameSettingsActivity)) {
            return;
        }
        final GameSettingsActivity act = (GameSettingsActivity) context;
        try {
            if (headerBar.findViewWithTag("tablet_home_quick_actions") != null) {
                return;
            }
            int insertIdx = headerBar.indexOfChild(steamBtn);
            if (insertIdx < 0) {
                return;
            }
            // 重建首页瞬间同步恢复 Steam 胶囊宽度，彻底消除右上角按钮横向跳动误触
            applyCachedSteamChipLabel(context, steamBtn);
            LinearLayout bar = ExtraSettingsUi.horizontal(context);
            bar.setTag("tablet_home_quick_actions");
            bar.setGravity(Gravity.CENTER_VERTICAL);

            View updateBtn = makeTopIconButton(
                context,
                R.drawable.ic_sync_24,
                TabletUiHelper.tr(context, "检查更新", "檢查更新", "Check updates"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (TabletThemeManager.isThemeTransitioning()) {
                            return;
                        }
                        TabletHaptics.performClick(v);
                        act.requestManualUpdateCheck();
                    }
                }
            );
            bar.addView(updateBtn);

            boolean isDark = TabletThemeManager.isDark();
            View themeBtn = makeTopIconButtonWithDrawable(
                context,
                makeSunMoonDrawable(context, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, isDark),
                TabletUiHelper.tr(
                    context,
                    isDark ? "切换浅色模式" : "切换深色模式",
                    isDark ? "切換淺色模式" : "切換深色模式",
                    isDark ? "Switch to light mode" : "Switch to dark mode"
                ),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        TabletThemeManager.toggleLightDarkQuick(act, v);
                    }
                }
            );
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ExtraSettingsUi.dp(context, 36),
                ExtraSettingsUi.dp(context, 36)
            );
            tLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
            bar.addView(themeBtn, tLp);

            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            barLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
            headerBar.addView(bar, insertIdx, barLp);
        } catch (Throwable ignored) {
        }
    }

    private static View makeTopIconButtonWithDrawable(Context context, android.graphics.drawable.Drawable drawable, String desc, View.OnClickListener onClick) {
        FrameLayout box = new FrameLayout(context);
        int size = ExtraSettingsUi.dp(context, 36);
        box.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        bg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.panelBorderColor());
        box.setBackground(bg);
        TabletUiHelper.applyCircleRipple(box);
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(desc);
        android.widget.ImageView iv = new android.widget.ImageView(context);
        iv.setImageDrawable(drawable);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 18),
            ExtraSettingsUi.dp(context, 18),
            Gravity.CENTER
        );
        box.addView(iv, ivLp);
        box.setOnClickListener(onClick);
        return box;
    }

    /** 矢量太阳（暗色模式下提示切到浅色）/ 月亮（浅色模式下提示切到深色）图标。 */
    private static android.graphics.drawable.Drawable makeSunMoonDrawable(final Context context, final int color, final boolean sun) {
        return new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(android.graphics.Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float cx = b.exactCenterX();
                float cy = b.exactCenterY();
                float s = Math.min(b.width(), b.height());
                p.setColor(color);
                if (sun) {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(s * 0.095f);
                    p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    float r = s * 0.21f;
                    canvas.drawCircle(cx, cy, r, p);
                    float r1 = s * 0.34f;
                    float r2 = s * 0.44f;
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4.0;
                        float dx = (float) Math.cos(a);
                        float dy = (float) Math.sin(a);
                        canvas.drawLine(cx + dx * r1, cy + dy * r1, cx + dx * r2, cy + dy * r2, p);
                    }
                } else {
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    android.graphics.Path moon = new android.graphics.Path();
                    android.graphics.Path cut = new android.graphics.Path();
                    moon.addCircle(cx, cy, s * 0.36f, android.graphics.Path.Direction.CW);
                    cut.addCircle(cx + s * 0.16f, cy - s * 0.14f, s * 0.31f, android.graphics.Path.Direction.CW);
                    moon.op(cut, android.graphics.Path.Op.DIFFERENCE);
                    canvas.drawPath(moon, p);
                }
            }

            @Override
            public void setAlpha(int alpha) {
                p.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(android.graphics.ColorFilter cf) {
                p.setColorFilter(cf);
            }

            @Override
            @SuppressWarnings("deprecation")
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        };
    }

    private static View makeTopIconButton(Context context, int iconRes, String desc, View.OnClickListener onClick) {
        FrameLayout box = new FrameLayout(context);
        int size = ExtraSettingsUi.dp(context, 36);
        box.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        bg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.panelBorderColor());
        box.setBackground(bg);
        TabletUiHelper.applyCircleRipple(box);
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(desc);
        android.widget.ImageView iv = ExtraSettingsUi.icon(context, iconRes, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, 18);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 18),
            ExtraSettingsUi.dp(context, 18),
            Gravity.CENTER
        );
        box.addView(iv, ivLp);
        box.setOnClickListener(onClick);
        return box;
    }

    private static void centerDashboardInScrollViewport(Context context, LinearLayout content) {
        int hPad = content.getPaddingLeft();
        int rPad = content.getPaddingRight();
        content.setPadding(hPad, ExtraSettingsUi.dp(context, 8), rPad, ExtraSettingsUi.dp(context, 8));

        ViewParent parent = content.getParent();
        if (parent instanceof FrameLayout) {
            FrameLayout container = (FrameLayout) parent;
            ViewGroup.LayoutParams contentLp = content.getLayoutParams();
            if (contentLp instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) contentLp).gravity = Gravity.CENTER_VERTICAL;
                content.setLayoutParams(contentLp);
            }
            ViewParent grandParent = container.getParent();
            if (grandParent instanceof ScrollView) {
                ((ScrollView) grandParent).setFillViewport(true);
            }
        }
    }

    private static void restyleActionGridForLandscape(Context context, View gridView) {
        if (!(gridView instanceof ViewGroup)) {
            return;
        }
        ViewGroup grid = (ViewGroup) gridView;
        for (int r = 0; r < grid.getChildCount(); r++) {
            View rowView = grid.getChildAt(r);
            if (!(rowView instanceof ViewGroup)) {
                continue;
            }
            ViewGroup row = (ViewGroup) rowView;
            for (int c = 0; c < row.getChildCount(); c++) {
                View tile = row.getChildAt(c);
                if (tile instanceof FrameLayout) {
                    restyleSingleTile(context, (FrameLayout) tile);
                }
            }
        }
    }

    private static void restyleSingleTile(Context context, FrameLayout tile) {
        if (tile.getChildCount() == 0 || !(tile.getChildAt(0) instanceof LinearLayout)) {
            return;
        }
        LinearLayout inner = (LinearLayout) tile.getChildAt(0);
        if (inner.getChildCount() < 2) {
            return;
        }
        inner.setOrientation(LinearLayout.HORIZONTAL);
        // 图标靠左，文字在剩余空间内居中
        inner.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        inner.setPadding(
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 8),
            ExtraSettingsUi.dp(context, 10),
            ExtraSettingsUi.dp(context, 8)
        );
        ViewGroup.LayoutParams innerLp = inner.getLayoutParams();
        if (innerLp != null) {
            innerLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            innerLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            if (innerLp instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) innerLp).gravity = Gravity.CENTER;
            }
            inner.setLayoutParams(innerLp);
        }
        tile.setMinimumHeight(ExtraSettingsUi.dp(context, 56));

        View labelView = inner.getChildAt(1);
        if (labelView instanceof TextView) {
            TextView tv = (TextView) labelView;
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(13.5f);
            tv.setMaxLines(2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.topMargin = 0;
            lp.setMarginStart(ExtraSettingsUi.dp(context, 12));
            tv.setLayoutParams(lp);
        }
    }

    private static final class HeroStatsSync {
        Context context;
        TextView modsValue;
        TextView modsSub;
        TextView savesValue;
        TextView savesSub;
        TextView modsSourceValue;
        TextView modsSourceSub;
        TextView savesSourceValue;
        TextView savesSourceSub;
        TextView workshopValue;
        TextView workshopSub;
        TextView bodyValue;
        TextView bodySub;
        TextView compatValue;
        TextView compatSub;
        View heroCardRef;
        long lastWorkshopRefreshAt;

        void syncSources() {
            copyText(modsSourceValue, modsValue);
            copyText(modsSourceSub, modsSub);
            copyText(savesSourceValue, savesValue);
            copyText(savesSourceSub, savesSub);
            if (bodyValue != null && context != null) {
                boolean missing = heroCardRef != null && heroHasNoGame(heroCardRef);
                bodyValue.setText(missing ? TabletUiHelper.tr(context, "未导入", "未匯入", "Missing") : TabletUiHelper.tr(context, "已就绪", "已就緒", "Ready"));
                bodyValue.setTextColor(missing ? TabletThemeManager.heroTextWarning() : TabletThemeManager.heroTextPrimary());
                if (bodySub != null) {
                    bodySub.setText(TabletUiHelper.tr(context, "点击管理版本 ›", "點擊管理版本 ›", "Manage ›"));
                }
            }
            if (compatValue != null && context != null) {
                boolean hasCompat = hasAnyCompatPack(context);
                compatValue.setText(hasCompat ? TabletUiHelper.tr(context, "已安装", "已安裝", "Installed") : TabletUiHelper.tr(context, "未安装", "未安裝", "None"));
                compatValue.setTextColor(hasCompat ? TabletThemeManager.heroTextPrimary() : TabletThemeManager.heroTextSecondary());
                if (compatSub != null) {
                    compatSub.setText(TabletUiHelper.tr(context, "查看兼容包 ›", "檢視相容包 ›", "View ›"));
                }
            }
        }

        private static volatile long sCompatCheckedAt = 0L;
        private static volatile boolean sCompatInstalled = false;

        private static boolean hasAnyCompatPack(Context ctx) {
            long now = SystemClock.uptimeMillis();
            if (sCompatCheckedAt != 0L && now - sCompatCheckedAt < 5000L) {
                return sCompatInstalled;
            }
            boolean installed = queryCompatInstalled(ctx);
            sCompatInstalled = installed;
            sCompatCheckedAt = now;
            return installed;
        }

        /** 与版本管理页同一口径：优先走 CompatPackManager.listInstalledPacks()，回退到 manifest 目录扫描。 */
        private static boolean queryCompatInstalled(Context ctx) {
            if (ctx == null) {
                return false;
            }
            try {
                Object manager = Class.forName("com.godot.game.CompatPackManager")
                    .getConstructor(Context.class)
                    .newInstance(ctx);
                Object packs = manager.getClass().getMethod("listInstalledPacks").invoke(manager);
                if (packs instanceof java.util.List && !((java.util.List<?>) packs).isEmpty()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            try {
                java.io.File dir = new java.io.File(ctx.getFilesDir(), "compat_packs");
                java.io.File[] list = dir.listFiles();
                if (list != null) {
                    for (java.io.File child : list) {
                        if (child != null && child.isDirectory() && new java.io.File(child, "compat_manifest.json").isFile()) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return false;
        }

        void refreshWorkshop(boolean force) {
            if (context == null || workshopValue == null) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (!force && now - lastWorkshopRefreshAt < 3000L) {
                return;
            }
            lastWorkshopRefreshAt = now;
            int count = 0;
            try {
                count = WorkshopUpdateBlockStore.countUpdatableExcludingBlocked(context);
            } catch (Throwable ignored) {
            }
            String valueText = String.valueOf(count);
            if (!valueText.equals(String.valueOf(workshopValue.getText()))) {
                workshopValue.setText(valueText);
            }
            workshopValue.setTextColor(count > 0 ? TabletThemeManager.heroTextWarning() : TabletThemeManager.heroTextSecondary());
            String subText = count > 0
                ? TabletUiHelper.tr(context, "去更新 ›", "去更新 ›", "Update ›")
                : TabletUiHelper.tr(context, "已是最新 · 查看 ›", "已是最新 · 檢視 ›", "Up to date ›");
            workshopSub.setTextColor(count > 0 ? ExtraSettingsUi.COLOR_PRIMARY : TabletThemeManager.heroTextSecondary());
            if (!subText.equals(String.valueOf(workshopSub.getText()))) {
                workshopSub.setText(subText);
            }
        }

        void tick(boolean forceWorkshop) {
            syncSources();
            refreshWorkshop(forceWorkshop);
        }

        private static void copyText(TextView source, TextView target) {
            if (source == null || target == null) {
                return;
            }
            CharSequence text = source.getText();
            if (text == null) {
                text = "";
            }
            if (!text.toString().equals(target.getText() != null ? target.getText().toString() : "")) {
                target.setText(text);
            }
        }
    }

    private static void restructureHeroForWide(Context context, View heroCard, View statusRow) {
        if (!(heroCard instanceof ViewGroup)) {
            return;
        }
        ViewGroup cardGroup = (ViewGroup) heroCard;
        if (cardGroup.getChildCount() == 0 || !(cardGroup.getChildAt(0) instanceof LinearLayout)) {
            return;
        }
        LinearLayout inner = (LinearLayout) cardGroup.getChildAt(0);
        if ("tablet_hero_restructured".equals(inner.getTag())) {
            return;
        }

        List<View> originals = new ArrayList<>();
        for (int i = 0; i < inner.getChildCount(); i++) {
            View child = inner.getChildAt(i);
            if (isWeightedSpacer(child)) {
                continue;
            }
            originals.add(child);
        }
        inner.removeAllViews();
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setBaselineAligned(false);
        inner.setTag("tablet_hero_restructured");
        inner.setPadding(
            ExtraSettingsUi.dp(context, 16),
            ExtraSettingsUi.dp(context, 10),
            ExtraSettingsUi.dp(context, 16),
            ExtraSettingsUi.dp(context, 10)
        );

        // 左栏：版本标题 + 运行环境副标题 + 启动按钮
        LinearLayout leftCol = ExtraSettingsUi.vertical(context);
        leftCol.setTag("tablet_hero_left_col");
        leftCol.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < originals.size(); i++) {
            View child = originals.get(i);
            LinearLayout.LayoutParams lp;
            ViewGroup.LayoutParams orig = child.getLayoutParams();
            if (orig instanceof LinearLayout.LayoutParams) {
                lp = (LinearLayout.LayoutParams) orig;
            } else {
                lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            if (lp.height == 0) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            }
            lp.weight = 0f;
            child.setLayoutParams(lp);
            leftCol.addView(child);
        }
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f);
        inner.addView(leftCol, leftLp);
        compactHeroLeftColumn(context, leftCol);

        // 右栏：纵向三行迷你统计（模组 / 本地存档 / 工坊更新）
        ViewGroup sr = statusRow instanceof ViewGroup ? (ViewGroup) statusRow : null;
        View modsSource = sr != null && sr.getChildCount() > 0 ? sr.getChildAt(0) : null;
        View savesSource = sr != null && sr.getChildCount() > 1 ? sr.getChildAt(1) : null;
        TextView[] modsTexts = extractValueAndSubtitle(modsSource);
        TextView[] savesTexts = extractValueAndSubtitle(savesSource);

        final HeroStatsSync sync = new HeroStatsSync();
        sync.context = context;
        if (modsTexts != null) {
            sync.modsSourceValue = modsTexts[0];
            sync.modsSourceSub = modsTexts[1];
        }
        if (savesTexts != null) {
            sync.savesSourceValue = savesTexts[0];
            sync.savesSourceSub = savesTexts[1];
        }

        LinearLayout panel = buildHeroStatsPanel(context, modsSource, savesSource);
        sync.modsValue = (TextView) panel.findViewWithTag("tablet_hero_stat_mods_value");
        sync.modsSub = (TextView) panel.findViewWithTag("tablet_hero_stat_mods_sub");
        sync.savesValue = (TextView) panel.findViewWithTag("tablet_hero_stat_saves_value");
        sync.savesSub = (TextView) panel.findViewWithTag("tablet_hero_stat_saves_sub");
        sync.workshopValue = (TextView) panel.findViewWithTag("tablet_hero_stat_workshop_value");
        sync.workshopSub = (TextView) panel.findViewWithTag("tablet_hero_stat_workshop_sub");
        sync.bodyValue = (TextView) panel.findViewWithTag("tablet_hero_stat_body_value");
        sync.bodySub = (TextView) panel.findViewWithTag("tablet_hero_stat_body_sub");
        sync.compatValue = (TextView) panel.findViewWithTag("tablet_hero_stat_compat_value");
        sync.compatSub = (TextView) panel.findViewWithTag("tablet_hero_stat_compat_sub");
        sync.heroCardRef = heroCard;
        sync.lastWorkshopRefreshAt = 0L;

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        panelLp.setMarginStart(ExtraSettingsUi.dp(context, 20));
        inner.addView(panel, panelLp);
        installEqualHeightSync(inner, leftCol, panel);

        HERO_STATS.put(heroCard, sync);
        final View finalHeroCard = heroCard;
        final ViewTreeObserver.OnPreDrawListener preDraw = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                HeroStatsSync s = HERO_STATS.get(finalHeroCard);
                if (s != null) {
                    s.tick(false);
                }
                return true;
            }
        };
        heroCard.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                ViewTreeObserver vto = v.getViewTreeObserver();
                vto.removeOnPreDrawListener(preDraw);
                vto.addOnPreDrawListener(preDraw);
                HeroStatsSync s = HERO_STATS.get(finalHeroCard);
                if (s != null) {
                    s.lastWorkshopRefreshAt = 0L;
                    s.tick(true);
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                ViewTreeObserver vto = v.getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnPreDrawListener(preDraw);
                }
            }
        });
        if (heroCard.isAttachedToWindow()) {
            ViewTreeObserver vto = heroCard.getViewTreeObserver();
            vto.removeOnPreDrawListener(preDraw);
            vto.addOnPreDrawListener(preDraw);
        }
        sync.tick(true);
        // updateHero() 文案/数据在构建后异步写入，补一次强制同步
        heroCard.postDelayed(new Runnable() {
            @Override
            public void run() {
                HeroStatsSync s = HERO_STATS.get(finalHeroCard);
                if (s != null) {
                    s.tick(true);
                }
            }
        }, 350);
    }

    /** 压缩 Hero 左栏：版本标题 / 运行环境副标题 / 启动按钮，保证整卡高度可控。 */
    private static void compactHeroLeftColumn(Context context, LinearLayout leftCol) {
        if (leftCol == null) {
            return;
        }
        try {
            for (int i = 0; i < leftCol.getChildCount(); i++) {
                View child = leftCol.getChildAt(i);
                if (child instanceof TextView) {
                    TextView tv = (TextView) child;
                    if (tv.getTextSize() > 40f) {
                        tv.setTextSize(21f);
                    } else if (tv.getTextSize() > 20f) {
                        tv.setTextSize(12.5f);
                    }
                } else if (child instanceof MaterialButton) {
                    MaterialButton button = (MaterialButton) child;
                    button.setMinHeight(0);
                    button.setMinimumHeight(ExtraSettingsUi.dp(context, 44));
                    button.setPadding(
                        ExtraSettingsUi.dp(context, 16),
                        ExtraSettingsUi.dp(context, 8),
                        ExtraSettingsUi.dp(context, 16),
                        ExtraSettingsUi.dp(context, 8)
                    );
                    ViewGroup.LayoutParams lp = button.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams) {
                        ((LinearLayout.LayoutParams) lp).topMargin = ExtraSettingsUi.dp(context, 8);
                        button.setLayoutParams(lp);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void installEqualHeightSync(final View container, final View leftCol, final View rightPanel) {
        if (container == null || leftCol == null || rightPanel == null) {
            return;
        }
        final Runnable syncHeights = new Runnable() {
            @Override
            public void run() {
                try {
                    View guideCard = leftCol.findViewWithTag("tablet_guide_panel");
                    View targetLeft = guideCard != null ? guideCard : leftCol;
                    int lh = targetLeft.getMeasuredHeight();
                    int rh = rightPanel.getMeasuredHeight();
                    int maxH = Math.max(lh, rh);
                    if (maxH <= 0) {
                        return;
                    }
                    // 左右两张卡片顶/底边缘像素级对齐（仅当有独立引导面板时同步引导面板与右侧统计面板）
                    if (guideCard != null) {
                        if (guideCard.getMinimumHeight() != maxH) {
                            guideCard.setMinimumHeight(maxH);
                        }
                        if (rightPanel.getMinimumHeight() != maxH) {
                            rightPanel.setMinimumHeight(maxH);
                        }
                    } else if (rightPanel.getMinimumHeight() != rh) {
                        rightPanel.setMinimumHeight(rh);
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        container.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                syncHeights.run();
            }
        });
        container.post(syncHeights);
    }

    private static LinearLayout buildHeroStatsPanel(Context context, View modsSource, View savesSource) {
        LinearLayout panel = ExtraSettingsUi.vertical(context);
        panel.setPadding(
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 2)
        );
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TabletThemeManager.heroSubtlePanel());
        bg.setCornerRadius(ExtraSettingsUi.dp(context, 16));
        bg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.panelBorderColor());
        panel.setBackground(bg);
        panel.setTag("tablet_hero_stats");

        View bodyRow = addStatRow(context, panel, TabletUiHelper.tr(context, "游戏本体", "遊戲本體", "Game"), "body", null);
        bodyRow.setClickable(true);
        bodyRow.setFocusable(true);
        ExtraSettingsUi.applyRipple(bodyRow);
        bodyRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).openVersionsTab();
                }
            }
        });
        addStatRowDivider(context, panel);

        View compatRow = addStatRow(context, panel, TabletUiHelper.tr(context, "兼容包", "相容包", "Compat"), "compat", null);
        compatRow.setClickable(true);
        compatRow.setFocusable(true);
        ExtraSettingsUi.applyRipple(compatRow);
        compatRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).openVersionsTab();
                }
            }
        });
        addStatRowDivider(context, panel);

        addStatRow(context, panel, TabletUiHelper.tr(context, "模组", "模組", "MODs"), "mods", modsSource);
        addStatRowDivider(context, panel);
        addStatRow(context, panel, TabletUiHelper.tr(context, "本地存档", "本機存檔", "Saves"), "saves", savesSource);
        addStatRowDivider(context, panel);

        View wsRow = addStatRow(context, panel, TabletUiHelper.tr(context, "工坊更新", "工坊更新", "Workshop"), "workshop", null);
        wsRow.setClickable(true);
        wsRow.setFocusable(true);
        ExtraSettingsUi.applyRipple(wsRow);
        wsRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletWorkshopWorkspaceLayout.openWorkshopDownloadsFromMods(context);
            }
        });
        addStatRowDivider(context, panel);

        View steamRow = addStatRow(context, panel, TabletUiHelper.tr(context, "Steam 云", "Steam 雲", "Steam"), "steam", null);
        TextView steamVal = (TextView) steamRow.findViewWithTag("tablet_hero_stat_steam_value");
        TextView steamSub = (TextView) steamRow.findViewWithTag("tablet_hero_stat_steam_sub");
        steamRow.setClickable(true);
        steamRow.setFocusable(true);
        ExtraSettingsUi.applyRipple(steamRow);
        steamRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletSteamCloudEnhancer.showManagementDialog(context);
            }
        });
        TabletSteamCloudEnhancer.registerHeroStatRow(context, steamRow, steamVal, steamSub);
        return panel;
    }

    private static TextView[] extractValueAndSubtitle(View card) {
        if (card == null) {
            return null;
        }
        List<TextView> texts = new ArrayList<>();
        collectTextViews(card, texts);
        if (texts.size() < 2) {
            return null;
        }
        TextView value = null;
        TextView subtitle = null;
        float maxSize = -1f;
        float minSize = Float.MAX_VALUE;
        for (TextView tv : texts) {
            float size = tv.getTextSize();
            if (size > maxSize) {
                maxSize = size;
                value = tv;
            }
        }
        for (TextView tv : texts) {
            if (tv == value) {
                continue;
            }
            float size = tv.getTextSize();
            if (size < minSize) {
                minSize = size;
                subtitle = tv;
            }
        }
        if (value == null || subtitle == null) {
            return null;
        }
        return new TextView[]{value, subtitle};
    }

    private static void collectTextViews(View view, List<TextView> out) {
        if (view instanceof TextView) {
            out.add((TextView) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTextViews(group.getChildAt(i), out);
            }
        }
    }

    private static View addStatRow(
        Context context,
        LinearLayout panel,
        String label,
        String suffix,
        View clickSource
    ) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ExtraSettingsUi.dp(context, 32));
        row.setPadding(
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 2)
        );
        // 方案 A：6 行等权重平分右侧统计卡高度，彻底消除顶部/底部空白带
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        );
        panel.addView(row, rowLp);

        TextView labelView = ExtraSettingsUi.text(context, label, 12f, TabletThemeManager.heroTextSecondary(), 0);
        labelView.setSingleLine(true);
        labelView.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 54),
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        labelLp.setMarginEnd(ExtraSettingsUi.dp(context, 8));
        row.addView(labelView, labelLp);

        TextView valueView = ExtraSettingsUi.text(context, "", 14.5f, TabletThemeManager.heroTextPrimary(), 1);
        valueView.setSingleLine(true);
        valueView.setGravity(Gravity.CENTER_VERTICAL);
        valueView.setMinWidth(ExtraSettingsUi.dp(context, 62));
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        valueLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
        row.addView(valueView, valueLp);

        TextView subView = ExtraSettingsUi.text(context, "", 10.5f, TabletThemeManager.heroTextSecondary(), 0);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        subView.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(subView, subLp);

        valueView.setTag("tablet_hero_stat_" + suffix + "_value");
        subView.setTag("tablet_hero_stat_" + suffix + "_sub");

        if (clickSource != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(label);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    View src = clickSource;
                    if (src != null) {
                        src.performClick();
                    }
                }
            });
        }
        return row;
    }

    private static void addStatRowDivider(Context context, LinearLayout panel) {
        View divider = new View(context);
        divider.setBackgroundColor(TabletThemeManager.subtleDivider());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(context, 1)
        );
        panel.addView(divider, lp);
    }

    /**
     * 引导面板自愈：GamePage.bindHero 是异步 IO 回写文本，慢设备上会晚于 180ms，
     * 导致 fillHeroEmptyArea 错过插入时机（偶发引导整块消失）。这里跟随全局布局持续复核。
     */
    private static void installHeroGuideSelfHeal(final Context context, final View heroCard, final View maintGrid) {
        if (heroCard == null) {
            return;
        }
        final boolean[] queued = new boolean[1];
        final ViewTreeObserver.OnGlobalLayoutListener listener = new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (queued[0]) {
                    return;
                }
                queued[0] = true;
                heroCard.post(new Runnable() {
                    @Override
                    public void run() {
                        queued[0] = false;
                        fillHeroEmptyArea(context, heroCard, maintGrid, false);
                    }
                });
            }
        };
        heroCard.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                ViewTreeObserver vto = v.getViewTreeObserver();
                vto.removeOnGlobalLayoutListener(listener);
                vto.addOnGlobalLayoutListener(listener);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                ViewTreeObserver vto = v.getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnGlobalLayoutListener(listener);
                }
            }
        });
        if (heroCard.isAttachedToWindow()) {
            heroCard.getViewTreeObserver().addOnGlobalLayoutListener(listener);
        }
    }

    /** 引导面板存在时隐藏 Hero 原空态标题，避免「未检测到游戏本体」与引导标题重复。 */
    private static void setHeroEmptyTitleHidden(View root, boolean hidden) {
        if (root == null) {
            return;
        }
        if (root.getTag() != null && "tablet_hero_guide".equals(root.getTag())) {
            return;
        }
        if (hidden && root instanceof TextView) {
            CharSequence cs = ((TextView) root).getText();
            String text = cs == null ? "" : cs.toString();
            if (text.contains("未检测到游戏本体") || text.contains("未檢測到遊戲本體")
                || text.contains("需导入数据包") || text.contains("需匯入資料包")
                || text.contains("No game")) {
                root.setTag("tablet_hero_empty_title_hidden");
                root.setVisibility(View.GONE);
                // 原空态通常是「图标 + 文案列」的横排，隐藏整行，避免只留一个孤立图标
                ViewParent parent = root.getParent();
                if (parent instanceof ViewGroup && rowHasIcon((ViewGroup) parent)) {
                    ((View) parent).setTag("tablet_hero_empty_title_hidden");
                    ((View) parent).setVisibility(View.GONE);
                    return;
                }
                if (parent instanceof ViewGroup && parent.getParent() instanceof ViewGroup
                    && rowHasIcon((ViewGroup) parent.getParent())) {
                    View row = (View) parent.getParent();
                    row.setTag("tablet_hero_empty_title_hidden");
                    row.setVisibility(View.GONE);
                }
            }
            return;
        }
        if (!hidden && root.getTag() != null && "tablet_hero_empty_title_hidden".equals(root.getTag())) {
            root.setVisibility(View.VISIBLE);
            root.setTag(null);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                setHeroEmptyTitleHidden(group.getChildAt(i), hidden);
            }
        }
    }

    private static boolean rowHasIcon(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i) instanceof android.widget.ImageView) {
                return true;
            }
        }
        return false;
    }

    private static void fillHeroEmptyArea(Context context, View heroCard, View maintGrid, boolean forceCachedNoGame) {
        if (!(heroCard instanceof ViewGroup)) {
            return;
        }
        boolean noGame = forceCachedNoGame || heroHasNoGame(heroCard);
        if (!forceCachedNoGame) {
            // 仅在 Hero 文案已非「正在检查游戏本体」时更新缓存，防止误覆盖
            if (findText(heroCard, new String[]{"正在检查游戏本体", "Checking game"}) == null) {
                sLastNoGame = noGame;
            }
        }
        if (!noGame) {
            // 若预插过但实际已检测到本体，立即移除
            View stale = heroCard.findViewWithTag("tablet_hero_guide");
            if (stale != null && stale.getParent() instanceof ViewGroup && !forceCachedNoGame) {
                ((ViewGroup) stale.getParent()).removeView(stale);
            }
            setHeroEmptyTitleHidden(heroCard, false);
            return;
        }
        ViewGroup cardGroup = (ViewGroup) heroCard;
        if (cardGroup.getChildCount() == 0 || !(cardGroup.getChildAt(0) instanceof ViewGroup)) {
            return;
        }
        ViewGroup inner = (ViewGroup) cardGroup.getChildAt(0);
        View leftView = inner.findViewWithTag("tablet_hero_left_col");
        if (!(leftView instanceof LinearLayout)) {
            return;
        }
        LinearLayout leftCol = (LinearLayout) leftView;
        if (leftCol.findViewWithTag("tablet_hero_guide") != null) {
            return;
        }

        // 无游戏本体时：引导面板插到左栏版本信息与启动按钮之间，右侧 6 行统计自动等高平分铺满
        LinearLayout panel = buildGuidePanel(context, maintGrid);
        panel.setTag("tablet_hero_guide");
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        panelLp.topMargin = ExtraSettingsUi.dp(context, 12);
        panelLp.bottomMargin = ExtraSettingsUi.dp(context, 2);
        int insertIndex = Math.max(0, leftCol.getChildCount() - 1);
        leftCol.addView(panel, insertIndex, panelLp);
        setHeroEmptyTitleHidden(heroCard, true);
    }

    private static boolean isWeightedSpacer(View view) {
        if (view == null || view instanceof ViewGroup) {
            return false;
        }
        if (!"android.view.View".equals(view.getClass().getName())) {
            return false;
        }
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (!(lp instanceof LinearLayout.LayoutParams)) {
            return false;
        }
        LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
        return llp.weight > 0 && llp.height == 0 && llp.width <= 2;
    }

    private static boolean heroHasNoGame(View root) {
        return findText(root, new String[]{
            "未检测到游戏本体", "未檢測到遊戲本體", "需导入数据包", "需匯入資料包",
            "No game data", "No game detected", "game data not detected"
        }) != null;
    }

    private static TextView findText(View root, String[] needles) {
        if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null) {
                String value = text.toString();
                for (String needle : needles) {
                    if (value.contains(needle)) {
                        return (TextView) root;
                    }
                }
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), needles);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static LinearLayout buildGuidePanel(Context context, View maintGrid) {
        LinearLayout panel = ExtraSettingsUi.vertical(context);
        panel.setTag("tablet_guide_panel");
        panel.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = ExtraSettingsUi.dp(context, 16);
        int vPad = ExtraSettingsUi.dp(context, 12);
        panel.setPadding(hPad, vPad, hPad, vPad);
        GradientDrawable background = new GradientDrawable();
        background.setColor(TabletThemeManager.heroSubtlePanel());
        background.setCornerRadius(ExtraSettingsUi.dp(context, 16));
        background.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.panelBorderColor());
        panel.setBackground(background);

        boolean steamLoggedIn = false;
        try {
            steamLoggedIn = TabletSteamCloudEnhancer.isSteamSignedIn(context);
        } catch (Throwable ignored) {
        }

        // 顶部精简状态行 + 3 步紧凑引导（与右侧统计面板保持一致密度与视觉语言）
        TextView hint = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(
                context,
                steamLoggedIn ? "Steam 已登录 · 选择方式获取本体" : "尚未检测到游戏本体 · 选一种方式获取",
                steamLoggedIn ? "Steam 已登入 · 選擇方式取得本體" : "尚未偵測到遊戲本體 · 選一種方式取得",
                steamLoggedIn ? "Steam signed in · pick a source below" : "No game data yet · pick a source below"
            ),
            12f,
            TabletThemeManager.heroTextSecondary(),
            android.graphics.Typeface.BOLD
        );
        hint.setSingleLine(true);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.bottomMargin = ExtraSettingsUi.dp(context, 8);
        panel.addView(hint, hintLp);

        panel.addView(buildStepRow(context, "1", TabletUiHelper.tr(
            context,
            "点下方「Steam / 导入 / 网盘」获取本体",
            "點下方「Steam / 匯入 / 網盤」取得本體",
            "Pick Steam, Import, or Cloud below"
        ), true));
        panel.addView(buildStepRow(context, "2", TabletUiHelper.tr(
            context,
            "自动校验并配置运行环境",
            "自動校驗並配置執行環境",
            "Auto-verify & prepare runtime"
        ), false));
        panel.addView(buildStepRow(context, "3", TabletUiHelper.tr(
            context,
            "完成后直接点击「启动游戏」",
            "完成後直接點擊「啟動遊戲」",
            "Tap Launch when ready"
        ), false));

        // 3 个直达功能按钮：Steam / 导入 / 网盘（与版本页完全一致的真实操作）
        LinearLayout btnRow = ExtraSettingsUi.horizontal(context);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = ExtraSettingsUi.dp(context, 10);

        final boolean loggedInFinal = steamLoggedIn;
        MaterialButton steamBtn = makeGuideActionBtn(
            context,
            loggedInFinal ? TabletUiHelper.tr(context, "Steam ✓", "Steam ✓", "Steam ✓") : "Steam",
            R.drawable.ic_steam_24,
            true
        );
        steamBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).openSteamAccount();
                }
            }
        });

        MaterialButton importBtn = makeGuideActionBtn(
            context,
            TabletUiHelper.tr(context, "导入", "匯入", "Import"),
            R.drawable.ic_upload_file_24,
            false
        );
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).requestImportGamePayload();
                } else {
                    performImportClick(maintGrid);
                }
            }
        });

        MaterialButton cloudBtn = makeGuideActionBtn(
            context,
            TabletUiHelper.tr(context, "网盘", "網盤", "Cloud"),
            R.drawable.ic_ms_cloud_sync_24,
            false
        );
        cloudBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).openUrl("https://pan.quark.cn/s/9e8dcfd284cb");
                }
            }
        });

        int gap = ExtraSettingsUi.dp(context, 8);
        btnRow.addView(steamBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        iLp.setMarginStart(gap);
        btnRow.addView(importBtn, iLp);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginStart(gap);
        btnRow.addView(cloudBtn, cLp);
        panel.addView(btnRow, brLp);

        TextView versionsLink = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "查看已导入版本 / 兼容包 ›", "檢視已匯入版本 / 相容包 ›", "Manage versions & compat packs ›"),
            12f,
            ExtraSettingsUi.COLOR_PRIMARY,
            android.graphics.Typeface.BOLD
        );
        versionsLink.setGravity(Gravity.END);
        versionsLink.setPadding(ExtraSettingsUi.dp(context, 4), ExtraSettingsUi.dp(context, 8), ExtraSettingsUi.dp(context, 2), 0);
        versionsLink.setClickable(true);
        versionsLink.setFocusable(true);
        ExtraSettingsUi.applyRipple(versionsLink);
        versionsLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (context instanceof GameSettingsActivity) {
                    ((GameSettingsActivity) context).openVersionsTab();
                }
            }
        });
        panel.addView(versionsLink, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return panel;
    }

    private static MaterialButton makeGuideActionBtn(Context context, String text, int iconRes, boolean primary) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(text);
        btn.setTextSize(12.5f);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setMinHeight(ExtraSettingsUi.dp(context, 40));
        btn.setMinimumHeight(ExtraSettingsUi.dp(context, 40));
        btn.setPadding(ExtraSettingsUi.dp(context, 8), 0, ExtraSettingsUi.dp(context, 8), 0);
        btn.setCornerRadius(ExtraSettingsUi.dp(context, 14));
        btn.setIconResource(iconRes);
        btn.setIconSize(ExtraSettingsUi.dp(context, 16));
        btn.setIconPadding(ExtraSettingsUi.dp(context, 5));
        btn.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        if (primary) {
            btn.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY);
            btn.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_ON_PRIMARY));
            btn.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
            btn.setStrokeWidth(0);
        } else {
            btn.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            btn.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
            btn.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_SURFACE));
            btn.setStrokeColor(ColorStateList.valueOf(TabletThemeManager.panelBorderColor()));
            btn.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        }
        return btn;
    }

    /** 竖屏分支：若未检测到游戏本体，紧跟状态行插入同文案三步引导卡片。 */
    public static void appendPortraitNoGameGuideIfMissing(Context context, LinearLayout root) {
        if (context == null || root == null || ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        if (!heroHasNoGame(root)) {
            return;
        }
        com.google.android.material.card.MaterialCardView card = ExtraSettingsUi.card(context);
        LinearLayout panel = buildGuidePanel(context, root);
        card.addView(panel, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ExtraSettingsUi.dp(context, 14);
        root.addView(card, lp);
    }

    private static LinearLayout buildStepRow(Context context, String index, String text, boolean first) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!first) {
            rowLp.topMargin = ExtraSettingsUi.dp(context, 6);
        }
        row.setLayoutParams(rowLp);

        TextView badge = new TextView(context);
        badge.setText(index);
        badge.setTextSize(11f);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER);
        badge.setBackground(badgeBg);
        int size = ExtraSettingsUi.dp(context, 20);
        row.addView(badge, new LinearLayout.LayoutParams(size, size));

        TextView label = ExtraSettingsUi.body(context, text);
        label.setTextSize(12.5f);
        label.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        label.setMaxLines(2);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelLp.setMarginStart(ExtraSettingsUi.dp(context, 10));
        row.addView(label, labelLp);
        return row;
    }

    private static void performImportClick(View root) {
        if (root == null) {
            return;
        }
        TextView label = findText(root, new String[]{
            "导入本体", "匯入本體", "Import game", "Import body"
        });
        if (label == null) {
            return;
        }
        View target = label;
        while (target != null) {
            if (target.isClickable()) {
                target.performClick();
                return;
            }
            ViewParent parent = target.getParent();
            target = parent instanceof View ? (View) parent : null;
        }
    }

    /** 竖屏分支调用：在状态栏下方插入与横屏共享弹窗的紧凑 Steam 云存档与游玩时间卡片。 */
    public static void appendPortraitSteamRow(Context context, LinearLayout content) {
        if (context == null || content == null) {
            return;
        }
        View card = TabletSteamCloudEnhancer.buildPortraitSteamCard(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = ExtraSettingsUi.dp(context, 12);
        content.addView(card, lp);
    }

    private static LinearLayout.LayoutParams matchWrap(Context context, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topMarginDp > 0) {
            lp.topMargin = ExtraSettingsUi.dp(context, topMarginDp);
        }
        return lp;
    }
}
