package com.godot.game;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import java.util.ArrayList;
import java.util.List;

public final class TabletVersionManagerLayout {
    private static final int TAG_SELECTABLE = 0x5354564d;
    private static final int TAG_ACTIVE = 0x53545653;

    private TabletVersionManagerLayout() {
    }

    public static final class WideShellRefs {
        public final View root;
        public final LinearLayout headerTabsSlot;
        public final LinearLayout masterList;
        public final LinearLayout detailPane;

        WideShellRefs(View root, LinearLayout headerTabsSlot, LinearLayout masterList, LinearLayout detailPane) {
            this.root = root;
            this.headerTabsSlot = headerTabsSlot;
            this.masterList = masterList;
            this.detailPane = detailPane;
        }
    }

    public static WideShellRefs buildWideShell(Context context, LinearLayout masterList) {
        LinearLayout outer = ExtraSettingsUi.vertical(context);
        outer.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);

        int hPad = ExtraSettingsUi.pageHorizontalPadding(context);

        // Compact header: 标题一行 + 切换栏独占整行（避免三个切换被挤在右上角）
        LinearLayout headerWrapper = ExtraSettingsUi.vertical(context);
        headerWrapper.setPadding(hPad, 0, hPad, ExtraSettingsUi.dp(context, 10));
        TabletUiHelper.ensureTopInset(context, headerWrapper, 12);

