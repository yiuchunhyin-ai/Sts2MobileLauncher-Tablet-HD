package com.godot.game;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.format.Formatter;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 应用内下载并安装启动器更新，避免只能跳转浏览器。 */
public final class TabletUpdateInstaller {
    private static final String REPO = TabletUpdateCheckerHelper.HD_REPO_SLUG;
    private static final String ASSET_NAME = "Slay-The-Spire-2-HD.apk";
    private static final String RELEASES_LATEST = "https://github.com/" + REPO + "/releases/latest";
    private static final Pattern APK_LINK = Pattern.compile("href=\"([^\"]+\\.apk[^\"]*)\"");
    private static final long MIN_APK_BYTES = 5L * 1024L * 1024L;
    private static volatile boolean downloadInFlight = false;
    private static volatile AlertDialog activeDownloadDialog = null;

    private TabletUpdateInstaller() {
    }

    public static boolean isDownloadInFlight() {
        return downloadInFlight;
    }

    /** Activity 已销毁 / 正在销毁时禁止再操作窗口与弹窗，否则系统已摘除窗口会抛 IllegalArgumentException。 */
    private static boolean isAlive(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    /** 安全关闭进度弹窗：Activity 重建 / 销毁后窗口可能已被系统移除，直接 dismiss 会崩溃。 */
    private static void dismissDialogSafely(AlertDialog dialog, Activity activity) {
        if (dialog == null) {
            return;
        }
        if (!isAlive(activity)) {
            return;
        }
        try {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Throwable t) {
            Log.w("TabletUpdateInstaller", "dismiss dialog safely skipped", t);
        }
    }

    public static void downloadAndInstall(final Activity activity, final String versionName) {
        if (!isAlive(activity)) {
            return;
        }
        if (downloadInFlight && activeDownloadDialog != null) {
            try {
                if (activeDownloadDialog.isShowing()) {
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        downloadInFlight = true;
        final Handler main = new Handler(Looper.getMainLooper());
        Log.i("TabletUpdateInstaller", "start downloadAndInstall version=" + versionName);

        final ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(true);

        final TextView status = ExtraSettingsUi.body(
            activity,
            TabletUiHelper.tr(activity, "正在连接下载服务器…", "正在連線下載伺服器…", "Connecting to download server…")
        );
        status.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);

        LinearLayout box = ExtraSettingsUi.vertical(activity);
        int pad = ExtraSettingsUi.dp(activity, 20);
        box.setPadding(pad, ExtraSettingsUi.dp(activity, 8), pad, 0);
        box.addView(status, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        barLp.topMargin = ExtraSettingsUi.dp(activity, 12);
        box.addView(progress, barLp);

        final boolean[] cancelled = new boolean[] { false };
        final AlertDialog dialog;
        try {
            dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "下载更新", "下載更新", "Download Update"))
                .setView(box)
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        cancelled[0] = true;
                        downloadInFlight = false;
                        activeDownloadDialog = null;
                    }
                })
                .setCancelable(false)
                .create();
            dialog.setCanceledOnTouchOutside(false);
            dialog.show();
            activeDownloadDialog = dialog;
        } catch (Throwable t) {
            downloadInFlight = false;
            activeDownloadDialog = null;
            Log.e("TabletUpdateInstaller", "failed to show progress dialog", t);
            Toast.makeText(
                activity,
                TabletUiHelper.tr(activity, "无法弹出下载窗口，已改为跳转浏览器", "無法彈出下載視窗，已改為跳轉瀏覽器", "Unable to show dialog, opening browser"),
                Toast.LENGTH_LONG
            ).show();
            openBrowser(activity);
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                Throwable lastError = null;
                try {
                    TabletUpdateCheckerHelper.ensureRoutePrefLoaded(activity);
                    boolean preferMirror = TabletUpdateCheckerHelper.isPreferMirror();
                    List<SourceEntry> sources = buildSources(versionName, preferMirror);
                    // 仅当直连优先时才尝试解析网页，避免无 VPN 环境下卡死 15s
                    if (!preferMirror) {
                        String scraped = resolveApkFromReleasePage();
                        if (scraped != null) {
                            sources.add(0, new SourceEntry(scraped, false, "GitHub"));
                        }
                    }
                    Log.i("TabletUpdateInstaller", "download sources count=" + sources.size() + " preferMirror=" + preferMirror);
                    for (final SourceEntry entry : sources) {
                        if (cancelled[0] || !isAlive(activity)) {
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    downloadInFlight = false;
                                    activeDownloadDialog = null;
                                    dismissDialogSafely(dialog, activity);
                                }
                            });
                            return;
                        }
                        try {
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (isAlive(activity) && status != null) {
                                        status.setText(entry.isMirror
                                            ? TabletUiHelper.tr(activity, "正在连接加速镜像（" + entry.label + "）…", "正在連線加速鏡像（" + entry.label + "）…", "Connecting mirror (" + entry.label + ")…")
                                            : TabletUiHelper.tr(activity, "正在连接 GitHub…", "正在連線 GitHub…", "Connecting GitHub…"));
                                    }
                                }
                            });
                            Log.i("TabletUpdateInstaller", "trying url=" + entry.url);
                            final File apk = download(activity, entry, progress, status, main, cancelled);
                            TabletUpdateCheckerHelper.setPreferMirror(activity, entry.isMirror);
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    downloadInFlight = false;
                                    activeDownloadDialog = null;
                                    dismissDialogSafely(dialog, activity);
                                    if (isAlive(activity)) {
                                        installApk(activity, apk);
                                    }
                                }
                            });
                            return;
                        } catch (Throwable e) {
                            lastError = e;
                            Log.w("TabletUpdateInstaller", "source failed: " + entry.url + " err=" + e.getMessage());
                        }
                    }
                } catch (Throwable outer) {
                    lastError = outer;
                    Log.e("TabletUpdateInstaller", "outer download worker error", outer);
                }
                if (cancelled[0]) {
                    downloadInFlight = false;
                    activeDownloadDialog = null;
                    return;
                }
                final String detail = lastError == null || lastError.getMessage() == null
                    ? (lastError == null ? "未知错误" : lastError.getClass().getSimpleName())
                    : lastError.getMessage();
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        downloadInFlight = false;
                        activeDownloadDialog = null;
                        dismissDialogSafely(dialog, activity);
                        if (isAlive(activity)) {
                            showFailure(activity, detail);
                        } else {
                            try {
                                Toast.makeText(activity.getApplicationContext(), "更新下载失败：" + detail, Toast.LENGTH_LONG).show();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                });
            }
        }, "tablet-update-download").start();
    }

    private static final class SourceEntry {
        final String url;
        final boolean isMirror;
        final String label;

        SourceEntry(String url, boolean isMirror, String label) {
            this.url = url;
            this.isMirror = isMirror;
            this.label = label;
        }
    }

    private static List<SourceEntry> buildSources(String versionName, boolean preferMirror) {
        List<SourceEntry> raw = new ArrayList<>();
        String version = versionName == null ? "" : versionName.trim();
        String tagPath = null;
        if (!version.isEmpty()) {
            String tag = (version.startsWith("v") || version.startsWith("V")) ? version : "v" + version;
            tagPath = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + ASSET_NAME;
        }
        String latestPath = "https://github.com/" + REPO + "/releases/latest/download/" + ASSET_NAME;

        String[] mirrorLabels = new String[] { "gh-proxy.com", "gh-proxy.org" };
        if (preferMirror) {
            for (int i = 0; i < TabletUpdateCheckerHelper.MIRROR_PREFIXES.length; i++) {
                String prefix = TabletUpdateCheckerHelper.MIRROR_PREFIXES[i];
                String label = i < mirrorLabels.length ? mirrorLabels[i] : "镜像";
                if (tagPath != null) {
                    raw.add(new SourceEntry(prefix + tagPath, true, label));
                }
            }
            for (int i = 0; i < TabletUpdateCheckerHelper.MIRROR_PREFIXES.length; i++) {
                String prefix = TabletUpdateCheckerHelper.MIRROR_PREFIXES[i];
                String label = i < mirrorLabels.length ? mirrorLabels[i] : "镜像";
                raw.add(new SourceEntry(prefix + latestPath, true, label));
            }
            if (tagPath != null) {
                raw.add(new SourceEntry(tagPath, false, "GitHub"));
            }
            raw.add(new SourceEntry(latestPath, false, "GitHub"));
        } else {
            if (tagPath != null) {
                raw.add(new SourceEntry(tagPath, false, "GitHub"));
            }
            for (int i = 0; i < TabletUpdateCheckerHelper.MIRROR_PREFIXES.length; i++) {
                String prefix = TabletUpdateCheckerHelper.MIRROR_PREFIXES[i];
                String label = i < mirrorLabels.length ? mirrorLabels[i] : "镜像";
                raw.add(new SourceEntry(prefix + (tagPath != null ? tagPath : latestPath), true, label));
            }
            raw.add(new SourceEntry(latestPath, false, "GitHub"));
        }
        return raw;
    }

    private static File download(
        Activity activity,
        final SourceEntry entry,
        final ProgressBar progress,
        final TextView status,
        final Handler main,
        final boolean[] cancelled
    ) throws Exception {
        HttpURLConnection conn = null;
        File out = null;
        try {
            conn = (HttpURLConnection) new URL(entry.url).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(entry.isMirror ? 8000 : 6000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "Sts2MobileLauncher-Tablet-HD/1.5.4");
            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            String contentType = conn.getContentType();
            if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("text/html")) {
                throw new IOException("返回网页而非安装包");
            }
            final long total = conn.getContentLengthLong();

            File dir = new File(activity.getCacheDir(), "shared/updates");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("无法创建下载目录");
            }
            out = new File(dir, "sts2hd-update.apk");
            if (out.exists() && !out.delete()) {
                out = new File(dir, "sts2hd-update-" + System.currentTimeMillis() + ".apk");
            }

            InputStream in = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buffer = new byte[16384];
            long done = 0L;
            long lastUiMs = 0L;
            int read;
            final String prefixZh = entry.isMirror ? "加速镜像下载中… " : "正在下载… ";
            final String prefixTw = entry.isMirror ? "加速鏡像下載中… " : "正在下載… ";
            final String prefixEn = entry.isMirror ? "Mirror downloading… " : "Downloading… ";
            while ((read = in.read(buffer)) > 0) {
                if (cancelled[0]) {
                    throw new IOException("已取消");
                }
                fos.write(buffer, 0, read);
                done += read;
                long now = System.currentTimeMillis();
                if (now - lastUiMs > 250L) {
                    lastUiMs = now;
                    final long doneSnapshot = done;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isAlive(activity) || progress == null || status == null) {
                                return;
                            }
                            if (total > 0L) {
                                int pct = (int) Math.min(100L, doneSnapshot * 100L / total);
                                progress.setIndeterminate(false);
                                progress.setProgress(pct);
                                status.setText(
                                    TabletUiHelper.tr(
                                        progress.getContext(),
                                        prefixZh + pct + "%（" + Formatter.formatShortFileSize(progress.getContext(), total) + "）",
                                        prefixTw + pct + "%（" + Formatter.formatShortFileSize(progress.getContext(), total) + "）",
                                        prefixEn + pct + "% (" + Formatter.formatShortFileSize(progress.getContext(), total) + ")"
                                    )
                                );
                            } else {
                                status.setText(
                                    TabletUiHelper.tr(
                                        progress.getContext(),
                                        prefixZh + Formatter.formatShortFileSize(progress.getContext(), doneSnapshot),
                                        prefixTw + Formatter.formatShortFileSize(progress.getContext(), doneSnapshot),
                                        prefixEn + Formatter.formatShortFileSize(progress.getContext(), doneSnapshot)
                                    )
                                );
                            }
                        }
                    });
                }
            }
            fos.flush();
            fos.close();
            in.close();

            if (out.length() < MIN_APK_BYTES) {
                throw new IOException("安装包不完整");
            }
            if (!looksLikeApk(out)) {
                throw new IOException("下载内容不是 APK");
            }
            // 安全校验：确认镜像返回的 APK 包名与当前启动器一致
            try {
                android.content.pm.PackageInfo info = activity.getPackageManager()
                    .getPackageArchiveInfo(out.getAbsolutePath(), 0);
                if (info == null || !activity.getPackageName().equals(info.packageName)) {
                    throw new IOException("安装包校验失败（包名不匹配）");
                }
            } catch (IOException ioe) {
                throw ioe;
            } catch (Throwable ignored) {
            }
            return out;
        } catch (Exception e) {
            if (out != null && out.exists()) {
                try {
                    out.delete();
                } catch (Throwable ignored) {
                }
            }
            throw e;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static boolean looksLikeApk(File file) {
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(file);
            int first = in.read();
            int second = in.read();
            return first == 'P' && second == 'K';
        } catch (Exception e) {
            return false;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static String resolveApkFromReleasePage() {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(RELEASES_LATEST).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "Sts2MobileLauncher-Tablet-HD");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            String html = readAll(conn.getInputStream());
            Matcher matcher = APK_LINK.matcher(html);
            while (matcher.find()) {
                String href = matcher.group(1).replace("&amp;", "&");
                if (href.startsWith("http://") || href.startsWith("https://")) {
                    return href;
                }
                if (href.startsWith("/")) {
                    return "https://github.com" + href;
                }
                return "https://github.com/" + REPO + "/" + href;
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    private static String readAll(InputStream stream) throws IOException {
        StringBuilder sb = new StringBuilder();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) > 0) {
            sb.append(new String(buffer, 0, read, "UTF-8"));
        }
        stream.close();
        return sb.toString();
    }

    private static void installApk(final Activity activity, final File apk) {
        if (apk == null || !apk.exists() || apk.length() <= 0L) {
            showInstallError(activity, "安装包不存在或为空", apk);
            return;
        }
        Toast.makeText(
            activity,
            TabletUiHelper.tr(activity, "下载完成，正在调起安装…", "下載完成，正在調起安裝…", "Download complete, opening installer…"),
            Toast.LENGTH_SHORT
        ).show();
        if (Build.VERSION.SDK_INT >= 26) {
            boolean allowed;
            try {
                allowed = activity.getPackageManager().canRequestPackageInstalls();
            } catch (Exception e) {
                allowed = true;
            }
            if (!allowed) {
                showInstallPermissionDialog(activity, apk);
                return;
            }
        }
        launchInstaller(activity, apk);
    }

    private static void showInstallPermissionDialog(final Activity activity, final File apk) {
        if (!isAlive(activity)) {
            return;
        }
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "需要安装权限", "需要安裝權限", "Install permission required"))
            .setMessage(
                TabletUiHelper.tr(
                    activity,
                    "请允许「杀戮尖塔2 HD」安装未知应用，然后返回点击「重试安装」。",
                    "請允許「殺戮尖塔2 HD」安裝未知應用，然後返回點擊「重試安裝」。",
                    "Allow \"Slay the Spire 2 HD\" to install unknown apps, then tap Retry."
                )
            )
            .setPositiveButton(
                TabletUiHelper.tr(activity, "去设置", "前往設定", "Open settings"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openUnknownSourcesSettings(activity);
                    }
                }
            )
            .setNeutralButton(
                TabletUiHelper.tr(activity, "重试安装", "重試安裝", "Retry"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        installApk(activity, apk);
                    }
                }
            )
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private static void openUnknownSourcesSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName())
            ));
            Toast.makeText(
                activity,
                TabletUiHelper.tr(
                    activity,
                    "授权后请返回，再次点击「应用内下载并安装」",
                    "授權後請返回，再次點擊「應用內下載並安裝」",
                    "After granting, return and tap Download and install again"
                ),
                Toast.LENGTH_LONG
            ).show();
        } catch (Exception e) {
            Toast.makeText(
                activity,
                TabletUiHelper.tr(activity, "无法打开系统设置", "無法開啟系統設定", "Unable to open system settings"),
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private static void launchInstaller(final Activity activity, final File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(
                activity,
                activity.getPackageName() + ".fileprovider",
                apk
            );
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.setClipData(ClipData.newRawUri("apk", uri));
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            launchInstallerFallback(activity, apk);
        } catch (Exception e) {
            Log.e("TabletUpdateInstaller", "install intent failed", e);
            showInstallError(activity, e.getMessage(), apk);
        }
    }

    private static void launchInstallerFallback(final Activity activity, final File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(
                activity,
                activity.getPackageName() + ".fileprovider",
                apk
            );
            Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            intent.setData(uri);
            intent.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.setClipData(ClipData.newRawUri("apk", uri));
            activity.startActivity(intent);
        } catch (Exception e) {
            Log.e("TabletUpdateInstaller", "fallback install intent failed", e);
            showInstallError(activity, e.getMessage(), apk);
        }
    }

    private static void showInstallError(final Activity activity, String detail, final File apk) {
        if (!isAlive(activity)) {
            return;
        }
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "无法调起安装", "無法調起安裝", "Unable to open installer"))
            .setMessage(
                TabletUiHelper.tr(
                    activity,
                    "安装包已下载，但系统安装器没有启动。\n" + (detail == null ? "" : detail)
                        + "\n\n请允许「安装未知应用」后重试；若仍无反应，可手动安装。",
                    "安裝包已下載，但系統安裝器沒有啟動。\n" + (detail == null ? "" : detail)
                        + "\n\n請允許「安裝未知應用」後重試；若仍無反應，可手動安裝。",
                    "The APK downloaded, but the system installer did not open.\n" + (detail == null ? "" : detail)
                        + "\n\nAllow installing unknown apps and retry; if it still fails, install manually."
                )
            )
            .setPositiveButton(
                TabletUiHelper.tr(activity, "重试安装", "重試安裝", "Retry"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        installApk(activity, apk);
                    }
                }
            )
            .setNeutralButton(
                TabletUiHelper.tr(activity, "打开 Release 页面", "開啟 Release 頁面", "Open release page"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openBrowser(activity);
                    }
                }
            )
            .setNegativeButton(TabletUiHelper.tr(activity, "关闭", "關閉", "Close"), null)
            .show();
    }

    private static void openBrowser(Activity activity) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_LATEST)));
        } catch (Exception ignored) {
        }
    }

    private static void showFailure(final Activity activity, String detail) {
        if (!isAlive(activity)) {
            return;
        }
        try {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "下载失败", "下載失敗", "Download failed"))
                .setMessage(
                    TabletUiHelper.tr(
                        activity,
                        "无法从 GitHub 下载更新包。\n" + detail + "\n\n可改用浏览器打开 Release 页面手动下载。",
                        "無法從 GitHub 下載更新包。\n" + detail + "\n\n可改用瀏覽器開啟 Release 頁面手動下載。",
                        "Unable to download the update from GitHub.\n" + detail + "\n\nOpen the release page in a browser instead."
                    )
                )
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(
                    TabletUiHelper.tr(activity, "打开浏览器", "開啟瀏覽器", "Open browser"),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            openBrowser(activity);
                        }
                    }
                )
                .show();
        } catch (Throwable t) {
            Log.e("TabletUpdateInstaller", "showFailure dialog error", t);
            try {
                Toast.makeText(activity, "更新下载失败：" + detail, Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        }
    }
}
