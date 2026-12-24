package com.godot.game;

import android.content.ClipData;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Toast;

import androidx.recyclerview.widget.RecyclerView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * 模组卡片长按拖拽排序：
 * 1) 长按先给震动反馈，避免任何分支静默失败；
 * 2) 排序不是「按更新时间」时，先切换排序，下一帧按 modId 重新定位卡片再启动拖拽，
 *    避免同步重建列表把长按手势的源 View 回收导致 startDragAndDrop 返回 false；
 * 3) 启动优先直接构造 DragState + startDragAndDrop，失败再回退基线合成桥。
 */
public final class TabletModsDragHelper {
    private static Method sStartModDragBridge;
    private static Method sFindBucketBridge;
    private static Method sForMod;
    private static Field sCurrentBuckets;
    private static Field sRecyclerViewField;
    private static Field sListItemEntryField;
    private static Class<?> sBucketClass;
    private static Class<?> sDragStateClass;
    private static boolean sBridgeUnavailable;

    private TabletModsDragHelper() {
    }

    /** 长按拖拽把手时调用；返回 true 表示拖拽已开始或已排队启动。 */
    public static boolean startDrag(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || handle == null || card == null || entry == null) {
            return false;
        }
        try {
            handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } catch (Throwable ignored) {
        }
        if (page.selectedModIds != null && !page.selectedModIds.isEmpty()) {
            return false;
        }
        String mode = TextUtils.isEmpty(page.sortMode) ? "installed" : page.sortMode;
        if ("installed".equals(mode)) {
            return startDragNow(page, handle, card, entry);
        }
        // 名称/大小排序下拖动会被立即重排：先切排序，下一帧重新定位卡片再拖
        final String modId = entry.modId;
        try {
            page.tabletSetSortMode("installed");
        } catch (Throwable ignored) {
        }
        final RecyclerView recyclerView = getRecyclerView(page);
        if (recyclerView == null) {
            toast(page, "已切换为按更新时间，请再次长按 ≡ 拖动", "已切換為按更新時間，請再次長按 ≡ 拖曳", "Switched to last-updated sort, long-press ≡ again");
            return false;
        }
        recyclerView.postDelayed(new Runnable() {
            @Override
            public void run() {
                DragSource source = findSourceByModId(recyclerView, modId);
                if (source == null) {
                    toast(page, "已切换为按更新时间，请再次长按 ≡ 拖动", "已切換為按更新時間，請再次長按 ≡ 拖曳", "Switched to last-updated sort, long-press ≡ again");
                    return;
                }
                startDragNow(page, source.handle, source.card, source.entry);
            }
        }, 80L);
        return true;
    }

    private static boolean startDragNow(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry) {
        if (handle == null || card == null || entry == null) {
            return false;
        }
        // 列表 item 与分组桶内的条目可能不是同一个实例，按 modId 对齐后再拖，
        // 否则落点处理里的 entries.contains(entry) 会判定失败、表现为「拖了没反应」
        BucketMatch match = findBucketMatch(page, entry);
        Object bucket = match != null ? match.bucket : null;
        ExtraSettingsRepository.ModEntry dragEntry = match != null ? match.entry : entry;
        if (bucket == null) {
            bucket = findBucketByGroupId(page, entry);
        }
        if (bucket == null) {
            bucket = findBucketByGroupId(page, entry, "content");
        }
        if (bucket == null) {
            bucket = findBucketByGroupId(page, entry, "core");
        }
        if (bucket == null) {
            bucket = findBucketByGroupId(page, entry, "default");
        }
        if (bucket == null) {
            toast(page, "当前列表无法拖拽，请切换到「按更新时间」后重试", "目前清單無法拖曳，請切換到「按更新時間」後重試", "Cannot start dragging, switch to last-updated sort and retry");
            return false;
        }
        if (startDirect(handle, card, dragEntry, bucket)) {
            return true;
        }
        if (startViaBridge(page, handle, card, dragEntry, bucket)) {
            return true;
        }
        toast(page, "拖拽启动失败，请重试", "拖曳啟動失敗，請重試", "Failed to start dragging, please retry");
        return false;
    }

    /** 在 currentBuckets 中按「同一实例」优先、其次按 modId 找到条目所属分组。 */
    private static BucketMatch findBucketMatch(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        List<?> buckets = currentBuckets(page);
        if (buckets == null) {
            return null;
        }
        String modId = entry.modId;
        BucketMatch byModId = null;
        for (Object candidate : buckets) {
            if (candidate == null) {
                continue;
            }
            List<?> entries = bucketEntries(candidate);
            if (entries == null) {
                continue;
            }
            for (Object raw : entries) {
                if (!(raw instanceof ExtraSettingsRepository.ModEntry)) {
                    continue;
                }
                ExtraSettingsRepository.ModEntry candidateEntry = (ExtraSettingsRepository.ModEntry) raw;
                if (candidateEntry == entry) {
                    return new BucketMatch(candidate, candidateEntry);
                }
                if (byModId == null && !TextUtils.isEmpty(modId) && modId.equals(candidateEntry.modId)) {
                    byModId = new BucketMatch(candidate, candidateEntry);
                }
            }
        }
        return byModId;
    }

    private static List<?> currentBuckets(ModsPage page) {
        try {
            if (sCurrentBuckets == null) {
                Field field = ModsPage.class.getDeclaredField("currentBuckets");
                field.setAccessible(true);
                sCurrentBuckets = field;
            }
            Object value = sCurrentBuckets.get(page);
            return value instanceof List ? (List<?>) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static List<?> bucketEntries(Object bucket) {
        try {
            Field entriesField = bucket.getClass().getDeclaredField("entries");
            entriesField.setAccessible(true);
            Object entries = entriesField.get(bucket);
            return entries instanceof List ? (List<?>) entries : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean startDirect(View handle, View card, ExtraSettingsRepository.ModEntry entry, Object bucket) {
        try {
            Object state = buildDragState(entry, bucket);
            if (state == null) {
                return false;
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

    /** 兜底：按 entry 当前所属分组 id 调用基线 findBucket，解决列表实例与 bucket 条目不同实例的情况。 */
    private static Object findBucketByGroupId(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        try {
            return findBucketByGroupId(page, entry, page.tabletGroupIdForEntry(entry));
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object findBucketByGroupId(ModsPage page, ExtraSettingsRepository.ModEntry entry, String groupId) {
        if (TextUtils.isEmpty(groupId)) {
            return null;
        }
        try {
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

    private static RecyclerView getRecyclerView(ModsPage page) {
        try {
            if (sRecyclerViewField == null) {
                Field field = ModsPage.class.getDeclaredField("recyclerView");
                field.setAccessible(true);
                sRecyclerViewField = field;
            }
            Object value = sRecyclerViewField.get(page);
            return value instanceof RecyclerView ? (RecyclerView) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static DragSource findSourceByModId(RecyclerView recyclerView, String modId) {
        if (recyclerView == null || TextUtils.isEmpty(modId) || recyclerView.getAdapter() == null) {
            return null;
        }
        for (int i = 0; i < recyclerView.getChildCount(); i++) {
            View child = recyclerView.getChildAt(i);
            if (child == null) {
                continue;
            }
            int position = recyclerView.getChildAdapterPosition(child);
            if (position == RecyclerView.NO_POSITION) {
                continue;
            }
            ExtraSettingsRepository.ModEntry entry = entryAt(recyclerView, position);
            if (entry == null || !modId.equals(entry.modId)) {
                continue;
            }
            View card = child;
            View handle = card.findViewWithTag("drag_handle");
            if (handle != null) {
                return new DragSource(card, handle, entry);
            }
        }
        return null;
    }

    private static ExtraSettingsRepository.ModEntry entryAt(RecyclerView recyclerView, int position) {
        try {
            Object adapter = recyclerView.getAdapter();
            if (adapter == null) {
                return null;
            }
            // ModsListAdapter#getItem(int) 为基线实现，按名称反射取值，避免依赖具体适配器类型
            Method getItem = adapter.getClass().getMethod("getItem", int.class);
            Object item = getItem.invoke(adapter, position);
            if (item == null) {
                return null;
            }
            if (sListItemEntryField == null) {
                Field field = Class.forName("com.godot.game.ModsPage$ListItem").getDeclaredField("entry");
                field.setAccessible(true);
                sListItemEntryField = field;
            }
            Object entry = sListItemEntryField.get(item);
            return entry instanceof ExtraSettingsRepository.ModEntry ? (ExtraSettingsRepository.ModEntry) entry : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void toast(ModsPage page, String zh, String zhTw, String en) {
        try {
            if (page != null && page.context != null) {
                Toast.makeText(page.context, TabletUiHelper.tr(page.context, zh, zhTw, en), Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class DragSource {
        final View card;
        final View handle;
        final ExtraSettingsRepository.ModEntry entry;

        DragSource(View card, View handle, ExtraSettingsRepository.ModEntry entry) {
            this.card = card;
            this.handle = handle;
            this.entry = entry;
        }
    }

    private static final class BucketMatch {
        final Object bucket;
        final ExtraSettingsRepository.ModEntry entry;

        BucketMatch(Object bucket, ExtraSettingsRepository.ModEntry entry) {
            this.bucket = bucket;
            this.entry = entry;
        }
    }
}
