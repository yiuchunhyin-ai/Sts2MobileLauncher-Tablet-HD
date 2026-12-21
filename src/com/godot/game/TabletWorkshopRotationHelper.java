package com.godot.game;

import android.text.TextUtils;
import android.view.View;
import androidx.recyclerview.widget.LinearLayoutManager;

/**
 * 横竖屏切换时 SteamWorkshopActivity 通过 configChanges 避免重建；
 * 这里保留已加载的列表/详情数据，仅按新方向重建界面并即时回填，
 * 避免旋转后每个页面重新请求网络、重新转圈。
 */
public final class TabletWorkshopRotationHelper {
    private TabletWorkshopRotationHelper() {
    }

    public static void onConfigurationChanged(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed || activity.screenHost == null) {
            return;
        }
        int screen = 0;
        Object screenTag = activity.screenHost.getTag();
        if (screenTag instanceof Integer) {
            screen = ((Integer) screenTag).intValue();
        }
        int firstVisible = 0;
        if (activity.searchList != null
            && activity.searchList.getLayoutManager() instanceof LinearLayoutManager) {
            int pos = ((LinearLayoutManager) activity.searchList.getLayoutManager())
                .findFirstVisibleItemPosition();
            if (pos > 0) {
                firstVisible = pos;
            }
        }
        String searchText = "";
        if (activity.searchInput != null && activity.searchInput.getText() != null) {
            searchText = activity.searchInput.getText().toString();
        }
        // buildContent() 内部会调用 showScreen(0)，清掉 pendingDetail 并递增 detailGeneration；
        // 若旋转发生在详情加载途中，需要先记下请求状态，重建后再接回，避免请求结果被丢弃。
        int savedDetailGeneration = activity.detailGeneration;
        SteamWorkshopCatalog.Item savedPending = activity.pendingDetail;
        SteamWorkshopCatalog.Detail savedDetail = activity.lastDetailResult;

        // 复用实例内已缓存的 lastSearchResult / lastDetailResult 等字段按新方向重建视图
        boolean drawerWasOpen = TabletWorkshopDownloadsPage.isDownloadManagerOpen(activity);
        TabletWorkshopDownloadsPage.onActivityDestroyed(activity);
        View content = activity.tabletBuildContent();
        TabletWorkshopDownloadsPage.attachActivity(activity);
        activity.setContentView(content);
        if (activity.searchInput != null && !TextUtils.isEmpty(searchText)) {
            activity.searchInput.setText(searchText);
            activity.searchInput.setSelection(searchText.length());
        }

        if (screen == 1) {
            if (savedDetail != null) {
                activity.tabletShowScreen(1);
                activity.tabletShowDetailResult(savedDetail);
            } else if (savedPending != null) {
                // 详情请求仍在路上：恢复请求标记，等后台回调填充新视图
                activity.detailGeneration = savedDetailGeneration;
                activity.pendingDetail = savedPending;
                activity.tabletShowScreen(1);
            } else {
                restoreList(activity, firstVisible);
            }
        } else if (screen == 2) {
            activity.tabletShowDownloads();
        } else if (screen == 3) {
            activity.tabletShowSettings();
        } else {
            restoreList(activity, firstVisible);
        }
        activity.tabletRefreshLocalControls();
        if (drawerWasOpen) {
            TabletWorkshopDownloadsPage.showDownloadManager(activity);
        }
    }

    private static void restoreList(final SteamWorkshopActivity activity, final int firstVisible) {
        activity.tabletShowScreen(0);
        if (TabletWorkshopWorkspaceLayout.isFavoritesMode(activity)) {
            TabletWorkshopWorkspaceLayout.refreshFavoritesList(activity);
        } else if (TabletWorkshopWorkspaceLayout.isHistoryMode(activity)) {
            TabletWorkshopWorkspaceLayout.refreshHistoryList(activity);
        } else if (activity.lastSearchResult != null) {
            activity.tabletShowSearchResults(activity.lastSearchResult);
        }
        activity.tabletUpdateTopSpinner();
        if (firstVisible > 0 && activity.searchList != null) {
            activity.searchList.post(new Runnable() {
                @Override
                public void run() {
                    activity.searchList.scrollToPosition(firstVisible);
                }
            });
        }
    }
}
