package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 更新弹窗：应用内下载 / 打开 Release / B站 / 稍后 四个独立入口。 */
public final class TabletUpdateDialog {
    private static final String BILIBILI_URL = "https://space.bilibili.com/116375500/dynamic";

    private TabletUpdateDialog() {
    }

    public static void show(
        final Activity activity,
        String latestVersion,
        String changelog,
        final String releaseUrl
    ) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        final String latest = latestVersion == null ? "" : latestVersion;
        String current = currentVersion(activity);
        Context ctx = activity;

        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        int pad = ExtraSettingsUi.dp(ctx, 20);
        root.setPadding(pad, ExtraSettingsUi.dp(ctx, 8), pad, ExtraSettingsUi.dp(ctx, 4));

        TextView meta = ExtraSettingsUi.body(
            ctx,
            TabletUiHelper.tr(
                ctx,
                "当前启动器：v" + current + "\n最新启动器：" + latest,
                "目前啟動器：v" + current + "\n最新啟動器：" + latest,
                "Current launcher: v" + current + "\nLatest launcher: " + latest
            )
        );
        meta.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        root.addView(meta);

        TextView content = ExtraSettingsUi.body(ctx, changelog == null ? "" : changelog);
        content.setTextSize(13f);
        content.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(ctx, 220)
        );
        scrollLp.topMargin = ExtraSettingsUi.dp(ctx, 10);
        root.addView(scroll, scrollLp);

        final MaterialButton inApp = actionButton(
            ctx,
            TabletUiHelper.tr(ctx, "应用内下载并安装", "應用內下載並安裝", "Download and install"),
            true
        );
        root.addView(inApp, buttonLp(ctx, 14));
        final MaterialButton release = actionButton(
            ctx,
            TabletUiHelper.tr(ctx, "打开 Release 页面", "開啟 Release 頁面", "Open release page"),
            false
        );
        root.addView(release, buttonLp(ctx, 8));
        final MaterialButton bilibili = actionButton(
            ctx,
            TabletUiHelper.tr(ctx, "查看 B 站动态", "檢視 B 站動態", "Open Bilibili updates"),
            false
        );
        root.addView(bilibili, buttonLp(ctx, 8));
        final MaterialButton later = actionButton(
            ctx,
            TabletUiHelper.tr(ctx, "稍后", "稍後", "Later"),
            false
        );
        root.addView(later, buttonLp(ctx, 8));

        final AlertDialog dialog = new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "发现启动器新版本", "發現啟動器新版本", "Launcher update available"))
            .setView(root)
            .setCancelable(true)
            .show();

        inApp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                TabletUpdateInstaller.downloadAndInstall(activity, latest);
            }
        });
        release.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openUrl(activity, releaseUrl);
            }
        });
        bilibili.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openUrl(activity, BILIBILI_URL);
            }
        });
        later.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
    }

    private static MaterialButton actionButton(Context ctx, String text, boolean primary) {
        MaterialButton button = new MaterialButton(ctx);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14f);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(ExtraSettingsUi.dp(ctx, 44));
        button.setCornerRadius(ExtraSettingsUi.dp(ctx, 20));
        button.setPadding(ExtraSettingsUi.dp(ctx, 12), 0, ExtraSettingsUi.dp(ctx, 12), 0);
        if (primary) {
            button.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY);
            button.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
        } else {
            button.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            button.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_SURFACE_VARIANT));
        }
        return button;
    }

    private static LinearLayout.LayoutParams buttonLp(Context ctx, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(ctx, 44)
        );
        lp.topMargin = ExtraSettingsUi.dp(ctx, topDp);
        return lp;
    }

    private static String currentVersion(Activity activity) {
        try {
            String version = activity.getPackageManager()
                .getPackageInfo(activity.getPackageName(), 0)
                .versionName;
            return version == null ? "?" : version;
        } catch (Exception e) {
            return "?";
        }
    }

    private static void openUrl(Activity activity, String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }
}
