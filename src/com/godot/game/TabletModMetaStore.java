package com.godot.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 模组本地元数据持久化：
 * 1) favorite_mod_ids：收藏 / 置顶的模组 ID；
 * 2) seen_mod_ids / new_mod_ids：自动检测新导入模组并标记「新」徽章，查看详情后自动清除；
 * 3) whats_new_version：记录已展示过更新说明的版本号。
 */
public final class TabletModMetaStore {
    private static final String PREFS = "tablet_mod_meta";
    private static final String KEY_FAVORITES = "favorite_mod_ids";
    private static final String KEY_SEEN_INIT = "seen_initialized";
    private static final String KEY_SEEN_IDS = "seen_mod_ids";
    private static final String KEY_NEW_IDS = "new_mod_ids";
    private static final String KEY_WHATS_NEW_VER = "whats_new_shown_version";

    private TabletModMetaStore() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- 收藏 / 置顶 ----------

    public static Set<String> getFavorites(Context ctx) {
        if (ctx == null) {
            return new HashSet<>();
        }
        Set<String> raw = prefs(ctx).getStringSet(KEY_FAVORITES, null);
        return raw == null ? new HashSet<String>() : new HashSet<>(raw);
    }

    public static boolean isFavorite(Context ctx, String modId) {
        if (ctx == null || TextUtils.isEmpty(modId)) {
            return false;
        }
        Set<String> raw = prefs(ctx).getStringSet(KEY_FAVORITES, null);
        return raw != null && raw.contains(modId.trim());
    }

    public static boolean toggleFavorite(Context ctx, String modId) {
        if (ctx == null || TextUtils.isEmpty(modId)) {
            return false;
        }
        String key = modId.trim();
        Set<String> next = getFavorites(ctx);
        boolean nowFav;
        if (next.contains(key)) {
            next.remove(key);
            nowFav = false;
        } else {
            next.add(key);
            nowFav = true;
        }
        prefs(ctx).edit().putStringSet(KEY_FAVORITES, next).apply();
        return nowFav;
    }

    // ---------- 新导入徽章 ----------

    /**
     * 每次模组扫描完成后调用：
     * - 首次建立基线（把已有模组全记入 seen，不全部标「新」）；
     * - 之后发现的未知 modId 自动标入 new_mod_ids，查看详情后自动清除。
     */
    public static void syncScannedMods(Context ctx, List<ExtraSettingsRepository.ModEntry> mods) {
        if (ctx == null || mods == null) {
            return;
        }
        SharedPreferences sp = prefs(ctx);
        Set<String> currentIds = new HashSet<>();
        for (ExtraSettingsRepository.ModEntry e : mods) {
            if (e != null && !TextUtils.isEmpty(e.modId)) {
                currentIds.add(e.modId.trim());
            }
        }
        boolean initialized = sp.getBoolean(KEY_SEEN_INIT, false);
        if (!initialized) {
            sp.edit()
                .putBoolean(KEY_SEEN_INIT, true)
                .putStringSet(KEY_SEEN_IDS, currentIds)
                .putStringSet(KEY_NEW_IDS, new HashSet<String>())
                .apply();
            return;
        }
        Set<String> seen = copySet(sp.getStringSet(KEY_SEEN_IDS, null));
        Set<String> newly = copySet(sp.getStringSet(KEY_NEW_IDS, null));
        boolean changed = false;

        for (String id : currentIds) {
            if (!seen.contains(id)) {
                seen.add(id);
                newly.add(id);
                changed = true;
            }
        }
        // 已卸载的 mod 从 new 中移除
        if (newly.retainAll(currentIds)) {
            changed = true;
        }
        // 也把已卸载的从 seen 移除，避免日后重新安装时不算新
        if (seen.retainAll(currentIds)) {
            changed = true;
        }
        if (changed) {
            sp.edit()
                .putStringSet(KEY_SEEN_IDS, seen)
                .putStringSet(KEY_NEW_IDS, newly)
                .apply();
        }
    }

    public static Set<String> getNewModIds(Context ctx) {
        if (ctx == null) {
            return new HashSet<>();
        }
        return copySet(prefs(ctx).getStringSet(KEY_NEW_IDS, null));
    }

    public static boolean isNew(Context ctx, String modId) {
        if (ctx == null || TextUtils.isEmpty(modId)) {
            return false;
        }
        Set<String> raw = prefs(ctx).getStringSet(KEY_NEW_IDS, null);
        return raw != null && raw.contains(modId.trim());
    }

    public static void clearNew(Context ctx, String modId) {
        if (ctx == null || TextUtils.isEmpty(modId)) {
            return;
        }
        SharedPreferences sp = prefs(ctx);
        Set<String> newly = copySet(sp.getStringSet(KEY_NEW_IDS, null));
        if (newly.remove(modId.trim())) {
            sp.edit().putStringSet(KEY_NEW_IDS, newly).apply();
        }
    }

    public static void markNew(Context ctx, Collection<String> modIds) {
        if (ctx == null || modIds == null || modIds.isEmpty()) {
            return;
        }
        SharedPreferences sp = prefs(ctx);
        Set<String> newly = copySet(sp.getStringSet(KEY_NEW_IDS, null));
        boolean changed = false;
        for (String id : modIds) {
            if (!TextUtils.isEmpty(id) && newly.add(id.trim())) {
                changed = true;
            }
        }
        if (changed) {
            sp.edit().putStringSet(KEY_NEW_IDS, newly).apply();
        }
    }

    // ---------- What's New 版本说明 ----------

    public static String getLastWhatsNewVersion(Context ctx) {
        if (ctx == null) {
            return "";
        }
        return prefs(ctx).getString(KEY_WHATS_NEW_VER, "");
    }

    public static void setLastWhatsNewVersion(Context ctx, String versionName) {
        if (ctx == null) {
            return;
        }
        prefs(ctx).edit().putString(KEY_WHATS_NEW_VER, versionName == null ? "" : versionName).apply();
    }

    private static Set<String> copySet(Set<String> raw) {
        return raw == null ? new HashSet<String>() : new HashSet<>(raw);
    }
}
