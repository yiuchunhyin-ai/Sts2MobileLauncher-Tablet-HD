package com.godot.game;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;

public final class TabletGamePageLayout {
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

        // Left Column: Hero Card stretches to match right column height + Status Row flush at bottom
        TabletUiHelper.stretchCardToFill(heroCard, true);
        // Hero 文案由 GamePage.updateHero() 在页面构建后写入，延迟到布局/文案就绪后再填充空白区域
        heroCard.postDelayed(new Runnable() {
            @Override
            public void run() {
                fillHeroEmptyArea(context, heroCard, maintGrid);
            }
        }, 350);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        left.addView(heroCard, heroLp);

        if (statusRow instanceof LinearLayout) {
            LinearLayout sr = (LinearLayout) statusRow;
            int cardMinH = ExtraSettingsUi.dp(context, 132);
            for (int i = 0; i < sr.getChildCount(); i++) {
                View child = sr.getChildAt(i);
                child.setMinimumHeight(cardMinH);
                ViewGroup.LayoutParams clp = child.getLayoutParams();
                if (clp != null) {
                    clp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    child.setLayoutParams(clp);
                }
            }
        }
        left.addView(statusRow, matchWrap(context, 16));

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

        int spacerIndex = -1;
        int preferred = inner.getChildCount() - 2;
        if (preferred >= 0 && isWeightedSpacer(inner.getChildAt(preferred))) {
            spacerIndex = preferred;
        } else {
            for (int i = 0; i < inner.getChildCount(); i++) {
                if (isWeightedSpacer(inner.getChildAt(i))) {
                    spacerIndex = i;
                    break;
                }
            }
        }

        LinearLayout panel = buildGuidePanel(context, maintGrid);
        panel.setTag("tablet_hero_guide");
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        panelLp.topMargin = ExtraSettingsUi.dp(context, 10);
        panelLp.bottomMargin = ExtraSettingsUi.dp(context, 10);
        if (spacerIndex >= 0) {
            inner.removeViewAt(spacerIndex);
            inner.addView(panel, spacerIndex, panelLp);
        } else {
            inner.addView(panel, Math.max(1, inner.getChildCount() - 1), panelLp);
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
