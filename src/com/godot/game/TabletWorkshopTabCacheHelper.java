package com.godot.game;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 创意工坊列表快照缓存：
 * 1) 左侧「浏览」入口（全部 MOD / 已订阅 / 浏览记录 / 已收藏）与分类标签互相切换时，
 *    优先恢复上次真正加载过的列表与滚动位置，不再自动联网刷新；
 * 2) 只有从未加载过的条件才回退到首次加载；
 * 3) 顶栏刷新按钮 / 下拉刷新会先失效当前条件缓存，保证拿到最新数据。
 */
public final class TabletWorkshopTabCacheHelper {
    private static final int MAX_ENTRIES = 8;

    private static final WeakHashMap<SteamWorkshopActivity, Session> SESSIONS = new WeakHashMap<>();

    private static final class Snapshot {
        final List<SteamWorkshopCatalog.Item> items;
        final int page;
        final boolean hasMore;
        final int total;
        final int scrollPosition;

        Snapshot(List<SteamWorkshopCatalog.Item> items, int page, boolean hasMore, int total, int scrollPosition) {
            this.items = items;
            this.page = page;
            this.hasMore = hasMore;
            this.total = total;
            this.scrollPosition = scrollPosition;
        }
    }

    private static final class Session {
        final LinkedHashMap<String, Snapshot> entries = new LinkedHashMap<>();
        boolean localListShown;
    }

    private TabletWorkshopTabCacheHelper() {
    }

    /** 「全部 MOD / 已订阅」等浏览入口点击：命中缓存则原地恢复，返回 true 表示无需联网。 */
    public static boolean tryRestoreFromCache(SteamWorkshopActivity activity, String query, boolean subscriptions) {
        if (activity == null || activity.destroyed || activity.tabletIsWorkshopBusy()) {
            return false;
        }
        Session session = SESSIONS.get(activity);
        if (session == null) {
            return false;
        }
        String normalized = query == null ? "" : query.trim();
        String key = buildKey(activity, normalized, subscriptions);
        Snapshot snapshot = session.entries.get(key);
        if (snapshot == null || snapshot.items.isEmpty()) {
            return false;
        }
        boolean localMode = TabletWorkshopWorkspaceLayout.isLocalListMode(activity);
        String currentQuery = activity.currentQuery == null ? "" : activity.currentQuery.trim();
        if (!localMode
            && !session.localListShown
            && normalized.equals(currentQuery)
            && activity.showingSubscriptions == subscriptions) {
            // 已停留在同一入口：切换动作本身不产生任何刷新
            ensureListScreen(activity);
            return true;
        }
        applySnapshot(activity, snapshot, normalized, subscriptions);
        return true;
    }

    /** 从浏览记录 / 已收藏返回默认浏览列表：命中缓存则直接恢复。 */
    public static boolean tryRestoreCurrent(SteamWorkshopActivity activity) {
        if (activity == null) {
            return false;
        }
        return tryRestoreFromCache(activity, activity.currentQuery, activity.showingSubscriptions);
    }

    /** 列表真实加载成功后记录快照（由 showSearchResults 注入调用）。 */
    public static void onSearchResultsShown(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        List<SteamWorkshopCatalog.Item> items = readDisplayedItems(activity);
        if (items.isEmpty()) {
            return;
        }
        String key = buildKey(activity, activity.currentQuery, activity.showingSubscriptions);
        int total = activity.lastSearchResult != null ? activity.lastSearchResult.getTotal() : items.size();
        Snapshot snapshot = new Snapshot(
            new ArrayList<>(items),
            Math.max(1, activity.currentPage),
            activity.hasMoreResults,
            Math.max(total, items.size()),
            0
        );
        Session session = session(activity);
        session.entries.put(key, snapshot);
        session.localListShown = false;
        trim(session);
    }

    /** 记录当前列表已切换为浏览记录 / 已收藏等本地列表。 */
    public static void markLocalListShown(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        session(activity).localListShown = true;
    }

    /** 当前列表是否仍由浏览记录 / 已收藏等本地数据填充。 */
    public static boolean isLocalListShown(SteamWorkshopActivity activity) {
        if (activity == null) {
            return false;
        }
        Session session = SESSIONS.get(activity);
        return session != null && session.localListShown;
    }

