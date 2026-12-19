package com.godot.game;

import android.content.Context;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class SteamWorkshopLibrary {
    public static final class Scope {
        public String key;
        public String modsMode;
        public String profileId;
        public File rootDir;
    }

    public static final class Entry {
        public String appId;
        public String branchMode;
        public String description;
        public String fallbackReason;
        public long fileSizeBytes;
        public String gameTitle;
        public List<String> importedModIds;
        public long installedAtMs;
        public long installedBytes;
        public String installedRelativePath;
        public long installedRemoteUpdatedAtMs;
        public String installedRootPath;
        public String installedSha1;
        public long lastCheckedAtMs;
        public String lastError;
        public String matchedBranchMax;
        public String matchedBranchMin;
        public String modsMode;
        public String payloadId;
        public String payloadSts2DllSha256;
        public String payloadVersion;
        public String previewUrl;
        public String profileId;
        public String publishedFileId;
        public long remoteUpdatedAtMs;
        public String resolutionSource;
        public String resolvedManifestId;
        public String scopeKey;
        public String title;
        public String updateStatus;
        public String workshopBranch;
    }

    public static final class InstallContext {
        public static InstallContext fromDownloadResult(SteamWorkshopDownloader.Result result) {
            return null;
        }
    }

    public static final class UpdateSummary {
        public int availableCount;
        public long checkedAtMs;
        public int currentCount;
        public int failedCount;

        UpdateSummary(int availableCount, int currentCount, int failedCount, long checkedAtMs) {}
    }

    public SteamWorkshopLibrary(Context context) {}

    public Scope getCurrentScope() { return null; }

    public List<Entry> listEntries() { return Collections.emptyList(); }

    public Entry recordInstall(
        SteamWorkshopCatalog.Item item,
        File installRoot,
        List<ExtraSettingsRepository.ModEntry> installedEntries,
        InstallContext installContext
    ) {
        return null;
    }

    public void removeEntry(Entry entry) {}

    public UpdateSummary updateCheckResults(Map<String, SteamWorkshopCatalog.Item> details) {
        return null;
    }
}
