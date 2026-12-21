package com.godot.game;

import android.content.Context;
import android.content.res.ColorStateList;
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
        // Hero 文案由 GamePage.updateHero() 在页面构建后写入，延迟到布局/文案就绪后再补充无本体引导
        heroCard.postDelayed(new Runnable() {
            @Override
            public void run() {
                fillHeroEmptyArea(context, heroCard, maintGrid);
            }
        }, 350);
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

        page.addView(toolsRow, matchWrap(context, 18));
        content.addView(page, matchWrap(context, 4));
        // 页面已挂到壳上，此时补齐顶部标题栏的状态栏内边距
        TabletUiHelper.padPageTopHeader(context, content, 4);
        centerDashboardInScrollViewport(context, content);
    }

    private static void centerDashboardInScrollViewport(Context context, LinearLayout content) {
        int hPad = content.getPaddingLeft();
        int rPad = content.getPaddingRight();
        content.setPadding(hPad, ExtraSettingsUi.dp(context, 12), rPad, ExtraSettingsUi.dp(context, 20));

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
        inner.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        inner.setPadding(
            ExtraSettingsUi.dp(context, 16),
            ExtraSettingsUi.dp(context, 16),
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 16)
        );
        tile.setMinimumHeight(ExtraSettingsUi.dp(context, 68));

        View labelView = inner.getChildAt(1);
        if (labelView instanceof TextView) {
            TextView tv = (TextView) labelView;
            tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            tv.setTextSize(14f);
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
        long lastWorkshopRefreshAt;

        void syncSources() {
            copyText(modsSourceValue, modsValue);
            copyText(modsSourceSub, modsSub);
            copyText(savesSourceValue, savesValue);
            copyText(savesSourceSub, savesSub);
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
            workshopValue.setTextColor(count > 0 ? 0xFFFFE082 : 0xB3FFFFFF);
            String subText = count > 0
                ? TabletUiHelper.tr(context, "个可更新 MOD", "個可更新 MOD", "update(s) available")
                : TabletUiHelper.tr(context, "已是最新", "已是最新", "Up to date");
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
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        inner.addView(leftCol, leftLp);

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
        sync.lastWorkshopRefreshAt = 0L;

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        panelLp.setMarginStart(ExtraSettingsUi.dp(context, 20));
        inner.addView(panel, panelLp);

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

    private static LinearLayout buildHeroStatsPanel(Context context, View modsSource, View savesSource) {
        LinearLayout panel = ExtraSettingsUi.vertical(context);
        panel.setPadding(
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 6),
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 6)
        );
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x1AFFFFFF);
        bg.setCornerRadius(ExtraSettingsUi.dp(context, 16));
        bg.setStroke(ExtraSettingsUi.dp(context, 1), 0x26FFFFFF);
        panel.setBackground(bg);
        panel.setTag("tablet_hero_stats");

        addStatRow(context, panel, TabletUiHelper.tr(context, "模组", "模組", "MODs"), "mods", modsSource);
        addStatRowDivider(context, panel);
        addStatRow(context, panel, TabletUiHelper.tr(context, "本地存档", "本機存檔", "Saves"), "saves", savesSource);
        addStatRowDivider(context, panel);
        addStatRow(context, panel, TabletUiHelper.tr(context, "工坊更新", "工坊更新", "Workshop"), "workshop", null);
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
        row.setPadding(
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 11),
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 11)
        );
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        panel.addView(row, rowLp);

        TextView labelView = ExtraSettingsUi.text(context, label, 11.5f, 0xB3FFFFFF, 0);
        labelView.setSingleLine(true);
        labelView.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 52),
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        labelLp.setMarginEnd(ExtraSettingsUi.dp(context, 8));
        row.addView(labelView, labelLp);

        TextView valueView = ExtraSettingsUi.text(context, "", 17.5f, 0xFFFFFFFF, 1);
        valueView.setSingleLine(true);
        valueView.setGravity(Gravity.CENTER_VERTICAL);
        valueView.setMinWidth(ExtraSettingsUi.dp(context, 62));
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        valueLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
        row.addView(valueView, valueLp);

        TextView subView = ExtraSettingsUi.text(context, "", 10.5f, 0xCCFFFFFF, 0);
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
        divider.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(context, 1)
        );
        panel.addView(divider, lp);
    }

    private static void fillHeroEmptyArea(Context context, View heroCard, View maintGrid) {
        if (!(heroCard instanceof ViewGroup) || !heroHasNoGame(heroCard)) {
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

        // 无游戏本体时：引导面板插到左栏版本信息与启动按钮之间，右侧统计保持纵向居中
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
        panel.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = ExtraSettingsUi.dp(context, 16);
        int vPad = ExtraSettingsUi.dp(context, 14);
        panel.setPadding(hPad, vPad, hPad, vPad);
        // 与 Hero 卡片同底色，仅用极淡的白色叠加区分层级，避免硬边框产生"外绿内黑"的割裂感
        GradientDrawable background = new GradientDrawable();
        background.setColor(0x0DFFFFFF);
        background.setCornerRadius(ExtraSettingsUi.dp(context, 16));
        panel.setBackground(background);

        TextView title = ExtraSettingsUi.sectionTitle(
            context,
            TabletUiHelper.tr(context, "三步开始游戏", "三步開始遊戲", "Get started in 3 steps")
        );
        panel.addView(title);

        TextView subtitle = ExtraSettingsUi.body(
            context,
            TabletUiHelper.tr(
                context,
                "还没有检测到游戏数据，导入你合法拥有的 PC 版游戏文件后即可启动（支持 ZIP / RAR / 7Z 等压缩包）。",
                "還沒有偵測到遊戲資料，匯入你合法擁有的 PC 版遊戲檔案後即可啟動（支援 ZIP / RAR / 7Z 等壓縮包）。",
                "No game data detected yet. Import your legally owned PC game files to start (ZIP / RAR / 7Z supported)."
            )
        );
        subtitle.setTextSize(12.5f);
        subtitle.setTextColor(ExtraSettingsUi.COLOR_MUTED);
        subtitle.setMaxLines(2);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ExtraSettingsUi.dp(context, 6);
        panel.addView(subtitle, subLp);

        panel.addView(buildStepRow(context, "1", TabletUiHelper.tr(
            context,
            "点击右侧「导入本体」，选择游戏压缩包",
            "點擊右側「匯入本體」，選擇遊戲壓縮包",
            "Tap \"Import game\" on the right and choose the game archive"
        ), true));
        panel.addView(buildStepRow(context, "2", TabletUiHelper.tr(
            context,
            "等待校验完成，启动器会自动配置运行环境",
            "等待校驗完成，啟動器會自動配置執行環境",
            "Wait for verification; the launcher configures everything automatically"
        ), false));
        panel.addView(buildStepRow(context, "3", TabletUiHelper.tr(
            context,
            "回到本页点击「启动游戏」即可开始",
            "回到本頁點擊「啟動遊戲」即可開始",
            "Return here and tap Launch to play"
        ), false));

        MaterialButton importButton = new MaterialButton(context);
        importButton.setText(TabletUiHelper.tr(
            context,
            "选择游戏压缩包",
            "選擇遊戲壓縮包",
            "Choose game archive"
        ));
        importButton.setTextSize(13f);
        importButton.setAllCaps(false);
        importButton.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY);
        importButton.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
        importButton.setCornerRadius(ExtraSettingsUi.dp(context, 20));
        importButton.setMinHeight(ExtraSettingsUi.dp(context, 38));
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performImportClick(maintGrid);
            }
        });
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonLp.topMargin = ExtraSettingsUi.dp(context, 10);
        panel.addView(importButton, buttonLp);

        return panel;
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
