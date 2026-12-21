package com.godot.game;

import android.content.Context;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

public final class ExtraSettingsRepository {
    public interface ThrowingSupplier<T> {
        T run() throws Exception;
    }

    public interface JsonMutator {
        void mutate(JSONObject root) throws Exception;
    }

    public static final class ModDependency {
        public String id;
        public String minVersion;
    }

    public static final class ModEntry {
        public String modId;
        public String pckName;
        public String displayName;
        public String category;
        public String version;
        public String minGameVersion;
        public String authors;
        public String description;
        public List<ModDependency> dependencies;
        public List<String> dependencyLabels;
        public boolean declaredHasPck;
        public boolean declaredHasDll;
        public boolean hasPck;
        public boolean hasDll;
        public File manifestFile;
        public String relativePath;
    }

    public static final class ModProfile {
        public String id;
        public String name;
        public Set<String> enabledModIds;
    }

    public static final class ModProfileState {
        public String activeProfileId;
        public List<ModProfile> profiles;
    }

    public static final class PreparedModImport {
        public String displayName;
        public boolean fullPackage;
        public List<ModEntry> incomingEntries;
        public String normalizedName;
        public File stagingRoot;
        public String getFileNotice() { return ""; }
    }

    public static final class ModImportConflict {
        public List<ModEntry> existingEntries;
        public ModEntry incomingEntry;
        public String modId;
    }

    public static final class WorkshopModImportResult {
        public String fileNotice;
        public String importedName;
        public File installRoot;
        public List<ModEntry> installedEntries;
    }

    public ExtraSettingsRepository(Context context) {}
    public JSONObject loadSettingsJson() { return new JSONObject(); }
    public List<ModEntry> listInstalledModManifests() { return Collections.emptyList(); }
    public List<ModEntry> listInstalledModManifestsUnder(File root) { return Collections.emptyList(); }
    public boolean isModLoadingEnabled(JSONObject settings) { return false; }
    public boolean isModDisabled(JSONObject settings, ModEntry entry) { return false; }
    public boolean isModDisabled(JSONObject settings, String modId) { return false; }
    public void saveSetting(JsonMutator mutator) throws Exception {}
    public void setModDisabled(JSONObject settings, String modId, boolean disabled) {}
    public void setModsEnabled(List<ModEntry> modEntries, boolean enabled) {}
    public ModProfile createModProfileFromCurrent(String name) { return null; }
    public void applyModProfile(String profileId) {}
    public void deleteModProfile(String profileId) {}
    public ModProfileState loadModProfileState() { return null; }

    public PreparedModImport prepareDownloadedModDirectory(File dir, String title) { return null; }
    public List<ModImportConflict> findCurrentImportConflicts(PreparedModImport prepared) { return Collections.emptyList(); }
    public List<ModImportConflict> findCurrentWorkshopImportConflicts(
        PreparedModImport prepared,
        String groupName,
        String publishedFileId,
        String branch
    ) { return Collections.emptyList(); }
    public WorkshopModImportResult commitPreparedWorkshopModImport(
        PreparedModImport prepared,
        String groupName,
        String publishedFileId,
        String branch,
        boolean replaceExistingConflicts
    ) { return null; }
    public void finalizeWorkshopModImport(WorkshopModImportResult result) {}
    public void rollbackWorkshopModImport(WorkshopModImportResult result) {}
    public void discardPreparedModImport(PreparedModImport prepared) {}
}
