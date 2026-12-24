package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.navigationrail.NavigationRailView;
import com.google.android.material.shape.ShapeAppearanceModel;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 创意工坊桌面/平板级工作台布局与统一导航控制：
 * 1) 宽屏 (>=900dp) 四段式布局：NavigationRail (96dp) | 常驻筛选栏 (228dp) | 1dp 分隔线 | screenHost (1fr)
 * 2) 与 GameSettingsActivity 互切使用零动画 + FLAG_ACTIVITY_REORDER_TO_FRONT，视觉与同页切换一致
 * 3) 窄屏 (<900dp) 保留原有滑出抽屉，零回归
 * 4) 离线「浏览记录」模式：复用现有 WorkshopListAdapter 与卡片，支持确认清空
 */
public final class TabletWorkshopWorkspaceLayout {
    private static final String TAG_CLEAR_HISTORY_BTN = "tablet_ws_clear_history_btn";
    private static final String TAG_HISTORY_ROW = "tablet_ws_history_row";
    private static final String TAG_FAVORITES_ROW = "tablet_ws_favorites_row";
    private static final String TAG_DETAIL_FAV_BTN = "tablet_ws_detail_fav_btn";
    private static final String TAG_COL_TOGGLE_BTN = "tablet_ws_col_toggle_btn";
    private static final String TAG_RAIL_FOOTER = "tablet_ws_sync_rail_footer";

    private static final String PREFS_WORKSHOP = "tablet_workshop_prefs";
    private static final String KEY_LIST_COLUMNS = "workshop_list_columns";

    public static final int MODE_BROWSE = 0;
    public static final int MODE_HISTORY = 1;
    public static final int MODE_FAVORITES = 2;

    private static final int COLOR_STAR_GOLD = Color.rgb(245, 202, 118);

    private static final WeakHashMap<SteamWorkshopActivity, Holder> HOLDERS = new WeakHashMap<>();
    // 详情页星标在 Holder 建立前创建，单独登记，保证切换 MOD 时能同步收藏状态
    private static final WeakHashMap<SteamWorkshopActivity, TextView> DETAIL_FAV_BTNS = new WeakHashMap<>();
    private static final ExecutorService HISTORY_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean pendingOpenDownloadsOnResume = false;
    private static volatile boolean sFavoritesDirty = false;
    private static volatile boolean sHistoryDirty = false;
    private static volatile long sLastCrossNavAtMs = 0L;
    private static final long CROSS_NAV_DEBOUNCE_MS = 350L;
    private static final WeakHashMap<RecyclerView, Boolean> OPTIMIZED_LISTS = new WeakHashMap<>();
    // 竖屏底栏占位：记录 page 原始底部内边距，避免重复叠加
    private static final WeakHashMap<View, Integer> PORTRAIT_NAV_BASE_PADDING = new WeakHashMap<>();

