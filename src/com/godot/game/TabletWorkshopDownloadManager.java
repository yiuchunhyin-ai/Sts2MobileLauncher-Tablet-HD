package com.godot.game;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextUtils;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Application-scoped Workshop download & import orchestrator.
 * Survives leaving SteamWorkshopActivity so downloads continue across launcher tabs.
 */
public final class TabletWorkshopDownloadManager {
    public enum TaskState {
        QUEUED,
        RESOLVING_BRANCH,
        DOWNLOADING,
        PAUSED,
        IMPORTING,
        NEEDS_CONFLICT_ACTION,
        COMPLETED,
        FAILED,
        CANCELLED;

        public boolean isRunning() {
            return this == RESOLVING_BRANCH || this == DOWNLOADING || this == IMPORTING;
        }

        public boolean isActiveInQueue() {
            return this == QUEUED || isRunning();
        }

        public boolean isAttentionRequired() {
            return this == NEEDS_CONFLICT_ACTION || this == FAILED;
        }

        public boolean isTerminal() {
            return this == COMPLETED || this == FAILED || this == CANCELLED;
        }
    }

    public static final class TaskSnapshot {
        public final String publishedFileId;
        public final String title;
        public final String author;
        public final String previewUrl;
        public final String branch;
        public final String source;
        public final boolean updateExisting;
        public final TaskState state;
        public final int percent;
        public final boolean indeterminate;
        public final long downloadedBytes;
        public final long totalBytes;
        public final long bytesPerSec;
        public final long etaSeconds;
        public final String statusMessage;
        public final String errorMessage;
        public final String importedName;
        public final String fileNotice;
        public final int queuePosition;
        public final long updatedAtMs;
        public final int conflictCount;

        TaskSnapshot(
            String publishedFileId,
            String title,
            String author,
            String previewUrl,
            String branch,
            String source,
            boolean updateExisting,
            TaskState state,
            int percent,
            boolean indeterminate,
            long downloadedBytes,
            long totalBytes,
            long bytesPerSec,
            long etaSeconds,
            String statusMessage,
            String errorMessage,
            String importedName,
            String fileNotice,
            int queuePosition,
            long updatedAtMs,
            int conflictCount
        ) {
            this.publishedFileId = publishedFileId;
            this.title = title;
            this.author = author;
            this.previewUrl = previewUrl;
            this.branch = branch;
            this.source = source;
            this.updateExisting = updateExisting;
            this.state = state;
            this.percent = percent;
            this.indeterminate = indeterminate;
            this.downloadedBytes = downloadedBytes;
            this.totalBytes = totalBytes;
            this.bytesPerSec = bytesPerSec;
            this.etaSeconds = etaSeconds;
            this.statusMessage = statusMessage;
            this.errorMessage = errorMessage;
            this.importedName = importedName;
            this.fileNotice = fileNotice;
            this.queuePosition = queuePosition;
            this.updatedAtMs = updatedAtMs;
            this.conflictCount = conflictCount;
        }
    }

    public static final class ManagerSnapshot {
        public final List<TaskSnapshot> tasks;
        public final int activeCount;
        public final int queuedCount;
        public final int pausedCount;
        public final int failedCount;
        public final int conflictCount;
        public final int completedCount;
        public final long totalBytesPerSec;
        public final int overallPercent;
        public final int maxConcurrent;
        public final boolean anyActiveWork;

        ManagerSnapshot(
            List<TaskSnapshot> tasks,
            int activeCount,
            int queuedCount,
            int pausedCount,
            int failedCount,
            int conflictCount,
            int completedCount,
            long totalBytesPerSec,
            int overallPercent,
            int maxConcurrent
        ) {
            this.tasks = tasks;
            this.activeCount = activeCount;
            this.queuedCount = queuedCount;
            this.pausedCount = pausedCount;
            this.failedCount = failedCount;
            this.conflictCount = conflictCount;
            this.completedCount = completedCount;
            this.totalBytesPerSec = totalBytesPerSec;
            this.overallPercent = overallPercent;
            this.maxConcurrent = maxConcurrent;
            this.anyActiveWork = (activeCount + queuedCount) > 0;
        }

        public int badgeCount() {
            return activeCount + queuedCount + conflictCount + failedCount;
        }

        public int attentionCount() {
            return conflictCount + failedCount;
        }
    }

    public interface DownloadObserver {
        void onDownloadSnapshotChanged(ManagerSnapshot snapshot);
        void onModImported(String publishedFileId, String importedName, String fileNotice);
        void onDownloadMessage(String message);
    }

    public static class SimpleDownloadObserver implements DownloadObserver {
        @Override public void onDownloadSnapshotChanged(ManagerSnapshot snapshot) {}
        @Override public void onModImported(String publishedFileId, String importedName, String fileNotice) {}
        @Override public void onDownloadMessage(String message) {}
    }

    private static final class TaskRecord {
        final String publishedFileId;
        SteamWorkshopCatalog.Item item;
        String author;
        SteamWorkshopDownloader.BranchOption selectedOption;
        boolean updateExisting;
        TaskState state = TaskState.QUEUED;
        int percent;
        boolean indeterminate = true;
        long downloadedBytes;
        long totalBytes;
        long bytesPerSec;
        long etaSeconds = -1L;
        long lastSampleAtMs;
        long lastSampleBytes;
        String statusMessage = "";
        String errorMessage = "";
        String importedName = "";
        String fileNotice = "";
        long createdAtMs;
        long updatedAtMs;
        long generation;
        SteamWorkshopDownloader.CancellationToken cancellationToken;
        SteamWorkshopDownloader.Result downloadResult;
        ExtraSettingsRepository.PreparedModImport preparedImport;
        List<ExtraSettingsRepository.ModImportConflict> pendingConflicts;
        SteamWorkshopLibrary.Scope targetScope;
        PendingPrompt pendingPrompt;

        TaskRecord(SteamWorkshopCatalog.Item item, String author, SteamWorkshopDownloader.BranchOption option, boolean updateExisting) {
            this.publishedFileId = item.getPublishedFileId();
            this.item = item;
            this.author = author != null ? author : "";
            this.selectedOption = option;
            this.updateExisting = updateExisting;
            this.createdAtMs = System.currentTimeMillis();
            this.updatedAtMs = this.createdAtMs;
        }
    }

    public static final String SOURCE_SUPPLY_STATION = "spire_supply_station";
    public static final int DEFAULT_MAX_CONCURRENT = 3;
    public static final int MIN_CONCURRENT = 1;
    public static final int MAX_CONCURRENT = 5;

    private static final String PREFS_NAME = "tablet_workshop_download_state";
    private static final String KEY_MAX_CONCURRENT = "max_concurrent";
    private static final String KEY_PERSISTED_TASKS = "persisted_tasks_v1";
    private static final long PROGRESS_THROTTLE_MS = 220L;
    private static final long SPEED_SAMPLE_INTERVAL_MS = 450L;

    private static volatile TabletWorkshopDownloadManager instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private final List<TaskRecord> orderedTasks = new ArrayList<>();
    private final Map<String, TaskRecord> tasksById = new HashMap<>();
    private final CopyOnWriteArrayList<DownloadObserver> observers = new CopyOnWriteArrayList<>();

