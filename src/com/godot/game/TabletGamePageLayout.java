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
        LinearLayout columns = ExtraSettingsUi.horizontal(context);
        columns.setGravity(Gravity.TOP);
        columns.setBaselineAligned(false);

        LinearLayout left = ExtraSettingsUi.vertical(context);
        LinearLayout right = ExtraSettingsUi.vertical(context);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f);
        columns.addView(left, leftParams);

        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f);
        rightParams.setMarginStart(ExtraSettingsUi.dp(context, 20));
        columns.addView(right, rightParams);

        // 方案C：Hero 卡片占满左列；原「模组状态 / 本地存档」收进卡片内做三列迷你统计，
        // 中间空白由统计区填充，避免大块留白。
        TabletUiHelper.stretchCardToFill(heroCard, true);
        embedHeroStats(context, heroCard, statusRow);
        // Hero 文案由 GamePage.updateHero() 在页面构建后写入，延迟到布局/文案就绪后再填充空白区域
        heroCard.postDelayed(new Runnable() {
            @Override
            public void run() {
                fillHeroEmptyArea(context, heroCard, maintGrid);
            }
        }, 350);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        left.addView(heroCard, heroLp);
        if (statusRow != null) {
            statusRow.setVisibility(View.GONE);
        }

        // Right Column: Reformat ActionItemView tiles to horizontal icon+label cards for zero-scroll tablet fit
        restyleActionGridForLandscape(context, maintGrid);
        restyleActionGridForLandscape(context, advGrid);

        right.addView(maintTitle, matchWrap(context, 0));
        right.addView(maintGrid, matchWrap(context, 10));
        right.addView(advTitle, matchWrap(context, 18));
        right.addView(advGrid, matchWrap(context, 10));

        content.addView(columns, matchWrap(context, 4));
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

    private static void embedHeroStats(Context context, View heroCard, View statusRow) {
        if (!(heroCard instanceof ViewGroup) || !(statusRow instanceof ViewGroup)) {
            return;
        }
        ViewGroup cardGroup = (ViewGroup) heroCard;
        if (cardGroup.getChildCount() == 0 || !(cardGroup.getChildAt(0) instanceof LinearLayout)) {
            return;
        }
        LinearLayout inner = (LinearLayout) cardGroup.getChildAt(0);
        for (int i = 0; i < inner.getChildCount(); i++) {
            if ("tablet_hero_stats".equals(inner.getChildAt(i).getTag())) {
                return;
            }
        }
        int spacerIndex = -1;
        for (int i = 0; i < inner.getChildCount(); i++) {
            if (isWeightedSpacer(inner.getChildAt(i))) {
                spacerIndex = i;
                break;
            }
        }

        ViewGroup sr = (ViewGroup) statusRow;
        View modsSource = sr.getChildCount() > 0 ? sr.getChildAt(0) : null;
        View savesSource = sr.getChildCount() > 1 ? sr.getChildAt(1) : null;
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

        LinearLayout panel = ExtraSettingsUi.horizontal(context);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(
            ExtraSettingsUi.dp(context, 4),
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 4),
            ExtraSettingsUi.dp(context, 12)
        );
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x1AFFFFFF);
        bg.setCornerRadius(ExtraSettingsUi.dp(context, 18));
        bg.setStroke(ExtraSettingsUi.dp(context, 1), 0x26FFFFFF);
        panel.setBackground(bg);
        panel.setTag("tablet_hero_stats");

        addStatColumn(context, panel, TabletUiHelper.tr(context, "模组", "模組", "MODs"),
            sync, sync.modsSourceValue != null ? sync.modsSourceValue : null,
            sync.modsSourceSub != null ? sync.modsSourceSub : null, modsSource, 0);
        addStatDivider(context, panel);
        addStatColumn(context, panel, TabletUiHelper.tr(context, "本地存档", "本機存檔", "Saves"),
            sync, sync.savesSourceValue != null ? sync.savesSourceValue : null,
            sync.savesSourceSub != null ? sync.savesSourceSub : null, savesSource, 1);
        addStatDivider(context, panel);
        addStatColumn(context, panel, TabletUiHelper.tr(context, "工坊更新", "工坊更新", "Workshop"),
            sync, null, null, null, 2);

        sync.modsValue = (TextView) panel.findViewWithTag("tablet_hero_stat_mods_value");
        sync.modsSub = (TextView) panel.findViewWithTag("tablet_hero_stat_mods_sub");
        sync.savesValue = (TextView) panel.findViewWithTag("tablet_hero_stat_saves_value");
        sync.savesSub = (TextView) panel.findViewWithTag("tablet_hero_stat_saves_sub");
        sync.workshopValue = (TextView) panel.findViewWithTag("tablet_hero_stat_workshop_value");
        sync.workshopSub = (TextView) panel.findViewWithTag("tablet_hero_stat_workshop_sub");
        sync.lastWorkshopRefreshAt = 0L;

        // 有版本信息时：迷你统计条居中悬在版本信息与启动按钮之间（上下等分留白），
        // 用紧凑信息条替代原来的大块空白，而不是撑成一整块半透明大卡片。
        int insertAt = spacerIndex >= 0 ? spacerIndex : Math.max(1, inner.getChildCount() - 1);
        if (spacerIndex >= 0) {
            inner.removeViewAt(spacerIndex);
        }
        View topSpace = new View(context);
        topSpace.setTag("tablet_hero_stats_spacer");
        inner.addView(topSpace, insertAt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        panelLp.topMargin = ExtraSettingsUi.dp(context, 10);
        panelLp.bottomMargin = ExtraSettingsUi.dp(context, 10);
        inner.addView(panel, insertAt + 1, panelLp);
        View bottomSpace = new View(context);
        bottomSpace.setTag("tablet_hero_stats_spacer");
        inner.addView(bottomSpace, insertAt + 2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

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

    private static void addStatColumn(
        Context context,
        LinearLayout panel,
        String label,
        HeroStatsSync sync,
        TextView sourceValue,
        TextView sourceSub,
        View clickSource,
        int index
    ) {
        LinearLayout col = ExtraSettingsUi.vertical(context);
        col.setGravity(Gravity.CENTER);
        col.setPadding(
            ExtraSettingsUi.dp(context, 6),
            ExtraSettingsUi.dp(context, 2),
            ExtraSettingsUi.dp(context, 6),
            ExtraSettingsUi.dp(context, 2)
        );
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        panel.addView(col, colLp);

        TextView labelView = ExtraSettingsUi.text(context, label, 11.5f, 0xB3FFFFFF, 0);
        labelView.setSingleLine(true);
        labelView.setGravity(Gravity.CENTER);
        col.addView(labelView);

        TextView valueView = ExtraSettingsUi.text(context, "", 21f, 0xFFFFFFFF, 1);
        valueView.setSingleLine(true);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        valueView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        valueLp.topMargin = ExtraSettingsUi.dp(context, 4);
        col.addView(valueView, valueLp);

        TextView subView = ExtraSettingsUi.text(context, "", 11f, 0xCCFFFFFF, 0);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        subView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = ExtraSettingsUi.dp(context, 2);
        col.addView(subView, subLp);

        String suffix;
        if (index == 0) {
            suffix = "mods";
        } else if (index == 1) {
            suffix = "saves";
        } else {
            suffix = "workshop";
        }
        valueView.setTag("tablet_hero_stat_" + suffix + "_value");
        subView.setTag("tablet_hero_stat_" + suffix + "_sub");

        if (clickSource != null) {
            col.setClickable(true);
            col.setFocusable(true);
            col.setContentDescription(label);
            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    View src = clickSource;
                    if (src != null && src.isClickable()) {
                        src.performClick();
                    } else if (src != null) {
                        src.performClick();
                    }
                }
            });
        }
    }

    private static void addStatDivider(Context context, LinearLayout panel) {
        View divider = new View(context);
        divider.setBackgroundColor(0x26FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 1),
            ExtraSettingsUi.dp(context, 44)
        );
        panel.addView(divider, lp);
    }

    private static void fillHeroEmptyArea(Context context, View heroCard, View maintGrid) {
        if (!(heroCard instanceof ViewGroup) || !heroHasNoGame(heroCard)) {
            return;
        }
        ViewGroup cardGroup = (ViewGroup) heroCard;
        if (cardGroup.getChildCount() == 0 || !(cardGroup.getChildAt(0) instanceof LinearLayout)) {
            return;
        }
        LinearLayout inner = (LinearLayout) cardGroup.getChildAt(0);
        for (int i = 0; i < inner.getChildCount(); i++) {
            if ("tablet_hero_guide".equals(inner.getChildAt(i).getTag())) {
                return;
            }
        }

        int statsIndex = -1;
        int spacerIndex = -1;
        for (int i = 0; i < inner.getChildCount(); i++) {
            View child = inner.getChildAt(i);
            if ("tablet_hero_stats".equals(child.getTag())) {
                statsIndex = i;
            } else if (isWeightedSpacer(child) && spacerIndex < 0) {
                spacerIndex = i;
            }
        }

        // 无游戏数据时：引导面板占满中部，三列迷你统计紧凑贴在启动按钮上方；
        // 清掉统计条上下的等分留白 spacer，避免和引导面板抢高度。
        LinearLayout panel = buildGuidePanel(context, maintGrid);
        panel.setTag("tablet_hero_guide");
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        panelLp.topMargin = ExtraSettingsUi.dp(context, 10);
        panelLp.bottomMargin = ExtraSettingsUi.dp(context, 10);
        int insertIndex = spacerIndex >= 0 ? spacerIndex : (statsIndex >= 0 ? statsIndex : Math.max(1, inner.getChildCount() - 1));
        inner.addView(panel, insertIndex, panelLp);
        for (int i = inner.getChildCount() - 1; i >= 0; i--) {
            View child = inner.getChildAt(i);
            if (child != panel && isWeightedSpacer(child)) {
                inner.removeViewAt(i);
            }
        }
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

    private static LinearLayout.LayoutParams matchWrap(Context context, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topMarginDp > 0) {
            lp.topMargin = ExtraSettingsUi.dp(context, topMarginDp);
        }
        return lp;
    }
}