    /** 全局跨 Activity 切换防抖：切出/切入工坊期间忽略连点或误触相邻菜单项，防止选中椭圆乱跳。 */
    private static boolean shouldThrottleCrossNav(int targetOrder) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (sLastCrossNavAtMs > 0L && (now - sLastCrossNavAtMs) < CROSS_NAV_DEBOUNCE_MS) {
            return true;
        }
        sLastCrossNavAtMs = now;
        return false;
    }

    public static void clearCrossNavThrottle() {
        sLastCrossNavAtMs = 0L;
    }

    /** 直接取消 Material 导航栏选中椭圆动画并瞬移到目标项，消除跨 Activity 返回时的椭圆乱跳/残留。 */
    public static void snapNavBarIndicator(View navBar, int targetItemId) {
        if (navBar == null || targetItemId == 0) {
            return;
        }
        try {
            Class<?> nbvClass = Class.forName("com.google.android.material.navigation.NavigationBarView");
            if (!nbvClass.isInstance(navBar)) {
                return;
            }
            java.lang.reflect.Field fMenuView = nbvClass.getDeclaredField("menuView");
            fMenuView.setAccessible(true);
            Object menuView = fMenuView.get(navBar);
            if (menuView == null) {
                return;
            }
            java.lang.reflect.Field fButtons = menuView.getClass().getSuperclass().getDeclaredField("buttons");
            fButtons.setAccessible(true);
            Object[] buttons = (Object[]) fButtons.get(menuView);
            if (buttons == null) {
                return;
            }
            Class<?> itemClass = Class.forName("com.google.android.material.navigation.NavigationBarItemView");
            java.lang.reflect.Field fAnim = itemClass.getDeclaredField("activeIndicatorAnimator");
            fAnim.setAccessible(true);
            java.lang.reflect.Method mProgress = itemClass.getDeclaredMethod("setActiveIndicatorProgress", float.class, float.class);
            mProgress.setAccessible(true);
            java.lang.reflect.Method mGetItem = itemClass.getMethod("getItemData");
            for (Object btn : buttons) {
                if (btn == null) {
                    continue;
                }
                Object anim = fAnim.get(btn);
                if (anim instanceof android.animation.ValueAnimator) {
                    ((android.animation.ValueAnimator) anim).cancel();
                    fAnim.set(btn, null);
                }
                Object data = mGetItem.invoke(btn);
                boolean isTarget = false;
                if (data instanceof MenuItem) {
                    isTarget = (((MenuItem) data).getItemId() == targetItemId);
                }
                float p = isTarget ? 1f : 0f;
                mProgress.invoke(btn, p, p);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void startActivityNoSystemAnim(android.app.Activity activity, Intent intent) {
        if (activity == null || intent == null) {
            return;
        }
        try {
            android.os.Bundle opts = android.app.ActivityOptions.makeCustomAnimation(activity, 0, 0).toBundle();
            activity.startActivity(intent, opts);
        } catch (Throwable ignored) {
            activity.startActivity(intent);
        }
        suppressActivityTransition(activity);
    }

    public static void openWorkshopDownloadsFromMods(Context ctx) {
        if (ctx == null) {
            return;
        }
        pendingOpenDownloadsOnResume = true;
        try {
            Intent intent = new Intent(ctx, SteamWorkshopActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            if (!(ctx instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(intent);
            } else {
                startActivityNoSystemAnim((Activity) ctx, intent);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 若当前为默认浏览条件（无搜索/无标签/非订阅），立即渲染上次缓存首屏（SWR）。 */
    public static void maybeShowCachedDefaultFirstPage(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed || activity.showingSubscriptions) {
            return;
        }
        String q = activity.currentQuery != null ? activity.currentQuery.trim() : "";
        String tag = TabletWorkshopCollectionHelper.getSelectedTag();
        if (!q.isEmpty() || (tag != null && !tag.isEmpty()) || isLocalListMode(activity)) {
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        HISTORY_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final TabletWorkshopCacheHelper.CachedPage cached = TabletWorkshopCacheHelper.loadDefaultFirstPage(appCtx);
                if (cached == null || cached.items.isEmpty()) {
                    return;
                }
                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.destroyed || isLocalListMode(activity) || activity.lastSearchResult != null) {
                            return;
                        }
                        activity.tabletReplaceSearchItems(cached.items, false);
                    }
                });
            }
        });
    }

    public static void maybeCacheDefaultFirstPage(SteamWorkshopActivity activity, SteamWorkshopCatalog.SearchResult result) {
        if (activity == null || result == null || result.getPage() != 1 || activity.showingSubscriptions) {
            return;
        }
        String q = activity.currentQuery != null ? activity.currentQuery.trim() : "";
        String tag = TabletWorkshopCollectionHelper.getSelectedTag();
        if (!q.isEmpty() || (tag != null && !tag.isEmpty())) {
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        final SteamWorkshopCatalog.SearchResult res = result;
        HISTORY_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                TabletWorkshopCacheHelper.saveDefaultFirstPage(appCtx, res);
            }
        });
    }

    private static final class Holder implements TabletWorkshopDownloadManager.DownloadObserver {
        final SteamWorkshopActivity activity;
        final TabletWorkshopDownloadManager downloadManager;
        boolean bound = false;
        boolean wideMode = false;
        boolean showingHistory = false;
        boolean leavingForNav = false;
        int listMode = MODE_BROWSE;
        int currentScreen = 0;

        TextView detailFavBtn;
        SteamWorkshopCatalog.Item currentDetailItem;
        android.widget.ImageButton colToggleBtn;

        final Runnable favListener = new Runnable() {
            @Override
            public void run() {
                if (activity.destroyed) {
                    return;
                }
                if (currentDetailItem != null) {
                    syncDetailFavoriteButton(activity, currentDetailItem);
                }
                if (listMode == MODE_FAVORITES) {
                    sFavoritesDirty = false;
                    refreshFavoritesList(activity);
                } else {
                    sFavoritesDirty = true;
                    if (activity.searchList != null && activity.searchList.getAdapter() != null) {
                        activity.searchList.getAdapter().notifyDataSetChanged();
                    }
                }
                if (activity.drawerContent != null) {
                    updateFavoritesSidebarRowCount(activity, activity.drawerContent);
                }
            }
        };

        NavigationRailView railView;
        BottomNavigationView bottomNav;
        View sidebarContainer;
        View sidebarDivider;
        LinearLayout drawerHeader;
        LinearLayout drawer;
        FrameLayout drawerScrim;

        LinearLayout pillView;
        ProgressBar spinner;
        TextView pillLabel;
        TextView pillSub;

        TabletWorkshopDownloadManager.ManagerSnapshot latestDlSnap;

        Holder(SteamWorkshopActivity activity) {
            this.activity = activity;
            this.downloadManager = TabletWorkshopDownloadManager.getInstance(activity);
            this.latestDlSnap = downloadManager.getSnapshot();
        }

        void bind() {
            if (!bound) {
                bound = true;
                downloadManager.addObserver(this);
                TabletWorkshopFavoritesStore.addListener(favListener);
            } else {
                latestDlSnap = downloadManager.getSnapshot();
            }
            updateRailVisuals();
        }

        void unbind() {
            if (bound) {
                bound = false;
                downloadManager.removeObserver(this);
                TabletWorkshopFavoritesStore.removeListener(favListener);
            }
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
            this.latestDlSnap = snapshot;
            MAIN_HANDLER.post(new Runnable() {
                @Override
                public void run() {
                    if (!activity.destroyed) {
                        updateRailVisuals();
                    }
                }
            });
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
            TabletRailDownloadWidget.markModsDirty();
            TabletRailDownloadWidget.notifyLocalStateChanged();
        }

        @Override
        public void onDownloadMessage(String message) {
        }

        void updateRailVisuals() {
            if (railView == null) {
                return;
            }
            TabletRailDownloadWidget.RailStatusSnapshot status = TabletRailDownloadWidget.getLatestStatusSnapshot();
            Menu menu = railView.getMenu();
            if (menu != null) {
                for (int i = 0; i < menu.size(); i++) {
                    MenuItem mi = menu.getItem(i);
                    if (mi == null) {
                        continue;
                    }
                    int id = mi.getItemId();
                    if (id == 0) {
                        continue;
                    }
                    TabletRailDownloadWidget.BadgeSpec spec =
                        TabletRailDownloadWidget.computeBadgeSpec(mi.getOrder(), latestDlSnap, status);
                    if (!spec.visible) {
                        railView.removeBadge(id);
                        continue;
                    }
                    BadgeDrawable badge = railView.getOrCreateBadge(id);
                    if (badge == null) {
                        continue;
                    }
                    badge.setVisible(true);
                    if (spec.showNumber) {
                        badge.setNumber(spec.number);
                    } else {
                        badge.clearNumber();
                    }
                    badge.setBackgroundColor(spec.bgColor);
                    badge.setBadgeTextColor(spec.textColor);
                }
            }
            updateDownloadPill();
        }

        private void updateDownloadPill() {
            if (pillView == null) {
                return;
            }
            TabletWorkshopDownloadManager.ManagerSnapshot snap = latestDlSnap;
            if (snap == null || snap.badgeCount() <= 0) {
                pillView.setVisibility(View.GONE);
                return;
            }
            int count = snap.badgeCount();
            pillView.setVisibility(View.VISIBLE);
            boolean hasAttention = snap.attentionCount() > 0;
            boolean active = snap.anyActiveWork;
            int bgColor;
            int strokeColor;
            int textColor;
            if (hasAttention && !active) {
                bgColor = Color.argb(48, 255, 179, 0);
                strokeColor = ExtraSettingsUi.COLOR_WARNING;
                textColor = ExtraSettingsUi.COLOR_WARNING;
            } else {
                bgColor = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
                strokeColor = ExtraSettingsUi.COLOR_PRIMARY;
                textColor = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
            }
            pillView.setBackground(TabletUiHelper.makeRoundedBg(
                bgColor,
                strokeColor,
                ExtraSettingsUi.dp(activity, 1),
                ExtraSettingsUi.dp(activity, 14)
            ));
            spinner.setVisibility(active ? View.VISIBLE : View.GONE);
            if (active) {
                pillLabel.setText(snap.overallPercent > 0 ? (snap.overallPercent + "%") : ("↓ " + count));
                pillSub.setText(TabletUiHelper.tr(
                    activity,
                    (snap.activeCount + snap.queuedCount) + " 项下载",
                    (snap.activeCount + snap.queuedCount) + " 項下載",
                    (snap.activeCount + snap.queuedCount) + " active"
                ));
            } else {
                pillLabel.setText("! " + snap.attentionCount());
                pillSub.setText(TabletUiHelper.tr(activity, "待处理", "待處理", "Pending"));
            }
            pillLabel.setTextColor(textColor);
            pillSub.setTextColor(textColor);
        }

        void applySidebarVisibility() {
            if (!wideMode || sidebarContainer == null) {
                return;
            }
            sidebarContainer.animate().cancel();
            sidebarContainer.setTranslationX(0f);
            boolean showSidebar = (currentScreen == 0);
            int vis = showSidebar ? View.VISIBLE : View.GONE;
            sidebarContainer.setVisibility(vis);
            if (sidebarDivider != null) {
                sidebarDivider.setVisibility(vis);
            }
        }
    }

    private TabletWorkshopWorkspaceLayout() {
    }

    public static boolean isWideWorkspace(Context ctx) {
        return ctx != null
            && ExtraSettingsUi.isWideLayout(ctx)
            && ctx.getResources().getConfiguration().screenWidthDp >= 900;
    }

    public static boolean isHistoryMode(SteamWorkshopActivity activity) {
        Holder h = HOLDERS.get(activity);
        return h != null && (h.showingHistory || h.listMode == MODE_HISTORY);
    }

    public static boolean isFavoritesMode(SteamWorkshopActivity activity) {
        Holder h = HOLDERS.get(activity);
        return h != null && h.listMode == MODE_FAVORITES;
    }

    public static boolean isLocalListMode(SteamWorkshopActivity activity) {
        return isHistoryMode(activity) || isFavoritesMode(activity);
    }

    // --- Column layout toggle (1 col list / 2 col grid) ---

    public static int getListColumns(Context ctx) {
        if (ctx == null) {
            return 1;
        }
        try {
            // 横屏默认两列、竖屏默认单列；用户切换后横竖屏共用同一记忆值
            int defaultCols = ExtraSettingsUi.isWideLayout(ctx) ? 2 : 1;
            int saved = ctx.getSharedPreferences(PREFS_WORKSHOP, Context.MODE_PRIVATE)
                .getInt(KEY_LIST_COLUMNS, defaultCols);
            return saved == 1 ? 1 : 2;
        } catch (Throwable ignored) {
            return ExtraSettingsUi.isWideLayout(ctx) ? 2 : 1;
        }
    }

    private static void saveListColumns(Context ctx, int cols) {
        if (ctx == null) {
            return;
        }
        try {
            ctx.getSharedPreferences(PREFS_WORKSHOP, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_LIST_COLUMNS, cols == 1 ? 1 : 2)
                .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void attachColumnToggleButton(final SteamWorkshopActivity activity, LinearLayout barRow) {
        if (activity == null || barRow == null) {
            return;
        }
        if (barRow.findViewWithTag(TAG_COL_TOGGLE_BTN) != null) {
            return;
        }
        final android.widget.ImageButton btn = new android.widget.ImageButton(activity);
        btn.setTag(TAG_COL_TOGGLE_BTN);
        btn.setBackgroundColor(Color.TRANSPARENT);
        ExtraSettingsUi.applyRipple(btn);
        int sz = ExtraSettingsUi.dp(activity, 40);
        int pad = ExtraSettingsUi.dp(activity, 8);
        btn.setPadding(pad, pad, pad, pad);
        btn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        syncColumnToggleIcon(activity, btn, getListColumns(activity));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletHaptics.performClick(v);
                int cur = getListColumns(activity);
                int next = (cur == 2) ? 1 : 2;
                saveListColumns(activity, next);
                syncColumnToggleIcon(activity, btn, next);
                activity.tabletSetSearchGridColumns(next);
            }
        });
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.colToggleBtn = btn;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        // Place right before the trailing search icon if present
        int insertAt = Math.max(0, barRow.getChildCount() - 1);
        barRow.addView(btn, insertAt, lp);
    }

    private static void syncColumnToggleIcon(Context ctx, android.widget.ImageButton btn, int cols) {
        if (btn == null) {
            return;
        }
        // When showing 2 cols, show list icon to switch to 1 col; when showing 1 col, show grid icon to switch to 2 cols
        int iconRes = (cols == 2) ? R.drawable.ic_ms_view_list_24 : R.drawable.ic_ms_grid_view_24;
        btn.setImageResource(iconRes);
        btn.setImageTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT));
        btn.setContentDescription(TabletUiHelper.tr(
            ctx,
            cols == 2 ? "切换为单列列表" : "切换为双列网格",
            cols == 2 ? "切換為單列清單" : "切換為雙列網格",
            cols == 2 ? "Switch to single column" : "Switch to 2-column grid"
        ));
    }

    // --- Detail favorite star button & card title ★ prefix ---

    public static void attachDetailFavoriteButton(final SteamWorkshopActivity activity, LinearLayout barRow) {
        if (activity == null || barRow == null) {
            return;
        }
        if (barRow.findViewWithTag(TAG_DETAIL_FAV_BTN) != null) {
            return;
        }
        final TextView favBtn = ExtraSettingsUi.text(activity, "☆", 23f, ExtraSettingsUi.COLOR_MUTED, Typeface.BOLD);
        favBtn.setTag(TAG_DETAIL_FAV_BTN);
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setClickable(true);
        favBtn.setFocusable(true);
        ExtraSettingsUi.applyRipple(favBtn);
        int sz = ExtraSettingsUi.dp(activity, 42);
        favBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Holder h = HOLDERS.get(activity);
                SteamWorkshopCatalog.Item item = h != null ? h.currentDetailItem : null;
                if (item == null && activity.lastDetailResult != null) {
                    item = activity.lastDetailResult.getItem();
                }
                if (item == null && activity.pendingDetail != null) {
                    item = activity.pendingDetail;
                }
                if (item == null) {
                    return;
                }
                TabletHaptics.vibrateToggle(activity);
                boolean nowFav = TabletWorkshopFavoritesStore.toggle(activity.getApplicationContext(), item);
                applyStarVisual(favBtn, nowFav);
                activity.tabletShowToast(TabletUiHelper.tr(
                    activity,
                    nowFav ? "已添加到收藏" : "已取消收藏",
                    nowFav ? "已加入收藏" : "已取消收藏",
                    nowFav ? "Added to favorites" : "Removed from favorites"
                ));
            }
        });
        // 星标在 HOLDERS 建立之前创建，必须独立登记，否则切换 MOD 时永远拿不到这个按钮
        DETAIL_FAV_BTNS.put(activity, favBtn);
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.detailFavBtn = favBtn;
        }
        // 重建顶栏时按当前详情项初始化一次，避免默认空心覆盖真实状态
        SteamWorkshopCatalog.Item initialItem = h != null ? h.currentDetailItem : null;
        if (initialItem == null && activity.lastDetailResult != null) {
            initialItem = activity.lastDetailResult.getItem();
        }
        if (initialItem == null && activity.pendingDetail != null) {
            initialItem = activity.pendingDetail;
        }
        if (initialItem != null) {
            applyStarVisual(favBtn, TabletWorkshopFavoritesStore.isFavorite(activity.getApplicationContext(), initialItem));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        // Place right before "Open in Steam" icon
        int insertAt = Math.max(0, barRow.getChildCount() - 1);
        barRow.addView(favBtn, insertAt, lp);
    }

    public static void syncDetailFavoriteButton(SteamWorkshopActivity activity, SteamWorkshopCatalog.Item item) {
        if (activity == null) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.currentDetailItem = item;
        }
        if (item == null) {
            return;
        }
        TextView favBtn = DETAIL_FAV_BTNS.get(activity);
        if (favBtn == null && h != null) {
            favBtn = h.detailFavBtn;
        }
        if (favBtn == null) {
            favBtn = findDetailFavButton(activity.getWindow() != null ? activity.getWindow().getDecorView() : null);
        }
        if (favBtn == null) {
            return;
        }
        DETAIL_FAV_BTNS.put(activity, favBtn);
        if (h != null) {
            h.detailFavBtn = favBtn;
        }
        applyStarVisual(favBtn, TabletWorkshopFavoritesStore.isFavorite(activity.getApplicationContext(), item));
    }

    private static TextView findDetailFavButton(View root) {
        if (root == null) {
            return null;
        }
        if (root instanceof TextView && TAG_DETAIL_FAV_BTN.equals(root.getTag())) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findDetailFavButton(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void applyStarVisual(TextView tv, boolean fav) {
        if (tv == null) {
            return;
        }
        tv.setText(fav ? "★" : "☆");
        tv.setTextColor(fav ? TabletThemeManager.starGold() : ExtraSettingsUi.COLOR_MUTED);
        tv.setContentDescription(fav ? "取消收藏" : "收藏");
    }

    /** 普通浏览列表 / 浏览记录 / 已收藏卡片标题：保持干净无 ★ 前缀。 */
    public static CharSequence formatItemTitle(Context ctx, SteamWorkshopCatalog.Item item, String rawTitle) {
        return rawTitle != null ? rawTitle : "";
    }

    // --- Seamless zero-animation navigation ---

    private static void suppressActivityTransition(android.app.Activity activity) {
        if (activity == null) {
            return;
        }
        try {
            activity.overridePendingTransition(0, 0);
        } catch (Throwable ignored) {
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                java.lang.reflect.Method m = android.app.Activity.class.getMethod("overrideActivityTransition", int.class, int.class, int.class);
                m.invoke(activity, 0, 0, 0); // OVERRIDE_TRANSITION_OPEN
                m.invoke(activity, 1, 0, 0); // OVERRIDE_TRANSITION_CLOSE
            }
        } catch (Throwable ignored) {
        }
    }

    public static void openWorkshopFromSettings(GameSettingsActivity activity) {
        if (activity == null) {
            return;
        }
        if (shouldThrottleCrossNav(3)) {
            snapNavBarIndicator(activity.navigationRailView, activity.currentTabId);
            snapNavBarIndicator(activity.bottomNavigationView, activity.currentTabId);
            return;
        }
        try {
            snapNavBarIndicator(activity.navigationRailView, activity.currentTabId);
            snapNavBarIndicator(activity.bottomNavigationView, activity.currentTabId);
            TabletPageTransition.markCrossActivityFrom(navOrderForCurrentTab(activity.currentTabId));
            Intent intent = new Intent(activity, SteamWorkshopActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivityNoSystemAnim(activity, intent);
        } catch (Exception e) {
            activity.finish();
        }
    }

    private static int navOrderForCurrentTab(int tabId) {
        if (tabId == R.id.nav_game) return 1;
        if (tabId == R.id.nav_mods) return 2;
        if (tabId == R.id.nav_versions) return 4;
        if (tabId == R.id.nav_settings) return 5;
        return 6;
    }

    public static void openSettingsTabFromWorkshop(SteamWorkshopActivity activity, int menuOrder) {
        if (activity == null) {
            return;
        }
        if (menuOrder == 3) {
            // Already on Workshop: return to root list screen
            Holder h = HOLDERS.get(activity);
            if (h != null && h.currentScreen != 0) {
                activity.tabletShowScreen(0);
            }
            return;
        }
        Holder wsHolder = HOLDERS.get(activity);
        if (shouldThrottleCrossNav(menuOrder)) {
            if (wsHolder != null && wsHolder.railView != null) {
                int wsId = activity.getResources().getIdentifier("nav_workshop", "id", activity.getPackageName());
                snapNavBarIndicator(wsHolder.railView, wsId);
            }
            return;
        }
        if (wsHolder != null && wsHolder.railView != null) {
            int wsId = activity.getResources().getIdentifier("nav_workshop", "id", activity.getPackageName());
            snapNavBarIndicator(wsHolder.railView, wsId);
        }
        TabletPageTransition.markCrossActivityFrom(3);
        markLeavingForNav(activity);
        TabletRailDownloadWidget.requestOpenTabOnResume(menuOrder);
        Intent intent = new Intent(activity, GameSettingsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivityNoSystemAnim(activity, intent);
    }

    /** 标记当前正从工坊切往启动器其它模块（避免 onPause 清零 libraryReady 导致卡片短暂转圈）。 */
    public static void markLeavingForNav(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.leavingForNav = true;
        }
    }

    /** 供 SteamWorkshopActivity.onPause / buildDownloadControl 判断是否处于离页切换过渡中。 */
    public static boolean isLeavingForNav(SteamWorkshopActivity activity) {
        if (activity == null) {
            return false;
        }
        if (activity.isFinishing()) {
            return true;
        }
        Holder h = HOLDERS.get(activity);
        return h != null && h.leavingForNav;
    }

    public static void requestLaunchFromWorkshop(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        TabletRailDownloadWidget.requestLaunchOnResume();
        Intent intent = new Intent(activity, GameSettingsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        activity.startActivity(intent);
        activity.overridePendingTransition(0, 0);
    }

    // --- Layout assembly ---

    private static final String TAG_SUPPLY_FOOTER = "tablet_ws_supply_footer";
    private static final WeakHashMap<SteamWorkshopActivity, View> SUPPLY_FOOTERS = new WeakHashMap<>();
    private static final WeakHashMap<SteamWorkshopActivity, TextView> CHANNEL_PILLS = new WeakHashMap<>();
    private static volatile boolean sSyncingSupplySwitch = false;

    public static void registerDownloadsChannelPill(SteamWorkshopActivity activity, TextView pill) {
        if (activity != null && pill != null) {
            CHANNEL_PILLS.put(activity, pill);
        }
    }

    /** 任意入口（侧栏底栏 / 下载管理页胶囊 / 工坊设置）切换补给站开关后，立即同步所有可见 UI。 */
    public static void syncSupplyStationUi(Context context) {
        boolean on = SteamWorkshopPreferences.isSupplyStationEnabled(context);
        for (java.util.Map.Entry<SteamWorkshopActivity, View> entry : new java.util.ArrayList<>(SUPPLY_FOOTERS.entrySet())) {
            SteamWorkshopActivity act = entry.getKey();
            View footer = entry.getValue();
            if (act != null && !act.destroyed && footer != null) {
                refreshSupplyFooterView(act, footer, on);
            }
        }
        for (java.util.Map.Entry<SteamWorkshopActivity, TextView> entry : new java.util.ArrayList<>(CHANNEL_PILLS.entrySet())) {
            SteamWorkshopActivity act = entry.getKey();
            TextView pill = entry.getValue();
            if (act != null && !act.destroyed && pill != null) {
                TabletWorkshopDownloadsPage.refreshChannelPillStyle(act, pill);
            }
        }
    }

    private static void ensureSupplyFooterInDrawer(final SteamWorkshopActivity activity, LinearLayout drawer) {
        if (activity == null || drawer == null) {
            return;
        }
        View existing = drawer.findViewWithTag(TAG_SUPPLY_FOOTER);
        if (existing != null) {
            SUPPLY_FOOTERS.put(activity, existing);
            refreshSupplyFooterView(activity, existing, SteamWorkshopPreferences.isSupplyStationEnabled(activity));
            return;
        }
        LinearLayout card = ExtraSettingsUi.vertical(activity);
        card.setTag(TAG_SUPPLY_FOOTER);
        int ph = ExtraSettingsUi.dp(activity, 9);
        int pv = ExtraSettingsUi.dp(activity, 5);
        card.setPadding(ph, pv, ph, pv);

        LinearLayout topRow = ExtraSettingsUi.horizontal(activity);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "免登录下载", "免登入下載", "No-login DL"),
            12f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        topRow.addView(title, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView helpBtn = ExtraSettingsUi.text(activity, "?", 11f, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, Typeface.BOLD);
        helpBtn.setGravity(Gravity.CENTER);
        helpBtn.setIncludeFontPadding(false);
        helpBtn.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            ExtraSettingsUi.COLOR_OUTLINE,
            ExtraSettingsUi.dp(activity, 1),
            ExtraSettingsUi.dp(activity, 9)
        ));
        int hSz = ExtraSettingsUi.dp(activity, 17);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(hSz, hSz);
        hLp.setMarginStart(ExtraSettingsUi.dp(activity, 5));
        helpBtn.setClickable(true);
        helpBtn.setFocusable(true);
        ExtraSettingsUi.applyRipple(helpBtn);
        helpBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSupplyStationAboutDialog(activity);
            }
        });
        topRow.addView(helpBtn, hLp);

        // 弹性占位：确保「免登录下载 (?)」与右侧开关之间绝不重叠
        topRow.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));

        final com.google.android.material.materialswitch.MaterialSwitch sw =
            new com.google.android.material.materialswitch.MaterialSwitch(activity);
        sw.setTag("ws_supply_sw");
        sw.setScaleX(0.75f);
        sw.setScaleY(0.75f);
        sw.setMinWidth(0);
        sw.setMinHeight(0);
        sw.setPadding(0, 0, 0, 0);
        sw.setChecked(SteamWorkshopPreferences.isSupplyStationEnabled(activity));
        TabletThemeManager.tintSwitch(sw);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                if (sSyncingSupplySwitch) {
                    return;
                }
                SteamWorkshopPreferences.setSupplyStationEnabled(activity, isChecked);
                TabletHaptics.vibrateToggle(activity);
                syncSupplyStationUi(activity);
            }
        });
        // 使用 WRAP_CONTENT 宽度（不强行裁窄 MaterialSwitch），避免滑轨绘制向左溢出遮挡 ? 图标
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ExtraSettingsUi.dp(activity, 26)
        );
        topRow.addView(sw, swLp);
        card.addView(topRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(activity, 26)
        ));

        TextView sub = ExtraSettingsUi.caption(activity, "");
        sub.setTag("ws_supply_sub");
        sub.setTextSize(9.5f);
        sub.setIncludeFontPadding(false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = ExtraSettingsUi.dp(activity, 1);
        card.addView(sub, subLp);

        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.performClick();
            }
        });

        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        footerLp.topMargin = ExtraSettingsUi.dp(activity, 4);
        drawer.addView(card, footerLp);
        SUPPLY_FOOTERS.put(activity, card);
        refreshSupplyFooterView(activity, card, SteamWorkshopPreferences.isSupplyStationEnabled(activity));
    }

    private static void refreshSupplyFooterView(Context ctx, View card, boolean on) {
        if (ctx == null || card == null) {
            return;
        }
        card.setBackground(TabletUiHelper.makeRoundedBg(
            on ? TabletThemeManager.selectedRowFill() : ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            on ? ExtraSettingsUi.COLOR_PRIMARY : TabletThemeManager.subtleDivider(),
            ExtraSettingsUi.dp(ctx, 1),
            ExtraSettingsUi.dp(ctx, 12)
        ));
        View swView = card.findViewWithTag("ws_supply_sw");
        if (swView instanceof com.google.android.material.materialswitch.MaterialSwitch) {
            com.google.android.material.materialswitch.MaterialSwitch sw =
                (com.google.android.material.materialswitch.MaterialSwitch) swView;
            sSyncingSupplySwitch = true;
            try {
                sw.setChecked(on);
                TabletThemeManager.tintSwitch(sw);
            } finally {
                sSyncingSupplySwitch = false;
            }
        }
        View subView = card.findViewWithTag("ws_supply_sub");
        if (subView instanceof TextView) {
            TextView sub = (TextView) subView;
            sub.setText(on
                ? TabletUiHelper.tr(ctx, "补给站 · 无需登录 Steam", "補給站 · 無需登入 Steam", "Mirror · No Steam login")
                : TabletUiHelper.tr(ctx, "当前走 Steam 通道", "目前走 Steam 通道", "Using Steam channel"));
            sub.setTextColor(on ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        }
    }

    private static void showSupplyStationAboutDialog(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        String msg = TabletUiHelper.tr(
            activity,
            "1. 无需登录 Steam，不收集账号、密码或令牌。\n"
                + "2. 通过第三方补给站（apricityx）索引 + Steam CDN 加速下载，连接更稳定。\n"
                + "3. 并非所有 MOD 都已收录；如果下载失败，会自动尝试切换 Steam 通道重试。\n\n"
                + "提示：可在左侧栏底部、下载管理页顶栏或工坊设置中随时开关。",
            "1. 無需登入 Steam，不收集帳號、密碼或權杖。\n"
                + "2. 透過第三方補給站（apricityx）索引 + Steam CDN 加速下載，連線更穩定。\n"
                + "3. 並非所有 MOD 都已收錄；若下載失敗，會自動切換 Steam 通道重試。\n\n"
                + "提示：可在左側欄底部、下載管理頁頂欄或工坊設定中隨時開關。",
            "1. No Steam login required; credentials are never shared.\n"
                + "2. Uses apricityx's third-party index + Steam CDN for reliable downloads.\n"
                + "3. Not every item is indexed; failures fall back to Steam automatically."
        );
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "关于免登录下载（尖塔补给站）", "關於免登入下載（尖塔補給站）", "About No-login Downloads"))
            .setMessage(msg)
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(
                TabletUiHelper.tr(activity, "访问补给站", "造訪補給站", "Open Website"),
                new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            activity.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://workshop.apricityx.top")));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            )
            .show();
    }

    public static View wrapRootContent(SteamWorkshopActivity activity, FrameLayout originalRoot) {
        if (activity == null || originalRoot == null) {
            return originalRoot;
        }
        LinearLayout page = null;
        if (originalRoot.getChildCount() > 0 && originalRoot.getChildAt(0) instanceof LinearLayout) {
            page = (LinearLayout) originalRoot.getChildAt(0);
        }
        return wrapRootContent(activity, originalRoot, page, activity.drawerScrim, activity.drawer);
    }

    public static View wrapRootContent(
        final SteamWorkshopActivity activity,
        FrameLayout originalRoot,
        LinearLayout page,
        FrameLayout drawerScrim,
        LinearLayout drawer
    ) {
        if (activity == null || originalRoot == null) {
            return originalRoot;
        }
        Holder old = HOLDERS.get(activity);
        boolean wasHistory = old != null && old.showingHistory;
        if (old != null) {
            old.unbind();
        }

        Holder h = new Holder(activity);
        h.showingHistory = wasHistory;
        if (old != null) {
            h.listMode = old.listMode;
        }
        h.drawer = drawer;
        h.drawerScrim = drawerScrim;
        h.wideMode = isWideWorkspace(activity);
        HOLDERS.put(activity, h);

        // v1.5.4: 横竖屏抽屉均挂载底部固定「免登录下载（补给站）」开关卡片，与模组页底栏对称
        ensureSupplyFooterInDrawer(activity, drawer);
        if (!h.wideMode || page == null) {
            // 竖屏补一条与主界面一致的底部导航栏，避免工坊变成没有出口的「孤岛页」
            if (!h.wideMode && page != null) {
                h.bottomNav = installPortraitBottomNav(activity, originalRoot, page, h);
            }
            h.bind();
            return originalRoot;
        }
        if (drawer == null) {
            h.bind();
            return originalRoot;
        }

        // Detach page and drawer from overlay FrameLayout and assemble persistent 4-column workspace
        if (page.getParent() instanceof ViewGroup) {
            ((ViewGroup) page.getParent()).removeView(page);
        }
        if (drawer.getParent() instanceof ViewGroup) {
            ((ViewGroup) drawer.getParent()).removeView(drawer);
        }
        if (drawerScrim != null) {
            drawerScrim.setVisibility(View.GONE);
        }
        activity.drawerOpen = false;

        LinearLayout root = ExtraSettingsUi.horizontal(activity);
        root.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);

        // 1. Synced NavigationRailView (96dp, matching GameSettingsActivity)
        NavigationRailView rail = buildSyncedNavigationRail(activity, h);
        h.railView = rail;
        root.addView(rail, new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 96),
            ViewGroup.LayoutParams.MATCH_PARENT
        ));
        TabletUiHelper.configureImmersiveRail(activity, rail);

        // 2. Persistent Filter Sidebar (228dp)
        drawer.animate().cancel();
        drawer.setTranslationX(0f);
        drawer.setVisibility(View.VISIBLE);
        drawer.setBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);
        drawer.setPadding(
            ExtraSettingsUi.dp(activity, 10),
            ExtraSettingsUi.dp(activity, 14),
            ExtraSettingsUi.dp(activity, 10),
            ExtraSettingsUi.dp(activity, 14)
        );
        h.sidebarContainer = drawer;
        root.addView(drawer, new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 228),
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // 3. 1dp Divider
        View divider = new View(activity);
        divider.setBackgroundColor(TabletThemeManager.subtleDivider());
        h.sidebarDivider = divider;
        root.addView(divider, new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 1),
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // 4. Main Content (screenHost + localNotice)
        root.addView(page, new LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.MATCH_PARENT,
            1f
        ));

        h.applySidebarVisibility();
        h.bind();
        return root;
    }

    /**
     * 竖屏底部导航栏：复用主界面同一套菜单（游戏/模组/工坊/版本/诊断/更多），
     * 插在 page 之上、抽屉遮罩之下，抽屉打开时自动被遮住。
     */
    private static BottomNavigationView installPortraitBottomNav(
        final SteamWorkshopActivity activity,
        final FrameLayout originalRoot,
        final LinearLayout page,
        final Holder h
    ) {
        if (activity == null || originalRoot == null) {
            return null;
        }
        BottomNavigationView nav = new BottomNavigationView(activity);
        int menuRes = activity.getResources().getIdentifier("menu_extra_settings_nav", "menu", activity.getPackageName());
        if (menuRes != 0) {
            nav.inflateMenu(menuRes);
        }
        nav.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        nav.setMinimumHeight(ExtraSettingsUi.dp(activity, 56));
        applyPortraitNavTheme(nav);
        int workshopItemId = activity.getResources().getIdentifier("nav_workshop", "id", activity.getPackageName());
        if (workshopItemId != 0) {
            nav.setSelectedItemId(workshopItemId);
        }
        nav.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(MenuItem item) {
                if (item == null) {
                    return false;
                }
                if (item.getOrder() == 3) {
                    if (h.currentScreen != 0) {
                        activity.tabletShowScreen(0);
                    }
                    return true;
                }
                openSettingsTabFromWorkshop(activity, item.getOrder());
                return false;
            }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        );
        if (originalRoot.getChildCount() > 1) {
            originalRoot.addView(nav, 1, lp);
        } else {
            originalRoot.addView(nav, lp);
        }
        try {
            SystemBarInsetsHelper.applySystemBarPadding(nav, false, false, false, true);
        } catch (Throwable ignored) {
        }
        reserveBottomSpaceForNav(activity, page, nav);
        return nav;
    }

    /** 竖屏底栏配色与主界面保持一致。 */
    private static void applyPortraitNavTheme(BottomNavigationView nav) {
        if (nav == null) {
            return;
        }
        try {
            int[][] states = new int[][] {
                new int[] { android.R.attr.state_checked },
                new int[] {}
            };
            nav.setBackgroundColor(TabletThemeManager.railBackground());
            nav.setItemIconTintList(new ColorStateList(
                states,
                new int[] { TabletThemeManager.railIconActive(), TabletThemeManager.railIconInactive() }
            ));
            nav.setItemTextColor(new ColorStateList(
                states,
                new int[] { TabletThemeManager.railTextActive(), TabletThemeManager.railTextInactive() }
            ));
            nav.setItemRippleColor(ColorStateList.valueOf(TabletThemeManager.railRipple()));
            nav.setItemActiveIndicatorColor(ColorStateList.valueOf(TabletThemeManager.railIndicator()));
            nav.setItemActiveIndicatorEnabled(true);
        } catch (Throwable ignored) {
        }
    }

    /** 给内容区留出底栏高度，避免列表最后一项被遮挡。 */
    private static void reserveBottomSpaceForNav(final SteamWorkshopActivity activity, final LinearLayout page, final BottomNavigationView nav) {
        if (activity == null || page == null || nav == null) {
            return;
        }
        Integer cached = PORTRAIT_NAV_BASE_PADDING.get(page);
        if (cached == null) {
            cached = page.getPaddingBottom();
            PORTRAIT_NAV_BASE_PADDING.put(page, cached);
        }
        final int baseBottom = cached;
        nav.post(new Runnable() {
            @Override
            public void run() {
                if (activity.destroyed) {
                    return;
                }
                int height = nav.getHeight();
                if (height <= 0) {
                    height = ExtraSettingsUi.dp(activity, 80);
                }
                page.setPadding(page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight(), baseBottom + height);
                page.requestLayout();
            }
        });
    }

    /** 主题切换后若未重建界面，兜底刷新竖屏底栏配色。 */
    public static void refreshPortraitNavColors(SteamWorkshopActivity activity) {
        if (activity == null) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h == null || h.bottomNav == null) {
            return;
        }
        applyPortraitNavTheme(h.bottomNav);
    }

    private static NavigationRailView buildSyncedNavigationRail(final SteamWorkshopActivity activity, final Holder h) {
        final NavigationRailView rail = new NavigationRailView(activity);
        int menuRes = activity.getResources().getIdentifier("menu_extra_settings_nav", "menu", activity.getPackageName());
        if (menuRes != 0) {
            rail.inflateMenu(menuRes);
        }

        rail.setBackgroundColor(TabletThemeManager.railBackground());

        int[][] states = new int[][] {
            new int[] { android.R.attr.state_checked },
            new int[] {}
        };
        ColorStateList iconColors = new ColorStateList(
            states,
            new int[] { TabletThemeManager.railIconActive(), TabletThemeManager.railIconInactive() }
        );
        ColorStateList textColors = new ColorStateList(
            states,
            new int[] { ExtraSettingsUi.COLOR_ON_SURFACE, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT }
        );

        Menu menu = rail.getMenu();
        int workshopItemId = 0;
        if (menu != null) {
            for (int i = 0; i < menu.size(); i++) {
                MenuItem mi = menu.getItem(i);
                if (mi == null) {
                    continue;
                }
                int order = mi.getOrder();
                String symbol = null;
                if (order == 1) {
                    symbol = "stadia_controller";
                } else if (order == 2) {
                    symbol = "extension";
                } else if (order == 3) {
                    workshopItemId = mi.getItemId();
                } else if (order == 4) {
                    symbol = "layers";
                } else if (order == 5) {
                    symbol = "bug_report";
                } else if (order == 6) {
                    symbol = "more_horiz";
                }
                if (symbol != null) {
                    mi.setIcon(MaterialSymbols.drawable(activity, symbol, iconColors, 24));
                }
            }
        }

        rail.setItemIconTintList(iconColors);
        rail.setItemTextColor(textColors);
        rail.setItemRippleColor(ColorStateList.valueOf(TabletThemeManager.railRipple()));
        rail.setItemActiveIndicatorEnabled(true);
        rail.setItemActiveIndicatorColor(ColorStateList.valueOf(TabletThemeManager.railIndicator()));
        rail.setItemActiveIndicatorWidth(ExtraSettingsUi.dp(activity, 72));
        rail.setItemActiveIndicatorHeight(ExtraSettingsUi.dp(activity, 32));
        rail.setItemActiveIndicatorShapeAppearance(
            ShapeAppearanceModel.builder()
                .setAllCornerSizes((float) ExtraSettingsUi.dp(activity, 16))
                .build()
        );
        rail.setItemTextAppearanceActiveBoldEnabled(true);
        rail.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        rail.setItemMinimumHeight(ExtraSettingsUi.dp(activity, 54));
        rail.setPadding(0, ExtraSettingsUi.dp(activity, 12), 0, ExtraSettingsUi.dp(activity, 12));
        SystemBarInsetsHelper.applySystemBarPadding(rail, true, false, true, false);

        if (workshopItemId != 0) {
            rail.setSelectedItemId(workshopItemId);
        }

        rail.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(MenuItem item) {
                if (item == null) {
                    return false;
                }
                int order = item.getOrder();
                if (order == 3) {
                    if (h.currentScreen != 0) {
                        activity.tabletShowScreen(0);
                    }
                    return true;
                }
                openSettingsTabFromWorkshop(activity, order);
                return false;
            }
        });

        // Footer: download status pill + quick Play button (matching TabletRailDownloadWidget)
        LinearLayout footer = ExtraSettingsUi.vertical(activity);
        footer.setTag(TAG_RAIL_FOOTER);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout pill = ExtraSettingsUi.vertical(activity);
        pill.setGravity(Gravity.CENTER_HORIZONTAL);
        pill.setPadding(
            ExtraSettingsUi.dp(activity, 6),
            ExtraSettingsUi.dp(activity, 7),
            ExtraSettingsUi.dp(activity, 6),
            ExtraSettingsUi.dp(activity, 7)
        );
        pill.setClickable(true);
        pill.setFocusable(true);
        ExtraSettingsUi.applyRipple(pill);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabletWorkshopDownloadsPage.showDownloadManager(activity);
            }
        });

        ProgressBar spinner = new ProgressBar(activity);
        spinner.setIndeterminate(true);
        int spPx = ExtraSettingsUi.dp(activity, 16);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(spPx, spPx);
        spLp.bottomMargin = ExtraSettingsUi.dp(activity, 2);
        pill.addView(spinner, spLp);

        TextView pillLbl = ExtraSettingsUi.text(activity, "", 11.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.BOLD);
        pillLbl.setGravity(Gravity.CENTER);
        pillLbl.setSingleLine(true);
        pill.addView(pillLbl);

        TextView pillSub = ExtraSettingsUi.text(activity, "", 9.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.NORMAL);
        pillSub.setGravity(Gravity.CENTER);
        pillSub.setSingleLine(true);
        pill.addView(pillSub);
        pill.setVisibility(View.GONE);

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 78),
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        pillLp.bottomMargin = ExtraSettingsUi.dp(activity, 6);
        footer.addView(pill, pillLp);

        h.pillView = pill;
        h.spinner = spinner;
        h.pillLabel = pillLbl;
        h.pillSub = pillSub;

        TabletRailDownloadWidget.RailStatusSnapshot status = TabletRailDownloadWidget.getLatestStatusSnapshot();
        boolean ready = status == null || status.gameReady;
        LinearLayout launchFab = ExtraSettingsUi.horizontal(activity);
        launchFab.setGravity(Gravity.CENTER);
        launchFab.setClickable(true);
        launchFab.setFocusable(true);
        ExtraSettingsUi.applyRipple(launchFab);
        int bgColor = ready ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_SURFACE_VARIANT;
        int strokeColor = ready ? 0 : ExtraSettingsUi.COLOR_OUTLINE;
        int fgColor = ready ? ExtraSettingsUi.COLOR_ON_PRIMARY : ExtraSettingsUi.COLOR_MUTED;
        launchFab.setBackground(TabletUiHelper.makeRoundedBg(
            bgColor,
            strokeColor,
            ready ? 0 : ExtraSettingsUi.dp(activity, 1),
            ExtraSettingsUi.dp(activity, 14)
        ));
        launchFab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestLaunchFromWorkshop(activity);
            }
        });

        ImageView launchIcon = new ImageView(activity);
        launchIcon.setImageResource(R.drawable.ic_ms_play_arrow_24);
        launchIcon.setImageTintList(ColorStateList.valueOf(fgColor));
        int icPx = ExtraSettingsUi.dp(activity, 17);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(icPx, icPx);
        icLp.setMarginEnd(ExtraSettingsUi.dp(activity, 3));
        launchFab.addView(launchIcon, icLp);

        TextView launchTv = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, ready ? "启动" : "未导入", ready ? "啟動" : "未匯入", ready ? "Play" : "Setup"),
            12.5f,
            fgColor,
            Typeface.BOLD
        );
        launchTv.setSingleLine(true);
        launchFab.addView(launchTv);

        footer.addView(launchFab, new LinearLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 78),
            ExtraSettingsUi.dp(activity, 40)
        ));

        FrameLayout.LayoutParams footerLp = new FrameLayout.LayoutParams(
            ExtraSettingsUi.dp(activity, 82),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        footerLp.bottomMargin = ExtraSettingsUi.dp(activity, 8);
        rail.addView(footer, footerLp);

        return rail;
    }

    public static void hideMenuButtonIfWide(SteamWorkshopActivity activity, View navButton, boolean backMode) {
        if (activity == null || navButton == null || backMode) {
            return;
        }
        if (isWideWorkspace(activity)) {
            navButton.setVisibility(View.GONE);
        }
    }

    // --- Lifecycle ---

    public static void onScreenChanged(SteamWorkshopActivity activity, int screen) {
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            return;
        }
        int prevScreen = h.currentScreen;
        h.currentScreen = screen;
        h.applySidebarVisibility();
        if (prevScreen != screen && activity != null && activity.screenHost != null) {
            TabletPageTransition.animateWorkshopScreen(activity.screenHost, prevScreen, screen);
        }
        if (screen == 0) {
            if (h.listMode == MODE_FAVORITES) {
                refreshFavoritesList(activity);
            } else if (h.showingHistory || h.listMode == MODE_HISTORY) {
                refreshHistoryList(activity);
            } else if (activity.searchList != null && activity.searchList.getAdapter() != null) {
                activity.searchList.getAdapter().notifyDataSetChanged();
            }
        }
    }

    public static void onResume(SteamWorkshopActivity activity) {
        if (TabletThemeManager.ensureThemeCurrent(activity)) {
            return;
        }
        TabletDisplayRefreshHelper.onResumed(activity);
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.leavingForNav = false;
            if (h.railView != null) {
                int wsId = activity.getResources().getIdentifier("nav_workshop", "id", activity.getPackageName());
                snapNavBarIndicator(h.railView, wsId);
            }
        }
        if (activity != null && activity.screenHost != null) {
            TabletPageTransition.consumeCrossActivityIntoWorkshop(activity.screenHost, h != null ? h.currentScreen : 0);
        }
        if (activity != null && activity.searchList != null && !Boolean.TRUE.equals(OPTIMIZED_LISTS.get(activity.searchList))) {
            OPTIMIZED_LISTS.put(activity.searchList, Boolean.TRUE);
            optimizeWorkshopRecyclerView(activity.searchList);
        }
        if (h == null) {
            return;
        }
        h.bind();
        if (h.bottomNav != null) {
            applyPortraitNavTheme(h.bottomNav);
        }
        if (pendingOpenDownloadsOnResume) {
            pendingOpenDownloadsOnResume = false;
            MAIN_HANDLER.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!activity.destroyed) {
                        TabletWorkshopDownloadsPage.showDownloadManager(activity);
                    }
                }
            }, 120L);
        }
        if (h.currentScreen == 0) {
            int itemCount = 0;
            try {
                if (activity.searchList != null && activity.searchList.getAdapter() != null) {
                    itemCount = activity.searchList.getAdapter().getItemCount();
                }
            } catch (Throwable ignored) {
            }
            if (h.listMode == MODE_FAVORITES) {
                if (sFavoritesDirty || itemCount == 0) {
                    sFavoritesDirty = false;
                    refreshFavoritesList(activity);
                }
            } else if (h.showingHistory || h.listMode == MODE_HISTORY) {
                if (sHistoryDirty || itemCount == 0) {
                    sHistoryDirty = false;
                    refreshHistoryList(activity);
                }
            }
        }
    }

    private static void optimizeWorkshopRecyclerView(androidx.recyclerview.widget.RecyclerView rv) {
        try {
            rv.setItemViewCacheSize(12);
            rv.getRecycledViewPool().setMaxRecycledViews(0, 16);
        } catch (Throwable ignored) {
        }
    }

    public static void onPause(SteamWorkshopActivity activity) {
        TabletDisplayRefreshHelper.onPaused(activity);
        // 主动关闭或切到模组等导航页时不做屏幕重置与重绑，只轻量保存浏览快照并解绑观察者
        boolean leaving = isLeavingForNav(activity);
        if (activity != null && activity.screenHost != null && !leaving) {
            TabletPageTransition.resetScreenHost(activity.screenHost);
        }
        // 离页前保存当前浏览列表（含滚动位置），返回时直接恢复、不再自动重拉
        TabletWorkshopTabCacheHelper.saveBrowseState(activity);
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.unbind();
        }
    }

    public static void onDestroy(SteamWorkshopActivity activity) {
        TabletDisplayRefreshHelper.onDestroyed(activity);
        TabletWorkshopTabCacheHelper.onActivityDestroyed(activity);
        Holder h = HOLDERS.remove(activity);
        if (h != null) {
            h.unbind();
        }
    }

    /** 返回键拦截：在浏览记录模式下按返回退出到全部 MOD；根目录退出时关闭转场动画。 */
    public static boolean onBackPressed(SteamWorkshopActivity activity) {
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            return false;
        }
        if (h.wideMode && h.currentScreen == 0 && isLocalListMode(activity)) {
            exitHistoryAndReload(activity);
            return true;
        }
        if (!h.wideMode && !activity.drawerOpen && h.currentScreen == 0 && isLocalListMode(activity)) {
            exitHistoryAndReload(activity);
            return true;
        }
        return false;
    }

    public static void afterBackFinishTransition(Activity activity) {
        if (activity != null) {
            activity.overridePendingTransition(0, 0);
        }
    }

    // --- Sidebar injection: History + Categories + Collection Import ---

    public static void afterRebuildDrawerContent(final SteamWorkshopActivity activity, LinearLayout drawerContent) {
        if (activity == null || drawerContent == null) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        boolean historyActive = h != null && (h.showingHistory || h.listMode == MODE_HISTORY);
        boolean favoritesActive = h != null && h.listMode == MODE_FAVORITES;
        boolean localActive = historyActive || favoritesActive;

        // 1. Insert "浏览记录" and "已收藏" right after the 浏览 section items
        int insertHistoryAt = findHistoryInsertIndex(drawerContent);
        if (drawerContent.findViewWithTag(TAG_HISTORY_ROW) == null) {
            View historyRow = buildSidebarRow(
                activity,
                TabletUiHelper.tr(activity, "浏览记录", "瀏覽記錄", "History"),
                R.drawable.ic_sync_24,
                historyActive,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        TabletHaptics.performClick(v);
                        openHistoryMode(activity);
                    }
                }
            );
            historyRow.setTag(TAG_HISTORY_ROW);
            drawerContent.addView(historyRow, Math.min(insertHistoryAt, drawerContent.getChildCount()));
        }
        int insertFavAt = insertHistoryAt + 1;
        if (drawerContent.findViewWithTag(TAG_FAVORITES_ROW) == null) {
            int favCount = TabletWorkshopFavoritesStore.count(activity.getApplicationContext());
            String favLabel = favCount > 0
                ? TabletUiHelper.tr(activity, "已收藏 (" + favCount + ")", "已收藏 (" + favCount + ")", "Favorites (" + favCount + ")")
                : TabletUiHelper.tr(activity, "已收藏", "已收藏", "Favorites");
            View favRow = buildSidebarRow(
                activity,
                favLabel,
                0,
                favoritesActive,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        TabletHaptics.performClick(v);
                        openFavoritesMode(activity);
                    }
                }
            );
            // Leading ★ glyph matching card star style
            if (favRow instanceof LinearLayout) {
                TextView star = ExtraSettingsUi.text(
                    activity,
                    favoritesActive ? "★" : "☆",
                    16f,
                    favoritesActive ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_MUTED,
                    Typeface.BOLD
                );
                LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ExtraSettingsUi.dp(activity, 18),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                sLp.setMarginEnd(ExtraSettingsUi.dp(activity, 10));
                star.setGravity(Gravity.CENTER);
                ((LinearLayout) favRow).addView(star, 0, sLp);
            }
            favRow.setTag(TAG_FAVORITES_ROW);
            drawerContent.addView(favRow, Math.min(insertFavAt, drawerContent.getChildCount()));
        }

        // If History or Favorites mode is active, dim previously-checked rows inside the 浏览 section so selection is unambiguous
        if (localActive) {
            clearBrowseSelectionInDrawer(drawerContent, insertHistoryAt);
        }

        // 2. Insert grouped 分类 section before "排序" section
        int insertCategoryAt = findCategoryInsertIndex(drawerContent, insertFavAt + 1);
        LinearLayout catBlock = ExtraSettingsUi.vertical(activity);
        TabletWorkshopCollectionHelper.populateSidebarCategories(activity, catBlock);
        drawerContent.addView(catBlock, Math.min(insertCategoryAt, drawerContent.getChildCount()));

        // 3. Append "+ 合集导入" button at the bottom actions area
        TabletWorkshopCollectionHelper.addSidebarCollectionButton(activity, drawerContent);

        // 4. Sync top-bar title & clear button
        syncHistoryTopBar(activity, historyActive);
    }

    private static int findHistoryInsertIndex(LinearLayout drawerContent) {
        // Original order: section("浏览") [0], "全部 MOD" [1], ("已订阅" [2] if signed in), "已下载" [2 or 3]
        for (int i = 0; i < Math.min(drawerContent.getChildCount(), 6); i++) {
            TextView tv = findFirstTextView(drawerContent.getChildAt(i));
            if (tv != null && tv.getText() != null) {
                String t = tv.getText().toString();
                if (t.contains("排序") || t.contains("Sort")) {
                    return i;
                }
            }
        }
        return Math.min(4, drawerContent.getChildCount());
    }

    private static int findCategoryInsertIndex(LinearLayout drawerContent, int fallback) {
        for (int i = 0; i < drawerContent.getChildCount(); i++) {
            TextView tv = findFirstTextView(drawerContent.getChildAt(i));
            if (tv != null && tv.getText() != null) {
                String t = tv.getText().toString();
                if (t.contains("排序") || t.contains("Sort")) {
                    return i;
                }
            }
        }
        return Math.min(fallback, drawerContent.getChildCount());
    }

    private static void clearBrowseSelectionInDrawer(LinearLayout drawerContent, int beforeIndex) {
        for (int i = 0; i < Math.min(beforeIndex, drawerContent.getChildCount()); i++) {
            View child = drawerContent.getChildAt(i);
            if (child.getTag() != null && (TAG_HISTORY_ROW.equals(child.getTag()) || TAG_FAVORITES_ROW.equals(child.getTag()))) {
                continue;
            }
            if (child instanceof LinearLayout && child.isClickable()) {
                child.setBackground(null);
            }
        }
    }

    private static void updateFavoritesSidebarRowCount(Context ctx, LinearLayout drawerContent) {
        View row = drawerContent.findViewWithTag(TAG_FAVORITES_ROW);
        if (!(row instanceof ViewGroup)) {
            return;
        }
        int favCount = TabletWorkshopFavoritesStore.count(ctx.getApplicationContext());
        String favLabel = favCount > 0
            ? TabletUiHelper.tr(ctx, "已收藏 (" + favCount + ")", "已收藏 (" + favCount + ")", "Favorites (" + favCount + ")")
            : TabletUiHelper.tr(ctx, "已收藏", "已收藏", "Favorites");
        ViewGroup vg = (ViewGroup) row;
        // Child 0 is star glyph, Child 1 is label TextView
        if (vg.getChildCount() >= 2 && vg.getChildAt(1) instanceof TextView) {
            ((TextView) vg.getChildAt(1)).setText(favLabel);
        }
    }

    private static TextView findFirstTextView(View v) {
        if (v instanceof TextView) {
            return (TextView) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextView found = findFirstTextView(vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public static View buildSidebarRow(
        Context ctx,
        String label,
        int iconRes,
        boolean selected,
        View.OnClickListener listener
    ) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(ExtraSettingsUi.dp(ctx, 40));
        row.setPadding(
            ExtraSettingsUi.dp(ctx, 12),
            ExtraSettingsUi.dp(ctx, 8),
            ExtraSettingsUi.dp(ctx, 12),
            ExtraSettingsUi.dp(ctx, 8)
        );
        if (selected) {
            row.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
                0,
                0,
                ExtraSettingsUi.dp(ctx, 999)
            ));
        } else {
            ExtraSettingsUi.applyRipple(row);
        }

        int fg = selected ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_ON_SURFACE;
        if (iconRes != 0) {
            ImageView iv = new ImageView(ctx);
            iv.setImageResource(iconRes);
            iv.setImageTintList(ColorStateList.valueOf(fg));
            int s = ExtraSettingsUi.dp(ctx, 18);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(s, s);
            iLp.setMarginEnd(ExtraSettingsUi.dp(ctx, 10));
            row.addView(iv, iLp);
        }

        TextView tv = ExtraSettingsUi.text(ctx, label, 13.5f, fg, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (selected) {
            ImageView chk = new ImageView(ctx);
            chk.setImageResource(R.drawable.ic_check_circle_24);
            chk.setImageTintList(ColorStateList.valueOf(fg));
            int cs = ExtraSettingsUi.dp(ctx, 16);
            row.addView(chk, new LinearLayout.LayoutParams(cs, cs));
        }

        row.setOnClickListener(listener);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rLp.topMargin = ExtraSettingsUi.dp(ctx, 2);
        row.setLayoutParams(rLp);
        return row;
    }

    // --- Browsing History Mode ---

    public static void recordItemViewed(final SteamWorkshopActivity activity, final SteamWorkshopCatalog.Detail detail) {
        if (activity == null || detail == null || detail.getItem() == null) {
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        final SteamWorkshopCatalog.Item item = detail.getItem();
        syncDetailFavoriteButton(activity, item);
        TabletWorkshopCacheHelper.putDetail(detail);
        HISTORY_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                TabletWorkshopHistoryStore.record(appCtx, item);
                TabletWorkshopFavoritesStore.updateMetadata(appCtx, item);
                sHistoryDirty = true;
                sFavoritesDirty = true;
            }
        });
    }

    public static void openHistoryMode(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            h = new Holder(activity);
            HOLDERS.put(activity, h);
        }
        if (h.listMode == MODE_HISTORY && TabletWorkshopTabCacheHelper.isLocalListShown(activity)) {
            // 已停留在浏览记录：切换入口不再触发本地列表刷新
            if (!h.wideMode && activity.drawerOpen) {
                activity.tabletCloseDrawer();
            }
            if (h.currentScreen != 0) {
                activity.tabletShowScreen(0);
            }
            return;
        }
        TabletWorkshopTabCacheHelper.saveBrowseState(activity);
        TabletWorkshopTabCacheHelper.markLocalListShown(activity);
        h.showingHistory = true;
        h.listMode = MODE_HISTORY;
        if (!h.wideMode && activity.drawerOpen) {
            activity.tabletCloseDrawer();
        }
        // showScreen 内的 onScreenChanged 会按当前模式加载一次浏览记录
        activity.tabletShowScreen(0);
        activity.tabletRebuildDrawerContent();
    }

    public static void openFavoritesMode(SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            h = new Holder(activity);
            HOLDERS.put(activity, h);
        }
        if (h.listMode == MODE_FAVORITES && TabletWorkshopTabCacheHelper.isLocalListShown(activity)) {
            // 已停留在已收藏：切换入口不再触发本地列表刷新
            if (!h.wideMode && activity.drawerOpen) {
                activity.tabletCloseDrawer();
            }
            if (h.currentScreen != 0) {
                activity.tabletShowScreen(0);
            }
            return;
        }
        TabletWorkshopTabCacheHelper.saveBrowseState(activity);
        TabletWorkshopTabCacheHelper.markLocalListShown(activity);
        h.showingHistory = false;
        h.listMode = MODE_FAVORITES;
        if (!h.wideMode && activity.drawerOpen) {
            activity.tabletCloseDrawer();
        }
        // showScreen 内的 onScreenChanged 会按当前模式加载一次已收藏
        activity.tabletShowScreen(0);
        activity.tabletRebuildDrawerContent();
    }

    public static void refreshFavoritesList(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        HISTORY_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final List<SteamWorkshopCatalog.Item> items = TabletWorkshopFavoritesStore.loadAll(appCtx);
                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.destroyed || !isFavoritesMode(activity)) {
                            return;
                        }
                        activity.hasMoreResults = false;
                        activity.tabletReplaceSearchItems(items, true);
                        activity.tabletUpdateLoadMoreView();
                        syncHistoryTopBar(activity, false);
                    }
                });
            }
        });
    }

    public static void exitHistoryMode(SteamWorkshopActivity activity) {
        Holder h = HOLDERS.get(activity);
        if (h != null && (h.showingHistory || h.listMode != MODE_BROWSE)) {
            h.showingHistory = false;
            h.listMode = MODE_BROWSE;
            syncHistoryTopBar(activity, false);
        }
    }

    public static void exitHistoryAndReload(SteamWorkshopActivity activity) {
        // 返回「全部 MOD」：优先恢复上次加载的列表，不再自动联网刷新
        if (TabletWorkshopTabCacheHelper.tryRestoreCurrent(activity)) {
            return;
        }
        exitHistoryMode(activity);
        activity.tabletRebuildDrawerContent();
        String q = activity.currentQuery != null ? activity.currentQuery : "";
        activity.tabletRequestFirstPage(q, false);
    }

    public static void refreshHistoryList(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        HISTORY_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final List<SteamWorkshopCatalog.Item> items = TabletWorkshopHistoryStore.loadAll(appCtx);
                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.destroyed || !isHistoryMode(activity)) {
                            return;
                        }
                        activity.hasMoreResults = false;
                        activity.tabletReplaceSearchItems(items, true);
                        activity.tabletUpdateLoadMoreView();
                        syncHistoryTopBar(activity, true);
                    }
                });
            }
        });
    }

    private static void syncHistoryTopBar(final SteamWorkshopActivity activity, boolean historyActive) {
        if (activity == null || activity.workshopListTitle == null) {
            return;
        }
        if (historyActive) {
            activity.workshopListTitle.setText(TabletUiHelper.tr(activity, "浏览记录", "瀏覽記錄", "History"));
        } else if (isFavoritesMode(activity)) {
            activity.workshopListTitle.setText(TabletUiHelper.tr(activity, "已收藏的 MOD", "已收藏的 MOD", "Favorite Mods"));
        } else {
            activity.workshopListTitle.setText(TabletUiHelper.tr(
                activity,
                activity.showingSubscriptions ? "已订阅的 MOD" : "Steam 创意工坊",
                activity.showingSubscriptions ? "已訂閱的 MOD" : "Steam 創意工坊",
                activity.showingSubscriptions ? "Subscribed Mods" : "Steam Workshop"
            ));
        }

        if (!(activity.workshopListTitle.getParent() instanceof LinearLayout)) {
            return;
        }
        LinearLayout barRow = (LinearLayout) activity.workshopListTitle.getParent();
        View existing = barRow.findViewWithTag(TAG_CLEAR_HISTORY_BTN);
        if (!historyActive) {
            if (existing != null) {
                existing.setVisibility(View.GONE);
            }
            return;
        }
        if (existing != null) {
            existing.setVisibility(View.VISIBLE);
            return;
        }
        TextView clearBtn = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "清空", "清空", "Clear"),
            13f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        clearBtn.setTag(TAG_CLEAR_HISTORY_BTN);
        clearBtn.setPadding(
            ExtraSettingsUi.dp(activity, 12),
            ExtraSettingsUi.dp(activity, 6),
            ExtraSettingsUi.dp(activity, 12),
            ExtraSettingsUi.dp(activity, 6)
        );
        clearBtn.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
            ExtraSettingsUi.COLOR_PRIMARY,
            ExtraSettingsUi.dp(activity, 1),
            ExtraSettingsUi.dp(activity, 999)
        ));
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showClearHistoryConfirm(activity);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginEnd(ExtraSettingsUi.dp(activity, 8));
        // Place right after title so it stays cleanly accessible without hiding other icons
        int titleIdx = barRow.indexOfChild(activity.workshopListTitle);
        barRow.addView(clearBtn, Math.max(0, titleIdx + 1), lp);
    }

    private static void showClearHistoryConfirm(final SteamWorkshopActivity activity) {
        if (activity == null || activity.destroyed) {
            return;
        }
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "清空浏览记录", "清空瀏覽記錄", "Clear History"))
            .setMessage(TabletUiHelper.tr(
                activity,
                "仅清除本地浏览记录，不影响已安装模组、Steam 订阅或搜索关键词记录。",
                "僅清除本機瀏覽記錄，不影響已安裝模組、Steam 訂閱或搜尋關鍵字記錄。",
                "This only clears local browsing history. Installed mods, subscriptions, and search keywords are not affected."
            ))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(activity, "清空", "清空", "Clear"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    HISTORY_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            TabletWorkshopHistoryStore.clear(activity.getApplicationContext());
                            MAIN_HANDLER.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!activity.destroyed) {
                                        refreshHistoryList(activity);
                                        activity.tabletShowToast(TabletUiHelper.tr(
                                            activity,
                                            "已清空浏览记录",
                                            "已清空瀏覽記錄",
                                            "Browsing history cleared"
                                        ));
                                    }
                                }
                            });
                        }
                    });
                }
            })
            .show();
    }
}
