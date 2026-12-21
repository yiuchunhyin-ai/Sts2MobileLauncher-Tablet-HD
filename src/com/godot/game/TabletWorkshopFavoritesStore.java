package com.godot.game;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 创意工坊离线收藏存储（与 TabletWorkshopHistoryStore 同构）。
 * - 存储路径：filesDir/workshop/favorites.json（临时文件原子替换 + .bak 恢复）
 * - 不依赖 Steam 登录，重启后离线可读；按 appId + publishedFileId 去重，最新收藏排最前
 * - 提供内存快照集合，供工坊列表卡片 bind() 高频 O(1) 判断是否显示 ★ 前缀
 */
public final class TabletWorkshopFavoritesStore {
    public static final int MAX_ENTRIES = 500;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    private static final String DIR_NAME = "workshop";
    private static final String FILE_NAME = "favorites.json";
    private static final String BAK_NAME = "favorites.json.bak";
    private static final String TMP_NAME = "favorites.json.tmp";

    private static final Object LOCK = new Object();
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static List<FavoriteEntry> cachedEntries;
    private static HashSet<String> cachedKeys;

    public static final class FavoriteEntry {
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
        public final long favoritedAtMs;

        public FavoriteEntry(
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
            long favoritedAtMs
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
            this.favoritedAtMs = Math.max(0L, favoritedAtMs);
        }

        public String dedupeKey() {
            return makeKey(appId, publishedFileId);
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
                obj.put("favoritedAtMs", favoritedAtMs);
            } catch (Exception ignored) {
            }
            return obj;
        }

        public static FavoriteEntry fromJson(JSONObject obj) {
            if (obj == null) {
                return null;
            }
            String id = safe(obj.optString("publishedFileId", "")).trim();
            if (id.isEmpty()) {
                return null;
            }
            int appId = obj.optInt("appId", 2868840);
            return new FavoriteEntry(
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
                obj.optLong("favoritedAtMs", 0L)
            );
        }