    private final ExecutorService downloadExecutor = Executors.newCachedThreadPool(runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-ws-bg-dl");
        return t;
    });
    private final ExecutorService preflightExecutor = Executors.newFixedThreadPool(2, runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-ws-preflight");
        return t;
    });
    private final ExecutorService importExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-ws-bg-import");
        return t;
    });

    private int maxConcurrent = DEFAULT_MAX_CONCURRENT;
    private volatile boolean gameForeground = false;
    private final Set<String> autoPausedForGameIds = new java.util.HashSet<>();
    private int activeDownloadWorkers = 0;
    private boolean notifyScheduled = false;
    private long lastNotifyAtMs = 0L;
    private WeakReference<Activity> foregroundActivityRef;
    private WeakReference<android.app.Dialog> activePromptDialogRef;
    private WeakReference<Activity> activePromptHostRef;
    private boolean deferringActivePrompt = false;
    private boolean lifecycleRegistered = false;
    private final Runnable throttledNotifyRunnable = new Runnable() {
        @Override
        public void run() {
            ManagerSnapshot snap;
            synchronized (lock) {
                notifyScheduled = false;
                snap = buildSnapshotLocked();
                lastNotifyAtMs = System.currentTimeMillis();
            }
            dispatchSnapshot(snap);
        }
    };

    private TabletWorkshopDownloadManager(Context context) {
        this.appContext = context.getApplicationContext();
        SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int savedConcurrent = prefs.getInt(KEY_MAX_CONCURRENT, DEFAULT_MAX_CONCURRENT);
        this.maxConcurrent = clampConcurrent(savedConcurrent);
        restorePersistedTasks();
        registerGlobalActivityCallbacks();
    }

    private void registerGlobalActivityCallbacks() {
        if (lifecycleRegistered || !(appContext instanceof Application)) {
            return;
        }
        lifecycleRegistered = true;
        ((Application) appContext).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityStarted(Activity activity) {}

            @Override
            public void onActivityResumed(Activity activity) {
                noteResumedActivity(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                WeakReference<Activity> ref = foregroundActivityRef;
                if (ref != null && ref.get() == activity) {
                    foregroundActivityRef = null;
                }
                WeakReference<Activity> hostRef = activePromptHostRef;
                WeakReference<android.app.Dialog> dlgRef = activePromptDialogRef;
                if (hostRef != null && hostRef.get() == activity && dlgRef != null) {
                    android.app.Dialog dlg = dlgRef.get();
                    if (dlg != null && dlg.isShowing()) {
                        deferringActivePrompt = true;
                        try {
                            dlg.dismiss();
                        } catch (Exception ignored) {
                            deferringActivePrompt = false;
                        }
                    }
                }
            }

            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }

    public void setActivePromptDialog(Activity host, android.app.Dialog dialog) {
        this.activePromptHostRef = host != null ? new WeakReference<>(host) : null;
        this.activePromptDialogRef = dialog != null ? new WeakReference<>(dialog) : null;
        this.deferringActivePrompt = false;
    }

    public boolean consumePromptDeferFlag() {
        boolean v = deferringActivePrompt;
        deferringActivePrompt = false;
        activePromptHostRef = null;
        activePromptDialogRef = null;
        return v;
    }

    public void noteResumedActivity(Activity activity) {
        if (!isUsableHostActivity(activity)) {
            return;
        }
        foregroundActivityRef = new WeakReference<>(activity);
        mainHandler.post(this::tryPresentPendingPromptOnForeground);
    }

    public Activity getUsableForegroundActivity() {
        WeakReference<Activity> ref = foregroundActivityRef;
        Activity act = ref != null ? ref.get() : null;
        return isUsableHostActivity(act) ? act : null;
    }

    private static boolean isUsableHostActivity(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        String cls = activity.getClass().getSimpleName();
        return !"Sts2CrashActivity".equals(cls)
            && !"DefaultErrorActivity".equals(cls)
            && !"DebugAutomationActivity".equals(cls)
            && !"ProcessPhoenix".equals(cls)
            && !"MTDataFilesWakeUpActivity".equals(cls);
    }

    public static final class PendingPrompt {
        public final boolean isPrereq;
        public final boolean isSupplyFallback;
        public final SteamWorkshopCatalog.Item item;
        public final List<SteamWorkshopCatalog.RequiredItem> missing;
        public final SteamWorkshopDownloader.BranchOption baseOption;
        public final boolean needAskBranch;
        public final List<SteamWorkshopDownloader.BranchOption> branchOptions;
        public final boolean updateExisting;
        public final String failureDetail;
        public boolean showing;

        PendingPrompt(
            boolean isPrereq,
            SteamWorkshopCatalog.Item item,
            List<SteamWorkshopCatalog.RequiredItem> missing,
            SteamWorkshopDownloader.BranchOption baseOption,
            boolean needAskBranch,
            List<SteamWorkshopDownloader.BranchOption> branchOptions,
            boolean updateExisting
        ) {
            this(isPrereq, false, item, missing, baseOption, needAskBranch, branchOptions, updateExisting, "");
        }

        PendingPrompt(
            boolean isPrereq,
            boolean isSupplyFallback,
            SteamWorkshopCatalog.Item item,
            List<SteamWorkshopCatalog.RequiredItem> missing,
            SteamWorkshopDownloader.BranchOption baseOption,
            boolean needAskBranch,
            List<SteamWorkshopDownloader.BranchOption> branchOptions,
            boolean updateExisting,
            String failureDetail
        ) {
            this.isPrereq = isPrereq;
            this.isSupplyFallback = isSupplyFallback;
            this.item = item;
            this.missing = missing;
            this.baseOption = baseOption;
            this.needAskBranch = needAskBranch;
            this.branchOptions = branchOptions;
            this.updateExisting = updateExisting;
            this.failureDetail = failureDetail != null ? failureDetail : "";
        }
    }

    public static TabletWorkshopDownloadManager getInstance(Context context) {
        if (instance == null) {
            synchronized (TabletWorkshopDownloadManager.class) {
                if (instance == null) {
                    instance = new TabletWorkshopDownloadManager(context);
                }
            }
        }
        return instance;
    }

    public void addObserver(DownloadObserver observer) {
        if (observer == null) {
            return;
        }
        observers.addIfAbsent(observer);
        observer.onDownloadSnapshotChanged(getSnapshot());
    }

    public void removeObserver(DownloadObserver observer) {
        if (observer != null) {
            observers.remove(observer);
        }
    }

    public int getMaxConcurrent() {
        synchronized (lock) {
            return maxConcurrent;
        }
    }

    public void setMaxConcurrent(int value) {
        int clamped = clampConcurrent(value);
        ManagerSnapshot snap;
        synchronized (lock) {
            if (maxConcurrent == clamped) {
                return;
            }
            maxConcurrent = clamped;
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_MAX_CONCURRENT, clamped)
                .apply();
            pumpQueueLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
    }

    public ManagerSnapshot getSnapshot() {
        synchronized (lock) {
            return buildSnapshotLocked();
        }
    }

    public TaskSnapshot getTaskSnapshot(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return null;
        }
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return null;
            }
            return toSnapshotLocked(rec, 0);
        }
    }

    public interface PreflightUiHandler {
        boolean showMissingPrerequisites(
            SteamWorkshopCatalog.Item item,
            List<SteamWorkshopCatalog.RequiredItem> missing,
            SteamWorkshopDownloader.BranchOption baseOption,
            boolean needAskBranch
        );

        boolean showChooseBranch(
            SteamWorkshopCatalog.Item item,
            List<SteamWorkshopDownloader.BranchOption> options,
            boolean updateExisting
        );
    }

    public boolean isItemBusy(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return false;
        }
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            return rec != null && rec.state.isActiveInQueue();
        }
    }

    public void enqueueResolved(
        SteamWorkshopCatalog.Item item,
        SteamWorkshopDownloader.BranchOption option,
        boolean updateExisting
    ) {
        if (item == null || TextUtils.isEmpty(item.getPublishedFileId())) {
            return;
        }
        SteamWorkshopDownloader.BranchOption effectiveOption = option != null
            ? option
            : buildDefaultBranchOption(resolveFallbackBranch());
        boolean enqueued = false;
        ManagerSnapshot snap;
        synchronized (lock) {
            enqueued = enqueueLocked(item, item.getAuthorName(), effectiveOption, updateExisting);
            if (enqueued) {
                persistTasksLocked();
                pumpQueueLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        if (enqueued) {
            ensureServiceRunningIfNeeded(snap);
            emitMessage(TabletUiHelper.tr(
                appContext,
                "已加入下载队列：" + safeTitle(item.getTitle(), item.getPublishedFileId()),
                "已加入下載佇列：" + safeTitle(item.getTitle(), item.getPublishedFileId()),
                "Queued download: " + safeTitle(item.getTitle(), item.getPublishedFileId())
            ));
        }
    }

    /**
     * Immediately registers the task in the global manager queue on the calling thread (0ms UI sync),
     * then performs prerequisite checks / branch discovery on a background preflight worker so
     * leaving SteamWorkshopActivity never drops or delays the task.
     */
    public void enqueueInteractive(
        final SteamWorkshopCatalog.Item item,
        final SteamWorkshopDownloader.BranchOption initialOption,
        final boolean updateExisting,
        final boolean checkPrerequisites,
        final boolean needAskBranch,
        final PreflightUiHandler uiHandler
    ) {
        if (item == null || TextUtils.isEmpty(item.getPublishedFileId())) {
            return;
        }
        final SteamWorkshopDownloader.BranchOption baseOption = initialOption != null
            ? initialOption
            : buildDefaultBranchOption(resolveFallbackBranch());
        final String id = item.getPublishedFileId();
        final TaskRecord rec;
        final long gen;
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord existing = tasksById.get(id);
            if (existing != null && (existing.state.isActiveInQueue() || existing.state == TaskState.NEEDS_CONFLICT_ACTION)) {
                return;
            }
            if (!enqueueLocked(item, item.getAuthorName(), baseOption, updateExisting)) {
                return;
            }
            rec = tasksById.get(id);
            gen = ++rec.generation;
            if (checkPrerequisites || needAskBranch) {
                rec.state = TaskState.RESOLVING_BRANCH;
                rec.percent = 0;
                rec.indeterminate = true;
                rec.statusMessage = checkPrerequisites
                    ? TabletUiHelper.tr(appContext, "正在检查前置依赖...", "正在檢查前置相依...", "Checking prerequisites...")
                    : TabletUiHelper.tr(appContext, "正在获取可用分支...", "正在取得可用分支...", "Resolving branches...");
                rec.updatedAtMs = System.currentTimeMillis();
                persistTasksLocked();
            } else {
                persistTasksLocked();
                pumpQueueLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
        emitMessage(TabletUiHelper.tr(
            appContext,
            "已加入下载队列：" + safeTitle(item.getTitle(), id),
            "已加入下載佇列：" + safeTitle(item.getTitle(), id),
            "Queued download: " + safeTitle(item.getTitle(), id)
        ));

        if (!checkPrerequisites && !needAskBranch) {
            return;
        }

        preflightExecutor.execute(() -> runPreflight(rec, gen, baseOption, checkPrerequisites, needAskBranch, uiHandler));
    }

    private void runPreflight(
        final TaskRecord rec,
        final long gen,
        final SteamWorkshopDownloader.BranchOption baseOption,
        final boolean checkPrerequisites,
        final boolean needAskBranch,
        final PreflightUiHandler uiHandler
    ) {
        try {
            if (isGenerationStale(rec, gen)) {
                return;
            }
            SteamWorkshopCatalog.Item currentItem = rec.item;
            if (checkPrerequisites) {
                SteamWorkshopCatalog catalog = new SteamWorkshopCatalog(appContext);
                SteamWorkshopCatalog.Detail detail = catalog.loadDetail(currentItem);
                if (isGenerationStale(rec, gen)) {
                    return;
                }
                if (detail != null) {
                    if (detail.getItem() != null) {
                        currentItem = detail.getItem();
                        synchronized (lock) {
                            if (rec.generation != gen) {
                                return;
                            }
                            rec.item = currentItem;
                        }
                    }
                    final List<SteamWorkshopCatalog.RequiredItem> missing = findMissingRequiredItems(detail.getRequiredItems());
                    if (!missing.isEmpty()) {
                        final SteamWorkshopCatalog.Item itemSnapshot = currentItem;
                        ManagerSnapshot snap;
                        synchronized (lock) {
                            if (rec.generation != gen) {
                                return;
                            }
                            rec.pendingPrompt = new PendingPrompt(
                                true,
                                itemSnapshot,
                                new ArrayList<>(missing),
                                baseOption,
                                needAskBranch,
                                null,
                                rec.updateExisting
                            );
                            rec.state = TaskState.PAUSED;
                            rec.indeterminate = false;
                            rec.statusMessage = TabletUiHelper.tr(
                                appContext,
                                "等待确认前置 Mod...",
                                "等待確認前置 Mod...",
                                "Waiting for prerequisite confirmation..."
                            );
                            rec.updatedAtMs = System.currentTimeMillis();
                            persistTasksLocked();
                            snap = buildSnapshotLocked();
                        }
                        dispatchSnapshotNow(snap);
                        ensureServiceRunningIfNeeded(snap);
                        mainHandler.post(this::tryPresentPendingPromptOnForeground);
                        return;
                    }
                }
            }
            proceedToBranchOrQueue(rec, gen, baseOption, needAskBranch, uiHandler);
        } catch (final Exception ex) {
            ManagerSnapshot snap;
            synchronized (lock) {
                if (rec.generation != gen) {
                    return;
                }
                rec.state = TaskState.FAILED;
                rec.indeterminate = false;
                rec.errorMessage = extractReadableError(ex);
                rec.statusMessage = TabletUiHelper.tr(appContext, "下载准备失败", "下載準備失敗", "Preparation failed");
                rec.updatedAtMs = System.currentTimeMillis();
                persistTasksLocked();
                snap = buildSnapshotLocked();
            }
            dispatchSnapshotNow(snap);
            ensureServiceRunningIfNeeded(snap);
            emitMessage(safeTitle(rec.item != null ? rec.item.getTitle() : "", rec.publishedFileId) + ": " + rec.errorMessage);
        }
    }

    public void continueAfterPrereqConfirmed(
        final String publishedFileId,
        final SteamWorkshopDownloader.BranchOption baseOption,
        final boolean needAskBranch,
        final PreflightUiHandler uiHandler
    ) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        final TaskRecord rec;
        final long gen;
        ManagerSnapshot snap;
        synchronized (lock) {
            rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            rec.pendingPrompt = null;
            gen = ++rec.generation;
            if (needAskBranch) {
                rec.state = TaskState.RESOLVING_BRANCH;
                rec.indeterminate = true;
                rec.statusMessage = TabletUiHelper.tr(appContext, "正在获取可用分支...", "正在取得可用分支...", "Resolving branches...");
            } else {
                rec.state = TaskState.QUEUED;
                rec.indeterminate = true;
                rec.statusMessage = TabletUiHelper.tr(appContext, "排队等待中", "排隊等待中", "Queued");
                pumpQueueLocked();
            }
            rec.updatedAtMs = System.currentTimeMillis();
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
        if (needAskBranch) {
            preflightExecutor.execute(() -> {
                try {
                    proceedToBranchOrQueue(rec, gen, baseOption, true, uiHandler);
                } catch (Exception ex) {
                    ManagerSnapshot errSnap;
                    synchronized (lock) {
                        if (rec.generation != gen) return;
                        rec.state = TaskState.FAILED;
                        rec.indeterminate = false;
                        rec.errorMessage = extractReadableError(ex);
                        rec.statusMessage = TabletUiHelper.tr(appContext, "解析分支失败", "解析分支失敗", "Branch resolution failed");
                        rec.updatedAtMs = System.currentTimeMillis();
                        persistTasksLocked();
                        errSnap = buildSnapshotLocked();
                    }
                    dispatchSnapshotNow(errSnap);
                }
            });
        }
    }

    public void enqueuePrerequisitesAndContinue(
        final List<SteamWorkshopCatalog.RequiredItem> missing,
        final SteamWorkshopCatalog.Item mainItem,
        final SteamWorkshopDownloader.BranchOption baseOption,
        final boolean needAskBranch,
        final PreflightUiHandler uiHandler
    ) {
        if (mainItem == null || TextUtils.isEmpty(mainItem.getPublishedFileId())) {
            return;
        }
        final SteamWorkshopDownloader.BranchOption effectiveOpt = baseOption != null
            ? baseOption
            : buildDefaultBranchOption(resolveFallbackBranch());
        final String mainId = mainItem.getPublishedFileId();
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord mainRec = tasksById.get(mainId);
            if (mainRec == null) {
                enqueueLocked(mainItem, mainItem.getAuthorName(), effectiveOpt, false);
                mainRec = tasksById.get(mainId);
            } else {
                mainRec.pendingPrompt = null;
            }
            int insertIdx = orderedTasks.indexOf(mainRec);
            if (insertIdx < 0) {
                insertIdx = orderedTasks.size();
            }
            if (missing != null) {
                for (SteamWorkshopCatalog.RequiredItem req : missing) {
                    if (req == null || TextUtils.isEmpty(req.getPublishedFileId())) {
                        continue;
                    }
                    String reqId = req.getPublishedFileId();
                    if (reqId.equals(mainId) || tasksById.containsKey(reqId)) {
                        TaskRecord existingReq = tasksById.get(reqId);
                        if (existingReq != null && existingReq.state != TaskState.PAUSED && existingReq.state != TaskState.FAILED && existingReq.state != TaskState.CANCELLED) {
                            continue;
                        }
                    }
                    SteamWorkshopCatalog.Item reqItem = req.toItem();
                    if (reqItem == null) {
                        reqItem = new SteamWorkshopCatalog.Item(
                            req.getAppId() > 0 ? req.getAppId() : 2868840,
                            reqId,
                            safeTitle(req.getTitle(), reqId),
                            "",
                            "",
                            req.getPreviewUrl() != null ? req.getPreviewUrl() : "",
                            0L, 0L, 0, 0, 0L
                        );
                    }
                    if (!tasksById.containsKey(reqId)) {
                        TaskRecord reqRec = new TaskRecord(reqItem, reqItem.getAuthorName(), effectiveOpt, false);
                        reqRec.statusMessage = TabletUiHelper.tr(appContext, "排队等待中", "排隊等待中", "Queued");
                        orderedTasks.add(insertIdx++, reqRec);
                        tasksById.put(reqId, reqRec);
                    } else {
                        enqueueLocked(reqItem, reqItem.getAuthorName(), effectiveOpt, false);
                    }
                }
            }
            persistTasksLocked();
            pumpQueueLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
        continueAfterPrereqConfirmed(mainId, effectiveOpt, needAskBranch, uiHandler);
    }

    public void confirmBranchOption(
        final String publishedFileId,
        final SteamWorkshopDownloader.BranchOption chosenOption
    ) {
        if (TextUtils.isEmpty(publishedFileId) || chosenOption == null) {
            return;
        }
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            rec.selectedOption = chosenOption;
            resetForRequeueLocked(rec);
            persistTasksLocked();
            pumpQueueLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    private void proceedToBranchOrQueue(
        final TaskRecord rec,
        final long gen,
        final SteamWorkshopDownloader.BranchOption baseOption,
        final boolean needAskBranch,
        final PreflightUiHandler uiHandler
    ) throws Exception {
        if (isGenerationStale(rec, gen)) {
            return;
        }
        if (!needAskBranch) {
            ManagerSnapshot snap;
            synchronized (lock) {
                if (rec.generation != gen) {
                    return;
                }
                rec.state = TaskState.QUEUED;
                rec.indeterminate = true;
                rec.statusMessage = TabletUiHelper.tr(appContext, "排队等待中", "排隊等待中", "Queued");
                rec.updatedAtMs = System.currentTimeMillis();
                persistTasksLocked();
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            }
            dispatchSnapshotNow(snap);
            ensureServiceRunningIfNeeded(snap);
            return;
        }

        boolean useSupply = SOURCE_SUPPLY_STATION.equals(baseOption.getSource());
        SteamWorkshopDownloader downloader = new SteamWorkshopDownloader(appContext);
        updateTaskStatus(
            rec,
            gen,
            TaskState.RESOLVING_BRANCH,
            0,
            true,
            useSupply
                ? TabletUiHelper.tr(appContext, "正在通过补给站获取分支...", "正在透過補給站取得分支...", "Loading branches (Supply)...")
                : TabletUiHelper.tr(appContext, "正在获取可用分支...", "正在取得可用分支...", "Loading branch options...")
        );
        List<SteamWorkshopDownloader.BranchOption> options = null;
        Exception primaryError = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                options = downloader.loadBranchOptions(rec.item, useSupply);
                if (options != null && !options.isEmpty()) {
                    break;
                }
            } catch (Exception ex) {
                primaryError = ex;
                if (attempt == 0 && isTransientNetworkError(ex) && !isGenerationStale(rec, gen)) {
                    sleepQuietly(800L);
                    continue;
                }
                break;
            }
        }
        if (isGenerationStale(rec, gen)) {
            return;
        }
        // v1.5.4: 补给站未收录/失败 → 自动切换 Steam 通道兜底；手动关补给站且未登录 → 弹窗询问是否临时使用补给站
        if ((options == null || options.isEmpty()) && useSupply) {
            updateTaskStatus(
                rec,
                gen,
                TaskState.RESOLVING_BRANCH,
                0,
                true,
                TabletUiHelper.tr(appContext, "补给站暂不可用，正在切换 Steam 通道…", "補給站暫不可用，正在切換 Steam 通道…", "Mirror unavailable, switching to Steam…")
            );
            try {
                options = downloader.loadBranchOptions(rec.item, false);
            } catch (Exception fallbackEx) {
                primaryError = fallbackEx;
            }
        } else if ((options == null || options.isEmpty()) && !useSupply && !isSteamLoggedIn(appContext)) {
            queueSupplyFallbackPrompt(rec, gen, baseOption, true, primaryError);
            return;
        }
        if (isGenerationStale(rec, gen)) {
            return;
        }
        if (options == null || options.isEmpty()) {
            throw new IOException(toFriendlyError(appContext, primaryError, useSupply));
        }
        if (options.size() == 1) {
            confirmBranchOption(rec.publishedFileId, options.get(0));
            return;
        }
        final SteamWorkshopCatalog.Item itemSnapshot = rec.item;
        final boolean updateExisting = rec.updateExisting;
        ManagerSnapshot snap;
        synchronized (lock) {
            if (rec.generation != gen) {
                return;
            }
            rec.pendingPrompt = new PendingPrompt(
                false,
                itemSnapshot,
                null,
                baseOption,
                false,
                new ArrayList<>(options),
                updateExisting
            );
            rec.state = TaskState.PAUSED;
            rec.indeterminate = false;
            rec.statusMessage = TabletUiHelper.tr(appContext, "等待选择分支...", "等待選擇分支...", "Waiting for branch choice...");
            rec.updatedAtMs = System.currentTimeMillis();
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        mainHandler.post(this::tryPresentPendingPromptOnForeground);
    }

    public void tryPresentPendingPromptOnForeground() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(this::tryPresentPendingPromptOnForeground);
            return;
        }
        Activity host = getUsableForegroundActivity();
        if (host == null) {
            return;
        }
        PendingPrompt toShow = null;
        synchronized (lock) {
            for (TaskRecord rec : orderedTasks) {
                if (rec.pendingPrompt != null && rec.pendingPrompt.showing) {
                    return; // Wait until active prompt is resolved/dismissed
                }
            }
            for (TaskRecord rec : orderedTasks) {
                if (rec.pendingPrompt != null && rec.state == TaskState.PAUSED) {
                    toShow = rec.pendingPrompt;
                    toShow.showing = true;
                    break;
                }
            }
        }
        if (toShow == null) {
            return;
        }
        boolean launched = TabletWorkshopDownloadsPage.showGlobalPromptOnActivity(host, this, toShow);
        if (!launched) {
            toShow.showing = false;
        }
    }

    private List<SteamWorkshopCatalog.RequiredItem> findMissingRequiredItems(List<SteamWorkshopCatalog.RequiredItem> requiredItems) {
        List<SteamWorkshopCatalog.RequiredItem> missing = new ArrayList<>();
        if (requiredItems == null || requiredItems.isEmpty()) {
            return missing;
        }
        SteamWorkshopLibrary library = new SteamWorkshopLibrary(appContext);
        List<SteamWorkshopLibrary.Entry> libraryEntries = library.listEntries();
        SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
        ExtraSettingsRepository repository = new ExtraSettingsRepository(appContext);
        for (SteamWorkshopCatalog.RequiredItem req : requiredItems) {
            if (req == null || TextUtils.isEmpty(req.getPublishedFileId())) {
                continue;
            }
            String reqId = req.getPublishedFileId();
            boolean queuedOrDoneInManager;
            synchronized (lock) {
                TaskRecord existing = tasksById.get(reqId);
                queuedOrDoneInManager = existing != null && existing.state != TaskState.FAILED && existing.state != TaskState.CANCELLED;
            }
            if (queuedOrDoneInManager) {
                continue;
            }
            boolean installed = false;
            if (libraryEntries != null) {
                for (SteamWorkshopLibrary.Entry entry : libraryEntries) {
                    if (entry != null
                        && reqId.equals(entry.publishedFileId)
                        && !findInstalledModsForWorkshop(repository, entry, scope).isEmpty()) {
                        installed = true;
                        break;
                    }
                }
            }
            if (!installed) {
                missing.add(req);
            }
        }
        return missing;
    }

    public int enqueueCollectionBatch(List<TabletWorkshopCollectionHelper.CollectionItem> items, String preferredBranch) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        String branch = sanitizeBranch(preferredBranch);
        if (branch.isEmpty()) {
            branch = resolveFallbackBranch();
        }
        SteamWorkshopDownloader.BranchOption defaultOption = buildDefaultBranchOption(branch);
        int added = 0;
        ManagerSnapshot snap;
        synchronized (lock) {
            for (TabletWorkshopCollectionHelper.CollectionItem ci : items) {
                if (ci == null || TextUtils.isEmpty(ci.publishedFileId)) {
                    continue;
                }
                SteamWorkshopCatalog.Item item = new SteamWorkshopCatalog.Item(
                    2868840,
                    ci.publishedFileId,
                    safeTitle(ci.title, ci.publishedFileId),
                    ci.author != null ? ci.author : "",
                    "",
                    ci.previewUrl != null ? ci.previewUrl : "",
                    0L,
                    0L,
                    0,
                    0,
                    0L
                );
                if (enqueueLocked(item, ci.author, defaultOption, false)) {
                    added++;
                }
            }
            if (added > 0) {
                persistTasksLocked();
                pumpQueueLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        if (added > 0) {
            ensureServiceRunningIfNeeded(snap);
        }
        return added;
    }

    public int enqueueBatchItems(List<SteamWorkshopCatalog.Item> items, List<SteamWorkshopDownloader.BranchOption> options, boolean updateExisting) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        int added = 0;
        ManagerSnapshot snap;
        synchronized (lock) {
            for (int i = 0; i < items.size(); i++) {
                SteamWorkshopCatalog.Item item = items.get(i);
                if (item == null || TextUtils.isEmpty(item.getPublishedFileId())) {
                    continue;
                }
                SteamWorkshopDownloader.BranchOption opt = (options != null && i < options.size() && options.get(i) != null)
                    ? options.get(i)
                    : buildDefaultBranchOption(resolveFallbackBranch());
                if (enqueueLocked(item, item.getAuthorName(), opt, updateExisting)) {
                    added++;
                }
            }
            if (added > 0) {
                persistTasksLocked();
                pumpQueueLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        if (added > 0) {
            ensureServiceRunningIfNeeded(snap);
        }
        return added;
    }

    public void pauseTask(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        boolean blockedImporting = false;
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            if (rec.state == TaskState.IMPORTING) {
                blockedImporting = true;
                snap = buildSnapshotLocked();
            } else if (rec.state == TaskState.QUEUED || rec.state == TaskState.RESOLVING_BRANCH || rec.state == TaskState.DOWNLOADING) {
                rec.generation++;
                rec.state = TaskState.PAUSED;
                rec.bytesPerSec = 0L;
                rec.etaSeconds = -1L;
                rec.indeterminate = false;
                rec.statusMessage = TabletUiHelper.tr(appContext, "已暂停", "已暫停", "Paused");
                rec.updatedAtMs = System.currentTimeMillis();
                if (rec.cancellationToken != null) {
                    rec.cancellationToken.cancel();
                }
                persistTasksLocked();
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            } else {
                snap = buildSnapshotLocked();
            }
        }
        if (blockedImporting) {
            emitMessage(TabletUiHelper.tr(appContext, "正在写入本地文件，请稍候完成", "正在寫入本機檔案，請稍候完成", "Importing local files, please wait"));
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    public void resumeTask(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        boolean presentPrompt = false;
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            if (rec.state == TaskState.PAUSED && rec.pendingPrompt != null) {
                rec.pendingPrompt.showing = false;
                presentPrompt = true;
                snap = null;
            } else if (rec.state == TaskState.PAUSED || rec.state == TaskState.FAILED || rec.state == TaskState.CANCELLED) {
                resetForRequeueLocked(rec);
                persistTasksLocked();
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            } else {
                snap = buildSnapshotLocked();
            }
        }
        if (presentPrompt) {
            tryPresentPendingPromptOnForeground();
            return;
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    public void retryTask(String publishedFileId) {
        resumeTask(publishedFileId);
    }

    public void prioritizeTask(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null || rec.state != TaskState.QUEUED) {
                return;
            }
            orderedTasks.remove(rec);
            orderedTasks.add(0, rec);
            rec.updatedAtMs = System.currentTimeMillis();
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        emitMessage(TabletUiHelper.tr(appContext, "已置顶优先下载", "已置頂優先下載", "Moved to front of queue"));
    }

    /** 供 GodotApp 在 onResume/onPause/onDestroy 调用：进入游戏自动暂停工坊下载避免抢 CPU/UFS，退出游戏后自动恢复。 */
    public static void notifyGameForeground(Context context, boolean active) {
        if (context == null) {
            return;
        }
        try {
            TabletWorkshopDownloadManager mgr = getInstance(context);
            if (mgr != null) {
                mgr.setGameForeground(active);
            }
        } catch (Throwable ignored) {
        }
    }

    public void setGameForeground(boolean active) {
        if (active) {
            if (!TabletPerformanceConfig.isAutoPauseDownloadsEnabled(appContext)) {
                return;
            }
            if (gameForeground) {
                return;
            }
            gameForeground = true;
            ManagerSnapshot snap = null;
            int pausedCount = 0;
            synchronized (lock) {
                for (TaskRecord rec : orderedTasks) {
                    if (rec.state == TaskState.QUEUED || rec.state == TaskState.RESOLVING_BRANCH || rec.state == TaskState.DOWNLOADING) {
                        rec.generation++;
                        rec.state = TaskState.PAUSED;
                        rec.bytesPerSec = 0L;
                        rec.etaSeconds = -1L;
                        rec.statusMessage = TabletUiHelper.tr(appContext, "游戏运行中已自动暂停（退出后恢复）", "遊戲執行中已自動暫停（退出後恢復）", "Auto-paused while playing");
                        rec.updatedAtMs = System.currentTimeMillis();
                        if (rec.cancellationToken != null) {
                            rec.cancellationToken.cancel();
                        }
                        if (!TextUtils.isEmpty(rec.publishedFileId)) {
                            autoPausedForGameIds.add(rec.publishedFileId);
                        }
                        pausedCount++;
                    }
                }
                if (pausedCount > 0) {
                    persistTasksLocked();
                    snap = buildSnapshotLocked();
                }
            }
            if (snap != null) {
                dispatchSnapshotNow(snap);
                ensureServiceRunningIfNeeded(snap);
                android.util.Log.i("Sts2WsDl", "Auto-paused " + pausedCount + " workshop download(s) for game foreground.");
            }
        } else {
            if (!gameForeground) {
                return;
            }
            gameForeground = false;
            ManagerSnapshot snap = null;
            int resumedCount = 0;
            synchronized (lock) {
                if (!autoPausedForGameIds.isEmpty()) {
                    for (TaskRecord rec : orderedTasks) {
                        if (rec.state == TaskState.PAUSED && autoPausedForGameIds.contains(rec.publishedFileId)) {
                            if (rec.pendingPrompt == null) {
                                resetForRequeueLocked(rec);
                                resumedCount++;
                            }
                        }
                    }
                    autoPausedForGameIds.clear();
                    if (resumedCount > 0) {
                        persistTasksLocked();
                        pumpQueueLocked();
                        snap = buildSnapshotLocked();
                    }
                }
            }
            if (snap != null) {
                dispatchSnapshotNow(snap);
                ensureServiceRunningIfNeeded(snap);
                android.util.Log.i("Sts2WsDl", "Auto-resumed " + resumedCount + " workshop download(s) after game exit.");
            }
        }
    }

    public void pauseAll() {
        ManagerSnapshot snap;
        synchronized (lock) {
            for (TaskRecord rec : orderedTasks) {
                if (rec.state == TaskState.QUEUED || rec.state == TaskState.RESOLVING_BRANCH || rec.state == TaskState.DOWNLOADING) {
                    rec.generation++;
                    rec.state = TaskState.PAUSED;
                    rec.bytesPerSec = 0L;
                    rec.etaSeconds = -1L;
                    rec.statusMessage = TabletUiHelper.tr(appContext, "已暂停", "已暫停", "Paused");
                    rec.updatedAtMs = System.currentTimeMillis();
                    if (rec.cancellationToken != null) {
                        rec.cancellationToken.cancel();
                    }
                }
            }
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    public void resumeAllPaused() {
        boolean hasPrompt = false;
        ManagerSnapshot snap;
        synchronized (lock) {
            for (TaskRecord rec : orderedTasks) {
                if (rec.state == TaskState.PAUSED) {
                    if (rec.pendingPrompt != null) {
                        rec.pendingPrompt.showing = false;
                        hasPrompt = true;
                    } else {
                        resetForRequeueLocked(rec);
                    }
                }
            }
            persistTasksLocked();
            pumpQueueLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
        if (hasPrompt) {
            tryPresentPendingPromptOnForeground();
        }
    }

    public int retryAllFailed() {
        int count = 0;
        ManagerSnapshot snap;
        synchronized (lock) {
            for (TaskRecord rec : orderedTasks) {
                if (rec.state == TaskState.FAILED || rec.state == TaskState.CANCELLED) {
                    resetForRequeueLocked(rec);
                    count++;
                }
            }
            if (count > 0) {
                persistTasksLocked();
                pumpQueueLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        if (count > 0) {
            ensureServiceRunningIfNeeded(snap);
        }
        return count;
    }

    public void cancelTask(String publishedFileId) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        boolean blockedImporting = false;
        ExtraSettingsRepository.PreparedModImport toDiscard = null;
        File dirToClean = null;
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            if (rec.state == TaskState.IMPORTING) {
                blockedImporting = true;
                snap = buildSnapshotLocked();
            } else {
                rec.generation++;
                if (rec.cancellationToken != null) {
                    rec.cancellationToken.cancel();
                }
                toDiscard = rec.preparedImport;
                rec.preparedImport = null;
                if (rec.downloadResult != null) {
                    dirToClean = rec.downloadResult.getOutputDir();
                    rec.downloadResult = null;
                }
                rec.pendingConflicts = null;
                rec.pendingPrompt = null;
                orderedTasks.remove(rec);
                tasksById.remove(publishedFileId);
                persistTasksLocked();
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            }
        }
        cleanupImportArtifactsAsync(toDiscard, dirToClean);
        if (blockedImporting) {
            emitMessage(TabletUiHelper.tr(appContext, "正在导入本地文件，无法取消", "正在匯入本機檔案，無法取消", "Import in progress, cannot cancel"));
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    public void cancelAllActive() {
        List<ExtraSettingsRepository.PreparedModImport> discards = new ArrayList<>();
        List<File> dirs = new ArrayList<>();
        ManagerSnapshot snap;
        synchronized (lock) {
            for (int i = orderedTasks.size() - 1; i >= 0; i--) {
                TaskRecord rec = orderedTasks.get(i);
                if (rec.state == TaskState.IMPORTING) {
                    continue;
                }
                if (rec.state == TaskState.QUEUED
                    || rec.state == TaskState.RESOLVING_BRANCH
                    || rec.state == TaskState.DOWNLOADING
                    || rec.state == TaskState.PAUSED) {
                    rec.generation++;
                    if (rec.cancellationToken != null) {
                        rec.cancellationToken.cancel();
                    }
                    if (rec.preparedImport != null) {
                        discards.add(rec.preparedImport);
                        rec.preparedImport = null;
                    }
                    if (rec.downloadResult != null && rec.downloadResult.getOutputDir() != null) {
                        dirs.add(rec.downloadResult.getOutputDir());
                        rec.downloadResult = null;
                    }
                    orderedTasks.remove(i);
                    tasksById.remove(rec.publishedFileId);
                }
            }
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        for (int i = 0; i < discards.size(); i++) {
            cleanupImportArtifactsAsync(discards.get(i), null);
        }
        for (int i = 0; i < dirs.size(); i++) {
            cleanupImportArtifactsAsync(null, dirs.get(i));
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    public void clearTerminalTasks() {
        ManagerSnapshot snap;
        synchronized (lock) {
            for (int i = orderedTasks.size() - 1; i >= 0; i--) {
                TaskRecord rec = orderedTasks.get(i);
                if (rec.state.isTerminal()) {
                    orderedTasks.remove(i);
                    tasksById.remove(rec.publishedFileId);
                }
            }
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
    }

    public void clearCompletedTasks() {
        clearTasksWithState(TaskState.COMPLETED);
    }

    public void clearFailedTasks() {
        clearTasksWithState(TaskState.FAILED);
    }

    private void clearTasksWithState(TaskState target) {
        ManagerSnapshot snap;
        synchronized (lock) {
            for (int i = orderedTasks.size() - 1; i >= 0; i--) {
                TaskRecord rec = orderedTasks.get(i);
                if (rec.state == target) {
                    orderedTasks.remove(i);
                    tasksById.remove(rec.publishedFileId);
                }
            }
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
    }

    public ConflictPayload getConflictPayload(String publishedFileId) {
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null || rec.state != TaskState.NEEDS_CONFLICT_ACTION || rec.preparedImport == null) {
                return null;
            }
            return new ConflictPayload(rec.preparedImport, rec.pendingConflicts);
        }
    }

    public static final class ConflictPayload {
        public final ExtraSettingsRepository.PreparedModImport prepared;
        public final List<ExtraSettingsRepository.ModImportConflict> conflicts;

        ConflictPayload(
            ExtraSettingsRepository.PreparedModImport prepared,
            List<ExtraSettingsRepository.ModImportConflict> conflicts
        ) {
            this.prepared = prepared;
            this.conflicts = conflicts;
        }
    }

    public void resolveConflict(final String publishedFileId, final boolean replaceExisting) {
        final TaskRecord rec;
        final long gen;
        final ExtraSettingsRepository.PreparedModImport prepared;
        final SteamWorkshopDownloader.Result result;
        final SteamWorkshopLibrary.Scope scope;
        ManagerSnapshot snap;
        synchronized (lock) {
            rec = tasksById.get(publishedFileId);
            if (rec == null || rec.state != TaskState.NEEDS_CONFLICT_ACTION) {
                return;
            }
            prepared = rec.preparedImport;
            result = rec.downloadResult;
            scope = rec.targetScope;
            if (!replaceExisting || prepared == null || result == null) {
                rec.preparedImport = null;
                rec.downloadResult = null;
                rec.pendingConflicts = null;
                rec.pendingPrompt = null;
                orderedTasks.remove(rec);
                tasksById.remove(publishedFileId);
                persistTasksLocked();
                snap = buildSnapshotLocked();
                dispatchSnapshotNow(snap);
                cleanupImportArtifactsAsync(prepared, result != null ? result.getOutputDir() : null);
                emitMessage(TabletUiHelper.tr(appContext, "已放弃冲突 MOD 的导入", "已放棄衝突 MOD 的匯入", "Cancelled conflicting import"));
                return;
            }
            gen = ++rec.generation;
            rec.state = TaskState.IMPORTING;
            rec.percent = 100;
            rec.indeterminate = true;
            rec.statusMessage = TabletUiHelper.tr(appContext, "正在替换并导入...", "正在替換並匯入...", "Replacing and importing...");
            rec.updatedAtMs = System.currentTimeMillis();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        importExecutor.execute(() -> commitImportWork(rec, gen, result, prepared, scope, true));
    }

    private boolean enqueueLocked(
        SteamWorkshopCatalog.Item item,
        String author,
        SteamWorkshopDownloader.BranchOption option,
        boolean updateExisting
    ) {
        String id = item.getPublishedFileId();
        TaskRecord existing = tasksById.get(id);
        if (existing != null) {
            if (existing.state.isActiveInQueue() || existing.state == TaskState.NEEDS_CONFLICT_ACTION) {
                return false;
            }
            existing.item = item;
            if (!TextUtils.isEmpty(author)) {
                existing.author = author;
            }
            existing.selectedOption = option;
            existing.updateExisting = updateExisting;
            resetForRequeueLocked(existing);
            return true;
        }
        TaskRecord rec = new TaskRecord(item, author, option, updateExisting);
        rec.statusMessage = TabletUiHelper.tr(appContext, "排队等待中", "排隊等待中", "Queued");
        orderedTasks.add(rec);
        tasksById.put(id, rec);
        return true;
    }

    private void resetForRequeueLocked(TaskRecord rec) {
        rec.generation++;
        rec.pendingPrompt = null;
        rec.state = TaskState.QUEUED;
        rec.percent = 0;
        rec.indeterminate = true;
        rec.downloadedBytes = 0L;
        rec.totalBytes = 0L;
        rec.bytesPerSec = 0L;
        rec.etaSeconds = -1L;
        rec.lastSampleAtMs = 0L;
        rec.lastSampleBytes = 0L;
        rec.errorMessage = "";
        rec.fileNotice = "";
        rec.statusMessage = TabletUiHelper.tr(appContext, "排队等待中", "排隊等待中", "Queued");
        rec.updatedAtMs = System.currentTimeMillis();
    }

    private void pumpQueueLocked() {
        while (activeDownloadWorkers < maxConcurrent) {
            TaskRecord next = null;
            for (TaskRecord candidate : orderedTasks) {
                if (candidate.state == TaskState.QUEUED) {
                    next = candidate;
                    break;
                }
            }
            if (next == null) {
                break;
            }
            final TaskRecord task = next;
            final long gen = ++task.generation;
            task.cancellationToken = new SteamWorkshopDownloader.CancellationToken();
            task.state = TaskState.DOWNLOADING;
            task.indeterminate = true;
            task.percent = 0;
            task.bytesPerSec = 0L;
            task.etaSeconds = -1L;
            task.lastSampleAtMs = System.currentTimeMillis();
            task.lastSampleBytes = 0L;
            task.statusMessage = TabletUiHelper.tr(appContext, "准备下载...", "準備下載...", "Preparing...");
            task.updatedAtMs = System.currentTimeMillis();
            activeDownloadWorkers++;
            downloadExecutor.execute(() -> runDownloadTask(task, gen));
        }
    }

    /** 单任务临时改走补给站（persistGlobal=true 时顺便全局开启并同步 UI）。 */
    public void retryWithSupplyStation(final String publishedFileId, final boolean persistGlobal) {
        if (TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        if (persistGlobal) {
            SteamWorkshopPreferences.setSupplyStationEnabled(appContext, true);
            mainHandler.post(() -> TabletWorkshopWorkspaceLayout.syncSupplyStationUi(appContext));
        }
        ManagerSnapshot snap;
        synchronized (lock) {
            TaskRecord rec = tasksById.get(publishedFileId);
            if (rec == null) {
                return;
            }
            String branch = rec.selectedOption != null ? sanitizeBranch(rec.selectedOption.getBranch()) : "";
            if (branch.isEmpty()) {
                branch = resolveFallbackBranch();
            }
            rec.selectedOption = new SteamWorkshopDownloader.BranchOption(
                branch, "", "", SOURCE_SUPPLY_STATION, "", "", "", 0L, "", 0L
            );
            rec.pendingPrompt = null;
            resetForRequeueLocked(rec);
            rec.statusMessage = TabletUiHelper.tr(appContext, "已切换补给站，排队重试…", "已切換補給站，排隊重試…", "Switching to Supply Station…");
            persistTasksLocked();
            pumpQueueLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
    }

    private void queueSupplyFallbackPrompt(
        TaskRecord rec,
        long gen,
        SteamWorkshopDownloader.BranchOption baseOption,
        boolean needAskBranch,
        Throwable error
    ) {
        String detail = toFriendlyError(appContext, error, false);
        ManagerSnapshot snap;
        synchronized (lock) {
            if (rec.generation != gen) {
                return;
            }
            rec.pendingPrompt = new PendingPrompt(
                false,
                true,
                rec.item,
                null,
                baseOption,
                needAskBranch,
                null,
                rec.updateExisting,
                detail
            );
            rec.state = TaskState.PAUSED;
            rec.indeterminate = false;
            rec.bytesPerSec = 0L;
            rec.etaSeconds = -1L;
            rec.errorMessage = detail;
            rec.statusMessage = TabletUiHelper.tr(
                appContext,
                "Steam 匿名失败，等待确认是否改用补给站",
                "Steam 匿名失敗，等待確認是否改用補給站",
                "Steam anonymous failed; confirm mirror fallback"
            );
            rec.updatedAtMs = System.currentTimeMillis();
            persistTasksLocked();
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        mainHandler.post(this::tryPresentPendingPromptOnForeground);
    }

    private static boolean isSteamLoggedIn(Context ctx) {
        if (ctx == null) {
            return false;
        }
        try {
            Class<?> store = Class.forName("com.godot.game.steam.auth.SteamAuthStore");
            Object snap = store.getMethod("readSnapshot", Context.class).invoke(null, ctx.getApplicationContext());
            if (snap == null) {
                return false;
            }
            return Boolean.TRUE.equals(snap.getClass().getField("refreshTokenConfigured").get(snap));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isTransientNetworkError(Throwable t) {
        if (t == null || isCancelledException(t)) {
            return false;
        }
        StringBuilder sb = new StringBuilder();
        Throwable cur = t;
        int guard = 0;
        while (cur != null && guard++ < 6) {
            if (cur instanceof java.net.SocketTimeoutException
                || cur instanceof java.io.EOFException
                || cur instanceof java.net.ConnectException
                || cur instanceof java.net.UnknownHostException) {
                return true;
            }
            if (cur.getMessage() != null) {
                sb.append(' ').append(cur.getMessage().toLowerCase(Locale.ROOT));
            }
            cur = cur.getCause();
        }
        String msg = sb.toString();
        return msg.contains("timeout")
            || msg.contains("timed out")
            || msg.contains("reset")
            || msg.contains("eof")
            || msg.contains("502")
            || msg.contains("503")
            || msg.contains("504")
            || msg.contains("429")
            || msg.contains("connection closed")
            || msg.contains("broken pipe");
    }

    private static String toFriendlyError(Context ctx, Throwable t, boolean usedSupply) {
        if (t == null) {
            return TabletUiHelper.tr(ctx, "下载失败，请稍后重试", "下載失敗，請稍後重試", "Download failed");
        }
        String raw = extractReadableError(t);
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("401") || lower.contains("403") || lower.contains("authorization")) {
            return TabletUiHelper.tr(ctx, "下载授权已过期或无访问权限，可切换另一通道重试", "下載授權已過期或無存取權限，可切換另一通道重試", "Authorization expired or denied");
        }
        if (lower.contains("404") || lower.contains("did not return content")) {
            return usedSupply
                ? TabletUiHelper.tr(ctx, "补给站暂未收录该 MOD，可切换 Steam 通道重试", "補給站暫未收錄該 MOD，可切換 Steam 通道重試", "Not indexed on Supply Station")
                : TabletUiHelper.tr(ctx, "未找到该 MOD 的可下载版本", "找不到該 MOD 的可下載版本", "No downloadable content found");
        }
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return TabletUiHelper.tr(ctx, "网络连接超时，请检查网络或切换通道重试", "網路連線逾時，請檢查網路或切換通道重試", "Connection timed out");
        }
        if (lower.contains("no space") || lower.contains("enospc")) {
            return TabletUiHelper.tr(ctx, "设备存储空间不足", "裝置儲存空間不足", "Not enough storage space");
        }
        if (lower.contains("invalid steam workshop file id")) {
            return TabletUiHelper.tr(ctx, "无效的创意工坊 MOD ID", "無效的創意工坊 MOD ID", "Invalid Workshop item ID");
        }
        return raw;
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private void runDownloadTask(final TaskRecord task, final long gen) {
        boolean usedSupply = false;
        SteamWorkshopDownloader.BranchOption baseOptionForPrompt = null;
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(appContext);
            final SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            SteamWorkshopDownloader downloader = new SteamWorkshopDownloader(appContext);
            SteamWorkshopDownloader.BranchOption option = task.selectedOption;
            if (option == null) {
                option = buildDefaultBranchOption(resolveFallbackBranch());
            }
            baseOptionForPrompt = option;
            usedSupply = SOURCE_SUPPLY_STATION.equals(option.getSource());
            // v1.5.4: 若更新记录来自补给站但用户已关开关，不再硬拦截报错，改为走当前可用 Steam 通道
            if (task.updateExisting
                && usedSupply
                && !SteamWorkshopPreferences.isSupplyStationEnabled(appContext)) {
                String fallbackBranch = sanitizeBranch(option.getBranch());
                if (fallbackBranch.isEmpty()) {
                    fallbackBranch = resolveFallbackBranch();
                }
                option = new SteamWorkshopDownloader.BranchOption(
                    fallbackBranch, "", "", "", "", "", "", 0L, "", 0L
                );
                usedSupply = false;
            }
            if (TextUtils.isEmpty(option.getManifestId()) && TextUtils.isEmpty(option.getSource())) {
                String branch = sanitizeBranch(option.getBranch());
                if (branch.isEmpty()) {
                    branch = resolveFallbackBranch();
                }
                updateTaskStatus(task, gen, TaskState.RESOLVING_BRANCH, 0, true,
                    TabletUiHelper.tr(appContext, "正在解析分支 (" + branch + ")...", "正在解析分支 (" + branch + ")...", "Resolving branch..."));
                option = downloader.loadBranchOption(task.item, branch);
            }
            if (isGenerationStale(task, gen)) {
                return;
            }
            final SteamWorkshopDownloader.BranchOption resolvedOption = option;
            final boolean effectiveSupply = SOURCE_SUPPLY_STATION.equals(resolvedOption.getSource());
            usedSupply = effectiveSupply;
            synchronized (lock) {
                if (task.generation == gen) {
                    task.selectedOption = resolvedOption;
                    task.state = TaskState.DOWNLOADING;
                    task.statusMessage = effectiveSupply
                        ? TabletUiHelper.tr(appContext, "正在通过补给站下载…", "正在透過補給站下載…", "Downloading (Supply)…")
                        : TabletUiHelper.tr(appContext, "正在通过 Steam 通道下载…", "正在透過 Steam 通道下載…", "Downloading (Steam)…");
                    task.updatedAtMs = System.currentTimeMillis();
                }
            }
            scheduleThrottledNotify();

            SteamWorkshopDownloader.Result dlResult = null;
            Exception dlErr = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    dlResult = downloader.download(
                        task.item,
                        resolvedOption,
                        new Function1<SteamWorkshopDownloader.Progress, Unit>() {
                            @Override
                            public Unit invoke(SteamWorkshopDownloader.Progress p) {
                                if (p != null) {
                                    onProgressUpdate(task, gen, p);
                                }
                                return Unit.INSTANCE;
                            }
                        },
                        task.cancellationToken
                    );
                    dlErr = null;
                    break;
                } catch (Exception ex) {
                    dlErr = ex;
                    if (isCancelledException(ex) || isGenerationStale(task, gen)) {
                        throw ex;
                    }
                    if (attempt == 0 && isTransientNetworkError(ex)) {
                        updateTaskStatus(task, gen, TaskState.DOWNLOADING, task.percent, true,
                            TabletUiHelper.tr(appContext, "网络波动，正在自动重试…", "網路波動，正在自動重試…", "Network hiccup, retrying…"));
                        sleepQuietly(800L);
                        continue;
                    }
                    break;
                }
            }
            // v1.5.4: 补给站失败 → 自动回退 Steam 通道再试一次
            if (dlResult == null && effectiveSupply && !isGenerationStale(task, gen)) {
                updateTaskStatus(task, gen, TaskState.DOWNLOADING, 0, true,
                    TabletUiHelper.tr(appContext, "补给站暂不可用，正在切换 Steam 通道…", "補給站暫不可用，正在切換 Steam 通道…", "Mirror unavailable, switching to Steam…"));
                String fbBranch = sanitizeBranch(resolvedOption.getBranch());
                if (fbBranch.isEmpty()) {
                    fbBranch = resolveFallbackBranch();
                }
                SteamWorkshopDownloader.BranchOption steamOpt = new SteamWorkshopDownloader.BranchOption(
                    fbBranch, "", "", "", "", "", "", 0L, "", 0L
                );
                try {
                    steamOpt = downloader.loadBranchOption(task.item, fbBranch);
                } catch (Exception ignored) {
                }
                dlResult = downloader.download(
                    task.item,
                    steamOpt,
                    new Function1<SteamWorkshopDownloader.Progress, Unit>() {
                        @Override
                        public Unit invoke(SteamWorkshopDownloader.Progress p) {
                            if (p != null) {
                                onProgressUpdate(task, gen, p);
                            }
                            return Unit.INSTANCE;
                        }
                    },
                    task.cancellationToken
                );
                dlErr = null;
            }
            if (dlResult == null) {
                if (dlErr != null) {
                    throw dlErr;
                }
                throw new IOException("Empty download result");
            }
            final SteamWorkshopDownloader.Result result = dlResult;

            if (isGenerationStale(task, gen)) {
                cleanupImportArtifactsAsync(null, result != null ? result.getOutputDir() : null);
                return;
            }

            ManagerSnapshot snap;
            synchronized (lock) {
                if (task.generation != gen) {
                    cleanupImportArtifactsAsync(null, result != null ? result.getOutputDir() : null);
                    return;
                }
                activeDownloadWorkers = Math.max(0, activeDownloadWorkers - 1);
                task.downloadResult = result;
                task.targetScope = scope;
                task.state = TaskState.IMPORTING;
                task.percent = 100;
                task.indeterminate = true;
                task.bytesPerSec = 0L;
                task.etaSeconds = -1L;
                task.statusMessage = TabletUiHelper.tr(appContext, "正在校验并导入...", "正在校驗並匯入...", "Validating & importing...");
                task.updatedAtMs = System.currentTimeMillis();
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            }
            dispatchSnapshotNow(snap);

            importExecutor.execute(() -> prepareAndMaybeCommitImport(task, gen, result, scope));
        } catch (final Exception ex) {
            boolean shouldPromptFallback = false;
            ManagerSnapshot snap;
            boolean reportError = false;
            synchronized (lock) {
                activeDownloadWorkers = Math.max(0, activeDownloadWorkers - 1);
                if (task.generation == gen && task.state.isRunning()) {
                    if (isCancelledException(ex)) {
                        task.state = TaskState.PAUSED;
                        task.statusMessage = TabletUiHelper.tr(appContext, "已暂停", "已暫停", "Paused");
                    } else if (!usedSupply && !isSteamLoggedIn(appContext) && !SteamWorkshopPreferences.isSupplyStationEnabled(appContext)) {
                        shouldPromptFallback = true;
                    } else {
                        task.state = TaskState.FAILED;
                        task.errorMessage = toFriendlyError(appContext, ex, usedSupply);
                        task.statusMessage = TabletUiHelper.tr(appContext, "下载失败", "下載失敗", "Download failed");
                        reportError = true;
                    }
                    task.bytesPerSec = 0L;
                    task.etaSeconds = -1L;
                    task.updatedAtMs = System.currentTimeMillis();
                    persistTasksLocked();
                }
                pumpQueueLocked();
                snap = buildSnapshotLocked();
            }
            if (shouldPromptFallback) {
                queueSupplyFallbackPrompt(task, gen, baseOptionForPrompt, false, ex);
                return;
            }
            dispatchSnapshotNow(snap);
            ensureServiceRunningIfNeeded(snap);
            if (reportError) {
                emitMessage(safeTitle(task.item.getTitle(), task.publishedFileId) + ": " + task.errorMessage);
            }
        }
    }

    private void prepareAndMaybeCommitImport(
        final TaskRecord task,
        final long gen,
        final SteamWorkshopDownloader.Result result,
        final SteamWorkshopLibrary.Scope scope
    ) {
        if (isGenerationStale(task, gen)) {
            cleanupImportArtifactsAsync(null, result != null ? result.getOutputDir() : null);
            return;
        }
        ExtraSettingsRepository repository = new ExtraSettingsRepository(appContext);
        SteamWorkshopLibrary library = new SteamWorkshopLibrary(appContext);
        ExtraSettingsRepository.PreparedModImport prepared = null;
        try {
            SteamWorkshopLibrary.Scope currentScope = library.getCurrentScope();
            if (!sameScope(scope, currentScope)) {
                throw new IOException(TabletUiHelper.tr(
                    appContext,
                    "当前 MOD 存储目录已切换，请重试下载",
                    "目前 MOD 儲存目錄已切換，請重試下載",
                    "MOD storage scope changed; please retry"
                ));
            }
            prepared = repository.prepareDownloadedModDirectory(result.getOutputDir(), result.getItem().getTitle());
            String groupName = SteamWorkshopPreferences.getDownloadGroup(appContext);
            int targetMode = resolveImportTargetMode(repository, library, result, scope, task.updateExisting);
            List<ExtraSettingsRepository.ModImportConflict> conflicts;
            if (targetMode == 2) {
                conflicts = repository.findCurrentImportConflicts(prepared);
            } else if (targetMode == 1) {
                conflicts = Collections.emptyList();
            } else {
                conflicts = repository.findCurrentWorkshopImportConflicts(
                    prepared,
                    groupName,
                    result.getItem().getPublishedFileId(),
                    result.getBranch()
                );
            }

            if (conflicts != null && !conflicts.isEmpty()) {
                ManagerSnapshot snap;
                synchronized (lock) {
                    if (task.generation != gen) {
                        repository.discardPreparedModImport(prepared);
                        return;
                    }
                    task.preparedImport = prepared;
                    task.pendingConflicts = new ArrayList<>(conflicts);
                    task.downloadResult = result;
                    task.targetScope = scope;
                    task.state = TaskState.NEEDS_CONFLICT_ACTION;
                    task.indeterminate = false;
                    task.statusMessage = TabletUiHelper.tr(
                        appContext,
                        "存在 " + conflicts.size() + " 个本地冲突，待处理",
                        "存在 " + conflicts.size() + " 個本機衝突，待處理",
                        conflicts.size() + " local conflict(s) pending"
                    );
                    task.updatedAtMs = System.currentTimeMillis();
                    persistTasksLocked();
                    snap = buildSnapshotLocked();
                }
                dispatchSnapshotNow(snap);
                ensureServiceRunningIfNeeded(snap);
                emitMessage(TabletUiHelper.tr(
                    appContext,
                    "「" + safeTitle(task.item.getTitle(), task.publishedFileId) + "」存在本地冲突，请在下载管理中处理",
                    "「" + safeTitle(task.item.getTitle(), task.publishedFileId) + "」存在本機衝突，請在下載管理中處理",
                    "Conflict pending in Downloads for " + safeTitle(task.item.getTitle(), task.publishedFileId)
                ));
                return;
            }

            commitImportWork(task, gen, result, prepared, scope, targetMode == 1);
        } catch (final Exception ex) {
            if (prepared != null) {
                repository.discardPreparedModImport(prepared);
            }
            cleanupImportArtifactsAsync(null, result != null ? result.getOutputDir() : null);
            markImportFailed(task, gen, ex);
        }
    }

    private void commitImportWork(
        final TaskRecord task,
        final long gen,
        final SteamWorkshopDownloader.Result result,
        final ExtraSettingsRepository.PreparedModImport prepared,
        final SteamWorkshopLibrary.Scope scope,
        final boolean replaceConflicts
    ) {
        ExtraSettingsRepository repository = new ExtraSettingsRepository(appContext);
        SteamWorkshopLibrary library = new SteamWorkshopLibrary(appContext);
        ExtraSettingsRepository.WorkshopModImportResult importResult = null;
        boolean finalized = false;
        try {
            if (!sameScope(scope, library.getCurrentScope())) {
                throw new IOException(TabletUiHelper.tr(
                    appContext,
                    "当前 MOD 存储目录已切换，请重试下载",
                    "目前 MOD 儲存目錄已切換，請重試下載",
                    "MOD storage scope changed; please retry"
                ));
            }
            String groupName = SteamWorkshopPreferences.getDownloadGroup(appContext);
            importResult = repository.commitPreparedWorkshopModImport(
                prepared,
                groupName,
                result.getItem().getPublishedFileId(),
                result.getBranch(),
                replaceConflicts
            );
            if (importResult == null || !isInstallPathUnder(importResult.installRoot, scope != null ? scope.rootDir : null)) {
                throw new IOException("Invalid install root outside active scope");
            }
            library.recordInstall(
                result.getItem(),
                importResult.installRoot,
                importResult.installedEntries,
                SteamWorkshopLibrary.InstallContext.fromDownloadResult(result)
            );
            if (replaceConflicts) {
                cleanupStaleSameItemEntries(library, result, importResult.installRoot, scope);
            }
            repository.finalizeWorkshopModImport(importResult);
            finalized = true;
            SteamWorkshopDownloadCleaner.deleteImportedDownloadDirectory(appContext, result.getOutputDir());

            final String importedName = !TextUtils.isEmpty(importResult.importedName)
                ? importResult.importedName
                : safeTitle(task.item.getTitle(), task.publishedFileId);
            final String notice = importResult.fileNotice != null ? importResult.fileNotice : "";
            ManagerSnapshot snap;
            synchronized (lock) {
                if (task.generation == gen) {
                    task.preparedImport = null;
                    task.downloadResult = null;
                    task.pendingConflicts = null;
                    task.state = TaskState.COMPLETED;
                    task.percent = 100;
                    task.indeterminate = false;
                    task.bytesPerSec = 0L;
                    task.etaSeconds = 0L;
                    task.importedName = importedName;
                    task.fileNotice = notice;
                    task.statusMessage = TabletUiHelper.tr(appContext, "已完成并导入", "已完成並匯入", "Installed");
                    task.updatedAtMs = System.currentTimeMillis();
                    persistTasksLocked();
                }
                snap = buildSnapshotLocked();
            }
            dispatchSnapshotNow(snap);
            ensureServiceRunningIfNeeded(snap);
            emitImported(task.publishedFileId, importedName, notice);
        } catch (final Exception ex) {
            if (importResult != null && !finalized) {
                try {
                    repository.rollbackWorkshopModImport(importResult);
                } catch (Exception ignored) {
                }
            }
            markImportFailed(task, gen, ex);
        } finally {
            repository.discardPreparedModImport(prepared);
        }
    }

    private void markImportFailed(TaskRecord task, long gen, Exception ex) {
        ManagerSnapshot snap;
        String err = extractReadableError(ex);
        synchronized (lock) {
            if (task.generation == gen) {
                task.preparedImport = null;
                task.downloadResult = null;
                task.pendingConflicts = null;
                task.state = TaskState.FAILED;
                task.bytesPerSec = 0L;
                task.etaSeconds = -1L;
                task.errorMessage = err;
                task.statusMessage = TabletUiHelper.tr(appContext, "导入失败", "匯入失敗", "Import failed");
                task.updatedAtMs = System.currentTimeMillis();
                persistTasksLocked();
            }
            snap = buildSnapshotLocked();
        }
        dispatchSnapshotNow(snap);
        ensureServiceRunningIfNeeded(snap);
        emitMessage(safeTitle(task.item.getTitle(), task.publishedFileId) + ": " + err);
    }

    private void onProgressUpdate(TaskRecord task, long gen, SteamWorkshopDownloader.Progress progress) {
        long now = System.currentTimeMillis();
        synchronized (lock) {
            if (task.generation != gen || task.state != TaskState.DOWNLOADING) {
                return;
            }
            int pct = Math.max(0, Math.min(100, progress.getPercent()));
            long dl = Math.max(0L, progress.getDownloadedBytes());
            long total = Math.max(0L, progress.getTotalBytes());
            boolean ind = progress.getIndeterminate();
            String msg = progress.getMessage();

            task.percent = pct;
            task.indeterminate = ind;
            task.downloadedBytes = dl;
            task.totalBytes = total;
            if (!TextUtils.isEmpty(msg)) {
                task.statusMessage = msg;
            }
            if (task.lastSampleAtMs <= 0L) {
                task.lastSampleAtMs = now;
                task.lastSampleBytes = dl;
            } else {
                long elapsed = now - task.lastSampleAtMs;
                if (elapsed >= SPEED_SAMPLE_INTERVAL_MS) {
                    long deltaBytes = Math.max(0L, dl - task.lastSampleBytes);
                    long instantBps = (deltaBytes * 1000L) / elapsed;
                    task.bytesPerSec = task.bytesPerSec <= 0L
                        ? instantBps
                        : (long) (task.bytesPerSec * 0.65 + instantBps * 0.35);
                    task.lastSampleAtMs = now;
                    task.lastSampleBytes = dl;
                    if (total > dl && task.bytesPerSec > 0L) {
                        task.etaSeconds = (total - dl) / task.bytesPerSec;
                    } else {
                        task.etaSeconds = -1L;
                    }
                }
            }
            task.updatedAtMs = now;
        }
        scheduleThrottledNotify();
    }

    private void updateTaskStatus(TaskRecord task, long gen, TaskState state, int percent, boolean indeterminate, String message) {
        synchronized (lock) {
            if (task.generation != gen) {
                return;
            }
            task.state = state;
            task.percent = percent;
            task.indeterminate = indeterminate;
            task.statusMessage = message != null ? message : "";
            task.updatedAtMs = System.currentTimeMillis();
        }
        scheduleThrottledNotify();
    }

    private boolean isGenerationStale(TaskRecord task, long gen) {
        synchronized (lock) {
            return task.generation != gen;
        }
    }

    private void scheduleThrottledNotify() {
        long now = System.currentTimeMillis();
        boolean immediate = false;
        synchronized (lock) {
            if (now - lastNotifyAtMs >= PROGRESS_THROTTLE_MS && !notifyScheduled) {
                immediate = true;
            } else if (!notifyScheduled) {
                notifyScheduled = true;
                long delay = Math.max(16L, PROGRESS_THROTTLE_MS - (now - lastNotifyAtMs));
                mainHandler.postDelayed(throttledNotifyRunnable, delay);
            }
        }
        if (immediate) {
            mainHandler.post(throttledNotifyRunnable);
        }
    }

    private void dispatchSnapshotNow(final ManagerSnapshot snap) {
        mainHandler.removeCallbacks(throttledNotifyRunnable);
        synchronized (lock) {
            notifyScheduled = false;
            lastNotifyAtMs = System.currentTimeMillis();
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatchSnapshot(snap);
        } else {
            mainHandler.post(() -> dispatchSnapshot(snap));
        }
    }

    private void dispatchSnapshot(ManagerSnapshot snap) {
        for (DownloadObserver observer : observers) {
            try {
                observer.onDownloadSnapshotChanged(snap);
            } catch (Exception ignored) {
            }
        }
    }

    private void emitImported(final String fileId, final String importedName, final String fileNotice) {
        mainHandler.post(() -> {
            for (DownloadObserver observer : observers) {
                try {
                    observer.onModImported(fileId, importedName, fileNotice);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void emitMessage(final String message) {
        if (TextUtils.isEmpty(message)) {
            return;
        }
        mainHandler.post(() -> {
            for (DownloadObserver observer : observers) {
                try {
                    observer.onDownloadMessage(message);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void ensureServiceRunningIfNeeded(ManagerSnapshot snap) {
        if (snap != null && snap.anyActiveWork) {
            TabletWorkshopDownloadService.ensureStarted(appContext);
        }
    }

    private ManagerSnapshot buildSnapshotLocked() {
        List<TaskRecord> running = new ArrayList<>();
        List<TaskRecord> queued = new ArrayList<>();
        List<TaskRecord> conflicts = new ArrayList<>();
        List<TaskRecord> paused = new ArrayList<>();
        List<TaskRecord> failed = new ArrayList<>();
        List<TaskRecord> completed = new ArrayList<>();

        long totalSpeed = 0L;
        long weightedSum = 0L;
        int weightCount = 0;

        for (TaskRecord rec : orderedTasks) {
            switch (rec.state) {
                case DOWNLOADING:
                case RESOLVING_BRANCH:
                case IMPORTING:
                    running.add(rec);
                    totalSpeed += rec.bytesPerSec;
                    weightedSum += rec.state == TaskState.IMPORTING ? 95 : Math.max(0, Math.min(95, rec.percent));
                    weightCount++;
                    break;
                case QUEUED:
                    queued.add(rec);
                    weightCount++;
                    break;
                case NEEDS_CONFLICT_ACTION:
                    conflicts.add(rec);
                    break;
                case PAUSED:
                    paused.add(rec);
                    break;
                case FAILED:
                case CANCELLED:
                    failed.add(rec);
                    break;
                case COMPLETED:
                    completed.add(rec);
                    break;
            }
        }

        List<TaskSnapshot> snapshots = new ArrayList<>(orderedTasks.size());
        for (TaskRecord r : running) snapshots.add(toSnapshotLocked(r, 0));
        for (int i = 0; i < queued.size(); i++) snapshots.add(toSnapshotLocked(queued.get(i), i + 1));
        for (TaskRecord r : conflicts) snapshots.add(toSnapshotLocked(r, 0));
        for (TaskRecord r : paused) snapshots.add(toSnapshotLocked(r, 0));
        for (TaskRecord r : failed) snapshots.add(toSnapshotLocked(r, 0));
        for (int i = completed.size() - 1; i >= 0; i--) snapshots.add(toSnapshotLocked(completed.get(i), 0));

        int overallPct = weightCount > 0 ? (int) (weightedSum / weightCount) : (completed.isEmpty() ? 0 : 100);
        return new ManagerSnapshot(
            Collections.unmodifiableList(snapshots),
            running.size(),
            queued.size(),
            paused.size(),
            failed.size(),
            conflicts.size(),
            completed.size(),
            totalSpeed,
            Math.max(0, Math.min(100, overallPct)),
            maxConcurrent
        );
    }

    private TaskSnapshot toSnapshotLocked(TaskRecord r, int queuePos) {
        String branch = r.selectedOption != null ? r.selectedOption.getBranch() : "";
        String source = r.selectedOption != null ? r.selectedOption.getSource() : "";
        return new TaskSnapshot(
            r.publishedFileId,
            safeTitle(r.item != null ? r.item.getTitle() : "", r.publishedFileId),
            r.author != null ? r.author : "",
            r.item != null ? r.item.getPreviewUrl() : "",
            branch != null ? branch : "",
            source != null ? source : "",
            r.updateExisting,
            r.state,
            r.percent,
            r.indeterminate,
            r.downloadedBytes,
            r.totalBytes,
            r.bytesPerSec,
            r.etaSeconds,
            r.statusMessage != null ? r.statusMessage : "",
            r.errorMessage != null ? r.errorMessage : "",
            r.importedName != null ? r.importedName : "",
            r.fileNotice != null ? r.fileNotice : "",
            queuePos,
            r.updatedAtMs,
            r.pendingConflicts != null ? r.pendingConflicts.size() : 0
        );
    }

    private void persistTasksLocked() {
        try {
            JSONArray arr = new JSONArray();
            for (TaskRecord rec : orderedTasks) {
                // Persist paused/failed/queued so user can recover across process restarts
                if (rec.state == TaskState.COMPLETED || rec.state == TaskState.CANCELLED) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("id", rec.publishedFileId);
                o.put("title", rec.item != null ? rec.item.getTitle() : "");
                o.put("author", rec.author != null ? rec.author : "");
                o.put("previewUrl", rec.item != null ? rec.item.getPreviewUrl() : "");
                o.put("branch", rec.selectedOption != null ? rec.selectedOption.getBranch() : "");
                o.put("source", rec.selectedOption != null ? rec.selectedOption.getSource() : "");
                o.put("updateExisting", rec.updateExisting);
                o.put("state", rec.state.name());
                o.put("error", rec.errorMessage != null ? rec.errorMessage : "");
                arr.put(o);
            }
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PERSISTED_TASKS, arr.toString())
                .apply();
        } catch (Exception ignored) {
        }
    }

    private void restorePersistedTasks() {
        try {
            String raw = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PERSISTED_TASKS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String id = o.optString("id", "").trim();
                if (id.isEmpty() || tasksById.containsKey(id)) {
                    continue;
                }
                String title = o.optString("title", "");
                String author = o.optString("author", "");
                String previewUrl = o.optString("previewUrl", "");
                String branch = o.optString("branch", "public");
                String source = o.optString("source", "");
                boolean updateExisting = o.optBoolean("updateExisting", false);
                String stateRaw = o.optString("state", "PAUSED");
                String error = o.optString("error", "");

                SteamWorkshopCatalog.Item item = new SteamWorkshopCatalog.Item(
                    2868840, id, safeTitle(title, id), author, "", previewUrl, 0L, 0L, 0, 0, 0L
                );
                SteamWorkshopDownloader.BranchOption opt = new SteamWorkshopDownloader.BranchOption(
                    sanitizeBranch(branch), "", "", source, "", "", "", 0L, "", 0L
                );
                TaskRecord rec = new TaskRecord(item, author, opt, updateExisting);
                if (TaskState.FAILED.name().equals(stateRaw)) {
                    rec.state = TaskState.FAILED;
                    rec.errorMessage = error;
                    rec.statusMessage = TabletUiHelper.tr(appContext, "上次下载失败，可重试", "上次下載失敗，可重試", "Failed earlier; tap to retry");
                } else {
                    // Running/Queued/Conflict tasks from dead process restore safely as PAUSED
                    rec.state = TaskState.PAUSED;
                    rec.statusMessage = TabletUiHelper.tr(appContext, "已暂停（可继续下载）", "已暫停（可繼續下載）", "Paused (resume to download)");
                }
                rec.indeterminate = false;
                orderedTasks.add(rec);
                tasksById.put(id, rec);
            }
        } catch (Exception ignored) {
        }
    }

    private void cleanupImportArtifactsAsync(
        final ExtraSettingsRepository.PreparedModImport prepared,
        final File outputDir
    ) {
        if (prepared == null && outputDir == null) {
            return;
        }
        importExecutor.execute(() -> {
            if (prepared != null) {
                try {
                    new ExtraSettingsRepository(appContext).discardPreparedModImport(prepared);
                } catch (Exception ignored) {
                }
            }
            if (outputDir != null) {
                try {
                    SteamWorkshopDownloadCleaner.deleteImportedDownloadDirectory(appContext, outputDir);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private String resolveFallbackBranch() {
        String mode = SteamWorkshopPreferences.getDownloadBranchMode(appContext);
        if ("public-beta".equals(mode)) {
            return "public-beta";
        }
        if ("custom".equals(mode)) {
            String custom = sanitizeBranch(SteamWorkshopPreferences.getCustomDownloadBranch(appContext));
            if (!custom.isEmpty()) {
                return custom;
            }
        }
        return "public";
    }

    private SteamWorkshopDownloader.BranchOption buildDefaultBranchOption(String branch) {
        boolean supply = SteamWorkshopPreferences.isSupplyStationEnabled(appContext);
        return new SteamWorkshopDownloader.BranchOption(
            sanitizeBranch(branch),
            "",
            "",
            supply ? SOURCE_SUPPLY_STATION : "",
            "",
            "",
            "",
            0L,
            "",
            0L
        );
    }

    private int resolveImportTargetMode(
        ExtraSettingsRepository repository,
        SteamWorkshopLibrary library,
        SteamWorkshopDownloader.Result result,
        SteamWorkshopLibrary.Scope scope,
        boolean updateExisting
    ) {
        boolean fromStation = SOURCE_SUPPLY_STATION.equals(result.getResolutionSource());
        int target = 0; // 0 = NEW, 1 = UPDATE, 2 = SOURCE_CHANGE
        List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
        if (entries == null) {
            return target;
        }
        String fileId = result.getItem().getPublishedFileId();
        String branch = result.getBranch();
        // v1.5.9: 同 scope + 同 publishedFileId 且为用户更新操作时，优先匹配同分支；
        // 若来源在 Steam <-> 补给站或分支之间切换（v1.5.4 补给站默认开启后的高频场景），仍直接返回 UPDATE (1) 自动覆盖，
        // 避免停在 NEEDS_CONFLICT_ACTION 要求手动点击「使用新 MOD」；不同工坊 ID 撞同 modId 仍走冲突弹窗。
        boolean matchedCrossSourceOrBranch = false;
        for (SteamWorkshopLibrary.Entry entry : entries) {
            if (entry == null
                || !TextUtils.equals(entry.publishedFileId, fileId)
                || !entryBelongsToScope(entry, scope)) {
                continue;
            }
            boolean hasInstalledFiles = !findInstalledModsForWorkshop(repository, entry, scope).isEmpty();
            if (TextUtils.equals(entry.workshopBranch, branch)) {
                if (fromStation != SOURCE_SUPPLY_STATION.equals(entry.resolutionSource)) {
                    if (updateExisting && hasInstalledFiles) {
                        matchedCrossSourceOrBranch = true;
                        continue;
                    }
                    return 2;
                }
                if (updateExisting && hasInstalledFiles) {
                    target = 1;
                }
            } else if (updateExisting && hasInstalledFiles) {
                matchedCrossSourceOrBranch = true;
            }
        }
        if (target == 0 && matchedCrossSourceOrBranch) {
            target = 1;
        }
        return target;
    }

    private static List<ExtraSettingsRepository.ModEntry> findInstalledModsForWorkshop(
        ExtraSettingsRepository repository,
        SteamWorkshopLibrary.Entry entry,
        SteamWorkshopLibrary.Scope scope
    ) {
        List<ExtraSettingsRepository.ModEntry> matches = new ArrayList<>();
        if (entry == null || TextUtils.isEmpty(entry.installedRootPath) || !entryBelongsToScope(entry, scope)) {
            return matches;
        }
        Set<String> seenManifests = new LinkedHashSet<>();
        for (String line : entry.installedRootPath.split("\\n")) {
            String trimmed = line == null ? "" : line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            File root = new File(trimmed);
            if (!isInstallPathUnder(root, scope != null ? scope.rootDir : null)) {
                continue;
            }
            List<ExtraSettingsRepository.ModEntry> found = repository.listInstalledModManifestsUnder(root);
            if (found != null) {
                for (ExtraSettingsRepository.ModEntry mod : found) {
                    String pathKey = mod.manifestFile != null ? mod.manifestFile.getAbsolutePath() : mod.relativePath;
                    if (seenManifests.add(pathKey)) {
                        matches.add(mod);
                    }
                }
            }
        }
        return matches;
    }

    /** 跨来源/跨分支自动覆盖更新后，清理同一工坊 ID 的旧分支索引记录与旧目录，避免模组页重复出现两份。 */
    private static void cleanupStaleSameItemEntries(
        SteamWorkshopLibrary library,
        SteamWorkshopDownloader.Result result,
        File newInstallRoot,
        SteamWorkshopLibrary.Scope scope
    ) {
        if (library == null || result == null || result.getItem() == null || newInstallRoot == null) {
            return;
        }
        try {
            String fileId = result.getItem().getPublishedFileId();
            String newBranch = result.getBranch();
            String newAbs = newInstallRoot.getCanonicalPath();
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null) {
                return;
            }
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry == null
                    || !TextUtils.equals(entry.publishedFileId, fileId)
                    || !entryBelongsToScope(entry, scope)
                    || TextUtils.equals(entry.workshopBranch, newBranch)) {
                    continue;
                }
                if (!TextUtils.isEmpty(entry.installedRootPath)) {
                    for (String line : entry.installedRootPath.split("\\n")) {
                        String trimmed = line == null ? "" : line.trim();
                        if (trimmed.isEmpty()) continue;
                        File oldDir = new File(trimmed);
                        if (!isInstallPathUnder(oldDir, scope != null ? scope.rootDir : null)) continue;
                        if (oldDir.exists() && !oldDir.getCanonicalPath().equals(newAbs)) {
                            deleteDirQuietly(oldDir);
                        }
                    }
                }
                library.removeEntry(entry);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void deleteDirQuietly(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File c : children) {
                if (c.isDirectory()) {
                    deleteDirQuietly(c);
                } else {
                    c.delete();
                }
            }
        }
        dir.delete();
    }

    private static boolean entryBelongsToScope(SteamWorkshopLibrary.Entry entry, SteamWorkshopLibrary.Scope scope) {
        if (entry == null || scope == null) {
            return false;
        }
        if (TextUtils.equals(scope.key, entry.scopeKey)) {
            return true;
        }
        if (!"legacy".equals(entry.scopeKey) || TextUtils.isEmpty(entry.installedRootPath)) {
            return false;
        }
        String first = entry.installedRootPath.split("\\n")[0].trim();
        return !first.isEmpty() && isInstallPathUnder(new File(first), scope.rootDir);
    }

    private static boolean sameScope(SteamWorkshopLibrary.Scope a, SteamWorkshopLibrary.Scope b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return TextUtils.equals(a.key, b.key);
    }

    private static boolean isInstallPathUnder(File candidate, File rootDir) {
        if (candidate == null || rootDir == null) {
            return false;
        }
        try {
            String candPath = candidate.getCanonicalPath();
            String rootPath = rootDir.getCanonicalPath();
            if (candPath.equals(rootPath)) {
                return true;
            }
            if (!rootPath.endsWith(File.separator)) {
                rootPath += File.separator;
            }
            return candPath.startsWith(rootPath);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isCancelledException(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof InterruptedIOException
                || cur instanceof java.util.concurrent.CancellationException
                || cur instanceof InterruptedException) {
                return true;
            }
            String name = cur.getClass().getSimpleName();
            if (name.contains("Cancellation")) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static String extractReadableError(Throwable t) {
        if (t == null) {
            return "Unknown error";
        }
        String msg = t.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return t.getClass().getSimpleName();
        }
        return msg.trim();
    }

    public static int clampConcurrent(int value) {
        return Math.max(MIN_CONCURRENT, Math.min(MAX_CONCURRENT, value));
    }

    public static String sanitizeBranch(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim();
    }

    private static String safeTitle(String title, String id) {
        if (title != null && !title.trim().isEmpty()) {
            return title.trim();
        }
        return "Workshop #" + (id != null ? id : "");
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0L) {
            return "0 B";
        }
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    public static String formatSpeed(long bytesPerSec) {
        if (bytesPerSec <= 0L) {
            return "";
        }
        return formatBytes(bytesPerSec) + "/s";
    }

    public static String formatEta(long seconds) {
        if (seconds < 0L) {
            return "";
        }
        if (seconds < 60L) {
            return seconds + "s";
        }
        long mins = seconds / 60L;
        long secs = seconds % 60L;
        if (mins < 60L) {
            return mins + "m" + (secs > 0L ? secs + "s" : "");
        }
        long hours = mins / 60L;
        return hours + "h" + (mins % 60L) + "m";
    }
}
