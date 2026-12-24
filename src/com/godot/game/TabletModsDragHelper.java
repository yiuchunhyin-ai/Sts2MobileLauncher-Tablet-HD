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
 * 1) 长按先给震动反馈，任何分支都不再静默失败；
 * 2) 分组桶（ModGroupBucket）直接取自基线列表数据 ModsPage.listItems，
 *    与卡片绑定时使用的 bucket / entry 是同一实例，落点校验（findBucket + contains）必然命中；
 * 3) 任何排序下都能拖：非「按更新时间」时先静默切换排序，再按 modId 重新定位卡片接着拖，
 *    不再出现「请先切换到按更新时间」这类阻断提示。
 */
public final class TabletModsDragHelper {
    private static final int TYPE_MOD = 2;
    private static final long[] SORT_RETRY_DELAYS = new long[] { 0L, 60L, 140L, 260L };

    private static Method sStartModDragBridge;
    private static Method sFindBucketBridge;
    private static Method sForMod;
    private static Field sCurrentBuckets;
    private static Field sRecyclerViewField;
    private static Field sListItemsField;
    private static Field sListItemTypeField;
    private static Field sListItemBucketField;
    private static Field sListItemEntryField;
    private static Field sBucketIdField;
    private static Class<?> sBucketClass;
    private static Class<?> sDragStateClass;
    private static Class<?> sListItemClass;
    private static boolean sBridgeUnavailable;

    private TabletModsDragHelper() {
    }

    /** 长按拖拽把手时调用；返回 true 表示拖拽已开始或已排队启动。 */
    public static boolean startDrag(final ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || handle == null || card == null || entry == null) {
            return false;
        }
        try {
            handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } catch (Throwable ignored) {
        }
        if (page.selectedModIds != null && !page.selectedModIds.isEmpty()) {
            // 多选模式下拖动会与批量选择冲突，保持基线行为：不拖拽
            return false;
        }

        final String modId = entry.modId;
        ItemMatch match = findItemMatch(page, modId);
        ExtraSettingsRepository.ModEntry dragEntry = match != null ? match.entry : entry;
        Object bucket = match != null ? match.bucket : null;

        String mode = TextUtils.isEmpty(page.sortMode) ? "installed" : page.sortMode;
        if ("installed".equals(mode)) {
            return startDragNow(page, handle, card, dragEntry, bucket);
        }

