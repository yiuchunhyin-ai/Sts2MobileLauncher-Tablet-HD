package com.godot.game;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 创意工坊「屏蔽更新」持久化存储。
 * 屏蔽只影响自动检查/一键全部更新/可更新计数/导航角标，不拦截详情页手动下载。
 */
public final class WorkshopUpdateBlockStore {
    private static final String PREFS_NAME = "sts2_workshop_update_block";
    private static final String KEY_BLOCKED_IDS = "blocked_ids";
    private static final String STATUS_AVAILABLE = "available";

    private WorkshopUpdateBlockStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static Set<String> getBlockedIds(Context context) {
        if (context == null) {
            return Collections.emptySet();
        }
        try {
            Set<String> raw = prefs(context).getStringSet(KEY_BLOCKED_IDS, null);
            if (raw == null || raw.isEmpty()) {
                return Collections.emptySet();
            }
            return new LinkedHashSet<String>(raw);
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }

    public static int count(Context context) {
        return getBlockedIds(context).size();
    }

    public static boolean isBlocked(Context context, String publishedFileId) {
        if (context == null || publishedFileId == null) {
            return false;
        }
        String id = publishedFileId.trim();
        if (id.isEmpty()) {
            return false;
        }
        return getBlockedIds(context).contains(id);
    }

    public static void setBlocked(Context context, String publishedFileId, boolean blocked) {
        if (context == null || publishedFileId == null) {
            return;
        }
        String id = publishedFileId.trim();
        if (id.isEmpty()) {
            return;
        }
        Set<String> copy = new HashSet<String>(getBlockedIds(context));
        boolean changed = blocked ? copy.add(id) : copy.remove(id);
        if (!changed) {
            return;
        }
        prefs(context).edit().putStringSet(KEY_BLOCKED_IDS, copy).apply();
    }

    public static void clearAll(Context context) {
        if (context == null) {
            return;
        }
        try {
            prefs(context).edit().remove(KEY_BLOCKED_IDS).apply();
        } catch (Exception ignored) {
        }
    }

    public static boolean hasAvailableUpdate(SteamWorkshopLibrary.Entry entry) {
        return entry != null && STATUS_AVAILABLE.equals(entry.updateStatus);
    }

    /** 可更新且未被屏蔽。 */
    public static boolean isUpdatableExcludingBlocked(Context context, SteamWorkshopLibrary.Entry entry) {
        return hasAvailableUpdate(entry) && !isBlocked(context, entry.publishedFileId);
    }

    /** 从本地工坊库读取「已下载并实际安装到本地」且可更新 MOD 数量（扣除已屏蔽），供导航角标使用。 */
    public static int countUpdatableExcludingBlocked(Context context) {
        if (context == null) {
            return 0;
        }
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(context);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null || entries.isEmpty()) {
                return 0;
            }
            SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            File scopeRoot = scope != null ? scope.rootDir : null;
            Set<String> blocked = getBlockedIds(context);
            int count = 0;
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry == null || !STATUS_AVAILABLE.equals(entry.updateStatus)) {
                    continue;
                }
                String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
                if (!id.isEmpty() && blocked.contains(id)) {
                    continue;
                }
                if (!isInstalledLocally(context, entry, scopeRoot)) {
                    continue;
                }
                count++;
            }
            return count;
        } catch (Exception ignored) {
            return 0;
        }
    }

    /** 统计可更新数，并排除已在下载管理中的任务（任意状态）对应的 MOD，避免同一 MOD 重复计数/展示。 */
    public static int countUpdatableExcludingBlocked(Context context, java.util.Set<String> excludedIds) {
        if (context == null) {
            return 0;
        }
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(context);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null) {
                return 0;
            }
            SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            File scopeRoot = scope != null ? scope.rootDir : null;
            Set<String> blocked = getBlockedIds(context);
            int count = 0;
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry == null) {
                    continue;
                }
                String status = entry.updateStatus != null ? entry.updateStatus : "";
                if (!STATUS_AVAILABLE.equals(status)) {
                    continue;
                }
                String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
                if (!id.isEmpty() && blocked.contains(id)) {
                    continue;
                }
                if (!isInstalledLocally(context, entry, scopeRoot)) {
                    continue;
                }
                if (excludedIds != null && !id.isEmpty() && excludedIds.contains(id)) {
                    continue;
                }
                count++;
            }
            return count;
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * 用当前本地工坊库重算更新检查汇总：只统计当前作用域内实际安装到本地的 MOD，
     * 避免把订阅但未安装/其他作用域的记录算进「可更新 / 已最新」。
     * 规则与下载页「可更新」筛选一致：已屏蔽的可用更新不计入可更新也不计入已最新。
     */
    public static SteamWorkshopLibrary.UpdateSummary refineUpdateSummary(
        Context context,
        SteamWorkshopLibrary.UpdateSummary raw
    ) {
        if (context == null) {
            return raw;
        }
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(context);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null) {
                return raw;
            }
            SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            File scopeRoot = scope != null ? scope.rootDir : null;
            Set<String> blocked = getBlockedIds(context);
            int available = 0;
            int current = 0;
            int failed = 0;
            for (SteamWorkshopLibrary.Entry entry : entries) {
                if (entry == null) {
                    continue;
                }
                if (!isInstalledLocally(context, entry, scopeRoot)) {
                    continue;
                }
                String status = entry.updateStatus != null ? entry.updateStatus : "";
                if ("failed".equals(status)) {
                    failed++;
                } else if (STATUS_AVAILABLE.equals(status)) {
                    String id = entry.publishedFileId != null ? entry.publishedFileId.trim() : "";
                    if (id.isEmpty() || !blocked.contains(id)) {
                        available++;
                    }
                } else {
                    current++;
                }
            }
            long checkedAtMs = raw != null ? raw.checkedAtMs : System.currentTimeMillis();
            return new SteamWorkshopLibrary.UpdateSummary(available, current, failed, checkedAtMs);
        } catch (Exception ignored) {
            return raw;
        }
    }

    /**
     * 与工坊快照 installState == INSTALLED 等价：installedRootPath 位于当前作用域下，
     * 且其目录内能扫描到已安装的 MOD manifest（仅统计真正下载到本地的工坊 MOD）。
     */
    public static boolean isInstalledLocally(
        Context context,
        SteamWorkshopLibrary.Entry entry,
        File scopeRoot
    ) {
        if (context == null || entry == null) {
            return false;
        }
        String roots = entry.installedRootPath;
        if (roots == null || roots.trim().isEmpty()) {
            return false;
        }
        try {
            ExtraSettingsRepository repo = new ExtraSettingsRepository(context);
            for (String raw : roots.split("\n")) {
                String trimmed = raw != null ? raw.trim() : "";
                if (trimmed.isEmpty()) {
                    continue;
                }
                File root = new File(trimmed);
                if (scopeRoot != null && !isUnder(root, scopeRoot)) {
                    continue;
                }
                List<ExtraSettingsRepository.ModEntry> mods = repo.listInstalledModManifestsUnder(root);
                if (mods != null && !mods.isEmpty()) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean isUnder(File path, File root) {
        if (path == null || root == null) {
            return false;
        }
        try {
            String rootPath = root.getCanonicalPath();
            String pathStr = path.getCanonicalPath();
            return pathStr.equals(rootPath) || pathStr.startsWith(rootPath + File.separator);
        } catch (Exception ignored) {
            return false;
        }
    }
}
