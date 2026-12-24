package com.godot.game;

import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Refactored Steam Workshop Downloads & Local Library page.
 * Supports background queue visibility, pause/resume/retry/prioritize,
 * batch controls, conflict resolution, concurrency switching, and library search.
 */
public final class TabletWorkshopDownloadsPage {
    public static final int FILTER_QUEUE = 0;
    public static final int FILTER_ATTENTION = 1;
    public static final int FILTER_LIBRARY = 2;
    public static final int FILTER_ALL = 3;
    public static final int FILTER_UPDATABLE = 4;
    public static final int FILTER_BLOCKED = 5;

    private static final int ROW_HEADER = 0;
    private static final int ROW_TASK = 1;
    private static final int ROW_LIBRARY_ENTRY = 2;
    private static final int ROW_EMPTY = 3;
    private static final int ROW_BLOCKED_ORPHAN = 4;

    private static final int TAB_QUEUE = 0;
    private static final int TAB_ATTENTION = 1;
    private static final int BADGE_ALERT_BG = 0xFFB3261E;

    private static final WeakHashMap<SteamWorkshopActivity, PageController> CONTROLLERS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, DrawerController> DRAWERS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, TextView> HEADER_BADGES = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, Integer> HEADER_UPDATE_COUNTS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, ActivityObserver> ACTIVITY_OBSERVERS = new WeakHashMap<>();

    private static volatile int savedFilter = -1;
    private static volatile String savedLibraryQuery = "";
    private static volatile int savedDrawerTab = TAB_QUEUE;

    private TabletWorkshopDownloadsPage() {
    }

    private static final class ActivityObserver implements TabletWorkshopDownloadManager.DownloadObserver {
        final SteamWorkshopActivity activity;
        String lastStructureKey = "";
        String lastProgressKey = "";
        long lastProgressRefreshAtMs = 0L;

        ActivityObserver(SteamWorkshopActivity activity) {
            this.activity = activity;
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (activity.destroyed || snap == null) {
                return;
            }
            updateHeaderBadge(activity, snap);
            StringBuilder structSb = new StringBuilder();
            StringBuilder progSb = new StringBuilder();
            for (TabletWorkshopDownloadManager.TaskSnapshot t : snap.tasks) {
                structSb.append(t.publishedFileId).append(':').append(t.state.ordinal()).append(':').append(t.queuePosition).append(';');
                progSb.append(t.publishedFileId).append(':').append(t.percent).append(':').append(t.indeterminate ? 1 : 0).append(';');
            }
            String structKey = structSb.toString();
            String progKey = progSb.toString();
            long now = System.currentTimeMillis();
            if (!structKey.equals(lastStructureKey)) {
                lastStructureKey = structKey;
                lastProgressKey = progKey;
                lastProgressRefreshAtMs = now;
                activity.tabletRefreshLocalControls();
            } else if (!progKey.equals(lastProgressKey) && (now - lastProgressRefreshAtMs) >= 350L) {
                lastProgressKey = progKey;
                lastProgressRefreshAtMs = now;
                activity.tabletRefreshLocalControls();
            }
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
            if (activity.destroyed) {
                return;
            }
            activity.tabletRequestLibraryRefresh();
            if (!android.text.TextUtils.isEmpty(fileNotice)) {
                activity.tabletShowToast(importedName + ": " + fileNotice);
            } else {
                activity.tabletShowToast(TabletUiHelper.tr(
                    activity,
                    "已导入：" + importedName,
                    "已匯入：" + importedName,
                    "Installed: " + importedName
                ));
            }
        }

        @Override
        public void onDownloadMessage(String message) {
            if (!activity.destroyed && !android.text.TextUtils.isEmpty(message)) {
                activity.tabletShowToast(message);
            }
        }
    }

    public static void attachActivity(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        if (ACTIVITY_OBSERVERS.containsKey(activity)) {
            return;
        }
        ActivityObserver obs = new ActivityObserver(activity);
        ACTIVITY_OBSERVERS.put(activity, obs);
        TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        manager.noteResumedActivity(activity);
        manager.addObserver(obs);
    }

    public static void onWorkshopActivityBackPressed(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        TabletWorkshopDownloadManager.ManagerSnapshot snap = TabletWorkshopDownloadManager.getInstance(activity).getSnapshot();
        if (snap.anyActiveWork) {
            int total = snap.activeCount + snap.queuedCount;
            activity.tabletShowToast(TabletUiHelper.tr(
                activity,
                total + " 个创意工坊任务已转入后台继续下载",
                total + " 個創意工坊任務已轉入背景繼續下載",
                total + " Workshop download(s) continuing in background"
            ));
        }
    }

    /** Back key: close the download manager drawer first if it is open. */
    public static boolean handleBackPressed(SteamWorkshopActivity activity) {
        if (activity == null) {
            return false;
        }
        DrawerController dc = DRAWERS.remove(activity);
        if (dc != null) {
            dc.close(true);
            return true;
        }
        return false;
    }

    public static boolean isDownloadManagerOpen(SteamWorkshopActivity activity) {
        return activity != null && DRAWERS.containsKey(activity);
    }

    /** 旋转前记录下载抽屉的页签与列表滚动位置。 */
    public static int[] captureRotationState(SteamWorkshopActivity activity) {
        DrawerController drawer = DRAWERS.get(activity);
        if (drawer == null || drawer.taskList == null) {
            return null;
        }
        int position = 0;
        int offset = 0;
        RecyclerView.LayoutManager manager = drawer.taskList.getLayoutManager();
        if (manager instanceof LinearLayoutManager) {
            LinearLayoutManager linear = (LinearLayoutManager) manager;
            int first = linear.findFirstVisibleItemPosition();
            if (first != RecyclerView.NO_POSITION) {
                position = first;
                View child = linear.findViewByPosition(first);
                if (child != null) {
                    offset = child.getTop() - drawer.taskList.getPaddingTop();
                }
            }
        }
        return new int[]{drawer.activeTab, position, offset};
    }

    /** 旋转后恢复下载抽屉的页签与列表滚动位置。 */
    public static void applyRotationState(SteamWorkshopActivity activity, int[] state) {
        if (activity == null || state == null) {
            return;
        }
        final DrawerController drawer = DRAWERS.get(activity);
        if (drawer == null) {
            return;
        }
        if (drawer.activeTab != state[0]) {
            drawer.selectTab(state[0]);
        }
        final int position = state[1];
        final int offset = state[2];
        if (position > 0 && drawer.taskList != null) {
            drawer.taskList.post(new Runnable() {
                @Override
                public void run() {
                    RecyclerView.LayoutManager manager = drawer.taskList.getLayoutManager();
                    if (manager instanceof LinearLayoutManager) {
                        ((LinearLayoutManager) manager).scrollToPositionWithOffset(position, offset);
                    }
                }
            });
        }
    }

