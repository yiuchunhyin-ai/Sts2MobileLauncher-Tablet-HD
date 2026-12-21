package com.godot.game;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 创意工坊加载性能优化助手：
 * 1) 全局单例 OkHttp 连接池（ConnectionPool 8/5min + HTTP/2 自动协商），替代原版 ConnectionPool(0, 1ms)
 * 2) 默认首屏（无搜索词、全部标签、热门第 1 页）SWR 磁盘缓存：进页 0ms 瞬显上次结果，后台静默刷新
 * 3) 详情页内存 TTL 缓存（5 分钟）与重复读取合并
 */
public final class TabletWorkshopCacheHelper {
    private static final String DIR_NAME = "workshop";
    private static final String DEFAULT_PAGE_CACHE_FILE = "browse-cache-default.json";
    private static final long DEFAULT_PAGE_FRESH_MS = 10L * 60L * 1000L; // 10 min
    private static final long DETAIL_TTL_MS = 5L * 60L * 1000L;          // 5 min
    private static final int DETAIL_CACHE_MAX = 24;

    private static final Object PAGE_LOCK = new Object();
    private static final Object DETAIL_LOCK = new Object();
    private static volatile OkHttpClient sharedClient;
    private static volatile List<SteamWorkshopCatalog.Item> memDefaultItems;
    private static volatile long memDefaultSavedAtMs = 0L;
    private static volatile int memDefaultTotal = 0;

