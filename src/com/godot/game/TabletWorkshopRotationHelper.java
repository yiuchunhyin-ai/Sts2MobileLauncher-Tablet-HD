package com.godot.game;

import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * 横竖屏切换时 SteamWorkshopActivity 通过 configChanges 避免重建；
 * 这里保留已加载的列表/详情数据与当前浏览位置，仅按新方向重建界面并即时回填，
 * 避免旋转后回到列表顶部、跳到其它分区或丢失详情页滚动。
 */
public final class TabletWorkshopRotationHelper {
    private TabletWorkshopRotationHelper() {
    }

    public static void onConfigurationChanged(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed || activity.screenHost == null) {
            return;
        }
        int screen = 0;
        Object screenTag = activity.screenHost.getTag();
        if (screenTag instanceof Integer) {
            screen = ((Integer) screenTag).intValue();
        }
        int[] listScroll = captureListScroll(activity.searchList);
        String searchText = "";
        if (activity.searchInput != null && activity.searchInput.getText() != null) {
            searchText = activity.searchInput.getText().toString();
        }
        boolean favorites = TabletWorkshopWorkspaceLayout.isFavoritesMode(activity);
        boolean history = TabletWorkshopWorkspaceLayout.isHistoryMode(activity);
        int detailScrollY = findScrollY(activity.screenHost);

        // buildContent() 内部会调用 showScreen(0)，清掉 pendingDetail 并递增 detailGeneration；
        // 若旋转发生在详情加载途中，需要先记下请求状态，重建后再接回，避免请求结果被丢弃。
        int savedDetailGeneration = activity.detailGeneration;
        SteamWorkshopCatalog.Item savedPending = activity.pendingDetail;
        SteamWorkshopCatalog.Detail savedDetail = activity.lastDetailResult;

        // 复用实例内已缓存的 lastSearchResult / lastDetailResult 等字段按新方向重建视图
        boolean drawerWasOpen = TabletWorkshopDownloadsPage.isDownloadManagerOpen(activity);
        int[] drawerState = TabletWorkshopDownloadsPage.captureRotationState(activity);
        TabletWorkshopDownloadsPage.onActivityDestroyed(activity);
        View content = activity.tabletBuildContent();
        TabletWorkshopDownloadsPage.attachActivity(activity);
        activity.setContentView(content);
        if (activity.searchInput != null && !TextUtils.isEmpty(searchText)) {
            activity.searchInput.setText(searchText);
            activity.searchInput.setSelection(searchText.length());
        }

        final int[] restoreScroll = listScroll;
        if (screen == 1) {
            if (savedDetail != null) {
                activity.tabletShowScreen(1);
                activity.tabletShowDetailResult(savedDetail);
                restoreScroll(activity, detailScrollY);
            } else if (savedPending != null) {
                // 详情请求仍在路上：恢复请求标记，等后台回调填充新视图
                activity.detailGeneration = savedDetailGeneration;
                activity.pendingDetail = savedPending;
                activity.tabletShowScreen(1);
            } else {
                restoreBrowse(activity, favorites, history, restoreScroll);
            }
        } else if (screen == 2) {
            activity.tabletShowDownloads();
        } else if (screen == 3) {
            activity.tabletShowSettings();
        } else {
            restoreBrowse(activity, favorites, history, restoreScroll);
        }
        activity.tabletRefreshLocalControls();
        if (drawerWasOpen) {
            TabletWorkshopDownloadsPage.showDownloadManager(activity);
            TabletWorkshopDownloadsPage.applyRotationState(activity, drawerState);
        }
    }

    private static void restoreBrowse(SteamWorkshopActivity activity, boolean favorites, boolean history, int[] scroll) {
        if (favorites) {
            TabletWorkshopWorkspaceLayout.openFavoritesMode(activity);
            // 重建后适配器是空的，且 openFavoritesMode 在「已停留」时会短路，这里强制重渲染一次
            TabletWorkshopWorkspaceLayout.refreshFavoritesList(activity);
        } else if (history) {
            TabletWorkshopWorkspaceLayout.openHistoryMode(activity);
            TabletWorkshopWorkspaceLayout.refreshHistoryList(activity);
        } else {
            activity.tabletShowScreen(0);
            if (activity.lastSearchResult != null) {
                activity.tabletShowSearchResults(activity.lastSearchResult);
            }
        }
        activity.tabletUpdateTopSpinner();
        restoreScroll(activity, scroll);
    }

    private static int[] captureListScroll(RecyclerView recyclerView) {
        if (recyclerView == null) {
            return null;
        }
        RecyclerView.LayoutManager manager = recyclerView.getLayoutManager();
        if (!(manager instanceof LinearLayoutManager)) {
            return null;
        }
        LinearLayoutManager linear = (LinearLayoutManager) manager;
        int position = linear.findFirstVisibleItemPosition();
        if (position == RecyclerView.NO_POSITION) {
            return null;
        }
        View child = linear.findViewByPosition(position);
        int offset = child != null ? child.getTop() - recyclerView.getPaddingTop() : 0;
        return new int[]{position, offset};
    }

    private static void restoreScroll(final SteamWorkshopActivity activity, final int[] scroll) {
        if (scroll == null || activity.searchList == null) {
            return;
        }
        final int position = scroll[0];
        final int offset = scroll[1];
        final RecyclerView list = activity.searchList;
        list.post(new Runnable() {
            @Override
            public void run() {
                applyScroll(list, position, offset);
                // 收藏/浏览记录为异步渲染，首帧可能还没有条目，稍后再校正一次
                list.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        applyScroll(list, position, offset);
                    }
                }, 220L);
            }
        });
    }

    private static void applyScroll(RecyclerView list, int position, int offset) {
        RecyclerView.LayoutManager manager = list.getLayoutManager();
        if (!(manager instanceof LinearLayoutManager)) {
            return;
        }
        int itemCount = list.getAdapter() != null ? list.getAdapter().getItemCount() : 0;
        if (itemCount <= 0) {
            return;
        }
        int target = position;
        if (target >= itemCount) {
            target = itemCount - 1;
        }
        if (target < 0) {
            target = 0;
        }
        ((LinearLayoutManager) manager).scrollToPositionWithOffset(target, offset);
    }

    private static void restoreScroll(final SteamWorkshopActivity activity, final int scrollY) {
        if (scrollY <= 0 || activity.screenHost == null) {
            return;
        }
        activity.screenHost.post(new Runnable() {
            @Override
            public void run() {
                ScrollView scrollView = findFirstScrollView(activity.screenHost);
                if (scrollView != null) {
                    scrollView.scrollTo(0, scrollY);
                }
            }
        });
    }

    private static int findScrollY(View root) {
        ScrollView scrollView = findFirstScrollView(root);
        return scrollView != null ? scrollView.getScrollY() : 0;
    }

    private static ScrollView findFirstScrollView(View root) {
        if (root instanceof ScrollView) {
            return (ScrollView) root;
        }
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            ScrollView found = findFirstScrollView(group.getChildAt(i));
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
