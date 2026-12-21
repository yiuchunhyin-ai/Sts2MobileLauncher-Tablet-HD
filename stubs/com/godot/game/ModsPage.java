package com.godot.game;

import android.content.Context;
import android.view.View;
import android.widget.EditText;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;

public final class ModsPage {
    public ModsListAdapter adapter;
    public Context context;
    public ExtraSettingsRepository repository;
    public ExtraSettingsActions actions;
    public JSONObject cachedSettings;
    public String filter;
    public String sortMode;
    public EditText searchInput;
    public Set<String> selectedModIds;
    public Map<String, String> modNotesById;
    public Map<String, List<ModIssue>> issuesByModId;

    public void tabletReloadMods() {}
    public void tabletShowMessage(String message) {}
    public void tabletSetFilter(String value) {}
    public void tabletSetSortMode(String value) {}
    public void tabletOpenProfilesMenu(View anchor) {}
    public void tabletOpenGroupManage() {}
    public void tabletOpenModDetails(ExtraSettingsRepository.ModEntry entry, boolean enabled) {}
    public void tabletOpenModNote(ExtraSettingsRepository.ModEntry entry) {}
    public void tabletConfirmDelete(ExtraSettingsRepository.ModEntry entry) {}
    public void tabletToggleSelected(String modId) {}
    public void tabletRecomputeIssuesAndBadge() {}
    public List<ExtraSettingsRepository.ModEntry> tabletGetLoadedMods() { return Collections.emptyList(); }
    public List<String> tabletGetUserGroups() { return Collections.emptyList(); }
    public Map<String, String> tabletGetGroupAssignments() { return Collections.emptyMap(); }
    public String tabletGroupIdForEntry(ExtraSettingsRepository.ModEntry entry) { return ""; }
    public String tabletGroupLabel(String groupId, String fallback) { return ""; }
    public String tabletNormalizeGroupId(String groupName) { return ""; }
    public boolean tabletIsLibraryLike(ExtraSettingsRepository.ModEntry entry) { return false; }
    public boolean tabletIsMissingPayload(ExtraSettingsRepository.ModEntry entry) { return false; }
    public String tabletDisplayNameFor(ExtraSettingsRepository.ModEntry entry) { return ""; }
    public String tabletDisplayCategory(ExtraSettingsRepository.ModEntry entry) { return ""; }

    public static final class ModIssue {
        public static final String TYPE_DEPENDENCY = "dependency";
        public static final String TYPE_DEPENDENCY_DISABLED = "dependency_disabled";
        public static final String TYPE_GAME_VERSION = "game_version";
        public static final String TYPE_LOAD_ORDER = "load_order";
        public static final String TYPE_MISSING_DLL = "missing_dll";
        public static final String TYPE_MISSING_PCK = "missing_pck";

        public String displayName;
        public String message;
        public String modId;
        public String relatedModId;
        public String type;
    }

    public static final class ModsListAdapter extends RecyclerView.Adapter<Object> {
    }

    public static class ModSpanSizeLookup extends GridLayoutManager.SpanSizeLookup {
        public ModSpanSizeLookup(ModsPage page, int spanCount) {}
        @Override public int getSpanSize(int position) { return 1; }
    }
}
