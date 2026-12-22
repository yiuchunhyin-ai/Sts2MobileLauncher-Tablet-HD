package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/**
 * 关于页手动检查更新协调器（HD 版 & 原版启动器共用）：
 * - 单飞防重锁：杜绝弱网连点导致并发请求与弹窗互顶；
 * - 显式「正在检查更新…」可取消进度框：避免无反馈误以为闪退；
 * - 完整生命周期守卫（!isFinishing && !isDestroyed）与 try/catch 诊断日志；
 * - 「已是最新版」改为清晰 AlertDialog（不再用 1.5s 一闪而过的 LENGTH_SHORT Snackbar）。
 */
public final class TabletUpdateCheckCoordinator {
    private static final String TAG = "Sts2UpdateCoordinator";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean HD_CHECKING = new AtomicBoolean(false);
    private static final AtomicBoolean UPSTREAM_CHECKING = new AtomicBoolean(false);

    private static final String UPSTREAM_REPO = TabletUpdateCheckerHelper.UPSTREAM_REPO_SLUG;
    private static final String UPSTREAM_CURRENT = TabletUpdateCheckerHelper.UPSTREAM_CURRENT_VERSION;
    private static final String UPSTREAM_RELEASES = "https://github.com/ModinMobileSTS/Sts2MobileLauncher/releases";

    private static AlertDialog activeResultDialog;

    private TabletUpdateCheckCoordinator() {
    }

