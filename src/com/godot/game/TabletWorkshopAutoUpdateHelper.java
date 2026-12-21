package com.godot.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 工坊 MOD 更新检查统一入口：
 * - App 启动/回到主界面时按 6 小时限频自动后台检查一次；
 * - 下载管理抽屉里的「检查更新」按钮可随时手动强制检查；
 * - 检查完成后持久化结果，并通知左侧导航角标、工坊顶栏角标与已打开的抽屉刷新。
 */
public final class TabletWorkshopAutoUpdateHelper {

    public static final long AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;

    private static final String PREFS_NAME = "tablet_workshop_auto_update";
    private static final String KEY_LAST_SUCCESS_MS = "last_success_at_ms";
    private static final String KEY_LAST_ATTEMPT_MS = "last_attempt_at_ms";
    private static final String KEY_LAST_AVAILABLE = "last_available";
    private static final String KEY_LAST_CURRENT = "last_current";
    private static final String KEY_LAST_FAILED = "last_failed";

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile long cachedLastCheckMs = 0L;
    private static volatile long cachedLastCheckWallMs = 0L;

    private TabletWorkshopAutoUpdateHelper() {
    }

    public static boolean isChecking() {
        return RUNNING.get();
    }

    public static void addListener(Runnable listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Runnable listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getLastAvailableCount(Context context) {
        if (context == null) {
            return 0;
        }
        try {
            return WorkshopUpdateBlockStore.countUpdatableExcludingBlocked(context);
        } catch (Throwable ignored) {
            try {
                return prefs(context).getInt(KEY_LAST_AVAILABLE, 0);
            } catch (Throwable ignored2) {
                return 0;
            }
        }
    }

    /** 最近一次成功检查时间（取持久化记录与库条目 max(lastCheckedAtMs)，兼容已下载页顶栏的手动检查）。 */
    public static long getLastCheckAtMs(Context context) {
        if (context == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        if (cachedLastCheckWallMs > 0L && now - cachedLastCheckWallMs < 3000L) {
            return cachedLastCheckMs;
        }
        long last = 0L;
        try {
            last = prefs(context).getLong(KEY_LAST_SUCCESS_MS, 0L);
        } catch (Throwable ignored) {
        }
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(context);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries != null) {
                for (SteamWorkshopLibrary.Entry entry : entries) {
                    if (entry != null && entry.lastCheckedAtMs > last) {
                        last = entry.lastCheckedAtMs;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        cachedLastCheckMs = last;
        cachedLastCheckWallMs = now;
        return last;
    }

    private static long getLastAttemptAtMs(Context context) {
        try {
            return prefs(context).getLong(KEY_LAST_ATTEMPT_MS, 0L);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    /** App 启动/回主界面时调用：开启自动检查且距上次检查/尝试超过 6 小时才真正请求。 */
    public static void maybeAutoCheck(Context context) {
        if (context == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        try {
            if (!SteamWorkshopPreferences.isAutoCheckUpdatesEnabled(app)) {
                return;
            }
        } catch (Throwable ignored) {
        }
        long now = System.currentTimeMillis();
        long last = Math.max(getLastCheckAtMs(app), getLastAttemptAtMs(app));
        if (last > 0L && now - last < AUTO_CHECK_INTERVAL_MS) {
            return;
        }
        startCheck(app, false);
    }

    public interface UpdateCallback {
        void onComplete(boolean ok, boolean noEntries, SteamWorkshopLibrary.UpdateSummary summary);
    }

    /** 手动检查更新：无视限频，始终立即执行。 */
    public static void manualCheck(Context context) {
        manualCheck(context, null);
    }

    public static void manualCheck(Context context, UpdateCallback callback) {
        if (context == null) {
            return;
        }
        startCheck(context.getApplicationContext(), true, callback);
    }

    private static void startCheck(final Context app, final boolean manual) {
        startCheck(app, manual, null);
    }

    private static void startCheck(final Context app, final boolean manual, final UpdateCallback callback) {
        if (!RUNNING.compareAndSet(false, true)) {
            notifyStateChanged();
            return;
        }
        final long now = System.currentTimeMillis();
        try {
            prefs(app).edit().putLong(KEY_LAST_ATTEMPT_MS, now).apply();
        } catch (Throwable ignored) {
        }
        notifyStateChanged();

        Thread worker = new Thread(() -> {
            boolean ok = false;
            SteamWorkshopLibrary.UpdateSummary summary = null;
            boolean noEntries = false;
            try {
                SteamWorkshopLibrary library = new SteamWorkshopLibrary(app);
                SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
                java.io.File scopeRoot = scope != null ? scope.rootDir : null;
                List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
                List<String> ids = new ArrayList<>();
                if (entries != null) {
                    for (SteamWorkshopLibrary.Entry entry : entries) {
                        if (entry != null
                            && !TextUtils.isEmpty(entry.publishedFileId)
                            && WorkshopUpdateBlockStore.isInstalledLocally(app, entry, scopeRoot)) {
                            ids.add(entry.publishedFileId);
                        }
                    }
                }
                if (ids.isEmpty()) {
                    noEntries = true;
                } else {
                    SteamWorkshopCatalog catalog = new SteamWorkshopCatalog(app);
                    Map<String, SteamWorkshopCatalog.Item> details = catalog.loadDetails(ids);
                    summary = library.updateCheckResults(details);
                    if (summary != null) {
                        summary = WorkshopUpdateBlockStore.refineUpdateSummary(app, summary);
                    }
                }
                ok = true;
            } catch (Throwable ignored) {
            }

            final boolean finalOk = ok;
            final boolean finalNoEntries = noEntries;
            final SteamWorkshopLibrary.UpdateSummary finalSummary = summary;
            final long finishedAt = System.currentTimeMillis();

            if (finalOk) {
                try {
                    SharedPreferences.Editor editor = prefs(app).edit();
                    long checkedAt = finalSummary != null && finalSummary.checkedAtMs > 0L
                        ? finalSummary.checkedAtMs
                        : finishedAt;
                    editor.putLong(KEY_LAST_SUCCESS_MS, checkedAt);
                    if (finalSummary != null) {
                        editor.putInt(KEY_LAST_AVAILABLE, finalSummary.availableCount);
                        editor.putInt(KEY_LAST_CURRENT, finalSummary.currentCount);
                        editor.putInt(KEY_LAST_FAILED, finalSummary.failedCount);
                    }
                    editor.apply();
                    cachedLastCheckMs = checkedAt;
                    cachedLastCheckWallMs = System.currentTimeMillis();
                } catch (Throwable ignored) {
                }
            }

            RUNNING.set(false);
            MAIN.post(() -> {
                notifyStateChanged();
                if (finalOk) {
                    try {
                        TabletWorkshopDownloadsPage.onWorkshopUpdateCheckFinished();
                    } catch (Throwable ignored) {
                    }
                    try {
                        TabletRailDownloadWidget.notifyLocalStateChanged();
                    } catch (Throwable ignored) {
                    }
                }
                if (callback != null) {
                    try {
                        callback.onComplete(finalOk, finalNoEntries, finalSummary);
                    } catch (Throwable ignored) {
                    }
                }
                if (manual && callback == null) {
                    try {
                        Toast.makeText(app, manualResultMessage(app, finalOk, finalNoEntries, finalSummary), Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                }
            });
        }, "workshop-auto-update-check");
        worker.setDaemon(true);
        worker.start();
    }

    private static String manualResultMessage(
        Context context,
        boolean ok,
        boolean noEntries,
        SteamWorkshopLibrary.UpdateSummary summary
    ) {
        if (!ok) {
            return TabletUiHelper.tr(context, "检查更新失败，请检查网络后重试", "檢查更新失敗，請檢查網路後重試", "Update check failed. Check your network and try again.");
        }
        if (noEntries) {
            return TabletUiHelper.tr(context, "暂无已安装的工坊 MOD", "暫無已安裝的工坊 MOD", "No installed Workshop mods");
        }
        if (summary != null && summary.availableCount > 0) {
            return TabletUiHelper.tr(
                context,
                "发现 " + summary.availableCount + " 个 MOD 可更新",
                "發現 " + summary.availableCount + " 個 MOD 可更新",
                summary.availableCount + " mod update(s) available"
            );
        }
        if (summary != null && summary.failedCount > 0) {
            return TabletUiHelper.tr(
                context,
                "检查完成：" + summary.failedCount + " 个 MOD 检查失败",
                "檢查完成：" + summary.failedCount + " 個 MOD 檢查失敗",
                "Check finished: " + summary.failedCount + " failed"
            );
        }
        return TabletUiHelper.tr(context, "所有已安装 MOD 均为最新", "所有已安裝 MOD 均為最新", "All installed mods are up to date");
    }

    private static void notifyStateChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            for (Runnable r : LISTENERS) {
                try {
                    r.run();
                } catch (Throwable ignored) {
                }
            }
        } else {
            MAIN.post(() -> {
                for (Runnable r : LISTENERS) {
                    try {
                        r.run();
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }
}