        public static FavoriteEntry fromItem(SteamWorkshopCatalog.Item item, long favoritedAtMs) {
            return new FavoriteEntry(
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
                favoritedAtMs
            );
        }
    }

    private TabletWorkshopFavoritesStore() {
    }

    public static void addListener(Runnable listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Runnable listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    public static boolean isFavorite(Context context, SteamWorkshopCatalog.Item item) {
        if (context == null || item == null) {
            return false;
        }
        return isFavorite(context, item.getAppId(), item.getPublishedFileId());
    }

    public static boolean isFavorite(Context context, int appId, String publishedFileId) {
        if (context == null) {
            return false;
        }
        String id = safe(publishedFileId).trim();
        if (id.isEmpty()) {
            return false;
        }
        synchronized (LOCK) {
            ensureLoadedLocked(context);
            return cachedKeys != null && cachedKeys.contains(makeKey(appId, id));
        }
    }

    /** 切换收藏状态，返回切换后的结果（true = 已收藏）。 */
    public static boolean toggle(Context context, SteamWorkshopCatalog.Item item) {
        if (context == null || item == null) {
            return false;
        }
        String id = safe(item.getPublishedFileId()).trim();
        if (id.isEmpty()) {
            return false;
        }
        boolean nowFav;
        synchronized (LOCK) {
            List<FavoriteEntry> list = ensureLoadedLocked(context);
            String key = makeKey(item.getAppId(), id);
            int existingIdx = -1;
            for (int i = 0; i < list.size(); i++) {
                if (key.equals(list.get(i).dedupeKey())) {
                    existingIdx = i;
                    break;
                }
            }
            if (existingIdx >= 0) {
                list.remove(existingIdx);
                cachedKeys.remove(key);
                nowFav = false;
            } else {
                FavoriteEntry fresh = FavoriteEntry.fromItem(item, System.currentTimeMillis());
                list.add(0, fresh);
                cachedKeys.add(key);
                while (list.size() > MAX_ENTRIES) {
                    FavoriteEntry removed = list.remove(list.size() - 1);
                    cachedKeys.remove(removed.dedupeKey());
                }
                nowFav = true;
            }
            saveLocked(context, list);
        }
        notifyChanged();
        return nowFav;
    }

    /** 原地元数据补全：不改变收藏排序，也不会复活已取消收藏的条目。 */
    public static void updateMetadata(Context context, SteamWorkshopCatalog.Item item) {
        if (context == null || item == null) {
            return;
        }
        String id = safe(item.getPublishedFileId()).trim();
        if (id.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<FavoriteEntry> list = ensureLoadedLocked(context);
            String key = makeKey(item.getAppId(), id);
            if (!cachedKeys.contains(key)) {
                return;
            }
            for (int i = 0; i < list.size(); i++) {
                FavoriteEntry old = list.get(i);
                if (key.equals(old.dedupeKey())) {
                    FavoriteEntry merged = new FavoriteEntry(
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
                        old.favoritedAtMs
                    );
                    list.set(i, merged);
                    saveLocked(context, list);
                    break;
                }
            }
        }
    }

    public static List<SteamWorkshopCatalog.Item> loadAll(Context context) {
        List<SteamWorkshopCatalog.Item> result = new ArrayList<>();
        if (context == null) {
            return result;
        }
        synchronized (LOCK) {
            List<FavoriteEntry> list = ensureLoadedLocked(context);
            for (FavoriteEntry entry : list) {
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

    private static List<FavoriteEntry> ensureLoadedLocked(Context context) {
        if (cachedEntries != null && cachedKeys != null) {
            return cachedEntries;
        }
        File dir = new File(context.getFilesDir(), DIR_NAME);
        List<FavoriteEntry> loaded = readFile(new File(dir, FILE_NAME));
        if (loaded == null) {
            loaded = readFile(new File(dir, BAK_NAME));
        }
        cachedEntries = loaded != null ? loaded : new ArrayList<FavoriteEntry>();
        cachedKeys = new HashSet<>();
        for (FavoriteEntry e : cachedEntries) {
            cachedKeys.add(e.dedupeKey());
        }
        return cachedEntries;
    }

    private static List<FavoriteEntry> readFile(File file) {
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
            return parseJson(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static List<FavoriteEntry> parseJson(String raw) {
        List<FavoriteEntry> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            HashSet<String> seen = new HashSet<>();
            for (int i = 0; i < arr.length() && out.size() < MAX_ENTRIES; i++) {
                FavoriteEntry e = FavoriteEntry.fromJson(arr.optJSONObject(i));
                if (e != null && seen.add(e.dedupeKey())) {
                    out.add(e);
                }
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void saveLocked(Context context, List<FavoriteEntry> list) {
        try {
            File dir = new File(context.getFilesDir(), DIR_NAME);
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            File primary = new File(dir, FILE_NAME);
            File bak = new File(dir, BAK_NAME);
            File tmp = new File(dir, TMP_NAME);
            JSONArray arr = new JSONArray();
            for (int i = 0; i < list.size() && i < MAX_ENTRIES; i++) {
                arr.put(list.get(i).toJson());
            }
            byte[] data = arr.toString().getBytes(StandardCharsets.UTF_8);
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
                try (FileOutputStream fos = new FileOutputStream(primary)) {
                    fos.write(data);
                    fos.flush();
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static void notifyChanged() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                for (Runnable r : LISTENERS) {
                    try {
                        r.run();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private static String makeKey(int appId, String id) {
        return appId + ":" + safe(id).trim();
    }

    private static String truncateDesc(String raw) {
        String s = safe(raw);
        return s.length() > MAX_DESCRIPTION_LENGTH ? s.substring(0, MAX_DESCRIPTION_LENGTH) : s;
    }

    private static String pickNonEmpty(String candidate, String fallback) {
        String c = safe(candidate).trim();
        return !c.isEmpty() ? c : safe(fallback);
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }
}
