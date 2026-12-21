package com.godot.game;

import android.app.Activity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.util.Collections;
import java.util.List;

public class SteamWorkshopActivity extends Activity {
    public static final class WorkshopImageLoader {
        void load(String url, ImageView target) {}
        void clear(ImageView target) {}
    }

    public SteamWorkshopCatalog catalog;
    public WorkshopImageLoader imageLoader;
    public FrameLayout screenHost;
    public String currentQuery;
    public boolean showingSubscriptions;
    public int currentPage;
    public SteamWorkshopCatalog.SortOption currentSortOption;
    public SteamWorkshopCatalog.TimeWindow currentTimeWindow;
    public SteamWorkshopCatalog.Item pendingDetail;
    public SteamWorkshopCatalog.Detail lastDetailResult;
    public volatile int detailGeneration;
    public volatile boolean destroyed;
    public volatile boolean libraryReady;
    public androidx.recyclerview.widget.RecyclerView searchList;
    public com.google.android.material.textfield.TextInputEditText searchInput;
    public SteamWorkshopCatalog.SearchResult lastSearchResult;
    public android.widget.LinearLayout detailActions;
    public android.widget.LinearLayout drawer;
    public android.widget.LinearLayout drawerContent;
    public android.widget.FrameLayout drawerScrim;
    public android.widget.TextView workshopListTitle;
    public boolean drawerOpen;
    public boolean hasMoreResults;
    public boolean reloadSubscriptions;

    public void tabletOpenWorkshopUrl(String url) {}
    public void tabletRunBg(String name, Runnable task) {}
    public void tabletOpenItemById(String fileId) {}
    public void tabletEnqueueDownloadById(String fileId) {}
    public void tabletRequestFirstPage(String query, boolean subscriptions) {}
    public void tabletShowToast(String message) {}

    public android.view.View tabletBuildContent() { return null; }
    public void tabletShowScreen(int screen) {}
    public void tabletShowSearchResults(SteamWorkshopCatalog.SearchResult result) {}
    public void tabletShowDetailResult(SteamWorkshopCatalog.Detail detail) {}
    public void tabletShowDownloads() {}
    public void tabletShowSettings() {}
    public void tabletUpdateTopSpinner() {}
    public void tabletRefreshLocalControls() {}
    public void tabletRefreshWorkshopList() {}
    public boolean tabletIsWorkshopListLoading() { return false; }
    public boolean tabletIsWorkshopBusy() { return false; }
    public List<SteamWorkshopCatalog.Item> tabletGetSearchItems() { return Collections.emptyList(); }

    public List<SteamWorkshopLibrary.Entry> tabletGetLibraryEntries() { return Collections.emptyList(); }
    public SteamWorkshopLibrary.Entry tabletFindLibraryEntry(String publishedFileId) { return null; }
    public boolean tabletIsLibraryEntryInstalled(SteamWorkshopLibrary.Entry entry) { return false; }
    public int tabletGetUpdatableCount() { return 0; }
    public android.view.View tabletBuildLibraryEntryCard(SteamWorkshopLibrary.Entry entry) { return null; }
    public void tabletUpdateAllDownloaded() {}
    public void tabletCheckTrackedUpdates() {}
    public void tabletRequestLibraryRefresh() {}
    public void tabletShowConflictDialog(
        ExtraSettingsRepository.PreparedModImport prepared,
        List<ExtraSettingsRepository.ModImportConflict> conflicts,
        Runnable onCancel,
        Runnable onReplace
    ) {}
    public void tabletShowError(Exception error) {}
    public void tabletOpenModsPage() {}
    public String tabletResolvePreferredBranch() { return ""; }
    public android.view.View tabletBuildAppBar(boolean backMode, int titleRes, Runnable navigation, boolean showSearch) { return null; }
    public void tabletReplaceSearchItems(List<SteamWorkshopCatalog.Item> items, boolean showEmpty) {}
    public void tabletUpdateLoadMoreView() {}
    public void tabletRebuildDrawerContent() {}
    public void tabletCloseDrawer() {}
    public void tabletSetSearchGridColumns(int columns) {}
}
