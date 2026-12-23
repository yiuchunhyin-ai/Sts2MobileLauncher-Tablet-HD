package com.godot.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 模组封面异步加载器（修复版）：
 * 1) 索引加载完成后主动回调 onDone 刷新列表，彻底解决首次打开永远停留在占位图的问题；
 * 2) 多维度关联工坊封面（importedModIds / installedRootPath / installedRelativePath / title）；
 * 3) 优先扫描本地模组目录自带图片（icon/preview/cover/logo/thumbnail）；
 * 4) 优先复用 App 自带 SteamWorkshopCatalog.tabletHttpClient()（OkHttp），失败回退 HttpURLConnection；
 * 5) 同 URL 并发请求统一登记 WAITERS，完成后广播刷新全部匹配的 ImageView，并按 tag 防 RecyclerView 错位。
 */
public final class TabletModCoverLoader {
    private static final String TAG = "Sts2ModCover";
    private static final int TAG_COVER_KEY = 0x53544d43; // "STMC"
    private static final int MAX_THUMB_PX = 240;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int MEM_CACHE_KB = 8 * 1024; // 8MB

    private static final String[] LOCAL_COVER_NAMES = new String[] {
        "icon.png", "preview.png", "cover.png", "logo.png", "mod_icon.png", "thumbnail.png",
        "icon.jpg", "preview.jpg", "cover.jpg", "icon.jpeg", "preview.jpeg", "cover.webp", "icon.webp", "preview.webp"
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newFixedThreadPool(3, runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-mod-cover");
        t.setDaemon(true);
        return t;
    });

    private static final LruCache<String, Bitmap> MEM_CACHE = new LruCache<String, Bitmap>(MEM_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };

    private static final Map<String, List<WeakReference<ImageView>>> WAITERS = new HashMap<>();
    private static final Set<String> FAILED_KEYS = Collections.synchronizedSet(new HashSet<String>());
    private static final Map<String, String> LOCAL_COVER_PATH_CACHE = Collections.synchronizedMap(new HashMap<String, String>());
    private static final List<Runnable> INDEX_WAITERS = new ArrayList<>();

    private static volatile Map<String, String> previewUrlByKey = Collections.emptyMap();
    private static volatile Map<String, String> workshopIdByKey = Collections.emptyMap();
    private static volatile List<PathEntry> pathEntries = Collections.emptyList();
    private static volatile boolean indexLoaded = false;
    private static volatile boolean indexLoading = false;
    private static volatile Context appContextRef = null;
    private static volatile OkHttpClient sharedOkHttp = null;
    private static volatile boolean gameForeground = false;

    /** 供 GodotApp 在 onResume/onPause/onDestroy 调用：游戏运行期挂起非必要封面解码以降低后台 CPU/功耗。 */
    public static void setGameForeground(boolean active) {
        gameForeground = active;
    }

    private static final int[][] PALETTES = new int[][] {
        { Color.rgb(34, 52, 46), Color.rgb(18, 25, 24), Color.argb(125, 166, 211, 183), Color.argb(82, 118, 174, 212) },
        { Color.rgb(37, 46, 62), Color.rgb(19, 23, 32), Color.argb(115, 134, 179, 224), Color.argb(78, 166, 211, 183) },
        { Color.rgb(52, 44, 48), Color.rgb(22, 20, 26), Color.argb(110, 228, 176, 128), Color.argb(74, 146, 182, 206) },
        { Color.rgb(32, 54, 54), Color.rgb(17, 26, 28), Color.argb(120, 111, 216, 178), Color.argb(80, 140, 180, 230) }
    };

    private static final class PathEntry {
        final String rootNorm;
        final String relNorm;
        final String previewUrl;
        final String workshopId;

        PathEntry(String rootNorm, String relNorm, String previewUrl, String workshopId) {
            this.rootNorm = rootNorm;
            this.relNorm = relNorm;
            this.previewUrl = previewUrl;
            this.workshopId = workshopId;
        }
    }

