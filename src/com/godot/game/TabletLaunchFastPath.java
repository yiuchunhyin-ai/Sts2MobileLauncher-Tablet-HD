package com.godot.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 启动准备管线指纹短路 + 分阶段耗时埋点（P0）：
 * 1) 按 APK versionCode + 目录 mtime/数量 + 无 pending journal 判断是否跳过重复的全量校验；
 * 2) 若上次启动异常退出（dirty）、用户点击「强制校验运行库」或任何哨兵文件缺失，立即回退完整流程；
 * 3) 记录 prepareForLaunch / compat / mods / bcl / first_frame 各阶段耗时并落盘 launcher/last_launch_perf.json。
 */
public final class TabletLaunchFastPath {
    private static final String TAG = "Sts2LaunchFast";
    private static final String PREFS = "tablet_launch_fast_path";
    private static final String KEY_COMPAT_VER = "compat_verified_version_code";
    private static final String KEY_MODS_SIG = "mods_verified_sig";
    private static final String KEY_DIRTY = "last_launch_dirty";
    private static final String KEY_FORCE_FULL = "force_full_next";
    private static final String PERF_FILE = "launcher/last_launch_perf.json";

    private static final Object LOCK = new Object();
    private static final LinkedHashMap<String, Long> STAGE_START_MS = new LinkedHashMap<>();
    private static final LinkedHashMap<String, Long> STAGE_ELAPSED_MS = new LinkedHashMap<>();
    private static final LinkedHashMap<String, Boolean> FAST_HITS = new LinkedHashMap<>();
    private static volatile long launchBeginElapsedMs = 0L;

    public static final class PerfSummary {
        public final long totalFirstFrameMs;
        public final String dismissReason;
        public final long savedAtMs;
        public final Map<String, Long> stagesMs;
        public final Map<String, Boolean> fastHits;

        PerfSummary(long totalFirstFrameMs, String dismissReason, long savedAtMs,
                    Map<String, Long> stagesMs, Map<String, Boolean> fastHits) {
            this.totalFirstFrameMs = totalFirstFrameMs;
            this.dismissReason = dismissReason == null ? "" : dismissReason;
            this.savedAtMs = savedAtMs;
            this.stagesMs = stagesMs;
            this.fastHits = fastHits;
        }
    }

