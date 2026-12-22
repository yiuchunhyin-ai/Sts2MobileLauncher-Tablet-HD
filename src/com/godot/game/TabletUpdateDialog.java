package com.godot.game;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 更新弹窗：标准 AlertDialog 三个文字按钮 + 应用内下载；B站入口放在正文链接。 */
public final class TabletUpdateDialog {
    private static final String BILIBILI_URL = "https://space.bilibili.com/116375500/dynamic";
    private static final String BILIBILI_LABEL = "B站动态";
    private static AlertDialog currentDialog;

    private TabletUpdateDialog() {
    }

    public static void show(
        final Activity activity,
        String latestVersion,
        String changelog,
        final String releaseUrl
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        // 若应用内下载正在进行，跳过自动更新弹窗重绘，防止误关/覆盖下载进度框
        if (TabletUpdateInstaller.isDownloadInFlight()) {
            return;
        }
        try {
            if (currentDialog != null && currentDialog.isShowing()) {
                currentDialog.dismiss();
            }
        } catch (Throwable ignored) {
        }
        final String latest = latestVersion == null ? "" : latestVersion;
        TabletRailDownloadWidget.markCachedHdUpdate(activity, latest);
        String current = currentVersion(activity);
        String prefix = TabletUiHelper.tr(
            activity,
            "当前启动器：v" + current + "\n最新启动器：" + latest + "\n\n",
            "目前啟動器：v" + current + "\n最新啟動器：" + latest + "\n\n",
            "Current launcher: v" + current + "\nLatest launcher: " + latest + "\n\n"
        );
        String text = prefix + (changelog == null ? "" : changelog) + "\n\n" + BILIBILI_LABEL;
        SpannableString message = new SpannableString(text);
        int start = text.lastIndexOf(BILIBILI_LABEL);
        if (start >= 0) {
            message.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    openUrl(activity, BILIBILI_URL);
                }

                @Override
                public void updateDrawState(android.text.TextPaint ds) {
                    ds.setColor(ExtraSettingsUi.COLOR_PRIMARY);
                    ds.setUnderlineText(false);
                }
            }, start, start + BILIBILI_LABEL.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        try {
            AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "发现启动器新版本", "發現啟動器新版本", "Launcher update available"))
                .setMessage(message)
                .setPositiveButton(
                    TabletUiHelper.tr(activity, "应用内下载并安装", "應用內下載並安裝", "Download and install"),
                    new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            TabletUpdateInstaller.downloadAndInstall(activity, latest);
                        }
                    }
                )
                .setNeutralButton(
                    TabletUiHelper.tr(activity, "打开 Release 页面", "開啟 Release 頁面", "Open release page"),
                    new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            openUrl(activity, releaseUrl);
                        }
                    }
                )
                .setNegativeButton(TabletUiHelper.tr(activity, "稍后", "稍後", "Later"), null)
                .show();
            currentDialog = dialog;

            TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) {
                messageView.setMovementMethod(LinkMovementMethod.getInstance());
            }
        } catch (Throwable t) {
            android.util.Log.w("Sts2UpdateDialog", "Failed to display update dialog", t);
        }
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
