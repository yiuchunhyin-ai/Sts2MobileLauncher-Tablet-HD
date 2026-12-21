package com.godot.game;

import android.content.Context;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import okhttp3.OkHttpClient;

public final class SteamWorkshopCatalog {
    public static final class Item {
        public Item(
            int appId,
            String publishedFileId,
            String title,
            String authorName,
            String description,
            String previewUrl,
            long creatorSteamId,
            long fileSizeBytes,
            int subscriptions,
            int views,
            long timeUpdatedEpochSeconds
        ) {}

        public int getAppId() { return 0; }
        public String getPublishedFileId() { return ""; }
        public String getTitle() { return ""; }
        public long getCreatorSteamId() { return 0L; }
        public String getAuthorName() { return ""; }
        public String getDescription() { return ""; }
        public String getPreviewUrl() { return ""; }
        public long getFileSizeBytes() { return 0L; }
        public int getSubscriptions() { return 0; }
        public int getViews() { return 0; }
        public long getTimeUpdatedEpochSeconds() { return 0L; }
    }

    public static final class RequiredItem {
        public int getAppId() { return 0; }
        public String getPublishedFileId() { return ""; }
        public String getTitle() { return ""; }
        public String getPreviewUrl() { return ""; }
        public String getWorkshopUrl() { return ""; }
        public Item toItem() { return null; }
    }

    public static final class Detail {
        public Item getItem() { return null; }
        public String getDescription() { return ""; }
        public List<String> getScreenshotUrls() { return Collections.emptyList(); }
        public List<RequiredItem> getRequiredItems() { return Collections.emptyList(); }
    }

    public static final class SearchResult {
        public SearchResult(int total, int page, List<Item> items) {}

        public int getPage() { return 1; }
        public int getTotal() { return 0; }
        public List<Item> getItems() { return Collections.emptyList(); }
    }

    public enum SortOption {
        MOST_POPULAR,
        MOST_RECENT,
        LAST_UPDATED,
        MOST_SUBSCRIBED
    }

    public enum TimeWindow {
        ONE_WEEK,
        THIRTY_DAYS,
        THREE_MONTHS,
        SIX_MONTHS,
        ONE_YEAR,
        ALL_TIME
    }

    public SteamWorkshopCatalog(Context context) {}

    public Detail loadDetail(Item item) {
        return null;
    }

    public Map<String, Item> loadDetails(Collection<String> ids) {
        return Collections.emptyMap();
    }

    public OkHttpClient tabletHttpClient() {
        return null;
    }
}
