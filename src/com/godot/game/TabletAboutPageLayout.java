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
import android.widget.LinearLayout;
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

        // 顶部让出状态栏高度
        TabletUiHelper.ensureTopInset(context, root, 18);

        // Row 1: 左「作者卡」+ 右「HD 版更新 / 原版更新」竖向堆叠（两张紧凑卡等分高度）
        if (TabletUiHelper.isLargeTabletLandscape(context)) {
            LinearLayout updateStack = ExtraSettingsUi.vertical(context);
            updateStack.setGravity(Gravity.CENTER_VERTICAL);
            updateStack.addView(updateCheckCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            upLp.topMargin = ExtraSettingsUi.dp(context, 14);
            updateStack.addView(upstreamCard, upLp);
            TabletUiHelper.addColumnRow(context, root, authorCard, updateStack, 1f, 1f, 18);
        } else {
            TabletUiHelper.addEqualGridRow(context, root, 16, 14, authorCard, updateCheckCard);
            TabletUiHelper.addEqualGridRow(context, root, 16, 14, upstreamCard, null);
        }

        // Row 2: Steam + Download + Issue Feedback (3 equal-height columns on tablet)
        if (TabletUiHelper.isLargeTabletLandscape(context)) {
            TabletUiHelper.addEqualGridRow(context, root, 16, 14, steamCard, downloadCard, issueCard);
        } else {
            TabletUiHelper.addEqualGridRow(context, root, 14, 14, steamCard, downloadCard);
            TabletUiHelper.addEqualGridRow(context, root, 14, 14, issueCard, null);
        }

        // Friend Links section header
        ExtraSettingsUi.addCardSpacing(root, friendHeader);

        // Friend Links grid (3 equal-height columns on large tablets, 2 on smaller landscape)
        if (TabletUiHelper.isLargeTabletLandscape(context)) {
            TabletUiHelper.addEqualGridRow(context, root, 16, 14, amethystCard, quickRestartCard, ritsuCard);
            TabletUiHelper.addEqualGridRow(context, root, 16, 14, modMgrCard, workshopCard, null);
        } else {
            TabletUiHelper.addEqualGridRow(context, root, 14, 14, amethystCard, quickRestartCard);
            TabletUiHelper.addEqualGridRow(context, root, 14, 14, ritsuCard, modMgrCard);
            TabletUiHelper.addEqualGridRow(context, root, 14, 14, workshopCard, null);
        }
        TabletUiHelper.insertBackToMoreChip(context, root);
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
                "手机原版 ModinMobileSTS · 当前基线 v0.1.15",
                "手機原版 ModinMobileSTS · 目前基線 v0.1.15",
                "Original ModinMobileSTS build · based on v0.1.15"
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
        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject release = TabletUpdateCheckerHelper.requestLatestRelease(UPSTREAM_REPO);
                    String tag = release.optString("tag_name", release.optString("name", ""));
                    String url = release.optString("html_url", UPSTREAM_RELEASES);
                    int compare = TabletUpdateCheckerHelper.compareVersions(tag, UPSTREAM_CURRENT);
                    showUpstreamResult(context, handler, tag, url, compare, null);
                } catch (Exception e) {
                    showUpstreamResult(context, handler, null, UPSTREAM_RELEASES, 0, e);
                }
            }
        }, "TabletUpstreamUpdateCheck").start();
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
            int hPad = ExtraSettingsUi.dp(context, 14);
            int vPad = ExtraSettingsUi.dp(context, 14);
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
                            title.setTextSize(14.5f);
                            title.setMaxLines(2);
                            title.setEllipsize(TextUtils.TruncateAt.END);
                        }
                        if (texts.getChildCount() > 1 && texts.getChildAt(1) instanceof TextView) {
                            TextView desc = (TextView) texts.getChildAt(1);
                            desc.setTextSize(12.5f);
                            desc.setMaxLines(2);
                            desc.setEllipsize(TextUtils.TruncateAt.END);
                        }
                    }
                }
            }
        }
    }
}
