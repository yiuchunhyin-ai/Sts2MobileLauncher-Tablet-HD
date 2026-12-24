package com.godot.game;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.json.JSONObject;

public final class TabletModsPageLayout {
    public static final String FILTER_DEP_ISSUES = "dep_issues";
    public static final String FILTER_FAVORITES = "favorites";
    public static final String TYPE_ALL = "all";
    public static final String TYPE_CORE = "__core__";
    public static final String TYPE_CONTENT = "__content__";
    public static final String TYPE_TAG_PREFIX = "__tag__:";
    public static final String TYPE_GROUP_PREFIX = "__group__:";
    private static final int MAX_SIDEBAR_TAGS = 12;

    private static final String SORT_NAME = "name";
    private static final String SORT_INSTALLED = "installed";
    private static final String SORT_SIZE = "size";

    private static final WeakHashMap<ModsPage, WorkspaceRefs> WORKSPACES = new WeakHashMap<>();
    private static final Map<String, Long> SIZE_CACHE = new HashMap<>();

    private TabletModsPageLayout() {
    }

    /** 仅在宽屏且屏幕宽度 ≥ 900dp 时启用“左侧筛选栏 + 右侧两列卡片墙”新版工作区。 */
    public static boolean isTwoColumnWorkspace(Context context) {
        if (context == null) {
            return false;
        }
        return ExtraSettingsUi.isWideLayout(context)
            && context.getResources().getConfiguration().screenWidthDp >= 900;
    }

    /** 卡片样式统一：横屏两列工作区与竖屏单列都使用新版模组卡片，保证横竖屏观感一致。 */
    public static boolean useTabletCards(Context context) {
        return context != null;
    }

    private static final class OptionRow {
        final LinearLayout root;
        final TextView label;
        final TextView count;
        final String key;

        OptionRow(LinearLayout root, TextView label, TextView count, String key) {
            this.root = root;
            this.label = label;
            this.count = count;
            this.key = key;
        }
    }

    private static final class WorkspaceRefs {
        final ModsPage page;
        final Context context;
        final TextView subtitleView;
        final LinearLayout statusGroup;
        final LinearLayout typeGroup;
        final LinearLayout sortGroup;
        MaterialButton checkUpdateBtn;
        TextView updatablePill;
        String baseSubtitle = "";
        final Set<String> updatableWorkshopIds = new java.util.HashSet<>();
        final List<OptionRow> statusRows = new ArrayList<>();
        final List<OptionRow> typeRows = new ArrayList<>();
        final List<OptionRow> sortRows = new ArrayList<>();
        String activeTypeFilter = TYPE_ALL;
        boolean sortDescending = true;
        String lastTypeSig = "";

        WorkspaceRefs(
            ModsPage page,
            Context context,
            TextView subtitleView,
            LinearLayout statusGroup,
            LinearLayout typeGroup,
            LinearLayout sortGroup
        ) {
            this.page = page;
            this.context = context;
            this.subtitleView = subtitleView;
            this.statusGroup = statusGroup;
            this.typeGroup = typeGroup;
            this.sortGroup = sortGroup;
        }
    }

    /** 构建宽屏新版双栏工作区，并将原 RecyclerView 放入右侧主内容区。 */
    public static void applyWideWorkspace(
        final ModsPage page,
        final Context context,
        LinearLayout rootColumn,
        View topBarView,
        View compactActionsView,
        RecyclerView recyclerView
    ) {
        if (page == null || context == null || rootColumn == null || recyclerView == null) {
            return;
        }
        if (!(topBarView instanceof ViewGroup) || !(compactActionsView instanceof ViewGroup)) {
            applyWideHeader(context, rootColumn, topBarView, compactActionsView);
            return;
        }

        // 先提取原顶栏与操作栏的真实子控件（保留 masterSwitch、warningAction、searchInput 的原始监听与引用）
        List<View> topChildren = TabletUiHelper.extractChildren((ViewGroup) topBarView);
        List<View> compactChildren = TabletUiHelper.extractChildren((ViewGroup) compactActionsView);

        View warningChip = null;
        if (!topChildren.isEmpty() && topChildren.get(0) instanceof ViewGroup) {
            ViewGroup titleCluster = (ViewGroup) topChildren.get(0);
            List<View> tc = TabletUiHelper.extractChildren(titleCluster);
            if (tc.size() >= 2) {
                warningChip = tc.get(1);
            }
        }
        List<View> switchChildren = topChildren.size() > 1
            ? new ArrayList<>(topChildren.subList(1, topChildren.size()))
            : new ArrayList<View>();

        View searchBar = !compactChildren.isEmpty() ? compactChildren.get(0) : null;
        detachFromParent(searchBar);
        detachFromParent(warningChip);
        detachFromParent(recyclerView);

        // 清空原垂直列，改成水平两栏：左侧上下文筛选栏 (216dp) | 右侧主内容区 (1fr)
        rootColumn.removeAllViews();
        rootColumn.setOrientation(LinearLayout.HORIZONTAL);
        rootColumn.setBaselineAligned(false);
        rootColumn.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);

        // ==================== 左侧上下文筛选栏 ====================
        LinearLayout sidebar = ExtraSettingsUi.vertical(context);
        sidebar.setBackgroundColor(TabletThemeManager.sidebarBackground());
        int sidePadH = ExtraSettingsUi.dp(context, 12);
        sidebar.setPadding(sidePadH, 0, sidePadH, ExtraSettingsUi.dp(context, 14));
        TabletUiHelper.ensureTopInset(context, sidebar, 14);

