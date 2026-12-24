package com.godot.game;

import android.content.ClipData;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 模组卡片长按拖拽排序：
 * 1) 优先直接构造 DragState 并 startDragAndDrop，完全复用基线的拖放与顺序持久化；
 * 2) 失败时回退到基线私有合成桥 {@code -$$Nest$mstartModDrag}；
 * 3) 拖拽前自动切回「按更新时间」排序，避免拖动后被名称/大小排序立刻打回原位。
 */
public final class TabletModsDragHelper {
    private static Method sStartModDragBridge;
    private static Method sFindBucketBridge;
    private static Method sForMod;
    private static Field sCurrentBuckets;
    private static Class<?> sBucketClass;
    private static Class<?> sDragStateClass;
    private static boolean sBridgeUnavailable;

    private TabletModsDragHelper() {
    }

    /** 长按拖拽把手时调用；返回 true 表示拖拽已开始。 */
    public static boolean startDrag(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || handle == null || card == null || entry == null) {
            return false;
        }
        // 名称/大小排序下拖动会被立即重排，先切回按更新时间
        try {
            if (!TextUtils.isEmpty(page.sortMode) && !"installed".equals(page.sortMode)) {
                page.tabletSetSortMode("installed");
            }
        } catch (Throwable ignored) {
        }
        if (page.selectedModIds != null && !page.selectedModIds.isEmpty()) {
            return false;
        }
        Object bucket = findBucket(page, entry);
        if (bucket == null) {
            bucket = findBucketByGroupId(page, entry);
        }
        if (bucket == null) {
            return false;
        }
        if (startDirect(handle, card, entry, bucket)) {
            return true;
        }
        return startViaBridge(page, handle, card, entry, bucket);
    }

    private static boolean startDirect(View handle, View card, ExtraSettingsRepository.ModEntry entry, Object bucket) {
        try {
            Object state = buildDragState(entry, bucket);
            if (state == null) {
                return false;
            }
            try {
                handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            } catch (Throwable ignored) {
            }
            ClipData clip = ClipData.newPlainText("mod_id", entry.modId != null ? entry.modId : "");
            View.DragShadowBuilder shadow = new View.DragShadowBuilder(card);
            return handle.startDragAndDrop(clip, shadow, state, 0);
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object buildDragState(ExtraSettingsRepository.ModEntry entry, Object bucket) {
        try {
            if (sDragStateClass == null) {
                sDragStateClass = Class.forName("com.godot.game.ModsPage$DragState");
            }
            if (sBucketClass == null) {
                sBucketClass = Class.forName("com.godot.game.ModsPage$ModGroupBucket");
            }
            if (sForMod == null) {
                Method method = sDragStateClass.getDeclaredMethod("forMod", ExtraSettingsRepository.ModEntry.class, sBucketClass);
                method.setAccessible(true);
                sForMod = method;
            }
            return sForMod.invoke(null, entry, bucket);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean startViaBridge(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry, Object bucket) {
        if (sBridgeUnavailable) {
            return false;
        }
        try {
            if (sStartModDragBridge == null) {
                if (sBucketClass == null) {
                    sBucketClass = Class.forName("com.godot.game.ModsPage$ModGroupBucket");
                }
                Method method = ModsPage.class.getDeclaredMethod(
                    "-$$Nest$mstartModDrag",
                    ModsPage.class,
                    View.class,
                    View.class,
                    sBucketClass,
                    ExtraSettingsRepository.ModEntry.class
                );
                method.setAccessible(true);
                sStartModDragBridge = method;
            }
            Object result = sStartModDragBridge.invoke(null, page, handle, card, bucket, entry);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            sBridgeUnavailable = true;
            return false;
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

    /** 兜底：按 entry 当前所属分组 id 调用基线 findBucket，解决列表实例与 bucket 条目不同实例的情况。 */
    private static Object findBucketByGroupId(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        try {
            String groupId = page.tabletGroupIdForEntry(entry);
            if (TextUtils.isEmpty(groupId)) {
                return null;
            }
            if (sFindBucketBridge == null) {
                Method method = ModsPage.class.getDeclaredMethod("-$$Nest$mfindBucket", ModsPage.class, String.class);
                method.setAccessible(true);
                sFindBucketBridge = method;
            }
            return sFindBucketBridge.invoke(null, page, groupId);
        } catch (Throwable t) {
            return null;
        }
    }
}
