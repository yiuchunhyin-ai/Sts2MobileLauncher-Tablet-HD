package com.godot.game;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public final class TabletModAssistantHelper {
    public static final int MENU_SHARE_PROFILE = 0xbbb;
    public static final int MENU_IMPORT_PROFILE = 0xbbc;

    private static final String SHARE_PREFIX = "STS2MODS:";
    private static final String BISECT_PREFS = "tablet_mod_bisect";
    private static final String KEY_ACTIVE = "active";
    private static final String KEY_ORIG_IDS = "orig_ids";
    private static final String KEY_SUSPECT_IDS = "suspect_ids";
    private static final String KEY_STEP = "step";
    private static volatile String pendingOpenWorkshopItemId = "";
    private static final java.util.concurrent.ExecutorService SIZE_EXECUTOR = Executors.newSingleThreadExecutor();

    public static void requestOpenWorkshopItem(Context ctx, String publishedFileId) {
        if (ctx == null || TextUtils.isEmpty(publishedFileId)) {
            return;
        }
        pendingOpenWorkshopItemId = publishedFileId.trim();
        try {
            Intent intent = new Intent(ctx, SteamWorkshopActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Throwable ignored) {
            pendingOpenWorkshopItemId = "";
        }
    }

    public static void consumePendingWorkshopItem(final SteamWorkshopActivity activity) {
        if (activity == null || TextUtils.isEmpty(pendingOpenWorkshopItemId)) {
            return;
        }
        final String id = pendingOpenWorkshopItemId;
        pendingOpenWorkshopItemId = "";
        activity.getWindow().getDecorView().postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    try {
                        activity.tabletOpenItemById(id);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, 120L);
    }

    /** 开启单个模组时自动检测并启用已安装但未启用的前置依赖，弹出可撤销确认弹窗。 */
    public static void onModEnabledCheckDeps(final ModsPage page, final ExtraSettingsRepository.ModEntry rootEntry) {
        if (page == null || page.context == null || page.repository == null || rootEntry == null || page.cachedSettings == null) {
            return;
        }
        List<ExtraSettingsRepository.ModEntry> allMods = page.tabletGetLoadedMods();
        if (allMods == null || allMods.isEmpty()) {
            return;
        }
        Map<String, ExtraSettingsRepository.ModEntry> byId = new HashMap<>();
        Map<String, ExtraSettingsRepository.ModEntry> byPck = new HashMap<>();
        for (ExtraSettingsRepository.ModEntry e : allMods) {
            if (e == null) continue;
            if (!TextUtils.isEmpty(e.modId)) {
                byId.put(e.modId.trim().toLowerCase(Locale.ROOT), e);
            }
            if (!TextUtils.isEmpty(e.pckName)) {
                byPck.put(e.pckName.trim().toLowerCase(Locale.ROOT), e);
            }
        }

        final List<ExtraSettingsRepository.ModEntry> toEnable = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        Queue<ExtraSettingsRepository.ModEntry> queue = new ArrayDeque<>();
        queue.add(rootEntry);
        if (!TextUtils.isEmpty(rootEntry.modId)) {
            visited.add(rootEntry.modId.trim().toLowerCase(Locale.ROOT));
        }

        int depthGuard = 0;
        while (!queue.isEmpty() && depthGuard < 200) {
            depthGuard++;
            ExtraSettingsRepository.ModEntry cur = queue.poll();
            if (cur == null || cur.dependencies == null) {
                continue;
            }
            for (ExtraSettingsRepository.ModDependency dep : cur.dependencies) {
                if (dep == null || TextUtils.isEmpty(dep.id)) {
                    continue;
                }
                String key = dep.id.trim().toLowerCase(Locale.ROOT);
                ExtraSettingsRepository.ModEntry found = byId.get(key);
                if (found == null) {
                    found = byPck.get(key);
                }
                if (found == null || TextUtils.isEmpty(found.modId)) {
                    continue;
                }
                String foundKey = found.modId.trim().toLowerCase(Locale.ROOT);
                if (!visited.add(foundKey)) {
                    continue;
                }
                queue.add(found);
                boolean disabled = false;
                try {
                    disabled = page.repository.isModDisabled(page.cachedSettings, found);
                } catch (Throwable ignored) {
                }
                if (disabled) {
                    toEnable.add(found);
                }
            }
        }

        if (toEnable.isEmpty()) {
            return;
        }
        try {
            page.repository.saveSetting(new ExtraSettingsRepository.JsonMutator() {
                @Override
                public void mutate(JSONObject root) throws Exception {
                    for (ExtraSettingsRepository.ModEntry depEntry : toEnable) {
                        page.repository.setModDisabled(root, depEntry.modId, false);
                    }
                }
            });
            page.cachedSettings = page.repository.loadSettingsJson();
            page.tabletRecomputeIssuesAndBadge();
            if (page.adapter != null) {
                page.adapter.notifyDataSetChanged();
            }
            TabletModsPageLayout.refreshWideSidebarCounts(page);
            showAutoEnabledDepsDialog(page, rootEntry, toEnable);
        } catch (Exception e) {
            if (page.actions != null) {
                page.actions.showError(e);
            }
        }
    }

    private static void showAutoEnabledDepsDialog(
        final ModsPage page,
        final ExtraSettingsRepository.ModEntry rootEntry,
        final List<ExtraSettingsRepository.ModEntry> autoEnabled
    ) {
        final Context ctx = page.context;
        if (ctx == null) {
            return;
        }
        String rootName = page.tabletDisplayNameFor(rootEntry);
        if (TextUtils.isEmpty(rootName)) {
            rootName = rootEntry.modId;
        }
        final StringBuilder names = new StringBuilder();
        for (ExtraSettingsRepository.ModEntry dep : autoEnabled) {
            String dn = page.tabletDisplayNameFor(dep);
            if (TextUtils.isEmpty(dn)) dn = dep.modId;
            if (names.length() > 0) names.append("\n");
            names.append("• ").append(dn);
        }
        String msg = TabletUiHelper.tr(
            ctx,
            "开启「" + rootName + "」时，已自动启用以下已安装的前置依赖：\n\n" + names,
            "開啟「" + rootName + "」時，已自動啟用以下已安裝的前置依賴：\n\n" + names,
            "Auto-enabled installed dependencies for \"" + rootName + "\":\n\n" + names
        );
        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "已自动启用前置依赖", "已自動啟用前置依賴", "Dependencies Auto-Enabled"))
            .setMessage(msg)
            .setPositiveButton(TabletUiHelper.tr(ctx, "知道了", "知道了", "Got it"), null)
            .setNegativeButton(TabletUiHelper.tr(ctx, "撤销", "復原", "Undo"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    confirmUndoAutoEnabledDeps(page, rootEntry, autoEnabled);
                }
            })
            .show();
    }

    private static void confirmUndoAutoEnabledDeps(
        final ModsPage page,
        final ExtraSettingsRepository.ModEntry rootEntry,
        final List<ExtraSettingsRepository.ModEntry> autoEnabled
    ) {
        final Context ctx = page.context;
        String rootName = page.tabletDisplayNameFor(rootEntry);
        if (TextUtils.isEmpty(rootName)) rootName = rootEntry.modId;
        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "撤销启用前置依赖", "復原啟用前置依賴", "Undo Dependencies"))
            .setMessage(TabletUiHelper.tr(
                ctx,
                "确定要同时禁用这些前置依赖以及「" + rootName + "」吗？",
                "確定要同時停用這些前置依賴以及「" + rootName + "」嗎？",
                "Disable these dependencies and \"" + rootName + "\" as well?"
            ))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(ctx, "确定撤销", "確定復原", "Undo"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    try {
                        page.repository.saveSetting(new ExtraSettingsRepository.JsonMutator() {
                            @Override
                            public void mutate(JSONObject root) throws Exception {
                                page.repository.setModDisabled(root, rootEntry.modId, true);
                                for (ExtraSettingsRepository.ModEntry dep : autoEnabled) {
                                    page.repository.setModDisabled(root, dep.modId, true);
                                }
                            }
                        });
                        page.cachedSettings = page.repository.loadSettingsJson();
                        page.tabletRecomputeIssuesAndBadge();
                        if (page.adapter != null) {
                            page.adapter.notifyDataSetChanged();
                        }
                        TabletModsPageLayout.refreshWideSidebarCounts(page);
                    } catch (Exception e) {
                        if (page.actions != null) {
                            page.actions.showError(e);
                        }
                    }
                }
            })
            .show();
    }

    public static final class ModRef {
        public final String modId;
        public final String name;

        public ModRef(String modId, String name) {
            this.modId = modId != null ? modId : "";
            this.name = name != null ? name : "";
        }
    }

    public static final class SharePayload {
        public final String profileName;
        public final List<ModRef> mods;

        public SharePayload(String profileName, List<ModRef> mods) {
            this.profileName = profileName != null ? profileName : "";
            this.mods = mods != null ? mods : new ArrayList<ModRef>();
        }
    }

    public static final class ShareDiff {
        public final List<ExtraSettingsRepository.ModEntry> matched;
        public final List<ModRef> missing;

        public ShareDiff(List<ExtraSettingsRepository.ModEntry> matched, List<ModRef> missing) {
            this.matched = matched;
            this.missing = missing;
        }
    }

    private TabletModAssistantHelper() {
    }

    public static void augmentProfilesMenu(ModsPage page, Menu menu) {
        if (page == null || page.context == null || menu == null) {
            return;
        }
        Context ctx = page.context;
        MenuItem shareItem = menu.add(0, MENU_SHARE_PROFILE, 900,
            TabletUiHelper.tr(ctx, "分享当前方案（复制口令）", "分享目前方案（複製口令）", "Share Profile (Copy Code)"));
        MaterialSymbols.applyMenuIcon(ctx, shareItem, R.drawable.ic_layers_24, ExtraSettingsUi.COLOR_PRIMARY, 24);

        MenuItem importItem = menu.add(0, MENU_IMPORT_PROFILE, 910,
            TabletUiHelper.tr(ctx, "导入 / 比对分享口令", "匯入 / 比對分享口令", "Import Share Code"));
        MaterialSymbols.applyMenuIcon(ctx, importItem, R.drawable.ic_add_circle_24, ExtraSettingsUi.COLOR_PRIMARY, 24);
    }

    public static boolean handleProfilesMenuItem(final ModsPage page, int itemId) {
        if (page == null || page.context == null) {
            return false;
        }
        if (itemId == MENU_SHARE_PROFILE) {
            showShareCurrentProfile(page);
            return true;
        }
        if (itemId == MENU_IMPORT_PROFILE) {
            showImportShareCodeDialog(page);
            return true;
        }
        return false;
    }

    /** 「模组工具」下拉菜单：跟随主题配色，挂在「工具」按钮下方。 */
    public static void showModToolsMenu(final ModsPage page, final View anchor) {
        if (page == null || page.context == null || page.repository == null || anchor == null) {
            return;
        }
        final Context ctx = page.context;
        if (!anchor.isAttachedToWindow()) {
            return;
        }
        if (ctx instanceof android.app.Activity) {
            android.app.Activity a = (android.app.Activity) ctx;
            if (a.isFinishing() || a.isDestroyed()) {
                return;
            }
        }
        final boolean bisectOn = isBisectActive(ctx);
        LinearLayout card = ExtraSettingsUi.vertical(ctx);
        int padV = ExtraSettingsUi.dp(ctx, 6);
        card.setPadding(0, padV, 0, padV);
        card.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
            TabletThemeManager.subtleStroke(),
            ExtraSettingsUi.dp(ctx, 1),
            ExtraSettingsUi.dp(ctx, 14)
        ));
        // 宽度按内容自适应，避免卡片右侧留出一大片空白
        card.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        int measured = card.getMeasuredWidth();
        int widthPx = Math.max(ExtraSettingsUi.dp(ctx, 150), Math.min(measured, ExtraSettingsUi.dp(ctx, 260)));
        final PopupWindow popup = new PopupWindow(
            card,
            widthPx,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setFocusable(true);
        popup.setElevation(ExtraSettingsUi.dp(ctx, 10));

        addToolsRow(ctx, card, R.drawable.ic_upload_file_24,
            TabletUiHelper.tr(ctx, "导入 MOD", "匯入 MOD", "Import MOD"), null, popup, new Runnable() {
                @Override
                public void run() {
                    if (page.actions != null) {
                        page.actions.requestImportMod();
                    }
                }
            });
        addToolsRow(ctx, card, R.drawable.ic_check_circle_24,
            TabletUiHelper.tr(ctx, "一键启用全部", "一鍵啟用全部", "Enable all"), null, popup, new Runnable() {
                @Override
                public void run() {
                    confirmBulkToggle(page, true);
                }
            });
        addToolsRow(ctx, card, R.drawable.ic_close_24,
            TabletUiHelper.tr(ctx, "一键禁用全部", "一鍵停用全部", "Disable all"), null, popup, new Runnable() {
                @Override
                public void run() {
                    confirmBulkToggle(page, false);
                }
            });
        addToolsRow(ctx, card, R.drawable.ic_sync_24,
            TabletUiHelper.tr(ctx, "重新扫描", "重新掃描", "Rescan"), null, popup, new Runnable() {
                @Override
                public void run() {
                    rescanMods(page);
                }
            });
        addToolsRow(ctx, card, R.drawable.ic_bolt_24,
            TabletUiHelper.tr(ctx, "冲突二分排障", "衝突二分排障", "Conflict bisect"),
            bisectOn ? TabletUiHelper.tr(ctx, "进行中", "進行中", "Active") : null, popup, new Runnable() {
                @Override
                public void run() {
                    showBisectWizardDialog(page);
                }
            });
        addToolsRow(ctx, card, R.drawable.ic_tune_24,
            TabletUiHelper.tr(ctx, "兼容性预检", "相容性預檢", "Preflight check"), null, popup, new Runnable() {
                @Override
                public void run() {
                    runPreflightFromModsPage(page);
                }
            });

        // 右对齐挂到「工具」按钮下方
        int margin = ExtraSettingsUi.dp(ctx, 12);
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int left = loc[0] + anchor.getWidth() - widthPx;
        left = Math.max(margin, Math.min(left, screenW - margin - widthPx));
        int top = loc[1] + anchor.getHeight() + ExtraSettingsUi.dp(ctx, 6);
        popup.showAtLocation(anchor, Gravity.TOP | Gravity.START, left, top);
    }

    private static void addToolsRow(
        Context ctx,
        LinearLayout parent,
        int iconRes,
        String label,
        String badge,
        final PopupWindow popup,
        final Runnable action
    ) {
        if (parent.getChildCount() > 0) {
            View divider = new View(ctx);
            divider.setBackgroundColor(TabletThemeManager.subtleDivider());
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(ctx, 1));
            int inset = ExtraSettingsUi.dp(ctx, 12);
            dLp.setMarginStart(inset);
            dLp.setMarginEnd(inset);
            parent.addView(divider, dLp);
        }
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = ExtraSettingsUi.dp(ctx, 12);
        row.setPadding(padH, 0, padH, 0);
        row.setMinimumHeight(ExtraSettingsUi.dp(ctx, 44));
        row.setClickable(true);
        row.setFocusable(true);
        ExtraSettingsUi.applyRipple(row);

        ImageView icon = new ImageView(ctx);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
        int iconSize = ExtraSettingsUi.dp(ctx, 18);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iLp.setMarginEnd(ExtraSettingsUi.dp(ctx, 10));
        row.addView(icon, iLp);

        TextView text = ExtraSettingsUi.text(ctx, label, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.NORMAL);
        text.setSingleLine(true);
        row.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (!TextUtils.isEmpty(badge)) {
            TextView badgeView = ExtraSettingsUi.text(ctx, badge, 10.5f, ExtraSettingsUi.COLOR_WARNING, Typeface.BOLD);
            badgeView.setSingleLine(true);
            badgeView.setPadding(ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2));
            badgeView.setBackground(TabletUiHelper.makeRoundedBg(
                TabletThemeManager.warningTint(28, 24),
                0,
                0,
                ExtraSettingsUi.dp(ctx, 999)
            ));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
            row.addView(badgeView, bLp);
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popup.dismiss();
                action.run();
            }
        });
        parent.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** 重新扫描 MOD 列表与封面索引（原顶栏「重新扫描」）。 */
    private static void rescanMods(final ModsPage page) {
        if (page == null || page.context == null) {
            return;
        }
        TabletModCoverLoader.invalidateAndReload(page.context, new Runnable() {
            @Override
            public void run() {
                if (page.adapter != null) {
                    page.adapter.notifyDataSetChanged();
                }
            }
        });
        page.tabletReloadMods();
    }

    /** 一键启用/禁用全部已安装 MOD：禁用需二次确认，启用后自动跑一次兼容性预检。 */
    static void confirmBulkToggle(final ModsPage page, final boolean enabled) {
        if (page == null || page.context == null) {
            return;
        }
        final Context ctx = page.context;
        final List<ExtraSettingsRepository.ModEntry> mods;
        try {
            mods = page.tabletGetLoadedMods();
        } catch (Throwable t) {
            return;
        }
        if (mods == null || mods.isEmpty()) {
            page.tabletShowMessage(TabletUiHelper.tr(ctx, "当前没有已安装的 MOD", "目前沒有已安裝的 MOD", "No mods installed"));
            return;
        }
        if (enabled) {
            applyBulkToggle(page, mods, true);
            return;
        }
        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "禁用全部 MOD", "停用全部 MOD", "Disable all mods"))
            .setMessage(TabletUiHelper.tr(
                ctx,
                "将禁用全部 " + mods.size() + " 个 MOD，只保留文件不删除。确定继续吗？",
                "將停用全部 " + mods.size() + " 個 MOD，只保留檔案不刪除。確定繼續嗎？",
                "Disable all " + mods.size() + " mods? Files are kept."
            ))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(ctx, "禁用全部", "停用全部", "Disable all"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    applyBulkToggle(page, mods, false);
                }
            })
            .show();
    }

    private static void applyBulkToggle(final ModsPage page, final List<ExtraSettingsRepository.ModEntry> mods, final boolean enabled) {
        final Context ctx = page.context;
        try {
            page.repository.setModsEnabled(new ArrayList<>(mods), enabled);
        } catch (Throwable t) {
            page.tabletShowMessage(TabletUiHelper.tr(ctx, "操作失败，请重试", "操作失敗，請重試", "Operation failed"));
            return;
        }
        try {
            page.tabletReloadMods();
        } catch (Throwable ignored) {
        }
        TabletHaptics.vibrateToggle(ctx);
        page.tabletShowMessage(enabled
            ? TabletUiHelper.tr(ctx, "已启用全部 " + mods.size() + " 个 MOD", "已啟用全部 " + mods.size() + " 個 MOD", "Enabled all mods")
            : TabletUiHelper.tr(ctx, "已禁用全部 " + mods.size() + " 个 MOD", "已停用全部 " + mods.size() + " 個 MOD", "Disabled all mods"));
        if (enabled && ctx instanceof android.app.Activity) {
            final android.app.Activity act = (android.app.Activity) ctx;
            TabletModPreflightHelper.analyzeCurrentAsync(ctx, report -> {
                if (report != null && report.hasAnyIssue()) {
                    TabletModPreflightHelper.showPreflightDialog(act, report, () -> {
                        try {
                            page.tabletReloadMods();
                        } catch (Throwable ignored) {
                        }
                    }, null);
                }
            });
        }
    }

    /** 当前实际启用中的 MOD 数量（用于「MOD 方案」当前方案的实时计数）。 */
    private static int countEnabledMods(ModsPage page) {
        if (page == null || page.repository == null) {
            return 0;
        }
        try {
            List<ExtraSettingsRepository.ModEntry> mods = page.tabletGetLoadedMods();
            if (mods == null || mods.isEmpty()) {
                return 0;
            }
            JSONObject settings = null;
            try {
                settings = page.repository.loadSettingsJson();
            } catch (Throwable ignored) {
            }
            if (settings == null) {
                settings = page.cachedSettings;
            }
            int count = 0;
            for (ExtraSettingsRepository.ModEntry entry : mods) {
                if (entry == null) {
                    continue;
                }
                try {
                    if (!page.repository.isModDisabled(settings, entry)) {
                        count++;
                    }
                } catch (Throwable ignored) {
                }
            }
            return count;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void runPreflightFromModsPage(final ModsPage page) {
        if (page == null || page.context == null) {
            return;
        }
        final Context ctx = page.context;
        if (!(ctx instanceof android.app.Activity)) {
            return;
        }
        final android.app.Activity act = (android.app.Activity) ctx;
        TabletModPreflightHelper.analyzeCurrentAsync(ctx, report -> {
            TabletModPreflightHelper.showPreflightDialog(act, report, () -> {
                try {
                    page.tabletReloadMods();
                } catch (Throwable ignored) {
                }
            }, null);
        });
    }

    /** 统一风格的「MOD 方案」管理弹窗（横竖屏共用，取代割裂的原生 PopupMenu）。 */
    public static void showProfilesDialog(final ModsPage page) {
        if (page == null || page.context == null || page.repository == null) {
            return;
        }
        final Context ctx = page.context;
        if (ctx instanceof android.app.Activity) {
            android.app.Activity a = (android.app.Activity) ctx;
            if (a.isFinishing() || a.isDestroyed()) {
                return;
            }
        }
        final ExtraSettingsRepository.ModProfileState state;
        try {
            state = page.repository.loadModProfileState();
        } catch (Throwable t) {
            page.tabletShowMessage(TabletUiHelper.tr(ctx, "读取 MOD 方案失败", "讀取 MOD 方案失敗", "Failed to load profiles"));
            return;
        }

        final String activeId = state != null ? state.activeProfileId : null;
        final List<ExtraSettingsRepository.ModProfile> profiles =
            (state != null && state.profiles != null) ? state.profiles : java.util.Collections.<ExtraSettingsRepository.ModProfile>emptyList();

        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        int padH = ExtraSettingsUi.dp(ctx, 20);
        root.setPadding(padH, ExtraSettingsUi.dp(ctx, 18), padH, ExtraSettingsUi.dp(ctx, 14));

        // 标题行
        LinearLayout header = ExtraSettingsUi.horizontal(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = ExtraSettingsUi.text(
            ctx,
            TabletUiHelper.tr(ctx, "MOD 方案", "MOD 方案", "MOD Profiles"),
            18f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView countBadge = ExtraSettingsUi.text(
            ctx,
            profiles.size() + " " + TabletUiHelper.tr(ctx, "个方案", "個方案", "profiles"),
            11.5f,
            ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
            Typeface.BOLD
        );
        GradientDrawable cbBg = new GradientDrawable();
        cbBg.setColor(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER);
        cbBg.setCornerRadius(ExtraSettingsUi.dp(ctx, 999));
        countBadge.setBackground(cbBg);
        countBadge.setPadding(ExtraSettingsUi.dp(ctx, 9), ExtraSettingsUi.dp(ctx, 3), ExtraSettingsUi.dp(ctx, 9), ExtraSettingsUi.dp(ctx, 3));
        header.addView(countBadge);

        TextView closeBtn = ExtraSettingsUi.text(ctx, "✕", 16f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        closeBtn.setPadding(ExtraSettingsUi.dp(ctx, 12), ExtraSettingsUi.dp(ctx, 4), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 4));
        header.addView(closeBtn);
        root.addView(header);

        TextView hint = ExtraSettingsUi.caption(
            ctx,
            TabletUiHelper.tr(ctx, "点击方案立即切换启用集合，或将当前组合保存为新方案", "點擊方案立即切換啟用集合，或將目前組合儲存為新方案", "Tap a profile to switch, or save your current setup")
        );
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = ExtraSettingsUi.dp(ctx, 4);
        root.addView(hint, hLp);

        // 可滚动方案卡片列表
        ScrollView scroll = new ScrollView(ctx);
        LinearLayout list = ExtraSettingsUi.vertical(ctx);

        final AlertDialog[] holder = new AlertDialog[1];

        if (profiles.isEmpty()) {
            TextView empty = ExtraSettingsUi.caption(
                ctx,
                TabletUiHelper.tr(ctx, "还没有保存过方案，点击下方「新建方案」即可保存当前启用的模组。", "還沒有儲存過方案，點擊下方「新增方案」即可儲存目前啟用的模組。", "No profiles saved yet.")
            );
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(ExtraSettingsUi.dp(ctx, 12), ExtraSettingsUi.dp(ctx, 20), ExtraSettingsUi.dp(ctx, 12), ExtraSettingsUi.dp(ctx, 20));
            list.addView(empty);
        } else {
            for (final ExtraSettingsRepository.ModProfile p : profiles) {
                if (p == null) {
                    continue;
                }
                final boolean isActive = activeId != null && activeId.equals(p.id);
                // 当前方案显示实时启用数；未激活方案显示保存时的快照数
                int enabledCount = isActive
                    ? countEnabledMods(page)
                    : (p.enabledModIds != null ? p.enabledModIds.size() : 0);

                LinearLayout card = ExtraSettingsUi.horizontal(ctx);
                card.setGravity(Gravity.CENTER_VERTICAL);
                int cp = ExtraSettingsUi.dp(ctx, 13);
                card.setPadding(cp, ExtraSettingsUi.dp(ctx, 11), ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 11));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(isActive ? TabletThemeManager.primaryTint(56, 38) : ExtraSettingsUi.COLOR_SURFACE_VARIANT);
                bg.setStroke(ExtraSettingsUi.dp(ctx, 1), isActive ? ExtraSettingsUi.COLOR_PRIMARY : Color.argb(40, 143, 150, 165));
                bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 12));
                card.setBackground(bg);
                ExtraSettingsUi.applyRipple(card);
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                        if (isActive) {
                            return;
                        }
                        try {
                            page.repository.applyModProfile(p.id);
                            page.tabletReloadMods();
                            page.tabletShowMessage(TabletUiHelper.tr(ctx, "已切换至方案：" + p.name, "已切換至方案：" + p.name, "Switched to " + p.name));
                            if (ctx instanceof android.app.Activity) {
                                final android.app.Activity act = (android.app.Activity) ctx;
                                TabletModPreflightHelper.analyzeCurrentAsync(ctx, report -> {
                                    if (report != null && report.hasAnyIssue()) {
                                        TabletModPreflightHelper.showPreflightDialog(act, report, () -> {
                                            try {
                                                page.tabletReloadMods();
                                            } catch (Throwable ignored) {
                                            }
                                        }, null);
                                    }
                                });
                            }
                        } catch (Throwable t) {
                            page.tabletShowMessage(TabletUiHelper.tr(ctx, "切换方案失败", "切換方案失敗", "Failed to apply profile"));
                        }
                    }
                });

                LinearLayout info = ExtraSettingsUi.vertical(ctx);
                LinearLayout nameRow = ExtraSettingsUi.horizontal(ctx);
                nameRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView nameTv = ExtraSettingsUi.text(
                    ctx,
                    p.name != null ? p.name : p.id,
                    14f,
                    isActive ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_ON_SURFACE,
                    Typeface.BOLD
                );
                nameTv.setMaxLines(1);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                nameRow.addView(nameTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (isActive) {
                    TextView tag = ExtraSettingsUi.text(ctx, "✓ " + TabletUiHelper.tr(ctx, "当前使用", "目前使用", "Active"), 10.5f, ExtraSettingsUi.COLOR_ON_PRIMARY, Typeface.BOLD);
                    GradientDrawable tBg = new GradientDrawable();
                    tBg.setColor(ExtraSettingsUi.COLOR_PRIMARY);
                    tBg.setCornerRadius(ExtraSettingsUi.dp(ctx, 999));
                    tag.setBackground(tBg);
                    tag.setPadding(ExtraSettingsUi.dp(ctx, 8), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 8), ExtraSettingsUi.dp(ctx, 2));
                    LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tLp.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
                    nameRow.addView(tag, tLp);
                }
                View nameSpacer = new View(ctx);
                nameRow.addView(nameSpacer, new LinearLayout.LayoutParams(0, 1, 1f));
                info.addView(nameRow);

                TextView sub = ExtraSettingsUi.caption(
                    ctx,
                    isActive
                        ? TabletUiHelper.tr(ctx, "当前已启用 " + enabledCount + " 个模组", "目前已啟用 " + enabledCount + " 個模組", enabledCount + " mods enabled now")
                        : TabletUiHelper.tr(ctx, "已保存 " + enabledCount + " 个启用模组", "已儲存 " + enabledCount + " 個啟用模組", enabledCount + " enabled mods")
                );
                LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sLp.topMargin = ExtraSettingsUi.dp(ctx, 2);
                info.addView(sub, sLp);
                card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView delBtn = ExtraSettingsUi.text(ctx, "删除", 11.5f, ExtraSettingsUi.COLOR_ERROR, Typeface.NORMAL);
                delBtn.setPadding(ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 6));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dLp.setMarginStart(ExtraSettingsUi.dp(ctx, 10));
                delBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new MaterialAlertDialogBuilder(ctx)
                            .setTitle(TabletUiHelper.tr(ctx, "删除方案", "刪除方案", "Delete profile"))
                            .setMessage(TabletUiHelper.tr(ctx, "确定删除方案「" + p.name + "」吗？不会删除已安装的模组文件。", "確定刪除方案「" + p.name + "」嗎？不會刪除已安裝的模組檔案。", "Delete profile \"" + p.name + "\"?"))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(TabletUiHelper.tr(ctx, "删除", "刪除", "Delete"), new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    if (holder[0] != null) {
                                        holder[0].dismiss();
                                    }
                                    try {
                                        page.repository.deleteModProfile(p.id);
                                        page.tabletReloadMods();
                                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "已删除方案：" + p.name, "已刪除方案：" + p.name, "Deleted " + p.name));
                                    } catch (Throwable t) {
                                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "删除失败", "刪除失敗", "Delete failed"));
                                    }
                                }
                            })
                            .show();
                    }
                });
                card.addView(delBtn, dLp);

                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (list.getChildCount() > 0) {
                    cLp.topMargin = ExtraSettingsUi.dp(ctx, 8);
                }
                list.addView(card, cLp);
            }
        }

        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        scLp.topMargin = ExtraSettingsUi.dp(ctx, 12);
        root.addView(scroll, scLp);

        // 底部统一操作区（2 行 2 列，横竖屏都清晰好点）
        LinearLayout row1 = ExtraSettingsUi.horizontal(ctx);
        MaterialButton createBtn = makeProfileActionBtn(ctx, TabletUiHelper.tr(ctx, "＋ 新建方案", "＋ 新增方案", "+ New profile"), ExtraSettingsUi.COLOR_PRIMARY, ExtraSettingsUi.COLOR_ON_PRIMARY);
        MaterialButton shareBtn = makeProfileActionBtn(ctx, TabletUiHelper.tr(ctx, "分享口令", "分享口令", "Share code"), Color.argb(46, 143, 150, 165), ExtraSettingsUi.COLOR_ON_SURFACE);
        row1.addView(createBtn, new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(ctx, 38), 1f));
        LinearLayout.LayoutParams r1b = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(ctx, 38), 1f);
        r1b.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
        row1.addView(shareBtn, r1b);

        LinearLayout row2 = ExtraSettingsUi.horizontal(ctx);
        MaterialButton importBtn = makeProfileActionBtn(ctx, TabletUiHelper.tr(ctx, "导入 / 比对", "匯入 / 比對", "Import / Compare"), Color.argb(46, 143, 150, 165), ExtraSettingsUi.COLOR_ON_SURFACE);
        row2.addView(importBtn, new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(ctx, 38), 1f));

        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.topMargin = ExtraSettingsUi.dp(ctx, 14);
        root.addView(row1, r1Lp);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = ExtraSettingsUi.dp(ctx, 8);
        root.addView(row2, r2Lp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(ctx).setView(root).show();
        holder[0] = dialog;

        closeBtn.setOnClickListener(v -> dialog.dismiss());
        createBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showCreateProfilePrompt(page);
        });
        shareBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showShareCurrentProfile(page);
        });
        importBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showImportShareCodeDialog(page);
        });
    }

    private static void showCreateProfilePrompt(final ModsPage page) {
        final Context ctx = page.context;
        final EditText input = new EditText(ctx);
        input.setSingleLine(true);
        input.setHint(TabletUiHelper.tr(ctx, "输入方案名称（如：联机组合）", "輸入方案名稱（如：連線組合）", "Profile name"));
        input.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        input.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
        LinearLayout wrap = ExtraSettingsUi.vertical(ctx);
        int ph = ExtraSettingsUi.dp(ctx, 20);
        wrap.setPadding(ph, ExtraSettingsUi.dp(ctx, 8), ph, 0);
        wrap.addView(input);

        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "保存当前模组组合为新方案", "儲存目前模組組合為新方案", "New MOD profile"))
            .setView(wrap)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(ctx, "保存", "儲存", "Save"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String name = input.getText() != null ? input.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "请输入方案名称", "請輸入方案名稱", "Please enter a name"));
                        return;
                    }
                    try {
                        page.repository.createModProfileFromCurrent(name);
                        page.tabletReloadMods();
                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "已创建方案：" + name, "已建立方案：" + name, "Created " + name));
                    } catch (Throwable t) {
                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "创建方案失败", "建立方案失敗", "Failed to create profile"));
                    }
                }
            })
            .show();
    }

    private static MaterialButton makeProfileActionBtn(Context ctx, String label, int bgColor, int textColor) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(label);
        btn.setTextSize(12.5f);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextColor(textColor);
        btn.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 11));
        btn.setMinHeight(0);
        btn.setMinWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        return btn;
    }

    // --- O-3: Clean modal full description in multi-column landscape grid ---

    public static void showModDescriptionDialog(Context ctx, ExtraSettingsRepository.ModEntry entry) {
        if (ctx == null || entry == null) {
            return;
        }
        String title = !TextUtils.isEmpty(entry.displayName) ? entry.displayName : entry.modId;
        String cleanedDesc = TabletUiHelper.formatWorkshopDetailDescription(entry.description);
        if (cleanedDesc.isEmpty()) {
            cleanedDesc = TabletUiHelper.tr(ctx, "没有提供描述。", "沒有提供描述。", "No description provided.");
        }

        LinearLayout body = ExtraSettingsUi.vertical(ctx);
        body.setPadding(ExtraSettingsUi.dp(ctx, 20), ExtraSettingsUi.dp(ctx, 8), ExtraSettingsUi.dp(ctx, 20), 0);

        StringBuilder meta = new StringBuilder();
        if (!TextUtils.isEmpty(entry.authors)) {
            meta.append(TabletUiHelper.tr(ctx, "作者：", "作者：", "Authors: ")).append(entry.authors.trim());
        }
        if (!TextUtils.isEmpty(entry.version)) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append("v").append(entry.version.trim());
        }
        if (!TextUtils.isEmpty(entry.modId)) {
            if (meta.length() > 0) meta.append("\n");
            meta.append("ID: ").append(entry.modId.trim());
        }
        if (meta.length() > 0) {
            TextView metaView = ExtraSettingsUi.caption(ctx, meta.toString());
            body.addView(metaView);
        }

        ScrollView scroll = new ScrollView(ctx);
        TextView descView = ExtraSettingsUi.body(ctx, cleanedDesc);
        descView.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        scroll.addView(descView);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = ExtraSettingsUi.dp(ctx, 10);
        body.addView(scroll, scLp);

        new MaterialAlertDialogBuilder(ctx)
            .setTitle(title)
            .setView(body)
            .setPositiveButton(android.R.string.ok, null)
            .show();
    }

    /** 宽屏模组卡片点击弹出的完整详情弹窗（替代网格内原位展开，避免同行高度错位）。 */
    public static void showModDetailDialog(final ModsPage page, final ExtraSettingsRepository.ModEntry entry, final boolean enabled) {
        if (page == null || page.context == null || entry == null) {
            return;
        }
        final Context ctx = page.context;
        // 打开详情自动清除「新」徽章
        if (TabletModMetaStore.isNew(ctx, entry.modId)) {
            TabletModMetaStore.clearNew(ctx, entry.modId);
            if (page.adapter != null) {
                page.adapter.notifyDataSetChanged();
            }
            TabletModsPageLayout.refreshWideSidebarCounts(page);
        }
        String displayName = page.tabletDisplayNameFor(entry);
        if (TextUtils.isEmpty(displayName)) {
            displayName = !TextUtils.isEmpty(entry.displayName) ? entry.displayName : entry.modId;
        }
        final boolean selected = page.selectedModIds != null && page.selectedModIds.contains(entry.modId);
        final String workshopId = TabletModCoverLoader.lookupPublishedFileId(entry.modId, entry);

        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        int padH = ExtraSettingsUi.dp(ctx, 20);
        root.setPadding(padH, ExtraSettingsUi.dp(ctx, 18), padH, ExtraSettingsUi.dp(ctx, 8));

        // 顶部头部：封面 + 标题 + 作者·版本 + 状态标签 + 右上角收藏星标
        LinearLayout header = ExtraSettingsUi.horizontal(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);

        final int coverPx = ExtraSettingsUi.dp(ctx, 64);
        final int coverRadiusPx = ExtraSettingsUi.dp(ctx, 12);
        ImageView cover = new ImageView(ctx);
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), coverRadiusPx);
            }
        });
        cover.setClipToOutline(true);
        TabletModCoverLoader.bindCover(cover, entry, entry.modId, 12);
        header.addView(cover, new LinearLayout.LayoutParams(coverPx, coverPx));

        LinearLayout titleCol = ExtraSettingsUi.vertical(ctx);
        LinearLayout titleRow = ExtraSettingsUi.horizontal(ctx);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = ExtraSettingsUi.text(ctx, displayName, 17f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleRow.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView favBtn = ExtraSettingsUi.text(
            ctx,
            TabletModMetaStore.isFavorite(ctx, entry.modId) ? "★" : "☆",
            22f,
            TabletModMetaStore.isFavorite(ctx, entry.modId) ? Color.rgb(245, 202, 118) : ExtraSettingsUi.COLOR_MUTED,
            Typeface.BOLD
        );
        favBtn.setPadding(ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 4), ExtraSettingsUi.dp(ctx, 2));
        favBtn.setClickable(true);
        favBtn.setFocusable(true);
        favBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.vibrateToggle(ctx);
                boolean nowFav = TabletModMetaStore.toggleFavorite(ctx, entry.modId);
                favBtn.setText(nowFav ? "★" : "☆");
                favBtn.setTextColor(nowFav ? Color.rgb(245, 202, 118) : ExtraSettingsUi.COLOR_MUTED);
                page.tabletSetFilter(TextUtils.isEmpty(page.filter) ? "all" : page.filter);
                TabletModsPageLayout.refreshWideSidebarCounts(page);
            }
        });
        titleRow.addView(favBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        titleCol.addView(titleRow);

        StringBuilder metaSb = new StringBuilder();
        if (!TextUtils.isEmpty(entry.authors)) {
            metaSb.append(entry.authors.trim());
        }
        if (!TextUtils.isEmpty(entry.version)) {
            if (metaSb.length() > 0) metaSb.append("  ·  ");
            metaSb.append("v").append(entry.version.trim().replaceFirst("^[vV]", ""));
        }
        if (metaSb.length() > 0) {
            TextView metaView = ExtraSettingsUi.caption(ctx, metaSb.toString());
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaLp.topMargin = ExtraSettingsUi.dp(ctx, 4);
            titleCol.addView(metaView, metaLp);
        }

        LinearLayout tagRow = ExtraSettingsUi.horizontal(ctx);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        List<String> modTags = TabletModsPageLayout.extractTags(entry);
        if (!modTags.isEmpty()) {
            int maxT = Math.min(modTags.size(), 3);
            for (int i = 0; i < maxT; i++) {
                TextView tg = buildDialogTag(ctx, modTags.get(i), ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, TabletThemeManager.tagStroke(), TabletThemeManager.tagBg());
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) tLp.setMarginStart(ExtraSettingsUi.dp(ctx, 5));
                tagRow.addView(tg, tLp);
            }
        } else {
            String cat = page.tabletDisplayCategory(entry);
            if (!TextUtils.isEmpty(cat)) {
                tagRow.addView(buildDialogTag(ctx, cat, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, TabletThemeManager.tagStroke(), TabletThemeManager.tagBg()));
            }
        }
        int statusColor = enabled ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_MUTED;
        int statusBg = enabled ? TabletThemeManager.primaryTint(38, 32) : TabletThemeManager.tagBg();
        int statusStroke = enabled ? TabletThemeManager.primaryTint(95, 120) : TabletThemeManager.subtleStroke();
        TextView statusTag = buildDialogTag(
            ctx,
            enabled ? TabletUiHelper.tr(ctx, "已启用", "已啟用", "Enabled") : TabletUiHelper.tr(ctx, "已禁用", "已停用", "Disabled"),
            statusColor,
            statusStroke,
            statusBg
        );
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.setMarginStart(ExtraSettingsUi.dp(ctx, 6));
        tagRow.addView(statusTag, stLp);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = ExtraSettingsUi.dp(ctx, 6);
        titleCol.addView(tagRow, trLp);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.setMarginStart(ExtraSettingsUi.dp(ctx, 14));
        header.addView(titleCol, tcLp);
        root.addView(header);

        // 分隔线
        View div = new View(ctx);
        div.setBackgroundColor(TabletThemeManager.subtleDivider());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(ctx, 1));
        divLp.topMargin = ExtraSettingsUi.dp(ctx, 14);
        divLp.bottomMargin = ExtraSettingsUi.dp(ctx, 12);
        root.addView(div, divLp);

        // 中部可滚动内容
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout body = ExtraSettingsUi.vertical(ctx);

        String cleanedDesc = TabletUiHelper.formatWorkshopDetailDescription(entry.description);
        if (cleanedDesc.isEmpty()) {
            cleanedDesc = TabletUiHelper.tr(ctx, "没有提供描述。", "沒有提供描述。", "No description provided.");
        }
        TextView descView = ExtraSettingsUi.body(ctx, cleanedDesc);
        descView.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        descView.setLineSpacing(ExtraSettingsUi.dp(ctx, 3), 1f);
        body.addView(descView);

        // 异常/警告块
        List<ModsPage.ModIssue> issues = page.issuesByModId != null ? page.issuesByModId.get(entry.modId) : null;
        if (issues != null && !issues.isEmpty()) {
            LinearLayout issueBox = ExtraSettingsUi.vertical(ctx);
            GradientDrawable ibg = new GradientDrawable();
            ibg.setColor(TabletThemeManager.warningTint(32, 26));
            ibg.setStroke(ExtraSettingsUi.dp(ctx, 1), TabletThemeManager.warningTint(110, 120));
            ibg.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
            issueBox.setBackground(ibg);
            int ip = ExtraSettingsUi.dp(ctx, 10);
            issueBox.setPadding(ip, ip, ip, ip);
            for (ModsPage.ModIssue issue : issues) {
                if (issue == null || TextUtils.isEmpty(issue.message)) continue;
                TextView itv = ExtraSettingsUi.caption(ctx, "• " + issue.message);
                itv.setTextColor(ExtraSettingsUi.COLOR_WARNING);
                issueBox.addView(itv);
            }
            LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ibLp.topMargin = ExtraSettingsUi.dp(ctx, 12);
            body.addView(issueBox, ibLp);
        }

        // 详细信息行（支持点击复制 ID / 路径 + 异步显示文件大小）
        LinearLayout infoBox = ExtraSettingsUi.vertical(ctx);
        GradientDrawable infBg = new GradientDrawable();
        infBg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        infBg.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
        infoBox.setBackground(infBg);
        int np = ExtraSettingsUi.dp(ctx, 12);
        infoBox.setPadding(np, ExtraSettingsUi.dp(ctx, 10), np, ExtraSettingsUi.dp(ctx, 10));

        addCopyableDialogInfoLine(ctx, page, infoBox, "ID", entry.modId);
        if (!TextUtils.isEmpty(entry.relativePath)) {
            addCopyableDialogInfoLine(ctx, page, infoBox, TabletUiHelper.tr(ctx, "路径", "路徑", "Path"), entry.relativePath);
        }
        final TextView sizeValView = addDialogInfoLineReturningValue(
            ctx,
            infoBox,
            TabletUiHelper.tr(ctx, "体积", "體積", "Size"),
            TabletUiHelper.tr(ctx, "计算中…", "計算中…", "Calculating…")
        );
        final File modDir = entry.manifestFile != null ? entry.manifestFile.getParentFile() : null;
        final Handler uiHandler = new Handler(Looper.getMainLooper());
        SIZE_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final String sizeText = formatFolderSize(computeDirSize(modDir));
                uiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        sizeValView.setText(sizeText);
                    }
                });
            }
        });
        String deps = (entry.dependencyLabels != null && !entry.dependencyLabels.isEmpty())
            ? TextUtils.join(", ", entry.dependencyLabels)
            : "—";
        addDialogInfoLine(ctx, infoBox, TabletUiHelper.tr(ctx, "依赖", "依賴", "Deps"), deps);
        if (!TextUtils.isEmpty(entry.minGameVersion)) {
            addDialogInfoLine(ctx, infoBox, TabletUiHelper.tr(ctx, "最低游戏版本", "最低遊戲版本", "Min Game"), entry.minGameVersion);
        }
        if (!TextUtils.isEmpty(workshopId)) {
            addCopyableDialogInfoLine(ctx, page, infoBox, TabletUiHelper.tr(ctx, "工坊 ID", "工坊 ID", "Workshop ID"), workshopId);
        }
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = ExtraSettingsUi.dp(ctx, 12);
        body.addView(infoBox, infoLp);

        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.weight = 1f;
        root.addView(scroll, scLp);

        // 底部动作栏：改为 2 + 3 双行布局，避免 5 按钮挤在一行导致文字截断（如「查看工」「完整信」）
        LinearLayout actionsWrap = ExtraSettingsUi.vertical(ctx);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = ExtraSettingsUi.dp(ctx, 14);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(ctx)
            .setView(root)
            .setPositiveButton(TabletUiHelper.tr(ctx, "关闭", "關閉", "Close"), null)
            .create();

        // 第 1 行：主要操作（查看工坊 / 完整信息）
        LinearLayout rowPrimary = ExtraSettingsUi.horizontal(ctx);
        rowPrimary.setGravity(Gravity.CENTER_VERTICAL);

        MaterialButton btnInfo = buildDialogActionBtn(
            ctx,
            TabletUiHelper.tr(ctx, "完整信息", "完整資訊", "Full Info"),
            R.drawable.ic_info_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            ExtraSettingsUi.COLOR_SECONDARY_CONTAINER
        );
        btnInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                page.tabletOpenModDetails(entry, enabled);
            }
        });

        if (!TextUtils.isEmpty(workshopId)) {
            MaterialButton btnWs = buildDialogActionBtn(
                ctx,
                TabletUiHelper.tr(ctx, "查看工坊", "查看工坊", "Workshop"),
                R.drawable.ic_steam_24,
                ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                ExtraSettingsUi.COLOR_PRIMARY_CONTAINER
            );
            btnWs.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    requestOpenWorkshopItem(ctx, workshopId);
                }
            });
            rowPrimary.addView(btnWs, dialogBtnLp(ctx, false));
            rowPrimary.addView(btnInfo, dialogBtnLp(ctx, true));
        } else {
            rowPrimary.addView(btnInfo, dialogBtnLp(ctx, false));
        }
        actionsWrap.addView(rowPrimary, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 第 2 行：次要操作（多选 / 备注 / 删除）
        LinearLayout rowSecondary = ExtraSettingsUi.horizontal(ctx);
        rowSecondary.setGravity(Gravity.CENTER_VERTICAL);

        MaterialButton btnSelect = buildDialogActionBtn(
            ctx,
            selected ? TabletUiHelper.tr(ctx, "取消选择", "取消選擇", "Unselect") : TabletUiHelper.tr(ctx, "多选", "多選", "Select"),
            R.drawable.ic_check_circle_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            ExtraSettingsUi.COLOR_SECONDARY_CONTAINER
        );
        btnSelect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                page.tabletToggleSelected(entry.modId);
            }
        });

        MaterialButton btnNote = buildDialogActionBtn(
            ctx,
            TabletUiHelper.tr(ctx, "备注", "備註", "Note"),
            R.drawable.ic_edit_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            ExtraSettingsUi.COLOR_SECONDARY_CONTAINER
        );
        btnNote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                page.tabletOpenModNote(entry);
            }
        });

        MaterialButton btnDelete = buildDialogActionBtn(
            ctx,
            TabletUiHelper.tr(ctx, "删除", "刪除", "Delete"),
            R.drawable.ic_delete_24,
            ExtraSettingsUi.COLOR_ERROR,
            TabletThemeManager.errorTint(46, 26)
        );
        btnDelete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                page.tabletConfirmDelete(entry);
            }
        });

        rowSecondary.addView(btnSelect, dialogBtnLp(ctx, false));
        rowSecondary.addView(btnNote, dialogBtnLp(ctx, true));
        rowSecondary.addView(btnDelete, dialogBtnLp(ctx, true));
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secLp.topMargin = ExtraSettingsUi.dp(ctx, 8);
        actionsWrap.addView(rowSecondary, secLp);

        root.addView(actionsWrap, actLp);

        dialog.show();
    }

    private static TextView buildDialogTag(Context ctx, String label, int textColor, int strokeColor, int bgColor) {
        TextView tv = ExtraSettingsUi.text(ctx, label, 11f, textColor, Typeface.BOLD);
        tv.setSingleLine(true);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setStroke(ExtraSettingsUi.dp(ctx, 1), strokeColor);
        gd.setCornerRadius(ExtraSettingsUi.dp(ctx, 6));
        tv.setBackground(gd);
        tv.setPadding(ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2), ExtraSettingsUi.dp(ctx, 7), ExtraSettingsUi.dp(ctx, 2));
        return tv;
    }

    private static void addDialogInfoLine(Context ctx, LinearLayout parent, String label, String value) {
        addDialogInfoLineReturningValue(ctx, parent, label, value);
    }

    private static TextView addDialogInfoLineReturningValue(Context ctx, LinearLayout parent, String label, String value) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        TextView k = ExtraSettingsUi.caption(ctx, label + "：");
        k.setTextColor(ExtraSettingsUi.COLOR_MUTED);
        k.setSingleLine(true);
        row.addView(k, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = ExtraSettingsUi.caption(ctx, TextUtils.isEmpty(value) ? "—" : value);
        v.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (parent.getChildCount() > 0) {
            lp.topMargin = ExtraSettingsUi.dp(ctx, 5);
        }
        parent.addView(row, lp);
        return v;
    }

    private static void addCopyableDialogInfoLine(final Context ctx, final ModsPage page, LinearLayout parent, final String label, final String value) {
        if (TextUtils.isEmpty(value)) {
            addDialogInfoLine(ctx, parent, label, "—");
            return;
        }
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setClickable(true);
        row.setFocusable(true);
        TextView k = ExtraSettingsUi.caption(ctx, label + "：");
        k.setTextColor(ExtraSettingsUi.COLOR_MUTED);
        k.setSingleLine(true);
        row.addView(k, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = ExtraSettingsUi.caption(ctx, value);
        v.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView copyHint = ExtraSettingsUi.text(ctx, TabletUiHelper.tr(ctx, "复制", "複製", "Copy"), 10.5f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cpLp.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
        row.addView(copyHint, cpLp);
        final Runnable resetCopyLabel = new Runnable() {
            @Override
            public void run() {
                copyHint.setText(TabletUiHelper.tr(ctx, "复制", "複製", "Copy"));
            }
        };
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copyToClipboard(ctx, value);
                TabletHaptics.vibrateToggle(ctx);
                String msg = TabletUiHelper.tr(ctx, "已复制 " + label, "已複製 " + label, "Copied " + label);
                // 弹窗内使用系统 Toast（顶层窗口），避免 Snackbar 跑到弹窗遮罩底层被挡住
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show();
                copyHint.setText(TabletUiHelper.tr(ctx, "✓ 已复制", "✓ 已複製", "✓ Copied"));
                copyHint.removeCallbacks(resetCopyLabel);
                copyHint.postDelayed(resetCopyLabel, 1400L);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (parent.getChildCount() > 0) {
            lp.topMargin = ExtraSettingsUi.dp(ctx, 5);
        }
        parent.addView(row, lp);
    }

    private static long computeDirSize(File dir) {
        if (dir == null || !dir.exists()) {
            return 0L;
        }
        if (dir.isFile()) {
            return dir.length();
        }
        long sum = 0L;
        File[] children = dir.listFiles();
        if (children == null) {
            return 0L;
        }
        for (File f : children) {
            sum += computeDirSize(f);
        }
        return sum;
    }

    private static String formatFolderSize(long bytes) {
        if (bytes <= 0L) {
            return "—";
        }
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.2f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    private static MaterialButton buildDialogActionBtn(Context ctx, String text, int iconRes, int tint, int bg) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(text);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(tint);
        btn.setBackgroundTintList(ColorStateList.valueOf(bg));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 10));
        btn.setMinHeight(0);
        btn.setMinWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setSingleLine(true);
        btn.setPadding(ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 8), ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 8));
        if (iconRes != 0) {
            MaterialSymbols.applyButtonIcon(btn, iconRes, ColorStateList.valueOf(tint), 16);
        }
        return btn;
    }

    private static LinearLayout.LayoutParams dialogBtnLp(Context ctx, boolean startGap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (startGap) {
            lp.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
        }
        return lp;
    }

    // --- Share Code Encoding / Decoding / Diff ---

    public static String encodeShareCode(String profileName, List<ExtraSettingsRepository.ModEntry> enabledMods) {
        try {
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("n", profileName != null ? profileName : "Shared Profile");
            JSONArray arr = new JSONArray();
            if (enabledMods != null) {
                for (ExtraSettingsRepository.ModEntry e : enabledMods) {
                    if (e == null || e.modId == null || e.modId.trim().isEmpty()) {
                        continue;
                    }
                    JSONObject o = new JSONObject();
                    o.put("id", e.modId.trim());
                    o.put("name", e.displayName != null ? e.displayName.trim() : e.modId.trim());
                    arr.put(o);
                }
            }
            root.put("mods", arr);
            byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
            return SHARE_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    public static SharePayload decodeShareCode(String rawInput) {
        if (rawInput == null) {
            return null;
        }
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String jsonStr = null;
        int idx = trimmed.indexOf(SHARE_PREFIX);
        if (idx >= 0) {
            StringBuilder token = new StringBuilder();
            for (int i = idx + SHARE_PREFIX.length(); i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);
                if (Character.isWhitespace(c)) {
                    break;
                }
                token.append(c);
            }
            try {
                byte[] decoded = Base64.decode(token.toString(), Base64.DEFAULT);
                jsonStr = new String(decoded, StandardCharsets.UTF_8);
            } catch (Exception ignored) {
                return null;
            }
        } else if (trimmed.startsWith("{")) {
            jsonStr = trimmed;
        }
        if (jsonStr == null || jsonStr.isEmpty()) {
            return null;
        }
        try {
            JSONObject obj = new JSONObject(jsonStr);
            String name = obj.optString("n", "").trim();
            JSONArray arr = obj.optJSONArray("mods");
            if (arr == null) {
                return null;
            }
            List<ModRef> refs = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String id = item.optString("id", "").trim();
                String modName = item.optString("name", id).trim();
                if (!id.isEmpty() && seen.add(id.toLowerCase(Locale.ROOT))) {
                    refs.add(new ModRef(id, modName.isEmpty() ? id : modName));
                }
            }
            return new SharePayload(name, refs);
        } catch (Exception e) {
            return null;
        }
    }

    public static ShareDiff diffSharePayload(SharePayload payload, List<ExtraSettingsRepository.ModEntry> installed) {
        Map<String, ExtraSettingsRepository.ModEntry> byId = new LinkedHashMap<>();
        if (installed != null) {
            for (ExtraSettingsRepository.ModEntry e : installed) {
                if (e != null && e.modId != null && !e.modId.trim().isEmpty()) {
                    byId.put(e.modId.trim().toLowerCase(Locale.ROOT), e);
                }
            }
        }
        List<ExtraSettingsRepository.ModEntry> matched = new ArrayList<>();
        List<ModRef> missing = new ArrayList<>();
        if (payload != null && payload.mods != null) {
            for (ModRef ref : payload.mods) {
                ExtraSettingsRepository.ModEntry hit = byId.get(ref.modId.toLowerCase(Locale.ROOT));
                if (hit != null) {
                    matched.add(hit);
                } else {
                    missing.add(ref);
                }
            }
        }
        return new ShareDiff(matched, missing);
    }

    private static void showShareCurrentProfile(final ModsPage page) {
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject settings = page.repository.loadSettingsJson();
                    List<ExtraSettingsRepository.ModEntry> allMods = page.repository.listInstalledModManifests();
                    ExtraSettingsRepository.ModProfileState pState = page.repository.loadModProfileState();
                    String activeName = TabletUiHelper.tr(ctx, "分享方案", "分享方案", "Shared Profile");
                    if (pState != null && pState.profiles != null) {
                        for (ExtraSettingsRepository.ModProfile p : pState.profiles) {
                            if (p != null && pState.activeProfileId != null && pState.activeProfileId.equals(p.id) && !TextUtils.isEmpty(p.name)) {
                                activeName = p.name;
                                break;
                            }
                        }
                    }
                    final List<ExtraSettingsRepository.ModEntry> enabled = new ArrayList<>();
                    if (allMods != null) {
                        for (ExtraSettingsRepository.ModEntry e : allMods) {
                            if (e != null && !page.repository.isModDisabled(settings, e)) {
                                enabled.add(e);
                            }
                        }
                    }
                    final String code = encodeShareCode(activeName, enabled);
                    final String finalActiveName = activeName;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (enabled.isEmpty() || code.isEmpty()) {
                                page.tabletShowMessage(TabletUiHelper.tr(ctx, "当前没有已启用的 MOD 可分享。", "目前沒有已啟用的 MOD 可分享。", "No enabled mods to share."));
                                return;
                            }
                            copyToClipboard(ctx, code);
                            StringBuilder preview = new StringBuilder();
                            preview.append(TabletUiHelper.tr(ctx, "已复制口令到剪贴板（共 " + enabled.size() + " 个 MOD）：\n\n", "已複製口令到剪貼簿（共 " + enabled.size() + " 個 MOD）：\n\n", "Share code copied (" + enabled.size() + " mods):\n\n"));
                            int limit = Math.min(enabled.size(), 12);
                            for (int i = 0; i < limit; i++) {
                                ExtraSettingsRepository.ModEntry e = enabled.get(i);
                                preview.append("• ").append(!TextUtils.isEmpty(e.displayName) ? e.displayName : e.modId).append("\n");
                            }
                            if (enabled.size() > limit) {
                                preview.append("... ").append(TabletUiHelper.tr(ctx, "等其余 " + (enabled.size() - limit) + " 项", "等其餘 " + (enabled.size() - limit) + " 項", "and " + (enabled.size() - limit) + " more"));
                            }
                            new MaterialAlertDialogBuilder(ctx)
                                .setTitle(TabletUiHelper.tr(ctx, "分享方案：" + finalActiveName, "分享方案：" + finalActiveName, "Share: " + finalActiveName))
                                .setMessage(preview.toString())
                                .setNeutralButton(TabletUiHelper.tr(ctx, "再次复制", "再次複製", "Copy Again"), new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        copyToClipboard(ctx, code);
                                        android.widget.Toast.makeText(
                                            ctx,
                                            TabletUiHelper.tr(ctx, "口令已复制到剪贴板", "口令已複製到剪貼簿", "Copied to clipboard"),
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show();
                                    }
                                })
                                .setPositiveButton(android.R.string.ok, null)
                                .show();
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Export failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private static void showImportShareCodeDialog(final ModsPage page) {
        final Context ctx = page.context;
        LinearLayout container = ExtraSettingsUi.vertical(ctx);
        container.setPadding(ExtraSettingsUi.dp(ctx, 20), ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 20), 0);

        TextView hint = ExtraSettingsUi.body(
            ctx,
            TabletUiHelper.tr(
                ctx,
                "粘贴好友分享的 STS2MODS:... 口令，系统将比对本机已安装 MOD 并一键启用对齐。",
                "貼上好友分享的 STS2MODS:... 口令，系統將比對本機已安裝 MOD 並一鍵啟用對齊。",
                "Paste a STS2MODS:... share code to compare installed mods and apply."
            )
        );
        container.addView(hint);

        final EditText input = new EditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(4);
        input.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        input.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
        input.setHint("STS2MODS:...");

        String clip = readFromClipboard(ctx);
        if (clip.contains(SHARE_PREFIX)) {
            input.setText(clip.trim());
        }
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp.topMargin = ExtraSettingsUi.dp(ctx, 10);
        container.addView(input, inLp);

        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "导入 / 比对 MOD 方案", "匯入 / 比對 MOD 方案", "Import Mod Profile"))
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(ctx, "解析比对", "解析比對", "Inspect"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String raw = input.getText() != null ? input.getText().toString() : "";
                    final SharePayload payload = decodeShareCode(raw);
                    if (payload == null || payload.mods.isEmpty()) {
                        page.tabletShowMessage(TabletUiHelper.tr(ctx, "未能识别有效的 STS2MODS 分享口令。", "未能辨識有效的 STS2MODS 分享口令。", "Invalid STS2MODS share code."));
                        return;
                    }
                    previewAndApplyImportedProfile(page, payload);
                }
            })
            .show();
    }

    private static void previewAndApplyImportedProfile(final ModsPage page, final SharePayload payload) {
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<ExtraSettingsRepository.ModEntry> installed = page.repository.listInstalledModManifests();
                    final ShareDiff diff = diffSharePayload(payload, installed);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            StringBuilder msg = new StringBuilder();
                            msg.append(TabletUiHelper.tr(ctx, "方案名称：", "方案名稱：", "Profile: "))
                                .append(!payload.profileName.isEmpty() ? payload.profileName : "Shared")
                                .append("\n");
                            msg.append(TabletUiHelper.tr(ctx, "✅ 本机已安装（将启用）：", "✅ 本機已安裝（將啟用）：", "✅ Installed (will enable): "))
                                .append(diff.matched.size()).append("\n");
                            msg.append(TabletUiHelper.tr(ctx, "⚠️ 本机缺少：", "⚠️ 本機缺少：", "⚠️ Missing locally: "))
                                .append(diff.missing.size()).append("\n");
                            if (!diff.missing.isEmpty()) {
                                msg.append("\n");
                                int cap = Math.min(diff.missing.size(), 15);
                                for (int i = 0; i < cap; i++) {
                                    ModRef m = diff.missing.get(i);
                                    msg.append("• ").append(m.name).append(" (").append(m.modId).append(")\n");
                                }
                                if (diff.missing.size() > cap) {
                                    msg.append("... +").append(diff.missing.size() - cap);
                                }
                            }

                            AlertDialog.Builder b = new MaterialAlertDialogBuilder(ctx)
                                .setTitle(TabletUiHelper.tr(ctx, "方案比对结果", "方案比對結果", "Profile Diff"))
                                .setMessage(msg.toString())
                                .setNegativeButton(android.R.string.cancel, null);
                            if (!diff.matched.isEmpty()) {
                                b.setPositiveButton(
                                    TabletUiHelper.tr(ctx, "应用并保存为新方案", "套用並儲存為新方案", "Apply & Save Profile"),
                                    new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface dialog, int which) {
                                            applyDiffAsNewProfile(page, payload.profileName, installed, diff.matched);
                                        }
                                    }
                                );
                            }
                            b.show();
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Diff failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private static void applyDiffAsNewProfile(
        final ModsPage page,
        final String rawName,
        final List<ExtraSettingsRepository.ModEntry> installed,
        final List<ExtraSettingsRepository.ModEntry> toEnable
    ) {
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Set<String> enableIds = new LinkedHashSet<>();
                    for (ExtraSettingsRepository.ModEntry e : toEnable) {
                        enableIds.add(e.modId.toLowerCase(Locale.ROOT));
                    }
                    List<ExtraSettingsRepository.ModEntry> toDisable = new ArrayList<>();
                    if (installed != null) {
                        for (ExtraSettingsRepository.ModEntry e : installed) {
                            if (e != null && e.modId != null && !enableIds.contains(e.modId.toLowerCase(Locale.ROOT))) {
                                toDisable.add(e);
                            }
                        }
                    }
                    page.repository.setModsEnabled(toDisable, false);
                    page.repository.setModsEnabled(toEnable, true);
                    String profileName = !TextUtils.isEmpty(rawName)
                        ? rawName + " (" + TabletUiHelper.tr(ctx, "导入", "匯入", "Imported") + ")"
                        : TabletUiHelper.tr(ctx, "导入方案", "匯入方案", "Imported Profile");
                    page.repository.createModProfileFromCurrent(profileName);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletReloadMods();
                            page.tabletShowMessage(TabletUiHelper.tr(ctx, "已按分享口令启用 " + toEnable.size() + " 个 MOD 并保存方案", "已依分享口令啟用 " + toEnable.size() + " 個 MOD 並儲存方案", "Applied " + toEnable.size() + " mods"));
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Apply failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    // --- Conflict Bisect Wizard ---

    public static List<String> getBisectTestHalf(List<String> suspects) {
        if (suspects == null || suspects.isEmpty()) {
            return new ArrayList<>();
        }
        int half = Math.max(1, suspects.size() / 2);
        return new ArrayList<>(suspects.subList(0, half));
    }

    public static List<String> bisectStepNext(List<String> suspects, boolean issueInTestHalf) {
        if (suspects == null || suspects.size() <= 1) {
            return suspects != null ? new ArrayList<>(suspects) : new ArrayList<String>();
        }
        int half = Math.max(1, suspects.size() / 2);
        if (issueInTestHalf) {
            return new ArrayList<>(suspects.subList(0, half));
        }
        return new ArrayList<>(suspects.subList(half, suspects.size()));
    }

    private static boolean isBisectActive(Context ctx) {
        return ctx != null && ctx.getSharedPreferences(BISECT_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVE, false);
    }

    private static void showBisectWizardDialog(final ModsPage page) {
        final Context ctx = page.context;
        if (!isBisectActive(ctx)) {
            new MaterialAlertDialogBuilder(ctx)
                .setTitle(TabletUiHelper.tr(ctx, "冲突二分法排障助手", "衝突二分法排障助手", "Mod Conflict Bisect"))
                .setMessage(TabletUiHelper.tr(
                    ctx,
                    "开太多 MOD 进游戏闪退时，助手会自动记录您当前已启用的所有 MOD，并保留前置库，分批只启用一半内容 MOD 让您启动测试。\n\n只需约 log2(N) 轮即可定位问题 MOD，结束或中途取消可一键恢复原本列表。",
                    "開太多 MOD 進遊戲閃退時，助手會自動記錄您目前啟用的所有 MOD，並保留前置庫，分批只啟用一半內容 MOD 讓您啟動測試。\n\n只需約 log2(N) 輪即可定位問題 MOD，結束或中途取消可一鍵還原原本清單。",
                    "Snapshots your enabled mods, keeps core libraries active, and tests half of your content mods each step to isolate crash culprits in log2(N) steps."
                ))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(TabletUiHelper.tr(ctx, "开始第 1 轮测试", "開始第 1 輪測試", "Start Bisect"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startBisectSession(page);
                    }
                })
                .show();
            return;
        }

        SharedPreferences prefs = ctx.getSharedPreferences(BISECT_PREFS, Context.MODE_PRIVATE);
        final List<String> origIds = jsonToList(prefs.getString(KEY_ORIG_IDS, "[]"));
        final List<String> suspects = jsonToList(prefs.getString(KEY_SUSPECT_IDS, "[]"));
        final int step = prefs.getInt(KEY_STEP, 1);
        final List<String> testHalf = getBisectTestHalf(suspects);

        if (suspects.size() <= 1) {
            final String culpritId = suspects.isEmpty() ? "?" : suspects.get(0);
            new MaterialAlertDialogBuilder(ctx)
                .setTitle(TabletUiHelper.tr(ctx, "已锁定问题 MOD！", "已鎖定問題 MOD！", "Culprit Isolated!"))
                .setMessage(TabletUiHelper.tr(
                    ctx,
                    "经过 " + Math.max(1, step - 1) + " 轮排查，嫌疑唯一锁定为：\n\n• " + culpritId + "\n\n您可以恢复初始列表后单独禁用它，或仅保持当前排除。",
                    "經過 " + Math.max(1, step - 1) + " 輪排查，嫌疑唯一鎖定為：\n\n• " + culpritId + "\n\n您可以還原初始清單後單獨停用它。",
                    "Isolated suspect after " + Math.max(1, step - 1) + " steps:\n\n• " + culpritId
                ))
                .setNegativeButton(TabletUiHelper.tr(ctx, "仅退出助手", "僅退出助手", "Keep Current"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        clearBisectPrefs(ctx);
                    }
                })
                .setPositiveButton(TabletUiHelper.tr(ctx, "恢复原列表（并禁用它）", "還原原清單（並停用它）", "Restore & Disable Culprit"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        List<String> restoredMinusCulprit = new ArrayList<>();
                        for (String id : origIds) {
                            if (!id.equalsIgnoreCase(culpritId)) {
                                restoredMinusCulprit.add(id);
                            }
                        }
                        applyEnabledIdSet(page, restoredMinusCulprit, true);
                    }
                })
                .show();
            return;
        }

        String msg = TabletUiHelper.tr(
            ctx,
            "当前第 " + step + " 轮排查：\n• 嫌疑池剩余：" + suspects.size() + " 个 MOD\n• 本轮启用测试：" + testHalf.size() + " 个\n\n请先点击「游戏 → 启动游戏」测试这 " + testHalf.size() + " 个 MOD；回来后告知结果：",
            "目前第 " + step + " 輪排查：\n• 嫌疑池剩餘：" + suspects.size() + " 個 MOD\n• 本輪啟用測試：" + testHalf.size() + " 個\n\n請先點擊「遊戲 → 啟動遊戲」測試；回來後回報結果：",
            "Step " + step + "\n• Remaining suspects: " + suspects.size() + "\n• Active test half: " + testHalf.size() + "\n\nLaunch game to test, then report:"
        );

        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "排障助手 · 第 " + step + " 轮", "排障助手 · 第 " + step + " 輪", "Bisect Step " + step))
            .setMessage(msg)
            .setNegativeButton(TabletUiHelper.tr(ctx, "还是闪退（问题在这半）", "還是閃退（問題在這半）", "Crashed (In This Half)"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    advanceBisectStep(page, suspects, step, true);
                }
            })
            .setPositiveButton(TabletUiHelper.tr(ctx, "启动正常（问题在另一半）", "啟動正常（問題在另一半）", "Worked (In Other Half)"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    advanceBisectStep(page, suspects, step, false);
                }
            })
            .setNeutralButton(TabletUiHelper.tr(ctx, "恢复原列表并退出", "還原原清單並退出", "Restore Original"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    applyEnabledIdSet(page, origIds, true);
                }
            })
            .show();
    }

    private static void startBisectSession(final ModsPage page) {
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject settings = page.repository.loadSettingsJson();
                    List<ExtraSettingsRepository.ModEntry> allMods = page.repository.listInstalledModManifests();
                    List<String> origIds = new ArrayList<>();
                    List<String> contentSuspects = new ArrayList<>();
                    if (allMods != null) {
                        for (ExtraSettingsRepository.ModEntry e : allMods) {
                            if (e == null || e.modId == null) continue;
                            if (!page.repository.isModDisabled(settings, e)) {
                                origIds.add(e.modId);
                                if (!"core".equalsIgnoreCase(e.category) && !"library".equalsIgnoreCase(e.category)) {
                                    contentSuspects.add(e.modId);
                                }
                            }
                        }
                    }
                    if (contentSuspects.size() < 2) {
                        contentSuspects = new ArrayList<>(origIds);
                    }
                    if (contentSuspects.size() < 2) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                page.tabletShowMessage(TabletUiHelper.tr(ctx, "当前已启用的 MOD 不足 2 个，无需二分排查。", "目前啟用的 MOD 不足 2 個。", "Need at least 2 enabled mods to bisect."));
                            }
                        });
                        return;
                    }
                    ctx.getSharedPreferences(BISECT_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_ACTIVE, true)
                        .putString(KEY_ORIG_IDS, listToJson(origIds))
                        .putString(KEY_SUSPECT_IDS, listToJson(contentSuspects))
                        .putInt(KEY_STEP, 1)
                        .apply();
                    final List<String> finalSuspects = contentSuspects;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            applyBisectTestSelection(page, finalSuspects, 1);
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Bisect init failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private static void advanceBisectStep(ModsPage page, List<String> currentSuspects, int currentStep, boolean issueInTestHalf) {
        Context ctx = page.context;
        List<String> nextSuspects = bisectStepNext(currentSuspects, issueInTestHalf);
        int nextStep = currentStep + 1;
        ctx.getSharedPreferences(BISECT_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUSPECT_IDS, listToJson(nextSuspects))
            .putInt(KEY_STEP, nextStep)
            .apply();
        if (nextSuspects.size() <= 1) {
            showBisectWizardDialog(page);
            return;
        }
        applyBisectTestSelection(page, nextSuspects, nextStep);
    }

    private static void applyBisectTestSelection(final ModsPage page, final List<String> suspects, final int step) {
        final List<String> testHalf = getBisectTestHalf(suspects);
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    List<ExtraSettingsRepository.ModEntry> allMods = page.repository.listInstalledModManifests();
                    Set<String> testSet = new LinkedHashSet<>();
                    for (String id : testHalf) testSet.add(id.toLowerCase(Locale.ROOT));
                    List<ExtraSettingsRepository.ModEntry> enableList = new ArrayList<>();
                    List<ExtraSettingsRepository.ModEntry> disableList = new ArrayList<>();
                    if (allMods != null) {
                        for (ExtraSettingsRepository.ModEntry e : allMods) {
                            if (e == null || e.modId == null) continue;
                            boolean isCore = "core".equalsIgnoreCase(e.category) || "library".equalsIgnoreCase(e.category);
                            if (isCore || testSet.contains(e.modId.toLowerCase(Locale.ROOT))) {
                                enableList.add(e);
                            } else {
                                disableList.add(e);
                            }
                        }
                    }
                    page.repository.setModsEnabled(disableList, false);
                    page.repository.setModsEnabled(enableList, true);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletReloadMods();
                            page.tabletShowMessage(TabletUiHelper.tr(
                                ctx,
                                "第 " + step + " 轮：已启用 " + testHalf.size() + " 个测试 MOD（含前置库）。请启动游戏验证！",
                                "第 " + step + " 輪：已啟用 " + testHalf.size() + " 個測試 MOD。請啟動遊戲驗證！",
                                "Step " + step + ": Enabled " + testHalf.size() + " test mods. Launch game to verify!"
                            ));
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Bisect step failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private static void applyEnabledIdSet(final ModsPage page, final List<String> enabledIds, final boolean clearSession) {
        final Context ctx = page.context;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    List<ExtraSettingsRepository.ModEntry> allMods = page.repository.listInstalledModManifests();
                    Set<String> keep = new LinkedHashSet<>();
                    for (String id : enabledIds) keep.add(id.toLowerCase(Locale.ROOT));
                    List<ExtraSettingsRepository.ModEntry> enableList = new ArrayList<>();
                    List<ExtraSettingsRepository.ModEntry> disableList = new ArrayList<>();
                    if (allMods != null) {
                        for (ExtraSettingsRepository.ModEntry e : allMods) {
                            if (e == null || e.modId == null) continue;
                            if (keep.contains(e.modId.toLowerCase(Locale.ROOT))) {
                                enableList.add(e);
                            } else {
                                disableList.add(e);
                            }
                        }
                    }
                    page.repository.setModsEnabled(disableList, false);
                    page.repository.setModsEnabled(enableList, true);
                    if (clearSession) {
                        clearBisectPrefs(ctx);
                    }
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletReloadMods();
                            page.tabletShowMessage(TabletUiHelper.tr(ctx, "已恢复初始 MOD 启用列表", "已還原初始 MOD 啟用清單", "Restored original mod selection"));
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            page.tabletShowMessage("Restore failed: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private static void clearBisectPrefs(Context ctx) {
        if (ctx != null) {
            ctx.getSharedPreferences(BISECT_PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        }
    }

    private static String listToJson(List<String> items) {
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (String s : items) arr.put(s);
        }
        return arr.toString();
    }

    private static List<String> jsonToList(String raw) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void copyToClipboard(Context ctx, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("STS2 Mods", text));
            }
        } catch (Exception ignored) {
        }
    }

    private static String readFromClipboard(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(ctx);
                return cs != null ? cs.toString() : "";
            }
        } catch (Exception ignored) {
        }
        return "";
    }
}
