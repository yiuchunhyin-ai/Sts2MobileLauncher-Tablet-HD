package com.godot.game;

import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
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

    private static final WeakHashMap<SteamWorkshopActivity, PageController> CONTROLLERS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, TextView> HEADER_BADGES = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, Integer> HEADER_UPDATE_COUNTS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, ActivityObserver> ACTIVITY_OBSERVERS = new WeakHashMap<>();

    private static volatile int savedFilter = -1;
    private static volatile String savedLibraryQuery = "";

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
            activity.tabletShowDownloads();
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
            activity.tabletShowDownloads();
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
        boolean updateExisting = installedFromStation == useStation;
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
        injectConcurrencyPillIntoAppBar(activity, appBar);
        screen.addView(appBar);

        PageController controller = new PageController(activity, screen);
        CONTROLLERS.put(activity, controller);
        controller.bind();
        controller.attachUpdateAllToAppBar(appBar);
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
    }

    public static void onActivityDestroyed(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        PageController controller = CONTROLLERS.remove(activity);
        if (controller != null) {
            controller.unbind();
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
        Integer cachedUpdatable = HEADER_UPDATE_COUNTS.get(activity);
        int updatable = cachedUpdatable != null ? cachedUpdatable.intValue() : 0;
        int downloadCount = snap.badgeCount();
        int count = updatable > 0 ? updatable : downloadCount;
        if (count <= 0) {
            badge.setVisibility(View.GONE);
            return;
        }
        badge.setText(count > 99 ? "99+" : String.valueOf(count));
        int bgColor;
        int textColor;
        if (updatable > 0) {
            bgColor = ExtraSettingsUi.COLOR_PRIMARY;
            textColor = ExtraSettingsUi.COLOR_ON_PRIMARY;
        } else {
            bgColor = snap.attentionCount() > 0 ? ExtraSettingsUi.COLOR_ERROR : ExtraSettingsUi.COLOR_PRIMARY;
            textColor = snap.attentionCount() > 0 ? Color.WHITE : ExtraSettingsUi.COLOR_ON_PRIMARY;
        }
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
                    Color.argb(46, 255, 179, 0),
                    ExtraSettingsUi.COLOR_WARNING,
                    ExtraSettingsUi.COLOR_WARNING
                );
                pill.setOnClickListener(v -> activity.tabletShowDownloads());
                return pill;
            }
            MaterialButton warn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_error_outline_24);
            warn.setIconTint(ColorStateList.valueOf(ExtraSettingsUi.COLOR_WARNING));
            warn.setOnClickListener(v -> activity.tabletShowDownloads());
            return warn;
        }

        if (snap.state == TabletWorkshopDownloadManager.TaskState.FAILED) {
            if (wide) {
                TextView pill = buildPillButton(
                    activity,
                    TabletUiHelper.tr(activity, "下载失败 · 点击重试", "下載失敗 · 點擊重試", "Failed · Retry"),
                    Color.argb(42, 244, 67, 54),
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
            pill.setOnClickListener(v -> activity.tabletShowDownloads());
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
        box.setOnClickListener(v -> activity.tabletShowDownloads());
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
                out.add(t);
            } else if (filterMode == FILTER_ATTENTION) {
                if (t.state.isAttentionRequired() || t.state == TabletWorkshopDownloadManager.TaskState.PAUSED) {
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
        FrameLayout updateAllWrapper;
        TextView updateAllBadge;

        int activeFilter;
        String libraryQuery = "";
        TabletWorkshopDownloadManager.ManagerSnapshot latestSnap;

        PageController(SteamWorkshopActivity activity, LinearLayout root) {
            this.activity = activity;
            this.root = root;
            this.manager = TabletWorkshopDownloadManager.getInstance(activity);
            this.latestSnap = manager.getSnapshot();
            this.libraryQuery = savedLibraryQuery != null ? savedLibraryQuery : "";
            if (hasPendingOrActiveWork(latestSnap)) {
                int attnCount = latestSnap.attentionCount() + latestSnap.pausedCount;
                if (savedFilter == FILTER_ATTENTION && attnCount > 0) {
                    this.activeFilter = FILTER_ATTENTION;
                } else if (savedFilter == FILTER_ALL) {
                    this.activeFilter = FILTER_ALL;
                } else {
                    this.activeFilter = FILTER_QUEUE;
                }
            } else if (savedFilter == FILTER_ALL) {
                this.activeFilter = FILTER_ALL;
            } else if (savedFilter == FILTER_UPDATABLE) {
                this.activeFilter = FILTER_UPDATABLE;
            } else if (savedFilter == FILTER_BLOCKED) {
                this.activeFilter = FILTER_BLOCKED;
            } else {
                this.activeFilter = FILTER_LIBRARY;
            }
            buildBody();
        }

        private boolean hasPendingOrActiveWork(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            return snap != null && (snap.anyActiveWork || snap.pausedCount > 0 || snap.attentionCount() > 0 || !snap.tasks.isEmpty());
        }

        void bind() {
            manager.addObserver(this);
        }

        void unbind() {
            manager.removeObserver(this);
        }

        private void buildBody() {
            int hPad = ExtraSettingsUi.pageHorizontalPadding(activity);

            // Top summary & batch controls card
            MaterialCardView summaryCard = ExtraSettingsUi.card(activity);
            summaryCard.setRadius(ExtraSettingsUi.dp(activity, 16));
            summaryCard.setStrokeColor(Color.argb(42, 143, 150, 165));
            summaryCard.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));
            LinearLayout summaryInner = ExtraSettingsUi.cardContent(activity, summaryCard);
            summaryInner.setPadding(ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 12));

            LinearLayout topLine = ExtraSettingsUi.horizontal(activity);
            topLine.setGravity(Gravity.CENTER_VERTICAL);
            summaryHeadline = ExtraSettingsUi.text(activity, "", 14f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
            topLine.addView(summaryHeadline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            summaryStats = ExtraSettingsUi.text(activity, "", 12.5f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
            topLine.addView(summaryStats);
            summaryInner.addView(topLine);

            overallProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            overallProgress.setMax(100);
            LinearLayout.LayoutParams opLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(activity, 6));
            opLp.topMargin = ExtraSettingsUi.dp(activity, 8);
            summaryInner.addView(overallProgress, opLp);

            HorizontalScrollView actionsScroll = new HorizontalScrollView(activity);
            actionsScroll.setHorizontalScrollBarEnabled(false);
            batchActionsRow = ExtraSettingsUi.horizontal(activity);
            batchActionsRow.setGravity(Gravity.CENTER_VERTICAL);
            actionsScroll.addView(batchActionsRow);
            batchActionsScroll = actionsScroll;
            LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            asLp.topMargin = ExtraSettingsUi.dp(activity, 10);
            summaryInner.addView(actionsScroll, asLp);

            LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            scLp.setMargins(hPad, ExtraSettingsUi.dp(activity, 10), hPad, ExtraSettingsUi.dp(activity, 6));
            root.addView(summaryCard, scLp);

            // Filter chips bar
            HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
            filterScroll.setHorizontalScrollBarEnabled(false);
            filterScroll.setClipToPadding(false);
            filterScroll.setPadding(hPad, ExtraSettingsUi.dp(activity, 7), hPad, ExtraSettingsUi.dp(activity, 8));
            filterChipsRow = ExtraSettingsUi.horizontal(activity);
            filterScroll.addView(filterChipsRow);
            root.addView(filterScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Installed library search box
            searchBoxWrap = ExtraSettingsUi.horizontal(activity);
            searchBoxWrap.setGravity(Gravity.CENTER_VERTICAL);
            searchBoxWrap.setPadding(ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 4));
            searchBoxWrap.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
                Color.argb(48, 143, 150, 165),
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
            updateSummaryAndActions(snap);
            updateFilterChips(snap);
            searchBoxWrap.setVisibility(
                (activeFilter == FILTER_LIBRARY || activeFilter == FILTER_ALL || activeFilter == FILTER_UPDATABLE || activeFilter == FILTER_BLOCKED)
                    ? View.VISIBLE
                    : View.GONE
            );
            rebuildListRows();
        }

        private void updateSummaryAndActions(final TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            List<String> parts = new ArrayList<>();
            if (snap.activeCount > 0) parts.add(TabletUiHelper.tr(activity, "下载中 " + snap.activeCount, "下載中 " + snap.activeCount, "Active " + snap.activeCount));
            if (snap.queuedCount > 0) parts.add(TabletUiHelper.tr(activity, "排队 " + snap.queuedCount, "排隊 " + snap.queuedCount, "Queued " + snap.queuedCount));
            if (snap.pausedCount > 0) parts.add(TabletUiHelper.tr(activity, "暂停 " + snap.pausedCount, "暫停 " + snap.pausedCount, "Paused " + snap.pausedCount));
            if (snap.conflictCount > 0) parts.add(TabletUiHelper.tr(activity, "冲突 " + snap.conflictCount, "衝突 " + snap.conflictCount, "Conflict " + snap.conflictCount));
            if (snap.failedCount > 0) parts.add(TabletUiHelper.tr(activity, "失败 " + snap.failedCount, "失敗 " + snap.failedCount, "Failed " + snap.failedCount));
            if (snap.completedCount > 0) parts.add(TabletUiHelper.tr(activity, "已完成 " + snap.completedCount, "已完成 " + snap.completedCount, "Done " + snap.completedCount));

            summaryHeadline.setText(parts.isEmpty()
                ? TabletUiHelper.tr(activity, "当前没有活跃下载任务", "目前沒有活躍下載任務", "No active download tasks")
                : TextUtils.join(" · ", parts));

            String speed = TabletWorkshopDownloadManager.formatSpeed(snap.totalBytesPerSec);
            if (snap.anyActiveWork) {
                summaryStats.setText((speed.isEmpty() ? "" : speed + " · ") + snap.overallPercent + "%");
                overallProgress.setVisibility(View.VISIBLE);
                overallProgress.setIndeterminate(snap.overallPercent == 0 && snap.activeCount > 0);
                overallProgress.setProgress(snap.overallPercent);
            } else {
                summaryStats.setText(TabletUiHelper.tr(
                    activity,
                    "已安装 " + activity.tabletGetLibraryEntries().size() + " 个",
                    "已安裝 " + activity.tabletGetLibraryEntries().size() + " 個",
                    activity.tabletGetLibraryEntries().size() + " installed"
                ));
                overallProgress.setVisibility(View.GONE);
            }

            batchActionsRow.removeAllViews();
            if (snap.anyActiveWork) {
                addBatchButton(
                    TabletUiHelper.tr(activity, "全部暂停", "全部暫停", "Pause All"),
                    ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                    ExtraSettingsUi.COLOR_ON_SURFACE,
                    v -> manager.pauseAll()
                );
            }
            if (snap.pausedCount > 0) {
                addBatchButton(
                    TabletUiHelper.tr(activity, "全部继续 (" + snap.pausedCount + ")", "全部繼續 (" + snap.pausedCount + ")", "Resume All"),
                    ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                    ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                    v -> manager.resumeAllPaused()
                );
            }
            if (snap.failedCount > 0) {
                addBatchButton(
                    TabletUiHelper.tr(activity, "全部重试 (" + snap.failedCount + ")", "全部重試 (" + snap.failedCount + ")", "Retry Failed"),
                    Color.argb(44, 244, 67, 54),
                    ExtraSettingsUi.COLOR_ERROR,
                    v -> manager.retryAllFailed()
                );
            }
            if (snap.anyActiveWork || snap.pausedCount > 0) {
                addBatchButton(
                    TabletUiHelper.tr(activity, "全部取消", "全部取消", "Cancel All"),
                    ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                    ExtraSettingsUi.COLOR_ERROR,
                    v -> confirmCancelAll()
                );
            }
            if (snap.completedCount > 0 || snap.failedCount > 0) {
                addBatchButton(
                    TabletUiHelper.tr(activity, "清理已完成/失败", "清理已完成/失敗", "Clear Done/Failed"),
                    ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                    ExtraSettingsUi.COLOR_MUTED,
                    v -> manager.clearTerminalTasks()
                );
            }
            if (batchActionsScroll != null) {
                batchActionsScroll.setVisibility(batchActionsRow.getChildCount() > 0 ? View.VISIBLE : View.GONE);
            }
            updateUpdateAllAffordance(collectUpdatableEntries().size());
        }

        /** 顶部栏右上角（刷新按钮左侧）注入「一键全部更新」图标按钮 + 可更新数徽章。 */
        void attachUpdateAllToAppBar(View appBar) {
            if (!(appBar instanceof FrameLayout) || ((FrameLayout) appBar).getChildCount() == 0) {
                return;
            }
            View first = ((FrameLayout) appBar).getChildAt(0);
            if (!(first instanceof LinearLayout)) {
                return;
            }
            LinearLayout row = (LinearLayout) first;
            MaterialButton btn = ExtraSettingsUi.iconButton(activity, R.drawable.ic_ms_file_download_24);
            btn.setContentDescription(TabletUiHelper.tr(activity, "一键全部更新", "一鍵全部更新", "Update All"));

            FrameLayout wrap = new FrameLayout(activity);
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.addView(btn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));

            TextView badge = ExtraSettingsUi.text(activity, "", 10f, Color.WHITE, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(ExtraSettingsUi.dp(activity, 16));
            badge.setPadding(ExtraSettingsUi.dp(activity, 4), 0, ExtraSettingsUi.dp(activity, 4), 0);
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ExtraSettingsUi.dp(activity, 16),
                Gravity.TOP | Gravity.END
            );
            bLp.topMargin = ExtraSettingsUi.dp(activity, 2);
            bLp.setMarginEnd(ExtraSettingsUi.dp(activity, 2));
            wrap.addView(badge, bLp);

            btn.setOnClickListener(v -> {
                List<SteamWorkshopLibrary.Entry> list = collectUpdatableEntries();
                if (list.isEmpty()) {
                    activity.tabletShowToast(TabletUiHelper.tr(activity, "当前没有可更新的已安装 MOD", "目前沒有可更新的已安裝 MOD", "No updatable installed mods"));
                    updateUpdateAllAffordance(0);
                    return;
                }
                enqueueAllUpdatable(activity, list);
            });

            int size = ExtraSettingsUi.dp(activity, 44);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(ExtraSettingsUi.dp(activity, 4));
            int insertAt = Math.max(0, row.getChildCount() - 1);
            row.addView(wrap, insertAt, lp);
            updateAllWrapper = wrap;
            updateAllBadge = badge;
            updateUpdateAllAffordance(collectUpdatableEntries().size());
        }

        private void updateUpdateAllAffordance(int updatable) {
            if (updateAllWrapper == null || updateAllBadge == null) {
                return;
            }
            if (updatable <= 0) {
                updateAllWrapper.setVisibility(View.GONE);
                updateAllBadge.setVisibility(View.GONE);
                return;
            }
            updateAllWrapper.setVisibility(View.VISIBLE);
            updateAllBadge.setText(updatable > 99 ? "99+" : String.valueOf(updatable));
            updateAllBadge.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_PRIMARY,
                0,
                0,
                ExtraSettingsUi.dp(activity, 999)
            ));
            updateAllBadge.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY);
            updateAllBadge.setVisibility(View.VISIBLE);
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
            TextView btn = buildPillButton(activity, label, bgColor, Color.argb(40, 143, 150, 165), textColor);
            btn.setOnClickListener(listener);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (batchActionsRow.getChildCount() > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            }
            batchActionsRow.addView(btn, lp);
        }

        private void updateFilterChips(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            filterChipsRow.removeAllViews();
            int queueCount = snap.tasks.size();
            int attentionCount = snap.attentionCount() + snap.pausedCount;
            int libCount = activity.tabletGetLibraryEntries().size();
            int updatableCount = collectUpdatableEntries().size();
            int blockedCount = WorkshopUpdateBlockStore.count(activity);

            addFilterChip(FILTER_QUEUE, TabletUiHelper.tr(activity, "下载队列 (" + queueCount + ")", "下載佇列 (" + queueCount + ")", "Queue (" + queueCount + ")"));
            addFilterChip(FILTER_ATTENTION, TabletUiHelper.tr(activity, "待处理/暂停 (" + attentionCount + ")", "待處理/暫停 (" + attentionCount + ")", "Attention (" + attentionCount + ")"));
            addFilterChip(FILTER_LIBRARY, TabletUiHelper.tr(activity, "已安装库 (" + libCount + ")", "已安裝庫 (" + libCount + ")", "Installed (" + libCount + ")"));
            addFilterChip(FILTER_UPDATABLE, TabletUiHelper.tr(activity, "可更新 (" + updatableCount + ")", "可更新 (" + updatableCount + ")", "Updatable (" + updatableCount + ")"));
            addFilterChip(FILTER_BLOCKED, TabletUiHelper.tr(activity, "已屏蔽 (" + blockedCount + ")", "已屏蔽 (" + blockedCount + ")", "Blocked (" + blockedCount + ")"));
            addFilterChip(FILTER_ALL, TabletUiHelper.tr(activity, "全部", "全部", "All"));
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
            List<SteamWorkshopLibrary.Entry> out = new ArrayList<>();
            if (!activity.libraryReady) {
                return out;
            }
            List<SteamWorkshopLibrary.Entry> entries = activity.tabletGetLibraryEntries();
            if (entries == null) {
                return out;
            }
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
            }
            return out;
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
                Color.argb(44, 255, 179, 0),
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
            if (activeFilter == FILTER_QUEUE || activeFilter == FILTER_ATTENTION || activeFilter == FILTER_ALL) {
                List<TabletWorkshopDownloadManager.TaskSnapshot> tasks = filterTasks(latestSnap.tasks, activeFilter);
                if (activeFilter == FILTER_ALL && !tasks.isEmpty()) {
                    rows.add(new RowItem(ROW_HEADER, "hdr_tasks", null, null, TabletUiHelper.tr(activity, "下载与任务队列", "下載與任務佇列", "Download Queue")));
                }
                if (tasks.isEmpty() && activeFilter != FILTER_ALL) {
                    rows.add(new RowItem(
                        ROW_EMPTY,
                        "empty_tasks",
                        null,
                        null,
                        activeFilter == FILTER_ATTENTION
                            ? TabletUiHelper.tr(activity, "没有失败、暂停或冲突待处理的任务", "沒有失敗、暫停或衝突待處理的任務", "No failed, paused, or conflicting tasks")
                            : TabletUiHelper.tr(activity, "当前下载队列为空", "目前下載佇列為空", "Download queue is empty")
                    ));
                } else {
                    for (TabletWorkshopDownloadManager.TaskSnapshot t : tasks) {
                        rows.add(new RowItem(ROW_TASK, "task:" + t.publishedFileId, t, null, ""));
                    }
                }
            }

            if (activeFilter == FILTER_LIBRARY || activeFilter == FILTER_ALL || activeFilter == FILTER_UPDATABLE || activeFilter == FILTER_BLOCKED) {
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
                        if (activeFilter == FILTER_ALL) {
                            rows.add(new RowItem(ROW_HEADER, "hdr_lib", null, null, TabletUiHelper.tr(activity, "已安装创意工坊库 (" + filtered.size() + ")", "已安裝創意工坊庫 (" + filtered.size() + ")", "Installed Library (" + filtered.size() + ")")));
                        }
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
            int strokeColor = Color.argb(45, 143, 150, 165);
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
                    bg = Color.argb(48, 255, 179, 0);
                    fg = ExtraSettingsUi.COLOR_WARNING;
                    break;
                case FAILED:
                    label = TabletUiHelper.tr(activity, "失败", "失敗", "Failed");
                    bg = Color.argb(48, 244, 67, 54);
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
            TextView btn = buildPillButton(activity, label, bg, Color.argb(35, 143, 150, 165), fg);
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
