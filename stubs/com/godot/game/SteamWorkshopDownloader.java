package com.godot.game;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;

public final class SteamWorkshopDownloader {
    public static final class BranchOption {
        public BranchOption(
            String branch,
            String manifestId,
            String depotId,
            String source,
            String fallbackReason,
            String matchedBranchMin,
            String matchedBranchMax,
            long timestampEpochSeconds,
            String description,
            long fileSizeBytes
        ) {}

        public String getBranch() { return ""; }
        public String getDepotId() { return ""; }
        public String getFallbackReason() { return ""; }
        public long getFileSizeBytes() { return 0L; }
        public String getManifestId() { return ""; }
        public String getMatchedBranchMax() { return ""; }
        public String getMatchedBranchMin() { return ""; }
        public String getSource() { return ""; }
        public long getTimestampEpochSeconds() { return 0L; }
    }

    public static final class CancellationToken {
        public CancellationToken() {}
        public void cancel() {}
        public void throwIfCancelled() {}
    }

    public static final class Progress {
        public int getPercent() { return 0; }
        public String getMessage() { return ""; }
        public long getDownloadedBytes() { return 0L; }
        public long getTotalBytes() { return 0L; }
        public boolean getIndeterminate() { return true; }
    }

    public static final class Result {
        public SteamWorkshopCatalog.Item getItem() { return null; }
        public File getOutputDir() { return null; }
        public String getBranch() { return ""; }
        public String getManifestId() { return ""; }
        public String getDepotId() { return ""; }
        public String getResolutionSource() { return ""; }
        public String getFallbackReason() { return ""; }
        public String getMatchedBranchMin() { return ""; }
        public String getMatchedBranchMax() { return ""; }
    }

    public static final class SupplyStationDownloadException extends IOException {
        public SupplyStationDownloadException(String message) { super(message); }
    }

    public SteamWorkshopDownloader(Context context) {}

    public List<BranchOption> loadBranchOptions(SteamWorkshopCatalog.Item item, boolean useSupplyStation) {
        return Collections.emptyList();
    }

    public BranchOption loadBranchOption(SteamWorkshopCatalog.Item item, String branch) {
        return null;
    }

    public Result download(
        SteamWorkshopCatalog.Item item,
        BranchOption selectedOption,
        Function1<Progress, Unit> listener,
        CancellationToken cancellationToken
    ) {
        return null;
    }
}