        LinearLayout headerRow = ExtraSettingsUi.horizontal(context);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = ExtraSettingsUi.title(context, R.string.tab_versions);
        title.setTextSize(24f);
        headerRow.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        headerRow.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
        headerWrapper.addView(headerRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout headerTabsSlot = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams tabsSlotLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabsSlotLp.topMargin = ExtraSettingsUi.dp(context, 12);
        headerWrapper.addView(headerTabsSlot, tabsSlotLp);
        outer.addView(headerWrapper, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Dual-pane split body (Equal-Height Master Card 43% | Detail Card 57%)
        LinearLayout splitBody = ExtraSettingsUi.horizontal(context);
        splitBody.setBaselineAligned(false);
        splitBody.setGravity(Gravity.TOP);
        splitBody.setPadding(hPad, ExtraSettingsUi.dp(context, 2), hPad, ExtraSettingsUi.dp(context, 18));

        // Left Master Card + internal ScrollView
        MaterialCardView masterCard = ExtraSettingsUi.card(context);
        masterCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
        masterCard.setStrokeColor(TabletThemeManager.subtleStroke());
        masterCard.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        masterCard.setRadius(ExtraSettingsUi.dp(context, 20));

        ScrollView masterScroll = new ScrollView(context);
        masterScroll.setFillViewport(true);
        masterScroll.setClipToPadding(false);
        int mPad = ExtraSettingsUi.dp(context, 16);
        masterList.setPadding(mPad, mPad, mPad, mPad);
        masterScroll.addView(masterList, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        masterCard.addView(masterScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        splitBody.addView(masterCard, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.43f));

        // Right Detail Card + internal ScrollView (100% height match with Master Card)
        MaterialCardView detailCard = ExtraSettingsUi.card(context);
        detailCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);
        detailCard.setStrokeColor(TabletThemeManager.subtleStroke());
        detailCard.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        detailCard.setRadius(ExtraSettingsUi.dp(context, 20));

        ScrollView detailScroll = new ScrollView(context);
        detailScroll.setFillViewport(true);
        detailScroll.setClipToPadding(false);
        LinearLayout detailPane = ExtraSettingsUi.vertical(context);
        int dPad = ExtraSettingsUi.dp(context, 22);
        detailPane.setPadding(dPad, dPad, dPad, dPad);
        detailScroll.addView(detailPane, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        detailCard.addView(detailScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.57f);
        detailLp.setMarginStart(ExtraSettingsUi.dp(context, 18));
        splitBody.addView(detailCard, detailLp);

        outer.addView(splitBody, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return new WideShellRefs(outer, headerTabsSlot, masterList, detailPane);
    }

    public static void attachHeaderTabs(WideShellRefs refs, View segmentedTabsView) {
        if (refs != null && refs.headerTabsSlot != null && segmentedTabsView != null) {
            refs.headerTabsSlot.removeAllViews();
            // 整行铺满，三个切换等宽展开
            refs.headerTabsSlot.addView(segmentedTabsView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }
    }

    public static void showEmptyDetail(Context context, LinearLayout detailPane, String message) {
        if (detailPane == null) {
            return;
        }
        detailPane.removeAllViews();
        LinearLayout box = ExtraSettingsUi.vertical(context);
        box.setGravity(Gravity.CENTER);
        box.setPadding(ExtraSettingsUi.dp(context, 24), ExtraSettingsUi.dp(context, 48), ExtraSettingsUi.dp(context, 24), ExtraSettingsUi.dp(context, 48));
        box.addView(ExtraSettingsUi.icon(context, R.drawable.ic_layers_24, ExtraSettingsUi.COLOR_MUTED, 40));
        TextView tv = ExtraSettingsUi.body(context, message);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ExtraSettingsUi.dp(context, 12);
        box.addView(tv, lp);
        detailPane.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public static void renderDetailContent(Context context, LinearLayout detailPane, LinearLayout sheetContent) {
        if (detailPane == null || sheetContent == null) {
            return;
        }
        detailPane.removeAllViews();
        List<View> children = TabletUiHelper.extractChildren(sheetContent);
        // Strip optional bottom-sheet drag handle if present
        int startIdx = 0;
        if (!children.isEmpty() && children.get(0) instanceof FrameLayout) {
            startIdx = 1;
        }
        int remaining = children.size() - startIdx;
        for (int i = startIdx; i < children.size(); i++) {
            View child = children.get(i);
            boolean isTitle = (i == startIdx && child instanceof TextView);
            boolean isLastActions = (i == children.size() - 1 && remaining >= 2 && child instanceof LinearLayout);

            if (isLastActions) {
                // Anchor detail action buttons at the bottom of the detail card
                LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(1, 0, 1f);
                spacerLp.topMargin = ExtraSettingsUi.dp(context, 16);
                detailPane.addView(new View(context), spacerLp);

                View actionsBar = reformatSheetActionsHorizontal(context, (LinearLayout) child);
                detailPane.addView(actionsBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (detailPane.getChildCount() > 0) {
                    lp.topMargin = ExtraSettingsUi.dp(context, 12);
                }
                detailPane.addView(child, lp);
                if (isTitle) {
                    View divider = new View(context);
                    divider.setBackgroundColor(TabletThemeManager.subtleDivider());
                    LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(context, 1));
                    divLp.topMargin = ExtraSettingsUi.dp(context, 12);
                    divLp.bottomMargin = ExtraSettingsUi.dp(context, 4);
                    detailPane.addView(divider, divLp);
                }
            }
        }
    }

    private static View reformatSheetActionsHorizontal(Context context, LinearLayout actionsLayout) {
        List<View> buttons = TabletUiHelper.extractChildren(actionsLayout);
        if (buttons.isEmpty()) {
            return actionsLayout;
        }
        LinearLayout container = ExtraSettingsUi.vertical(context);
        int maxPerRow = buttons.size() <= 3 ? buttons.size() : 2;
        int gapPx = ExtraSettingsUi.dp(context, 10);
        LinearLayout currentRow = null;
        int col = 0;

        for (int i = 0; i < buttons.size(); i++) {
            if (currentRow == null || col >= maxPerRow) {
                currentRow = ExtraSettingsUi.horizontal(context);
                currentRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (container.getChildCount() > 0) {
                    rLp.topMargin = gapPx;
                }
                container.addView(currentRow, rLp);
                col = 0;
            }
            View btn = buttons.get(i);
            btn.setMinimumHeight(ExtraSettingsUi.dp(context, 46));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (col > 0) {
                bLp.setMarginStart(gapPx);
            }
            currentRow.addView(btn, bLp);
            col++;
        }
        return container;
    }

    public static void markSelectedMasterItem(Context context, LinearLayout masterList, View selectedView) {
        if (masterList == null) {
            return;
        }
        int selectedFill = TabletThemeManager.selectedRowFill();
        int selectedStroke = ExtraSettingsUi.COLOR_PRIMARY;
        int normalFill = ExtraSettingsUi.COLOR_SURFACE_CONTAINER;
        int normalStroke = TabletThemeManager.subtleStroke();
        float radius = ExtraSettingsUi.dp(context, 14);
        int strokeSel = ExtraSettingsUi.dp(context, 2);
        int strokeNorm = ExtraSettingsUi.dp(context, 1);

        updateSelectableRecursive(masterList, selectedView, selectedFill, selectedStroke, strokeSel, normalFill, normalStroke, strokeNorm, radius);
    }

    private static void updateSelectableRecursive(
        ViewGroup group,
        View selectedView,
        int selFill,
        int selStroke,
        int strokeSel,
        int normFill,
        int normStroke,
        int strokeNorm,
        float radius
    ) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            Object tag = child.getTag(TAG_SELECTABLE);
            if (Boolean.TRUE.equals(tag)) {
                boolean isSel = (child == selectedView);
                child.setBackground(TabletUiHelper.makeRoundedBg(isSel ? selFill : normFill, isSel ? selStroke : normStroke, isSel ? strokeSel : strokeNorm, radius));
            } else if (child instanceof ViewGroup) {
                updateSelectableRecursive((ViewGroup) child, selectedView, selFill, selStroke, strokeSel, normFill, normStroke, strokeNorm, radius);
            }
        }
    }

    public static void styleSelectableRow(Context context, View row, boolean active) {
        row.setTag(TAG_SELECTABLE, Boolean.TRUE);
        row.setTag(TAG_ACTIVE, Boolean.valueOf(active));
        int padH = ExtraSettingsUi.dp(context, 14);
        int padV = ExtraSettingsUi.dp(context, 12);
        row.setPadding(padH, padV, padH, padV);
        float radius = ExtraSettingsUi.dp(context, 14);
        int selFill = TabletThemeManager.selectedRowFill();
        int normFill = ExtraSettingsUi.COLOR_SURFACE_CONTAINER;
        int normStroke = TabletThemeManager.subtleStroke();
        row.setBackground(TabletUiHelper.makeRoundedBg(
            active ? selFill : normFill,
            active ? ExtraSettingsUi.COLOR_PRIMARY : normStroke,
            ExtraSettingsUi.dp(context, active ? 2 : 1),
            radius
        ));
    }

    public static void autoSelectMasterRow(Context context, LinearLayout masterList, LinearLayout detailPane) {
        if (masterList == null || detailPane == null) {
            return;
        }
        View[] candidates = new View[2]; // [0]=active, [1]=first
        findMasterCandidates(masterList, candidates);
        View chosen = candidates[0] != null ? candidates[0] : candidates[1];
        if (chosen != null) {
            chosen.performClick();
        } else {
            showEmptyDetail(context, detailPane, TabletUiHelper.tr(context, "暂无可用条目", "暫無可用項目", "No items available"));
        }
    }

    private static void findMasterCandidates(ViewGroup group, View[] candidates) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (Boolean.TRUE.equals(child.getTag(TAG_SELECTABLE))) {
                if (candidates[1] == null) {
                    candidates[1] = child;
                }
                if (Boolean.TRUE.equals(child.getTag(TAG_ACTIVE)) && candidates[0] == null) {
                    candidates[0] = child;
                    return;
                }
            } else if (child instanceof ViewGroup) {
                findMasterCandidates((ViewGroup) child, candidates);
                if (candidates[0] != null) {
                    return;
                }
            }
        }
    }

    public static void wrapCompatGroupInCard(Context context, View groupView) {
        if (!(groupView instanceof LinearLayout)) {
            return;
        }
        LinearLayout ll = (LinearLayout) groupView;
        ll.setPadding(ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 10), ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 12));
        ll.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
            TabletThemeManager.subtleStroke(),
            ExtraSettingsUi.dp(context, 1),
            ExtraSettingsUi.dp(context, 16)
        ));
    }
}