    private static final LinkedHashMap<String, CachedDetail> DETAIL_CACHE =
        new LinkedHashMap<String, CachedDetail>(DETAIL_CACHE_MAX, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CachedDetail> eldest) {
                return size() > DETAIL_CACHE_MAX;
            }
        };

    public static final class CachedDetail {
        public final SteamWorkshopCatalog.Detail detail;
        public final long savedAtMs;

        CachedDetail(SteamWorkshopCatalog.Detail detail, long savedAtMs) {
            this.detail = detail;
            this.savedAtMs = savedAtMs;
        }
    }

    public static final class CachedPage {
        public final List<SteamWorkshopCatalog.Item> items;
        public final int total;
        public final long savedAtMs;

        CachedPage(List<SteamWorkshopCatalog.Item> items, int total, long savedAtMs) {
            this.items = items;
            this.total = total;
            this.savedAtMs = savedAtMs;
        }

        public boolean isFresh() {
            return savedAtMs > 0L && (System.currentTimeMillis() - savedAtMs) < DEFAULT_PAGE_FRESH_MS;
        }
    }

    private TabletWorkshopCacheHelper() {
    }

    /** 供封面加载 / 合集导入 / 评论抓取复用的共享长连接 OkHttpClient（HTTP/2 + 连接池 8 / 5 分钟）。 */
    public static OkHttpClient getSharedClient() {
        OkHttpClient c = sharedClient;
        if (c != null) {
            return c;
        }
        synchronized (TabletWorkshopCacheHelper.class) {
            if (sharedClient == null) {
                sharedClient = new OkHttpClient.Builder()
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(12, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .callTimeout(20, TimeUnit.SECONDS)
                    .protocols(Arrays.asList(Protocol.HTTP_2, Protocol.HTTP_1_1))
                    .connectionPool(new ConnectionPool(8, 5, TimeUnit.MINUTES))
                    .retryOnConnectionFailure(true)
                    .build();
            }
            return sharedClient;
        }
    }

    /** 保存默认首屏（无搜索词、无标签、非订阅、第 1 页）列表缓存。 */
    public static void saveDefaultFirstPage(Context context, SteamWorkshopCatalog.SearchResult result) {
        if (context == null || result == null || result.getPage() != 1) {
            return;
        }
        List<SteamWorkshopCatalog.Item> items = result.getItems();
        if (items == null || items.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (PAGE_LOCK) {
            memDefaultItems = new ArrayList<>(items);
            memDefaultTotal = result.getTotal();
            memDefaultSavedAtMs = now;
            try {
                File dir = new File(context.getFilesDir(), DIR_NAME);
                if (!dir.exists() && !dir.mkdirs()) {
                    return;
                }
                JSONObject root = new JSONObject();
                root.put("savedAtMs", now);
                root.put("total", result.getTotal());
                JSONArray arr = new JSONArray();
                int limit = Math.min(items.size(), 30);
                for (int i = 0; i < limit; i++) {
                    SteamWorkshopCatalog.Item it = items.get(i);
                    if (it == null) {
                        continue;
                    }
                    JSONObject o = new JSONObject();
                    o.put("appId", it.getAppId());
                    o.put("publishedFileId", it.getPublishedFileId());
                    o.put("title", it.getTitle());
                    o.put("authorName", it.getAuthorName());
                    String desc = it.getDescription() != null ? it.getDescription() : "";
                    if (desc.length() > 400) {
                        desc = desc.substring(0, 400);
                    }
                    o.put("description", desc);
                    o.put("previewUrl", it.getPreviewUrl());
                    o.put("creatorSteamId", it.getCreatorSteamId());
                    o.put("fileSizeBytes", it.getFileSizeBytes());
                    o.put("subscriptions", it.getSubscriptions());
                    o.put("views", it.getViews());
                    o.put("timeUpdatedEpochSeconds", it.getTimeUpdatedEpochSeconds());
                    arr.put(o);
                }
                root.put("items", arr);
                File tmp = new File(dir, DEFAULT_PAGE_CACHE_FILE + ".tmp");
                File target = new File(dir, DEFAULT_PAGE_CACHE_FILE);
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                }
                if (target.exists()) {
                    target.delete();
                }
                tmp.renameTo(target);
            } catch (Throwable ignored) {
            }
        }
    }

    public static CachedPage loadDefaultFirstPage(Context context) {
        if (context == null) {
            return null;
        }
        synchronized (PAGE_LOCK) {
            if (memDefaultItems != null && !memDefaultItems.isEmpty()) {
                return new CachedPage(new ArrayList<>(memDefaultItems), memDefaultTotal, memDefaultSavedAtMs);
            }
            try {
                File f = new File(new File(context.getFilesDir(), DIR_NAME), DEFAULT_PAGE_CACHE_FILE);
                if (!f.isFile()) {
                    return null;
                }
                byte[] bytes;
                try (FileInputStream fis = new FileInputStream(f);
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = fis.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                    bytes = bos.toByteArray();
                }
                JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
                long savedAt = root.optLong("savedAtMs", 0L);
                int total = root.optInt("total", 0);
                JSONArray arr = root.optJSONArray("items");
                if (arr == null || arr.length() == 0) {
                    return null;
                }
                List<SteamWorkshopCatalog.Item> items = new ArrayList<>(arr.length());
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    String id = o.optString("publishedFileId", "").trim();
                    if (id.isEmpty()) {
                        continue;
                    }
                    items.add(new SteamWorkshopCatalog.Item(
                        o.optInt("appId", 2868840),
                        id,
                        o.optString("title", ""),
                        o.optString("authorName", ""),
                        o.optString("description", ""),
                        o.optString("previewUrl", ""),
                        o.optLong("creatorSteamId", 0L),
                        o.optLong("fileSizeBytes", 0L),
                        o.optInt("subscriptions", 0),
                        o.optInt("views", 0),
                        o.optLong("timeUpdatedEpochSeconds", 0L)
                    ));
                }
                if (items.isEmpty()) {
                    return null;
                }
                memDefaultItems = new ArrayList<>(items);
                memDefaultTotal = total;
                memDefaultSavedAtMs = savedAt;
                return new CachedPage(items, total, savedAt);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    // --- Detail TTL memory cache ---

    public static void putDetail(SteamWorkshopCatalog.Detail detail) {
        if (detail == null || detail.getItem() == null) {
            return;
        }
        String id = detail.getItem().getPublishedFileId();
        if (id == null || id.trim().isEmpty()) {
            return;
        }
        synchronized (DETAIL_LOCK) {
            DETAIL_CACHE.put(id.trim(), new CachedDetail(detail, System.currentTimeMillis()));
        }
    }

    public static SteamWorkshopCatalog.Detail getFreshDetail(String publishedFileId) {
        if (publishedFileId == null || publishedFileId.trim().isEmpty()) {
            return null;
        }
        synchronized (DETAIL_LOCK) {
            CachedDetail entry = DETAIL_CACHE.get(publishedFileId.trim());
            if (entry == null) {
                return null;
            }
            if ((System.currentTimeMillis() - entry.savedAtMs) > DETAIL_TTL_MS) {
                DETAIL_CACHE.remove(publishedFileId.trim());
                return null;
            }
            return entry.detail;
        }
    }

    // --- Workshop card control refresh dedupe (avoid removeAllViews + rebuild on fast fling) ---
    private static final int TAG_CTRL_SIG = 0x5A31E7C1;

    public static boolean shouldSkipControlRefresh(android.view.ViewGroup container, SteamWorkshopCatalog.Item item) {
        if (container == null || item == null) {
            return false;
        }
        String id = item.getPublishedFileId();
        if (id == null || id.isEmpty()) {
            return false;
        }
        StringBuilder sig = new StringBuilder(id);
        Context ctx = container.getContext();
        if (ctx != null) {
            try {
                TabletWorkshopDownloadManager.TaskSnapshot t =
                    TabletWorkshopDownloadManager.getInstance(ctx).getTaskSnapshot(id);
                if (t != null) {
                    sig.append('|').append(t.state != null ? t.state.ordinal() : -1)
                       .append('|').append(t.percent);
                } else {
                    sig.append("|N");
                }
            } catch (Throwable ignored) {
                return false;
            }
            if (ctx instanceof SteamWorkshopActivity) {
                SteamWorkshopActivity act = (SteamWorkshopActivity) ctx;
                sig.append('|').append(act.libraryReady ? '1' : '0');
                try {
                    SteamWorkshopLibrary.Entry entry = act.tabletFindLibraryEntry(id);
                    if (entry != null) {
                        sig.append('|').append(act.tabletIsLibraryEntryInstalled(entry) ? 'I' : 'L');
                    } else {
                        sig.append("|0");
                    }
                } catch (Throwable ignored) {
                    return false;
                }
            }
        }
        String fullSig = sig.toString();
        Object prev = container.getTag(TAG_CTRL_SIG);
        if (container.getChildCount() > 0 && fullSig.equals(prev)) {
            return true;
        }
        container.setTag(TAG_CTRL_SIG, fullSig);
        return false;
    }

    public static void clearControlSignature(android.view.ViewGroup container) {
        if (container != null) {
            container.setTag(TAG_CTRL_SIG, null);
        }
    }
}