    /** Opens the right-side download manager drawer above the current workshop screen. */
    public static void showDownloadManager(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed || activity.isFinishing()) {
            return;
        }
        DrawerController existing = DRAWERS.remove(activity);
        if (existing != null) {
            existing.detach();
        }
        DrawerController controller = new DrawerController(activity);
        DRAWERS.put(activity, controller);
        controller.show();
    }

    public static void hideDownloadManager(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        DrawerController dc = DRAWERS.remove(activity);
        if (dc != null) {
            dc.close(false);
        }
    }

    public static void maybeRequestNotificationPermission(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed || android.os.Build.VERSION.SDK_INT < 33) {
            return;
        }
        try {
            if (activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0) {
                return;
            }
            android.content.SharedPreferences sp = activity.getSharedPreferences("tablet_workshop_prefs", Context.MODE_PRIVATE);
            if (sp.getBoolean("asked_notif_perm", false)) {
                return;
            }
            sp.edit().putBoolean("asked_notif_perm", true).apply();
            activity.requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 4102);
        } catch (Exception ignored) {
        }
    }

    public static void handleDownloadClick(
        final SteamWorkshopActivity activity,
        final SteamWorkshopCatalog.Item item,
        final boolean checkPrerequisites
    ) {
        if (activity == null || activity.destroyed || !activity.libraryReady || item == null) {
            return;
        }
        String id = item.getPublishedFileId();
        if (TextUtils.isEmpty(id)) {
            return;
        }
        TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        manager.noteResumedActivity(activity);
        if (manager.isItemBusy(id)) {
            showDownloadManager(activity);
            return;
        }
        maybeRequestNotificationPermission(activity);
        String preferred = TabletWorkshopDownloadManager.sanitizeBranch(activity.tabletResolvePreferredBranch());
        boolean needAskBranch = TextUtils.isEmpty(preferred);
        boolean useStation = SteamWorkshopPreferences.isSupplyStationEnabled(activity);
        SteamWorkshopDownloader.BranchOption baseOption = new SteamWorkshopDownloader.BranchOption(
            preferred,
            "",
            "",
            useStation ? TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION : "",
            "",
            "",
            "",
            0L,
            "",
            0L
        );
        manager.enqueueInteractive(
            item,
            baseOption,
            false,
            checkPrerequisites,
            needAskBranch,
            null
        );
    }

    public static void handleUpdateClick(
        final SteamWorkshopActivity activity,
        final SteamWorkshopLibrary.Entry entry,
        final SteamWorkshopCatalog.Item item
    ) {
        if (activity == null || activity.destroyed || !activity.libraryReady || item == null) {
            return;
        }
        if (entry == null) {
            handleDownloadClick(activity, item, true);
            return;
        }
        String id = item.getPublishedFileId();
        if (TextUtils.isEmpty(id)) {
            return;
        }
        TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        manager.noteResumedActivity(activity);
        if (manager.isItemBusy(id)) {
            showDownloadManager(activity);
            return;
        }
        maybeRequestNotificationPermission(activity);
        boolean installedFromStation = TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION.equals(entry.resolutionSource);
        String branch = TabletWorkshopDownloadManager.sanitizeBranch(entry.workshopBranch);
        if (!installedFromStation && "legacy".equals(entry.branchMode)) {
            String inferred = TabletWorkshopDownloadManager.sanitizeBranch(activity.tabletResolvePreferredBranch());
            if (!inferred.isEmpty()) {
                branch = inferred;
            }
        }
        boolean useStation = installedFromStation || SteamWorkshopPreferences.isSupplyStationEnabled(activity);
        // v1.5.9: 更新已安装的同工坊 ID 模组时，即使来源在 Steam <-> 补给站之间切换也默认自动覆盖
        boolean updateExisting = true;
        boolean needAskBranch = branch.isEmpty();
        SteamWorkshopDownloader.BranchOption baseOption = new SteamWorkshopDownloader.BranchOption(
            branch,
            "",
            "",
            useStation ? TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION : "",
            "",
            "",
            "",
            0L,
            "",
            0L
        );
        manager.enqueueInteractive(
            item,
            baseOption,
            updateExisting,
            false,
            needAskBranch,
            null
        );
    }

    public static void handleQueueRequiredDownloads(
        final SteamWorkshopActivity activity,
        final List<SteamWorkshopCatalog.RequiredItem> missing,
        final SteamWorkshopCatalog.Item item
    ) {
        if (activity == null || item == null) {
            return;
        }
        maybeRequestNotificationPermission(activity);
        String preferred = TabletWorkshopDownloadManager.sanitizeBranch(activity.tabletResolvePreferredBranch());
        boolean needAskBranch = preferred.isEmpty();
        boolean useStation = SteamWorkshopPreferences.isSupplyStationEnabled(activity);
        SteamWorkshopDownloader.BranchOption baseOption = new SteamWorkshopDownloader.BranchOption(
            preferred,
            "",
            "",
            useStation ? TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION : "",
            "",
            "",
            "",
            0L,
            "",
            0L
        );
        TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        manager.noteResumedActivity(activity);
        manager.enqueuePrerequisitesAndContinue(
            missing,
            item,
            baseOption,
            needAskBranch,
            null
        );
    }

    public static boolean showGlobalPromptOnActivity(
        final android.app.Activity host,
        final TabletWorkshopDownloadManager manager,
        final TabletWorkshopDownloadManager.PendingPrompt prompt
    ) {
        if (host == null || host.isFinishing() || host.isDestroyed() || manager == null || prompt == null || prompt.item == null) {
            return false;
        }
        try {
            final Context dialogCtx = new android.view.ContextThemeWrapper(host, R.style.Theme_Sts2ExtraSettings);
            final boolean[] answered = { false };

            if (prompt.isSupplyFallback) {
                LinearLayout content = ExtraSettingsUi.vertical(dialogCtx);
                content.setPadding(ExtraSettingsUi.dp(dialogCtx, 20), ExtraSettingsUi.dp(dialogCtx, 10), ExtraSettingsUi.dp(dialogCtx, 20), 0);
                content.addView(ExtraSettingsUi.body(
                    dialogCtx,
                    TabletUiHelper.tr(
                        dialogCtx,
                        "未登录 Steam 时直接连接较不稳定。是否临时改用「免登录补给站」重新下载「" + prompt.item.getTitle() + "」？",
                        "未登入 Steam 時直接連線較不穩定。是否臨時改用「免登入補給站」重新下載「" + prompt.item.getTitle() + "」？",
                        "Steam anonymous download is unstable without signing in. Retry \"" + prompt.item.getTitle() + "\" via Spire Supply Station?"
                    )
                ));
                if (!TextUtils.isEmpty(prompt.failureDetail)) {
                    TextView reasonTv = ExtraSettingsUi.caption(
                        dialogCtx,
                        TabletUiHelper.tr(dialogCtx, "原因：", "原因：", "Reason: ") + prompt.failureDetail
                    );
                    LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    rLp.topMargin = ExtraSettingsUi.dp(dialogCtx, 8);
                    content.addView(reasonTv, rLp);
                }
                androidx.appcompat.app.AlertDialog dlg = new MaterialAlertDialogBuilder(dialogCtx)
                    .setTitle(TabletUiHelper.tr(dialogCtx, "Steam 匿名下载未成功", "Steam 匿名下載未成功", "Steam anonymous download failed"))
                    .setView(content)
                    .setNegativeButton(android.R.string.cancel, (d, w) -> {
                        answered[0] = true;
                        manager.cancelTask(prompt.item.getPublishedFileId());
                    })
                    .setNeutralButton(TabletUiHelper.tr(dialogCtx, "仅本次使用", "僅本次使用", "Once only"), (d, w) -> {
                        answered[0] = true;
                        manager.retryWithSupplyStation(prompt.item.getPublishedFileId(), false);
                    })
                    .setPositiveButton(TabletUiHelper.tr(dialogCtx, "开启补给站并重试", "開啟補給站並重試", "Enable & Retry"), (d, w) -> {
                        answered[0] = true;
                        manager.retryWithSupplyStation(prompt.item.getPublishedFileId(), true);
                    })
                    .setOnDismissListener(d -> {
                        prompt.showing = false;
                        boolean deferred = manager.consumePromptDeferFlag();
                        if (!answered[0] && !deferred) {
                            // 关闭弹窗时保留任务为失败态，避免用户误丢队列
                            manager.pauseTask(prompt.item.getPublishedFileId());
                        }
                        if (!deferred) {
                            manager.tryPresentPendingPromptOnForeground();
                        }
                    })
                    .create();
                manager.setActivePromptDialog(host, dlg);
                dlg.show();
                return true;
            }

            if (prompt.isPrereq) {
                LinearLayout content = ExtraSettingsUi.vertical(dialogCtx);
                content.setPadding(ExtraSettingsUi.dp(dialogCtx, 20), ExtraSettingsUi.dp(dialogCtx, 8), ExtraSettingsUi.dp(dialogCtx, 20), 0);
                content.addView(ExtraSettingsUi.body(
                    dialogCtx,
                    TabletUiHelper.tr(
                        dialogCtx,
                        "「" + prompt.item.getTitle() + "」需要以下前置 Mod 才能正常运行：",
                        "「" + prompt.item.getTitle() + "」需要以下前置 Mod 才能正常執行：",
                        "\"" + prompt.item.getTitle() + "\" requires these Workshop items:"
                    )
                ));
                if (prompt.missing != null) {
                    for (SteamWorkshopCatalog.RequiredItem req : prompt.missing) {
                        if (req == null) continue;
                        TextView row = ExtraSettingsUi.text(
                            dialogCtx,
                            "• " + (!TextUtils.isEmpty(req.getTitle()) ? req.getTitle() : ("#" + req.getPublishedFileId())),
                            13f,
                            ExtraSettingsUi.COLOR_PRIMARY,
                            Typeface.BOLD
                        );
                        row.setPadding(0, ExtraSettingsUi.dp(dialogCtx, 6), 0, ExtraSettingsUi.dp(dialogCtx, 2));
                        content.addView(row);
                    }
                }

                ScrollView sv = new ScrollView(dialogCtx);
                sv.addView(content);

                androidx.appcompat.app.AlertDialog dlg = new MaterialAlertDialogBuilder(dialogCtx)
                    .setTitle(TabletUiHelper.tr(dialogCtx, "缺少前置 Mod", "缺少前置 Mod", "Missing Required Mods"))
                    .setView(sv)
                    .setNegativeButton(android.R.string.cancel, (d, w) -> {
                        answered[0] = true;
                        manager.cancelTask(prompt.item.getPublishedFileId());
                    })
                    .setNeutralButton(TabletUiHelper.tr(dialogCtx, "仅下载当前", "僅下載目前", "Current Only"), (d, w) -> {
                        answered[0] = true;
                        manager.continueAfterPrereqConfirmed(prompt.item.getPublishedFileId(), prompt.baseOption, prompt.needAskBranch, null);
                    })
                    .setPositiveButton(TabletUiHelper.tr(dialogCtx, "一并下载前置", "一併下載前置", "Download All"), (d, w) -> {
                        answered[0] = true;
                        manager.enqueuePrerequisitesAndContinue(prompt.missing, prompt.item, prompt.baseOption, prompt.needAskBranch, null);
                    })
                    .setOnDismissListener(d -> {
                        prompt.showing = false;
                        boolean deferred = manager.consumePromptDeferFlag();
                        if (!answered[0] && !deferred) {
                            boolean hostClosing = host.isFinishing()
                                || host.isDestroyed()
                                || manager.getUsableForegroundActivity() != host;
                            if (!hostClosing) {
                                manager.cancelTask(prompt.item.getPublishedFileId());
                            }
                        }
                        manager.tryPresentPendingPromptOnForeground();
                    })
                    .show();
                manager.setActivePromptDialog(host, dlg);
                return dlg != null;
            }

            if (prompt.branchOptions == null || prompt.branchOptions.isEmpty()) {
                return false;
            }
            CharSequence[] labels = new CharSequence[prompt.branchOptions.size()];
            for (int i = 0; i < prompt.branchOptions.size(); i++) {
                SteamWorkshopDownloader.BranchOption opt = prompt.branchOptions.get(i);
                String branch = TextUtils.isEmpty(opt.getBranch()) ? "public" : opt.getBranch();
                String source = TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION.equals(opt.getSource())
                    ? TabletUiHelper.tr(dialogCtx, "补给站", "補給站", "Mirror")
                    : "Steam";
                String size = opt.getFileSizeBytes() > 0L
                    ? (" · " + TabletWorkshopDownloadManager.formatBytes(opt.getFileSizeBytes()))
                    : "";
                labels[i] = branch + " (" + source + ")" + size;
            }
            androidx.appcompat.app.AlertDialog dlg = new MaterialAlertDialogBuilder(dialogCtx)
                .setTitle(TabletUiHelper.tr(dialogCtx, "选择下载分支", "選擇下載分支", "Select Download Branch"))
                .setItems(labels, (d, which) -> {
                    answered[0] = true;
                    manager.confirmBranchOption(prompt.item.getPublishedFileId(), prompt.branchOptions.get(which));
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    answered[0] = true;
                    manager.cancelTask(prompt.item.getPublishedFileId());
                })
                .setOnDismissListener(d -> {
                    prompt.showing = false;
                    boolean deferred = manager.consumePromptDeferFlag();
                    if (!answered[0] && !deferred) {
                        boolean hostClosing = host.isFinishing()
                            || host.isDestroyed()
                            || manager.getUsableForegroundActivity() != host;
                        if (!hostClosing) {
                            manager.cancelTask(prompt.item.getPublishedFileId());
                        }
                    }
                    manager.tryPresentPendingPromptOnForeground();
                })
                .show();
            manager.setActivePromptDialog(host, dlg);
            return dlg != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void enqueueAllUpdatable(SteamWorkshopActivity activity, List<SteamWorkshopLibrary.Entry> updatable) {
        if (activity == null || updatable == null || updatable.isEmpty()) {
            return;
        }
        List<SteamWorkshopCatalog.Item> items = new ArrayList<>();
        List<SteamWorkshopDownloader.BranchOption> options = new ArrayList<>();
        String preferred = activity.tabletResolvePreferredBranch();
        for (SteamWorkshopLibrary.Entry entry : updatable) {
            if (entry == null || TextUtils.isEmpty(entry.publishedFileId)) {
                continue;
            }
            int appId = 2868840;
            try {
                if (!TextUtils.isEmpty(entry.appId)) {
                    appId = Integer.parseInt(entry.appId.trim());
                }
            } catch (Exception ignored) {
            }
            long updatedSec = entry.remoteUpdatedAtMs > 0L
                ? entry.remoteUpdatedAtMs / 1000L
                : entry.installedRemoteUpdatedAtMs / 1000L;
            items.add(new SteamWorkshopCatalog.Item(
                appId,
                entry.publishedFileId,
                entry.title != null ? entry.title : ("Workshop #" + entry.publishedFileId),
                "",
                entry.description != null ? entry.description : "",
                entry.previewUrl != null ? entry.previewUrl : "",
                0L,
                entry.fileSizeBytes,
                0,
                0,
                updatedSec
            ));
            boolean fromStation = TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION.equals(entry.resolutionSource);
            String branch = !TextUtils.isEmpty(entry.workshopBranch)
                ? entry.workshopBranch
                : (!TextUtils.isEmpty(preferred) ? preferred : "public");
            boolean useStation = fromStation || SteamWorkshopPreferences.isSupplyStationEnabled(activity);
            options.add(new SteamWorkshopDownloader.BranchOption(
                branch,
                "",
                "",
                useStation ? TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION : "",
                "",
                "",
                "",
                0L,
                "",
                0L
            ));
        }
        int added = TabletWorkshopDownloadManager.getInstance(activity).enqueueBatchItems(items, options, true);
        if (added > 0) {
            maybeRequestNotificationPermission(activity);
            activity.tabletShowToast(TabletUiHelper.tr(
                activity,
                "已将 " + added + " 个更新加入后台下载队列",
                "已將 " + added + " 個更新加入背景下載佇列",
                "Queued " + added + " mod update(s)"
            ));
        }
    }

    private static final class RowItem {
        final int type;
        final String key;
        final TabletWorkshopDownloadManager.TaskSnapshot task;
        final SteamWorkshopLibrary.Entry entry;
        final String label;

        RowItem(int type, String key, TabletWorkshopDownloadManager.TaskSnapshot task, SteamWorkshopLibrary.Entry entry, String label) {
            this.type = type;
            this.key = key;
            this.task = task;
            this.entry = entry;
            this.label = label;
        }
    }

    public static View buildDownloadsScreen(final SteamWorkshopActivity activity, final Runnable onBack) {
        LinearLayout screen = ExtraSettingsUi.vertical(activity);
        screen.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);

        View appBar = activity.tabletBuildAppBar(true, R.string.workshop_downloads_title, onBack, false);
        screen.addView(appBar);

        PageController controller = new PageController(activity, screen);
        CONTROLLERS.put(activity, controller);
        controller.bind();
        controller.attachTopBarActions(appBar);
        return screen;
    }

    public static void refresh(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        PageController controller = CONTROLLERS.get(activity);
        if (controller != null) {
            controller.render(TabletWorkshopDownloadManager.getInstance(activity).getSnapshot());
        }
        DrawerController drawer = DRAWERS.get(activity);
        if (drawer != null) {
            drawer.render(TabletWorkshopDownloadManager.getInstance(activity).getSnapshot());
        }
    }

    public static void onActivityDestroyed(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        PageController controller = CONTROLLERS.remove(activity);
        if (controller != null) {
            controller.unbind();
        }
        DrawerController drawer = DRAWERS.remove(activity);
        if (drawer != null) {
            drawer.detach();
        }
        ActivityObserver obs = ACTIVITY_OBSERVERS.remove(activity);
        if (obs != null) {
            TabletWorkshopDownloadManager.getInstance(activity).removeObserver(obs);
        }
        HEADER_BADGES.remove(activity);
        HEADER_UPDATE_COUNTS.remove(activity);
    }

    public static void attachHeaderDownloadsBadge(
        final SteamWorkshopActivity activity,
        LinearLayout actionsRow,
        MaterialButton downloadsButton
    ) {
        if (activity == null || actionsRow == null || downloadsButton == null) {
            return;
        }
        int idx = actionsRow.indexOfChild(downloadsButton);
        if (idx < 0) {
            return;
        }
        ViewGroup.LayoutParams existingLp = downloadsButton.getLayoutParams();
        int btnWidth = existingLp != null && existingLp.width > 0
            ? existingLp.width
            : ExtraSettingsUi.dp(activity, 44);
        int btnHeight = existingLp != null && existingLp.height > 0
            ? existingLp.height
            : ExtraSettingsUi.dp(activity, 44);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(btnWidth, btnHeight);
        if (existingLp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) existingLp;
            wrapLp.setMargins(mlp.leftMargin, mlp.topMargin, mlp.rightMargin, mlp.bottomMargin);
        }

        FrameLayout wrap = new FrameLayout(activity);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        actionsRow.setClipChildren(false);
        actionsRow.removeViewAt(idx);
        wrap.addView(downloadsButton, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        TextView badge = ExtraSettingsUi.text(activity, "", 10f, Color.WHITE, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setMinWidth(ExtraSettingsUi.dp(activity, 16));
        badge.setPadding(ExtraSettingsUi.dp(activity, 4), 0, ExtraSettingsUi.dp(activity, 4), 0);
        badge.setVisibility(View.GONE);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ExtraSettingsUi.dp(activity, 16),
            Gravity.TOP | Gravity.END
        );
        bLp.topMargin = ExtraSettingsUi.dp(activity, 2);
        bLp.setMarginEnd(ExtraSettingsUi.dp(activity, 2));
        wrap.addView(badge, bLp);

        actionsRow.addView(wrap, idx, wrapLp);
        HEADER_BADGES.put(activity, badge);
        refreshHeaderUpdateBadge(activity);
    }

    /** 需处理任务数：失败 + 冲突 + 已暂停（与抽屉「待处理/暂停」Tab 一致）。 */
    public static int attentionTaskCount(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        if (snap == null) {
            return 0;
        }
        return snap.pausedCount + snap.conflictCount + snap.failedCount;
    }

    /** 活跃任务数：下载中 + 排队中。 */
    public static int activeTaskCount(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        if (snap == null) {
            return 0;
        }
        return snap.activeCount + snap.queuedCount;
    }

    /** 统一角标口径：有待处理任务 → 待处理数（红底）；否则 → 可更新 MOD 数 + 活跃任务数（绿底）。 */
    public static int unifiedBadgeCount(int updatable, TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        int attention = attentionTaskCount(snap);
        if (attention > 0) {
            return attention;
        }
        return Math.max(0, updatable) + activeTaskCount(snap);
    }

    public static boolean unifiedBadgeIsAlert(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        return attentionTaskCount(snap) > 0;
    }

    /** 可更新的已安装工坊 MOD（扣除已屏蔽，要求已安装到本地）。活动库未就绪时直接从本地工坊库读取。 */
    public static List<SteamWorkshopLibrary.Entry> collectUpdatables(SteamWorkshopActivity activity) {
        List<SteamWorkshopLibrary.Entry> out = new ArrayList<>();
        if (activity == null) {
            return out;
        }
        Set<String> seen = new HashSet<>();
        try {
            if (activity.libraryReady) {
                List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
                if (entries != null) {
                    for (SteamWorkshopLibrary.Entry entry : entries) {
                        if (entry == null) {
                            continue;
                        }
                        if (!WorkshopUpdateBlockStore.isUpdatableExcludingBlocked(activity, entry)) {
                            continue;
                        }
                        if (!activity.tabletIsLibraryEntryInstalled(entry)) {
                            continue;
                        }
                        out.add(entry);
                        String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
                        if (!id.isEmpty()) {
                            seen.add(id);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // 刚检查出的更新结果会先落到本地库，活动缓存可能还没刷新：
        // 这里再从磁盘真源补齐缺失项，避免「提示 5 个更新却只列出 4 个」。
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(activity);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null) {
                return out;
            }
            SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            java.io.File scopeRoot = scope != null ? scope.rootDir : null;
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry == null) {
                    continue;
                }
                String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
                if (!id.isEmpty() && seen.contains(id)) {
                    continue;
                }
                if (!WorkshopUpdateBlockStore.isUpdatableExcludingBlocked(activity, entry)) {
                    continue;
                }
                if (!WorkshopUpdateBlockStore.isInstalledLocally(activity, entry, scopeRoot)) {
                    continue;
                }
                out.add(entry);
                if (!id.isEmpty()) {
                    seen.add(id);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static java.util.Set<String> taskIdSet(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        if (snap != null && snap.tasks != null) {
            for (TabletWorkshopDownloadManager.TaskSnapshot t : snap.tasks) {
                if (t != null && t.publishedFileId != null) {
                    String id = t.publishedFileId.trim();
                    if (!id.isEmpty()) {
                        ids.add(id);
                    }
                }
            }
        }
        return ids;
    }

    /** 可更新 MOD 列表，排除下载管理里已有同 ID 任务的条目（任意任务状态），避免同一 MOD 重复出现在两处。 */
    public static List<SteamWorkshopLibrary.Entry> collectUpdatablesExcludingTasks(
        SteamWorkshopActivity activity,
        TabletWorkshopDownloadManager.ManagerSnapshot snap
    ) {
        List<SteamWorkshopLibrary.Entry> all = collectUpdatables(activity);
        java.util.Set<String> ids = taskIdSet(snap);
        if (ids.isEmpty()) {
            return all;
        }
        List<SteamWorkshopLibrary.Entry> out = new ArrayList<>();
        for (SteamWorkshopLibrary.Entry entry : all) {
            if (entry == null) {
                continue;
            }
            String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
            if (!id.isEmpty() && ids.contains(id)) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    public static int remainingUpdatableCount(SteamWorkshopActivity activity, TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        return collectUpdatablesExcludingTasks(activity, snap).size();
    }

    /** 自动/手动更新检查完成后：刷新已打开的工坊页面本地库与顶栏角标。 */
    public static void onWorkshopUpdateCheckFinished() {
        try {
            List<SteamWorkshopActivity> activities = new ArrayList<>(ACTIVITY_OBSERVERS.keySet());
            for (SteamWorkshopActivity act : activities) {
                if (act == null) {
                    continue;
                }
                try {
                    act.tabletRequestLibraryRefresh();
                } catch (Throwable ignored) {
                }
                try {
                    refreshHeaderUpdateBadge(act);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 重新统计本地已安装工坊 MOD 的可更新数（扣除已屏蔽），并刷新工坊顶栏下载图标徽章。 */
    public static void refreshHeaderUpdateBadge(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        int updatable = 0;
        try {
            updatable = WorkshopUpdateBlockStore.countUpdatableExcludingBlocked(activity);
        } catch (Throwable ignored) {
        }
        HEADER_UPDATE_COUNTS.put(activity, updatable);
        updateHeaderBadge(activity, TabletWorkshopDownloadManager.getInstance(activity).getSnapshot());
    }

    public static void updateHeaderBadge(SteamWorkshopActivity activity, TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        TextView badge = HEADER_BADGES.get(activity);
        if (badge == null || snap == null) {
            return;
        }
        int updatable = remainingUpdatableCount(activity, snap);
        int count = unifiedBadgeCount(updatable, snap);
        if (count <= 0) {
            badge.setVisibility(View.GONE);
            return;
        }
        badge.setText(count > 99 ? "99+" : String.valueOf(count));
        boolean alert = unifiedBadgeIsAlert(snap);
        int bgColor = alert ? BADGE_ALERT_BG : ExtraSettingsUi.COLOR_PRIMARY;
        int textColor = alert ? Color.WHITE : ExtraSettingsUi.COLOR_ON_PRIMARY;
        badge.setTextColor(textColor);
        badge.setBackground(TabletUiHelper.makeRoundedBg(bgColor, 0, 0, ExtraSettingsUi.dp(activity, 999)));
        badge.setVisibility(View.VISIBLE);
    }

    /**
     * Renders list/detail download controls backed by TabletWorkshopDownloadManager.
     * Returns null when there is no active/paused/failed/conflict task for this item so
     * SteamWorkshopActivity renders its default Installed/Download/Update button.
     */
    public static View buildItemDownloadControl(
        final SteamWorkshopActivity activity,
        final SteamWorkshopCatalog.Item item,
        boolean wide
    ) {
        if (activity == null || item == null) {
            return null;
        }
        final TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        final TabletWorkshopDownloadManager.TaskSnapshot snap = manager.getTaskSnapshot(item.getPublishedFileId());
        if (snap == null || snap.state == TabletWorkshopDownloadManager.TaskState.COMPLETED || snap.state == TabletWorkshopDownloadManager.TaskState.CANCELLED) {
            return null;
        }

        if (snap.state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION) {
            if (wide) {
                TextView pill = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "处理冲突 (" + snap.conflictCount + ")", "處理衝突 (" + snap.conflictCount + ")", "Resolve Conflict"),
                    TabletThemeManager.warningTint(46, 30),
                    ExtraSettingsUi.COLOR_WARNING,
                    ExtraSettingsUi.COLOR_WARNING
                );
                pill.setOnClickListener(v -> showDownloadManager(activity));
                return pill;
            }
            MaterialButton warn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_error_outline_24);
            warn.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_WARNING));
            warn.setOnClickListener(v -> showDownloadManager(activity));
            return warn;
        }

        if (snap.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
            if (wide) {
                TextView pill = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "下载失败 · 点击重试", "下載失敗 · 點擊重試", "Failed · Retry"),
                    TabletThemeManager.errorTint(42, 24),
                    ExtraSettingsUi.COLOR_ERROR,
                    ExtraSettingsUi.COLOR_ERROR
                );
                pill.setOnClickListener(v -> manager.retryTask(snap.publishedFileId));
                return pill;
            }
            MaterialButton retry = ExtraSettingsUi.iconButton(activity, R.drawable.ic_ms_refresh_24);
            retry.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_ERROR));
            retry.setOnClickListener(v -> manager.retryTask(snap.publishedFileId));
            return retry;
        }

        if (snap.state == TabletWorkshopDownloadManager.TaskState.PAUSED) {
            if (wide) {
                TextView pill = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "已暂停 · 继续下载", "已暫停 · 繼續下載", "Paused · Resume"),
                    ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                    ExtraSettingsUi.COLOR_PRIMARY,
                    ExtraSettingsUi.COLOR_PRIMARY
                );
                pill.setOnClickListener(v -> manager.resumeTask(snap.publishedFileId));
                return pill;
            }
            MaterialButton resume = ExtraSettingsUi.iconButton(activity, R.drawable.ic_ms_play_arrow_24);
            resume.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
            resume.setOnClickListener(v -> manager.resumeTask(snap.publishedFileId));
            return resume;
        }

        // Running / Queued
        if (wide) {
            String label;
            if (snap.state == TabletWorkshopDownloadManager.TaskState.QUEUED) {
                label = TabletUiHelper.tr(activity, "排队中 #" + snap.queuePosition + " · 管理", "排隊中 #" + snap.queuePosition + " · 管理", "Queued #" + snap.queuePosition);
            } else if (snap.state == TabletWorkshopDownloadManager.TaskState.IMPORTING) {
                label = TabletUiHelper.tr(activity, "正在导入本地...", "正在匯入本機...", "Importing...");
            } else if (snap.indeterminate) {
                label = TabletUiHelper.tr(activity, "准备下载...", "準備下載...", "Downloading...");
            } else {
                String spd = TabletWorkshopDownloadManager.formatSpeed(snap.bytesPerSec);
                label = snap.percent + "%" + (spd.isEmpty() ? "" : " · " + spd) + " · " + TabletUiHelper.tr(activity, "队列", "佇列", "Queue");
            }
            TextView pill = buildPillButton(
                activity,
                label,
                ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                ExtraSettingsUi.COLOR_PRIMARY,
                ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
            );
            pill.setOnClickListener(v -> showDownloadManager(activity));
            return pill;
        }

        FrameLayout box = new FrameLayout(activity);
        int size = ExtraSettingsUi.dp(activity, 44);
        box.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        ProgressBar ring = new ProgressBar(activity);
        ring.setIndeterminate(true);
        int pSize = ExtraSettingsUi.dp(activity, 28);
        box.addView(ring, new FrameLayout.LayoutParams(pSize, pSize, Gravity.CENTER));
        TextView pct = ExtraSettingsUi.text(
            activity,
            snap.state == TabletWorkshopDownloadManager.TaskState.QUEUED
                ? ("#" + snap.queuePosition)
                : (snap.indeterminate ? "…" : (snap.percent + "%")),
            9.5f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        pct.setGravity(Gravity.CENTER);
        box.addView(pct, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> showDownloadManager(activity));
        return box;
    }

    private static void injectConcurrencyPillIntoAppBar(final SteamWorkshopActivity activity, View appBar) {
        if (!(appBar instanceof FrameLayout) || ((FrameLayout) appBar).getChildCount() == 0) {
            return;
        }
        View first = ((FrameLayout) appBar).getChildAt(0);
        if (!(first instanceof LinearLayout)) {
            return;
        }
        final LinearLayout row = (LinearLayout) first;
        final TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        // v1.5.4: 下载管理页顶栏联动通道切换胶囊（免登录补给站 ⇄ Steam 直连）
        final TextView channelPill = buildPillButton(
            activity,
            channelLabel(activity),
            SteamWorkshopPreferences.isSupplyStationEnabled(activity) ? ExtraSettingsUi.COLOR_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            SteamWorkshopPreferences.isSupplyStationEnabled(activity) ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_OUTLINE,
            SteamWorkshopPreferences.isSupplyStationEnabled(activity) ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_ON_SURFACE
        );
        channelPill.setTag("ws_dl_channel_pill");
        channelPill.setOnClickListener(v -> showChannelPickerDialog(activity, channelPill));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cLp.setMarginEnd(ExtraSettingsUi.dp(activity, 6));
        int insertAtChannel = Math.max(0, row.getChildCount() - 1);
        row.addView(channelPill, insertAtChannel, cLp);
        TabletWorkshopWorkspaceLayout.registerDownloadsChannelPill(activity, channelPill);

        final TextView pill = buildPillButton(
            activity,
            concurrencyLabel(activity, manager.getMaxConcurrent()),
            ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            ExtraSettingsUi.COLOR_OUTLINE,
            ExtraSettingsUi.COLOR_ON_SURFACE
        );
        pill.setTag("ws_dl_concurrency_pill");
        pill.setOnClickListener(v -> showConcurrencyPickerDialog(activity, pill));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginEnd(ExtraSettingsUi.dp(activity, 6));
        int insertAt = Math.max(0, row.getChildCount() - 1);
        row.addView(pill, insertAt, lp);
    }

    public static String channelLabel(Context ctx) {
        boolean on = SteamWorkshopPreferences.isSupplyStationEnabled(ctx);
        return on
            ? TabletUiHelper.tr(ctx, "补给站 ▾", "補給站 ▾", "Mirror ▾")
            : TabletUiHelper.tr(ctx, "Steam ▾", "Steam ▾", "Steam ▾");
    }

    public static void refreshChannelPillStyle(Context ctx, TextView pill) {
        if (ctx == null || pill == null) {
            return;
        }
        boolean on = SteamWorkshopPreferences.isSupplyStationEnabled(ctx);
        pill.setText(channelLabel(ctx));
        int bg = on ? ExtraSettingsUi.COLOR_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_SURFACE_VARIANT;
        int stroke = on ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_OUTLINE;
        int fg = on ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_ON_SURFACE;
        pill.setTextColor(fg);
        pill.setBackground(TabletUiHelper.makeRoundedBg(bg, stroke, ExtraSettingsUi.dp(ctx, 1), ExtraSettingsUi.dp(ctx, 14)));
    }

    private static void showChannelPickerDialog(final SteamWorkshopActivity activity, final TextView pill) {
        boolean curOn = SteamWorkshopPreferences.isSupplyStationEnabled(activity);
        final String[] labels = new String[] {
            TabletUiHelper.tr(activity, "免登录下载（尖塔补给站，推荐）", "免登入下載（尖塔補給站，推薦）", "No-login Mirror (Recommended)"),
            TabletUiHelper.tr(activity, "Steam 通道（登录或匿名直连）", "Steam 通道（登入或匿名直連）", "Steam Direct (Login or Anonymous)")
        };
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "选择下载通道", "選擇下載通道", "Download Source"))
            .setSingleChoiceItems(labels, curOn ? 0 : 1, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    boolean enable = (which == 0);
                    SteamWorkshopPreferences.setSupplyStationEnabled(activity, enable);
                    refreshChannelPillStyle(activity, pill);
                    TabletWorkshopWorkspaceLayout.syncSupplyStationUi(activity);
                    TabletHaptics.vibrateToggle(activity);
                    dialog.dismiss();
                }
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private static String concurrencyLabel(Context ctx, int value) {
        return TabletUiHelper.tr(ctx, "并发: " + value + " ▾", "並發: " + value + " ▾", "Max: " + value + " ▾");
    }

    private static void showConcurrencyPickerDialog(final SteamWorkshopActivity activity, final TextView pill) {
        final TabletWorkshopDownloadManager manager = TabletWorkshopDownloadManager.getInstance(activity);
        int current = manager.getMaxConcurrent();
        final String[] labels = new String[] {
            "1",
            "2",
            TabletUiHelper.tr(activity, "3（推荐）", "3（推薦）", "3 (Recommended)"),
            "4",
            "5"
        };
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "最大同时下载数量", "最大同時下載數量", "Max Concurrent Downloads"))
            .setSingleChoiceItems(labels, current - 1, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    int chosen = which + 1;
                    manager.setMaxConcurrent(chosen);
                    pill.setText(concurrencyLabel(activity, chosen));
                    dialog.dismiss();
                }
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    // --- Pure testable filtering helpers ---

    public static boolean isQueueState(TabletWorkshopDownloadManager.TaskState state) {
        return state == TabletWorkshopDownloadManager.TaskState.QUEUED
            || state == TabletWorkshopDownloadManager.TaskState.RESOLVING_BRANCH
            || state == TabletWorkshopDownloadManager.TaskState.DOWNLOADING
            || state == TabletWorkshopDownloadManager.TaskState.IMPORTING
            || state == TabletWorkshopDownloadManager.TaskState.COMPLETED;
    }

    public static boolean isAttentionState(TabletWorkshopDownloadManager.TaskState state) {
        return state == TabletWorkshopDownloadManager.TaskState.PAUSED
            || state.isAttentionRequired();
    }

    public static List<TabletWorkshopDownloadManager.TaskSnapshot> filterTasks(
        List<TabletWorkshopDownloadManager.TaskSnapshot> allTasks,
        int filterMode
    ) {
        List<TabletWorkshopDownloadManager.TaskSnapshot> out = new ArrayList<>();
        if (allTasks == null) {
            return out;
        }
        for (TabletWorkshopDownloadManager.TaskSnapshot t : allTasks) {
            if (t == null) {
                continue;
            }
            if (filterMode == FILTER_QUEUE) {
                if (isQueueState(t.state)) {
                    out.add(t);
                }
            } else if (filterMode == FILTER_ATTENTION) {
                if (isAttentionState(t.state)) {
                    out.add(t);
                }
            } else if (filterMode == FILTER_ALL) {
                out.add(t);
            }
        }
        return out;
    }

    public static List<SteamWorkshopLibrary.Entry> filterLibraryEntries(
        List<SteamWorkshopLibrary.Entry> entries,
        String query
    ) {
        List<SteamWorkshopLibrary.Entry> out = new ArrayList<>();
        if (entries == null) {
            return out;
        }
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (SteamWorkshopLibrary.Entry e : entries) {
            if (e == null) {
                continue;
            }
            if (q.isEmpty()) {
                out.add(e);
                continue;
            }
            if ((e.title != null && e.title.toLowerCase(Locale.ROOT).contains(q))
                || (e.publishedFileId != null && e.publishedFileId.toLowerCase(Locale.ROOT).contains(q))) {
                out.add(e);
                continue;
            }
            if (e.importedModIds != null) {
                for (String modId : e.importedModIds) {
                    if (modId != null && modId.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(e);
                        break;
                    }
                }
            }
        }
        return out;
    }

    // --- Page Controller ---

    private static final class PageController implements TabletWorkshopDownloadManager.DownloadObserver {
        final SteamWorkshopActivity activity;
        final LinearLayout root;
        final TabletWorkshopDownloadManager manager;

        TextView summaryHeadline;
        TextView summaryStats;
        ProgressBar overallProgress;
        HorizontalScrollView batchActionsScroll;
        LinearLayout batchActionsRow;
        LinearLayout filterChipsRow;
        LinearLayout searchBoxWrap;
        EditText librarySearchEdit;
        RecyclerView recyclerView;
        DownloadsAdapter adapter;
        FrameLayout drawerEntryWrapper;
        TextView drawerEntryBadge;

        int activeFilter;
        String libraryQuery = "";
        TabletWorkshopDownloadManager.ManagerSnapshot latestSnap;

        PageController(SteamWorkshopActivity activity, LinearLayout root) {
            this.activity = activity;
            this.root = root;
            this.manager = TabletWorkshopDownloadManager.getInstance(activity);
            this.latestSnap = manager.getSnapshot();
            this.libraryQuery = savedLibraryQuery != null ? savedLibraryQuery : "";
            if (savedFilter == FILTER_UPDATABLE) {
                this.activeFilter = FILTER_UPDATABLE;
            } else if (savedFilter == FILTER_BLOCKED) {
                this.activeFilter = FILTER_BLOCKED;
            } else {
                this.activeFilter = FILTER_LIBRARY;
            }
            buildBody();
        }

        void bind() {
            manager.addObserver(this);
        }

        void unbind() {
            manager.removeObserver(this);
        }

        private void buildBody() {
            int hPad = ExtraSettingsUi.pageHorizontalPadding(activity);

            // Filter chips bar
            HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
            filterScroll.setHorizontalScrollBarEnabled(false);
            filterScroll.setClipToPadding(false);
            filterScroll.setPadding(hPad, ExtraSettingsUi.dp(activity, 10), hPad, ExtraSettingsUi.dp(activity, 8));
            filterChipsRow = ExtraSettingsUi.horizontal(activity);
            filterScroll.addView(filterChipsRow);
            root.addView(filterScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Installed library search box
            searchBoxWrap = ExtraSettingsUi.horizontal(activity);
            searchBoxWrap.setGravity(Gravity.CENTER_VERTICAL);
            searchBoxWrap.setPadding(ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 4));
            searchBoxWrap.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
                TabletThemeManager.subtleStroke(),
                ExtraSettingsUi.dp(activity, 1),
                ExtraSettingsUi.dp(activity, 12)
            ));
            searchBoxWrap.addView(ExtraSettingsUi.icon(activity, R.drawable.ic_search_24, ExtraSettingsUi.COLOR_MUTED, 18));
            librarySearchEdit = new EditText(activity);
            librarySearchEdit.setBackground(null);
            librarySearchEdit.setSingleLine(true);
            librarySearchEdit.setTextSize(13.5f);
            librarySearchEdit.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            librarySearchEdit.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
            librarySearchEdit.setHint(TabletUiHelper.tr(activity, "搜索已下载 MOD 名称、工坊 ID 或 modId...", "搜尋已下載 MOD 名稱、工坊 ID 或 modId...", "Filter installed mods by name or ID..."));
            if (!libraryQuery.isEmpty()) {
                librarySearchEdit.setText(libraryQuery);
                librarySearchEdit.setSelection(libraryQuery.length());
            }
            librarySearchEdit.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    libraryQuery = s != null ? s.toString() : "";
                    savedLibraryQuery = libraryQuery;
                    rebuildListRows();
                }
            });
            LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            edLp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            searchBoxWrap.addView(librarySearchEdit, edLp);

            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            swLp.setMargins(hPad, ExtraSettingsUi.dp(activity, 2), hPad, ExtraSettingsUi.dp(activity, 6));
            root.addView(searchBoxWrap, swLp);

            // RecyclerView
            recyclerView = new RecyclerView(activity);
            recyclerView.setItemAnimator(null);
            recyclerView.setClipToPadding(false);
            recyclerView.setPadding(hPad, ExtraSettingsUi.dp(activity, 6), hPad, ExtraSettingsUi.dp(activity, 28));
            SystemBarInsetsHelper.applySystemBarPadding(recyclerView, false, true, true, true);

            final int spanCount = ExtraSettingsUi.isWideLayout(activity) ? 2 : 1;
            GridLayoutManager glm = new GridLayoutManager(activity, spanCount);
            adapter = new DownloadsAdapter();
            glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    int vt = adapter.getItemViewType(position);
                    return (vt == ROW_HEADER || vt == ROW_EMPTY || vt == ROW_BLOCKED_ORPHAN) ? spanCount : 1;
                }
            });
            recyclerView.setLayoutManager(glm);
            if (spanCount > 1) {
                recyclerView.addItemDecoration(new GridSpacingItemDecoration(ExtraSettingsUi.dp(activity, 12)));
            }
            recyclerView.setAdapter(adapter);
            root.addView(recyclerView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
            if (activity.destroyed) {
                return;
            }
            render(snapshot);
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
            // Handled at activity level by ActivityObserver
        }

        @Override
        public void onDownloadMessage(String message) {
        }

        void render(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (snap == null) {
                return;
            }
            this.latestSnap = snap;
            updateDrawerEntryBadge(snap);
            updateFilterChips(snap);
            rebuildListRows();
        }

        private void updateDrawerEntryBadge(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (drawerEntryWrapper == null || drawerEntryBadge == null) {
                return;
            }
            int count = unifiedBadgeCount(remainingUpdatableCount(activity, snap), snap);
            if (count <= 0) {
                drawerEntryBadge.setVisibility(View.GONE);
                return;
            }
            boolean alert = unifiedBadgeIsAlert(snap);
            drawerEntryBadge.setText(count > 99 ? "99+" : String.valueOf(count));
            drawerEntryBadge.setTextColor(alert ? Color.WHITE : ExtraSettingsUi.COLOR_ON_PRIMARY);
            drawerEntryBadge.setBackground(TabletUiHelper.makeRoundedBg(
                alert ? BADGE_ALERT_BG : ExtraSettingsUi.COLOR_PRIMARY,
                0,
                0,
                ExtraSettingsUi.dp(activity, 999)
            ));
            drawerEntryBadge.setVisibility(View.VISIBLE);
        }

        /** 顶部栏右上角（刷新按钮左侧）：唯一「下载管理」入口（带统一角标，点开抽屉管理任务与可更新 MOD）。 */
        void attachTopBarActions(View appBar) {
            if (!(appBar instanceof FrameLayout) || ((FrameLayout) appBar).getChildCount() == 0) {
                return;
            }
            View first = ((FrameLayout) appBar).getChildAt(0);
            if (!(first instanceof LinearLayout)) {
                return;
            }
            LinearLayout row = (LinearLayout) first;
            int size = ExtraSettingsUi.dp(activity, 44);

            MaterialButton mgrBtn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_download_24);
            mgrBtn.setContentDescription(TabletUiHelper.tr(activity, "下载管理", "下載管理", "Download Manager"));
            FrameLayout mgrWrap = new FrameLayout(activity);
            mgrWrap.setClipChildren(false);
            mgrWrap.setClipToPadding(false);
            mgrWrap.addView(mgrBtn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            TextView mgrBadge = ExtraSettingsUi.text(activity, "", 10f, Color.WHITE, Typeface.BOLD);
            mgrBadge.setGravity(Gravity.CENTER);
            mgrBadge.setMinWidth(ExtraSettingsUi.dp(activity, 16));
            mgrBadge.setPadding(ExtraSettingsUi.dp(activity, 4), 0, ExtraSettingsUi.dp(activity, 4), 0);
            mgrBadge.setVisibility(View.GONE);
            FrameLayout.LayoutParams mbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ExtraSettingsUi.dp(activity, 16),
                Gravity.TOP | Gravity.END
            );
            mbLp.topMargin = ExtraSettingsUi.dp(activity, 2);
            mbLp.setMarginEnd(ExtraSettingsUi.dp(activity, 2));
            mgrWrap.addView(mgrBadge, mbLp);
            mgrBtn.setOnClickListener(v -> showDownloadManager(activity));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(size, size);
            mlp.setMarginEnd(ExtraSettingsUi.dp(activity, 4));
            row.addView(mgrWrap, Math.max(0, row.getChildCount() - 1), mlp);
            drawerEntryWrapper = mgrWrap;
            drawerEntryBadge = mgrBadge;
            updateDrawerEntryBadge(latestSnap);
        }

        private void confirmCancelAll() {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "取消全部下载任务", "取消全部下載任務", "Cancel All Downloads"))
                .setMessage(TabletUiHelper.tr(activity, "确认取消所有进行中、排队中及已暂停的任务吗？", "確認取消所有進行中、排隊中及已暫停的任務嗎？", "Cancel all active, queued, and paused tasks?"))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> manager.cancelAllActive())
                .show();
        }

        private void addBatchButton(String label, int bgColor, int textColor, View.OnClickListener listener) {
            TextView btn = buildPillButton(activity, label, bgColor, TabletThemeManager.subtleStroke(), textColor);
            btn.setOnClickListener(listener);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (batchActionsRow.getChildCount() > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            }
            batchActionsRow.addView(btn, lp);
        }

        private void updateFilterChips(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            filterChipsRow.removeAllViews();
            int libCount = 0;
            try {
                List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
                libCount = entries != null ? entries.size() : 0;
            } catch (Throwable ignored) {
            }
            int updatableCount = collectUpdatableEntries().size();
            int blockedCount = WorkshopUpdateBlockStore.count(activity);

            addFilterChip(FILTER_LIBRARY, TabletUiHelper.tr(activity, "已安装 (" + libCount + ")", "已安裝 (" + libCount + ")", "Installed (" + libCount + ")"));
            addFilterChip(FILTER_UPDATABLE, TabletUiHelper.tr(activity, "可更新 (" + updatableCount + ")", "可更新 (" + updatableCount + ")", "Updatable (" + updatableCount + ")"));
            addFilterChip(FILTER_BLOCKED, TabletUiHelper.tr(activity, "已屏蔽 (" + blockedCount + ")", "已屏蔽 (" + blockedCount + ")", "Blocked (" + blockedCount + ")"));
        }

        private List<SteamWorkshopLibrary.Entry> collectBlockedEntries() {
            List<SteamWorkshopLibrary.Entry> out = new ArrayList<>();
            if (!activity.libraryReady) {
                return out;
            }
            List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
            if (entries == null) {
                return out;
            }
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry != null && WorkshopUpdateBlockStore.isBlocked(activity, entry.publishedFileId)) {
                    out.add(entry);
                }
            }
            return out;
        }

        private List<SteamWorkshopLibrary.Entry> collectUpdatableEntries() {
            return collectUpdatables(activity);
        }

        private String describeBlockedEntry(String id) {
            if (!TextUtils.isEmpty(id)) {
                List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
                if (entries != null) {
                    for (SteamWorkshopLibrary.Entry entry : entries) {
                        if (entry != null && id.equals(entry.publishedFileId) && !TextUtils.isEmpty(entry.title)) {
                            return entry.title + " (#" + id + ")";
                        }
                    }
                }
            }
            return "#" + id;
        }

        private void afterBlockStateChanged() {
            try {
                activity.tabletRefreshLocalControls();
            } catch (Throwable ignored) {
            }
            try {
                TabletRailDownloadWidget.notifyLocalStateChanged();
            } catch (Throwable ignored) {
            }
            render(latestSnap);
        }

        private boolean hasMaterialButtonChild(LinearLayout row) {
            for (int i = 0; i < row.getChildCount(); i++) {
                if (row.getChildAt(i) instanceof MaterialButton) {
                    return true;
                }
            }
            return false;
        }

        /** 在已安装库卡片操作行内追加「屏蔽/解除屏蔽更新」图标按钮（与下载、跳转、删除同一行）。 */
        private void attachUpdateBlockControl(View cardView, final SteamWorkshopLibrary.Entry entry) {
            if (!(cardView instanceof MaterialCardView) || entry == null) {
                return;
            }
            MaterialCardView card = (MaterialCardView) cardView;
            if (card.getChildCount() <= 0) {
                return;
            }
            View child = card.getChildAt(0);
            if (!(child instanceof LinearLayout)) {
                return;
            }
            LinearLayout content = (LinearLayout) child;
            LinearLayout actions = null;
            for (int i = content.getChildCount() - 1; i >= 0; i--) {
                View c = content.getChildAt(i);
                if (c instanceof LinearLayout && hasMaterialButtonChild((LinearLayout) c)) {
                    actions = (LinearLayout) c;
                    break;
                }
            }
            if (actions == null) {
                return;
            }
            final boolean blocked = WorkshopUpdateBlockStore.isBlocked(activity, entry.publishedFileId);
            MaterialButton btn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_ms_block_24);
            btn.setContentDescription(blocked
                ? TabletUiHelper.tr(activity, "已屏蔽更新 · 点击解除", "已屏蔽更新 · 點擊解除", "Updates blocked · Undo")
                : TabletUiHelper.tr(activity, "屏蔽更新", "屏蔽更新", "Block Updates"));
            int size = ExtraSettingsUi.dp(activity, 44);
            btn.setMinWidth(size);
            btn.setMinimumWidth(size);
            btn.setMinHeight(size);
            btn.setMinimumHeight(size);
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            if (blocked) {
                MaterialSymbols.applyButtonIcon(
                    btn,
                    R.drawable.ic_ms_block_24,
                    ColorStateList.valueOf(ExtraSettingsUi.COLOR_WARNING),
                    24
                );
            }
            btn.setOnClickListener(v -> {
                WorkshopUpdateBlockStore.setBlocked(activity, entry.publishedFileId, !blocked);
                String title = !TextUtils.isEmpty(entry.title) ? entry.title : ("#" + entry.publishedFileId);
                activity.tabletShowToast(blocked
                    ? TabletUiHelper.tr(activity, "已解除屏蔽：" + title, "已解除屏蔽：" + title, "Unblocked: " + title)
                    : TabletUiHelper.tr(activity, "已屏蔽更新：" + title, "已屏蔽更新：" + title, "Updates blocked: " + title));
                afterBlockStateChanged();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(ExtraSettingsUi.dp(activity, 4));
            actions.addView(btn, 0, lp);
        }

        /** 已屏蔽但已不在本地库中的条目：提供直接解除屏蔽入口。 */
        private View buildOrphanBlockedCard(final String blockedId) {
            MaterialCardView card = ExtraSettingsUi.card(activity);
            card.setRadius(ExtraSettingsUi.dp(activity, 14));
            LinearLayout inner = ExtraSettingsUi.cardContent(activity, card);
            LinearLayout row = ExtraSettingsUi.horizontal(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            String label = TabletUiHelper.tr(activity, "已屏蔽更新：", "已屏蔽更新：", "Blocked updates: ") + describeBlockedEntry(blockedId);
            TextView tv = ExtraSettingsUi.body(activity, label);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pill = buildPillButton(
                activity,
                TabletUiHelper.tr(activity, "解除屏蔽", "解除屏蔽", "Unblock"),
                TabletThemeManager.warningTint(44, 28),
                ExtraSettingsUi.COLOR_WARNING,
                ExtraSettingsUi.COLOR_WARNING
            );
            pill.setOnClickListener(v -> {
                WorkshopUpdateBlockStore.setBlocked(activity, blockedId, false);
                String title = describeBlockedEntry(blockedId);
                activity.tabletShowToast(TabletUiHelper.tr(activity, "已解除屏蔽：" + title, "已解除屏蔽：" + title, "Unblocked: " + title));
                afterBlockStateChanged();
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
            row.addView(pill, plp);
            inner.addView(row);
            return card;
        }

        private void addFilterChip(final int mode, String label) {
            boolean selected = activeFilter == mode;
            TextView chip = buildPillButton(
                activity,
                label,
                selected ? ExtraSettingsUi.COLOR_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
                selected ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_OUTLINE,
                selected ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_ON_SURFACE
            );
            chip.setOnClickListener(v -> {
                if (activeFilter == mode) {
                    return;
                }
                activeFilter = mode;
                savedFilter = mode;
                render(latestSnap);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (filterChipsRow.getChildCount() > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
            }
            filterChipsRow.addView(chip, lp);
        }

        private void rebuildListRows() {
            List<RowItem> rows = new ArrayList<>();
            if (true) {
                if (!activity.libraryReady) {
                    rows.add(new RowItem(ROW_EMPTY, "lib_loading", null, null, TabletUiHelper.tr(activity, "正在读取本地已安装列表...", "正在讀取本機已安裝列表...", "Loading installed library...")));
                } else {
                    List<SteamWorkshopLibrary.Entry> filtered;
                    if (activeFilter == FILTER_UPDATABLE) {
                        filtered = filterLibraryEntries(collectUpdatableEntries(), libraryQuery);
                        rows.add(new RowItem(ROW_HEADER, "hdr_upd", null, null, TabletUiHelper.tr(activity, "可更新的已安装 MOD (" + filtered.size() + ")", "可更新的已安裝 MOD (" + filtered.size() + ")", "Updatable Mods (" + filtered.size() + ")")));
                    } else if (activeFilter == FILTER_BLOCKED) {
                        filtered = filterLibraryEntries(collectBlockedEntries(), libraryQuery);
                    } else {
                        filtered = filterLibraryEntries(activity.tabletGetLibraryEntries(), libraryQuery);
                    }
                    List<String> orphanBlockedIds = new ArrayList<>();
                    if (activeFilter == FILTER_BLOCKED && libraryQuery.trim().isEmpty()) {
                        Set<String> present = new HashSet<>();
                        for (SteamWorkshopLibrary.Entry entry : filtered) {
                            if (entry != null && entry.publishedFileId != null) {
                                present.add(entry.publishedFileId.trim());
                            }
                        }
                        for (String blockedId : WorkshopUpdateBlockStore.getBlockedIds(activity)) {
                            if (blockedId != null && !blockedId.trim().isEmpty() && !present.contains(blockedId.trim())) {
                                orphanBlockedIds.add(blockedId.trim());
                            }
                        }
                    }
                    if (activeFilter == FILTER_BLOCKED) {
                        int totalBlocked = filtered.size() + orphanBlockedIds.size();
                        rows.add(new RowItem(ROW_HEADER, "hdr_blk", null, null, TabletUiHelper.tr(activity, "已屏蔽更新的 MOD (" + totalBlocked + ")", "已屏蔽更新的 MOD (" + totalBlocked + ")", "Blocked Updates (" + totalBlocked + ")")));
                    }
                    if (filtered.isEmpty() && orphanBlockedIds.isEmpty()) {
                        String emptyLabel;
                        if (activeFilter == FILTER_UPDATABLE) {
                            emptyLabel = libraryQuery.trim().isEmpty()
                                ? TabletUiHelper.tr(activity, "没有可更新的已安装 MOD（已屏蔽的不计入）", "沒有可更新的已安裝 MOD（已屏蔽的不計入）", "No updatable installed mods (blocked ones excluded)")
                                : TabletUiHelper.tr(activity, "未找到匹配的可更新 MOD", "未找到匹配的可更新 MOD", "No matching updatable mods");
                        } else if (activeFilter == FILTER_BLOCKED) {
                            emptyLabel = TabletUiHelper.tr(activity, "没有被屏蔽更新的 MOD", "沒有被屏蔽更新的 MOD", "No mods have updates blocked");
                        } else {
                            emptyLabel = libraryQuery.trim().isEmpty()
                                ? TabletUiHelper.tr(activity, "尚未通过创意工坊下载任何 MOD", "尚未透過創意工坊下載任何 MOD", "No Workshop mods installed yet")
                                : TabletUiHelper.tr(activity, "未找到匹配的已安装 MOD", "未找到匹配的已安裝 MOD", "No matching installed mods");
                        }
                        rows.add(new RowItem(ROW_EMPTY, "empty_lib", null, null, emptyLabel));
                    } else {
                        for (SteamWorkshopLibrary.Entry entry : filtered) {
                            boolean blocked = WorkshopUpdateBlockStore.isBlocked(activity, entry.publishedFileId);
                            rows.add(new RowItem(ROW_LIBRARY_ENTRY, "entry:" + entry.publishedFileId + ":" + entry.workshopBranch + ":" + (blocked ? "b" : "n"), null, entry, ""));
                        }
                        for (String orphanId : orphanBlockedIds) {
                            rows.add(new RowItem(ROW_BLOCKED_ORPHAN, "orphan:" + orphanId, null, null, orphanId));
                        }
                    }
                }
            }
            adapter.submitOrUpdateInPlace(rows);
        }

        private String structuralSignature(List<RowItem> list) {
            StringBuilder sb = new StringBuilder(list.size() * 24);
            for (RowItem r : list) {
                sb.append(r.type).append('|').append(r.key).append('|');
                if (r.task != null) {
                    sb.append(r.task.state.ordinal()).append('|').append(r.task.queuePosition).append('|').append(r.task.conflictCount);
                } else if (r.entry != null) {
                    sb.append(r.entry.updateStatus).append('|').append(r.entry.installedAtMs);
                } else {
                    sb.append(r.label);
                }
                sb.append(';');
            }
            return sb.toString();
        }

        private final class DownloadsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
            private List<RowItem> rows = new ArrayList<>();
            private String lastSignature = "";

            void submitOrUpdateInPlace(List<RowItem> newRows) {
                List<RowItem> safe = newRows != null ? newRows : new ArrayList<RowItem>();
                String sig = structuralSignature(safe);
                this.rows = safe;
                if (!sig.equals(lastSignature)) {
                    lastSignature = sig;
                    notifyDataSetChanged();
                    return;
                }
                // Structure & states unchanged: update visible task progress views in-place without rebinding
                if (recyclerView == null) {
                    return;
                }
                for (int i = 0; i < recyclerView.getChildCount(); i++) {
                    View child = recyclerView.getChildAt(i);
                    int pos = recyclerView.getChildAdapterPosition(child);
                    if (pos >= 0 && pos < rows.size()) {
                        RowItem row = rows.get(pos);
                        if (row.type == ROW_TASK && row.task != null) {
                            updateTaskCardViewsInPlace(child, row.task);
                        }
                    }
                }
            }

            @Override
            public int getItemCount() {
                return rows.size();
            }

            @Override
            public int getItemViewType(int position) {
                return rows.get(position).type;
            }

            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                FrameLayout box = new FrameLayout(activity);
                box.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new SimpleHolder(box);
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                FrameLayout box = ((SimpleHolder) holder).box;
                box.removeAllViews();
                RowItem row = rows.get(position);
                boolean wide = ExtraSettingsUi.isWideLayout(activity);
                if (row.type == ROW_HEADER) {
                    box.setPadding(0, 0, 0, ExtraSettingsUi.dp(activity, 2));
                } else {
                    int vGap = ExtraSettingsUi.dp(activity, wide ? 0 : 7);
                    box.setPadding(0, vGap, 0, vGap);
                }
                if (row.type == ROW_HEADER) {
                    TextView tv = ExtraSettingsUi.sectionTitle(activity, row.label);
                    tv.setPadding(0, ExtraSettingsUi.dp(activity, 8), 0, ExtraSettingsUi.dp(activity, 4));
                    box.addView(tv);
                } else if (row.type == ROW_EMPTY) {
                    MaterialCardView emptyCard = ExtraSettingsUi.card(activity);
                    emptyCard.setRadius(ExtraSettingsUi.dp(activity, 14));
                    LinearLayout inner = ExtraSettingsUi.cardContent(activity, emptyCard);
                    TextView tv = ExtraSettingsUi.body(activity, row.label);
                    tv.setGravity(Gravity.CENTER);
                    inner.addView(tv);
                    box.addView(emptyCard);
                } else if (row.type == ROW_TASK) {
                    box.addView(buildTaskCard(row.task));
                } else if (row.type == ROW_LIBRARY_ENTRY) {
                    View card = activity.tabletBuildLibraryEntryCard(row.entry);
                    if (card != null) {
                        attachUpdateBlockControl(card, row.entry);
                        box.addView(card);
                    }
                } else if (row.type == ROW_BLOCKED_ORPHAN) {
                    box.addView(buildOrphanBlockedCard(row.label));
                }
            }
        }

        private void updateTaskCardViewsInPlace(View cardHolderRoot, TabletWorkshopDownloadManager.TaskSnapshot t) {
            ProgressBar pb = cardHolderRoot.findViewWithTag("ws_task_pb");
            if (pb != null) {
                pb.setIndeterminate(t.indeterminate);
                pb.setProgress(t.percent);
            }
            TextView badge = cardHolderRoot.findViewWithTag("ws_task_badge");
            if (badge != null) {
                applyStateBadge(badge, t);
            }
            TextView detail = cardHolderRoot.findViewWithTag("ws_task_detail");
            if (detail != null) {
                detail.setText(buildTaskDetailLine(t));
            }
        }

        private static final class SimpleHolder extends RecyclerView.ViewHolder {
            final FrameLayout box;
            SimpleHolder(FrameLayout box) {
                super(box);
                this.box = box;
            }
        }

        private View buildTaskCard(final TabletWorkshopDownloadManager.TaskSnapshot t) {
            MaterialCardView card = ExtraSettingsUi.card(activity);
            card.setRadius(ExtraSettingsUi.dp(activity, 14));
            int strokeColor = TabletThemeManager.subtleStroke();
            if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                strokeColor = ExtraSettingsUi.COLOR_ERROR;
            } else if (t.state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION) {
                strokeColor = ExtraSettingsUi.COLOR_WARNING;
            } else if (t.state == TabletWorkshopDownloadManager.TaskState.COMPLETED) {
                strokeColor = ExtraSettingsUi.COLOR_PRIMARY;
            }
            card.setStrokeColor(strokeColor);
            card.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));

            LinearLayout content = ExtraSettingsUi.cardContent(activity, card);
            content.setPadding(ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 10));

            LinearLayout top = ExtraSettingsUi.horizontal(activity);
            top.setGravity(Gravity.CENTER_VERTICAL);

            ImageView thumb = new ImageView(activity);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_SURFACE_VARIANT, 0, 0, ExtraSettingsUi.dp(activity, 10)));
            int thumbPx = ExtraSettingsUi.dp(activity, 52);
            top.addView(thumb, new LinearLayout.LayoutParams(thumbPx, thumbPx));
            if (activity.imageLoader != null && !TextUtils.isEmpty(t.previewUrl)) {
                activity.imageLoader.load(t.previewUrl, thumb);
            }

            LinearLayout meta = ExtraSettingsUi.vertical(activity);
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            metaLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
            top.addView(meta, metaLp);

            TextView titleTv = ExtraSettingsUi.text(activity, t.title, 14.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
            titleTv.setMaxLines(1);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(titleTv);

            String sourceLabel = TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION.equals(t.source)
                ? TabletUiHelper.tr(activity, "补给站", "補給站", "Supply")
                : "Steam";
            String branchText = TextUtils.isEmpty(t.branch) ? "public" : t.branch;
            TextView subTv = ExtraSettingsUi.caption(activity, "#" + t.publishedFileId + " · " + sourceLabel + " · " + branchText);
            subTv.setSingleLine(true);
            subTv.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(subTv);

            TextView statusBadge = buildStateBadge(t);
            statusBadge.setTag("ws_task_badge");
            top.addView(statusBadge);
            content.addView(top);

            // Progress bar & detail line
            if (t.state == TabletWorkshopDownloadManager.TaskState.DOWNLOADING
                || t.state == TabletWorkshopDownloadManager.TaskState.RESOLVING_BRANCH
                || t.state == TabletWorkshopDownloadManager.TaskState.IMPORTING) {
                ProgressBar pb = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
                pb.setTag("ws_task_pb");
                pb.setMax(100);
                pb.setIndeterminate(t.indeterminate);
                pb.setProgress(t.percent);
                LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 5));
                pbLp.topMargin = ExtraSettingsUi.dp(activity, 8);
                content.addView(pb, pbLp);
            }

            TextView detailLine = ExtraSettingsUi.caption(activity, buildTaskDetailLine(t));
            detailLine.setTag("ws_task_detail");
            detailLine.setMaxLines(2);
            detailLine.setEllipsize(TextUtils.TruncateAt.END);
            if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                detailLine.setTextColor(ExtraSettingsUi.COLOR_ERROR);
                detailLine.setOnClickListener(v -> showTaskErrorDialog(t));
            }
            LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlLp.topMargin = ExtraSettingsUi.dp(activity, 6);
            content.addView(detailLine, dlLp);

            // Action row
            LinearLayout actions = ExtraSettingsUi.horizontal(activity);
            actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            acLp.topMargin = ExtraSettingsUi.dp(activity, 8);
            populateTaskActions(actions, t);
            content.addView(actions, acLp);

            return card;
        }

        private TextView buildStateBadge(TabletWorkshopDownloadManager.TaskSnapshot t) {
            TextView tv = ExtraSettingsUi.text(activity, "", 11f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
            tv.setSingleLine(true);
            tv.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 3), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 3));
            applyStateBadge(tv, t);
            return tv;
        }

        private void applyStateBadge(TextView tv, TabletWorkshopDownloadManager.TaskSnapshot t) {
            String label;
            int bg;
            int fg;
            switch (t.state) {
                case DOWNLOADING:
                    label = t.indeterminate ? TabletUiHelper.tr(activity, "下载中", "下載中", "DL") : (t.percent + "%");
                    bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                    fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                    break;
                case RESOLVING_BRANCH:
                    label = TabletUiHelper.tr(activity, "解析中", "解析中", "Branch");
                    bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                    fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                    break;
                case IMPORTING:
                    label = TabletUiHelper.tr(activity, "导入中", "匯入中", "Import");
                    bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                    fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                    break;
                case QUEUED:
                    label = TabletUiHelper.tr(activity, "排队 #" + t.queuePosition, "排隊 #" + t.queuePosition, "#" + t.queuePosition);
                    bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                    fg = ExtraSettingsUi.COLOR_MUTED;
                    break;
                case PAUSED:
                    label = TabletUiHelper.tr(activity, "已暂停", "已暫停", "Paused");
                    bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                    fg = ExtraSettingsUi.COLOR_WARNING;
                    break;
                case NEEDS_CONFLICT_ACTION:
                    label = TabletUiHelper.tr(activity, "有冲突", "有衝突", "Conflict");
                    bg = TabletThemeManager.warningTint(48, 32);
                    fg = ExtraSettingsUi.COLOR_WARNING;
                    break;
                case FAILED:
                    label = TabletUiHelper.tr(activity, "失败", "失敗", "Failed");
                    bg = TabletThemeManager.errorTint(48, 28);
                    fg = ExtraSettingsUi.COLOR_ERROR;
                    break;
                case COMPLETED:
                    label = TabletUiHelper.tr(activity, "已完成", "已完成", "Done");
                    bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                    fg = ExtraSettingsUi.COLOR_PRIMARY;
                    break;
                default:
                    label = TabletUiHelper.tr(activity, "已取消", "已取消", "Cancelled");
                    bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                    fg = ExtraSettingsUi.COLOR_MUTED;
                    break;
            }
            tv.setText(label);
            tv.setTextColor(fg);
            tv.setBackground(TabletUiHelper.makeRoundedBg(bg, 0, 0, ExtraSettingsUi.dp(activity, 999)));
        }

        private String buildTaskDetailLine(TabletWorkshopDownloadManager.TaskSnapshot t) {
            if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                return TextUtils.isEmpty(t.errorMessage)
                    ? TabletUiHelper.tr(activity, "下载失败，点击重试", "下載失敗，點擊重試", "Failed; tap to retry")
                    : t.errorMessage;
            }
            if (t.state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION) {
                return TabletUiHelper.tr(
                    activity,
                    "检测到 " + t.conflictCount + " 个同名本地 MOD 冲突，请确认是否替换",
                    "偵測到 " + t.conflictCount + " 個同名本機 MOD 衝突，請確認是否替換",
                    t.conflictCount + " local conflict(s) found; confirm replacement"
                );
            }
            if (t.state == TabletWorkshopDownloadManager.TaskState.DOWNLOADING) {
                List<String> segs = new ArrayList<>();
                if (t.totalBytes > 0L) {
                    segs.add(TabletWorkshopDownloadManager.formatBytes(t.downloadedBytes)
                        + " / " + TabletWorkshopDownloadManager.formatBytes(t.totalBytes));
                } else if (t.downloadedBytes > 0L) {
                    segs.add(TabletWorkshopDownloadManager.formatBytes(t.downloadedBytes));
                }
                String spd = TabletWorkshopDownloadManager.formatSpeed(t.bytesPerSec);
                if (!spd.isEmpty()) {
                    segs.add(spd);
                }
                String eta = TabletWorkshopDownloadManager.formatEta(t.etaSeconds);
                if (!eta.isEmpty()) {
                    segs.add(TabletUiHelper.tr(activity, "剩余 " + eta, "剩餘 " + eta, "ETA " + eta));
                }
                if (segs.isEmpty()) {
                    return TextUtils.isEmpty(t.statusMessage)
                        ? TabletUiHelper.tr(activity, "正在连接并下载...", "正在連線並下載...", "Downloading...")
                        : t.statusMessage;
                }
                return TextUtils.join(" · ", segs);
            }
            return !TextUtils.isEmpty(t.statusMessage) ? t.statusMessage : "";
        }

        private void populateTaskActions(LinearLayout actions, final TabletWorkshopDownloadManager.TaskSnapshot t) {
            switch (t.state) {
                case QUEUED:
                    if (t.queuePosition > 1) {
                        addTaskAction(actions, TabletUiHelper.tr(activity, "置顶", "置頂", "Top"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_PRIMARY,
                            v -> manager.prioritizeTask(t.publishedFileId));
                    }
                    addTaskAction(actions, TabletUiHelper.tr(activity, "暂停", "暫停", "Pause"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                        v -> manager.pauseTask(t.publishedFileId));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "取消", "取消", "Cancel"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.cancelTask(t.publishedFileId));
                    break;
                case DOWNLOADING:
                case RESOLVING_BRANCH:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "暂停", "暫停", "Pause"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                        v -> manager.pauseTask(t.publishedFileId));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "取消", "取消", "Cancel"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.cancelTask(t.publishedFileId));
                    break;
                case IMPORTING:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "写入中…", "寫入中…", "Importing…"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_MUTED, null);
                    break;
                case PAUSED:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "继续", "繼續", "Resume"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                        v -> manager.resumeTask(t.publishedFileId));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.cancelTask(t.publishedFileId));
                    break;
                case FAILED:
                case CANCELLED:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "重试", "重試", "Retry"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                        v -> manager.retryTask(t.publishedFileId));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "详情", "詳情", "Error"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                        v -> showTaskErrorDialog(t));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.cancelTask(t.publishedFileId));
                    break;
                case NEEDS_CONFLICT_ACTION:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "处理冲突", "處理衝突", "Resolve"), ExtraSettingsUi.COLOR_PRIMARY, ExtraSettingsUi.COLOR_ON_PRIMARY,
                        v -> handleConflictResolution(t));
                    addTaskAction(actions, TabletUiHelper.tr(activity, "放弃", "放棄", "Discard"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.resolveConflict(t.publishedFileId, false));
                    break;
                case COMPLETED:
                    addTaskAction(actions, TabletUiHelper.tr(activity, "去模组页", "去模組頁", "Open Mods"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                        v -> activity.tabletOpenModsPage());
                    addTaskAction(actions, TabletUiHelper.tr(activity, "移除记录", "移除記錄", "Dismiss"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_MUTED,
                        v -> manager.cancelTask(t.publishedFileId));
                    break;
            }
        }

        private void addTaskAction(LinearLayout parent, String label, int bg, int fg, View.OnClickListener listener) {
            TextView btn = buildPillButton(activity, label, bg, TabletThemeManager.subtleStroke(), fg);
            if (listener != null) {
                btn.setOnClickListener(listener);
            } else {
                btn.setClickable(false);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (parent.getChildCount() > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 6));
            }
            parent.addView(btn, lp);
        }

        private void handleConflictResolution(final TabletWorkshopDownloadManager.TaskSnapshot t) {
            TabletWorkshopDownloadManager.ConflictPayload payload = manager.getConflictPayload(t.publishedFileId);
            if (payload == null || payload.conflicts == null || payload.conflicts.isEmpty()) {
                manager.resolveConflict(t.publishedFileId, true);
                return;
            }
            activity.tabletShowConflictDialog(
                payload.prepared,
                payload.conflicts,
                () -> manager.resolveConflict(t.publishedFileId, false),
                () -> manager.resolveConflict(t.publishedFileId, true)
            );
        }

        private void showTaskErrorDialog(TabletWorkshopDownloadManager.TaskSnapshot t) {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(t.title)
                .setMessage(TextUtils.isEmpty(t.errorMessage) ? "Unknown error" : t.errorMessage)
                .setNegativeButton(android.R.string.ok, null)
                .setPositiveButton(TabletUiHelper.tr(activity, "重试", "重試", "Retry"), (d, w) -> manager.retryTask(t.publishedFileId))
                .show();
        }
    }

    // --- Download Manager Drawer Controller ---

    private static final class DrawerController implements TabletWorkshopDownloadManager.DownloadObserver {
        final SteamWorkshopActivity activity;
        final TabletWorkshopDownloadManager manager;

        FrameLayout overlay;
        View scrim;
        LinearLayout drawer;
        LinearLayout summaryBlock;
        TextView summaryText;
        TextView summaryStats;
        ProgressBar overallProgress;
        TextView concurrencyPill;
        TextView tabQueue;
        TextView tabAttention;
        LinearLayout batchBlock;
        LinearLayout batchActionsRow;
        RecyclerView taskList;
        TaskAdapter adapter;
        TextView footerCount;
        TextView updateCheckStatusText;
        TextView updateCheckButton;
        int activeTab;
        boolean updatableExpanded;
        boolean closing;
        TabletWorkshopDownloadManager.ManagerSnapshot latestSnap;
        final Runnable updateCheckListener = this::handleUpdateCheckStateChanged;
        View headerWrapRef;
        View footerWrapRef;

        DrawerController(SteamWorkshopActivity activity) {
            this.activity = activity;
            this.manager = TabletWorkshopDownloadManager.getInstance(activity);
            this.latestSnap = manager.getSnapshot();
            this.activeTab = savedDrawerTab == TAB_ATTENTION ? TAB_ATTENTION : TAB_QUEUE;
            List<TabletWorkshopDownloadManager.TaskSnapshot> tasks = latestSnap != null ? latestSnap.tasks : null;
            int q = filterTasks(tasks, FILTER_QUEUE).size();
            int a = filterTasks(tasks, FILTER_ATTENTION).size();
            if (activeTab == TAB_QUEUE && q == 0 && a > 0) {
                activeTab = TAB_ATTENTION;
            } else if (activeTab == TAB_ATTENTION && a == 0 && q > 0) {
                activeTab = TAB_QUEUE;
            } else if (activeTab == TAB_ATTENTION && a == 0 && q == 0) {
                if (!collectUpdatablesExcludingTasks(activity, latestSnap).isEmpty()) {
                    activeTab = TAB_QUEUE;
                }
            }
        }

        void show() {
            if (activity == null || activity.destroyed) {
                return;
            }
            ViewGroup content = null;
            try {
                View found = activity.findViewById(android.R.id.content);
                if (found instanceof ViewGroup) {
                    content = (ViewGroup) found;
                }
            } catch (Throwable ignored) {
            }
            if (content == null) {
                return;
            }

            overlay = new FrameLayout(activity);
            overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));

            scrim = new View(activity);
            scrim.setBackgroundColor(TabletThemeManager.overlayScrim());
            scrim.setAlpha(0f);
            scrim.setOnClickListener(v -> {
                DRAWERS.remove(activity);
                close(true);
            });
            overlay.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));

            drawer = buildDrawer();
            FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(
                computeDrawerWidth(activity),
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END
            );
            overlay.addView(drawer, dLp);

            content.addView(overlay);
            try {
                overlay.setOnApplyWindowInsetsListener((v, insets) -> {
                    int top = 0;
                    int bottom = 0;
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets bars = insets.getInsets(
                            android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout()
                        );
                        top = bars.top;
                        bottom = bars.bottom;
                    } else {
                        top = insets.getSystemWindowInsetTop();
                        bottom = insets.getSystemWindowInsetBottom();
                    }
                    if (top > 0 || bottom > 0) {
                        applyContentInsets(top, bottom);
                    }
                    return insets;
                });
                overlay.requestApplyInsets();
            } catch (Throwable ignored) {
            }
            applyInitialContentInsets();
            manager.addObserver(this);
            TabletWorkshopAutoUpdateHelper.addListener(updateCheckListener);
            render(manager.getSnapshot());

            final int fullWidth = Math.max(1, computeDrawerWidth(activity));
            drawer.setTranslationX(fullWidth);
            drawer.animate()
                .translationX(0f)
                .setDuration(260L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
            scrim.animate().alpha(1f).setDuration(220L).start();
        }

        void detach() {
            try {
                manager.removeObserver(this);
            } catch (Throwable ignored) {
            }
            closing = true;
            removeOverlay();
        }

        void close(boolean animate) {
            if (closing) {
                return;
            }
            closing = true;
            try {
                manager.removeObserver(this);
            } catch (Throwable ignored) {
            }
            if (!animate || overlay == null || overlay.getParent() == null) {
                removeOverlay();
                return;
            }
            final int fullWidth = drawer != null
                ? (drawer.getWidth() > 0 ? drawer.getWidth() : computeDrawerWidth(activity))
                : computeDrawerWidth(activity);
            if (drawer != null) {
                drawer.animate()
                    .translationX(fullWidth)
                    .setDuration(220L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            }
            if (scrim != null) {
                scrim.animate().alpha(0f).setDuration(180L).start();
            }
            if (overlay != null) {
                overlay.postDelayed(this::removeOverlay, 220L);
            }
        }

        private void removeOverlay() {
            try {
                TabletWorkshopAutoUpdateHelper.removeListener(updateCheckListener);
            } catch (Throwable ignored) {
            }
            try {
                if (overlay != null && overlay.getParent() instanceof ViewGroup) {
                    ((ViewGroup) overlay.getParent()).removeView(overlay);
                }
            } catch (Throwable ignored) {
            }
            overlay = null;
            scrim = null;
            drawer = null;
        }

        private void applyInitialContentInsets() {
            int top = 0;
            try {
                top = TabletUiHelper.statusBarInsetPx(activity);
            } catch (Throwable ignored) {
            }
            int bottom = 0;
            try {
                bottom = navigationBarInsetPx(activity);
            } catch (Throwable ignored) {
            }
            applyContentInsets(top, bottom);
        }

        private void applyContentInsets(int topPx, int bottomPx) {
            if (headerWrapRef != null) {
                headerWrapRef.setPadding(
                    ExtraSettingsUi.dp(activity, 18),
                    ExtraSettingsUi.dp(activity, 14) + Math.max(0, topPx),
                    ExtraSettingsUi.dp(activity, 14),
                    0
                );
            }
            if (footerWrapRef != null) {
                footerWrapRef.setPadding(
                    ExtraSettingsUi.dp(activity, 16),
                    ExtraSettingsUi.dp(activity, 11),
                    ExtraSettingsUi.dp(activity, 16),
                    ExtraSettingsUi.dp(activity, 11) + Math.max(0, bottomPx)
                );
            }
        }

        private static int navigationBarInsetPx(Context context) {
            if (context == null) {
                return 0;
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    android.view.WindowManager wm =
                        (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
                    if (wm != null) {
                        android.view.WindowInsets wi = wm.getCurrentWindowMetrics().getWindowInsets();
                        int bottom = wi.getInsets(
                            android.view.WindowInsets.Type.navigationBars()
                                | android.view.WindowInsets.Type.displayCutout()
                        ).bottom;
                        if (bottom > 0) {
                            return bottom;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            try {
                int resId = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
                if (resId > 0) {
                    int px = context.getResources().getDimensionPixelSize(resId);
                    if (px > 1) {
                        return px;
                    }
                }
            } catch (Throwable ignored) {
            }
            return 0;
        }

        private static int computeDrawerWidth(SteamWorkshopActivity activity) {
            int screenW = activity.getResources().getDisplayMetrics().widthPixels;
            int width;
            if (ExtraSettingsUi.isWideLayout(activity)) {
                width = Math.min(ExtraSettingsUi.dp(activity, 404), Math.round(screenW * 0.40f));
            } else {
                width = Math.round(screenW * 0.88f);
                width = Math.max(ExtraSettingsUi.dp(activity, 320), width);
            }
            return Math.max(ExtraSettingsUi.dp(activity, 280), Math.min(width, screenW));
        }

        private GradientDrawable buildDrawerBackground() {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(ExtraSettingsUi.COLOR_SURFACE);
            float r = ExtraSettingsUi.dp(activity, 20);
            gd.setCornerRadii(new float[] { r, r, 0f, 0f, 0f, 0f, r, r });
            return gd;
        }

        private LinearLayout buildDrawer() {
            LinearLayout panel = new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackground(buildDrawerBackground());
            panel.setElevation(ExtraSettingsUi.dp(activity, 20));
            panel.setClipChildren(false);
            panel.setClipToPadding(false);

            LinearLayout headerWrap = new LinearLayout(activity);
            headerWrapRef = headerWrap;
            headerWrap.setOrientation(LinearLayout.VERTICAL);
            headerWrap.setPadding(
                ExtraSettingsUi.dp(activity, 18),
                ExtraSettingsUi.dp(activity, 14),
                ExtraSettingsUi.dp(activity, 14),
                0
            );

            LinearLayout row1 = ExtraSettingsUi.horizontal(activity);
            row1.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = ExtraSettingsUi.text(
                activity,
                TabletUiHelper.tr(activity, "下载管理", "下載管理", "Downloads"),
                16f,
                ExtraSettingsUi.COLOR_ON_SURFACE,
                Typeface.BOLD
            );
            row1.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            boolean supplyOn = SteamWorkshopPreferences.isSupplyStationEnabled(activity);
            final TextView channelPill = buildPillButton(
                activity,
                channelLabel(activity),
                supplyOn ? ExtraSettingsUi.COLOR_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                supplyOn ? ExtraSettingsUi.COLOR_PRIMARY : TabletThemeManager.subtleStroke(),
                supplyOn ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_ON_SURFACE
            );
            channelPill.setTag("ws_dl_channel_pill");
            channelPill.setOnClickListener(v -> showChannelPickerDialog(activity, channelPill));
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chLp.setMarginEnd(ExtraSettingsUi.dp(activity, 6));
            row1.addView(channelPill, chLp);
            TabletWorkshopWorkspaceLayout.registerDownloadsChannelPill(activity, channelPill);

            concurrencyPill = buildPillButton(
                activity,
                concurrencyLabel(activity, manager.getMaxConcurrent()),
                ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                TabletThemeManager.subtleStroke(),
                ExtraSettingsUi.COLOR_ON_SURFACE
            );
            concurrencyPill.setTag("ws_dl_concurrency_pill");
            concurrencyPill.setOnClickListener(v -> showConcurrencyPickerDialog(activity, concurrencyPill));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.setMarginEnd(ExtraSettingsUi.dp(activity, 6));
            row1.addView(concurrencyPill, cLp);

            MaterialButton closeBtn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_close_24);
            closeBtn.setContentDescription(TabletUiHelper.tr(activity, "关闭下载管理", "關閉下載管理", "Close"));
            closeBtn.setOnClickListener(v -> {
                DRAWERS.remove(activity);
                close(true);
            });
            int closeSize = ExtraSettingsUi.dp(activity, 32);
            row1.addView(closeBtn, new LinearLayout.LayoutParams(closeSize, closeSize));
            headerWrap.addView(row1);

            LinearLayout updateCheckRow = ExtraSettingsUi.horizontal(activity);
            updateCheckRow.setGravity(Gravity.CENTER_VERTICAL);
            updateCheckStatusText = ExtraSettingsUi.text(activity, "", 11.5f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
            updateCheckStatusText.setSingleLine(true);
            updateCheckStatusText.setEllipsize(TextUtils.TruncateAt.END);
            updateCheckRow.addView(updateCheckStatusText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            updateCheckButton = buildPillButton(
                activity,
                TabletUiHelper.tr(activity, "检查更新", "檢查更新", "Check"),
                ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                TabletThemeManager.subtleStroke(),
                ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
            );
            updateCheckButton.setContentDescription(TabletUiHelper.tr(activity, "检查 MOD 更新", "檢查 MOD 更新", "Check for mod updates"));
            updateCheckButton.setOnClickListener(v -> TabletWorkshopAutoUpdateHelper.manualCheck(activity));
            LinearLayout.LayoutParams ucLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ucLp.setMarginStart(ExtraSettingsUi.dp(activity, 6));
            updateCheckRow.addView(updateCheckButton, ucLp);
            LinearLayout.LayoutParams ucrLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ucrLp.topMargin = ExtraSettingsUi.dp(activity, 8);
            headerWrap.addView(updateCheckRow, ucrLp);
            updateUpdateCheckRow();

            summaryBlock = new LinearLayout(activity);
            summaryBlock.setOrientation(LinearLayout.VERTICAL);
            LinearLayout summaryRow = ExtraSettingsUi.horizontal(activity);
            summaryRow.setGravity(Gravity.CENTER_VERTICAL);
            summaryText = ExtraSettingsUi.text(activity, "", 12f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
            summaryText.setSingleLine(true);
            summaryText.setEllipsize(TextUtils.TruncateAt.END);
            summaryRow.addView(summaryText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            summaryStats = ExtraSettingsUi.text(activity, "", 11.5f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
            summaryStats.setSingleLine(true);
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stLp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            summaryRow.addView(summaryStats, stLp);
            LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            srLp.topMargin = ExtraSettingsUi.dp(activity, 12);
            summaryBlock.addView(summaryRow, srLp);

            overallProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            overallProgress.setMax(100);
            LinearLayout.LayoutParams opLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 4));
            opLp.topMargin = ExtraSettingsUi.dp(activity, 8);
            summaryBlock.addView(overallProgress, opLp);
            headerWrap.addView(summaryBlock);

            LinearLayout segmentRow = ExtraSettingsUi.horizontal(activity);
            segmentRow.setPadding(
                ExtraSettingsUi.dp(activity, 3),
                ExtraSettingsUi.dp(activity, 3),
                ExtraSettingsUi.dp(activity, 3),
                ExtraSettingsUi.dp(activity, 3)
            );
            segmentRow.setBackground(TabletUiHelper.makeRoundedBg(
                TabletThemeManager.drawerBg(),
                TabletThemeManager.subtleStroke(),
                ExtraSettingsUi.dp(activity, 1),
                ExtraSettingsUi.dp(activity, 999)
            ));
            tabQueue = buildSegmentTab();
            tabQueue.setOnClickListener(v -> selectTab(TAB_QUEUE));
            segmentRow.addView(tabQueue, new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(activity, 30), 1f));
            tabAttention = buildSegmentTab();
            tabAttention.setOnClickListener(v -> selectTab(TAB_ATTENTION));
            LinearLayout.LayoutParams taLp = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(activity, 30), 1f);
            taLp.setMarginStart(ExtraSettingsUi.dp(activity, 4));
            segmentRow.addView(tabAttention, taLp);
            LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            segLp.topMargin = ExtraSettingsUi.dp(activity, 12);
            headerWrap.addView(segmentRow, segLp);

            LinearLayout batchWrap = ExtraSettingsUi.horizontal(activity);
            batchWrap.setGravity(Gravity.CENTER_VERTICAL);
            HorizontalScrollView batchScroll = new HorizontalScrollView(activity);
            batchScroll.setHorizontalScrollBarEnabled(false);
            batchScroll.setClipToPadding(false);
            batchActionsRow = ExtraSettingsUi.horizontal(activity);
            batchActionsRow.setGravity(Gravity.CENTER_VERTICAL);
            batchScroll.addView(batchActionsRow);
            batchWrap.addView(batchScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            batchBlock = batchWrap;
            LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bbLp.topMargin = ExtraSettingsUi.dp(activity, 10);
            headerWrap.addView(batchWrap, bbLp);

            View headerSpace = new View(activity);
            headerWrap.addView(headerSpace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 12)));

            panel.addView(headerWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View divider = new View(activity);
            divider.setBackgroundColor(TabletThemeManager.subtleDivider());
            panel.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 1)));

            taskList = new RecyclerView(activity);
            taskList.setItemAnimator(null);
            taskList.setClipChildren(true);
            taskList.setClipToPadding(true);
            taskList.setBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
            taskList.setPadding(
                ExtraSettingsUi.dp(activity, 14),
                ExtraSettingsUi.dp(activity, 12),
                ExtraSettingsUi.dp(activity, 14),
                ExtraSettingsUi.dp(activity, 12)
            );
            taskList.setLayoutManager(new LinearLayoutManager(activity));
            adapter = new TaskAdapter();
            taskList.setAdapter(adapter);
            panel.addView(taskList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            View footerDivider = new View(activity);
            footerDivider.setBackgroundColor(TabletThemeManager.subtleDivider());
            panel.addView(footerDivider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 1)));

            LinearLayout footer = ExtraSettingsUi.vertical(activity);
            footerWrapRef = footer;
            footer.setBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
            footer.setPadding(
                ExtraSettingsUi.dp(activity, 16),
                ExtraSettingsUi.dp(activity, 11),
                ExtraSettingsUi.dp(activity, 16),
                ExtraSettingsUi.dp(activity, 11)
            );

            MaterialCardView libraryEntry = ExtraSettingsUi.card(activity);
            libraryEntry.setRadius(ExtraSettingsUi.dp(activity, 14));
            libraryEntry.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);
            libraryEntry.setStrokeColor(Color.argb(45, 143, 150, 165));
            libraryEntry.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));
            libraryEntry.setClickable(true);
            libraryEntry.setFocusable(true);
            libraryEntry.setContentDescription(TabletUiHelper.tr(activity, "打开已下载库", "開啟已下載庫", "Open downloaded library"));
            libraryEntry.setOnClickListener(v -> openLibraryPage());
            LinearLayout libContent = ExtraSettingsUi.cardContent(activity, libraryEntry);
            libContent.setOrientation(LinearLayout.HORIZONTAL);
            libContent.setGravity(Gravity.CENTER_VERTICAL);
            libContent.setPadding(
                ExtraSettingsUi.dp(activity, 12),
                ExtraSettingsUi.dp(activity, 11),
                ExtraSettingsUi.dp(activity, 12),
                ExtraSettingsUi.dp(activity, 11)
            );
            ImageView libIcon = new ImageView(activity);
            libIcon.setImageResource(R.drawable.ic_folder_24);
            libIcon.setColorFilter(ExtraSettingsUi.COLOR_PRIMARY);
            libContent.addView(libIcon, new LinearLayout.LayoutParams(ExtraSettingsUi.dp(activity, 24), ExtraSettingsUi.dp(activity, 24)));
            LinearLayout libTexts = ExtraSettingsUi.vertical(activity);
            LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ltLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
            libContent.addView(libTexts, ltLp);
            TextView libTitle = ExtraSettingsUi.text(
                activity,
                TabletUiHelper.tr(activity, "已下载库", "已下載庫", "Downloaded Library"),
                13.5f,
                ExtraSettingsUi.COLOR_ON_SURFACE,
                Typeface.BOLD
            );
            libTitle.setSingleLine(true);
            libTexts.addView(libTitle);
            footerCount = ExtraSettingsUi.text(activity, "", 11f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
            footerCount.setSingleLine(true);
            footerCount.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fcLp.topMargin = ExtraSettingsUi.dp(activity, 1);
            libTexts.addView(footerCount, fcLp);
            ImageView libChevron = new ImageView(activity);
            libChevron.setImageResource(R.drawable.ic_ms_chevron_right_24);
            libChevron.setColorFilter(ExtraSettingsUi.COLOR_PRIMARY);
            LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(ExtraSettingsUi.dp(activity, 22), ExtraSettingsUi.dp(activity, 22));
            chevLp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            libContent.addView(libChevron, chevLp);
            footer.addView(libraryEntry, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            panel.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            attachHeaderSwipe(headerWrap, panel);
            return panel;
        }

        private TextView buildSegmentTab() {
            TextView tv = ExtraSettingsUi.text(activity, "", 12f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setClickable(true);
            tv.setFocusable(true);
            return tv;
        }

        private void attachHeaderSwipe(final View header, final LinearLayout panel) {
            final float[] downX = { 0f };
            final boolean[] dragging = { false };
            header.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX[0] = ev.getRawX();
                        dragging[0] = false;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dx = ev.getRawX() - downX[0];
                        if (dx > ExtraSettingsUi.dp(activity, 8)) {
                            dragging[0] = true;
                            panel.setTranslationX(Math.max(0f, dx));
                            if (scrim != null) {
                                int w = Math.max(1, panel.getWidth());
                                scrim.setAlpha(Math.max(0f, 1f - dx / w));
                            }
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL: {
                        if (dragging[0]) {
                            float w = Math.max(1, panel.getWidth());
                            if (panel.getTranslationX() > w * 0.25f) {
                                DRAWERS.remove(activity);
                                close(true);
                            } else {
                                panel.animate().translationX(0f).setDuration(160L).start();
                                if (scrim != null) {
                                    scrim.animate().alpha(1f).setDuration(160L).start();
                                }
                            }
                        }
                        dragging[0] = false;
                        return true;
                    }
                    default:
                        return false;
                }
            });
        }

        private void handleUpdateCheckStateChanged() {
            if (closing) {
                return;
            }
            updateUpdateCheckRow();
            // 检查完成后立即重排可更新列表，避免要关掉抽屉再打开才出现新更新
            if (!TabletWorkshopAutoUpdateHelper.isChecking()) {
                render(manager.getSnapshot());
            }
        }

        private void updateUpdateCheckRow() {
            if (updateCheckStatusText == null || updateCheckButton == null) {
                return;
            }
            boolean checking = TabletWorkshopAutoUpdateHelper.isChecking();
            if (checking) {
                updateCheckStatusText.setText(TabletUiHelper.tr(activity, "正在检查 MOD 更新…", "正在檢查 MOD 更新…", "Checking for mod updates…"));
                updateCheckButton.setText(TabletUiHelper.tr(activity, "检查中…", "檢查中…", "Checking…"));
                updateCheckButton.setEnabled(false);
                updateCheckButton.setAlpha(0.6f);
                return;
            }
            updateCheckButton.setEnabled(true);
            updateCheckButton.setAlpha(1f);
            updateCheckButton.setText(TabletUiHelper.tr(activity, "检查更新", "檢查更新", "Check"));
            long last = TabletWorkshopAutoUpdateHelper.getLastCheckAtMs(activity);
            if (last <= 0L) {
                updateCheckStatusText.setText(TabletUiHelper.tr(activity, "尚未检查过更新", "尚未檢查過更新", "Not checked yet"));
            } else {
                updateCheckStatusText.setText(TabletUiHelper.tr(
                    activity,
                    "上次检查：" + formatCheckTime(last),
                    "上次檢查：" + formatCheckTime(last),
                    "Last checked: " + formatCheckTime(last)
                ));
            }
        }

        private String formatCheckTime(long ms) {
            if (ms <= 0L) {
                return "";
            }
            try {
                return new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(ms));
            } catch (Throwable ignored) {
                return "";
            }
        }

        private void openUpdatableDetail(final SteamWorkshopLibrary.Entry entry) {
            if (entry == null || TextUtils.isEmpty(entry.publishedFileId)) {
                return;
            }
            final String id = entry.publishedFileId.trim();
            DRAWERS.remove(activity);
            close(false);
            activity.tabletOpenItemById(id);
        }

        private void openLibraryPage() {
            boolean onLibrary = false;
            try {
                if (activity.screenHost != null && activity.screenHost.getTag() instanceof Integer) {
                    onLibrary = ((Integer) activity.screenHost.getTag()).intValue() == 2;
                }
            } catch (Throwable ignored) {
            }
            close(false);
            if (!onLibrary) {
                activity.tabletShowDownloads();
            }
        }

        private void selectTab(int tab) {
            if (activeTab == tab) {
                return;
            }
            activeTab = tab;
            savedDrawerTab = tab;
            render(latestSnap);
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (activity.destroyed || closing) {
                return;
            }
            render(snap);
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
        }

        @Override
        public void onDownloadMessage(String message) {
        }

        void render(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (snap == null || summaryText == null) {
                return;
            }
            latestSnap = snap;
            List<TabletWorkshopDownloadManager.TaskSnapshot> queue = filterTasks(snap.tasks, FILTER_QUEUE);
            List<TabletWorkshopDownloadManager.TaskSnapshot> attention = filterTasks(snap.tasks, FILTER_ATTENTION);
            List<SteamWorkshopLibrary.Entry> updatableEntries = collectUpdatablesExcludingTasks(activity, snap);
            boolean hasAny = !queue.isEmpty() || !attention.isEmpty();

            // 没有任何任务时整块隐藏，不渲染「当前没有活跃下载任务」占位行
            int newSummaryVis = hasAny ? View.VISIBLE : View.GONE;
            if (summaryBlock.getVisibility() != newSummaryVis) {
                summaryBlock.setVisibility(newSummaryVis);
                if (headerWrapRef != null) {
                    headerWrapRef.requestLayout();
                }
            }
            if (hasAny) {
                summaryText.setText(buildSummaryText(snap));
                String speed = TabletWorkshopDownloadManager.formatSpeed(snap.totalBytesPerSec);
                if (snap.anyActiveWork) {
                    summaryStats.setText((speed.isEmpty() ? "" : speed + " · ") + snap.overallPercent + "%");
                    overallProgress.setVisibility(View.VISIBLE);
                    overallProgress.setIndeterminate(snap.overallPercent == 0 && snap.activeCount > 0);
                    overallProgress.setProgress(snap.overallPercent);
                } else {
                    summaryStats.setText("");
                    overallProgress.setVisibility(View.GONE);
                }
            }

            concurrencyPill.setText(concurrencyLabel(activity, manager.getMaxConcurrent()));
            updateUpdateCheckRow();

            styleSegmentTab(tabQueue, activeTab == TAB_QUEUE);
            styleSegmentTab(tabAttention, activeTab == TAB_ATTENTION);
            tabQueue.setText(TabletUiHelper.tr(activity, "下载队列 (" + queue.size() + ")", "下載佇列 (" + queue.size() + ")", "Queue (" + queue.size() + ")"));
            tabAttention.setText(TabletUiHelper.tr(activity, "待处理/暂停 (" + attention.size() + ")", "待處理/暫停 (" + attention.size() + ")", "Attention (" + attention.size() + ")"));

            updateBatchActions(snap);

            int libCount = 0;
            try {
                List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
                libCount = entries != null ? entries.size() : 0;
            } catch (Throwable ignored) {
            }
            footerCount.setText(TabletUiHelper.tr(
                activity,
                "已安装 " + libCount + " 个 MOD · 查看与管理",
                "已安裝 " + libCount + " 個 MOD · 檢視與管理",
                libCount + " mods installed · Manage"
            ));

            List<TabletWorkshopDownloadManager.TaskSnapshot> rows = activeTab == TAB_QUEUE ? queue : attention;
            boolean hasActiveQueue = false;
            for (TabletWorkshopDownloadManager.TaskSnapshot t : queue) {
                if (t != null
                    && t.state != TabletWorkshopDownloadManager.TaskState.COMPLETED
                    && t.state != TabletWorkshopDownloadManager.TaskState.CANCELLED) {
                    hasActiveQueue = true;
                    break;
                }
            }
            boolean collapseUpdatable = activeTab == TAB_QUEUE && hasActiveQueue && !updatableExpanded && !updatableEntries.isEmpty();
            adapter.submit(rows, activeTab == TAB_QUEUE ? updatableEntries : null, activeTab, collapseUpdatable);
        }

        private String buildSummaryText(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            List<String> parts = new ArrayList<>();
            if (snap.activeCount > 0) parts.add(TabletUiHelper.tr(activity, "下载中 " + snap.activeCount, "下載中 " + snap.activeCount, "Active " + snap.activeCount));
            if (snap.queuedCount > 0) parts.add(TabletUiHelper.tr(activity, "排队 " + snap.queuedCount, "排隊 " + snap.queuedCount, "Queued " + snap.queuedCount));
            if (snap.pausedCount > 0) parts.add(TabletUiHelper.tr(activity, "暂停 " + snap.pausedCount, "暫停 " + snap.pausedCount, "Paused " + snap.pausedCount));
            if (snap.conflictCount > 0) parts.add(TabletUiHelper.tr(activity, "冲突 " + snap.conflictCount, "衝突 " + snap.conflictCount, "Conflict " + snap.conflictCount));
            if (snap.failedCount > 0) parts.add(TabletUiHelper.tr(activity, "失败 " + snap.failedCount, "失敗 " + snap.failedCount, "Failed " + snap.failedCount));
            if (snap.completedCount > 0) parts.add(TabletUiHelper.tr(activity, "已完成 " + snap.completedCount, "已完成 " + snap.completedCount, "Done " + snap.completedCount));
            return TextUtils.join(" · ", parts);
        }

        private void styleSegmentTab(TextView tv, boolean selected) {
            tv.setTextColor(selected ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_MUTED);
            tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            if (selected) {
                tv.setBackground(TabletUiHelper.makeRoundedBg(
                    ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                    0,
                    0,
                    ExtraSettingsUi.dp(activity, 999)
                ));
            } else {
                tv.setBackground(null);
            }
        }

        private void updateBatchActions(final TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            batchActionsRow.removeAllViews();
            int secondaryBg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
            int secondaryStroke = Color.argb(50, 143, 150, 165);
            int secondaryText = ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT;
            if (activeTab == TAB_QUEUE) {
                if (snap.anyActiveWork) {
                    addBatchAction(
                        TabletUiHelper.tr(activity, "全部暂停", "全部暫停", "Pause All"),
                        ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                        Color.argb(50, 143, 150, 165),
                        ExtraSettingsUi.COLOR_ON_SURFACE,
                        v -> manager.pauseAll()
                    );
                }
                if (snap.completedCount > 0) {
                    addBatchAction(
                        TabletUiHelper.tr(activity, "清理已完成 (" + snap.completedCount + ")", "清理已完成 (" + snap.completedCount + ")", "Clear Done (" + snap.completedCount + ")"),
                        secondaryBg,
                        secondaryStroke,
                        secondaryText,
                        v -> manager.clearCompletedTasks()
                    );
                }
                if (snap.anyActiveWork) {
                    addBatchAction(
                        TabletUiHelper.tr(activity, "全部取消", "全部取消", "Cancel All"),
                        Color.argb(30, 255, 180, 171),
                        Color.argb(90, 255, 180, 171),
                        ExtraSettingsUi.COLOR_ERROR,
                        v -> confirmCancelAll()
                    );
                }
            } else {
                if (snap.pausedCount > 0) {
                    addBatchAction(
                        TabletUiHelper.tr(activity, "全部继续 (" + snap.pausedCount + ")", "全部繼續 (" + snap.pausedCount + ")", "Resume All (" + snap.pausedCount + ")"),
                        ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                        Color.argb(50, 143, 150, 165),
                        ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                        v -> manager.resumeAllPaused()
                    );
                }
                if (snap.failedCount > 0) {
                    addBatchAction(
                        TabletUiHelper.tr(activity, "全部重试 (" + snap.failedCount + ")", "全部重試 (" + snap.failedCount + ")", "Retry Failed (" + snap.failedCount + ")"),
                        Color.argb(44, 244, 67, 54),
                        Color.argb(80, 244, 67, 54),
                        ExtraSettingsUi.COLOR_ERROR,
                        v -> manager.retryAllFailed()
                    );
                }
                if (snap.failedCount > 0) {
                    final int failedCount = snap.failedCount;
                    addBatchAction(
                        TabletUiHelper.tr(activity, "清理失败记录 (" + failedCount + ")", "清理失敗記錄 (" + failedCount + ")", "Clear Failed (" + failedCount + ")"),
                        secondaryBg,
                        secondaryStroke,
                        secondaryText,
                        v -> confirmClearFailed(failedCount)
                    );
                }
            }
            int newVis = batchActionsRow.getChildCount() > 0 ? View.VISIBLE : View.GONE;
            if (batchBlock.getVisibility() != newVis) {
                batchBlock.setVisibility(newVis);
                if (headerWrapRef != null) {
                    headerWrapRef.requestLayout();
                }
            }
        }

        private void addBatchAction(String label, int bgColor, int strokeColor, int textColor, View.OnClickListener listener) {
            TextView btn = buildPillButton(activity, label, bgColor, strokeColor, textColor);
            btn.setOnClickListener(listener);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (batchActionsRow.getChildCount() > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            }
            batchActionsRow.addView(btn, lp);
        }

        private void confirmClearFailed(int count) {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "清理失败记录", "清理失敗記錄", "Clear Failed Records"))
                .setMessage(TabletUiHelper.tr(
                    activity,
                    "确认清理 " + count + " 条失败任务记录吗？已安装的 MOD 不会被删除。",
                    "確認清理 " + count + " 條失敗任務記錄嗎？已安裝的 MOD 不會被刪除。",
                    "Clear " + count + " failed task record(s)? Installed mods will not be deleted."
                ))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> manager.clearFailedTasks())
                .show();
        }

        private void confirmCancelAll() {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "取消全部下载任务", "取消全部下載任務", "Cancel All Downloads"))
                .setMessage(TabletUiHelper.tr(activity, "确认取消所有进行中、排队中及已暂停的任务吗？", "確認取消所有進行中、排隊中及已暫停的任務嗎？", "Cancel all active, queued, and paused tasks?"))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> manager.cancelAllActive())
                .show();
        }

        private final class TaskAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
            private List<TabletWorkshopDownloadManager.TaskSnapshot> rows = new ArrayList<>();
            private List<SteamWorkshopLibrary.Entry> updatables = new ArrayList<>();
            private int tab = TAB_QUEUE;
            private boolean collapsed = false;
            private String lastSignature = "";

            void submit(List<TabletWorkshopDownloadManager.TaskSnapshot> newRows, List<SteamWorkshopLibrary.Entry> newUpdatables, int tabIndex, boolean collapseUpdatable) {
                List<TabletWorkshopDownloadManager.TaskSnapshot> safe = newRows != null ? newRows : new ArrayList<TabletWorkshopDownloadManager.TaskSnapshot>();
                List<SteamWorkshopLibrary.Entry> safeUpd = (tabIndex == TAB_QUEUE && newUpdatables != null)
                    ? newUpdatables
                    : new ArrayList<SteamWorkshopLibrary.Entry>();
                String sig = signature(safe, safeUpd, tabIndex, collapseUpdatable);
                boolean same = sig.equals(lastSignature);
                this.rows = safe;
                this.updatables = safeUpd;
                this.tab = tabIndex;
                this.collapsed = collapseUpdatable;
                if (!same) {
                    lastSignature = sig;
                    notifyDataSetChanged();
                    return;
                }
                if (taskList != null) {
                    for (int i = 0; i < taskList.getChildCount(); i++) {
                        View child = taskList.getChildAt(i);
                        int pos = taskList.getChildAdapterPosition(child);
                        if (pos >= 0 && pos < rows.size()) {
                            updateTaskCardViewsInPlace(child, rows.get(pos));
                        }
                    }
                }
            }

            private String signature(
                List<TabletWorkshopDownloadManager.TaskSnapshot> list,
                List<SteamWorkshopLibrary.Entry> updList,
                int tabIndex,
                boolean collapseUpdatable
            ) {
                StringBuilder sb = new StringBuilder(list.size() * 24 + updList.size() * 16 + 16);
                sb.append(tabIndex).append(collapseUpdatable ? 'C' : 'E').append(';');
                for (SteamWorkshopLibrary.Entry e : updList) {
                    sb.append(e.publishedFileId).append('|').append(e.title).append('|').append(e.remoteUpdatedAtMs).append(';');
                }
                sb.append('#');
                for (TabletWorkshopDownloadManager.TaskSnapshot t : list) {
                    sb.append(t.publishedFileId).append('|').append(t.state.ordinal()).append('|').append(t.queuePosition).append('|').append(t.conflictCount).append(';');
                }
                return sb.toString();
            }

            private int updatableRowCount() {
                if (tab != TAB_QUEUE || updatables.isEmpty()) {
                    return 0;
                }
                return collapsed ? 1 : 1 + updatables.size();
            }

            private boolean hasActiveTaskRows() {
                for (TabletWorkshopDownloadManager.TaskSnapshot t : rows) {
                    if (t != null
                        && t.state != TabletWorkshopDownloadManager.TaskState.COMPLETED
                        && t.state != TabletWorkshopDownloadManager.TaskState.CANCELLED) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public int getItemCount() {
                int upd = updatableRowCount();
                if (rows.isEmpty()) {
                    return upd > 0 ? upd : 1;
                }
                return rows.size() + upd;
            }

            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                FrameLayout box = new FrameLayout(activity);
                box.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new SimpleHolder(box);
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                FrameLayout box = ((SimpleHolder) holder).box;
                box.removeAllViews();
                box.setPadding(0, 0, 0, 0);
                int upd = updatableRowCount();
                int taskCount = rows.size();
                if (position < taskCount) {
                    box.setPadding(0, 0, 0, ExtraSettingsUi.dp(activity, 10));
                    box.addView(buildTaskCard(rows.get(position)));
                    return;
                }
                int upos = position - taskCount;
                if (upd > 0 && upos < upd) {
                    if (upos == 0) {
                        box.setPadding(0, ExtraSettingsUi.dp(activity, taskCount > 0 ? 4 : 0), 0, ExtraSettingsUi.dp(activity, 12));
                        box.addView(buildUpdatableSectionHeader());
                    } else {
                        box.setPadding(0, 0, 0, ExtraSettingsUi.dp(activity, 10));
                        box.addView(buildUpdatableCard(updatables.get(upos - 1)));
                    }
                    return;
                }
                box.addView(buildEmptyState());
            }

            private View buildUpdatableSectionHeader() {
                LinearLayout row = ExtraSettingsUi.horizontal(activity);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(
                    ExtraSettingsUi.dp(activity, 2),
                    ExtraSettingsUi.dp(activity, 2),
                    ExtraSettingsUi.dp(activity, 2),
                    ExtraSettingsUi.dp(activity, 2)
                );
                final boolean canCollapse = tab == TAB_QUEUE && hasActiveTaskRows() && !updatables.isEmpty();
                int count = updatables.size();
                String baseLabel = TabletUiHelper.tr(activity, "可更新的 MOD (" + count + ")", "可更新的 MOD (" + count + ")", "Updatable mods (" + count + ")");
                String headerLabel = canCollapse ? baseLabel + (collapsed ? "  ▸" : "  ▾") : baseLabel;
                TextView title = ExtraSettingsUi.sectionTitle(activity, headerLabel);
                if (canCollapse) {
                    row.setClickable(true);
                    row.setOnClickListener(v -> {
                        updatableExpanded = !updatableExpanded;
                        render(manager.getSnapshot());
                    });
                }
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView allBtn = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "全部更新 (" + count + ")", "全部更新 (" + count + ")", "Update all (" + count + ")"),
                    ExtraSettingsUi.COLOR_PRIMARY,
                    0,
                    ExtraSettingsUi.COLOR_ON_PRIMARY
                );
                allBtn.setContentDescription(TabletUiHelper.tr(activity, "全部更新", "全部更新", "Update All"));
                allBtn.setOnClickListener(v -> {
                    List<SteamWorkshopLibrary.Entry> list = new ArrayList<>(updatables);
                    enqueueAllUpdatable(activity, list);
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
                row.addView(allBtn, blp);
                return row;
            }

            private View buildUpdatableCard(final SteamWorkshopLibrary.Entry entry) {
                MaterialCardView card = ExtraSettingsUi.card(activity);
                card.setRadius(ExtraSettingsUi.dp(activity, 14));
                card.setStrokeColor(Color.argb(45, 143, 150, 165));
                card.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));
                card.setClickable(true);
                card.setFocusable(true);
                card.setContentDescription(TabletUiHelper.tr(activity, "查看 MOD 详情", "檢視 MOD 詳情", "View mod details"));
                card.setOnClickListener(v -> openUpdatableDetail(entry));
                LinearLayout content = ExtraSettingsUi.cardContent(activity, card);
                content.setPadding(
                    ExtraSettingsUi.dp(activity, 11),
                    ExtraSettingsUi.dp(activity, 10),
                    ExtraSettingsUi.dp(activity, 11),
                    ExtraSettingsUi.dp(activity, 10)
                );
                LinearLayout top = ExtraSettingsUi.horizontal(activity);
                top.setGravity(Gravity.CENTER_VERTICAL);

                ImageView thumb = new ImageView(activity);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_SURFACE_VARIANT, 0, 0, ExtraSettingsUi.dp(activity, 9)));
                int thumbPx = ExtraSettingsUi.dp(activity, 44);
                top.addView(thumb, new LinearLayout.LayoutParams(thumbPx, thumbPx));
                if (activity.imageLoader != null && !TextUtils.isEmpty(entry.previewUrl)) {
                    activity.imageLoader.load(entry.previewUrl, thumb);
                }

                LinearLayout meta = ExtraSettingsUi.vertical(activity);
                LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                metaLp.setMarginStart(ExtraSettingsUi.dp(activity, 9));
                top.addView(meta, metaLp);

                String title = !TextUtils.isEmpty(entry.title) ? entry.title : ("Workshop #" + entry.publishedFileId);
                TextView titleTv = ExtraSettingsUi.text(activity, title, 13f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
                titleTv.setSingleLine(true);
                titleTv.setEllipsize(TextUtils.TruncateAt.END);
                meta.addView(titleTv);

                StringBuilder info = new StringBuilder();
                info.append('#').append(entry.publishedFileId != null ? entry.publishedFileId : "");
                String updateTime = formatUpdatableTime(entry.remoteUpdatedAtMs);
                if (!TextUtils.isEmpty(updateTime)) {
                    info.append(" · ").append(TabletUiHelper.tr(activity, "远端更新于 ", "遠端更新於 ", "Updated ")).append(updateTime);
                }
                TextView infoTv = ExtraSettingsUi.caption(activity, info.toString());
                infoTv.setSingleLine(true);
                infoTv.setEllipsize(TextUtils.TruncateAt.END);
                meta.addView(infoTv);

                StringBuilder extra = new StringBuilder();
                if (entry.fileSizeBytes > 0) {
                    extra.append(TabletUiHelper.tr(activity, "安装大小 ", "安裝大小 ", "Size ")).append(TabletWorkshopDownloadManager.formatBytes(entry.fileSizeBytes));
                }
                if (!TextUtils.isEmpty(entry.workshopBranch)) {
                    if (extra.length() > 0) {
                        extra.append(" · ");
                    }
                    extra.append(TabletUiHelper.tr(activity, "分支 ", "分支 ", "Branch ")).append(entry.workshopBranch);
                }
                if (extra.length() > 0) {
                    TextView extraTv = ExtraSettingsUi.caption(activity, extra.toString());
                    extraTv.setSingleLine(true);
                    extraTv.setEllipsize(TextUtils.TruncateAt.END);
                    meta.addView(extraTv);
                }

                TextView updateBtn = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "更新", "更新", "Update"),
                    ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                    TabletThemeManager.subtleStroke(),
                    ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
                );
                updateBtn.setContentDescription(TabletUiHelper.tr(activity, "更新此 MOD", "更新此 MOD", "Update mod"));
                updateBtn.setOnClickListener(v -> {
                    List<SteamWorkshopLibrary.Entry> one = new ArrayList<>();
                    one.add(entry);
                    enqueueAllUpdatable(activity, one);
                });
                LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ulp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
                top.addView(updateBtn, ulp);
                content.addView(top);
                return card;
            }

            private String formatUpdatableTime(long ms) {
                if (ms <= 0L) {
                    return "";
                }
                try {
                    return new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(ms));
                } catch (Throwable ignored) {
                    return "";
                }
            }

            private View buildEmptyState() {
                MaterialCardView card = ExtraSettingsUi.card(activity);
                card.setRadius(ExtraSettingsUi.dp(activity, 14));
                LinearLayout inner = ExtraSettingsUi.cardContent(activity, card);
                inner.setGravity(Gravity.CENTER);
                inner.setPadding(
                    ExtraSettingsUi.dp(activity, 16),
                    ExtraSettingsUi.dp(activity, 22),
                    ExtraSettingsUi.dp(activity, 16),
                    ExtraSettingsUi.dp(activity, 22)
                );
                TextView main = ExtraSettingsUi.body(
                    activity,
                    tab == TAB_ATTENTION
                        ? TabletUiHelper.tr(activity, "没有失败、暂停或冲突待处理的任务", "沒有失敗、暫停或衝突待處理的任務", "No failed, paused, or conflicting tasks")
                        : TabletUiHelper.tr(activity, "暂无下载任务", "暫無下載任務", "No download tasks")
                );
                main.setGravity(Gravity.CENTER);
                inner.addView(main);
                if (tab == TAB_QUEUE) {
                    TextView hint = ExtraSettingsUi.caption(
                        activity,
                        TabletUiHelper.tr(activity, "在创意工坊选择 MOD 即可开始下载", "在創意工坊選擇 MOD 即可開始下載", "Pick a mod in the Workshop to start downloading")
                    );
                    hint.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    hLp.topMargin = ExtraSettingsUi.dp(activity, 6);
                    inner.addView(hint, hLp);
                }
                return card;
            }

            private View buildTaskCard(final TabletWorkshopDownloadManager.TaskSnapshot t) {
                MaterialCardView card = ExtraSettingsUi.card(activity);
                card.setRadius(ExtraSettingsUi.dp(activity, 14));
                int strokeColor = TabletThemeManager.subtleStroke();
                if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                    strokeColor = ExtraSettingsUi.COLOR_ERROR;
                } else if (t.state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION) {
                    strokeColor = ExtraSettingsUi.COLOR_WARNING;
                } else if (t.state == TabletWorkshopDownloadManager.TaskState.COMPLETED) {
                    strokeColor = ExtraSettingsUi.COLOR_PRIMARY;
                }
                card.setStrokeColor(strokeColor);
                card.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));

                LinearLayout content = ExtraSettingsUi.cardContent(activity, card);
                content.setPadding(ExtraSettingsUi.dp(activity, 11), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 11), ExtraSettingsUi.dp(activity, 10));

                LinearLayout top = ExtraSettingsUi.horizontal(activity);
                top.setGravity(Gravity.CENTER_VERTICAL);

                ImageView thumb = new ImageView(activity);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_SURFACE_VARIANT, 0, 0, ExtraSettingsUi.dp(activity, 9)));
                int thumbPx = ExtraSettingsUi.dp(activity, 40);
                top.addView(thumb, new LinearLayout.LayoutParams(thumbPx, thumbPx));
                if (activity.imageLoader != null && !TextUtils.isEmpty(t.previewUrl)) {
                    activity.imageLoader.load(t.previewUrl, thumb);
                }

                LinearLayout meta = ExtraSettingsUi.vertical(activity);
                LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                metaLp.setMarginStart(ExtraSettingsUi.dp(activity, 9));
                top.addView(meta, metaLp);

                TextView titleTv = ExtraSettingsUi.text(activity, t.title, 13f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
                titleTv.setMaxLines(1);
                titleTv.setEllipsize(TextUtils.TruncateAt.END);
                meta.addView(titleTv);

                String sourceLabel = TabletWorkshopDownloadManager.SOURCE_SUPPLY_STATION.equals(t.source)
                    ? TabletUiHelper.tr(activity, "补给站", "補給站", "Supply")
                    : "Steam";
                String branchText = TextUtils.isEmpty(t.branch) ? "public" : t.branch;
                TextView subTv = ExtraSettingsUi.caption(activity, "#" + t.publishedFileId + " · " + sourceLabel + " · " + branchText);
                subTv.setSingleLine(true);
                subTv.setEllipsize(TextUtils.TruncateAt.END);
                meta.addView(subTv);

                TextView statusBadge = buildStateBadge(t);
                statusBadge.setTag("ws_task_badge");
                top.addView(statusBadge);
                content.addView(top);

                if (t.state == TabletWorkshopDownloadManager.TaskState.DOWNLOADING
                    || t.state == TabletWorkshopDownloadManager.TaskState.RESOLVING_BRANCH
                    || t.state == TabletWorkshopDownloadManager.TaskState.IMPORTING) {
                    ProgressBar pb = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
                    pb.setTag("ws_task_pb");
                    pb.setMax(100);
                    pb.setIndeterminate(t.indeterminate);
                    pb.setProgress(t.percent);
                    LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 4));
                    pbLp.topMargin = ExtraSettingsUi.dp(activity, 8);
                    content.addView(pb, pbLp);
                }

                TextView detailLine = ExtraSettingsUi.caption(activity, buildTaskDetailLine(t));
                detailLine.setTag("ws_task_detail");
                detailLine.setMaxLines(2);
                detailLine.setEllipsize(TextUtils.TruncateAt.END);
                if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                    detailLine.setTextColor(ExtraSettingsUi.COLOR_ERROR);
                    detailLine.setOnClickListener(v -> showTaskErrorDialog(t));
                }
                LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlLp.topMargin = ExtraSettingsUi.dp(activity, 6);
                content.addView(detailLine, dlLp);

                LinearLayout actions = ExtraSettingsUi.horizontal(activity);
                actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                acLp.topMargin = ExtraSettingsUi.dp(activity, 7);
                populateTaskActions(actions, t);
                content.addView(actions, acLp);

                return card;
            }

            private void updateTaskCardViewsInPlace(View cardHolderRoot, TabletWorkshopDownloadManager.TaskSnapshot t) {
                ProgressBar pb = cardHolderRoot.findViewWithTag("ws_task_pb");
                if (pb != null) {
                    pb.setIndeterminate(t.indeterminate);
                    pb.setProgress(t.percent);
                }
                TextView badge = cardHolderRoot.findViewWithTag("ws_task_badge");
                if (badge != null) {
                    applyStateBadge(badge, t);
                }
                TextView detail = cardHolderRoot.findViewWithTag("ws_task_detail");
                if (detail != null) {
                    detail.setText(buildTaskDetailLine(t));
                }
            }

            private TextView buildStateBadge(TabletWorkshopDownloadManager.TaskSnapshot t) {
                TextView tv = ExtraSettingsUi.text(activity, "", 10.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
                tv.setSingleLine(true);
                tv.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 3), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 3));
                applyStateBadge(tv, t);
                return tv;
            }

            private void applyStateBadge(TextView tv, TabletWorkshopDownloadManager.TaskSnapshot t) {
                String label;
                int bg;
                int fg;
                switch (t.state) {
                    case DOWNLOADING:
                        label = t.indeterminate ? TabletUiHelper.tr(activity, "下载中", "下載中", "DL") : (t.percent + "%");
                        bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                        fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                        break;
                    case RESOLVING_BRANCH:
                        label = TabletUiHelper.tr(activity, "解析中", "解析中", "Branch");
                        bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                        fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                        break;
                    case IMPORTING:
                        label = TabletUiHelper.tr(activity, "导入中", "匯入中", "Import");
                        bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                        fg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
                        break;
                    case QUEUED:
                        label = TabletUiHelper.tr(activity, "排队 #" + t.queuePosition, "排隊 #" + t.queuePosition, "#" + t.queuePosition);
                        bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                        fg = ExtraSettingsUi.COLOR_MUTED;
                        break;
                    case PAUSED:
                        label = TabletUiHelper.tr(activity, "已暂停", "已暫停", "Paused");
                        bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                        fg = ExtraSettingsUi.COLOR_WARNING;
                        break;
                    case NEEDS_CONFLICT_ACTION:
                        label = TabletUiHelper.tr(activity, "有冲突", "有衝突", "Conflict");
                        bg = TabletThemeManager.warningTint(48, 32);
                        fg = ExtraSettingsUi.COLOR_WARNING;
                        break;
                    case FAILED:
                        label = TabletUiHelper.tr(activity, "失败", "失敗", "Failed");
                        bg = TabletThemeManager.errorTint(48, 28);
                        fg = ExtraSettingsUi.COLOR_ERROR;
                        break;
                    case COMPLETED:
                        label = TabletUiHelper.tr(activity, "已完成", "已完成", "Done");
                        bg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                        fg = ExtraSettingsUi.COLOR_PRIMARY;
                        break;
                    default:
                        label = TabletUiHelper.tr(activity, "已取消", "已取消", "Cancelled");
                        bg = ExtraSettingsUi.COLOR_SURFACE_VARIANT;
                        fg = ExtraSettingsUi.COLOR_MUTED;
                        break;
                }
                tv.setText(label);
                tv.setTextColor(fg);
                tv.setBackground(TabletUiHelper.makeRoundedBg(bg, 0, 0, ExtraSettingsUi.dp(activity, 999)));
            }

            private String buildTaskDetailLine(TabletWorkshopDownloadManager.TaskSnapshot t) {
                if (t.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
                    return TextUtils.isEmpty(t.errorMessage)
                        ? TabletUiHelper.tr(activity, "下载失败，点击重试", "下載失敗，點擊重試", "Failed; tap to retry")
                        : t.errorMessage;
                }
                if (t.state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION) {
                    return TabletUiHelper.tr(
                        activity,
                        "检测到 " + t.conflictCount + " 个同名本地 MOD 冲突，请确认是否替换",
                        "偵測到 " + t.conflictCount + " 個同名本機 MOD 衝突，請確認是否替換",
                        t.conflictCount + " local conflict(s) found; confirm replacement"
                    );
                }
                if (t.state == TabletWorkshopDownloadManager.TaskState.DOWNLOADING) {
                    List<String> segs = new ArrayList<>();
                    if (t.totalBytes > 0L) {
                        segs.add(TabletWorkshopDownloadManager.formatBytes(t.downloadedBytes)
                            + " / " + TabletWorkshopDownloadManager.formatBytes(t.totalBytes));
                    } else if (t.downloadedBytes > 0L) {
                        segs.add(TabletWorkshopDownloadManager.formatBytes(t.downloadedBytes));
                    }
                    String spd = TabletWorkshopDownloadManager.formatSpeed(t.bytesPerSec);
                    if (!spd.isEmpty()) {
                        segs.add(spd);
                    }
                    String eta = TabletWorkshopDownloadManager.formatEta(t.etaSeconds);
                    if (!eta.isEmpty()) {
                        segs.add(TabletUiHelper.tr(activity, "剩余 " + eta, "剩餘 " + eta, "ETA " + eta));
                    }
                    if (segs.isEmpty()) {
                        return TextUtils.isEmpty(t.statusMessage)
                            ? TabletUiHelper.tr(activity, "正在连接并下载...", "正在連線並下載...", "Downloading...")
                            : t.statusMessage;
                    }
                    return TextUtils.join(" · ", segs);
                }
                if (t.state == TabletWorkshopDownloadManager.TaskState.QUEUED) {
                    return TextUtils.isEmpty(t.statusMessage)
                        ? TabletUiHelper.tr(activity, "等待当前任务完成后自动开始", "等待目前任務完成後自動開始", "Waiting for current tasks to finish")
                        : t.statusMessage;
                }
                return !TextUtils.isEmpty(t.statusMessage) ? t.statusMessage : "";
            }

            private void populateTaskActions(LinearLayout actions, final TabletWorkshopDownloadManager.TaskSnapshot t) {
                switch (t.state) {
                    case QUEUED:
                        if (t.queuePosition > 1) {
                            addTaskAction(actions, TabletUiHelper.tr(activity, "置顶", "置頂", "Top"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_PRIMARY,
                                v -> manager.prioritizeTask(t.publishedFileId));
                        }
                        addTaskAction(actions, TabletUiHelper.tr(activity, "暂停", "暫停", "Pause"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                            v -> manager.pauseTask(t.publishedFileId));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                            v -> manager.cancelTask(t.publishedFileId));
                        break;
                    case DOWNLOADING:
                    case RESOLVING_BRANCH:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "暂停", "暫停", "Pause"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                            v -> manager.pauseTask(t.publishedFileId));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                            v -> manager.cancelTask(t.publishedFileId));
                        break;
                    case IMPORTING:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "写入中…", "寫入中…", "Importing…"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_MUTED, null);
                        break;
                    case PAUSED:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "继续", "繼續", "Resume"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                            v -> manager.resumeTask(t.publishedFileId));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                            v -> manager.cancelTask(t.publishedFileId));
                        break;
                    case FAILED:
                    case CANCELLED:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "重试", "重試", "Retry"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                            v -> manager.retryTask(t.publishedFileId));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "详情", "詳情", "Error"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ON_SURFACE,
                            v -> showTaskErrorDialog(t));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "移除", "移除", "Remove"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                            v -> manager.cancelTask(t.publishedFileId));
                        break;
                    case NEEDS_CONFLICT_ACTION:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "处理冲突", "處理衝突", "Resolve"), ExtraSettingsUi.COLOR_PRIMARY, ExtraSettingsUi.COLOR_ON_PRIMARY,
                            v -> handleConflictResolution(t));
                        addTaskAction(actions, TabletUiHelper.tr(activity, "放弃", "放棄", "Discard"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_ERROR,
                            v -> manager.resolveConflict(t.publishedFileId, false));
                        break;
                    case COMPLETED:
                        addTaskAction(actions, TabletUiHelper.tr(activity, "去模组页", "去模組頁", "Open Mods"), ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                            v -> activity.tabletOpenModsPage());
                        addTaskAction(actions, TabletUiHelper.tr(activity, "移除记录", "移除記錄", "Dismiss"), ExtraSettingsUi.COLOR_SURFACE_VARIANT, ExtraSettingsUi.COLOR_MUTED,
                            v -> manager.cancelTask(t.publishedFileId));
                        break;
                }
            }

            private void addTaskAction(LinearLayout parent, String label, int bg, int fg, View.OnClickListener listener) {
                TextView btn = buildPillButton(activity, label, bg, TabletThemeManager.subtleStroke(), fg);
                if (listener != null) {
                    btn.setOnClickListener(listener);
                } else {
                    btn.setClickable(false);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (parent.getChildCount() > 0) {
                    lp.setMarginStart(ExtraSettingsUi.dp(activity, 6));
                }
                parent.addView(btn, lp);
            }

            private void handleConflictResolution(final TabletWorkshopDownloadManager.TaskSnapshot t) {
                TabletWorkshopDownloadManager.ConflictPayload payload = manager.getConflictPayload(t.publishedFileId);
                if (payload == null || payload.conflicts == null || payload.conflicts.isEmpty()) {
                    manager.resolveConflict(t.publishedFileId, true);
                    return;
                }
                activity.tabletShowConflictDialog(
                    payload.prepared,
                    payload.conflicts,
                    () -> manager.resolveConflict(t.publishedFileId, false),
                    () -> manager.resolveConflict(t.publishedFileId, true)
                );
            }

            private void showTaskErrorDialog(TabletWorkshopDownloadManager.TaskSnapshot t) {
                new MaterialAlertDialogBuilder(activity)
                    .setTitle(t.title)
                    .setMessage(TextUtils.isEmpty(t.errorMessage) ? "Unknown error" : t.errorMessage)
                    .setNegativeButton(android.R.string.ok, null)
                    .setPositiveButton(TabletUiHelper.tr(activity, "重试", "重試", "Retry"), (d, w) -> manager.retryTask(t.publishedFileId))
                    .show();
            }
        }

        private static final class SimpleHolder extends RecyclerView.ViewHolder {
            final FrameLayout box;
            SimpleHolder(FrameLayout box) {
                super(box);
                this.box = box;
            }
        }
    }

    private static TextView buildPillButton(Context ctx, String label, int bgColor, int strokeColor, int textColor) {
        TextView tv = ExtraSettingsUi.text(ctx, label, 12f, textColor, Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(ExtraSettingsUi.dp(ctx, 11), ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 11), ExtraSettingsUi.dp(ctx, 6));
        tv.setBackground(TabletUiHelper.makeRoundedBg(bgColor, strokeColor, ExtraSettingsUi.dp(ctx, 1), ExtraSettingsUi.dp(ctx, 999)));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }
}