    private TabletModCoverLoader() {
    }

    public static void warmIndexAsync(Context context) {
        warmIndexAsync(context, null);
    }

    public static void warmIndexAsync(Context context, final Runnable onDone) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        appContextRef = appCtx;
        if (indexLoaded) {
            if (onDone != null) {
                MAIN.post(onDone);
            }
            return;
        }
        synchronized (INDEX_WAITERS) {
            if (onDone != null) {
                INDEX_WAITERS.add(onDone);
            }
        }
        reloadIndexAsync(appCtx);
    }

    public static void invalidateAndReload(Context context, final Runnable onDone) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        appContextRef = appCtx;
        indexLoaded = false;
        FAILED_KEYS.clear();
        LOCAL_COVER_PATH_CACHE.clear();
        synchronized (INDEX_WAITERS) {
            if (onDone != null) {
                INDEX_WAITERS.add(onDone);
            }
        }
        reloadIndexAsync(appCtx);
    }

    private static void reloadIndexAsync(final Context appCtx) {
        synchronized (INDEX_WAITERS) {
            if (indexLoading) {
                return;
            }
            indexLoading = true;
        }
        IO.execute(new Runnable() {
            @Override
            public void run() {
                Map<String, String> builtUrl = new HashMap<>();
                Map<String, String> builtWs = new HashMap<>();
                List<PathEntry> builtPaths = new ArrayList<>();
                try {
                    SteamWorkshopLibrary lib = new SteamWorkshopLibrary(appCtx);
                    List<SteamWorkshopLibrary.Entry> entries = lib.listEntries();
                    int urlCount = 0;
                    if (entries != null) {
                        for (SteamWorkshopLibrary.Entry e : entries) {
                            if (e == null) {
                                continue;
                            }
                            String url = TextUtils.isEmpty(e.previewUrl) ? "" : normalizeUrl(e.previewUrl);
                            String wsId = e.publishedFileId == null ? "" : e.publishedFileId.trim();
                            if (!TextUtils.isEmpty(url)) {
                                urlCount++;
                            }
                            if (e.importedModIds != null) {
                                for (String modId : e.importedModIds) {
                                    putKey(builtUrl, builtWs, modId, url, wsId);
                                }
                            }
                            if (!TextUtils.isEmpty(e.title)) {
                                putKey(builtUrl, builtWs, e.title, url, wsId);
                            }
                            String rootNorm = normPath(e.installedRootPath);
                            String relNorm = normPath(e.installedRelativePath);
                            if (!TextUtils.isEmpty(rootNorm)) {
                                File rf = new File(e.installedRootPath);
                                putKey(builtUrl, builtWs, rf.getName(), url, wsId);
                            }
                            if (!TextUtils.isEmpty(relNorm)) {
                                int slash = relNorm.lastIndexOf('/');
                                String seg = slash >= 0 ? relNorm.substring(slash + 1) : relNorm;
                                putKey(builtUrl, builtWs, seg, url, wsId);
                            }
                            if (!TextUtils.isEmpty(rootNorm) || !TextUtils.isEmpty(relNorm)) {
                                builtPaths.add(new PathEntry(rootNorm, relNorm, url, wsId));
                            }
                        }
                    }
                    Log.i(TAG, "index loaded: entries=" + (entries == null ? 0 : entries.size())
                        + " withUrl=" + urlCount + " keys=" + builtUrl.size() + " paths=" + builtPaths.size());
                } catch (Throwable t) {
                    Log.w(TAG, "index load failed: " + t.getMessage());
                } finally {
                    previewUrlByKey = builtUrl;
                    workshopIdByKey = builtWs;
                    pathEntries = builtPaths;
                    indexLoaded = true;
                    List<Runnable> callbacks;
                    synchronized (INDEX_WAITERS) {
                        indexLoading = false;
                        callbacks = new ArrayList<>(INDEX_WAITERS);
                        INDEX_WAITERS.clear();
                    }
                    for (final Runnable r : callbacks) {
                        MAIN.post(r);
                    }
                }
            }
        });
    }

    private static void putKey(Map<String, String> urlMap, Map<String, String> wsMap, String rawKey, String url, String wsId) {
        if (TextUtils.isEmpty(rawKey)) {
            return;
        }
        String k = rawKey.trim();
        String kl = k.toLowerCase(Locale.ROOT);
        if (!TextUtils.isEmpty(url)) {
            if (!urlMap.containsKey(k)) urlMap.put(k, url);
            if (!urlMap.containsKey(kl)) urlMap.put(kl, url);
        }
        if (!TextUtils.isEmpty(wsId)) {
            if (!wsMap.containsKey(k)) wsMap.put(k, wsId);
            if (!wsMap.containsKey(kl)) wsMap.put(kl, wsId);
        }
    }

    public static String lookupPublishedFileId(String modId) {
        return lookupPublishedFileId(modId, null);
    }

    public static String lookupPublishedFileId(String modId, ExtraSettingsRepository.ModEntry entry) {
        String id = lookupInMap(workshopIdByKey, modId);
        if (!TextUtils.isEmpty(id)) {
            return id;
        }
        if (entry != null) {
            id = lookupInMap(workshopIdByKey, entry.pckName);
            if (!TextUtils.isEmpty(id)) return id;
            id = lookupInMap(workshopIdByKey, entry.displayName);
            if (!TextUtils.isEmpty(id)) return id;
            PathEntry pe = matchPathEntry(entry);
            if (pe != null && !TextUtils.isEmpty(pe.workshopId)) {
                return pe.workshopId;
            }
        }
        return "";
    }

    public static void bindCover(final ImageView view, final String modId, final int cornerDp) {
        bindCover(view, null, modId, cornerDp);
    }

    public static void bindCover(final ImageView view, final ExtraSettingsRepository.ModEntry entry, final String fallbackSeed, final int cornerDp) {
        if (view == null) {
            return;
        }
        final Context ctx = view.getContext();
        if (ctx != null && appContextRef == null) {
            appContextRef = ctx.getApplicationContext();
        }
        final String safeSeed = !TextUtils.isEmpty(fallbackSeed)
            ? fallbackSeed.trim()
            : (entry != null && !TextUtils.isEmpty(entry.modId) ? entry.modId.trim() : "");
        final float radiusPx = ctx == null ? 16f : ExtraSettingsUi.dp(ctx, cornerDp);

        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setBackground(new CoverPlaceholderDrawable(safeSeed, radiusPx));

        // 1) 优先尝试工坊 previewUrl（多维度匹配）
        String remoteUrl = resolvePreviewUrl(safeSeed, entry);
        if (!TextUtils.isEmpty(remoteUrl)) {
            bindAsyncKey(ctx, view, remoteUrl, false);
            return;
        }

        // 2) 退回扫描本地模组目录自带封面图
        String localPath = findLocalCoverPath(entry);
        if (!TextUtils.isEmpty(localPath)) {
            bindAsyncKey(ctx, view, localPath, true);
            return;
        }

        // 3) 若索引尚未完成，保持占位并等待索引回调刷新
        view.setTag(TAG_COVER_KEY, safeSeed);
        view.setImageDrawable(null);
        if (!indexLoaded && ctx != null) {
            warmIndexAsync(ctx, null);
        }
    }

    private static void bindAsyncKey(Context ctx, final ImageView view, final String key, final boolean isLocalFile) {
        view.setTag(TAG_COVER_KEY, key);

        Bitmap cached = MEM_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            view.setAlpha(1f);
            view.setImageBitmap(cached);
            return;
        }

        view.setImageDrawable(null);
        if (FAILED_KEYS.contains(key)) {
            return;
        }

        boolean startLoad = false;
        synchronized (WAITERS) {
            List<WeakReference<ImageView>> list = WAITERS.get(key);
            if (list == null) {
                list = new ArrayList<>();
                WAITERS.put(key, list);
                startLoad = true;
            }
            list.add(new WeakReference<>(view));
        }
        if (!startLoad) {
            return;
        }

        final Context diskCtx = ctx != null ? ctx.getApplicationContext() : appContextRef;
        if (gameForeground) {
            synchronized (WAITERS) {
                WAITERS.remove(key);
            }
            return;
        }
        IO.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                try {
                    if (isLocalFile) {
                        bmp = decodeSampledFile(new File(key));
                    } else {
                        bmp = loadFromDiskOrNetwork(diskCtx, key);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "cover load error key=" + key + " err=" + t.getMessage());
                }

                List<WeakReference<ImageView>> targets;
                synchronized (WAITERS) {
                    targets = WAITERS.remove(key);
                }
                if (bmp == null) {
                    FAILED_KEYS.add(key);
                    return;
                }
                MEM_CACHE.put(key, bmp);
                final Bitmap ready = bmp;
                final List<WeakReference<ImageView>> notifyList = targets;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (notifyList == null) return;
                        for (WeakReference<ImageView> ref : notifyList) {
                            ImageView iv = ref.get();
                            if (iv == null) continue;
                            Object curTag = iv.getTag(TAG_COVER_KEY);
                            if (key.equals(curTag)) {
                                iv.setImageBitmap(ready);
                                iv.setAlpha(0f);
                                iv.animate().alpha(1f).setDuration(140L).start();
                            }
                        }
                    }
                });
            }
        });
    }

    private static String resolvePreviewUrl(String modId, ExtraSettingsRepository.ModEntry entry) {
        String url = lookupInMap(previewUrlByKey, modId);
        if (!TextUtils.isEmpty(url)) {
            return url;
        }
        if (entry != null) {
            url = lookupInMap(previewUrlByKey, entry.pckName);
            if (!TextUtils.isEmpty(url)) return url;
            url = lookupInMap(previewUrlByKey, entry.displayName);
            if (!TextUtils.isEmpty(url)) return url;
            if (entry.manifestFile != null && entry.manifestFile.getParentFile() != null) {
                url = lookupInMap(previewUrlByKey, entry.manifestFile.getParentFile().getName());
                if (!TextUtils.isEmpty(url)) return url;
            }
            PathEntry pe = matchPathEntry(entry);
            if (pe != null && !TextUtils.isEmpty(pe.previewUrl)) {
                return pe.previewUrl;
            }
        }
        return "";
    }

    private static PathEntry matchPathEntry(ExtraSettingsRepository.ModEntry entry) {
        if (entry == null) {
            return null;
        }
        List<PathEntry> list = pathEntries;
        if (list.isEmpty()) {
            return null;
        }
        String modRel = normPath(entry.relativePath);
        String modDir = (entry.manifestFile != null && entry.manifestFile.getParentFile() != null)
            ? normPath(entry.manifestFile.getParentFile().getAbsolutePath())
            : "";
        for (PathEntry pe : list) {
            if (!TextUtils.isEmpty(pe.rootNorm) && !TextUtils.isEmpty(modDir)) {
                if (modDir.equals(pe.rootNorm) || modDir.startsWith(pe.rootNorm + "/")) {
                    return pe;
                }
            }
            if (!TextUtils.isEmpty(pe.relNorm) && !TextUtils.isEmpty(modRel)) {
                if (modRel.equals(pe.relNorm) || modRel.startsWith(pe.relNorm + "/") || modRel.contains(pe.relNorm)) {
                    return pe;
                }
            }
        }
        return null;
    }

    private static String findLocalCoverPath(ExtraSettingsRepository.ModEntry entry) {
        if (entry == null || entry.manifestFile == null) {
            return "";
        }
        File dir = entry.manifestFile.getParentFile();
        if (dir == null || !dir.isDirectory()) {
            return "";
        }
        String dirKey = dir.getAbsolutePath();
        if (LOCAL_COVER_PATH_CACHE.containsKey(dirKey)) {
            return LOCAL_COVER_PATH_CACHE.get(dirKey);
        }
        String found = "";
        for (String name : LOCAL_COVER_NAMES) {
            File cand = new File(dir, name);
            if (cand.isFile() && cand.length() > 0 && cand.length() <= MAX_BYTES) {
                found = cand.getAbsolutePath();
                break;
            }
        }
        LOCAL_COVER_PATH_CACHE.put(dirKey, found);
        return found;
    }

    private static String lookupInMap(Map<String, String> map, String key) {
        if (map == null || map.isEmpty() || TextUtils.isEmpty(key)) {
            return "";
        }
        String k = key.trim();
        String v = map.get(k);
        if (TextUtils.isEmpty(v)) {
            v = map.get(k.toLowerCase(Locale.ROOT));
        }
        return v == null ? "" : v;
    }

    private static String normPath(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return "";
        }
        String s = raw.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String normalizeUrl(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.startsWith("//")) {
            s = "https:" + s;
        }
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            return "";
        }
        return s;
    }

    private static OkHttpClient getOkHttpClient(Context ctx) {
        OkHttpClient cached = sharedOkHttp;
        if (cached != null) {
            return cached;
        }
        if (ctx == null) {
            return null;
        }
        try {
            SteamWorkshopCatalog catalog = new SteamWorkshopCatalog(ctx);
            OkHttpClient c = catalog.tabletHttpClient();
            if (c != null) {
                sharedOkHttp = c;
                return c;
            }
        } catch (Throwable t) {
            Log.w(TAG, "tabletHttpClient unavailable: " + t.getMessage());
        }
        return null;
    }

    private static Bitmap loadFromDiskOrNetwork(Context ctx, String urlStr) {
        File cacheFile = getDiskCacheFile(ctx, urlStr);
        if (cacheFile != null && cacheFile.isFile() && cacheFile.length() > 0) {
            Bitmap fromDisk = decodeSampledFile(cacheFile);
            if (fromDisk != null) {
                return fromDisk;
            }
            //noinspection ResultOfMethodCallIgnored
            cacheFile.delete();
        }
        byte[] bytes = downloadBytesOkHttp(ctx, urlStr);
        if (bytes == null || bytes.length == 0) {
            bytes = downloadBytesFallback(urlStr);
        }
        if (bytes == null || bytes.length == 0) {
            Log.w(TAG, "download failed for " + urlStr);
            return null;
        }
        if (cacheFile != null) {
            File parent = cacheFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            File tmp = new File(cacheFile.getAbsolutePath() + ".tmp");
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(tmp);
                fos.write(bytes);
                fos.flush();
                fos.close();
                fos = null;
                if (!tmp.renameTo(cacheFile)) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheFile.delete();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(cacheFile);
                }
            } catch (Throwable ignored) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            } finally {
                if (fos != null) {
                    try { fos.close(); } catch (Throwable ignored) {}
                }
            }
        }
        return decodeSampledBytes(bytes);
    }

    private static byte[] downloadBytesOkHttp(Context ctx, String urlStr) {
        OkHttpClient client = getOkHttpClient(ctx);
        if (client == null) {
            return null;
        }
        Response resp = null;
        try {
            Request req = new Request.Builder()
                .url(urlStr)
                .header("User-Agent", "Mozilla/5.0 Sts2PadLauncher/1.4.0")
                .build();
            resp = client.newCall(req).execute();
            if (resp == null || !resp.isSuccessful()) {
                return null;
            }
            ResponseBody body = resp.body();
            if (body == null) {
                return null;
            }
            byte[] data = body.bytes();
            if (data == null || data.length == 0 || data.length > MAX_BYTES) {
                return null;
            }
            return data;
        } catch (Throwable t) {
            Log.w(TAG, "okhttp failed: " + t.getMessage());
            return null;
        } finally {
            if (resp != null) {
                try { resp.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static byte[] downloadBytesFallback(String urlStr) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 Sts2PadLauncher/1.4.0");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                total += n;
                if (total > MAX_BYTES) {
                    return null;
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static Bitmap decodeSampledFile(File file) {
        if (file == null || !file.isFile() || file.length() <= 0) {
            return null;
        }
        FileInputStream fis = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            fis = new FileInputStream(file);
            BitmapFactory.decodeStream(fis, null, bounds);
            fis.close();
            fis = null;

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            fis = new FileInputStream(file);
            return BitmapFactory.decodeStream(fis, null, opts);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static Bitmap decodeSampledBytes(byte[] bytes) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int computeSampleSize(int w, int h) {
        int sample = 1;
        int target = Math.min(w, h);
        while (target / sample > MAX_THUMB_PX) {
            sample *= 2;
        }
        return sample;
    }

    private static File getDiskCacheFile(Context ctx, String urlStr) {
        if (ctx == null || TextUtils.isEmpty(urlStr)) {
            return null;
        }
        File dir = new File(ctx.getCacheDir(), "mod_covers");
        return new File(dir, sha1Hex(urlStr) + ".img");
    }

    private static String sha1Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] dig = md.digest(value.getBytes("UTF-8"));
            char[] hex = "0123456789abcdef".toCharArray();
            char[] out = new char[dig.length * 2];
            for (int i = 0; i < dig.length; i++) {
                int v = dig[i] & 0xFF;
                out[i * 2] = hex[v >>> 4];
                out[i * 2 + 1] = hex[v & 0x0F];
            }
            return new String(out);
        } catch (Throwable ignored) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static final class CoverPlaceholderDrawable extends Drawable {
        private final int[] palette;
        private final float radiusPx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();

        CoverPlaceholderDrawable(String seed, float radiusPx) {
            int hash = seed == null ? 0 : seed.hashCode();
            int idx = Math.abs(hash == Integer.MIN_VALUE ? 0 : hash) % PALETTES.length;
            this.palette = PALETTES[idx];
            this.radiusPx = radiusPx;

            stripePaint.setColor(Color.argb(14, 255, 255, 255));
            stripePaint.setStrokeWidth(1.5f);
            stripePaint.setStyle(Paint.Style.STROKE);

            strokePaint.setColor(Color.argb(28, 255, 255, 255));
            strokePaint.setStrokeWidth(1.5f);
            strokePaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) {
                return;
            }
            rect.set(b.left, b.top, b.right, b.bottom);
            clipPath.reset();
            clipPath.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);

            int save = canvas.save();
            canvas.clipPath(clipPath);

            paint.setShader(new LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                palette[0], palette[1], Shader.TileMode.CLAMP
            ));
            canvas.drawRect(rect, paint);

            float w = rect.width();
            float h = rect.height();
            float r1 = Math.max(w, h) * 0.72f;
            paint.setShader(new RadialGradient(
                rect.left + w * 0.30f, rect.top + h * 0.28f, r1,
                palette[2], Color.TRANSPARENT, Shader.TileMode.CLAMP
            ));
            canvas.drawRect(rect, paint);

            float r2 = Math.max(w, h) * 0.68f;
            paint.setShader(new RadialGradient(
                rect.left + w * 0.76f, rect.top + h * 0.74f, r2,
                palette[3], Color.TRANSPARENT, Shader.TileMode.CLAMP
            ));
            canvas.drawRect(rect, paint);
            paint.setShader(null);

            float step = Math.max(10f, w / 8f);
            for (float x = rect.left - h; x < rect.right + h; x += step) {
                canvas.drawLine(x, rect.top, x + h, rect.bottom, stripePaint);
            }

            canvas.restoreToCount(save);

            RectF strokeRect = new RectF(
                rect.left + 0.75f, rect.top + 0.75f,
                rect.right - 0.75f, rect.bottom - 0.75f
            );
            canvas.drawRoundRect(strokeRect, radiusPx, radiusPx, strokePaint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
