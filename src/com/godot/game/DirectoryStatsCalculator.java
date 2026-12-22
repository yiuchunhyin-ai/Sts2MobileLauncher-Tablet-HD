package com.godot.game;

import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.File;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * 目录体积统计（v1.5.1 重写，修复 java.lang.OutOfMemoryError）。
 *
 * 原实现（基线 APK）通过 File.listFiles() 递归遍历，且每个节点都调用
 * getCanonicalFile() 判断软链，会同时持有全部祖先层的 File[] 并产生大量临时
 * 路径字符串；在「Steam 下载的游戏本体 + 大量 MOD」这类上万级文件的目录上，
 * 256MB 堆会被瞬时撑爆，后台线程 "sts2-full-data-size" 抛 OOM 直接杀死进程。
 *
 * 现实现：
 * 1) 显式栈迭代 DFS，不再递归持有上层目录数组；
 * 2) 只用 File.list() 取文件名 + Os.lstat() 取类型/大小，不创建子 File 对象、不做 canonical 解析；
 * 3) 结果带短 TTL 缓存并全局串行，设置页 / 版本页重复或并发调用不会反复全量扫描；
 * 4) 条目上限 + Throwable 兜底：极端目录下返回已统计部分，绝不向上抛 OOM。
 */
final class DirectoryStatsCalculator {
    /** 单次扫描最多统计的条目数，防止异常目录无限膨胀（仅保底，正常目录远达不到）。 */
    private static final int MAX_ENTRIES = 400000;
    /** 同一目录的统计结果缓存时长：设置页反复重建 / 版本页同时显示时直接复用。 */
    private static final long CACHE_TTL_MS = 20000L;
    private static final int CACHE_LIMIT = 16;

    private static final Object LOCK = new Object();
    private static final Map<String, CacheEntry> CACHE = new HashMap<>();

    private DirectoryStatsCalculator() {
    }

    static DirectoryStats calculate(File root) {
        if (root == null) {
            return new DirectoryStats();
        }
        String key = null;
        try {
            key = root.getAbsolutePath();
        } catch (Throwable ignored) {
        }
        synchronized (LOCK) {
            long now = SystemClock.uptimeMillis();
            if (key != null) {
                CacheEntry cached = CACHE.get(key);
                if (cached != null && now - cached.timestamp <= CACHE_TTL_MS) {
                    return cached.stats;
                }
            }
            DirectoryStats stats = new DirectoryStats();
            try {
                collect(key != null ? key : root.getPath(), stats);
            } catch (OutOfMemoryError ignored) {
                // 极端大目录：只返回已统计部分，绝不让 OOM 逃逸到后台线程导致进程崩溃
            } catch (Throwable ignored) {
            }
            if (key != null) {
                if (CACHE.size() >= CACHE_LIMIT) {
                    CACHE.clear();
                }
                CACHE.put(key, new CacheEntry(stats, SystemClock.uptimeMillis()));
            }
            return stats;
        }
    }

    private static void collect(String rootPath, DirectoryStats stats) {
        if (rootPath == null || rootPath.isEmpty()) {
            return;
        }
        StructStat rootStat;
        try {
            rootStat = Os.lstat(rootPath);
        } catch (ErrnoException e) {
            return;
        } catch (Throwable ignored) {
            return;
        }
        if (!OsConstants.S_ISDIR(rootStat.st_mode)) {
            if (OsConstants.S_ISREG(rootStat.st_mode)) {
                stats.fileCount++;
                if (rootStat.st_size > 0L) {
                    stats.totalBytes += rootStat.st_size;
                }
            }
            return;
        }

        ArrayDeque<String> pending = new ArrayDeque<>();
        pending.push(rootPath);
        int visited = 0;
        while (!pending.isEmpty()) {
            String dir = pending.pop();
            String[] names;
            try {
                names = new File(dir).list();
            } catch (Throwable ignored) {
                continue;
            }
            if (names == null || names.length == 0) {
                continue;
            }
            boolean hasTrailingSlash = dir.endsWith("/");
            for (int i = 0; i < names.length; i++) {
                String name = names[i];
                if (name == null) {
                    continue;
                }
                if (++visited > MAX_ENTRIES) {
                    return;
                }
                String child = hasTrailingSlash ? dir + name : dir + "/" + name;
                StructStat stat;
                try {
                    stat = Os.lstat(child);
                } catch (ErrnoException e) {
                    continue;
                } catch (Throwable ignored) {
                    continue;
                }
                int mode = stat.st_mode;
                if (OsConstants.S_ISLNK(mode)) {
                    continue;
                }
                if (OsConstants.S_ISDIR(mode)) {
                    pending.push(child);
                    continue;
                }
                if (OsConstants.S_ISREG(mode)) {
                    stats.fileCount++;
                    if (stat.st_size > 0L) {
                        stats.totalBytes += stat.st_size;
                    }
                }
            }
        }
    }

    private static final class CacheEntry {
        final DirectoryStats stats;
        final long timestamp;

        CacheEntry(DirectoryStats stats, long timestamp) {
            this.stats = stats;
            this.timestamp = timestamp;
        }
    }

    static final class DirectoryStats {
        int fileCount;
        long totalBytes;
    }
}
