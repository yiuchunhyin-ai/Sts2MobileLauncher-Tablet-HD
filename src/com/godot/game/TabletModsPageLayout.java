package com.godot.game;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

public final class TabletModsPageLayout {
    private TabletModsPageLayout() {
    }

    public static void applyWideHeader(Context context, LinearLayout column, View topBarView, View compactActionsView) {
        if (!(topBarView instanceof ViewGroup) || !(compactActionsView instanceof ViewGroup)) {
            return;
        }
        List<View> topChildren = TabletUiHelper.extractChildren((ViewGroup) topBarView);
        List<View> compactChildren = TabletUiHelper.extractChildren((ViewGroup) compactActionsView);

        column.removeView(topBarView);
        column.removeView(compactActionsView);

        LinearLayout wideHeader = ExtraSettingsUi.vertical(context);
        wideHeader.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);
        int hPad = ExtraSettingsUi.dp(context, 24);
        // 顶部内边距 = 状态栏高度 + 14dp（该构建下 WindowInsets 监听不下发，直接按资源值补齐）
        wideHeader.setPadding(hPad, 0, hPad, ExtraSettingsUi.dp(context, 10));
        TabletUiHelper.ensureTopInset(context, wideHeader, 14);

        // Tier 1: Title + Warning Chip (left) | Inline Search Bar (center) | Master Switch Pill (far right)
        LinearLayout tier1 = ExtraSettingsUi.horizontal(context);
        tier1.setGravity(Gravity.CENTER_VERTICAL);

        if (!topChildren.isEmpty()) {
            View titleCluster = topChildren.get(0);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
            tier1.addView(titleCluster, titleLp);
        }