        // 搜索框
        LinearLayout searchBox = buildSidebarSearchBox(context, page.searchInput, searchBar);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(context, 38)
        );
        searchLp.bottomMargin = ExtraSettingsUi.dp(context, 14);
        sidebar.addView(searchBox, searchLp);

        // 中部筛选可滚动区
        ScrollView filterScroll = new ScrollView(context);
        filterScroll.setVerticalScrollBarEnabled(false);
        filterScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout filterCol = ExtraSettingsUi.vertical(context);
        filterCol.setPadding(0, 0, 0, ExtraSettingsUi.dp(context, 14));
        filterScroll.setClipToPadding(false);

        LinearLayout statusGroup = ExtraSettingsUi.vertical(context);
        LinearLayout typeGroup = ExtraSettingsUi.vertical(context);
        LinearLayout sortGroup = ExtraSettingsUi.vertical(context);

        filterCol.addView(buildGroupHeader(context, TabletUiHelper.tr(context, "状态", "狀態", "Status"), null, null));
        filterCol.addView(statusGroup);

        LinearLayout.LayoutParams typeHdrLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        typeHdrLp.topMargin = ExtraSettingsUi.dp(context, 14);
        filterCol.addView(
            buildGroupHeader(
                context,
                TabletUiHelper.tr(context, "类型", "類型", "Category"),
                TabletUiHelper.tr(context, "管理", "管理", "Manage"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        page.tabletOpenGroupManage();
                    }
                }
            ),
            typeHdrLp
        );
        filterCol.addView(typeGroup);

        LinearLayout.LayoutParams sortHdrLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sortHdrLp.topMargin = ExtraSettingsUi.dp(context, 14);
        filterCol.addView(buildGroupHeader(context, TabletUiHelper.tr(context, "排序", "排序", "Sort"), null, null), sortHdrLp);
        filterCol.addView(sortGroup);

        filterScroll.addView(filterCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sidebar.addView(filterScroll, scrollLp);

        View bottomSep = new View(context);
        bottomSep.setBackgroundColor(TabletThemeManager.subtleDivider());
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(context, 1));
        sepLp.topMargin = ExtraSettingsUi.dp(context, 4);
        sepLp.bottomMargin = ExtraSettingsUi.dp(context, 10);
        sidebar.addView(bottomSep, sepLp);

        // 底部操作区：允许加载 MOD 总开关 → MOD 方案 → 导入 MOD（最底部）
        if (!switchChildren.isEmpty()) {
            LinearLayout switchCard = buildSidebarMasterSwitchCard(context, switchChildren);
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ExtraSettingsUi.dp(context, 40)
            );
            swLp.bottomMargin = ExtraSettingsUi.dp(context, 8);
            sidebar.addView(switchCard, swLp);
        }

        final LinearLayout profilesCardBtn = ExtraSettingsUi.horizontal(context);
        profilesCardBtn.setGravity(Gravity.CENTER_VERTICAL);
        profilesCardBtn.setPadding(ExtraSettingsUi.dp(context, 12), 0, ExtraSettingsUi.dp(context, 10), 0);
        GradientDrawable profBg = new GradientDrawable();
        profBg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        profBg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.subtleStroke());
        profBg.setCornerRadius(ExtraSettingsUi.dp(context, 11));
        profilesCardBtn.setBackground(profBg);
        ExtraSettingsUi.applyRipple(profilesCardBtn);
        profilesCardBtn.setClickable(true);
        profilesCardBtn.setFocusable(true);
        ImageView profIcon = ExtraSettingsUi.icon(context, R.drawable.ic_layers_24, ExtraSettingsUi.COLOR_PRIMARY, 16);
        profilesCardBtn.addView(profIcon);
        TextView profLabel = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "MOD 方案", "MOD 方案", "MOD Profiles"),
            12.5f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        profLabel.setSingleLine(true);
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
        profilesCardBtn.addView(profLabel, plLp);
        TextView profArrow = ExtraSettingsUi.text(context, "▸", 13f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        profilesCardBtn.addView(profArrow);
        profilesCardBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletModAssistantHelper.showProfilesDialog(page);
            }
        });
        LinearLayout.LayoutParams profLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(context, 38));
        profLp.bottomMargin = ExtraSettingsUi.dp(context, 8);
        sidebar.addView(profilesCardBtn, profLp);

        rootColumn.addView(sidebar, new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, 214), ViewGroup.LayoutParams.MATCH_PARENT));

        // 左侧与右侧 1dp 分隔线
        View vDivider = new View(context);
        vDivider.setBackgroundColor(TabletThemeManager.subtleDivider());
        rootColumn.addView(vDivider, new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, 1), ViewGroup.LayoutParams.MATCH_PARENT));

        // ==================== 右侧主内容区 ====================
        LinearLayout mainCol = ExtraSettingsUi.vertical(context);
        mainCol.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);

        // 右侧顶栏
        LinearLayout mainHeader = ExtraSettingsUi.horizontal(context);
        mainHeader.setGravity(Gravity.BOTTOM);
        int mainPadH = ExtraSettingsUi.dp(context, 22);
        mainHeader.setPadding(mainPadH, 0, mainPadH, ExtraSettingsUi.dp(context, 12));
        TabletUiHelper.ensureTopInset(context, mainHeader, 14);

        LinearLayout titleCol = ExtraSettingsUi.vertical(context);
        TextView title = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "模组管理", "模組管理", "Mods"),
            24f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        titleCol.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout subRow = ExtraSettingsUi.horizontal(context);
        subRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView subtitle = ExtraSettingsUi.text(
            context,
            TabletThemeManager.isThemeRecreating()
                ? ""
                : TabletUiHelper.tr(context, "正在扫描模组…", "正在掃描模組…", "Scanning mods…"),
            12f,
            ExtraSettingsUi.COLOR_MUTED,
            Typeface.NORMAL
        );
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subRow.addView(subtitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView updatablePill = ExtraSettingsUi.text(
            context,
            "",
            11f,
            ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
            Typeface.BOLD
        );
        updatablePill.setSingleLine(true);
        updatablePill.setPadding(ExtraSettingsUi.dp(context, 8), ExtraSettingsUi.dp(context, 2), ExtraSettingsUi.dp(context, 8), ExtraSettingsUi.dp(context, 2));
        updatablePill.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
            ExtraSettingsUi.COLOR_PRIMARY,
            ExtraSettingsUi.dp(context, 1),
            ExtraSettingsUi.dp(context, 999)
        ));
        updatablePill.setVisibility(View.GONE);
        updatablePill.setClickable(true);
        updatablePill.setFocusable(true);
        updatablePill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                TabletWorkshopWorkspaceLayout.openWorkshopDownloadsFromMods(context);
            }
        });
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        upLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
        subRow.addView(updatablePill, upLp);

        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ExtraSettingsUi.dp(context, 4);
        titleCol.addView(subRow, subLp);

        mainHeader.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 顶栏右侧操作组：告警徽章 + 检查更新 + 重新扫描（允许加载 MOD 总开关已迁至左侧栏底部）
        LinearLayout rightActs = ExtraSettingsUi.horizontal(context);
        rightActs.setGravity(Gravity.CENTER_VERTICAL);

        if (warningChip != null) {
            LinearLayout.LayoutParams warnLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            warnLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
            rightActs.addView(warningChip, warnLp);
        }

        final MaterialButton checkUpdateBtn = buildHeaderCheckUpdatesButton(context);
        checkUpdateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                TabletWorkshopAutoUpdateHelper.manualCheck(context, new TabletWorkshopAutoUpdateHelper.UpdateCallback() {
                    @Override
                    public void onComplete(boolean ok, boolean noEntries, SteamWorkshopLibrary.UpdateSummary summary) {
                        if (!ok) {
                            android.widget.Toast.makeText(
                                context,
                                TabletUiHelper.tr(context, "检查更新失败，请检查网络后重试", "檢查更新失敗，請檢查網路後重試", "Update check failed. Check your network."),
                                android.widget.Toast.LENGTH_SHORT
                            ).show();
                            return;
                        }
                        if (noEntries) {
                            android.widget.Toast.makeText(
                                context,
                                TabletUiHelper.tr(context, "暂无已安装的工坊 MOD", "暫無已安裝的工坊 MOD", "No installed Workshop mods"),
                                android.widget.Toast.LENGTH_SHORT
                            ).show();
                            return;
                        }
                        int count = summary != null ? summary.availableCount : 0;
                        if (count > 0) {
                            new com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
                                .setTitle(TabletUiHelper.tr(context, "发现 MOD 更新", "發現 MOD 更新", "Mod Updates Available"))
                                .setMessage(TabletUiHelper.tr(
                                    context,
                                    "检测到 " + count + " 个已安装工坊 MOD 有新版本，是否立即前往工坊下载管理页更新？",
                                    "偵測到 " + count + " 個已安裝工坊 MOD 有新版本，是否立即前往工坊下載管理頁更新？",
                                    count + " installed Workshop mod(s) have updates available. Open Download Manager now?"
                                ))
                                .setNegativeButton(TabletUiHelper.tr(context, "稍后", "稍後", "Later"), null)
                                .setPositiveButton(TabletUiHelper.tr(context, "去工坊更新", "前往工坊更新", "Update Now"), new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog, int which) {
                                        TabletWorkshopWorkspaceLayout.openWorkshopDownloadsFromMods(context);
                                    }
                                })
                                .show();
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                TabletUiHelper.tr(context, "所有已安装工坊 MOD 均为最新", "所有已安裝工坊 MOD 均為最新", "All installed Workshop mods are up to date"),
                                android.widget.Toast.LENGTH_SHORT
                            ).show();
                        }
                    }
                });
            }
        });
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ExtraSettingsUi.dp(context, 36));
        checkLp.setMarginEnd(ExtraSettingsUi.dp(context, 8));
        rightActs.addView(checkUpdateBtn, checkLp);

        MaterialButton toolsBtn = buildHeaderToolsButton(context);
        toolsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                TabletModAssistantHelper.showModToolsMenu(page, v);
            }
        });
        rightActs.addView(toolsBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ExtraSettingsUi.dp(context, 36)));

        LinearLayout.LayoutParams raLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        raLp.setMarginStart(ExtraSettingsUi.dp(context, 12));
        mainHeader.addView(rightActs, raLp);

        mainCol.addView(mainHeader, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mainCol.addView(recyclerView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        rootColumn.addView(mainCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        final WorkspaceRefs refs = new WorkspaceRefs(page, context, subtitle, statusGroup, typeGroup, sortGroup);
        refs.checkUpdateBtn = checkUpdateBtn;
        refs.updatablePill = updatablePill;
        WORKSPACES.put(page, refs);
        refreshUpdatableIdsCache(refs);
        updateCheckUpdatesUi(refs);

        final Runnable updateListener = new Runnable() {
            @Override
            public void run() {
                refreshUpdatableIdsCache(refs);
                updateCheckUpdatesUi(refs);
                if (page.adapter != null) {
                    page.adapter.notifyDataSetChanged();
                }
            }
        };
        TabletWorkshopAutoUpdateHelper.addListener(updateListener);
        rootColumn.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                TabletWorkshopAutoUpdateHelper.addListener(updateListener);
                updateCheckUpdatesUi(refs);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                TabletWorkshopAutoUpdateHelper.removeListener(updateListener);
            }
        });

        // 预热工坊封面索引，索引完成后主动刷新可见卡片（解决首次打开只显示占位图问题）
        TabletModCoverLoader.warmIndexAsync(context, new Runnable() {
            @Override
            public void run() {
                if (page.adapter != null) {
                    page.adapter.notifyDataSetChanged();
                }
            }
        });

        rebuildStaticSidebarRows(refs);
        refreshWideSidebarCounts(page);
    }

    /** 宽屏下用于 filterMods：返回当前条目是否满足左侧「类型」筛选（状态与搜索词仍由原 filterMods 处理）。 */
    public static boolean matchesWideTypeFilter(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || entry == null) {
            return true;
        }
        WorkspaceRefs refs = WORKSPACES.get(page);
        if (refs == null || TYPE_ALL.equals(refs.activeTypeFilter) || TextUtils.isEmpty(refs.activeTypeFilter)) {
            return true;
        }
        if (TYPE_CORE.equals(refs.activeTypeFilter)) {
            return page.tabletIsLibraryLike(entry);
        }
        if (TYPE_CONTENT.equals(refs.activeTypeFilter)) {
            return !page.tabletIsLibraryLike(entry);
        }
        if (refs.activeTypeFilter.startsWith(TYPE_TAG_PREFIX)) {
            String targetTag = refs.activeTypeFilter.substring(TYPE_TAG_PREFIX.length()).trim().toLowerCase(Locale.ROOT);
            for (String tag : extractTags(entry)) {
                if (tag.toLowerCase(Locale.ROOT).equals(targetTag)) {
                    return true;
                }
            }
            return false;
        }
        if (refs.activeTypeFilter.startsWith(TYPE_GROUP_PREFIX)) {
            String targetGroupId = refs.activeTypeFilter.substring(TYPE_GROUP_PREFIX.length());
            return targetGroupId.equals(page.tabletGroupIdForEntry(entry));
        }
        return true;
    }

    /**
     * 方案 A：原生 manifest 标签优先；为空时按 displayName/description/modId 高置信度关键词智能推断分类，
     * 低置信度不返回无意义的通用「内容」标签。
     */
    public static List<String> extractTags(ExtraSettingsRepository.ModEntry entry) {
        List<String> out = new ArrayList<>();
        if (entry == null) {
            return out;
        }
        Set<String> seen = new LinkedHashSet<>();
        if (!TextUtils.isEmpty(entry.category)) {
            String[] parts = entry.category.split("[,，/;；、|]+");
            for (String raw : parts) {
                if (raw == null) continue;
                String t = raw.trim();
                if (t.isEmpty() || t.length() > 24) continue;
                String low = t.toLowerCase(Locale.ROOT);
                // 跳过上游兜底的通用词「内容/content」，避免满屏都是无信息标签
                if ("内容".equals(t) || "内容扩展".equals(t) || "content".equals(low)) {
                    continue;
                }
                if (seen.add(low)) {
                    out.add(t);
                }
            }
        }
        if (!out.isEmpty()) {
            return out;
        }
        // 关键词智能推断（高置信度）
        String hay = ((entry.displayName != null ? entry.displayName : "") + " "
            + (entry.description != null ? entry.description : "") + " "
            + (entry.modId != null ? entry.modId : "")).toLowerCase(Locale.ROOT);
        if (containsAny(hay, "playable character", "new character", "custom character", "新角色", "可选角色", "可玩角色", "职业")) {
            addIfNew(out, seen, "角色");
        }
        if (containsAny(hay, "card art", "portrait", "illustration", "skin", "reskin", "sprite", "立绘", "卡面", "皮肤", "美术", "替换", "插画")) {
            addIfNew(out, seen, "美术");
        }
        if (containsAny(hay, "multiplayer", "co-op", "coop", "online", "pvp", "联机", "多人", "协同")) {
            addIfNew(out, seen, "联机");
        }
        if (containsAny(hay, "relic", "遗物")) {
            addIfNew(out, seen, "遗物");
        }
        if (containsAny(hay, "potion", "药水")) {
            addIfNew(out, seen, "药水");
        }
        if (containsAny(hay, "card pool", "new cards", "add cards", "卡牌", "牌池")) {
            addIfNew(out, seen, "卡牌");
        }
        if (containsAny(hay, "qol", "quality of life", "ui", "hud", "overlay", "tooltip", "shortcut", "便捷", "界面", "显示", "提示", "增强", "美化")) {
            addIfNew(out, seen, "界面/便捷");
        }
        if (containsAny(hay, "localization", "translation", "chinese", "汉化", "中文", "翻译")) {
            addIfNew(out, seen, "汉化");
        }
        if (containsAny(hay, "audio", "sound", "music", "voice", "sfx", "bgm", "音效", "音乐", "语音")) {
            addIfNew(out, seen, "音效");
        }
        if (containsAny(hay, "library", "framework", "shared", "compat api", "mod api", "前置", "支持库", "通用库")) {
            addIfNew(out, seen, "前置库");
        }
        if (containsAny(hay, "ancient", "boss", "act ", "spire", "expansion", "hextech", "事件", "先古", "拓展", "扩展", "海克斯")) {
            addIfNew(out, seen, "扩展");
        }
        return out;
    }

    private static boolean containsAny(String haystack, String... needles) {
        if (TextUtils.isEmpty(haystack)) return false;
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static void addIfNew(List<String> out, Set<String> seen, String label) {
        String low = label.toLowerCase(Locale.ROOT);
        if (seen.add(low)) {
            out.add(label);
        }
    }

    /** 判断某个 MOD 当前是否属于“缺少依赖”问题（供 filterMods 与左侧计数共用同一口径）。 */
    public static boolean hasDependencyIssue(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        if (page == null || entry == null || page.issuesByModId == null) {
            return false;
        }
        List<ModsPage.ModIssue> issues = page.issuesByModId.get(entry.modId);
        if (issues == null || issues.isEmpty()) {
            return false;
        }
        for (ModsPage.ModIssue issue : issues) {
            if (issue == null) continue;
            if (ModsPage.ModIssue.TYPE_DEPENDENCY.equals(issue.type)
                || ModsPage.ModIssue.TYPE_DEPENDENCY_DISABLED.equals(issue.type)) {
                return true;
            }
        }
        return false;
    }

    /** 宽屏下统一排序（收藏置顶 + 支持 按名称 / 按更新时间 / 按大小 + 升序/降序切换）。 */
    public static void sortWideMods(final ModsPage page, List<ExtraSettingsRepository.ModEntry> mods) {
        if (page == null || mods == null || mods.isEmpty()) {
            return;
        }
        dedupeMods(page, mods);
        if (mods.size() <= 1) {
            return;
        }
        WorkspaceRefs refs = WORKSPACES.get(page);
        final String mode = TextUtils.isEmpty(page.sortMode) ? SORT_INSTALLED : page.sortMode;
        final boolean desc = refs != null ? refs.sortDescending : SORT_INSTALLED.equals(mode);
        final Set<String> favs = TabletModMetaStore.getFavorites(page.context);

        Collections.sort(mods, new Comparator<ExtraSettingsRepository.ModEntry>() {
            @Override
            public int compare(ExtraSettingsRepository.ModEntry a, ExtraSettingsRepository.ModEntry b) {
                boolean fa = a != null && !TextUtils.isEmpty(a.modId) && favs.contains(a.modId.trim());
                boolean fb = b != null && !TextUtils.isEmpty(b.modId) && favs.contains(b.modId.trim());
                if (fa != fb) {
                    return fa ? -1 : 1;
                }
                int cmp;
                if (SORT_NAME.equals(mode)) {
                    String na = a == null ? "" : safeStr(page.tabletDisplayNameFor(a));
                    String nb = b == null ? "" : safeStr(page.tabletDisplayNameFor(b));
                    cmp = na.compareToIgnoreCase(nb);
                } else if (SORT_SIZE.equals(mode)) {
                    long sa = cachedModSize(a);
                    long sb = cachedModSize(b);
                    cmp = Long.compare(sa, sb);
                } else {
                    long ta = (a != null && a.manifestFile != null) ? a.manifestFile.lastModified() : 0L;
                    long tb = (b != null && b.manifestFile != null) ? b.manifestFile.lastModified() : 0L;
                    cmp = Long.compare(ta, tb);
                }
                return desc ? -cmp : cmp;
            }
        });
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }

    /**
     * 同一 MOD 可能同时被扫描到两份（例如本地目录与工坊库各一份），
     * 列表与侧栏计数统一按 modId 去重，优先保留启用状态的那一条。
     */
    private static void dedupeMods(ModsPage page, List<ExtraSettingsRepository.ModEntry> mods) {
        if (page == null || mods == null || mods.size() <= 1) {
            return;
        }
        LinkedHashMap<String, ExtraSettingsRepository.ModEntry> unique = new LinkedHashMap<>();
        for (ExtraSettingsRepository.ModEntry entry : mods) {
            if (entry == null) {
                continue;
            }
            String key = entry.modId != null ? entry.modId.trim().toLowerCase(Locale.ROOT) : "";
            if (key.isEmpty()) {
                key = "obj:" + System.identityHashCode(entry);
            }
            ExtraSettingsRepository.ModEntry prev = unique.get(key);
            if (prev == null) {
                unique.put(key, entry);
            } else if (isModDisabledEntry(page, prev) && !isModDisabledEntry(page, entry)) {
                unique.put(key, entry);
            }
        }
        if (unique.size() != mods.size()) {
            mods.clear();
            mods.addAll(unique.values());
        }
    }

    private static boolean isModDisabledEntry(ModsPage page, ExtraSettingsRepository.ModEntry entry) {
        try {
            return page != null && page.repository != null && page.cachedSettings != null
                && page.repository.isModDisabled(page.cachedSettings, entry);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 最终渲染兜底：提交给列表适配器前，同一 MOD（按 modId）只保留一张卡片。
     * 覆盖筛选、分组、扁平列表等所有构建路径，避免同一 MOD 显示两次。
     */
    public static void dedupeListItemList(List<?> items) {
        if (items == null || items.size() <= 1) {
            return;
        }
        try {
            Class<?> itemClass = Class.forName("com.godot.game.ModsPage$ListItem");
            Field fType = itemClass.getDeclaredField("type");
            fType.setAccessible(true);
            Field fEntry = itemClass.getDeclaredField("entry");
            fEntry.setAccessible(true);
            Set<String> seen = new LinkedHashSet<>();
            java.util.Iterator<?> iterator = items.iterator();
            while (iterator.hasNext()) {
                Object item = iterator.next();
                if (item == null || fType.getInt(item) != 2) {
                    continue;
                }
                Object entry = fEntry.get(item);
                if (!(entry instanceof ExtraSettingsRepository.ModEntry)) {
                    continue;
                }
                String modId = ((ExtraSettingsRepository.ModEntry) entry).modId;
                String key = modId != null ? modId.trim().toLowerCase(Locale.ROOT) : "";
                if (key.isEmpty()) {
                    continue;
                }
                if (!seen.add(key)) {
                    iterator.remove();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 横屏两栏工作区专用：按「已保存顺序」构建分组桶，并把真实分组 id 写进扁平列表项。
     * 基线在横屏走扁平列表时不生成分组桶（currentBuckets 为空、ListItem.bucket 为空），
     * 拖拽排序会因为找不到桶而直接失效；这里补齐后拖放落点与顺序持久化才能走通。
     * 返回 true 表示已处理，调用方跳过原有扁平逻辑。
     */
    public static boolean buildWideFlatList(ModsPage page, List<ExtraSettingsRepository.ModEntry> mods) {
        if (page == null) {
            return false;
        }
        String mode = TextUtils.isEmpty(page.sortMode) ? SORT_INSTALLED : page.sortMode;
        if (!SORT_INSTALLED.equals(mode)) {
            // 名称/大小排序下顺序由排序规则决定，保持原有扁平排序
            return false;
        }
        try {
            Method buildGroups = ModsPage.class.getDeclaredMethod("buildModGroups", List.class);
            buildGroups.setAccessible(true);
            Object rawBuckets = buildGroups.invoke(page, mods);
            if (!(rawBuckets instanceof List)) {
                return false;
            }
            List<?> buckets = (List<?>) rawBuckets;
            Field fCurrent = ModsPage.class.getDeclaredField("currentBuckets");
            fCurrent.setAccessible(true);
            Object current = fCurrent.get(page);
            if (current instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> bucketList = (List<Object>) current;
                bucketList.clear();
                bucketList.addAll(buckets);
            }
            Field fListItems = ModsPage.class.getDeclaredField("listItems");
            fListItems.setAccessible(true);
            Object listItems = fListItems.get(page);
            if (!(listItems instanceof List)) {
                return false;
            }
            @SuppressWarnings("unchecked")
            List<Object> items = (List<Object>) listItems;
            Class<?> bucketClass = Class.forName("com.godot.game.ModsPage$ModGroupBucket");
            Field fEntries = bucketClass.getDeclaredField("entries");
            fEntries.setAccessible(true);
            Field fId = bucketClass.getDeclaredField("id");
            fId.setAccessible(true);
            Field fUserCreated = bucketClass.getDeclaredField("userCreated");
            fUserCreated.setAccessible(true);
            Class<?> itemClass = Class.forName("com.godot.game.ModsPage$ListItem");
            Method modFactory = itemClass.getDeclaredMethod("mod", String.class, ExtraSettingsRepository.ModEntry.class);
            modFactory.setAccessible(true);
            for (Object bucket : buckets) {
                if (bucket == null) {
                    continue;
                }
                Object entries = fEntries.get(bucket);
                if (!(entries instanceof List)) {
                    continue;
                }
                List<?> entryList = (List<?>) entries;
                if (entryList.isEmpty() && !fUserCreated.getBoolean(bucket)) {
                    continue;
                }
                String id = (String) fId.get(bucket);
                for (Object entry : entryList) {
                    if (entry == null) {
                        continue;
                    }
                    items.add(modFactory.invoke(null, id, entry));
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static long cachedModSize(ExtraSettingsRepository.ModEntry entry) {
        if (entry == null || entry.manifestFile == null) {
            return 0L;
        }
        File dir = entry.manifestFile.getParentFile();
        if (dir == null || !dir.exists()) {
            return 0L;
        }
        String key = dir.getAbsolutePath() + "@" + entry.manifestFile.lastModified();
        Long cached = SIZE_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        long total = dirSizeQuick(dir, 0);
        SIZE_CACHE.put(key, total);
        return total;
    }

    private static long dirSizeQuick(File dir, int depth) {
        if (dir == null || !dir.exists() || depth > 4) {
            return 0L;
        }
        if (dir.isFile()) {
            return dir.length();
        }
        long sum = 0L;
        File[] list = dir.listFiles();
        if (list == null) {
            return 0L;
        }
        for (File f : list) {
            sum += dirSizeQuick(f, depth + 1);
        }
        return sum;
    }

    /** 刷新左侧筛选计数、选中态、自定义分组项以及右侧副标题统计。 */
    public static void refreshWideSidebarCounts(ModsPage page) {
        if (page == null) {
            return;
        }
        WorkspaceRefs refs = WORKSPACES.get(page);
        if (refs == null) {
            return;
        }

        List<ExtraSettingsRepository.ModEntry> allMods = page.tabletGetLoadedMods();
        if (allMods == null) {
            allMods = new ArrayList<>();
        }
        if (!allMods.isEmpty()) {
            TabletModMetaStore.syncScannedMods(refs.context, allMods);
            // 与列表一致：重复扫描到的同一 MOD 只计一次
            dedupeMods(page, allMods);
        }
        Set<String> favorites = TabletModMetaStore.getFavorites(refs.context);
        JSONObject settings = page.cachedSettings;

        int total = allMods.size();
        int enabledCount = 0;
        int disabledCount = 0;
        int depIssueCount = 0;
        int favCount = 0;
        int coreCount = 0;
        int contentCount = 0;
        Map<String, Integer> userGroupCounts = new HashMap<>();
        Map<String, Integer> tagCounts = new HashMap<>();
        Map<String, String> tagDisplay = new LinkedHashMap<>();

        for (ExtraSettingsRepository.ModEntry entry : allMods) {
            if (entry == null) continue;
            boolean disabled = false;
            if (settings != null && page.repository != null) {
                try {
                    disabled = page.repository.isModDisabled(settings, entry);
                } catch (Throwable ignored) {
                }
            }
            if (disabled) {
                disabledCount++;
            } else {
                enabledCount++;
            }
            if (hasDependencyIssue(page, entry)) {
                depIssueCount++;
            }
            if (!TextUtils.isEmpty(entry.modId) && favorites.contains(entry.modId.trim())) {
                favCount++;
            }
            if (page.tabletIsLibraryLike(entry)) {
                coreCount++;
            } else {
                contentCount++;
            }
            for (String tag : extractTags(entry)) {
                String low = tag.toLowerCase(Locale.ROOT);
                if (!tagDisplay.containsKey(low)) {
                    tagDisplay.put(low, tag);
                }
                Integer prevT = tagCounts.get(low);
                tagCounts.put(low, prevT == null ? 1 : prevT + 1);
            }
            String gid = page.tabletGroupIdForEntry(entry);
            if (!TextUtils.isEmpty(gid)) {
                Integer prev = userGroupCounts.get(gid);
                userGroupCounts.put(gid, prev == null ? 1 : prev + 1);
            }
        }

        // 将模组自带标签按数量降序排列（取前 MAX_SIDEBAR_TAGS 个）
        List<Map.Entry<String, Integer>> sortedTags = new ArrayList<>(tagCounts.entrySet());
        Collections.sort(sortedTags, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                int c = Integer.compare(b.getValue(), a.getValue());
                if (c != 0) return c;
                return a.getKey().compareTo(b.getKey());
            }
        });
        if (sortedTags.size() > MAX_SIDEBAR_TAGS) {
            sortedTags = new ArrayList<>(sortedTags.subList(0, MAX_SIDEBAR_TAGS));
        }

        // 检查模组原生标签或用户分组是否有变动，变动则重建“类型”列表
        List<String> userGroups = page.tabletGetUserGroups();
        if (userGroups == null) {
            userGroups = new ArrayList<>();
        }
        StringBuilder sigSb = new StringBuilder();
        for (Map.Entry<String, Integer> te : sortedTags) {
            sigSb.append(te.getKey()).append(",");
        }
        sigSb.append("||").append(TextUtils.join("|", userGroups));
        String sig = sigSb.toString();
        if (!sig.equals(refs.lastTypeSig)) {
            refs.lastTypeSig = sig;
            rebuildTypeRows(refs, sortedTags, tagDisplay, userGroups);
        }

        // 更新副标题
        String subText = TabletUiHelper.tr(
            refs.context,
            total + " 个已安装 · " + enabledCount + " 个启用",
            total + " 個已安裝 · " + enabledCount + " 個啟用",
            total + " installed · " + enabledCount + " enabled"
        );
        refs.baseSubtitle = subText;
        updateCheckUpdatesUi(refs);

        // 更新状态行数字与高亮
        String curFilter = TextUtils.isEmpty(page.filter) ? "all" : page.filter;
        for (OptionRow row : refs.statusRows) {
            if ("all".equals(row.key)) {
                row.count.setText(String.valueOf(total));
            } else if ("enabled".equals(row.key)) {
                row.count.setText(String.valueOf(enabledCount));
            } else if ("disabled".equals(row.key)) {
                row.count.setText(String.valueOf(disabledCount));
            } else if (FILTER_DEP_ISSUES.equals(row.key)) {
                row.count.setText(String.valueOf(depIssueCount));
            } else if (FILTER_FAVORITES.equals(row.key)) {
                row.count.setText(String.valueOf(favCount));
            }
            boolean active = row.key.equals(curFilter);
            styleOptionRow(refs.context, row, active);
        }

        // 更新类型/分组行数字与高亮
        for (OptionRow row : refs.typeRows) {
            if (TYPE_ALL.equals(row.key)) {
                row.count.setText("");
            } else if (TYPE_CORE.equals(row.key)) {
                row.count.setText(String.valueOf(coreCount));
            } else if (TYPE_CONTENT.equals(row.key)) {
                row.count.setText(String.valueOf(contentCount));
            } else if (row.key.startsWith(TYPE_TAG_PREFIX)) {
                String tagKey = row.key.substring(TYPE_TAG_PREFIX.length());
                Integer c = tagCounts.get(tagKey);
                row.count.setText(String.valueOf(c == null ? 0 : c));
            } else if (row.key.startsWith(TYPE_GROUP_PREFIX)) {
                String gid = row.key.substring(TYPE_GROUP_PREFIX.length());
                Integer c = userGroupCounts.get(gid);
                row.count.setText(String.valueOf(c == null ? 0 : c));
            }
            boolean active = row.key.equals(refs.activeTypeFilter);
            styleOptionRow(refs.context, row, active);
        }

        // 更新排序行高亮与升降序箭头
        String curSort = TextUtils.isEmpty(page.sortMode) ? SORT_INSTALLED : page.sortMode;
        for (OptionRow row : refs.sortRows) {
            boolean active = row.key.equals(curSort);
            row.count.setText(active ? (refs.sortDescending ? "↓" : "↑") : "");
            styleOptionRow(refs.context, row, active);
        }
    }

    /** 构建宽屏新版两列模组卡片（封面 + 标题/作者·版本/简介/标签 + 开关；无拖柄与原位展开）。 */
    public static View createWideModCardShell(Context context) {
        MaterialCardView card = ExtraSettingsUi.clickableCard(context);
        card.setRadius(ExtraSettingsUi.dp(context, 14));
        card.setUseCompatPadding(false);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = 0;
        lp.bottomMargin = 0;
        card.setLayoutParams(lp);

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.TOP);
        int pad = ExtraSettingsUi.dp(context, 13);
        row.setPadding(pad, pad, pad, pad);
        row.setTag("wide_root");

        // 左侧圆角方形封面
        final int coverPx = ExtraSettingsUi.dp(context, 60);
        final int coverRadiusPx = ExtraSettingsUi.dp(context, 11);
        ImageView cover = new ImageView(context);
        cover.setTag("cover");
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), coverRadiusPx);
            }
        });
        cover.setClipToOutline(true);
        row.addView(cover, new LinearLayout.LayoutParams(coverPx, coverPx));

        // 右侧主体列
        LinearLayout body = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bodyLp.setMarginStart(ExtraSettingsUi.dp(context, 12));

        // 顶部行：标题 + 拨动开关
        LinearLayout topRow = ExtraSettingsUi.horizontal(context);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = ExtraSettingsUi.text(context, "", 14f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
        title.setTag("title");
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 4));
        topRow.addView(title, titleLp);

        TextView favBtn = ExtraSettingsUi.text(context, "☆", 16f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        favBtn.setTag("fav_btn");
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setClickable(true);
        favBtn.setFocusable(true);
        ExtraSettingsUi.applyRipple(favBtn);
        int favSz = ExtraSettingsUi.dp(context, 28);
        LinearLayout.LayoutParams favLp = new LinearLayout.LayoutParams(favSz, favSz);
        favLp.setMarginEnd(ExtraSettingsUi.dp(context, 2));
        topRow.addView(favBtn, favLp);

        MaterialSwitch switchView = new MaterialSwitch(context);
        switchView.setTag("switch");
        TabletThemeManager.tintSwitch(switchView);
        switchView.setScaleX(0.84f);
        switchView.setScaleY(0.84f);
        switchView.setMinWidth(0);
        switchView.setMinimumWidth(0);
        switchView.setPadding(0, 0, 0, 0);
        topRow.addView(switchView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ExtraSettingsUi.dp(context, 28)));
        body.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 作者 · 版本
        TextView meta = ExtraSettingsUi.text(context, "", 11.5f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        meta.setTag("meta");
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = ExtraSettingsUi.dp(context, 2);
        body.addView(meta, metaLp);

        // 简介（最多 2 行，超出省略）
        TextView desc = ExtraSettingsUi.text(context, "", 11.5f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
        desc.setTag("desc");
        desc.setMaxLines(2);
        desc.setMinLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        desc.setLineSpacing(ExtraSettingsUi.dp(context, 2), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = ExtraSettingsUi.dp(context, 5);
        body.addView(desc, descLp);

        // 底部标签行
        LinearLayout tagsRow = ExtraSettingsUi.horizontal(context);
        tagsRow.setTag("tags");
        tagsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tagsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagsLp.topMargin = ExtraSettingsUi.dp(context, 8);
        body.addView(tagsRow, tagsLp);

        row.addView(body, bodyLp);

        // 拖拽排序把手：长按后触发与竖屏一致的拖拽排序
        TextView dragHandle = ExtraSettingsUi.text(context, "≡", 20f, ExtraSettingsUi.COLOR_MUTED, Typeface.BOLD);
        dragHandle.setTag("drag_handle");
        dragHandle.setGravity(Gravity.CENTER);
        dragHandle.setClickable(true);
        dragHandle.setFocusable(true);
        dragHandle.setContentDescription(TabletUiHelper.tr(context, "长按拖拽排序", "長按拖曳排序", "Long press to reorder"));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(context, 28),
            ExtraSettingsUi.dp(context, 36)
        );
        handleLp.gravity = Gravity.CENTER_VERTICAL;
        handleLp.setMarginStart(ExtraSettingsUi.dp(context, 4));
        row.addView(dragHandle, handleLp);

        card.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    /** 绑定宽屏新版两列卡片内容与点击/长按/开关交互。 */
    public static void bindWideModCard(
        final ModsPage page,
        final MaterialCardView card,
        final ExtraSettingsRepository.ModEntry entry,
        final boolean enabled,
        final boolean selected,
        final boolean hasIssues
    ) {
        if (page == null || card == null || entry == null) {
            return;
        }
        final Context ctx = page.context;
        ImageView cover = card.findViewWithTag("cover");
        TextView desc = card.findViewWithTag("desc");
        LinearLayout tagsRow = card.findViewWithTag("tags");

        if (cover != null) {
            TabletModCoverLoader.bindCover(cover, entry, entry.modId, 11);
        }
        if (desc != null) {
            String rawDesc = TabletUiHelper.formatWorkshopDetailDescription(entry.description);
            if (TextUtils.isEmpty(rawDesc)) {
                rawDesc = TabletUiHelper.tr(ctx, "暂无简介。", "暫無簡介。", "No description.");
            }
            desc.setText(rawDesc);
        }
        if (tagsRow != null) {
            renderWideCardTags(ctx, page, tagsRow, entry);
        }
        // 去掉 ★ 标题前缀，改用卡片右上角独立可点收藏图标按钮
        TextView titleView = card.findViewWithTag("title");
        if (titleView != null) {
            String baseTitle = page.tabletDisplayNameFor(entry);
            if (TextUtils.isEmpty(baseTitle)) {
                baseTitle = !TextUtils.isEmpty(entry.displayName) ? entry.displayName : entry.modId;
            }
            titleView.setText(baseTitle);
        }
        final TextView favBtn = card.findViewWithTag("fav_btn");
        if (favBtn != null) {
            updateWideCardFavIcon(favBtn, TabletModMetaStore.isFavorite(ctx, entry.modId));
            favBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean nowFav = TabletModMetaStore.toggleFavorite(ctx, entry.modId);
                    updateWideCardFavIcon(favBtn, nowFav);
                    TabletHaptics.vibrateToggle(ctx);
                    refreshWideSidebarCounts(page);
                    if (FILTER_FAVORITES.equals(page.filter)) {
                        page.tabletReloadMods();
                    }
                }
            });
        }

        // 卡片边框与底色（统一沿用当前 App 配色）
        applyWideCardStyle(ctx, card, enabled, selected, hasIssues);

        final TextView dragHandle = card.findViewWithTag("drag_handle");
        if (dragHandle != null) {
            dragHandle.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    return TabletModsDragHelper.startDrag(page, dragHandle, card, entry);
                }
            });
            dragHandle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean curEnabled = enabled;
                    if (page.cachedSettings != null && page.repository != null) {
                        try {
                            curEnabled = !page.repository.isModDisabled(page.cachedSettings, entry);
                        } catch (Throwable ignored) {
                        }
                    }
                    TabletModAssistantHelper.showModDetailDialog(page, entry, curEnabled);
                }
            });
        }

        // 点击卡片：多选模式切换选中；否则弹出完整详情弹窗
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (page.selectedModIds != null && !page.selectedModIds.isEmpty()) {
                    page.tabletToggleSelected(entry.modId);
                } else {
                    boolean curEnabled = enabled;
                    if (page.cachedSettings != null && page.repository != null) {
                        try {
                            curEnabled = !page.repository.isModDisabled(page.cachedSettings, entry);
                        } catch (Throwable ignored) {
                        }
                    }
                    TabletModAssistantHelper.showModDetailDialog(page, entry, curEnabled);
                }
            }
        });
    }

    /** 宽屏卡片在选中/启禁状态变化时更新边框和底色。 */
    public static void applyWideCardStyle(Context ctx, MaterialCardView card, boolean enabled, boolean selected, boolean hasIssues) {
        if (ctx == null || card == null) {
            return;
        }
        int bg;
        int stroke;
        float strokeDp;
        if (selected) {
            bg = TabletThemeManager.enabledModCardFill();
            stroke = ExtraSettingsUi.COLOR_PRIMARY;
            strokeDp = 2f;
        } else if (hasIssues) {
            bg = TabletThemeManager.warnModCardFill();
            stroke = ExtraSettingsUi.COLOR_WARNING;
            strokeDp = 1.5f;
        } else if (enabled) {
            bg = ExtraSettingsUi.COLOR_SURFACE_CONTAINER;
            stroke = TabletThemeManager.primaryTint(82, 110);
            strokeDp = 1f;
        } else {
            bg = TabletThemeManager.elevatedCardFill();
            stroke = TabletThemeManager.subtleStroke();
            strokeDp = 1f;
        }
        card.setCardBackgroundColor(bg);
        card.setStrokeColor(stroke);
        card.setStrokeWidth(Math.max(1, ExtraSettingsUi.dp(ctx, strokeDp)));
    }

    /** 宽屏卡片在多选状态切换时刷新样式（无需操作已移除的 details/handle）。 */
    public static void updateWideCardSelection(ModsPage page, MaterialCardView card, ExtraSettingsRepository.ModEntry entry, boolean enabled) {
        if (page == null || card == null || entry == null) {
            return;
        }
        boolean selected = page.selectedModIds != null && page.selectedModIds.contains(entry.modId);
        boolean hasIssues = page.issuesByModId != null && page.issuesByModId.containsKey(entry.modId);
        applyWideCardStyle(page.context, card, enabled, selected, hasIssues);
        LinearLayout tagsRow = card.findViewWithTag("tags");
        if (tagsRow != null) {
            renderWideCardTags(page.context, page, tagsRow, entry);
        }
        TextView titleView = card.findViewWithTag("title");
        if (titleView != null) {
            String baseTitle = page.tabletDisplayNameFor(entry);
            if (TextUtils.isEmpty(baseTitle)) {
                baseTitle = !TextUtils.isEmpty(entry.displayName) ? entry.displayName : entry.modId;
            }
            titleView.setText(baseTitle);
        }
        TextView favBtn = card.findViewWithTag("fav_btn");
        if (favBtn != null) {
            updateWideCardFavIcon(favBtn, TabletModMetaStore.isFavorite(page.context, entry.modId));
        }
        View sw = card.findViewWithTag("switch");
        if (sw instanceof MaterialSwitch) {
            sw.setEnabled(page.selectedModIds == null || page.selectedModIds.isEmpty());
        }
    }

    private static void updateWideCardFavIcon(TextView favBtn, boolean fav) {
        if (favBtn == null) {
            return;
        }
        favBtn.setText(fav ? "★" : "☆");
        favBtn.setTextColor(fav ? TabletThemeManager.starGold() : TabletThemeManager.withAlpha(ExtraSettingsUi.COLOR_MUTED, 150));
    }

    private static void renderWideCardTags(Context ctx, ModsPage page, LinearLayout tagsRow, ExtraSettingsRepository.ModEntry entry) {
        tagsRow.removeAllViews();
        if (TabletModMetaStore.isNew(ctx, entry.modId)) {
            addCardTag(
                ctx,
                tagsRow,
                TabletUiHelper.tr(ctx, "新", "新", "NEW"),
                ExtraSettingsUi.COLOR_ON_PRIMARY,
                ExtraSettingsUi.COLOR_PRIMARY,
                ExtraSettingsUi.COLOR_PRIMARY
            );
        }
        List<String> rawTags = extractTags(entry);
        if (!rawTags.isEmpty()) {
            int max = Math.min(rawTags.size(), 3);
            for (int i = 0; i < max; i++) {
                addCardTag(ctx, tagsRow, rawTags.get(i), ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, TabletThemeManager.tagStroke(), TabletThemeManager.tagBg());
            }
        } else if (page.tabletIsLibraryLike(entry)) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "前置库", "前置庫", "Library"), ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, TabletThemeManager.tagStroke(), TabletThemeManager.tagBg());
        }
        // 可更新徽章（来自单轮缓存的 updatableWorkshopIds，零 per-card IO）
        WorkspaceRefs wsRefs = WORKSPACES.get(page);
        if (wsRefs != null && !wsRefs.updatableWorkshopIds.isEmpty()) {
            String wsId = TabletModCoverLoader.lookupPublishedFileId(entry.modId, entry);
            if (!TextUtils.isEmpty(wsId) && wsRefs.updatableWorkshopIds.contains(wsId.trim())) {
                addCardTag(
                    ctx,
                    tagsRow,
                    TabletUiHelper.tr(ctx, "可更新", "可更新", "Update"),
                    ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                    ExtraSettingsUi.COLOR_PRIMARY,
                    ExtraSettingsUi.COLOR_PRIMARY_CONTAINER
                );
            }
        }
        appendIssueTags(ctx, page, tagsRow, entry);
    }

    private static void appendIssueTags(Context ctx, ModsPage page, LinearLayout tagsRow, ExtraSettingsRepository.ModEntry entry) {
        if (page.issuesByModId == null) {
            return;
        }
        List<ModsPage.ModIssue> issues = page.issuesByModId.get(entry.modId);
        if (issues == null || issues.isEmpty()) {
            return;
        }
        boolean missingDep = false;
        boolean disabledDep = false;
        boolean missingFile = false;
        boolean loadOrder = false;
        boolean gameVer = false;
        for (ModsPage.ModIssue issue : issues) {
            if (issue == null || issue.type == null) continue;
            if (ModsPage.ModIssue.TYPE_DEPENDENCY.equals(issue.type)) missingDep = true;
            else if (ModsPage.ModIssue.TYPE_DEPENDENCY_DISABLED.equals(issue.type)) disabledDep = true;
            else if (ModsPage.ModIssue.TYPE_MISSING_PCK.equals(issue.type) || ModsPage.ModIssue.TYPE_MISSING_DLL.equals(issue.type)) missingFile = true;
            else if (ModsPage.ModIssue.TYPE_LOAD_ORDER.equals(issue.type)) loadOrder = true;
            else if (ModsPage.ModIssue.TYPE_GAME_VERSION.equals(issue.type)) gameVer = true;
        }
        if (missingDep) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "缺依赖", "缺依賴", "Missing dep"),
                ExtraSettingsUi.COLOR_ERROR, TabletThemeManager.errorTint(95, 110), TabletThemeManager.errorTint(30, 24));
        } else if (disabledDep) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "依赖未启用", "依賴未啟用", "Dep off"),
                ExtraSettingsUi.COLOR_WARNING, TabletThemeManager.warningTint(95, 110), TabletThemeManager.warningTint(28, 24));
        }
        if (missingFile) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "缺文件", "缺檔案", "Missing file"),
                ExtraSettingsUi.COLOR_ERROR, TabletThemeManager.errorTint(95, 110), TabletThemeManager.errorTint(30, 24));
        }
        if (loadOrder) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "顺序冲突", "順序衝突", "Order"),
                ExtraSettingsUi.COLOR_WARNING, TabletThemeManager.warningTint(95, 110), TabletThemeManager.warningTint(28, 24));
        } else if (gameVer) {
            addCardTag(ctx, tagsRow, TabletUiHelper.tr(ctx, "版本不符", "版本不符", "Version"),
                ExtraSettingsUi.COLOR_WARNING, TabletThemeManager.warningTint(95, 110), TabletThemeManager.warningTint(28, 24));
        }
    }

    private static void addCardTag(Context ctx, LinearLayout row, String label, int textColor, int strokeColor, int bgColor) {
        TextView tv = ExtraSettingsUi.text(ctx, label, 10f, textColor, Typeface.BOLD);
        tv.setSingleLine(true);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setStroke(ExtraSettingsUi.dp(ctx, 1), strokeColor);
        gd.setCornerRadius(ExtraSettingsUi.dp(ctx, 6));
        tv.setBackground(gd);
        tv.setPadding(ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (row.getChildCount() > 0) {
            lp.setMarginStart(ExtraSettingsUi.dp(ctx, 5));
        }
        row.addView(tv, lp);
    }

    private static void rebuildStaticSidebarRows(final WorkspaceRefs refs) {
        refs.statusGroup.removeAllViews();
        refs.statusRows.clear();

        addStatusRow(refs, "all", TabletUiHelper.tr(refs.context, "全部", "全部", "All"));
        addStatusRow(refs, "enabled", TabletUiHelper.tr(refs.context, "已启用", "已啟用", "Enabled"));
        addStatusRow(refs, "disabled", TabletUiHelper.tr(refs.context, "已禁用", "已停用", "Disabled"));
        addStatusRow(refs, FILTER_FAVORITES, TabletUiHelper.tr(refs.context, "已收藏", "已收藏", "Favorites"));
        addStatusRow(refs, FILTER_DEP_ISSUES, TabletUiHelper.tr(refs.context, "缺少依赖", "缺少依賴", "Missing dep"));

        refs.sortGroup.removeAllViews();
        refs.sortRows.clear();
        addSortRow(refs, SORT_NAME, TabletUiHelper.tr(refs.context, "按名称", "依名稱", "Name"));
        addSortRow(refs, SORT_INSTALLED, TabletUiHelper.tr(refs.context, "按更新时间", "依更新時間", "Updated"));
        addSortRow(refs, SORT_SIZE, TabletUiHelper.tr(refs.context, "按大小", "依大小", "Size"));
    }

    private static void rebuildTypeRows(
        final WorkspaceRefs refs,
        List<Map.Entry<String, Integer>> sortedTags,
        Map<String, String> tagDisplay,
        List<String> userGroups
    ) {
        refs.typeGroup.removeAllViews();
        refs.typeRows.clear();

        addTypeRow(refs, TYPE_ALL, TabletUiHelper.tr(refs.context, "全部类型", "全部類型", "All categories"));
        addTypeRow(refs, TYPE_CORE, TabletUiHelper.tr(refs.context, "前置库", "前置庫", "Libraries"));
        addTypeRow(refs, TYPE_CONTENT, TabletUiHelper.tr(refs.context, "内容扩展", "內容擴充", "Content"));

        boolean activeStillValid = TYPE_ALL.equals(refs.activeTypeFilter)
            || TYPE_CORE.equals(refs.activeTypeFilter)
            || TYPE_CONTENT.equals(refs.activeTypeFilter);

        // 自动填充模组自带标签
        if (sortedTags != null) {
            for (Map.Entry<String, Integer> te : sortedTags) {
                String lowKey = te.getKey();
                String label = tagDisplay.get(lowKey);
                if (TextUtils.isEmpty(label)) {
                    label = lowKey;
                }
                String key = TYPE_TAG_PREFIX + lowKey;
                if (key.equals(refs.activeTypeFilter)) {
                    activeStillValid = true;
                }
                addTypeRow(refs, key, label);
            }
        }

        // 追加用户自定义分组
        if (userGroups != null) {
            for (String gName : userGroups) {
                if (TextUtils.isEmpty(gName)) continue;
                String gid = refs.page.tabletNormalizeGroupId(gName);
                String label = refs.page.tabletGroupLabel(gid, gName);
                if (TextUtils.isEmpty(label)) {
                    label = gName;
                }
                String key = TYPE_GROUP_PREFIX + gid;
                if (key.equals(refs.activeTypeFilter)) {
                    activeStillValid = true;
                }
                addTypeRow(refs, key, label);
            }
        }
        if (!activeStillValid) {
            refs.activeTypeFilter = TYPE_ALL;
        }
    }

    private static void addStatusRow(final WorkspaceRefs refs, final String key, String label) {
        OptionRow row = createOptionRow(refs.context, key, label, true);
        row.root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                refs.page.tabletSetFilter(key);
                TabletPageTransition.animateListFilterRefresh(findRecyclerView(refs));
            }
        });
        refs.statusRows.add(row);
        refs.statusGroup.addView(row.root, optionRowLp(refs.context, refs.statusGroup.getChildCount() > 0));
    }

    private static void addTypeRow(final WorkspaceRefs refs, final String key, String label) {
        OptionRow row = createOptionRow(refs.context, key, label, true);
        row.root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                refs.activeTypeFilter = key;
                refs.page.tabletSetFilter(TextUtils.isEmpty(refs.page.filter) ? "all" : refs.page.filter);
                TabletPageTransition.animateListFilterRefresh(findRecyclerView(refs));
            }
        });
        refs.typeRows.add(row);
        refs.typeGroup.addView(row.root, optionRowLp(refs.context, refs.typeGroup.getChildCount() > 0));
    }

    private static View findRecyclerView(WorkspaceRefs refs) {
        if (refs == null || refs.page == null || !(refs.context instanceof android.app.Activity)) {
            return null;
        }
        try {
            return findRecyclerInTree(((android.app.Activity) refs.context).getWindow().getDecorView());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findRecyclerInTree(View node) {
        if (node instanceof RecyclerView) {
            return node;
        }
        if (node instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) node;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findRecyclerInTree(vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void addSortRow(final WorkspaceRefs refs, final String key, String label) {
        OptionRow row = createOptionRow(refs.context, key, label, false);
        row.root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                String cur = TextUtils.isEmpty(refs.page.sortMode) ? SORT_INSTALLED : refs.page.sortMode;
                if (key.equals(cur)) {
                    refs.sortDescending = !refs.sortDescending;
                } else {
                    // 默认：按名称升序，按时间/大小降序
                    refs.sortDescending = !SORT_NAME.equals(key);
                }
                refs.page.tabletSetSortMode(key);
            }
        });
        refs.sortRows.add(row);
        refs.sortGroup.addView(row.root, optionRowLp(refs.context, refs.sortGroup.getChildCount() > 0));
    }

    private static OptionRow createOptionRow(Context ctx, String key, String label, boolean showCount) {
        LinearLayout root = ExtraSettingsUi.horizontal(ctx);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(ExtraSettingsUi.dp(ctx, 10), 0, ExtraSettingsUi.dp(ctx, 10), 0);
        root.setClickable(true);
        root.setFocusable(true);
        ExtraSettingsUi.applyRipple(root);

        TextView labelView = ExtraSettingsUi.text(ctx, label, 12.5f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        root.addView(labelView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView countView = ExtraSettingsUi.text(ctx, showCount ? "0" : "", 11f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        countView.setSingleLine(true);
        countView.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.setMarginStart(ExtraSettingsUi.dp(ctx, 6));
        root.addView(countView, cLp);

        return new OptionRow(root, labelView, countView, key);
    }

    private static LinearLayout.LayoutParams optionRowLp(Context ctx, boolean topGap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(ctx, 34));
        if (topGap) {
            lp.topMargin = ExtraSettingsUi.dp(ctx, 2);
        }
        return lp;
    }

    private static void styleOptionRow(Context ctx, OptionRow row, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 9));
        if (active) {
            bg.setColor(TabletThemeManager.primaryTint(38, 32));
            bg.setStroke(ExtraSettingsUi.dp(ctx, 1), TabletThemeManager.primaryTint(95, 120));
            row.label.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            row.label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            row.count.setTextColor(ExtraSettingsUi.COLOR_PRIMARY);
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(0, Color.TRANSPARENT);
            row.label.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
            row.label.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            row.count.setTextColor(ExtraSettingsUi.COLOR_MUTED);
        }
        row.root.setBackground(bg);
    }

    private static LinearLayout buildGroupHeader(Context ctx, String title, String actionText, View.OnClickListener action) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ExtraSettingsUi.dp(ctx, 4), 0, ExtraSettingsUi.dp(ctx, 4), ExtraSettingsUi.dp(ctx, 6));

        TextView tv = ExtraSettingsUi.text(ctx, title, 11f, ExtraSettingsUi.COLOR_MUTED, Typeface.BOLD);
        tv.setLetterSpacing(0.06f);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!TextUtils.isEmpty(actionText) && action != null) {
            TextView act = ExtraSettingsUi.text(ctx, actionText, 11f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
            act.setClickable(true);
            act.setFocusable(true);
            act.setPadding(ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 2));
            act.setOnClickListener(action);
            row.addView(act, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return row;
    }

    private static LinearLayout buildSidebarSearchBox(Context ctx, EditText existingInput, View fallbackSearchBar) {
        LinearLayout box = ExtraSettingsUi.horizontal(ctx);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);
        bg.setStroke(ExtraSettingsUi.dp(ctx, 1), TabletThemeManager.subtleStroke());
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
        box.setBackground(bg);
        box.setPadding(ExtraSettingsUi.dp(ctx, 10), 0, ExtraSettingsUi.dp(ctx, 8), 0);

        ImageView icon = ExtraSettingsUi.icon(ctx, R.drawable.ic_search_24, ExtraSettingsUi.COLOR_MUTED, 16);
        box.addView(icon);

        if (existingInput != null) {
            detachFromParent(existingInput);
            existingInput.setTextSize(12.5f);
            existingInput.setHint(TabletUiHelper.tr(ctx, "搜索模组", "搜尋模組", "Search mods"));
            existingInput.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
            existingInput.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            existingInput.setBackgroundColor(Color.TRANSPARENT);
            existingInput.setSingleLine(true);
            existingInput.setPadding(ExtraSettingsUi.dp(ctx, 7), 0, 0, 0);
            box.addView(existingInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        } else if (fallbackSearchBar != null) {
            box.addView(fallbackSearchBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        return box;
    }

    private static MaterialButton buildSidebarOutlineButton(Context ctx, String text, int iconRes) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(text);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        btn.setStrokeColor(ColorStateList.valueOf(TabletThemeManager.subtleStroke()));
        btn.setStrokeWidth(ExtraSettingsUi.dp(ctx, 1));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 11));
        btn.setMinHeight(0);
        btn.setMinWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setSingleLine(true);
        if (iconRes != 0) {
            MaterialSymbols.applyButtonIcon(btn, iconRes, ColorStateList.valueOf(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT), 16);
        }
        return btn;
    }

    private static void refreshUpdatableIdsCache(WorkspaceRefs refs) {
        if (refs == null || refs.context == null) {
            return;
        }
        refs.updatableWorkshopIds.clear();
        try {
            SteamWorkshopLibrary library = new SteamWorkshopLibrary(refs.context);
            List<SteamWorkshopLibrary.Entry> entries = library.listEntries();
            if (entries == null || entries.isEmpty()) {
                return;
            }
            SteamWorkshopLibrary.Scope scope = library.getCurrentScope();
            java.io.File scopeRoot = scope != null ? scope.rootDir : null;
            Set<String> blocked = WorkshopUpdateBlockStore.getBlockedIds(refs.context);
            for (SteamWorkshopLibrary.Entry e : entries) {
                if (e == null || !"available".equals(e.updateStatus)) {
                    continue;
                }
                String id = e.publishedFileId != null ? e.publishedFileId.trim() : "";
                if (id.isEmpty() || blocked.contains(id)) {
                    continue;
                }
                if (WorkshopUpdateBlockStore.isInstalledLocally(refs.context, e, scopeRoot)) {
                    refs.updatableWorkshopIds.add(id);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateCheckUpdatesUi(WorkspaceRefs refs) {
        if (refs == null || refs.context == null) {
            return;
        }
        boolean checking = TabletWorkshopAutoUpdateHelper.isChecking();
        if (refs.checkUpdateBtn != null) {
            refs.checkUpdateBtn.setEnabled(!checking);
            refs.checkUpdateBtn.setAlpha(checking ? 0.6f : 1f);
            refs.checkUpdateBtn.setText(TabletUiHelper.tr(
                refs.context,
                checking ? "检查中…" : "检查更新",
                checking ? "檢查中…" : "檢查更新",
                checking ? "Checking…" : "Check Updates"
            ));
        }
        if (refs.subtitleView != null && !TextUtils.isEmpty(refs.baseSubtitle)) {
            refs.subtitleView.setText(refs.baseSubtitle);
        }
        if (refs.updatablePill != null) {
            int updatable = refs.updatableWorkshopIds.size();
            if (updatable > 0) {
                refs.updatablePill.setText(TabletUiHelper.tr(
                    refs.context,
                    updatable + " 个可更新 ↑",
                    updatable + " 個可更新 ↑",
                    updatable + " updates ↑"
                ));
                refs.updatablePill.setVisibility(View.VISIBLE);
            } else {
                refs.updatablePill.setVisibility(View.GONE);
            }
        }
    }

    private static MaterialButton buildHeaderCheckUpdatesButton(Context ctx) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(TabletUiHelper.tr(ctx, "检查更新", "檢查更新", "Check Updates"));
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setTextColor(ExtraSettingsUi.COLOR_PRIMARY);
        btn.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_SURFACE));
        btn.setStrokeColor(ColorStateList.valueOf(TabletThemeManager.primaryTint(120, 150)));
        btn.setStrokeWidth(ExtraSettingsUi.dp(ctx, 1));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
        btn.setMinHeight(0);
        btn.setMinWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setSingleLine(true);
        btn.setPadding(ExtraSettingsUi.dp(ctx, 12), 0, ExtraSettingsUi.dp(ctx, 12), 0);
        MaterialSymbols.applyButtonIcon(btn, R.drawable.ic_ms_cloud_sync_24, ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY), 16);
        return btn;
    }

    /** 横屏顶栏「工具」入口：导入 MOD / 一键启禁 / 重新扫描 / 冲突二分排障 / 兼容性预检。 */
    private static MaterialButton buildHeaderToolsButton(Context ctx) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(TabletUiHelper.tr(ctx, "工具", "工具", "Tools"));
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        btn.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_SURFACE));
        btn.setStrokeColor(ColorStateList.valueOf(TabletThemeManager.subtleStroke()));
        btn.setStrokeWidth(ExtraSettingsUi.dp(ctx, 1));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
        btn.setMinHeight(0);
        btn.setMinWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setSingleLine(true);
        btn.setPadding(ExtraSettingsUi.dp(ctx, 12), 0, ExtraSettingsUi.dp(ctx, 12), 0);
        MaterialSymbols.applyButtonIcon(btn, R.drawable.ic_build_24, ColorStateList.valueOf(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT), 16);
        return btn;
    }

    /**
     * 竖屏 / 窄横屏：在图标 chips 行末尾追加「工具」图标入口。
     * 需在 applyWideHeader 之前调用，窄横屏时会被一并提取进第二行。
     */
    public static void attachCompactToolsEntry(Context context, View compactActionsView, final ModsPage page) {
        if (context == null || page == null || !(compactActionsView instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) compactActionsView;
        HorizontalScrollView hsv = null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof HorizontalScrollView) {
                hsv = (HorizontalScrollView) child;
                break;
            }
        }
        if (hsv == null || hsv.getChildCount() == 0 || !(hsv.getChildAt(0) instanceof LinearLayout)) {
            return;
        }
        LinearLayout row = (LinearLayout) hsv.getChildAt(0);
        if (row.findViewWithTag("tablet_mod_tools_entry") != null) {
            return;
        }
        // 「重新扫描 / 导入 MOD」已收进工具下拉，隐藏基线 chips 里的重复入口
        hideBaselineToolChips(context, row);
        MaterialButton btn = new MaterialButton(context);
        btn.setTag("tablet_mod_tools_entry");
        btn.setContentDescription(TabletUiHelper.tr(context, "模组工具", "模組工具", "MOD tools"));
        btn.setGravity(Gravity.CENTER);
        btn.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        btn.setIconPadding(0);
        btn.setMinWidth(0);
        btn.setMinHeight(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setPadding(0, 0, 0, 0);
        btn.setBackgroundTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_SURFACE));
        btn.setStrokeColor(ColorStateList.valueOf(TabletThemeManager.subtleStroke()));
        btn.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        btn.setCornerRadius(ExtraSettingsUi.dp(context, 10));
        MaterialSymbols.applyButtonIcon(
            btn,
            R.drawable.ic_build_24,
            ColorStateList.valueOf(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT),
            18
        );
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                TabletModAssistantHelper.showModToolsMenu(page, v);
            }
        });
        int size = ExtraSettingsUi.dp(context, 36);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMarginStart(ExtraSettingsUi.dp(context, 8));
        row.addView(btn, lp);
    }

    /** 隐藏基线 chips 行里的「重新扫描 / 导入 MOD」按钮（文案随语言变化，做多语言匹配）。 */
    private static void hideBaselineToolChips(Context ctx, LinearLayout row) {
        if (ctx == null || row == null) {
            return;
        }
        for (int i = row.getChildCount() - 1; i >= 0; i--) {
            View child = row.getChildAt(i);
            if (!(child instanceof TextView)) {
                continue;
            }
            CharSequence raw = ((TextView) child).getText();
            if (raw == null) {
                continue;
            }
            String label = raw.toString().trim();
            boolean rescan = "重新扫描".equals(label) || "重新掃描".equals(label) || "Rescan".equalsIgnoreCase(label);
            boolean importMod = label.contains("导入") || label.contains("匯入") || label.contains("導入")
                || label.toLowerCase(Locale.ROOT).contains("import");
            if (rescan || importMod) {
                row.removeViewAt(i);
            }
        }
    }

    private static void detachFromParent(View view) {
        if (view == null) {
            return;
        }
        ViewParent parent = view.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(view);
        }
    }

    /** 保留给宽度在 600~899dp 之间的窄宽屏使用。 */
    public static void applyWideHeader(Context context, LinearLayout column, View topBarView, View compactActionsView) {
        if (!(topBarView instanceof ViewGroup) || !(compactActionsView instanceof ViewGroup)) {
            return;
        }
        List<View> topChildren = TabletUiHelper.extractChildren((ViewGroup) topBarView);
        List<View> compactChildren = TabletUiHelper.extractChildren((ViewGroup) compactActionsView);

        column.removeView(topBarView);
        column.removeView(compactActionsView);

        LinearLayout wideHeader = ExtraSettingsUi.vertical(context);
        wideHeader.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);
        int hPad = ExtraSettingsUi.dp(context, 24);
        wideHeader.setPadding(hPad, 0, hPad, ExtraSettingsUi.dp(context, 10));
        TabletUiHelper.ensureTopInset(context, wideHeader, 14);

        LinearLayout tier1 = ExtraSettingsUi.horizontal(context);
        tier1.setGravity(Gravity.CENTER_VERTICAL);

        if (!topChildren.isEmpty()) {
            View titleCluster = topChildren.get(0);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
            tier1.addView(titleCluster, titleLp);
        }

        if (!compactChildren.isEmpty()) {
            View searchBar = compactChildren.get(0);
            LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(context, 42), 1f);
            searchLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
            tier1.addView(searchBar, searchLp);
        } else {
            tier1.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
        }

        if (topChildren.size() > 1) {
            LinearLayout switchPill = buildMasterSwitchPill(context, topChildren.subList(1, topChildren.size()), 14f);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ExtraSettingsUi.dp(context, 42)
            );
            tier1.addView(switchPill, pillLp);
        }
        wideHeader.addView(tier1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<View> buttons = new ArrayList<>();
        if (compactChildren.size() >= 2 && compactChildren.get(1) instanceof HorizontalScrollView) {
            HorizontalScrollView hsv = (HorizontalScrollView) compactChildren.get(1);
            if (hsv.getChildCount() > 0 && hsv.getChildAt(0) instanceof ViewGroup) {
                List<View> rawChips = TabletUiHelper.extractChildren((ViewGroup) hsv.getChildAt(0));
                for (View v : rawChips) {
                    if (v instanceof MaterialButton) {
                        MaterialButton btn = (MaterialButton) v;
                        btn.setTextSize(13f);
                        btn.setPadding(ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 6), ExtraSettingsUi.dp(context, 12), ExtraSettingsUi.dp(context, 6));
                        buttons.add(btn);
                    }
                }
            }
        }

        if (!buttons.isEmpty()) {
            LinearLayout tier2Row = ExtraSettingsUi.horizontal(context);
            tier2Row.setGravity(Gravity.CENTER_VERTICAL);
            int widthDp = context.getResources().getConfiguration().screenWidthDp;
            int gapDp = widthDp >= 900 ? 10 : 8;

            for (int i = 0; i < buttons.size(); i++) {
                if (i == 2 && buttons.size() >= 7) {
                    addBtnGap(context, tier2Row, gapDp);
                    View vDiv = new View(context);
                    vDiv.setBackgroundColor(TabletThemeManager.subtleDivider());
                    tier2Row.addView(vDiv, new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, 1), ExtraSettingsUi.dp(context, 20)));
                    addBtnGap(context, tier2Row, gapDp);
                } else if (i > 0) {
                    addBtnGap(context, tier2Row, gapDp);
                }
                tier2Row.addView(buttons.get(i));
            }

            HorizontalScrollView scroll = new HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setFillViewport(true);
            scroll.addView(tier2Row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams t2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            t2Lp.topMargin = ExtraSettingsUi.dp(context, 10);
            wideHeader.addView(scroll, t2Lp);
        }

        if (compactChildren.size() >= 3) {
            View divider = compactChildren.get(2);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(context, 1));
            divLp.topMargin = ExtraSettingsUi.dp(context, 10);
            wideHeader.addView(divider, divLp);
        }

        column.addView(wideHeader, 0);
    }

    public static void stylePortraitTopBar(Context context, View topBarView) {
        if (!(topBarView instanceof LinearLayout)) {
            return;
        }
        LinearLayout topBar = (LinearLayout) topBarView;
        List<View> children = TabletUiHelper.extractChildren(topBar);
        if (children.isEmpty()) {
            return;
        }
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        View titleCluster = children.get(0);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        topBar.addView(titleCluster, titleLp);

        for (int i = 1; i < children.size(); i++) {
            View child = children.get(i);
            if (child instanceof TextView) {
                TextView label = (TextView) child;
                label.setTextSize(14f);
                LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                labelLp.setMarginEnd(ExtraSettingsUi.dp(context, 8));
                topBar.addView(label, labelLp);
            } else {
                topBar.addView(child, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ));
            }
        }
        tintMaterialSwitches(topBar);
    }

    /** 基线「允许加载 MOD」开关未走主题着色，这里统一补一遍，避免残留旧红色。 */
    private static void tintMaterialSwitches(View view) {
        if (view instanceof MaterialSwitch) {
            TabletThemeManager.tintSwitch((MaterialSwitch) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintMaterialSwitches(group.getChildAt(i));
            }
        }
    }

    private static LinearLayout buildSidebarMasterSwitchCard(Context context, List<View> switchChildren) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE);
        bg.setCornerRadius(ExtraSettingsUi.dp(context, 11));
        bg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.subtleStroke());
        row.setBackground(bg);
        row.setPadding(ExtraSettingsUi.dp(context, 12), 0, ExtraSettingsUi.dp(context, 8), 0);

        CompoundButton foundSwitch = null;
        for (int i = 0; i < switchChildren.size(); i++) {
            View child = switchChildren.get(i);
            detachFromParent(child);
            if (child instanceof CompoundButton) {
                foundSwitch = (CompoundButton) child;
                if (child instanceof MaterialSwitch) {
                    TabletThemeManager.tintSwitch((MaterialSwitch) child);
                }
                child.setScaleX(0.84f);
                child.setScaleY(0.84f);
                child.setPadding(0, 0, 0, 0);
                row.addView(child, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else if (child instanceof TextView) {
                TextView tv = (TextView) child;
                tv.setTextSize(12.2f);
                tv.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                row.addView(child, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        if (foundSwitch != null) {
            final CompoundButton target = foundSwitch;
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    target.toggle();
                }
            });
        }
        return row;
    }

    private static LinearLayout buildMasterSwitchPill(Context context, List<View> switchChildren, float textSp) {
        LinearLayout switchPill = ExtraSettingsUi.horizontal(context);
        switchPill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(ExtraSettingsUi.COLOR_SURFACE);
        pillBg.setCornerRadius(ExtraSettingsUi.dp(context, 999));
        pillBg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.subtleStroke());
        switchPill.setBackground(pillBg);
        switchPill.setPadding(
            ExtraSettingsUi.dp(context, 12),
            0,
            ExtraSettingsUi.dp(context, 8),
            0
        );

        CompoundButton foundSwitch = null;
        for (int i = 0; i < switchChildren.size(); i++) {
            View child = switchChildren.get(i);
            detachFromParent(child);
            LinearLayout.LayoutParams childLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (child instanceof CompoundButton) {
                foundSwitch = (CompoundButton) child;
                if (child instanceof MaterialSwitch) {
                    TabletThemeManager.tintSwitch((MaterialSwitch) child);
                }
                child.setScaleX(0.86f);
                child.setScaleY(0.86f);
                child.setPadding(0, 0, 0, 0);
            } else if (child instanceof TextView) {
                ((TextView) child).setTextSize(textSp);
                ((TextView) child).setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
                childLp.setMarginEnd(ExtraSettingsUi.dp(context, 6));
            }
            switchPill.addView(child, childLp);
        }

        if (foundSwitch != null) {
            final CompoundButton toggleTarget = foundSwitch;
            switchPill.setClickable(true);
            switchPill.setFocusable(true);
            switchPill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleTarget.toggle();
                }
            });
        }
        return switchPill;
    }

    /** 竖屏模组页：保留「允许加载 MOD」标签 + Switch 原生平铺样式，不再额外包裹外层胶囊。 */
    public static void wrapPortraitSwitchPill(LinearLayout row, View label, View switchView) {
        // 竖屏由 stylePortraitTopBar 统一排版，避免与 Switch 自身的胶囊形成重复胶囊。
    }

    public static void configureWideRecyclerView(Context context, RecyclerView recyclerView, ModsPage page) {
        boolean twoCol = isTwoColumnWorkspace(context);
        int spanCount = twoCol || ExtraSettingsUi.isWideLayout(context) ? 2 : 1;
        GridLayoutManager glm = new GridLayoutManager(context, spanCount);
        glm.setSpanSizeLookup(new ModsPage.ModSpanSizeLookup(page, spanCount));
        recyclerView.setLayoutManager(glm);

        int hPad = ExtraSettingsUi.dp(context, twoCol ? 22 : (spanCount == 1 ? 16 : 24));
        int topPad = ExtraSettingsUi.dp(context, twoCol ? 6 : (spanCount == 1 ? 8 : 10));
        int botPad = ExtraSettingsUi.dp(context, 96);
        recyclerView.setPadding(hPad, topPad, hPad, botPad);
        recyclerView.addItemDecoration(new GridSpacingItemDecoration(ExtraSettingsUi.dp(context, spanCount == 1 ? 10.0f : 12.0f)));
    }

    public static FrameLayout.LayoutParams buildWideBottomPanelParams(Context context) {
        int widthPx = context.getResources().getDisplayMetrics().widthPixels;
        int panelWidth = Math.min(widthPx - ExtraSettingsUi.dp(context, 144), ExtraSettingsUi.dp(context, 680));
        if (panelWidth < ExtraSettingsUi.dp(context, 360)) {
            panelWidth = ViewGroup.LayoutParams.MATCH_PARENT;
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int hMargin = ExtraSettingsUi.dp(context, 24);
        int bMargin = ExtraSettingsUi.dp(context, 14);
        params.setMargins(hMargin, 0, hMargin, bMargin);
        return params;
    }

    private static void addBtnGap(Context context, LinearLayout row, int dp) {
        row.addView(new View(context), new LinearLayout.LayoutParams(ExtraSettingsUi.dp(context, dp), 1));
    }
}
