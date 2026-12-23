package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

public final class TabletCrashDiagnosticsHelper {
    public static final class CrashReport {
        public final List<String> errorLines;
        public final List<ExtraSettingsRepository.ModEntry> suspectedMods;

        public CrashReport(List<String> errorLines, List<ExtraSettingsRepository.ModEntry> suspectedMods) {
            this.errorLines = errorLines != null ? errorLines : new ArrayList<String>();
            this.suspectedMods = suspectedMods != null ? suspectedMods : new ArrayList<ExtraSettingsRepository.ModEntry>();
        }
    }

    private static final String SAFE_MODE_BACKUP_PREFIX = "安全模式前备份";
    private static volatile boolean launchWarningChecked = false;

    private TabletCrashDiagnosticsHelper() {
    }

    /** 异步检测回调回来时 Activity 可能已被旋转/跳转销毁，此时禁止再弹窗。 */
    private static boolean isContextAlive(Context ctx) {
        if (ctx instanceof Activity) {
            Activity activity = (Activity) ctx;
            return !activity.isFinishing() && !activity.isDestroyed();
        }
        return ctx != null;
    }

    /** 安全弹窗：Activity 已销毁或 WindowManager 拒绝 token 时静默跳过，避免 BadTokenException 崩溃。 */
    private static void showDialogSafely(Context ctx, AlertDialog.Builder builder) {
        if (builder == null || !isContextAlive(ctx)) {
            return;
        }
        try {
            builder.show();
        } catch (Throwable t) {
            android.util.Log.w("TabletCrashDiag", "skip dialog (activity gone)", t);
        }
    }