        if (!compactChildren.isEmpty()) {
            View searchBar = compactChildren.get(0);
            LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(context, 42), 1f);
            searchLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
            tier1.addView(searchBar, searchLp);
        } else {
            tier1.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
        }

        if (topChildren.size() > 1) {
            LinearLayout switchPill = buildMasterSwitchPill(context, topChildren.subList(1, topChildren.size()), 14f);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ExtraSettingsUi.dp(context, 42)
            );
            tier1.addView(switchPill, pillLp);
        }
        wideHeader.addView(tier1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Tier 2: Action Toolbar (uniform gaps + subtle group divider, never leaving an awkward mid-row hole)
        List<View> buttons = new ArrayList<>();
        if (compactChildren.size() >= 2 && compactChildren.get(1) instanceof HorizontalScrollView) {
            HorizontalScrollView hsv = (HorizontalScrollView) compactChildren.get(1);
            if (hsv.getChildCount() > 0 && hsv.getChildAt(0) instanceof ViewGroup) {
                List<View> rawChips = TabletUiHelper.extractChildren((ViewGroup) hsv.getChildAt(0));
                for (View v : rawChips) {
                    if (v instanceof MaterialButton) {
                        MaterialButton btn = (MaterialButton) v;
                        btn.setTextSize(13f);
                        btn.setPadding(ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 6), ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 6));
                        buttons.add(btn);
                    }
                }
            }
        }

        if (!buttons.isEmpty()) {
            LinearLayout tier2Row = ExtraSettingsUi.horizontal(context);
            tier2Row.setGravity(Gravity.CENTER_VERTICAL);
            int widthDp = context.getResources().getConfiguration().screenWidthDp;
            int gapDp = widthDp >= 900 ? 10 : 8;

            for (int i = 0; i < buttons.size(); i++) {
                if (i == 2 && buttons.size() >= 7) {
                    addBtnGap(context, tier2Row, gapDp);
                    View vDiv = new View(context);
                    vDiv.setBackgroundColor(Color.rgb(53, 61, 59));
                    tier2Row.addView(vDiv, new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, 1), ExtraSettingsUi.dp(context, 20)));
                    addBtnGap(context, tier2Row, gapDp);
                } else if (i > 0) {
                    addBtnGap(context, tier2Row, gapDp);
                }
                tier2Row.addView(buttons.get(i));
            }

            HorizontalScrollView scroll = new HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setFillViewport(true);
            scroll.addView(tier2Row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams t2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            t2Lp.topMargin = ExtraSettingsUi.dp(context, 10);
            wideHeader.addView(scroll, t2Lp);
        }

        if (compactChildren.size() >= 3) {
            View divider = compactChildren.get(2);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(context, 1));
            divLp.topMargin = ExtraSettingsUi.dp(context, 10);
            wideHeader.addView(divider, divLp);
        }

        column.addView(wideHeader, 0);
    }

    public static void stylePortraitTopBar(Context context, View topBarView) {
        if (!(topBarView instanceof LinearLayout)) {
            return;
        }
        LinearLayout topBar = (LinearLayout) topBarView;
        List<View> children = TabletUiHelper.extractChildren(topBar);
        if (children.isEmpty()) {
            return;
        }
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        View titleCluster = children.get(0);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        topBar.addView(titleCluster, titleLp);

        if (children.size() > 1) {
            LinearLayout switchPill = buildMasterSwitchPill(context, children.subList(1, children.size()), 13.5f);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ExtraSettingsUi.dp(context, 40)
            );
            topBar.addView(switchPill, pillLp);
        }
    }

    private static LinearLayout buildMasterSwitchPill(Context context, List<View> switchChildren, float textSp) {
        LinearLayout switchPill = ExtraSettingsUi.horizontal(context);
        switchPill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        pillBg.setCornerRadius(ExtraSettingsUi.dp(context, 999));
        pillBg.setStroke(ExtraSettingsUi.dp(context, 1), Color.rgb(58, 67, 64));
        switchPill.setBackground(pillBg);
        switchPill.setPadding(
            ExtraSettingsUi.dp(context, 14),
            0,
            ExtraSettingsUi.dp(context, 10),
            0
        );

        CompoundButton foundSwitch = null;
        for (int i = 0; i < switchChildren.size(); i++) {
            View child = switchChildren.get(i);
            LinearLayout.LayoutParams childLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (child instanceof CompoundButton) {
                foundSwitch = (CompoundButton) child;
                child.setScaleX(0.95f);
                child.setScaleY(0.95f);
                child.setPadding(0, 0, 0, 0);
            } else if (child instanceof TextView) {
                ((TextView) child).setTextSize(textSp);
                childLp.setMarginEnd(ExtraSettingsUi.dp(context, 8));
            }
            switchPill.addView(child, childLp);
        }

        if (foundSwitch != null) {
            final CompoundButton toggleTarget = foundSwitch;
            switchPill.setClickable(true);
            switchPill.setFocusable(true);
            switchPill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleTarget.toggle();
                }
            });
        }
        return switchPill;
    }

    /** 竖屏模组页：把「允许加载 MOD」标签与开关包成与横屏一致的胶囊。 */
    public static void wrapPortraitSwitchPill(LinearLayout row, View label, View switchView) {
        if (row == null || label == null || switchView == null) {
            return;
        }
        Context context = row.getContext();
        if (ExtraSettingsUi.isWideLayout(context) || row.findViewWithTag("tablet_switch_pill") != null) {
            return;
        }
        row.removeView(label);
        row.removeView(switchView);
        LinearLayout pill = buildMasterSwitchPill(context, java.util.Arrays.asList(label, switchView), 14f);
        pill.setTag("tablet_switch_pill");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ExtraSettingsUi.dp(context, 42)
        );
        row.addView(pill, lp);
    }

    public static void configureWideRecyclerView(Context context, RecyclerView recyclerView, ModsPage page) {
        int spanCount = 2;
        GridLayoutManager glm = new GridLayoutManager(context, spanCount);
        glm.setSpanSizeLookup(new ModsPage.ModSpanSizeLookup(page, spanCount));
        recyclerView.setLayoutManager(glm);

        int hPad = ExtraSettingsUi.dp(context, 24);
        int topPad = ExtraSettingsUi.dp(context, 10);
        int botPad = ExtraSettingsUi.dp(context, 96);
        recyclerView.setPadding(hPad, topPad, hPad, botPad);
        recyclerView.addItemDecoration(new GridSpacingItemDecoration(ExtraSettingsUi.dp(context, 12.0f)));
    }

    public static FrameLayout.LayoutParams buildWideBottomPanelParams(Context context) {
        int widthPx = context.getResources().getDisplayMetrics().widthPixels;
        int panelWidth = Math.min(widthPx - ExtraSettingsUi.dp(context, 144), ExtraSettingsUi.dp(context, 680));
        if (panelWidth < ExtraSettingsUi.dp(context, 360)) {
            panelWidth = ViewGroup.LayoutParams.MATCH_PARENT;
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int hMargin = ExtraSettingsUi.dp(context, 24);
        int bMargin = ExtraSettingsUi.dp(context, 14);
        params.setMargins(hMargin, 0, hMargin, bMargin);
        return params;
    }

    private static void addBtnGap(Context context, LinearLayout row, int dp) {
        row.addView(new View(context), new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, dp), 1));
    }
}
