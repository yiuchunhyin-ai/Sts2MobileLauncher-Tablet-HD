package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * MOD 启动前静态兼容性预检 & 依赖拓扑排序引擎（P0）：
 * 1) Kahn 拓扑排序自动把前置库（如 STS2-RitsuLib、BaseLib-StS2 等）排在依赖方之前；
 * 2) 检测缺失前置、循环依赖、重复 modId 多份启用、声明 DLL/PCK 缺失、PC 原生二进制风险；
 * 3) 检测是否处于 offline-bootstrap 通用回退引导包状态；
 * 4) 异步执行 + 轻量 Material 弹窗提供「自动补全前置并继续 / 禁用问题项 / 忽略并启动」。
 */
public final class TabletModPreflightHelper {
    private static final String TAG = "Sts2ModPreflight";
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sts2-mod-preflight");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onComplete(PreflightReport report);
    }

    public static final class PreflightReport {
        public final List<ExtraSettingsRepository.ModEntry> sortedEnabledMods;
        public final Map<String, List<String>> missingDeps;          // modId -> missing depIds
        public final Map<String, ExtraSettingsRepository.ModEntry> installedDisabledDeps; // depIdLower -> entry
        public final List<String> circularDeps;
        public final Map<String, List<String>> duplicateModIds;      // modId -> relativePaths
        public final List<String> incompleteMods;                    // displayName (reason)
        public final List<String> pcNativeWarnings;                  // displayName (file)
        public final boolean offlineBootstrapFallback;

        public PreflightReport(
            List<ExtraSettingsRepository.ModEntry> sortedEnabledMods,
            Map<String, List<String>> missingDeps,
            Map<String, ExtraSettingsRepository.ModEntry> installedDisabledDeps,
            List<String> circularDeps,
            Map<String, List<String>> duplicateModIds,
            List<String> incompleteMods,
            List<String> pcNativeWarnings,
            boolean offlineBootstrapFallback
        ) {
            this.sortedEnabledMods = sortedEnabledMods != null ? sortedEnabledMods : new ArrayList<>();
            this.missingDeps = missingDeps != null ? missingDeps : new LinkedHashMap<>();
            this.installedDisabledDeps = installedDisabledDeps != null ? installedDisabledDeps : new LinkedHashMap<>();
            this.circularDeps = circularDeps != null ? circularDeps : new ArrayList<>();
            this.duplicateModIds = duplicateModIds != null ? duplicateModIds : new LinkedHashMap<>();
            this.incompleteMods = incompleteMods != null ? incompleteMods : new ArrayList<>();
            this.pcNativeWarnings = pcNativeWarnings != null ? pcNativeWarnings : new ArrayList<>();
            this.offlineBootstrapFallback = offlineBootstrapFallback;
        }

        public boolean hasFatalIssues() {
            return !duplicateModIds.isEmpty() || !incompleteMods.isEmpty() || !circularDeps.isEmpty();
        }

        public boolean hasAnyIssue() {
            return hasFatalIssues() || !missingDeps.isEmpty() || !pcNativeWarnings.isEmpty() || offlineBootstrapFallback;
        }

        public int totalIssueCount() {
            return missingDeps.size() + circularDeps.size() + duplicateModIds.size()
                + incompleteMods.size() + pcNativeWarnings.size() + (offlineBootstrapFallback ? 1 : 0);
        }
    }

    private TabletModPreflightHelper() {
    }

    public static void analyzeCurrentAsync(final Context ctx, final Callback callback) {
        if (ctx == null || callback == null) {
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        EXEC.execute(new Runnable() {
            @Override
            public void run() {
                PreflightReport report;
                try {
                    report = analyzeCurrent(appCtx);
                } catch (Throwable t) {
                    Log.w(TAG, "analyzeCurrent failed", t);
                    report = new PreflightReport(null, null, null, null, null, null, null, false);
                }
                final PreflightReport finalReport = report;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onComplete(finalReport);
                    }
                });
            }
        });
    }

    public static PreflightReport analyzeCurrent(Context ctx) {
        ExtraSettingsRepository repo = new ExtraSettingsRepository(ctx);
        JSONObject settings = repo.loadSettingsJson();
        if (settings == null || !repo.isModLoadingEnabled(settings)) {
            return new PreflightReport(null, null, null, null, null, null, null, isOfflineBootstrapSelected(ctx));
        }
        List<ExtraSettingsRepository.ModEntry> allMods = repo.listInstalledModManifests();
        if (allMods == null || allMods.isEmpty()) {
            return new PreflightReport(null, null, null, null, null, null, null, isOfflineBootstrapSelected(ctx));
        }
        List<ExtraSettingsRepository.ModEntry> enabledMods = new ArrayList<>();
        for (ExtraSettingsRepository.ModEntry e : allMods) {
            if (e != null && !TextUtils.isEmpty(e.modId) && !repo.isModDisabled(settings, e)) {
                enabledMods.add(e);
            }
        }
        return analyze(allMods, enabledMods, isOfflineBootstrapSelected(ctx));
    }

    /** 核心纯逻辑分析（便于单测与复用）。 */
    public static PreflightReport analyze(
        List<ExtraSettingsRepository.ModEntry> allMods,
        List<ExtraSettingsRepository.ModEntry> enabledMods,
        boolean offlineBootstrapFallback
    ) {
        Map<String, List<ExtraSettingsRepository.ModEntry>> allById = new HashMap<>();
        if (allMods != null) {
            for (ExtraSettingsRepository.ModEntry e : allMods) {
                if (e == null || TextUtils.isEmpty(e.modId)) {
                    continue;
                }
                String k = norm(e.modId);
                List<ExtraSettingsRepository.ModEntry> list = allById.get(k);
                if (list == null) {
                    list = new ArrayList<>();
                    allById.put(k, list);
                }
                list.add(e);
            }
        }

        // 1. 重复启用 modId 检测
        Map<String, List<ExtraSettingsRepository.ModEntry>> enabledById = new LinkedHashMap<>();
        List<ExtraSettingsRepository.ModEntry> uniqueEnabled = new ArrayList<>();
        if (enabledMods != null) {
            for (ExtraSettingsRepository.ModEntry e : enabledMods) {
                if (e == null || TextUtils.isEmpty(e.modId)) {
                    continue;
                }
                String k = norm(e.modId);
                List<ExtraSettingsRepository.ModEntry> list = enabledById.get(k);
                if (list == null) {
                    list = new ArrayList<>();
                    enabledById.put(k, list);
                    uniqueEnabled.add(e);
                }
                list.add(e);
            }
        }
        Map<String, List<String>> duplicates = new LinkedHashMap<>();
        for (Map.Entry<String, List<ExtraSettingsRepository.ModEntry>> en : enabledById.entrySet()) {
            if (en.getValue().size() > 1) {
                List<String> paths = new ArrayList<>();
                String labelId = en.getValue().get(0).modId;
                for (ExtraSettingsRepository.ModEntry dup : en.getValue()) {
                    paths.add(!TextUtils.isEmpty(dup.relativePath) ? dup.relativePath : labelId);
                }
                duplicates.put(labelId, paths);
            }
        }

        // 2. 缺失前置 / 未启用前置 / 残缺包 / PC 原生二进制风险
        Map<String, List<String>> missingDeps = new LinkedHashMap<>();
        Map<String, ExtraSettingsRepository.ModEntry> disabledDeps = new LinkedHashMap<>();
        List<String> incomplete = new ArrayList<>();
        List<String> pcNative = new ArrayList<>();

        for (ExtraSettingsRepository.ModEntry e : uniqueEnabled) {
            String title = displayTitle(e);
            if (e.declaredHasDll && !e.hasDll) {
                incomplete.add(title + "（缺少声明的 DLL）");
            }
            if (e.declaredHasPck && !e.hasPck) {
                incomplete.add(title + "（缺少声明的 PCK）");
            }
            if (e.manifestFile != null) {
                String risk = scanDirectoryForPcNativeRisk(e.manifestFile.getParentFile());
                if (!TextUtils.isEmpty(risk)) {
                    pcNative.add(title + "（" + risk + "）");
                }
            }
            if (e.dependencies != null && !e.dependencies.isEmpty()) {
                List<String> missingForMod = new ArrayList<>();
                for (ExtraSettingsRepository.ModDependency dep : e.dependencies) {
                    if (dep == null || TextUtils.isEmpty(dep.id)) {
                        continue;
                    }
                    String dk = norm(dep.id);
                    if (!enabledById.containsKey(dk)) {
                        missingForMod.add(dep.id.trim());
                        List<ExtraSettingsRepository.ModEntry> installed = allById.get(dk);
                        if (installed != null && !installed.isEmpty() && !disabledDeps.containsKey(dk)) {
                            disabledDeps.put(dk, installed.get(0));
                        }
                    }
                }
                if (!missingForMod.isEmpty()) {
                    missingDeps.put(e.modId, missingForMod);
                }
            }
        }

        // 3. Kahn 拓扑排序 + 循环依赖识别
        List<String> cycles = new ArrayList<>();
        List<ExtraSettingsRepository.ModEntry> sorted = topoSort(uniqueEnabled, enabledById, cycles);

        return new PreflightReport(sorted, missingDeps, disabledDeps, cycles, duplicates, incomplete, pcNative, offlineBootstrapFallback);
    }

    private static List<ExtraSettingsRepository.ModEntry> topoSort(
        List<ExtraSettingsRepository.ModEntry> uniqueEnabled,
        Map<String, List<ExtraSettingsRepository.ModEntry>> enabledById,
        List<String> outCycles
    ) {
        Map<String, ExtraSettingsRepository.ModEntry> nodeMap = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, Set<String>> dependents = new HashMap<>();

        for (ExtraSettingsRepository.ModEntry e : uniqueEnabled) {
            String k = norm(e.modId);
            nodeMap.put(k, e);
            inDegree.put(k, 0);
            dependents.put(k, new LinkedHashSet<String>());
        }

        for (ExtraSettingsRepository.ModEntry e : uniqueEnabled) {
            String k = norm(e.modId);
            if (e.dependencies == null) {
                continue;
            }
            Set<String> seenDeps = new HashSet<>();
            for (ExtraSettingsRepository.ModDependency dep : e.dependencies) {
                if (dep == null || TextUtils.isEmpty(dep.id)) {
                    continue;
                }
                String dk = norm(dep.id);
                if (dk.equals(k) || !enabledById.containsKey(dk) || !seenDeps.add(dk)) {
                    continue;
                }
                if (dependents.get(dk).add(k)) {
                    inDegree.put(k, inDegree.get(k) + 1);
                }
            }
        }

        List<String> ready = new ArrayList<>();
        for (Map.Entry<String, Integer> en : inDegree.entrySet()) {
            if (en.getValue() == 0) {
                ready.add(en.getKey());
            }
        }
        // 同入度优先级：已知前置库 > 普通模组，再按名称稳定排序
        Comparator<String> cmp = (a, b) -> {
            int pa = isLikelyBaseLib(nodeMap.get(a)) ? 0 : 1;
            int pb = isLikelyBaseLib(nodeMap.get(b)) ? 0 : 1;
            if (pa != pb) {
                return Integer.compare(pa, pb);
            }
            return a.compareTo(b);
        };
        Collections.sort(ready, cmp);

        Deque<String> queue = new ArrayDeque<>(ready);
        List<ExtraSettingsRepository.ModEntry> result = new ArrayList<>(uniqueEnabled.size());
        Set<String> visited = new HashSet<>();

        while (!queue.isEmpty()) {
            String cur = queue.pollFirst();
            if (!visited.add(cur)) {
                continue;
            }
            result.add(nodeMap.get(cur));
            Set<String> nexts = dependents.get(cur);
            if (nexts != null) {
                List<String> newlyReady = new ArrayList<>();
                for (String nxt : nexts) {
                    int deg = inDegree.get(nxt) - 1;
                    inDegree.put(nxt, deg);
                    if (deg == 0) {
                        newlyReady.add(nxt);
                    }
                }
                if (!newlyReady.isEmpty()) {
                    Collections.sort(newlyReady, cmp);
                    for (String nr : newlyReady) {
                        queue.addLast(nr);
                    }
                }
            }
        }

        if (result.size() < uniqueEnabled.size()) {
            for (ExtraSettingsRepository.ModEntry e : uniqueEnabled) {
                String k = norm(e.modId);
                if (!visited.contains(k)) {
                    outCycles.add(displayTitle(e));
                    result.add(e);
                }
            }
        }
        return result;
    }

    private static boolean isLikelyBaseLib(ExtraSettingsRepository.ModEntry e) {
        if (e == null) {
            return false;
        }
        String s = (safe(e.modId) + " " + safe(e.displayName)).toLowerCase(Locale.ROOT);
        return s.contains("baselib") || s.contains("ritsulib") || s.contains("modlib")
            || s.contains("harmony") || s.contains("corelib") || s.contains("framework");
    }

    private static String scanDirectoryForPcNativeRisk(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return "";
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return "";
        }
        for (File f : files) {
            if (f == null) {
                continue;
            }
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) {
                if (lower.equals("win-x64") || lower.equals("win-x86") || lower.equals("osx-x64") || lower.equals("linux-x64")) {
                    return "含桌面原生目录 " + f.getName();
                }
            } else {
                if (lower.endsWith(".exe") || lower.endsWith(".dylib")) {
                    return "含桌面可执行/库 " + f.getName();
                }
            }
        }
        return "";
    }

    private static boolean isOfflineBootstrapSelected(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), "launcher/selected_compat_pack.json");
            if (!f.isFile() || f.length() <= 0L || f.length() > 64 * 1024L) {
                return false;
            }
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream fis = new FileInputStream(f)) {
                int n = fis.read(buf);
                if (n <= 0) {
                    return false;
                }
                String text = new String(buf, 0, n, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                return text.contains("offline-bootstrap") || text.contains("offline-any");
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 在启动前或切换方案后展示预检结果；有可自动修复项时提供一键修复。 */
    public static void showPreflightDialog(
        final Activity activity,
        final PreflightReport report,
        final Runnable onAfterFix,
        final Runnable onProceedAnyway
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || report == null) {
            if (onProceedAnyway != null) {
                onProceedAnyway.run();
            }
            return;
        }
        if (!report.hasAnyIssue()) {
            new MaterialAlertDialogBuilder(activity)
                .setTitle(TabletUiHelper.tr(activity, "MOD 兼容性预检通过", "MOD 相容性預檢通過", "MOD Preflight Passed"))
                .setMessage(TabletUiHelper.tr(
                    activity,
                    "已检查 " + report.sortedEnabledMods.size() + " 个启用 MOD：未发现缺失前置、重复 ID、残缺包或桌面原生库冲突。",
                    "已檢查 " + report.sortedEnabledMods.size() + " 個啟用 MOD：未發現缺失前置、重複 ID、殘缺包或桌面原生庫衝突。",
                    "Checked " + report.sortedEnabledMods.size() + " enabled MODs: no dependency or conflict issues found."
                ))
                .setPositiveButton(TabletUiHelper.tr(activity, "知道了", "知道了", "OK"), null)
                .show();
            return;
        }

        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = ExtraSettingsUi.vertical(activity);
        int pad = ExtraSettingsUi.dp(activity, 18);
        body.setPadding(pad, ExtraSettingsUi.dp(activity, 8), pad, ExtraSettingsUi.dp(activity, 8));
        scroll.addView(body);

        if (report.offlineBootstrapFallback) {
            addSection(activity, body, "⚠ 通用离线引导模式",
                "当前游戏本体未命中精确兼容包，正在使用 offline-bootstrap 反射回退模式。部分依赖特定内部 API 的 MOD 可能无法生效。",
                Color.rgb(217, 138, 43));
        }
        if (!report.duplicateModIds.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, List<String>> e : report.duplicateModIds.entrySet()) {
                sb.append("• ").append(e.getKey()).append(" → ").append(TextUtils.join(" , ", e.getValue())).append("\n");
            }
            addSection(activity, body, "✖ 重复启用的 MOD ID（可能导致冲突崩溃）", sb.toString().trim(), Color.rgb(214, 79, 79));
        }
        if (!report.incompleteMods.isEmpty()) {
            addSection(activity, body, "✖ 残缺 MOD 包", "• " + TextUtils.join("\n• ", report.incompleteMods), Color.rgb(214, 79, 79));
        }
        if (!report.circularDeps.isEmpty()) {
            addSection(activity, body, "⚠ 疑似循环依赖", TextUtils.join(" ↔ ", report.circularDeps), Color.rgb(217, 138, 43));
        }
        if (!report.missingDeps.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, List<String>> e : report.missingDeps.entrySet()) {
                sb.append("• ").append(e.getKey()).append(" 缺少：").append(TextUtils.join(", ", e.getValue())).append("\n");
            }
            addSection(activity, body, "⚠ 缺失前置依赖", sb.toString().trim(), Color.rgb(217, 138, 43));
        }
        if (!report.pcNativeWarnings.isEmpty()) {
            addSection(activity, body, "ℹ 含桌面原生文件（Android 可能不兼容）", "• " + TextUtils.join("\n• ", report.pcNativeWarnings), ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        }

        AlertDialog.Builder builder = new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(
                activity,
                "MOD 兼容性预检（发现 " + report.totalIssueCount() + " 项）",
                "MOD 相容性預檢（發現 " + report.totalIssueCount() + " 項）",
                "MOD Preflight (" + report.totalIssueCount() + " issues)"
            ))
            .setView(scroll);

        if (!report.installedDisabledDeps.isEmpty()) {
            final List<ExtraSettingsRepository.ModEntry> toEnable = new ArrayList<>(report.installedDisabledDeps.values());
            builder.setPositiveButton(
                TabletUiHelper.tr(activity, "启用已装前置 (" + toEnable.size() + ")", "啟用已裝前置 (" + toEnable.size() + ")", "Enable Deps (" + toEnable.size() + ")"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            new ExtraSettingsRepository(activity).setModsEnabled(toEnable, true);
                        } catch (Throwable ignored) {
                        }
                        if (onAfterFix != null) {
                            onAfterFix.run();
                        }
                        if (onProceedAnyway != null) {
                            onProceedAnyway.run();
                        }
                    }
                }
            );
        } else {
            builder.setPositiveButton(
                onProceedAnyway != null
                    ? TabletUiHelper.tr(activity, "忽略并继续", "忽略並繼續", "Proceed")
                    : TabletUiHelper.tr(activity, "知道了", "知道了", "OK"),
                onProceedAnyway != null ? (d, w) -> onProceedAnyway.run() : null
            );
        }
        if (onProceedAnyway != null && !report.installedDisabledDeps.isEmpty()) {
            builder.setNeutralButton(
                TabletUiHelper.tr(activity, "忽略并继续", "忽略並繼續", "Ignore"),
                (d, w) -> onProceedAnyway.run()
            );
        }
        builder.setNegativeButton(TabletUiHelper.tr(activity, "取消", "取消", "Cancel"), null);
        try {
            builder.show();
        } catch (Throwable t) {
            Log.w(TAG, "showPreflightDialog failed", t);
        }
    }

    private static void addSection(Context ctx, LinearLayout parent, String title, String body, int titleColor) {
        TextView tvTitle = ExtraSettingsUi.text(ctx, title, 13.5f, titleColor, Typeface.BOLD);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = ExtraSettingsUi.dp(ctx, 10);
        parent.addView(tvTitle, tLp);
        TextView tvBody = ExtraSettingsUi.text(ctx, body, 12.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.NORMAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = ExtraSettingsUi.dp(ctx, 4);
        parent.addView(tvBody, bLp);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String displayTitle(ExtraSettingsRepository.ModEntry e) {
        if (e == null) {
            return "Unknown";
        }
        return !TextUtils.isEmpty(e.displayName) ? e.displayName.trim() : safe(e.modId);
    }
}
