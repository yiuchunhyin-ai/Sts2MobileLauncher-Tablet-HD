package com.godot.game;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 创意工坊离线浏览记录存储（参考 SlayTheAmethystModded workshop-browsing-history 设计）。
 * - 保存位置：filesDir/workshop/browse-history.json（临时文件原子替换 + .bak 恢复）
 * - 仅在打开详情页时记录一次；按 appId + publishedFileId 去重并置顶
 * - 最多保留 200 条，简介截断至 1000 字符；不依赖 Steam 登录，重启后离线可读
 */
public final class TabletWorkshopHistoryStore {
    public static final int MAX_ENTRIES = 200;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    private static final String DIR_NAME = "workshop";
    private static final String FILE_NAME = "browse-history.json";
    private static final String BAK_NAME = "browse-history.json.bak";
    private static final String TMP_NAME = "browse-history.json.tmp";

    private static final Object LOCK = new Object();
    private static List<HistoryEntry> cachedEntries;

    public static final class HistoryEntry {
        public final int appId;
        public final String publishedFileId;
        public final String title;
        public final String authorName;
        public final String description;
        public final String previewUrl;
        public final long creatorSteamId;
        public final long fileSizeBytes;
        public final int subscriptions;
        public final int views;
        public final long timeUpdatedEpochSeconds;
        public final long viewedAtMs;

        public HistoryEntry(
            int appId,
            String publishedFileId,
            String title,
            String authorName,
            String description,
            String previewUrl,
            long creatorSteamId,
            long fileSizeBytes,
            int subscriptions,
            int views,
            long timeUpdatedEpochSeconds,
            long viewedAtMs
        ) {
            this.appId = appId;
            this.publishedFileId = safe(publishedFileId);
            this.title = safe(title);
            this.authorName = safe(authorName);
            this.description = truncateDesc(description);
            this.previewUrl = safe(previewUrl);
            this.creatorSteamId = creatorSteamId;
            this.fileSizeBytes = Math.max(0L, fileSizeBytes);
            this.subscriptions = Math.max(0, subscriptions);
            this.views = Math.max(0, views);
            this.timeUpdatedEpochSeconds = Math.max(0L, timeUpdatedEpochSeconds);
            this.viewedAtMs = Math.max(0L, viewedAtMs);
        }

        public String dedupeKey() {
            return appId + ":" + publishedFileId;
        }

        public SteamWorkshopCatalog.Item toCatalogItem() {
            return new SteamWorkshopCatalog.Item(
                appId,
                publishedFileId,
                title.isEmpty() ? ("Workshop #" + publishedFileId) : title,
                authorName,
                description,
                previewUrl,
                creatorSteamId,
                fileSizeBytes,
                subscriptions,
                views,
                timeUpdatedEpochSeconds
            );
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("appId", appId);
                obj.put("publishedFileId", publishedFileId);
                obj.put("title", title);
                obj.put("authorName", authorName);
                obj.put("description", description);
                obj.put("previewUrl", previewUrl);
                obj.put("creatorSteamId", creatorSteamId);
                obj.put("fileSizeBytes", fileSizeBytes);
                obj.put("subscriptions", subscriptions);
                obj.put("views", views);
                obj.put("timeUpdatedEpochSeconds", timeUpdatedEpochSeconds);
                obj.put("viewedAtMs", viewedAtMs);
            } catch (Exception ignored) {
            }
            return obj;
        }

        public static HistoryEntry fromJson(JSONObject obj) {
            if (obj == null) {
                return null;
            }
            String id = safe(obj.optString("publishedFileId", "")).trim();
            if (id.isEmpty()) {
                return null;
            }
            int appId = obj.optInt("appId", 2868840);
            return new HistoryEntry(
                appId,
                id,
                obj.optString("title", ""),
                obj.optString("authorName", ""),
                obj.optString("description", ""),
                obj.optString("previewUrl", ""),
                obj.optLong("creatorSteamId", 0L),
                obj.optLong("fileSizeBytes", 0L),
                obj.optInt("subscriptions", 0),
                obj.optInt("views", 0),
                obj.optLong("timeUpdatedEpochSeconds", 0L),
                obj.optLong("viewedAtMs", 0L)
            );
        }