    public static void checkHdUpdate(final Activity activity) {
        if (!isAlive(activity)) {
            return;
        }
        if (!HD_CHECKING.compareAndSet(false, true)) {
            return;
        }
        TabletRailDownloadWidget.suppressAutoReturnOnce();
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AlertDialog progress = showProgressDialog(
            activity,
            TabletUiHelper.tr(activity, "检查 HD 版更新", "檢查 HD 版更新", "Checking HD updates"),
            cancelled
        );
        final String currentVer = readCurrentVersionName(activity);
        TabletUpdateCheckerHelper.ensureRoutePrefLoaded(activity);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final TabletUpdateCheckerHelper.CheckResult result =
                        TabletUpdateCheckerHelper.requestLatestReleaseDetailed(TabletUpdateCheckerHelper.HD_REPO_SLUG, cancelled);
                    boolean viaMirror = result.source != null && result.source.startsWith("Mirror:");
                    TabletUpdateCheckerHelper.setPreferMirror(activity, viaMirror);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            HD_CHECKING.set(false);
                            safeDismiss(progress);
                            if (cancelled.get() || !isAlive(activity)) {
                                return;
                            }
                            JSONObject release = result.release;
                            String tag = release.optString("tag_name", release.optString("name", "")).trim();
                            String url = release.optString("html_url", TabletUpdateCheckerHelper.releasesPageUrl(TabletUpdateCheckerHelper.HD_REPO_SLUG));
                            String rawBody = release.optString("body", "");
                            String changelog = TabletUpdateCheckerHelper.plainTextFromMarkdown(rawBody);
                            if (TextUtils.isEmpty(tag)) {
                                showInfoDialog(
                                    activity,
                                    TabletUiHelper.tr(activity, "检查更新失败", "檢查更新失敗", "Update check failed"),
                                    TabletUiHelper.tr(
                                        activity,
                                        "未获取到有效版本号（通道：" + result.source + "，" + result.elapsedMs + "ms）。",
                                        "未取得有效版本號（通道：" + result.source + "，" + result.elapsedMs + "ms）。",
                                        "No valid version tag returned (" + result.source + ", " + result.elapsedMs + "ms)."
                                    )
                                );
                                return;
                            }
                            int cmp = TabletUpdateCheckerHelper.compareVersions(tag, currentVer);
                            if (cmp > 0) {
                                TabletUpdateDialog.show(activity, tag, changelog, url);
                            } else {
                                TabletRailDownloadWidget.markCachedHdUpdate(activity, null);
                                showInfoDialog(
                                    activity,
                                    TabletUiHelper.tr(activity, "已是最新版本", "已是最新版本", "Up to date"),
                                    TabletUiHelper.tr(
                                        activity,
                                        "当前启动器：v" + currentVer + "\n最新发布版本：" + tag + "\n检查通道：" + result.source + " · " + result.elapsedMs + "ms",
                                        "目前啟動器：v" + currentVer + "\n最新發布版本：" + tag + "\n檢查通道：" + result.source + " · " + result.elapsedMs + "ms",
                                        "Current: v" + currentVer + "\nLatest: " + tag + "\nSource: " + result.source + " · " + result.elapsedMs + "ms"
                                    )
                                );
                            }
                        }
                    });
                } catch (final Throwable e) {
                    Log.w(TAG, "HD update check failed", e);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            HD_CHECKING.set(false);
                            safeDismiss(progress);
                            if (cancelled.get() || !isAlive(activity)) {
                                return;
                            }
                            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                            showErrorDialog(
                                activity,
                                TabletUiHelper.tr(activity, "HD 版更新检查失败", "HD 版更新檢查失敗", "HD update check failed"),
                                TabletUiHelper.tr(
                                    activity,
                                    "无法连接到 GitHub（可能是当前网络不稳定或受限）：\n\n" + msg,
                                    "無法連線至 GitHub（可能是目前網路不穩定或受限）：\n\n" + msg,
                                    "Unable to reach GitHub:\n\n" + msg
                                ),
                                TabletUpdateCheckerHelper.releasesPageUrl(TabletUpdateCheckerHelper.HD_REPO_SLUG)
                            );
                        }
                    });
                }
            }
        }, "TabletHdUpdateCheck").start();
    }

    public static void checkUpstreamUpdate(final Context context) {
        final Activity activity = context instanceof Activity ? (Activity) context : null;
        if (activity != null && !isAlive(activity)) {
            return;
        }
        if (!UPSTREAM_CHECKING.compareAndSet(false, true)) {
            return;
        }
        TabletRailDownloadWidget.suppressAutoReturnOnce();
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        TabletUpdateCheckerHelper.ensureRoutePrefLoaded(context);
        final AlertDialog progress = activity != null
            ? showProgressDialog(
                activity,
                TabletUiHelper.tr(activity, "检查原版启动器更新", "檢查原版啟動器更新", "Checking upstream updates"),
                cancelled
            )
            : null;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final TabletUpdateCheckerHelper.CheckResult result =
                        TabletUpdateCheckerHelper.requestLatestReleaseDetailed(UPSTREAM_REPO, cancelled);
                    boolean viaMirror = result.source != null && result.source.startsWith("Mirror:");
                    TabletUpdateCheckerHelper.setPreferMirror(context, viaMirror);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            UPSTREAM_CHECKING.set(false);
                            safeDismiss(progress);
                            if (cancelled.get()) {
                                return;
                            }
                            if (activity != null && !isAlive(activity)) {
                                return;
                            }
                            JSONObject release = result.release;
                            String tag = release.optString("tag_name", release.optString("name", "")).trim();
                            final String url = release.optString("html_url", UPSTREAM_RELEASES);
                            int cmp = TabletUpdateCheckerHelper.compareVersions(tag, UPSTREAM_CURRENT);
                            if (cmp > 0) {
                                showUpstreamNewDialog(context, tag, url, result.source, result.elapsedMs);
                            } else {
                                showInfoDialog(
                                    context,
                                    TabletUiHelper.tr(context, "原版启动器更新", "原版啟動器更新", "Upstream launcher update"),
                                    TabletUiHelper.tr(
                                        context,
                                        "手机原版已是最新版：" + tag + "\n当前基线：" + UPSTREAM_CURRENT + "\n检查通道：" + result.source + " · " + result.elapsedMs + "ms",
                                        "手機原版已是最新版：" + tag + "\n目前基線：" + UPSTREAM_CURRENT + "\n檢查通道：" + result.source + " · " + result.elapsedMs + "ms",
                                        "Upstream is up to date: " + tag + "\nCurrent base: " + UPSTREAM_CURRENT + "\nSource: " + result.source + " · " + result.elapsedMs + "ms"
                                    )
                                );
                            }
                        }
                    });
                } catch (final Throwable e) {
                    Log.w(TAG, "Upstream update check failed", e);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            UPSTREAM_CHECKING.set(false);
                            safeDismiss(progress);
                            if (cancelled.get()) {
                                return;
                            }
                            if (activity != null && !isAlive(activity)) {
                                return;
                            }
                            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                            showErrorDialog(
                                context,
                                TabletUiHelper.tr(context, "原版更新检查失败", "原版更新檢查失敗", "Upstream update check failed"),
                                TabletUiHelper.tr(
                                    context,
                                    "检查原版更新失败：\n\n" + msg,
                                    "檢查原版更新失敗：\n\n" + msg,
                                    "Failed to check upstream updates:\n\n" + msg
                                ),
                                UPSTREAM_RELEASES
                            );
                        }
                    });
                }
            }
        }, "TabletUpstreamUpdateCheck").start();
    }

    private static AlertDialog showProgressDialog(Activity activity, String title, final AtomicBoolean cancelled) {
        try {
            LinearLayout box = ExtraSettingsUi.horizontal(activity);
            box.setGravity(Gravity.CENTER_VERTICAL);
            int padH = ExtraSettingsUi.dp(activity, 22);
            int padV = ExtraSettingsUi.dp(activity, 18);
            box.setPadding(padH, padV, padH, ExtraSettingsUi.dp(activity, 10));

            ProgressBar bar = new ProgressBar(activity);
            int sz = ExtraSettingsUi.dp(activity, 28);
            box.addView(bar, new LinearLayout.LayoutParams(sz, sz));

            TextView text = ExtraSettingsUi.text(
                activity,
                TabletUiHelper.tr(activity, "正在检查最新版本…", "正在檢查最新版本…", "Checking for updates…"),
                13.5f,
                ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
                Typeface.NORMAL
            );
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tLp.setMarginStart(ExtraSettingsUi.dp(activity, 14));
            box.addView(text, tLp);

            return new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        cancelled.set(true);
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        cancelled.set(true);
                    }
                })
                .show();
        } catch (Throwable t) {
            Log.w(TAG, "showProgressDialog failed", t);
            return null;
        }
    }

    private static void showInfoDialog(Context context, String title, String message) {
        safeDismiss(activeResultDialog);
        try {
            activeResultDialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
        } catch (Throwable t) {
            Log.w(TAG, "showInfoDialog failed", t);
        }
    }

    private static void showErrorDialog(final Context context, String title, String message, final String releasesUrl) {
        safeDismiss(activeResultDialog);
        try {
            activeResultDialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setNeutralButton(
                    TabletUiHelper.tr(context, "打开 Releases", "開啟 Releases", "Open Releases"),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            openUrl(context, releasesUrl);
                        }
                    }
                )
                .setPositiveButton(android.R.string.ok, null)
                .show();
        } catch (Throwable t) {
            Log.w(TAG, "showErrorDialog failed", t);
        }
    }

    private static void showUpstreamNewDialog(
        final Context context,
        String tag,
        final String url,
        String source,
        long elapsedMs
    ) {
        safeDismiss(activeResultDialog);
        try {
            activeResultDialog = new MaterialAlertDialogBuilder(context)
                .setTitle(TabletUiHelper.tr(context, "发现原版新版本", "發現原版新版本", "Upstream update available"))
                .setMessage(TabletUiHelper.tr(
                    context,
                    "手机原版最新版本：" + tag + "\n当前基线：" + UPSTREAM_CURRENT + "\n检查通道：" + source + " · " + elapsedMs + "ms\n\n可前往原版 Release 页面查看更新内容。",
                    "手機原版最新版本：" + tag + "\n目前基線：" + UPSTREAM_CURRENT + "\n檢查通道：" + source + " · " + elapsedMs + "ms\n\n可前往原版 Release 頁面查看更新內容。",
                    "Latest upstream version: " + tag + "\nCurrent base: " + UPSTREAM_CURRENT + "\nSource: " + source + " · " + elapsedMs + "ms\n\nOpen the upstream release page for details."
                ))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(
                    TabletUiHelper.tr(context, "打开 Release", "開啟 Release", "Open release"),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            openUrl(context, url);
                        }
                    }
                )
                .show();
        } catch (Throwable t) {
            Log.w(TAG, "showUpstreamNewDialog failed", t);
        }
    }

    private static String readCurrentVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            String v = pi != null ? pi.versionName : "";
            return TextUtils.isEmpty(v) ? "0" : v.trim();
        } catch (Throwable ignored) {
            return "0";
        }
    }

    private static boolean isAlive(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static void safeDismiss(AlertDialog dialog) {
        if (dialog == null) {
            return;
        }
        try {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void openUrl(Context context, String url) {
        if (TextUtils.isEmpty(url)) {
            return;
        }
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable ignored) {
        }
    }
}
