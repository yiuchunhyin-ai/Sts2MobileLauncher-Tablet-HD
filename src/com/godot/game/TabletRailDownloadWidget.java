package com.godot.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigationrail.NavigationRailView;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * Left-rail status & quick-launch controller for GameSettingsActivity:
 * 1) Background Workshop download pill
 * 2) Sticky bottom "▶ Launch" FAB
 * 3) Live status dots / count badges across all 6 navigation items (landscape rail + portrait bottom nav)
 * 4) Debounced ModsPage auto-refresh on background Workshop import
 */
public final class TabletRailDownloadWidget {
    private static final String TAG_RAIL_FOOTER = "tablet_ws_rail_footer";
    private static final String PREFS_STATUS = "tablet_rail_status";
    private static final String KEY_HD_LATEST_TAG = "hd_latest_tag";
    private static final long MODS_REFRESH_DEBOUNCE_MS = 400L;

    public static final class RailStatusSnapshot {
        public final boolean payloadReady;
        public final boolean gameReady;
        public final int enabledModsCount;
        public final boolean hasPendingCrash;
        public final boolean hasLauncherUpdate;
        public final int workshopUpdatableCount;

        public RailStatusSnapshot(
            boolean payloadReady,
            boolean gameReady,
            int enabledModsCount,
            boolean hasPendingCrash,
            boolean hasLauncherUpdate
        ) {
            this(payloadReady, gameReady, enabledModsCount, hasPendingCrash, hasLauncherUpdate, 0);
        }

        public RailStatusSnapshot(
            boolean payloadReady,
            boolean gameReady,
            int enabledModsCount,
            boolean hasPendingCrash,
            boolean hasLauncherUpdate,
            int workshopUpdatableCount
        ) {
            this.payloadReady = payloadReady;
            this.gameReady = gameReady;
            this.enabledModsCount = Math.max(0, enabledModsCount);
            this.hasPendingCrash = hasPendingCrash;
            this.hasLauncherUpdate = hasLauncherUpdate;
            this.workshopUpdatableCount = Math.max(0, workshopUpdatableCount);
        }
    }

    public static final class BadgeSpec {
        public final boolean visible;
        public final boolean showNumber;
        public final int number;
        public final int bgColor;
        public final int textColor;

        public BadgeSpec(boolean visible, boolean showNumber, int number, int bgColor, int textColor) {
            this.visible = visible;
            this.showNumber = showNumber;
            this.number = number;
            this.bgColor = bgColor;
            this.textColor = textColor;
        }

        public static BadgeSpec hidden() {
            return new BadgeSpec(false, false, 0, 0, 0);
        }

        public static BadgeSpec dot(int bgColor, int textColor) {
            return new BadgeSpec(true, false, 0, bgColor, textColor);
        }

        public static BadgeSpec count(int number, int bgColor, int textColor) {
            return new BadgeSpec(true, true, number, bgColor, textColor);
        }
    }