        // 名称/大小排序下拖动会被立即重排：先静默切回「按更新时间」，再重新定位卡片接着拖
        try {
            page.tabletSetSortMode("installed");
        } catch (Throwable ignored) {
        }
        final RecyclerView recyclerView = getRecyclerView(page);
        if (recyclerView == null || TextUtils.isEmpty(modId)) {
            toast(page, "已切换为按更新时间排序，请再次长按 ≡ 拖动", "已切換為按更新時間排序，請再次長按 ≡ 拖曳", "Switched to last-updated sort, long-press ≡ again");
            return false;
        }
        final boolean[] started = new boolean[] { false };
        for (int i = 0; i < SORT_RETRY_DELAYS.length; i++) {
            final boolean lastAttempt = i == SORT_RETRY_DELAYS.length - 1;
            recyclerView.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (started[0]) {
                        return;
                    }
                    DragSource source = findSourceByModId(page, recyclerView, modId);
                    if (source != null) {
                        started[0] = startDragNow(page, source.handle, source.card, source.entry, source.bucket);
                        return;
                    }
                    if (lastAttempt) {
                        toast(page, "已切换为按更新时间排序，请再次长按 ≡ 拖动", "已切換為按更新時間排序，請再次長按 ≡ 拖曳", "Switched to last-updated sort, long-press ≡ again");
                    }
                }
            }, SORT_RETRY_DELAYS[i]);
        }
        return true;
    }

    private static boolean startDragNow(ModsPage page, View handle, View card, ExtraSettingsRepository.ModEntry entry, Object bucket) {
        if (handle == null || card == null || entry == null) {
            return false;
        }
        Object resolved = bucket != null ? bucket : resolveBucket(page, entry);
        if (resolved == null) {
            toast(page, "拖拽暂不可用，请重试", "拖曳暫不可用，請重試", "Dragging is unavailable, please retry");
            return false;
        }
        // 落点时基线会用 bucket.id 重新 findBucket，若当前列表里没有同 id 的桶则补登记
        ensureBucketRegistered(page, resolved);
        if (startDirect(handle, card, entry, resolved)) {
            return true;
        }
        if (startViaBridge(page, handle, card, entry, resolved)) {
            return true;
        }
        toast(page, "拖拽启动失败，请重试", "拖曳啟動失敗，請重試", "Failed to start dragging, please retry");
        return false;
    }

    /** 按「列表项自带 bucket → 分组 id → 固定分组 id」的顺序解析分组桶。 */
    private static Object resolveBucket(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        Object bucket = findBucketInCurrentBuckets(page, entry);
        if (bucket != null) {
            return bucket;
        }
        try {
            bucket = findBucketByGroupId(page, page.tabletGroupIdForEntry(entry));
            if (bucket != null) {
                return bucket;
            }
        } catch (Throwable ignored) {
        }
        bucket = findBucketByGroupId(page, "__root__");
        if (bucket == null) {
            bucket = findBucketByGroupId(page, "content");
        }
        if (bucket == null) {
            bucket = findBucketByGroupId(page, "core");
        }
        return bucket;
    }

    private static Object findBucketInCurrentBuckets(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        List<?> buckets = currentBuckets(page);
        if (buckets == null) {
            return null;
        }
        String modId = entry.modId;
        for (Object candidate : buckets) {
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
                    return candidate;
                }
                if (!TextUtils.isEmpty(modId) && modId.equals(candidateEntry.modId)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static void ensureBucketRegistered(ModsPage page, Object bucket) {
        try {
            List<Object> buckets = currentBuckets(page);
            if (buckets == null || bucket == null) {
                return;
            }
            String id = bucketId(bucket);
            if (TextUtils.isEmpty(id)) {
                return;
            }
            for (Object existing : buckets) {
                if (id.equals(bucketId(existing))) {
                    return;
                }
            }
            buckets.add(bucket);
        } catch (Throwable ignored) {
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

    /** 兜底：按分组 id 调用基线 findBucket。 */
    private static Object findBucketByGroupId(ModsPage page, String groupId) {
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

    /** 在基线列表数据里按 modId 找到对应的分组桶与同实例条目。 */
    private static ItemMatch findItemMatch(ModsPage page, String modId) {
        if (TextUtils.isEmpty(modId)) {
            return null;
        }
        List<?> items = listItems(page);
        if (items == null) {
            return null;
        }
        for (Object item : items) {
            if (!isModItem(item)) {
                continue;
            }
            ExtraSettingsRepository.ModEntry candidate = itemEntry(item);
            if (candidate == null || !modId.equals(candidate.modId)) {
                continue;
            }
            Object bucket = itemBucket(item);
            if (bucket != null) {
                return new ItemMatch(bucket, candidate);
            }
        }
        return null;
    }

    /** 切换排序后列表会重建：按 adapter position 对应 listItems，再按 modId 找到新卡片与把手。 */
    private static DragSource findSourceByModId(ModsPage page, RecyclerView recyclerView, String modId) {
        if (recyclerView == null || TextUtils.isEmpty(modId)) {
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
            Object item = itemAt(page, position);
            if (item == null || !isModItem(item)) {
                continue;
            }
            ExtraSettingsRepository.ModEntry candidate = itemEntry(item);
            if (candidate == null || !modId.equals(candidate.modId)) {
                continue;
            }
            View handle = child.findViewWithTag("drag_handle");
            if (handle == null) {
                continue;
            }
            return new DragSource(child, handle, candidate, itemBucket(item));
        }
        return null;
    }

    private static List<?> listItems(ModsPage page) {
        try {
            if (sListItemsField == null) {
                Field field = ModsPage.class.getDeclaredField("listItems");
                field.setAccessible(true);
                sListItemsField = field;
            }
            Object value = sListItemsField.get(page);
            return value instanceof List ? (List<?>) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object itemAt(ModsPage page, int position) {
        List<?> items = listItems(page);
        if (items == null || position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    private static Class<?> listItemClass() throws ClassNotFoundException {
        if (sListItemClass == null) {
            sListItemClass = Class.forName("com.godot.game.ModsPage$ListItem");
        }
        return sListItemClass;
    }

    private static boolean isModItem(Object item) {
        try {
            if (item == null) {
                return false;
            }
            if (sListItemTypeField == null) {
                Field field = listItemClass().getDeclaredField("type");
                field.setAccessible(true);
                sListItemTypeField = field;
            }
            return sListItemTypeField.getInt(item) == TYPE_MOD;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object itemBucket(Object item) {
        try {
            if (item == null) {
                return null;
            }
            if (sListItemBucketField == null) {
                Field field = listItemClass().getDeclaredField("bucket");
                field.setAccessible(true);
                sListItemBucketField = field;
            }
            return sListItemBucketField.get(item);
        } catch (Throwable t) {
            return null;
        }
    }

    private static ExtraSettingsRepository.ModEntry itemEntry(Object item) {
        try {
            if (item == null) {
                return null;
            }
            if (sListItemEntryField == null) {
                Field field = listItemClass().getDeclaredField("entry");
                field.setAccessible(true);
                sListItemEntryField = field;
            }
            Object entry = sListItemEntryField.get(item);
            return entry instanceof ExtraSettingsRepository.ModEntry ? (ExtraSettingsRepository.ModEntry) entry : null;
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> currentBuckets(ModsPage page) {
        try {
            if (sCurrentBuckets == null) {
                Field field = ModsPage.class.getDeclaredField("currentBuckets");
                field.setAccessible(true);
                sCurrentBuckets = field;
            }
            Object value = sCurrentBuckets.get(page);
            return value instanceof List ? (List<Object>) value : null;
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

    private static String bucketId(Object bucket) {
        try {
            if (bucket == null) {
                return null;
            }
            if (sBucketIdField == null) {
                Field field = bucket.getClass().getDeclaredField("id");
                field.setAccessible(true);
                sBucketIdField = field;
            }
            Object value = sBucketIdField.get(bucket);
            return value instanceof String ? (String) value : null;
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

    private static final class ItemMatch {
        final Object bucket;
        final ExtraSettingsRepository.ModEntry entry;

        ItemMatch(Object bucket, ExtraSettingsRepository.ModEntry entry) {
            this.bucket = bucket;
            this.entry = entry;
        }
    }

    private static final class DragSource {
        final View card;
        final View handle;
        final ExtraSettingsRepository.ModEntry entry;
        final Object bucket;

        DragSource(View card, View handle, ExtraSettingsRepository.ModEntry entry, Object bucket) {
            this.card = card;
            this.handle = handle;
            this.entry = entry;
            this.bucket = bucket;
        }
    }
}