    public static void attachToGamePage(final Context context, final ExtraSettingsActions actions, LinearLayout content) {
        if (context == null || actions == null || content == null) {
            return;
        }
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

        LinearLayout textCol = ExtraSettingsUi.vertical(context);
        TextView title = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "运行异常诊断 & 安全模式启动", "執行異常診斷 & 安全模式啟動", "Crash Diagnostics & Safe Mode"),
            14.5f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        textCol.addView(title);
        textCol.addView(ExtraSettingsUi.caption(
            context,
            TabletUiHelper.tr(
                context,
                "扫描最近日志中的报错与疑似冲突 MOD，并支持备份当前配置后以安全模式启动。",
                "掃描最近日誌中的報錯與疑似衝突 MOD，並支援備份目前配置後以安全模式啟動。",
                "Scan recent logs for errors & suspected mods, or launch in safe mode with profile backup."
            )
        ));
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView actionLabel = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "立即检查", "立即檢查", "Diagnose"),
            13f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        row.addView(actionLabel);
        inner.addView(row);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDiagnostics(context, actions, actionLabel, null);
            }
        });
        actionLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDiagnostics(context, actions, actionLabel, null);
            }
        });
        ExtraSettingsUi.addCardSpacing(content, card);

        if (!launchWarningChecked) {
            launchWarningChecked = true;
            String warning = StartupHealthTracker.consumePendingLaunchWarning(context);
            if (!TextUtils.isEmpty(warning)) {
                TabletRailDownloadWidget.notifyLocalStateChanged();
                maybeOfferRollback(context, actions, warning);
            }
        }
    }

    /** 异常退出后：若存在启动前自动快照，先给出一键回滚入口，再保留原诊断流程。 */
    private static void maybeOfferRollback(
        final Context context,
        final ExtraSettingsActions actions,
        final String warning
    ) {
        final LocalSaveSnapshotManager.Snapshot snapshot = latestBeforeLaunchSnapshot(context);
        if (snapshot == null) {
            runAndShowDiagnosticsDialog(context, actions, warning);
            return;
        }
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
            .format(new Date(snapshot.createdAtMs));
        String size = Formatter.formatShortFileSize(context, Math.max(0L, snapshot.sizeBytes));
        String message = TabletUiHelper.tr(
            context,
            "检测到上次游戏没有正常结束。启动前已自动创建存档快照：\n" + time + "（" + size + "）\n\n要恢复到该快照吗？",
            "偵測到上次遊戲沒有正常結束。啟動前已自動建立存檔快照：\n" + time + "（" + size + "）\n\n要恢復到該快照嗎？",
            "The previous game session did not exit normally. A pre-launch snapshot exists:\n" + time + " (" + size + ")\n\nRestore it now?"
        );
        AlertDialog.Builder rollbackBuilder = new MaterialAlertDialogBuilder(context)
            .setTitle(TabletUiHelper.tr(context, "恢复到启动前存档", "恢復到啟動前存檔", "Restore Pre-Launch Save"))
            .setMessage(message)
            .setPositiveButton(
                TabletUiHelper.tr(context, "恢复快照", "恢復快照", "Restore"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (actions == null) {
                            return;
                        }
                        actions.runAsyncOperation(
                            TabletUiHelper.tr(context, "正在恢复启动前存档...", "正在恢復啟動前存檔...", "Restoring pre-launch save..."),
                            new ExtraSettingsRepository.ThrowingSupplier<String>() {
                                @Override
                                public String run() throws Exception {
                                    LocalSaveSnapshotManager.Snapshot restored =
                                        new LocalSaveSnapshotManager(context).restoreSnapshot(snapshot.id);
                                    if (restored == null) {
                                        return TabletUiHelper.tr(context, "恢复失败：快照不存在", "恢復失敗：快照不存在", "Restore failed: snapshot missing");
                                    }
                                    return TabletUiHelper.tr(context, "已恢复到启动前存档", "已恢復到啟動前存檔", "Pre-launch save restored");
                                }
                            }
                        );
                    }
                }
            )
            .setNeutralButton(
                TabletUiHelper.tr(context, "查看诊断", "檢視診斷", "Diagnostics"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        runAndShowDiagnosticsDialog(context, actions, warning);
                    }
                }
            )
            .setNegativeButton(TabletUiHelper.tr(context, "忽略", "忽略", "Ignore"), null)
            .setCancelable(false);
        showDialogSafely(context, rollbackBuilder);
    }

    private static LocalSaveSnapshotManager.Snapshot latestBeforeLaunchSnapshot(Context context) {
        try {
            List<LocalSaveSnapshotManager.Snapshot> snapshots =
                new LocalSaveSnapshotManager(context).listSnapshots();
            if (snapshots == null) {
                return null;
            }
            LocalSaveSnapshotManager.Snapshot latest = null;
            for (LocalSaveSnapshotManager.Snapshot snapshot : snapshots) {
                if (snapshot == null || TextUtils.isEmpty(snapshot.id)) {
                    continue;
                }
                if (!"before-launch".equals(snapshot.reason)) {
                    continue;
                }
                if (latest == null || snapshot.createdAtMs > latest.createdAtMs) {
                    latest = snapshot;
                }
            }
            return latest;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static CrashReport analyzeLogs(List<String> lines, List<ExtraSettingsRepository.ModEntry> installedMods) {
        List<String> errorLines = new ArrayList<>();
        Map<String, Integer> hitScores = new LinkedHashMap<>();
        Map<String, ExtraSettingsRepository.ModEntry> modByKey = new LinkedHashMap<>();

        if (installedMods != null) {
            for (ExtraSettingsRepository.ModEntry e : installedMods) {
                if (e != null && !TextUtils.isEmpty(e.modId)) {
                    String k = e.modId.trim().toLowerCase(Locale.ROOT);
                    modByKey.put(k, e);
                }
            }
        }

        if (lines != null) {
            for (String raw : lines) {
                if (raw == null) continue;
                String line = raw.trim();
                if (line.isEmpty()) continue;
                String lower = line.toLowerCase(Locale.ROOT);
                boolean isErr = lower.contains("exception")
                    || lower.contains("fatal")
                    || lower.contains("nullreference")
                    || lower.contains("error:")
                    || lower.contains("script error")
                    || lower.contains("shader compilation")
                    || lower.contains("segmentation fault");
                if (isErr && errorLines.size() < 4 && !errorLines.contains(line)) {
                    errorLines.add(line.length() > 180 ? line.substring(0, 180) + "..." : line);
                }
                int weight = isErr ? 4 : (lower.contains("mods/") || lower.contains("mod_") ? 2 : 0);
                if (weight > 0) {
                    for (Map.Entry<String, ExtraSettingsRepository.ModEntry> me : modByKey.entrySet()) {
                        String idKey = me.getKey();
                        if (idKey.length() >= 3 && lower.contains(idKey)) {
                            hitScores.put(idKey, hitScores.getOrDefault(idKey, 0) + weight);
                        }
                    }
                }
            }
        }

        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(hitScores.entrySet());
        sorted.sort(new java.util.Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return Integer.compare(b.getValue(), a.getValue());
            }
        });
        List<ExtraSettingsRepository.ModEntry> suspects = new ArrayList<>();
        for (int i = 0; i < sorted.size() && i < 5; i++) {
            suspects.add(modByKey.get(sorted.get(i).getKey()));
        }
        return new CrashReport(errorLines, suspects);
    }

    /** 点击后立即给出反馈（避免“无反应”错觉），再进入后台诊断。 */
    public static void openDiagnostics(final Activity activity, final ExtraSettingsActions actions) {
        if (activity == null || actions == null) {
            return;
        }
        startDiagnostics(activity, actions, null, null);
    }

    private static void startDiagnostics(
        final Context context,
        final ExtraSettingsActions actions,
        final TextView actionLabel,
        final String launchWarning
    ) {
        if (actionLabel != null) {
            actionLabel.setText(TabletUiHelper.tr(context, "检查中…", "檢查中…", "Checking…"));
            actionLabel.postDelayed(new Runnable() {
                @Override
                public void run() {
                    actionLabel.setText(TabletUiHelper.tr(context, "立即检查", "立即檢查", "Diagnose"));
                }
            }, 2500);
        }
        runAndShowDiagnosticsDialog(context, actions, launchWarning);
    }

    private static void runAndShowDiagnosticsDialog(
        final Context ctx,
        final ExtraSettingsActions actions,
        final String launchWarning
    ) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        // 点击后立即给出进度反馈，避免日志较多时“点了没反应”
        final AlertDialog progress = showProgressDialog(ctx);
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final ExtraSettingsRepository repo = new ExtraSettingsRepository(ctx);
                    List<File> logFiles = RuntimeLogFiles.latest(ctx);
                    List<String> tailLines = readRecentLines(logFiles, 450);
                    List<ExtraSettingsRepository.ModEntry> installed = new ArrayList<>();
                    try {
                        List<ExtraSettingsRepository.ModEntry> tmp = repo.listInstalledModManifests();
                        if (tmp != null) installed = tmp;
                    } catch (Exception ignored) {
                    }
                    final CrashReport report = analyzeLogs(tailLines, installed);
                    final String backupId = findLatestSafeBackupProfileId(repo);

                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissQuietly(progress);
                            showDiagnosticsDialog(ctx, actions, repo, launchWarning, report, backupId);
                        }
                    });
                } catch (final Throwable t) {
                    android.util.Log.e("TabletCrashDiag", "diagnostics failed", t);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissQuietly(progress);
                            showDiagnosticsError(ctx, t);
                        }
                    });
                }
            }
        });
    }

    private static AlertDialog showProgressDialog(Context ctx) {
        if (!isContextAlive(ctx)) {
            return null;
        }
        try {
            return new MaterialAlertDialogBuilder(ctx)
                .setTitle(TabletUiHelper.tr(ctx, "正在扫描日志…", "正在掃描日誌…", "Scanning logs…"))
                .setMessage(TabletUiHelper.tr(
                    ctx,
                    "日志较多时可能需要几秒，请稍候。",
                    "日誌較多時可能需要幾秒，請稍候。",
                    "This may take a few seconds when logs are large."
                ))
                .setCancelable(false)
                .show();
        } catch (Throwable t) {
            android.util.Log.w("TabletCrashDiag", "progress dialog failed", t);
            return null;
        }
    }

    private static void dismissQuietly(AlertDialog dialog) {
        if (dialog == null) {
            return;
        }
        try {
            dialog.dismiss();
        } catch (Throwable ignored) {
        }
    }

    private static void showDiagnosticsError(Context ctx, Throwable t) {
        String detail = t.getClass().getSimpleName();
        if (!TextUtils.isEmpty(t.getMessage())) {
            detail = detail + ": " + t.getMessage();
        }
        AlertDialog.Builder errorBuilder = new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "诊断执行失败", "診斷執行失敗", "Diagnostics failed"))
            .setMessage(detail)
            .setPositiveButton(android.R.string.ok, null);
        showDialogSafely(ctx, errorBuilder);
    }

    private static void showDiagnosticsDialog(
        final Context ctx,
        final ExtraSettingsActions actions,
        final ExtraSettingsRepository repo,
        String launchWarning,
        CrashReport report,
        final String backupProfileId
    ) {
        StringBuilder msg = new StringBuilder();
        if (!TextUtils.isEmpty(launchWarning)) {
            msg.append("⚠️ ").append(launchWarning.trim()).append("\n\n");
        }
        if (report.suspectedMods.isEmpty()) {
            msg.append(TabletUiHelper.tr(ctx, "🔍 疑似相关 MOD：日志中未点名具体 MOD ID。", "🔍 疑似相關 MOD：日誌中未點名具體 MOD ID。", "🔍 Suspected Mods: None explicitly named in logs.\n"));
        } else {
            msg.append(TabletUiHelper.tr(ctx, "🔍 日志中高频出现的疑似 MOD：\n", "🔍 日誌中高頻出現的疑似 MOD：\n", "🔍 Suspected Mods from logs:\n"));
            for (ExtraSettingsRepository.ModEntry e : report.suspectedMods) {
                String name = !TextUtils.isEmpty(e.displayName) ? e.displayName : e.modId;
                msg.append("• ").append(name).append(" (").append(e.modId).append(")\n");
            }
        }
        msg.append("\n");
        if (report.errorLines.isEmpty()) {
            msg.append(TabletUiHelper.tr(ctx, "📄 最近运行日志未发现明显 Exception / Fatal 关键词。", "📄 最近執行日誌未發現明顯異常關鍵字。", "📄 No explicit Exception/Fatal lines in latest logs."));
        } else {
            msg.append(TabletUiHelper.tr(ctx, "📄 关键报错摘录：\n", "📄 關鍵報錯摘錄：\n", "📄 Recent error excerpts:\n"));
            for (String err : report.errorLines) {
                msg.append("› ").append(err).append("\n");
            }
        }
        String joinedErr = TextUtils.join("\n", report.errorLines).toLowerCase(Locale.ROOT);
        if (joinedErr.contains("/proc/self/mem") || joinedErr.contains("monomod_android_patch_code") || joinedErr.contains("permission denied")) {
            msg.append("\n\n").append(TabletUiHelper.tr(
                ctx,
                "💡 检测到补丁写入受限（/proc/self/mem）：部分系统安全策略会拦截 Harmony 动态补丁，可尝试关闭部分重度 Patch 类 MOD 或切换兼容包版本。",
                "💡 偵測到補丁寫入受限（/proc/self/mem）。",
                "💡 Harmony patch write restriction detected (/proc/self/mem)."
            ));
        }
        String perfText = TabletLaunchFastPath.formatSummaryText(ctx);
        if (!TextUtils.isEmpty(perfText)) {
            msg.append("\n\n⏱ ").append(perfText);
        }
        String dcSummary = readDesktopCompatSummary(ctx);
        if (!TextUtils.isEmpty(dcSummary)) {
            msg.append("\n\n🧩 ").append(dcSummary);
        }

        AlertDialog.Builder b = new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "启动诊断与安全模式", "啟動診斷與安全模式", "Crash Diagnostics & Safe Mode"))
            .setMessage(msg.toString().trim())
            .setNegativeButton(android.R.string.ok, null)
            .setPositiveButton(TabletUiHelper.tr(ctx, "安全模式启动（仅留前置库）", "安全模式啟動（僅留前置庫）", "Safe Mode Launch"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    launchInSafeMode(ctx, actions, repo);
                }
            });
        if (!TextUtils.isEmpty(backupProfileId)) {
            b.setNeutralButton(TabletUiHelper.tr(ctx, "恢复安全模式前备份", "還原安全模式前備份", "Restore Pre-Safe Backup"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    actions.runAsyncOperation(
                        TabletUiHelper.tr(ctx, "正在恢复安全模式前的 MOD 方案...", "正在還原安全模式前的 MOD 方案...", "Restoring backup profile..."),
                        new ExtraSettingsRepository.ThrowingSupplier<String>() {
                            @Override
                            public String run() throws Exception {
                                repo.applyModProfile(backupProfileId);
                                return TabletUiHelper.tr(ctx, "已恢复进入安全模式前的 MOD 启用配置", "已還原進入安全模式前的 MOD 啟用配置", "Restored pre-safe-mode mod profile");
                            }
                        }
                    );
                }
            });
        }
        showDialogSafely(ctx, b);
    }

    private static void launchInSafeMode(final Context ctx, final ExtraSettingsActions actions, final ExtraSettingsRepository repo) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    repo.createModProfileFromCurrent(SAFE_MODE_BACKUP_PREFIX);
                    List<ExtraSettingsRepository.ModEntry> allMods = repo.listInstalledModManifests();
                    List<ExtraSettingsRepository.ModEntry> disableTargets = new ArrayList<>();
                    if (allMods != null) {
                        for (ExtraSettingsRepository.ModEntry e : allMods) {
                            if (e == null) continue;
                            boolean keep = "core".equalsIgnoreCase(e.category) || "library".equalsIgnoreCase(e.category);
                            if (!keep) {
                                disableTargets.add(e);
                            }
                        }
                    }
                    repo.setModsEnabled(disableTargets, false);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            actions.showMessage(TabletUiHelper.tr(
                                ctx,
                                "已保存“安全模式前备份”方案并禁用内容 MOD，正在启动游戏...",
                                "已儲存備份方案並停用內容 MOD，正在啟動遊戲...",
                                "Saved backup profile & disabled content mods. Launching..."
                            ));
                            actions.launchGame();
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            actions.showError(e);
                        }
                    });
                }
            }
        });
    }

    private static String findLatestSafeBackupProfileId(ExtraSettingsRepository repo) {
        try {
            ExtraSettingsRepository.ModProfileState state = repo.loadModProfileState();
            if (state != null && state.profiles != null) {
                for (int i = state.profiles.size() - 1; i >= 0; i--) {
                    ExtraSettingsRepository.ModProfile p = state.profiles.get(i);
                    if (p != null && p.name != null && p.name.startsWith(SAFE_MODE_BACKUP_PREFIX)) {
                        return p.id;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String readDesktopCompatSummary(Context ctx) {
        if (ctx == null) {
            return "";
        }
        try {
            File f = new File(ctx.getFilesDir(), "logs/desktop-compat.log");
            if (!f.isFile() || f.length() <= 0L) {
                return "";
            }
            List<String> lines = readTailLines(f, 120);
            List<String> hits = new ArrayList<>();
            String bootstrapLine = "";
            for (String line : lines) {
                if (line.contains("[Bootstrap] ACTIVE")) {
                    bootstrapLine = line;
                }
                if (line.contains("[AsmMiss]") || line.contains("[DllImportMiss]") || line.contains("Mapped '")) {
                    hits.add(line.length() > 140 ? line.substring(0, 140) + "..." : line);
                    if (hits.size() >= 5) {
                        continue;
                    }
                }
            }
            if (!TextUtils.isEmpty(bootstrapLine)) {
                hits.add(0, bootstrapLine);
            }
            if (hits.isEmpty()) {
                return "";
            }
            return "底层兼容垫片状态：\n• " + TextUtils.join("\n• ", hits);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static List<String> readRecentLines(List<File> files, int maxLines) {
        List<String> collected = new ArrayList<>();
        if (files == null || files.isEmpty()) {
            return collected;
        }
        int perFileCap = Math.max(120, maxLines / Math.max(1, Math.min(files.size(), 3)));
        for (int fIdx = 0; fIdx < files.size() && fIdx < 3; fIdx++) {
            File f = files.get(fIdx);
            if (f == null || !f.isFile() || f.length() <= 0) continue;
            collected.addAll(readTailLines(f, perFileCap));
        }
        return collected;
    }

    /** 只读取文件末尾一段，避免大日志（几十 MB）整文件遍历导致诊断长时间无响应。 */
    private static List<String> readTailLines(File file, int maxLines) {
        final int maxBytes = 768 * 1024;
        List<String> lines = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            long start = Math.max(0L, len - maxBytes);
            int size = (int) (len - start);
            if (size <= 0) {
                return lines;
            }
            raf.seek(start);
            byte[] buf = new byte[size];
            raf.readFully(buf);
            String text = new String(buf, StandardCharsets.UTF_8);
            String[] parts = text.split("\n");
            int from = Math.max(0, parts.length - maxLines);
            for (int i = from; i < parts.length; i++) {
                String line = parts[i];
                if (line.endsWith("\r")) {
                    line = line.substring(0, line.length() - 1);
                }
                // 起始位置落在行中间时，首个残行丢弃
                if (i == from && start > 0) {
                    continue;
                }
                lines.add(line);
            }
        } catch (Exception ignored) {
        }
        return lines;
    }
}
