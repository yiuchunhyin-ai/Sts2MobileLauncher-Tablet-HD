package com.godot.game;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.google.android.material.card.MaterialCardView;

/** 一级「诊断」页：日志、日志助手、异常诊断与安全模式。 */
public final class TabletDiagnosticsPage {
    private TabletDiagnosticsPage() {
    }

    public static View create(final GameSettingsActivity activity, final ExtraSettingsActions actions) {
        // 进入诊断页后清除待消费的启动异常徽章点，避免圆点一直常亮
        try {
            StartupHealthTracker.clearPendingLaunchState(activity);
            TabletRailDownloadWidget.notifyLocalStateChanged();
        } catch (Throwable ignored) {
        }
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = ExtraSettingsUi.vertical(activity);
        int pad = ExtraSettingsUi.dp(activity, 28);
        content.setPadding(pad, ExtraSettingsUi.dp(activity, 24), pad, ExtraSettingsUi.dp(activity, 32));

        content.addView(ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "诊断", "診斷", "Diagnostics"),
            26f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        ));
        content.addView(ExtraSettingsUi.caption(
            activity,
            TabletUiHelper.tr(
                activity,
                "查看日志、用 AI 分析异常，或直接进入安全模式。",
                "查看日誌、用 AI 分析異常，或直接進入安全模式。",
                "Read logs, analyze with AI, or start in safe mode."
            )
        ));

        addCard(
            content,
            activity,
            R.drawable.ic_ms_bug_report_24,
            TabletUiHelper.tr(activity, "运行异常诊断 & 安全模式", "執行異常診斷 & 安全模式", "Crash diagnostics & safe mode"),
            TabletUiHelper.tr(activity, "扫描最近日志与疑似冲突 MOD，备份当前配置后以安全模式启动。", "掃描最近日誌與疑似衝突 MOD，備份目前設定後以安全模式啟動。", "Scan recent logs and suspected mods, then start in safe mode after a backup."),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        StartupHealthTracker.clearPendingLaunchState(activity);
                        TabletRailDownloadWidget.notifyLocalStateChanged();
                    } catch (Throwable ignored) {
                    }
                    TabletCrashDiagnosticsHelper.openDiagnostics(activity, actions);
                }
            }
        );
        addCard(
            content,
            activity,
            R.drawable.ic_ms_description_24,
            TabletUiHelper.tr(activity, "查看日志", "查看日誌", "View logs"),
            TabletUiHelper.tr(activity, "浏览 godot.log、sts2.log，支持筛选、搜索与导出。", "瀏覽 godot.log、sts2.log，支援篩選、搜尋與匯出。", "Browse godot.log and sts2.log with filters, search and export."),
            openActivity(activity, "com.godot.game.LogViewerActivity")
        );
        addCard(
            content,
            activity,
            R.drawable.ic_ms_auto_awesome_24,
            TabletUiHelper.tr(activity, "日志助手（AI）", "日誌助手（AI）", "Log assistant (AI)"),
            TabletUiHelper.tr(activity, "用已配置的模型分析日志；支持自动获取模型列表。", "用已設定的模型分析日誌；支援自動取得模型清單。", "Analyze logs with your configured model; model list can be fetched automatically."),
            openActivity(activity, "com.godot.game.loganalysis.LogAnalysisActivity")
        );

        scroll.addView(content, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return scroll;
    }

    private static View.OnClickListener openActivity(final Context context, final String className) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent intent = new Intent();
                    intent.setClassName(context, className);
                    context.startActivity(intent);
                } catch (Exception ignored) {
                }
            }
        };
    }

    private static void addCard(
        LinearLayout parent,
        Context context,
        int iconRes,
        String title,
        String subtitle,
        View.OnClickListener listener
    ) {
        MaterialCardView card = ExtraSettingsUi.card(context);
        card.setRadius(ExtraSettingsUi.dp(context, 14));
        card.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
        card.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        card.setStrokeColor(TabletThemeManager.cardBorderColor());
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout inner = ExtraSettingsUi.cardContent(context, card);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ExtraSettingsUi.iconCircle(
            context,
            iconRes,
            ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
            ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
        ));
        LinearLayout texts = ExtraSettingsUi.vertical(context);
        texts.addView(ExtraSettingsUi.text(context, title, 15f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD));
        texts.addView(ExtraSettingsUi.caption(context, subtitle));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginStart(ExtraSettingsUi.dp(context, 14));
        row.addView(texts, textLp);
        row.addView(ExtraSettingsUi.icon(
            context,
            R.drawable.ic_ms_chevron_right_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            20
        ));
        inner.addView(row);
        card.setOnClickListener(listener);
        ExtraSettingsUi.addCardSpacing(parent, card);
    }
}