    private static final WeakHashMap<GameSettingsActivity, Holder> HOLDERS = new WeakHashMap<>();
    private static final ExecutorService STATUS_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-rail-status");
        return t;
    });
    private static volatile boolean openModsOnNextResume = false;
    private static volatile int pendingNavOrderOnResume = 0;
    private static volatile boolean pendingLaunchOnResume = false;
    private static volatile boolean lifecycleHookInstalled = false;
    private static volatile int startedActivities = 0;
    private static volatile long backgroundedAtMs = 0L;
    private static volatile boolean returnToGameOnForeground = false;
    // v1.5.4: 进程级冷启动标记——只有彻底退出 App 后首次进入才回到游戏首页；热恢复一律停留在当前页
    private static volatile boolean sColdStartNeedsGame = true;
    // 跨 Activity 返回时跳过 GameSettingsActivity.onResume 末尾的二次 refreshCurrentScreen()（避免 ModsPage 双倍同步重建）
    private static volatile boolean sSkipNextResumeRefresh = false;
    // 后台/工坊期间实际发生过 MOD 导入时才在回到模组页时自动刷新一次
    private static volatile boolean sModsDirtyWhileAway = false;
    private static volatile RailStatusSnapshot lastStatusSnapshot = new RailStatusSnapshot(true, true, 0, false, false);

    public static void markModsDirty() {
        sModsDirtyWhileAway = true;
    }

    public static boolean consumeSkipNextResumeRefresh() {
        boolean skip = sSkipNextResumeRefresh;
        sSkipNextResumeRefresh = false;
        return skip;
    }

    /**
     * 供 GameSettingsActivity.onResume() 决定是否需要重建当前页：
     * - 仅在 contentFrame 为空，或离页期间确实有新 MOD 导入且当前就在模组页时才刷新；
     * - 普通切后台再回来一律保留当前页的筛选、搜索、滚动位置与多选状态。
     */
    public static boolean shouldRefreshCurrentScreenOnResume(GameSettingsActivity activity) {
        sSkipNextResumeRefresh = false;
        if (activity == null) {
            return false;
        }
        FrameLayout cf = null;
        try {
            cf = activity.tabletContentFrame();
        } catch (Throwable ignored) {
        }
        if (cf == null || cf.getChildCount() == 0) {
            return true;
        }
        if (activity.currentTabId == R.id.nav_mods && sModsDirtyWhileAway) {
            sModsDirtyWhileAway = false;
            return true;
        }
        return false;
    }

    private TabletRailDownloadWidget() {
    }

    private static void ensureLifecycleHook(GameSettingsActivity activity) {
        if (lifecycleHookInstalled || activity == null) {
            return;
        }
        android.app.Application app = activity.getApplication();
        if (app == null) {
            return;
        }
        lifecycleHookInstalled = true;
        startedActivities = 1;
        app.registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(android.app.Activity a, android.os.Bundle b) {}

            @Override
            public void onActivityStarted(android.app.Activity a) {
                startedActivities++;
                // v1.5.4: 仅完全退出 App（冷启动）才默认进入游戏首页；热恢复一律停留在当前页
                backgroundedAtMs = 0L;
            }

            @Override
            public void onActivityResumed(android.app.Activity a) {}

            @Override
            public void onActivityPaused(android.app.Activity a) {}

            @Override
            public void onActivityStopped(android.app.Activity a) {
                startedActivities = Math.max(0, startedActivities - 1);
                if (startedActivities == 0) {
                    backgroundedAtMs = System.currentTimeMillis();
                }
            }

            @Override
            public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle outState) {}

            @Override
            public void onActivityDestroyed(android.app.Activity a) {}
        });
    }

    public static RailStatusSnapshot getLatestStatusSnapshot() {
        return lastStatusSnapshot;
    }

    public static void requestOpenModsOnResume() {
        openModsOnNextResume = true;
    }

    public static void requestOpenTabOnResume(int menuOrder) {
        pendingNavOrderOnResume = menuOrder;
    }

    public static void requestLaunchOnResume() {
        pendingLaunchOnResume = true;
    }

    public static void suppressAutoReturnOnce() {
        returnToGameOnForeground = false;
        backgroundedAtMs = 0L;
    }

    public static void onResume(GameSettingsActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (TabletThemeManager.ensureThemeCurrent(activity)) {
            return;
        }
        ensureLifecycleHook(activity);
        TabletDisplayRefreshHelper.onResumed(activity);
        boolean comingFromCrossNav = (pendingNavOrderOnResume > 0 || openModsOnNextResume);
        if (pendingLaunchOnResume) {
            pendingLaunchOnResume = false;
            pendingNavOrderOnResume = 0;
            openModsOnNextResume = false;
            returnToGameOnForeground = false;
            sColdStartNeedsGame = false;
            activity.launchGame();
            return;
        }
        if (pendingNavOrderOnResume > 0) {
            int order = pendingNavOrderOnResume;
            pendingNavOrderOnResume = 0;
            returnToGameOnForeground = false;
            sColdStartNeedsGame = false;
            int targetId = navIdForOrder(order);
            if (targetId != 0) {
                sSkipNextResumeRefresh = true;
                FrameLayout cf = null;
                try {
                    cf = activity.tabletContentFrame();
                } catch (Throwable ignored) {
                }
                if (activity.currentTabId == targetId && cf != null && cf.getChildCount() > 0) {
                    // 目标页已在内存中（例如 模组→工坊→模组），0ms 复用，只播过渡动画
                    TabletPageTransition.animateGameSettingsTab(cf.getChildAt(0), targetId);
                } else {
                    activity.tabletSelectNavTab(targetId);
                }
                // 直接把选中椭圆瞬移到目标项，消除跨 Activity 返回时从旧项滑跳/乱跳
                TabletWorkshopWorkspaceLayout.snapNavBarIndicator(activity.navigationRailView, targetId);
                TabletWorkshopWorkspaceLayout.snapNavBarIndicator(activity.bottomNavigationView, targetId);
            }
        } else if (openModsOnNextResume) {
            openModsOnNextResume = false;
            returnToGameOnForeground = false;
            sColdStartNeedsGame = false;
            sSkipNextResumeRefresh = true;
            FrameLayout cf = null;
            try {
                cf = activity.tabletContentFrame();
            } catch (Throwable ignored) {
            }
            if (activity.currentTabId == R.id.nav_mods && cf != null && cf.getChildCount() > 0) {
                TabletPageTransition.animateGameSettingsTab(cf.getChildAt(0), R.id.nav_mods);
            } else {
                activity.tabletOpenModsTab();
            }
            TabletWorkshopWorkspaceLayout.snapNavBarIndicator(activity.navigationRailView, R.id.nav_mods);
            TabletWorkshopWorkspaceLayout.snapNavBarIndicator(activity.bottomNavigationView, R.id.nav_mods);
        } else if (sColdStartNeedsGame) {
            sColdStartNeedsGame = false;
            returnToGameOnForeground = false;
            if (activity.currentTabId != R.id.nav_game) {
                activity.tabletSelectNavTab(R.id.nav_game);
            }
        } else if (returnToGameOnForeground) {
            returnToGameOnForeground = false;
            if (activity.currentTabId != R.id.nav_game) {
                activity.tabletSelectNavTab(R.id.nav_game);
            }
        }
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            h = new Holder(activity);
            HOLDERS.put(activity, h);
        }
        h.bind();
        TabletWorkshopDownloadManager.getInstance(activity).noteResumedActivity(activity);
        if (comingFromCrossNav) {
            // 从工坊切回时将非关键刷新错峰 260ms，让 220ms 过渡动画独占主线程，显著提升顺滑度
            h.scheduleDeferredPostTransitionRefresh();
        } else {
            TabletSteamCloudEnhancer.refreshAll(activity);
            refreshStatus(activity);
            try {
                TabletWorkshopAutoUpdateHelper.maybeAutoCheck(activity);
            } catch (Throwable ignored) {
            }
            try {
                TabletWhatsNewDialog.maybeShow(activity);
            } catch (Throwable ignored) {
            }
        }
    }

    private static int navIdForOrder(int order) {
        switch (order) {
            case 1: return R.id.nav_game;
            case 2: return R.id.nav_mods;
            case 4: return R.id.nav_versions;
            case 5: return R.id.nav_settings;
            case 6: return R.id.nav_about;
            default: return 0;
        }
    }

    public static void onPause(GameSettingsActivity activity) {
        if (activity == null) {
            return;
        }
        TabletDisplayRefreshHelper.onPaused(activity);
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.unbind();
        }
    }

    public static void refreshStatus(final GameSettingsActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        final Context appContext = activity.getApplicationContext();
        STATUS_EXECUTOR.execute(() -> {
            final RailStatusSnapshot computed = collectStatusSnapshot(appContext);
            lastStatusSnapshot = computed;
            new Handler(Looper.getMainLooper()).post(() -> {
                Holder h = HOLDERS.get(activity);
                if (h != null && !activity.isFinishing() && !activity.isDestroyed()) {
                    h.applyRailStatus(computed);
                }
            });
        });
    }

    public static void notifyLocalStateChanged() {
        final Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            for (GameSettingsActivity act : HOLDERS.keySet()) {
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    refreshStatus(act);
                }
            }
        });
    }

    public static void markCachedHdUpdate(Context context, String latestTag) {
        if (context == null) {
            return;
        }
        try {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS_STATUS, Context.MODE_PRIVATE);
            if (TextUtils.isEmpty(latestTag)) {
                sp.edit().remove(KEY_HD_LATEST_TAG).apply();
            } else {
                sp.edit().putString(KEY_HD_LATEST_TAG, latestTag.trim()).apply();
            }
        } catch (Exception ignored) {
        }
        notifyLocalStateChanged();
    }

    public static BadgeSpec computeBadgeSpec(
        int menuOrder,
        TabletWorkshopDownloadManager.ManagerSnapshot dlSnap,
        RailStatusSnapshot status
    ) {
        switch (menuOrder) {
            case 1: // Game
                if (status != null && !status.gameReady) {
                    return BadgeSpec.dot(ExtraSettingsUi.COLOR_WARNING, Color.BLACK);
                }
                return BadgeSpec.hidden();
            case 2: // Mods
                if (status != null && status.enabledModsCount > 0) {
                    return BadgeSpec.count(status.enabledModsCount, ExtraSettingsUi.COLOR_PRIMARY, ExtraSettingsUi.COLOR_ON_PRIMARY);
                }
                return BadgeSpec.hidden();
            case 3: // Workshop：统一角标口径（待处理数优先 → 可更新数 + 活跃任务数）
                int attentionCount = dlSnap != null
                    ? dlSnap.pausedCount + dlSnap.conflictCount + dlSnap.failedCount
                    : 0;
                if (attentionCount > 0) {
                    return BadgeSpec.count(attentionCount, 0xFFB3261E, Color.WHITE);
                }
                int activeTasks = dlSnap != null ? dlSnap.activeCount + dlSnap.queuedCount : 0;
                int updatableCount = status != null ? Math.max(0, status.workshopUpdatableCount) : 0;
                int unified = updatableCount + activeTasks;
                if (unified > 0) {
                    return BadgeSpec.count(unified, ExtraSettingsUi.COLOR_PRIMARY, ExtraSettingsUi.COLOR_ON_PRIMARY);
                }
                return BadgeSpec.hidden();
            case 4: // Versions
                if (status != null && !status.payloadReady) {
                    return BadgeSpec.dot(ExtraSettingsUi.COLOR_ERROR, Color.WHITE);
                }
                return BadgeSpec.hidden();
            case 5: // Diagnostics
                if (status != null && status.hasPendingCrash) {
                    return BadgeSpec.dot(ExtraSettingsUi.COLOR_ERROR, Color.WHITE);
                }
                return BadgeSpec.hidden();
            case 6: // More (Settings / About updates)
                if (status != null && status.hasLauncherUpdate) {
                    return BadgeSpec.dot(ExtraSettingsUi.COLOR_ERROR, Color.WHITE);
                }
                return BadgeSpec.hidden();
            default:
                return BadgeSpec.hidden();
        }
    }

    private static RailStatusSnapshot collectStatusSnapshot(Context context) {
        boolean payloadReady = false;
        boolean profileReady = true;
        try {
            PayloadManager.Status pStatus = new PayloadManager(context).getStatus();
            payloadReady = pStatus != null && pStatus.ready;
        } catch (Exception ignored) {
        }
        try {
            LaunchProfileManager.LaunchProfile prof = new LaunchProfileManager(context).getSelectedProfile();
            if (prof != null) {
                profileReady = prof.ready;
            }
        } catch (Exception ignored) {
        }
        boolean gameReady = payloadReady && profileReady;

        int enabledMods = 0;
        try {
            ExtraSettingsRepository repo = new ExtraSettingsRepository(context);
            JSONObject settings = repo.loadSettingsJson();
            if (repo.isModLoadingEnabled(settings)) {
                List<ExtraSettingsRepository.ModEntry> mods = repo.listInstalledModManifests();
                if (mods != null) {
                    for (ExtraSettingsRepository.ModEntry mod : mods) {
                        if (mod != null && !repo.isModDisabled(settings, mod)) {
                            enabledMods++;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        boolean hasPendingCrash = false;
        try {
            String desc = StartupHealthTracker.describePendingLaunch(context);
            hasPendingCrash = !TextUtils.isEmpty(desc) && !"none".equalsIgnoreCase(desc.trim());
        } catch (Exception ignored) {
        }

        boolean hasLauncherUpdate = false;
        try {
            String cachedTag = context.getSharedPreferences(PREFS_STATUS, Context.MODE_PRIVATE)
                .getString(KEY_HD_LATEST_TAG, "");
            if (!TextUtils.isEmpty(cachedTag)) {
                PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                String currentVer = pi != null && pi.versionName != null ? pi.versionName : "0";
                hasLauncherUpdate = TabletUpdateCheckerHelper.compareVersions(cachedTag, currentVer) > 0;
            }
        } catch (Exception ignored) {
        }

        int workshopUpdatable = 0;
        try {
            java.util.Set<String> taskIds = new java.util.HashSet<>();
            try {
                TabletWorkshopDownloadManager.ManagerSnapshot ds = TabletWorkshopDownloadManager.getInstance(context).getSnapshot();
                if (ds != null && ds.tasks != null) {
                    for (TabletWorkshopDownloadManager.TaskSnapshot t : ds.tasks) {
                        if (t != null && t.publishedFileId != null && !t.publishedFileId.trim().isEmpty()) {
                            taskIds.add(t.publishedFileId.trim());
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            workshopUpdatable = WorkshopUpdateBlockStore.countUpdatableExcludingBlocked(context, taskIds);
        } catch (Exception ignored) {
        }

        return new RailStatusSnapshot(payloadReady, gameReady, enabledMods, hasPendingCrash, hasLauncherUpdate, workshopUpdatable);
    }

    private static final class Holder implements TabletWorkshopDownloadManager.DownloadObserver {
        final GameSettingsActivity activity;
        final TabletWorkshopDownloadManager manager;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        boolean bound = false;

        TabletWorkshopDownloadManager.ManagerSnapshot latestDlSnap;
        RailStatusSnapshot latestStatus = lastStatusSnapshot;

        LinearLayout footerContainer;
        LinearLayout pillView;
        ProgressBar spinner;
        TextView labelView;
        TextView subView;

        LinearLayout launchFab;
        ImageView launchIcon;
        TextView launchText;

        final Runnable refreshModsRunnable = new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing()
                    && !activity.isDestroyed()
                    && activity.currentTabId == R.id.nav_mods) {
                    activity.refreshCurrentScreen();
                }
            }
        };

        final Runnable deferredResumeTasks = new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                if (TabletThemeManager.isThemeTransitioning()) {
                    mainHandler.removeCallbacks(this);
                    mainHandler.postDelayed(this, 320L);
                    return;
                }
                TabletSteamCloudEnhancer.refreshAll(activity);
                refreshStatus(activity);
                try {
                    TabletWorkshopAutoUpdateHelper.maybeAutoCheck(activity);
                } catch (Throwable ignored) {
                }
                try {
                    TabletWhatsNewDialog.maybeShow(activity);
                } catch (Throwable ignored) {
                }
            }
        };

        void scheduleDeferredPostTransitionRefresh() {
            mainHandler.removeCallbacks(deferredResumeTasks);
            mainHandler.postDelayed(deferredResumeTasks, 260L);
        }

        Holder(GameSettingsActivity activity) {
            this.activity = activity;
            this.manager = TabletWorkshopDownloadManager.getInstance(activity);
            this.latestDlSnap = manager.getSnapshot();
        }

        void bind() {
            if (!bound) {
                bound = true;
                manager.addObserver(this);
            } else {
                latestDlSnap = manager.getSnapshot();
                renderAll();
            }
        }

        void unbind() {
            if (bound) {
                bound = false;
                manager.removeObserver(this);
            }
            mainHandler.removeCallbacks(refreshModsRunnable);
            mainHandler.removeCallbacks(deferredResumeTasks);
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
            this.latestDlSnap = snapshot;
            renderAll();
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            if (activity.currentTabId == R.id.nav_mods) {
                sModsDirtyWhileAway = false;
                mainHandler.removeCallbacks(refreshModsRunnable);
                mainHandler.postDelayed(refreshModsRunnable, MODS_REFRESH_DEBOUNCE_MS);
            } else {
                sModsDirtyWhileAway = true;
            }
            refreshStatus(activity);
            Toast.makeText(
                activity,
                TabletUiHelper.tr(
                    activity,
                    "工坊已导入：" + importedName,
                    "工坊已匯入：" + importedName,
                    "Workshop imported: " + importedName
                ),
                Toast.LENGTH_SHORT
            ).show();
        }

        @Override
        public void onDownloadMessage(String message) {
        }

        void applyRailStatus(RailStatusSnapshot status) {
            if (status == null || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            this.latestStatus = status;
            renderAll();
        }

        private void renderAll() {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            NavigationRailView rail = activity.navigationRailView;
            BottomNavigationView bottom = activity.bottomNavigationView;
            if (rail != null) {
                ensureRailHeightFitsFooter(rail);
                ensureFooter(rail);
                updateMenuBadges(rail);
                updateDownloadPill();
                updateLaunchFab();
            }
            if (bottom != null) {
                updateMenuBadges(bottom);
            }
        }

        private void ensureRailHeightFitsFooter(final NavigationRailView rail) {
            int h = rail.getHeight();
            if (h <= 0) {
                rail.post(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed() && rail.getHeight() > 0 && rail.getHeight() < ExtraSettingsUi.dp(activity, 560)) {
                        rail.setItemMinimumHeight(ExtraSettingsUi.dp(activity, 54));
                    }
                });
            } else if (h < ExtraSettingsUi.dp(activity, 560)) {
                rail.setItemMinimumHeight(ExtraSettingsUi.dp(activity, 54));
            }
        }

        private void updateMenuBadges(View navBar) {
            Menu menu;
            if (navBar instanceof NavigationRailView) {
                menu = ((NavigationRailView) navBar).getMenu();
            } else if (navBar instanceof BottomNavigationView) {
                menu = ((BottomNavigationView) navBar).getMenu();
            } else {
                return;
            }
            if (menu == null) {
                return;
            }
            for (int i = 0; i < menu.size(); i++) {
                MenuItem mi = menu.getItem(i);
                if (mi == null) {
                    continue;
                }
                int id = mi.getItemId();
                if (id == 0) {
                    continue;
                }
                BadgeSpec spec = computeBadgeSpec(mi.getOrder(), latestDlSnap, latestStatus);
                if (!spec.visible) {
                    removeNavBadge(navBar, id);
                    continue;
                }
                BadgeDrawable badge = getOrCreateNavBadge(navBar, id);
                if (badge == null) {
                    continue;
                }
                badge.setVisible(true);
                if (spec.showNumber) {
                    badge.setNumber(spec.number);
                } else {
                    badge.clearNumber();
                }
                badge.setBackgroundColor(spec.bgColor);
                badge.setBadgeTextColor(spec.textColor);
            }
        }

        private static BadgeDrawable getOrCreateNavBadge(View navBar, int itemId) {
            if (navBar instanceof NavigationRailView) {
                return ((NavigationRailView) navBar).getOrCreateBadge(itemId);
            }
            if (navBar instanceof BottomNavigationView) {
                return ((BottomNavigationView) navBar).getOrCreateBadge(itemId);
            }
            return null;
        }

        private static void removeNavBadge(View navBar, int itemId) {
            if (navBar instanceof NavigationRailView) {
                ((NavigationRailView) navBar).removeBadge(itemId);
            } else if (navBar instanceof BottomNavigationView) {
                ((BottomNavigationView) navBar).removeBadge(itemId);
            }
        }

        private void updateDownloadPill() {
            if (pillView == null) {
                return;
            }
            TabletWorkshopDownloadManager.ManagerSnapshot snap = latestDlSnap;
            if (snap == null || snap.badgeCount() <= 0) {
                pillView.setVisibility(View.GONE);
                return;
            }
            int count = snap.badgeCount();
            pillView.setVisibility(View.VISIBLE);
            boolean hasAttention = snap.attentionCount() > 0;
            boolean active = snap.anyActiveWork;

            int bgColor;
            int strokeColor;
            int textColor;
            if (hasAttention && !active) {
                bgColor = TabletThemeManager.warningTint(48, 32);
                strokeColor = ExtraSettingsUi.COLOR_WARNING;
                textColor = ExtraSettingsUi.COLOR_WARNING;
            } else {
                bgColor = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                strokeColor = ExtraSettingsUi.COLOR_PRIMARY;
                textColor = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
            }
            pillView.setBackground(TabletUiHelper.makeRoundedBg(
                bgColor,
                strokeColor,
                ExtraSettingsUi.dp(activity, 1),
                ExtraSettingsUi.dp(activity, 14)
            ));
            spinner.setVisibility(active ? View.VISIBLE : View.GONE);
            if (active) {
                labelView.setText(snap.overallPercent > 0 ? (snap.overallPercent + "%") : ("↓ " + count));
                subView.setText(TabletUiHelper.tr(
                    activity,
                    (snap.activeCount + snap.queuedCount) + " 项下载",
                    (snap.activeCount + snap.queuedCount) + " 項下載",
                    (snap.activeCount + snap.queuedCount) + " active"
                ));
            } else {
                labelView.setText("! " + snap.attentionCount());
                subView.setText(TabletUiHelper.tr(activity, "待处理", "待處理", "Pending"));
            }
            labelView.setTextColor(textColor);
            subView.setTextColor(textColor);
        }

        private void updateLaunchFab() {
            if (launchFab == null) {
                return;
            }
            // 游戏页启动卡片内已有「启动游戏」按钮，左侧栏底部不再重复显示独立启动按钮
            if (activity.currentTabId == R.id.nav_game) {
                launchFab.setVisibility(View.GONE);
                return;
            }
            launchFab.setVisibility(View.VISIBLE);
            boolean ready = latestStatus == null || latestStatus.gameReady;
            int bgColor = ready ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_SURFACE_VARIANT;
            int strokeColor = ready ? 0 : ExtraSettingsUi.COLOR_OUTLINE;
            int strokePx = ready ? 0 : ExtraSettingsUi.dp(activity, 1);
            int fgColor = ready ? ExtraSettingsUi.COLOR_ON_PRIMARY : ExtraSettingsUi.COLOR_MUTED;
            launchFab.setBackground(TabletUiHelper.makeRoundedBg(
                bgColor,
                strokeColor,
                strokePx,
                ExtraSettingsUi.dp(activity, 14)
            ));
            launchIcon.setImageTintList(ColorStateList.valueOf(fgColor));
            launchText.setTextColor(fgColor);
            launchText.setText(TabletUiHelper.tr(
                activity,
                ready ? "启动" : "未导入",
                ready ? "啟動" : "未匯入",
                ready ? "Play" : "Setup"
            ));
        }

        private void ensureFooter(NavigationRailView rail) {
            if (footerContainer != null && footerContainer.getParent() == rail) {
                return;
            }
            View existing = rail.findViewWithTag(TAG_RAIL_FOOTER);
            if (existing instanceof LinearLayout) {
                footerContainer = (LinearLayout) existing;
                pillView = footerContainer.findViewWithTag("ws_rail_pill");
                spinner = footerContainer.findViewWithTag("ws_rail_spin");
                labelView = footerContainer.findViewWithTag("ws_rail_lbl");
                subView = footerContainer.findViewWithTag("ws_rail_sub");
                launchFab = footerContainer.findViewWithTag("ws_rail_launch_fab");
                launchIcon = footerContainer.findViewWithTag("ws_rail_launch_icon");
                launchText = footerContainer.findViewWithTag("ws_rail_launch_text");
                return;
            }

            footerContainer = ExtraSettingsUi.vertical(activity);
            footerContainer.setTag(TAG_RAIL_FOOTER);
            footerContainer.setGravity(Gravity.CENTER_HORIZONTAL);

            pillView = ExtraSettingsUi.vertical(activity);
            pillView.setTag("ws_rail_pill");
            pillView.setGravity(Gravity.CENTER_HORIZONTAL);
            pillView.setPadding(
                ExtraSettingsUi.dp(activity, 6),
                ExtraSettingsUi.dp(activity, 7),
                ExtraSettingsUi.dp(activity, 6),
                ExtraSettingsUi.dp(activity, 7)
            );
            pillView.setClickable(true);
            pillView.setFocusable(true);
            ExtraSettingsUi.applyRipple(pillView);
            pillView.setOnClickListener(v -> activity.tabletOpenWorkshopDownloads());

            spinner = new ProgressBar(activity);
            spinner.setTag("ws_rail_spin");
            spinner.setIndeterminate(true);
            int sPx = ExtraSettingsUi.dp(activity, 16);
            LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(sPx, sPx);
            spLp.bottomMargin = ExtraSettingsUi.dp(activity, 2);
            pillView.addView(spinner, spLp);

            labelView = ExtraSettingsUi.text(activity, "", 11.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.BOLD);
            labelView.setTag("ws_rail_lbl");
            labelView.setGravity(Gravity.CENTER);
            labelView.setSingleLine(true);
            pillView.addView(labelView);

            subView = ExtraSettingsUi.text(activity, "", 9.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.NORMAL);
            subView.setTag("ws_rail_sub");
            subView.setGravity(Gravity.CENTER);
            subView.setSingleLine(true);
            pillView.addView(subView);

            pillView.setVisibility(View.GONE);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ExtraSettingsUi.dp(activity, 78),
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            pillLp.bottomMargin = ExtraSettingsUi.dp(activity, 6);
            footerContainer.addView(pillView, pillLp);

            launchFab = ExtraSettingsUi.horizontal(activity);
            launchFab.setTag("ws_rail_launch_fab");
            launchFab.setGravity(Gravity.CENTER);
            launchFab.setClickable(true);
            launchFab.setFocusable(true);
            ExtraSettingsUi.applyRipple(launchFab);
            launchFab.setOnClickListener(v -> activity.launchGame());

            launchIcon = new ImageView(activity);
            launchIcon.setTag("ws_rail_launch_icon");
            launchIcon.setImageResource(R.drawable.ic_ms_play_arrow_24);
            int iconPx = ExtraSettingsUi.dp(activity, 17);
            LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(iconPx, iconPx);
            icLp.setMarginEnd(ExtraSettingsUi.dp(activity, 3));
            launchFab.addView(launchIcon, icLp);

            launchText = ExtraSettingsUi.text(activity, "启动", 12.5f, ExtraSettingsUi.COLOR_ON_PRIMARY, Typeface.BOLD);
            launchText.setTag("ws_rail_launch_text");
            launchText.setSingleLine(true);
            launchFab.addView(launchText);

            LinearLayout.LayoutParams fabLp = new LinearLayout.LayoutParams(
                ExtraSettingsUi.dp(activity, 78),
                ExtraSettingsUi.dp(activity, 40)
            );
            footerContainer.addView(launchFab, fabLp);

            FrameLayout.LayoutParams footerLp = new FrameLayout.LayoutParams(
                ExtraSettingsUi.dp(activity, 82),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
            );
            footerLp.bottomMargin = ExtraSettingsUi.dp(activity, 8);
            rail.addView(footerContainer, footerLp);
        }
    }
}
