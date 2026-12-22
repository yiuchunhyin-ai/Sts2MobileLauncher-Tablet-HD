package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import org.json.JSONObject;

public final class TabletAboutPageLayout {
    private static final String UPSTREAM_REPO = "ModinMobileSTS/Sts2MobileLauncher";
    private static final String UPSTREAM_CURRENT = "v0.1.15";
    private static final String UPSTREAM_RELEASES = "https://github.com/ModinMobileSTS/Sts2MobileLauncher/releases";

    private TabletAboutPageLayout() {
    }

    public static void populateWide(Context context, LinearLayout root, View[] cards) {
        if (cards == null || cards.length < 11) {
            return;
        }
        populateWide(
            context,
            root,
            cards[0],
            cards[1],
            cards[2],
            cards[3],
            cards[4],
            cards[5],
            cards[6],
            cards[7],
            cards[8],
            cards[9],
            cards[10]
        );
    }

    public static void populateWide(
        Context context,
        LinearLayout root,
        View authorCard,
        View updateCheckCard,
        View steamCard,
        View downloadCard,
        View issueCard,
        View friendHeader,
        View amethystCard,
        View quickRestartCard,
        View ritsuCard,
        View modMgrCard,
        View workshopCard
    ) {
        // Normalize inner sizing & align equal heights across each row
        TabletUiHelper.stretchCardToFill(authorCard, true);
        TabletUiHelper.centerSingleRowCardContent(updateCheckCard);
        normalizeLinkCards(context, steamCard, downloadCard, issueCard, amethystCard, quickRestartCard, ritsuCard, modMgrCard, workshopCard);

        View upstreamCard = buildUpstreamUpdateCard(context);
        TabletUiHelper.centerSingleRowCardContent(upstreamCard);

        // 顶部让出状态栏高度（一屏化，内边距收紧）
        TabletUiHelper.ensureTopInset(context, root, 6);

        // v1.5.4: 顶排统一改为「左作者卡 (1.0f) + 右上下叠双单行更新卡 (1.15f)」，
        // 避免 3 等分把 GitHub / HD版更新 / 原版启动器更新 挤成多行竖排
        LinearLayout updateStack = ExtraSettingsUi.vertical(context);
        updateStack.setGravity(Gravity.CENTER_VERTICAL);
        compactUpdateCard(context, updateCheckCard, true);
        compactUpdateCard(context, upstreamCard, false);
        updateStack.addView(updateCheckCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        upLp.topMargin = ExtraSettingsUi.dp(context, 8);
        updateStack.addView(upstreamCard, upLp);

        compactAuthorCard(context, authorCard);
        TabletUiHelper.ensureTopInset(context, root, 4);

        if (TabletUiHelper.isLargeTabletLandscape(context)) {
            addWrapWeightedRow(context, root, 10, 6, new View[] { authorCard, updateStack }, new float[] { 1.0f, 1.15f });
            addWrapGridRow(context, root, 10, 8, steamCard, downloadCard, issueCard);
        } else {
            TabletUiHelper.addColumnRow(context, root, authorCard, updateStack, 1f, 1.1f, 10);
            TabletUiHelper.addEqualGridRow(context, root, 10, 8, steamCard, downloadCard);
            TabletUiHelper.addEqualGridRow(context, root, 10, 8, issueCard, null);
        }

        // 友情链接：保持 3 列，标题行压缩为小间距，一屏内完整呈现无滚动条
        ExtraSettingsUi.addSmallSpacing(root, friendHeader);
        compactSectionHeader(context, friendHeader);

        if (TabletUiHelper.isLargeTabletLandscape(context)) {
            addWrapGridRow(context, root, 10, 6, amethystCard, quickRestartCard, ritsuCard);
            addWrapGridRow(context, root, 10, 8, modMgrCard, workshopCard, null);
        } else {
            TabletUiHelper.addEqualGridRow(context, root, 10, 8, amethystCard, quickRestartCard);
            TabletUiHelper.addEqualGridRow(context, root, 10, 8, ritsuCard, modMgrCard);
            TabletUiHelper.addEqualGridRow(context, root, 10, 8, workshopCard, null);
        }
        root.setPadding(
            root.getPaddingLeft(),
            root.getPaddingTop(),
            root.getPaddingRight(),
            ExtraSettingsUi.dp(context, 4)
        );
        compactCards(context, root);
        disableAboutScroll(root);
    }

    private static void addWrapWeightedRow(
        Context context,
        LinearLayout root,
        int gapDp,
        int spacingTopDp,
        View[] views,
        float[] weights
    ) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < views.length; i++) {
            float w = (weights != null && i < weights.length) ? weights[i] : 1f;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
            if (i > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(context, gapDp));
            }
            row.addView(views[i], lp);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = root.getChildCount() == 0 ? 0 : ExtraSettingsUi.dp(context, spacingTopDp);
        root.addView(row, rowParams);
    }

    private static void compactAuthorCard(Context context, View authorCard) {
        if (!(authorCard instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) authorCard);
        if (inner == null) {
            return;
        }
        inner.setPadding(
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 10),
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 10)
        );
        forceSingleLineButtonsAndCompactText(context, inner);
    }

    private static void compactUpdateCard(Context context, View cardView, boolean isHdUpdateCard) {
        if (!(cardView instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) cardView);
        if (inner == null) {
            return;
        }
        inner.setPadding(
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 8),
            ExtraSettingsUi.dp(context, 12),
            ExtraSettingsUi.dp(context, 8)
        );
        forceSingleLineButtonsAndCompactText(context, inner);
        if (isHdUpdateCard) {
            // 精简过长的默认副标题，避免「当前启动器：v1.5.x」折行
            shortenUpdateCardCopy(context, inner);
        }
    }

    private static void shortenUpdateCardCopy(Context context, ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextView && !(child instanceof MaterialButton)) {
                TextView tv = (TextView) child;
                CharSequence raw = tv.getText();
                if (raw == null) {
                    continue;
                }
                String s = raw.toString();
                if (s.contains("平板 HD") || s.contains("平板HD") || s.contains("更新检查") || s.contains("更新檢查")) {
                    tv.setText(TabletUiHelper.tr(context, "自动检查 HD 新版本", "自動檢查 HD 新版本", "Auto-check HD updates"));
                } else if (s.startsWith("当前启动器") || s.startsWith("目前啟動器")) {
                    String ver = s.replace("当前启动器：", "").replace("当前启动器:", "").replace("目前啟動器：", "").replace("目前啟動器:", "").trim();
                    tv.setText(ver);
                    tv.setVisibility(View.GONE);
                }
                tv.setMaxLines(1);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
            } else if (child instanceof ViewGroup) {
                shortenUpdateCardCopy(context, (ViewGroup) child);
            }
        }
    }

    private static void forceSingleLineButtonsAndCompactText(Context context, ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof MaterialButton) {
                MaterialButton btn = (MaterialButton) child;
                btn.setSingleLine(true);
                btn.setMaxLines(1);
                btn.setEllipsize(TextUtils.TruncateAt.END);
                btn.setMinHeight(ExtraSettingsUi.dp(context, 36));
                btn.setPadding(
                    ExtraSettingsUi.dp(context, 10),
                    ExtraSettingsUi.dp(context, 4),
                    ExtraSettingsUi.dp(context, 10),
                    ExtraSettingsUi.dp(context, 4)
                );
            } else if (child instanceof TextView) {
                TextView tv = (TextView) child;
                tv.setMaxLines(1);
                tv.setEllipsize(TextUtils.TruncateAt.END);
            } else if (child instanceof ViewGroup) {
                forceSingleLineButtonsAndCompactText(context, (ViewGroup) child);
            }
        }
    }

    private static void compactSectionHeader(Context context, View header) {
        if (header == null) {
            return;
        }
        int pad = ExtraSettingsUi.dp(context, 2);
        header.setPadding(header.getPaddingLeft(), pad, header.getPaddingRight(), pad);
    }

    /**
     * 关于页专用 3 列行：子卡片高度用 WRAP_CONTENT（不用 MATCH_PARENT）。
     * MATCH_PARENT 在 ScrollView 的 UNSPECIFIED 高度下会让“全 MATCH_PARENT 行”被压成 1px。
     */
    private static void addWrapGridRow(
        Context context,
        LinearLayout root,
        int gapDp,
        int spacingTopDp,
        View... views
    ) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.TOP);
        for (int i = 0; i < views.length; i++) {
            boolean isEmpty = views[i] == null;
            View child = !isEmpty ? views[i] : new View(context);
            int childHeight = isEmpty ? 1 : ViewGroup.LayoutParams.WRAP_CONTENT;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, childHeight, 1f);
            if (i > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(context, gapDp));
            }
            row.addView(child, lp);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = root.getChildCount() == 0 ? 0 : ExtraSettingsUi.dp(context, spacingTopDp);
        root.addView(row, rowParams);
    }

    /** 把「关于」大标题改成与设置页一致的顶部行：左侧「‹ 更多」，右侧标题。 */
    public static void wrapTitleWithBackHeader(LinearLayout root, View titleView) {
        if (root == null || titleView == null) {
            return;
        }
        if (root.findViewWithTag("tablet_about_header") != null) {
            return;
        }
        int index = root.indexOfChild(titleView);
        if (index < 0) {
            return;
        }
        Context context = root.getContext();
        root.removeViewAt(index);
        LinearLayout header = ExtraSettingsUi.horizontal(context);
        header.setTag("tablet_about_header");
        header.setGravity(Gravity.CENTER_VERTICAL);
        TabletUiHelper.insertBackToMoreChip(context, header);
        if (titleView instanceof TextView) {
            ((TextView) titleView).setTextSize(24f);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(titleView, lp);
        root.addView(header, index);
    }

    private static void compactCards(Context context, LinearLayout root) {
        if (root == null) {
            return;
        }
        try {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if (child instanceof MaterialCardView) {
                    ViewGroup.LayoutParams lp = child.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams) {
                        ((LinearLayout.LayoutParams) lp).bottomMargin = ExtraSettingsUi.dp(context, 4);
                        child.setLayoutParams(lp);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void disableAboutScroll(View root) {
        ViewParent parent = root.getParent();
        int guard = 0;
        while (parent != null && guard++ < 8) {
            if (parent instanceof ScrollView) {
                ScrollView scrollView = (ScrollView) parent;
                // 保持 wrap_content 测量：fillViewport=true 会让带 weight 间隔的作者卡被拉满整屏
                scrollView.setFillViewport(false);
                scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
                scrollView.setVerticalScrollBarEnabled(false);
                return;
            }
            if (!(parent instanceof View)) {
                return;
            }
            parent = ((View) parent).getParent();
        }
    }

    /** 竖屏关于页：追加「原版启动器更新」卡片（与横屏同一实现）。 */
    public static void appendUpstreamUpdateCard(LinearLayout root) {
        if (root == null) {
            return;
        }
        if (!TabletUiHelper.isLargeTabletLandscape(root.getContext())) {
            TabletUiHelper.insertBackToMoreChip(root.getContext(), root);
        }
        View card = buildUpstreamUpdateCard(root.getContext());
        ExtraSettingsUi.addCardSpacing(root, card);
    }

    private static View buildUpstreamUpdateCard(final Context context) {
        MaterialButton check = ExtraSettingsUi.iconButton(context, R.drawable.ic_sync_24);
        check.setContentDescription(
            TabletUiHelper.tr(context, "检查原版更新", "檢查原版更新", "Check upstream updates")
        );
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkUpstream(context);
            }
        });

        MaterialCardView card = TabletUiHelper.buildSectionCard(
            context,
            R.drawable.ic_sync_24,
            TabletUiHelper.tr(context, "原版启动器更新", "原版啟動器更新", "Upstream launcher update"),
            TabletUiHelper.tr(
                context,
                "手机原版基线 v0.1.15",
                "手機原版基線 v0.1.15",
                "Mobile baseline v0.1.15"
            ),
            check
        );
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkUpstream(context);
            }
        });
        return card;
    }

    private static void checkUpstream(final Context context) {
        TabletUpdateCheckCoordinator.checkUpstreamUpdate(context);
    }

    private static void showUpstreamResult(
        final Context context,
        Handler handler,
        final String tag,
        final String url,
        final int compare,
        final Exception error
    ) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (context instanceof Activity) {
                    Activity activity = (Activity) context;
                    if (activity.isFinishing() || activity.isDestroyed()) {
                        return;
                    }
                }

                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context);
                if (error != null) {
                    String detail = error.getMessage() != null ? error.getMessage() : error.toString();
                    builder.setTitle(TabletUiHelper.tr(context, "原版启动器更新", "原版啟動器更新", "Upstream launcher update"));
                    builder.setMessage(TabletUiHelper.tr(
                        context,
                        "检查原版更新失败：\n" + detail,
                        "檢查原版更新失敗：\n" + detail,
                        "Failed to check upstream updates:\n" + detail
                    ));
                    builder.setPositiveButton(android.R.string.ok, null);
                } else if (compare > 0) {
                    builder.setTitle(TabletUiHelper.tr(context, "发现原版新版本", "發現原版新版本", "Upstream update available"));
                    builder.setMessage(TabletUiHelper.tr(
                        context,
                        "手机原版最新版本：" + tag + "\n当前基线：v0.1.15\n\n可前往原版 Release 页面查看更新内容。",
                        "手機原版最新版本：" + tag + "\n目前基線：v0.1.15\n\n可前往原版 Release 頁面查看更新內容。",
                        "Latest upstream version: " + tag + "\nCurrent base: v0.1.15\n\nOpen the upstream release page for details."
                    ));
                    builder.setNegativeButton(android.R.string.cancel, null);
                    builder.setPositiveButton(
                        TabletUiHelper.tr(context, "打开 Release", "開啟 Release", "Open release"),
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                openUrl(context, url);
                            }
                        }
                    );
                } else {
                    builder.setTitle(TabletUiHelper.tr(context, "原版启动器更新", "原版啟動器更新", "Upstream launcher update"));
                    builder.setMessage(TabletUiHelper.tr(
                        context,
                        "手机原版已是最新版：" + tag + "\n当前基线：v0.1.15",
                        "手機原版已是最新版：" + tag + "\n目前基線：v0.1.15",
                        "Upstream is already up to date: " + tag + "\nCurrent base: v0.1.15"
                    ));
                    builder.setPositiveButton(android.R.string.ok, null);
                }
                builder.show();
            }
        });
    }

    private static void openUrl(Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
            // 忽略无法打开链接的设备
        }
    }

    private static void normalizeLinkCards(Context context, View... cards) {
        for (View cardView : cards) {
            if (!(cardView instanceof MaterialCardView)) {
                continue;
            }
            TabletUiHelper.centerSingleRowCardContent(cardView);
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) cardView);
            if (inner == null || inner.getChildCount() == 0) {
                continue;
            }
            int hPad = ExtraSettingsUi.dp(context, 10);
            int vPad = ExtraSettingsUi.dp(context, 10);
            inner.setPadding(hPad, vPad, hPad, vPad);

            View row = inner.getChildAt(0);
            if (row instanceof LinearLayout) {
                LinearLayout rowLl = (LinearLayout) row;
                for (int i = 0; i < rowLl.getChildCount(); i++) {
                    View child = rowLl.getChildAt(i);
                    if (child instanceof LinearLayout && ((LinearLayout) child).getOrientation() == LinearLayout.VERTICAL) {
                        LinearLayout texts = (LinearLayout) child;
                        if (texts.getChildCount() > 0 && texts.getChildAt(0) instanceof TextView) {
                            TextView title = (TextView) texts.getChildAt(0);
                            title.setTextSize(13.5f);
                            title.setMaxLines(1);
                            title.setEllipsize(TextUtils.TruncateAt.END);
                        }
                        if (texts.getChildCount() > 1 && texts.getChildAt(1) instanceof TextView) {
                            TextView desc = (TextView) texts.getChildAt(1);
                            desc.setTextSize(11.5f);
                            desc.setMaxLines(1);
                            desc.setEllipsize(TextUtils.TruncateAt.END);
                        }
                    }
                }
            }
        }
    }
}
