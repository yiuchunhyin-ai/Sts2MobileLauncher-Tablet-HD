package com.godot.game;

import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 模组卡片长按拖拽排序：复用基线 ModsPage 自带的拖拽实现（含分组/顺序持久化），
 * 通过反射调用其私有合成桥 {@code -$$Nest$mstartModDrag}，避免重写排序逻辑。
 */
public final class TabletModsDragHelper {
    private static Method sStartModDrag;
    private static Field sCurrentBuckets;
    private static boolean sUnavailable;

    private TabletModsDragHelper() {
    }

    /** 长按拖拽把手时调用；返回 true 表示拖拽已开始。 */
    public static boolean startDrag(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || handle == null || card == null || entry == null || sUnavailable) {
            return false;
        }
        try {
            Object bucket = findBucket(page, entry);
            if (bucket == null) {
                return false;
            }
            Method method = resolveStartModDrag();
            if (method == null) {
                return false;
            }
            Object result = method.invoke(null, page, handle, card, bucket, entry);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Method resolveStartModDrag() {
        if (sStartModDrag != null) {
            return sStartModDrag;
        }
        if (sUnavailable) {
            return null;
        }
        try {
            Class<?> bucketClass = Class.forName("com.godot.game.ModsPage$ModGroupBucket");
            Method method = ModsPage.class.getDeclaredMethod(
                "-$$Nest$mstartModDrag",
                ModsPage.class,
                View.class,
                View.class,
                bucketClass,
                ExtraSettingsRepository.ModEntry.class
            );
            method.setAccessible(true);
            sStartModDrag = method;
            return method;
        } catch (Throwable t) {
            sUnavailable = true;
            return null;
        }
    }

    private static Object findBucket(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        try {
            if (sCurrentBuckets == null) {
                Field field = ModsPage.class.getDeclaredField("currentBuckets");
                field.setAccessible(true);
                sCurrentBuckets = field;
            }
            Object value = sCurrentBuckets.get(page);
            if (!(value instanceof List)) {
                return null;
            }
            List<?> buckets = (List<?>) value;
            for (Object candidate : buckets) {
                if (candidate == null) {
                    continue;
                }
                try {
                    Field entriesField = candidate.getClass().getDeclaredField("entries");
                    entriesField.setAccessible(true);
                    Object entries = entriesField.get(candidate);
                    if (entries instanceof List && ((List<?>) entries).contains(entry)) {
                        return candidate;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