    private TabletLaunchFastPath() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static long currentVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                return pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    /** 每次 prepareForLaunch 开始时调用，重置内存计时、确保 STS2DesktopCompat.dll 就绪，并检查是否需要强制全量校验。 */
    public static void beginLaunchPrepare(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        synchronized (LOCK) {
            launchBeginElapsedMs = now;
            STAGE_START_MS.clear();
            STAGE_ELAPSED_MS.clear();
            FAST_HITS.clear();
        }
        if (ctx != null) {
            ensureDesktopCompatDllStaged(ctx);
            try {
                SharedPreferences sp = prefs(ctx);
                if (sp.getBoolean(KEY_FORCE_FULL, false) || sp.getBoolean(KEY_DIRTY, false)) {
                    sp.edit()
                        .remove(KEY_COMPAT_VER)
                        .remove(KEY_MODS_SIG)
                        .putBoolean(KEY_FORCE_FULL, false)
                        .apply();
                    Log.i(TAG, "Fast-path fingerprints cleared due to previous dirty launch or manual force check.");
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 确保 assets/dotnet_bcl/STS2DesktopCompat.dll 已同步到 Mono publish 目录：
     * 由于基线 copyBclAssembliesIfNeeded() 按上游 versionCode=117 缓存，覆盖升级时可能跳过新增 BCL 文件，
     * 这里按 APK versionCode + 文件大小快速兜底同步（命中后 <1ms）。
     */
    public static void ensureDesktopCompatDllStaged(Context ctx) {
        if (ctx == null) {
            return;
        }
        final String assetName = "dotnet_bcl/STS2DesktopCompat.dll";
        final String keyVer = "desktop_compat_staged_ver";
        try {
            long curVer = currentVersionCode(ctx);
            File publishDir = new File(ctx.getFilesDir(), ".godot/mono/publish/arm64");
            File dest = new File(publishDir, "STS2DesktopCompat.dll");
            SharedPreferences sp = prefs(ctx);
            if (curVer > 0L && sp.getLong(keyVer, -1L) == curVer && dest.isFile() && dest.length() > 1024L) {
                return;
            }
            if (!publishDir.exists() && !publishDir.mkdirs()) {
                return;
            }
            File tmp = new File(publishDir, "STS2DesktopCompat.dll.tmp");
            try (java.io.InputStream in = ctx.getAssets().open(assetName);
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                out.flush();
            }
            if (dest.exists()) {
                dest.delete();
            }
            if (tmp.renameTo(dest) && curVer > 0L) {
                sp.edit().putLong(keyVer, curVer).apply();
                Log.i(TAG, "Staged STS2DesktopCompat.dll (" + dest.length() + " bytes) for ver=" + curVer);
            }
        } catch (Throwable t) {
            Log.w(TAG, "ensureDesktopCompatDllStaged skipped: " + t.getMessage());
        }
    }

    public static void markLaunchStarted(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit().putBoolean(KEY_DIRTY, true).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void markLaunchCleanReady(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit().putBoolean(KEY_DIRTY, false).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void invalidateAll(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit()
                .remove(KEY_COMPAT_VER)
                .remove(KEY_MODS_SIG)
                .putBoolean(KEY_FORCE_FULL, true)
                .apply();
            Log.i(TAG, "Fast-path cache invalidated by user request.");
        } catch (Throwable ignored) {
        }
    }

    /**
     * 判断是否可跳过 refreshBundledCompatPacksIfNeeded() 的压缩包解压与全量校验：
     * 仅当 APK versionCode 未变、compat_packs 目录存在且含 compat_manifest.json 哨兵时命中。
     */
    public static boolean canSkipCompatRefresh(Context ctx) {
        if (ctx == null) {
            return false;
        }
        try {
            SharedPreferences sp = prefs(ctx);
            if (sp.getBoolean(KEY_FORCE_FULL, false) || sp.getBoolean(KEY_DIRTY, false)) {
                recordFastHit("compat_refresh", false);
                return false;
            }
            long curVer = currentVersionCode(ctx);
            if (curVer <= 0L) {
                recordFastHit("compat_refresh", false);
                return false;
            }
            long savedVer = sp.getLong(KEY_COMPAT_VER, -1L);
            if (savedVer != curVer) {
                recordFastHit("compat_refresh", false);
                return false;
            }
            File compatRoot = new File(ctx.getFilesDir(), "compat_packs");
            File[] children = compatRoot.listFiles();
            if (!compatRoot.isDirectory() || children == null || children.length == 0) {
                recordFastHit("compat_refresh", false);
                return false;
            }
            boolean hasManifest = false;
            for (File c : children) {
                if (c != null && c.isDirectory() && new File(c, "compat_manifest.json").isFile()) {
                    hasManifest = true;
                    break;
                }
            }
            recordFastHit("compat_refresh", hasManifest);
            if (hasManifest) {
                Log.i(TAG, "Skipped bundled compat pack refresh (cache hit ver=" + curVer + ")");
            }
            return hasManifest;
        } catch (Throwable t) {
            recordFastHit("compat_refresh", false);
            return false;
        }
    }

    public static void markCompatRefreshCompleted(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            long curVer = currentVersionCode(ctx);
            if (curVer > 0L) {
                prefs(ctx).edit().putLong(KEY_COMPAT_VER, curVer).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 判断是否可跳过 prepareModsForLaunch() 中的 ModInstallStore.recover() 扫描：
     * 条件：上次成功签名未变（modsRoot 绝对路径 + mtime + 一级条目数）、无未完成事务 journal、且非脏启动。
     */
    public static boolean canSkipMaintainMods(Context ctx, File modsRoot) {
        if (ctx == null || modsRoot == null || !modsRoot.isDirectory()) {
            recordFastHit("maintain_mods", false);
            return false;
        }
        try {
            SharedPreferences sp = prefs(ctx);
            if (sp.getBoolean(KEY_FORCE_FULL, false) || sp.getBoolean(KEY_DIRTY, false)) {
                recordFastHit("maintain_mods", false);
                return false;
            }
            if (hasPendingModJournal(ctx, modsRoot)) {
                recordFastHit("maintain_mods", false);
                return false;
            }
            String sig = computeModsDirSignature(modsRoot);
            String saved = sp.getString(KEY_MODS_SIG, "");
            boolean hit = !TextUtils.isEmpty(sig) && sig.equals(saved);
            recordFastHit("maintain_mods", hit);
            if (hit) {
                Log.i(TAG, "Skipped maintainMods recover scan (cache hit)");
            }
            return hit;
        } catch (Throwable t) {
            recordFastHit("maintain_mods", false);
            return false;
        }
    }

    public static void markMaintainModsCompleted(Context ctx, File modsRoot) {
        if (ctx == null || modsRoot == null || !modsRoot.isDirectory()) {
            return;
        }
        try {
            String sig = computeModsDirSignature(modsRoot);
            if (!TextUtils.isEmpty(sig)) {
                prefs(ctx).edit().putString(KEY_MODS_SIG, sig).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 若处于非 debug 模式且为调试符号文件 (.pdb)，可跳过复制以节省 I/O 与存储。 */
    public static boolean shouldSkipAssetCopy(Context ctx, String assetFileName) {
        if (TextUtils.isEmpty(assetFileName)) {
            return false;
        }
        if (assetFileName.endsWith(".pdb") || assetFileName.endsWith(".mdb")) {
            return !TabletPerformanceConfig.isKeepDebugSymbolsEnabled(ctx);
        }
        return false;
    }

    private static boolean hasPendingModJournal(Context ctx, File modsRoot) {
        File filesDir = ctx.getFilesDir();
        if (filesDir != null) {
            File[] candidates = new File[] {
                new File(filesDir, "mod_install_store/journal.json"),
                new File(filesDir, "mod_install_store/pending.json"),
                new File(filesDir, "mod_install_journal"),
                new File(filesDir, "mod-install-store/journal.json")
            };
            for (File f : candidates) {
                if (f.exists()) {
                    if (f.isFile() && f.length() > 0L) {
                        return true;
                    }
                    if (f.isDirectory()) {
                        String[] list = f.list();
                        if (list != null && list.length > 0) {
                            return true;
                        }
                    }
                }
            }
        }
        File localJournal = new File(modsRoot, ".sts2_install_journal");
        return localJournal.exists();
    }

    private static String computeModsDirSignature(File modsRoot) {
        String[] entries = modsRoot.list();
        int count = entries == null ? 0 : entries.length;
        long maxMtime = modsRoot.lastModified();
        long hash = 1125899906842597L;
        if (entries != null) {
            for (String name : entries) {
                if (name == null) {
                    continue;
                }
                hash = 31L * hash + name.hashCode();
                File child = new File(modsRoot, name);
                long m = child.lastModified();
                if (m > maxMtime) {
                    maxMtime = m;
                }
                hash = 31L * hash + (m ^ (m >>> 32));
            }
        }
        return modsRoot.getAbsolutePath() + "|" + count + "|" + maxMtime + "|" + Long.toHexString(hash);
    }

    public static void recordStageStart(String stage) {
        if (TextUtils.isEmpty(stage)) {
            return;
        }
        synchronized (LOCK) {
            STAGE_START_MS.put(stage, SystemClock.elapsedRealtime());
        }
    }

    public static void recordStageEnd(String stage) {
        if (TextUtils.isEmpty(stage)) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        synchronized (LOCK) {
            Long start = STAGE_START_MS.remove(stage);
            if (start != null && now >= start) {
                STAGE_ELAPSED_MS.put(stage, now - start);
            }
        }
    }

    public static void recordStageDuration(String stage, long elapsedMs) {
        if (TextUtils.isEmpty(stage) || elapsedMs < 0L) {
            return;
        }
        synchronized (LOCK) {
            STAGE_ELAPSED_MS.put(stage, elapsedMs);
        }
    }

    public static void recordFastHit(String key, boolean hit) {
        if (TextUtils.isEmpty(key)) {
            return;
        }
        synchronized (LOCK) {
            FAST_HITS.put(key, hit);
        }
    }

    /** 启动遮罩淡出时落盘本次启动各阶段耗时。 */
    public static void flushLaunchPerfJson(Context ctx, long overlayElapsedMs, String dismissReason) {
        if (ctx == null) {
            return;
        }
        try {
            JSONObject root = new JSONObject();
            root.put("savedAtMs", System.currentTimeMillis());
            root.put("firstFrameMs", Math.max(0L, overlayElapsedMs));
            root.put("dismissReason", dismissReason == null ? "" : dismissReason);
            JSONObject stages = new JSONObject();
            JSONObject hits = new JSONObject();
            synchronized (LOCK) {
                if (launchBeginElapsedMs > 0L) {
                    long totalSincePrep = SystemClock.elapsedRealtime() - launchBeginElapsedMs;
                    if (totalSincePrep > 0L && totalSincePrep < 600000L) {
                        root.put("totalFromPrepareMs", totalSincePrep);
                    }
                }
                for (Map.Entry<String, Long> e : STAGE_ELAPSED_MS.entrySet()) {
                    stages.put(e.getKey(), e.getValue());
                }
                for (Map.Entry<String, Boolean> e : FAST_HITS.entrySet()) {
                    hits.put(e.getKey(), e.getValue());
                }
            }
            root.put("stagesMs", stages);
            root.put("fastHits", hits);

            File out = new File(ctx.getFilesDir(), PERF_FILE);
            File parent = out.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            Log.i(TAG, "Saved launch perf: firstFrame=" + overlayElapsedMs + "ms reason=" + dismissReason + " stages=" + stages);
        } catch (Throwable t) {
            Log.w(TAG, "flushLaunchPerfJson failed", t);
        }
    }

    public static PerfSummary readLastLaunchPerf(Context ctx) {
        if (ctx == null) {
            return null;
        }
        File f = new File(ctx.getFilesDir(), PERF_FILE);
        if (!f.isFile()) {
            return null;
        }
        try {
            byte[] data = new byte[(int) Math.min(f.length(), 32 * 1024L)];
            int read;
            try (FileInputStream fis = new FileInputStream(f)) {
                read = fis.read(data);
            }
            if (read <= 0) {
                return null;
            }
            JSONObject root = new JSONObject(new String(data, 0, read, StandardCharsets.UTF_8));
            Map<String, Long> stages = new LinkedHashMap<>();
            JSONObject sObj = root.optJSONObject("stagesMs");
            if (sObj != null) {
                Iterator<String> it = sObj.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    stages.put(k, sObj.optLong(k, 0L));
                }
            }
            Map<String, Boolean> hits = new LinkedHashMap<>();
            JSONObject hObj = root.optJSONObject("fastHits");
            if (hObj != null) {
                Iterator<String> it = hObj.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    hits.put(k, hObj.optBoolean(k, false));
                }
            }
            return new PerfSummary(
                root.optLong("firstFrameMs", 0L),
                root.optString("dismissReason", ""),
                root.optLong("savedAtMs", 0L),
                stages,
                hits
            );
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String formatSummaryText(Context ctx) {
        PerfSummary s = readLastLaunchPerf(ctx);
        if (s == null) {
            return TabletUiHelper.tr(
                ctx,
                "暂无启动耗时记录（启动一次游戏后自动生成）",
                "暫無啟動耗時記錄（啟動一次遊戲後自動產生）",
                "No launch timing recorded yet (launch the game once)."
            );
        }
        StringBuilder sb = new StringBuilder();
        sb.append(TabletUiHelper.tr(ctx, "上次首帧就绪：", "上次首影格就緒：", "Last first frame: "))
            .append(String.format(java.util.Locale.US, "%.2fs", s.totalFirstFrameMs / 1000.0));
        if (!s.stagesMs.isEmpty()) {
            sb.append("\n");
            for (Map.Entry<String, Long> e : s.stagesMs.entrySet()) {
                sb.append("• ").append(e.getKey()).append(": ").append(e.getValue()).append(" ms\n");
            }
        }
        if (!s.fastHits.isEmpty()) {
            JSONArray hitNames = new JSONArray();
            for (Map.Entry<String, Boolean> e : s.fastHits.entrySet()) {
                if (Boolean.TRUE.equals(e.getValue())) {
                    hitNames.put(e.getKey());
                }
            }
            sb.append(TabletUiHelper.tr(ctx, "缓存短路命中：", "快取短路命中：", "Fast-path hits: "))
                .append(hitNames.length() == 0 ? "-" : hitNames.toString());
        }
        return sb.toString().trim();
    }
}