        public static HistoryEntry fromItem(SteamWorkshopCatalog.Item item, long viewedAtMs) {
            return new HistoryEntry(
                item.getAppId(),
                item.getPublishedFileId(),
                item.getTitle(),
                item.getAuthorName(),
                item.getDescription(),
                item.getPreviewUrl(),
                item.getCreatorSteamId(),
                item.getFileSizeBytes(),
                item.getSubscriptions(),
                item.getViews(),
                item.getTimeUpdatedEpochSeconds(),
                viewedAtMs
            );
        }
    }

    private TabletWorkshopHistoryStore() {
    }

    public static void record(Context context, SteamWorkshopCatalog.Item item) {
        if (context == null || item == null) {
            return;
        }
        String id = safe(item.getPublishedFileId()).trim();
        if (id.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<HistoryEntry> list = ensureLoadedLocked(context);
            HistoryEntry fresh = HistoryEntry.fromItem(item, System.currentTimeMillis());
            String key = fresh.dedupeKey();
            for (int i = list.size() - 1; i >= 0; i--) {
                if (key.equals(list.get(i).dedupeKey())) {
                    list.remove(i);
                }
            }
            list.add(0, fresh);
            while (list.size() > MAX_ENTRIES) {
                list.remove(list.size() - 1);
            }
            saveLocked(context, list);
        }
    }

    /** 仅原地补全既有条目元数据，不改变排序，也不会复活已清空的记录。 */
    public static void updateMetadata(Context context, SteamWorkshopCatalog.Item item) {
        if (context == null || item == null) {
            return;
        }
        String id = safe(item.getPublishedFileId()).trim();
        if (id.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<HistoryEntry> list = ensureLoadedLocked(context);
            String key = item.getAppId() + ":" + id;
            boolean changed = false;
            for (int i = 0; i < list.size(); i++) {
                HistoryEntry old = list.get(i);
                if (key.equals(old.dedupeKey())) {
                    HistoryEntry merged = new HistoryEntry(
                        old.appId,
                        old.publishedFileId,
                        pickNonEmpty(item.getTitle(), old.title),
                        pickNonEmpty(item.getAuthorName(), old.authorName),
                        pickNonEmpty(item.getDescription(), old.description),
                        pickNonEmpty(item.getPreviewUrl(), old.previewUrl),
                        item.getCreatorSteamId() != 0L ? item.getCreatorSteamId() : old.creatorSteamId,
                        item.getFileSizeBytes() > 0L ? item.getFileSizeBytes() : old.fileSizeBytes,
                        item.getSubscriptions() > 0 ? item.getSubscriptions() : old.subscriptions,
                        item.getViews() > 0 ? item.getViews() : old.views,
                        item.getTimeUpdatedEpochSeconds() > 0L ? item.getTimeUpdatedEpochSeconds() : old.timeUpdatedEpochSeconds,
                        old.viewedAtMs
                    );
                    list.set(i, merged);
                    changed = true;
                    break;
                }
            }
            if (changed) {
                saveLocked(context, list);
            }
        }
    }

    public static List<SteamWorkshopCatalog.Item> loadAll(Context context) {
        List<SteamWorkshopCatalog.Item> result = new ArrayList<>();
        if (context == null) {
            return result;
        }
        synchronized (LOCK) {
            List<HistoryEntry> list = ensureLoadedLocked(context);
            for (HistoryEntry entry : list) {
                result.add(entry.toCatalogItem());
            }
        }
        return result;
    }

    public static int count(Context context) {
        if (context == null) {
            return 0;
        }
        synchronized (LOCK) {
            return ensureLoadedLocked(context).size();
        }
    }

    public static void clear(Context context) {
        if (context == null) {
            return;
        }
        synchronized (LOCK) {
            cachedEntries = new ArrayList<>();
            File dir = new File(context.getFilesDir(), DIR_NAME);
            File primary = new File(dir, FILE_NAME);
            File bak = new File(dir, BAK_NAME);
            File tmp = new File(dir, TMP_NAME);
            if (primary.exists()) {
                primary.delete();
            }
            if (bak.exists()) {
                bak.delete();
            }
            if (tmp.exists()) {
                tmp.delete();
            }
        }
    }

    private static List<HistoryEntry> ensureLoadedLocked(Context context) {
        if (cachedEntries != null) {
            return cachedEntries;
        }
        File dir = new File(context.getFilesDir(), DIR_NAME);
        File primary = new File(dir, FILE_NAME);
        File bak = new File(dir, BAK_NAME);
        List<HistoryEntry> loaded = readFile(primary);
        if (loaded == null) {
            loaded = readFile(bak);
        }
        cachedEntries = loaded != null ? loaded : new ArrayList<HistoryEntry>();
        return cachedEntries;
    }

    private static List<HistoryEntry> readFile(File file) {
        if (file == null || !file.exists() || !file.isFile()) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            String json = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            return parseJson(json);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static List<HistoryEntry> parseJson(String raw) {
        List<HistoryEntry> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < arr.length() && out.size() < MAX_ENTRIES; i++) {
                HistoryEntry e = HistoryEntry.fromJson(arr.optJSONObject(i));
                if (e != null && seen.add(e.dedupeKey())) {
                    out.add(e);
                }
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String serialize(List<HistoryEntry> list) {
        JSONArray arr = new JSONArray();
        if (list != null) {
            for (int i = 0; i < list.size() && i < MAX_ENTRIES; i++) {
                HistoryEntry e = list.get(i);
                if (e != null) {
                    arr.put(e.toJson());
                }
            }
        }
        return arr.toString();
    }

    private static void saveLocked(Context context, List<HistoryEntry> list) {
        try {
            File dir = new File(context.getFilesDir(), DIR_NAME);
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            File primary = new File(dir, FILE_NAME);
            File bak = new File(dir, BAK_NAME);
            File tmp = new File(dir, TMP_NAME);
            byte[] data = serialize(list).getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.flush();
                try {
                    fos.getFD().sync();
                } catch (Exception ignored) {
                }
            }
            if (primary.exists()) {
                if (bak.exists()) {
                    bak.delete();
                }
                primary.renameTo(bak);
            }
            if (!tmp.renameTo(primary)) {
                // Fallback direct write
                try (FileOutputStream fos = new FileOutputStream(primary)) {
                    fos.write(data);
                    fos.flush();
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static String truncateDesc(String raw) {
        String s = safe(raw);
        if (s.length() > MAX_DESCRIPTION_LENGTH) {
            return s.substring(0, MAX_DESCRIPTION_LENGTH);
        }
        return s;
    }

    private static String pickNonEmpty(String candidate, String fallback) {
        String c = safe(candidate).trim();
        return !c.isEmpty() ? c : safe(fallback);
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }
}
