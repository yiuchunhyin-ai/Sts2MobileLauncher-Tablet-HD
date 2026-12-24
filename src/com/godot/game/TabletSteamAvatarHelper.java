package com.godot.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 工坊侧栏账号行头像：
 * 1) 通过 SteamAuthStore 快照拿到 steamId64，优先读本地缓存头像；
 * 2) 无缓存时拉取 steamcommunity 个人资料 XML 的 avatarMedium/avatarFull 并落盘；
 * 3) 拉取失败保持原 Steam 图标，不影响账号行点击。
 */
public final class TabletSteamAvatarHelper {
    private static final String DIR_NAME = "workshop";
    private static final String TAG_AVATAR = "steam_avatar_iv";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36";
    private static final HashMap<String, Bitmap> MEMORY = new HashMap<>();
    private static final HashSet<String> INFLIGHT = new HashSet<>();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sts2-steam-avatar");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TabletSteamAvatarHelper() {
    }

    /** 由工坊抽屉账号行（iconCircle 返回的红色 Steam 圆）调用，异步替换为真实头像。 */
    public static void attach(final Context context, final View circleView) {
        if (context == null || !(circleView instanceof ViewGroup)) {
            return;
        }
        final String steamId = readSteamId64(context);
        if (TextUtils.isEmpty(steamId)) {
            return;
        }
        Bitmap cached = MEMORY.get(steamId);
        if (cached != null) {
            applyAvatar(context, (ViewGroup) circleView, cached);
            return;
        }
        final File cacheFile = avatarFile(context, steamId);
        if (cacheFile.isFile()) {
            Bitmap fileBitmap = BitmapFactory.decodeFile(cacheFile.getAbsolutePath());
            if (fileBitmap != null) {
                MEMORY.put(steamId, fileBitmap);
                applyAvatar(context, (ViewGroup) circleView, fileBitmap);
                return;
            }
        }
        synchronized (INFLIGHT) {
            if (!INFLIGHT.add(steamId)) {
                return;
            }
        }
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final Bitmap avatar = fetchAvatar(steamId, cacheFile);
                    if (avatar == null) {
                        return;
                    }
                    MEMORY.put(steamId, avatar);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (circleView.isAttachedToWindow()) {
                                applyAvatar(context, (ViewGroup) circleView, avatar);
                            }
                        }
                    });
                } finally {
                    synchronized (INFLIGHT) {
                        INFLIGHT.remove(steamId);
                    }
                }
            }
        });
    }

    private static void applyAvatar(Context context, ViewGroup holder, Bitmap bitmap) {
        if (context == null || holder == null || bitmap == null) {
            return;
        }
        try {
            View existing = holder.findViewWithTag(TAG_AVATAR);
            if (!(existing instanceof ImageView)) {
                for (int i = 0; i < holder.getChildCount(); i++) {
                    View child = holder.getChildAt(i);
                    if (!TAG_AVATAR.equals(child.getTag())) {
                        child.setVisibility(View.GONE);
                    }
                }
                ImageView avatar = new ImageView(context);
                avatar.setTag(TAG_AVATAR);
                avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
                holder.addView(avatar, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ));
                existing = avatar;
            }
            final float radius = holder.getWidth() > 0 ? holder.getWidth() / 2f : ExtraSettingsUi.dp(context, 24);
            holder.setClipToOutline(true);
            holder.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                        Math.min(radius, Math.min(view.getWidth(), view.getHeight()) / 2f));
                }
            });
            ((ImageView) existing).setImageBitmap(bitmap);
            existing.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
        }
    }

    private static String readSteamId64(Context context) {
        try {
            Class<?> store = Class.forName("com.godot.game.steam.auth.SteamAuthStore");
            Object snap = store.getMethod("readSnapshot", Context.class).invoke(null, context);
            if (snap == null) {
                return "";
            }
            Object id = snap.getClass().getField("steamId64").get(snap);
            String value = id != null ? String.valueOf(id).trim() : "";
            return "null".equals(value) ? "" : value;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static File avatarFile(Context context, String steamId) {
        File dir = new File(context.getFilesDir(), DIR_NAME);
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return new File(dir, "avatar_" + steamId + ".png");
    }

    private static Bitmap fetchAvatar(String steamId, File cacheFile) {
        Bitmap bitmap = null;
        try {
            OkHttpClient client = TabletWorkshopCacheHelper.getSharedClient();
            String profileUrl = "https://steamcommunity.com/profiles/" + steamId + "/?xml=1";
            String avatarUrl = "";
            Request profileReq = new Request.Builder()
                .url(profileUrl)
                .header("User-Agent", USER_AGENT)
                .build();
            Response profileResp = client.newCall(profileReq).execute();
            try {
                if (profileResp.isSuccessful() && profileResp.body() != null) {
                    String xml = profileResp.body().string();
                    avatarUrl = extractTag(xml, "avatarMedium");
                    if (TextUtils.isEmpty(avatarUrl)) {
                        avatarUrl = extractTag(xml, "avatarFull");
                    }
                    if (TextUtils.isEmpty(avatarUrl)) {
                        avatarUrl = extractTag(xml, "avatar");
                    }
                }
            } finally {
                profileResp.close();
            }
            if (TextUtils.isEmpty(avatarUrl)) {
                return null;
            }
            Request imageReq = new Request.Builder()
                .url(avatarUrl)
                .header("User-Agent", USER_AGENT)
                .build();
            Response imageResp = client.newCall(imageReq).execute();
            try {
                if (!imageResp.isSuccessful() || imageResp.body() == null) {
                    return null;
                }
                ResponseBody body = imageResp.body();
                byte[] raw = readAll(body);
                bitmap = decodeSquare(raw, 144);
                if (bitmap != null && cacheFile != null) {
                    writePng(bitmap, cacheFile);
                }
            } finally {
                imageResp.close();
            }
        } catch (Throwable ignored) {
        }
        return bitmap;
    }

    private static byte[] readAll(ResponseBody body) throws Exception {
        if (body == null) {
            return new byte[0];
        }
        byte[] all = body.bytes();
        return all != null ? all : new byte[0];
    }

    private static Bitmap decodeSquare(byte[] raw, int targetPx) {
        if (raw == null || raw.length == 0) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
        int sample = 1;
        int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
        while (maxSide / sample > Math.max(96, targetPx)) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
    }

    private static void writePng(Bitmap bitmap, File target) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(target);
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
        } catch (Throwable ignored) {
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static String extractTag(String xml, String tag) {
        if (TextUtils.isEmpty(xml) || TextUtils.isEmpty(tag)) {
            return "";
        }
        try {
            int start = xml.indexOf("<" + tag + ">");
            if (start < 0) {
                return "";
            }
            start += tag.length() + 2;
            int end = xml.indexOf("</" + tag + ">", start);
            if (end <= start) {
                return "";
            }
            String value = xml.substring(start, end).trim();
            if (value.startsWith("<![CDATA[")) {
                int cdataEnd = value.indexOf("]]>");
                if (cdataEnd > 9) {
                    value = value.substring(9, cdataEnd);
                }
            }
            return value.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