    /** 离开浏览列表（切到浏览记录 / 已收藏）前保存当前列表与滚动位置。 */
    public static void saveBrowseState(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        if (TabletWorkshopWorkspaceLayout.isLocalListMode(activity)) {
            return;
        }
        List<SteamWorkshopCatalog.Item> items = readDisplayedItems(activity);
        if (items.isEmpty()) {
            return;
        }
        String key = buildKey(activity, activity.currentQuery, activity.showingSubscriptions);
        int total = activity.lastSearchResult != null ? activity.lastSearchResult.getTotal() : items.size();
        Snapshot snapshot = new Snapshot(
            new ArrayList<>(items),
            Math.max(1, activity.currentPage),
            activity.hasMoreResults,
            Math.max(total, items.size()),
            currentScrollPosition(activity)
        );
        Session session = session(activity);
        session.entries.put(key, snapshot);
        trim(session);
    }

    /** 手动刷新前失效当前条件缓存，确保刷新一定走网络。 */
    public static void invalidateCurrent(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        Session session = SESSIONS.get(activity);
        if (session != null) {
            session.entries.remove(buildKey(activity, activity.currentQuery, activity.showingSubscriptions));
        }
    }

    public static void onActivityDestroyed(SteamWorkshopActivity activity) {
        SESSIONS.remove(activity);
    }

    private static void applySnapshot(
        SteamWorkshopActivity activity,
        Snapshot snapshot,
        String query,
        boolean subscriptions
    ) {
        List<SteamWorkshopCatalog.Item> items = new ArrayList<>(snapshot.items);
        activity.currentQuery = query;
        activity.showingSubscriptions = subscriptions;
        activity.currentPage = snapshot.page;
        activity.hasMoreResults = snapshot.hasMore;
        activity.lastSearchResult = new SteamWorkshopCatalog.SearchResult(
            snapshot.total,
            snapshot.page,
            new ArrayList<>(items)
        );
        // 先退出浏览记录 / 已收藏，避免 showScreen 触发本地列表刷新
        TabletWorkshopWorkspaceLayout.exitHistoryMode(activity);
        ensureListScreen(activity);
        activity.tabletReplaceSearchItems(items, false);
        activity.tabletUpdateLoadMoreView();
        activity.tabletRebuildDrawerContent();
        Session session = session(activity);
        session.localListShown = false;
        final RecyclerView recyclerView = activity.searchList;
        if (recyclerView != null && snapshot.scrollPosition > 0) {
            final int position = snapshot.scrollPosition;
            recyclerView.post(new Runnable() {
                @Override
                public void run() {
                    if (activity.destroyed) {
                        return;
                    }
                    recyclerView.scrollToPosition(position);
                }
            });
        }
    }

    private static void ensureListScreen(SteamWorkshopActivity activity) {
        try {
            Object tag = activity.screenHost != null ? activity.screenHost.getTag() : null;
            if (!(tag instanceof Integer) || ((Integer) tag) != 0) {
                activity.tabletShowScreen(0);
            }
        } catch (Throwable ignored) {
        }
    }

    private static List<SteamWorkshopCatalog.Item> readDisplayedItems(SteamWorkshopActivity activity) {
        try {
            List<SteamWorkshopCatalog.Item> items = activity.tabletGetSearchItems();
            if (items != null && !items.isEmpty()) {
                return items;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (activity.lastSearchResult != null && activity.lastSearchResult.getItems() != null) {
                return activity.lastSearchResult.getItems();
            }
        } catch (Throwable ignored) {
        }
        return new ArrayList<>();
    }

    private static int currentScrollPosition(SteamWorkshopActivity activity) {
        try {
            RecyclerView recyclerView = activity.searchList;
            if (recyclerView != null && recyclerView.getChildCount() > 0) {
                return Math.max(0, recyclerView.getChildAdapterPosition(recyclerView.getChildAt(0)));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static String buildKey(SteamWorkshopActivity activity, String query, boolean subscriptions) {
        String normalized = query == null ? "" : query.trim();
        String tag = TabletWorkshopCollectionHelper.getSelectedTag();
        return normalized
            + '\u0001' + (tag == null ? "" : tag)
            + '\u0001' + (subscriptions ? "1" : "0")
            + '\u0001' + String.valueOf(activity.currentSortOption)
            + '\u0001' + String.valueOf(activity.currentTimeWindow);
    }

    private static Session session(SteamWorkshopActivity activity) {
        Session session = SESSIONS.get(activity);
        if (session == null) {
            session = new Session();
            SESSIONS.put(activity, session);
        }
        return session;
    }

    private static void trim(Session session) {
        while (session.entries.size() > MAX_ENTRIES) {
            Iterator<String> iterator = session.entries.keySet().iterator();
            if (!iterator.hasNext()) {
                return;
            }
            iterator.next();
            iterator.remove();
        }
    }
}
