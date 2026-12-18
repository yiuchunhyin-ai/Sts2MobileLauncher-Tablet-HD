package com.godot.game;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.navigationrail.NavigationRailView;
import java.util.WeakHashMap;

/**
 * Left-rail background Workshop download status pill & Mods-page live refresh bridge
 * for GameSettingsActivity.
 */
public final class TabletRailDownloadWidget {
    private static final String TAG_RAIL_WIDGET = "tablet_ws_rail_widget";
    private static final long MODS_REFRESH_DEBOUNCE_MS = 400L;

    private static final WeakHashMap<GameSettingsActivity, Holder> HOLDERS = new WeakHashMap<>();
    private static volatile boolean openModsOnNextResume = false;

    private TabletRailDownloadWidget() {
    }

    public static void requestOpenModsOnResume() {
        openModsOnNextResume = true;
    }

    public static void onResume(GameSettingsActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (openModsOnNextResume) {
            openModsOnNextResume = false;
            activity.tabletOpenModsTab();
        }
        Holder h = HOLDERS.get(activity);
        if (h == null) {
            h = new Holder(activity);
            HOLDERS.put(activity, h);
        }
        h.bind();
        TabletWorkshopDownloadManager.getInstance(activity).noteResumedActivity(activity);
    }

    public static void onPause(GameSettingsActivity activity) {
        if (activity == null) {
            return;
        }
        Holder h = HOLDERS.get(activity);
        if (h != null) {
            h.unbind();
        }
    }

    private static final class Holder implements TabletWorkshopDownloadManager.DownloadObserver {
        final GameSettingsActivity activity;
        final TabletWorkshopDownloadManager manager;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        boolean bound = false;

        LinearLayout pillView;
        ProgressBar spinner;
        TextView labelView;
        TextView subView;

        final Runnable refreshModsRunnable = new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing()
                    && !activity.isDestroyed()
                    && activity.currentTabId == R.id.nav_mods) {
                    activity.refreshCurrentScreen();
                }
            }
        };

        Holder(GameSettingsActivity activity) {
            this.activity = activity;
            this.manager = TabletWorkshopDownloadManager.getInstance(activity);
        }

        void bind() {
            if (!bound) {
                bound = true;
                manager.addObserver(this);
            } else {
                updateUi(manager.getSnapshot());
            }
        }

        void unbind() {
            if (bound) {
                bound = false;
                manager.removeObserver(this);
            }
            mainHandler.removeCallbacks(refreshModsRunnable);
        }

        @Override
        public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
            updateUi(snapshot);
        }

        @Override
        public void onModImported(String publishedFileId, String importedName, String fileNotice) {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            if (activity.currentTabId == R.id.nav_mods) {
                mainHandler.removeCallbacks(refreshModsRunnable);
                mainHandler.postDelayed(refreshModsRunnable, MODS_REFRESH_DEBOUNCE_MS);
            }
            Toast.makeText(
                activity,
                TabletUiHelper.tr(
                    activity,
                    "工坊已导入：" + importedName,
                    "工坊已匯入：" + importedName,
                    "Workshop imported: " + importedName
                ),
                Toast.LENGTH_SHORT
            ).show();
        }

        @Override
        public void onDownloadMessage(String message) {
        }

        private void updateUi(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            if (snap == null || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            NavigationRailView rail = activity.navigationRailView;
            if (rail == null) {
                return;
            }
            updateMenuBadge(rail, snap);
            ensureBottomPill(rail);
            if (pillView == null) {
                return;
            }
            int count = snap.badgeCount();
            if (count <= 0) {
                pillView.setVisibility(View.GONE);
                return;
            }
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
                labelView.setText(snap.overallPercent > 0 ? (snap.overallPercent + "%") : ("↓ " + count));
                subView.setText(TabletUiHelper.tr(
                    activity,
                    (snap.activeCount + snap.queuedCount) + " 项下载",
                    (snap.activeCount + snap.queuedCount) + " 項下載",
                    (snap.activeCount + snap.queuedCount) + " active"
                ));
            } else {
                labelView.setText("! " + snap.attentionCount());
                subView.setText(TabletUiHelper.tr(activity, "待处理", "待處理", "Pending"));
            }
            labelView.setTextColor(textColor);
            subView.setTextColor(textColor);
        }

        private void updateMenuBadge(NavigationRailView rail, TabletWorkshopDownloadManager.ManagerSnapshot snap) {
            Menu menu = rail.getMenu();
            if (menu == null) {
                return;
            }
            int workshopMenuId = 0;
            for (int i = 0; i < menu.size(); i++) {
                MenuItem mi = menu.getItem(i);
                if (mi != null && mi.getOrder() == 3) {
                    workshopMenuId = mi.getItemId();
                    break;
                }
            }
            if (workshopMenuId == 0) {
                return;
            }
            int count = snap.badgeCount();
            if (count <= 0) {
                rail.removeBadge(workshopMenuId);
                return;
            }
            BadgeDrawable badge = rail.getOrCreateBadge(workshopMenuId);
            if (badge != null) {
                badge.setVisible(true);
                badge.setNumber(count);
                badge.setBackgroundColor(snap.attentionCount() > 0 ? ExtraSettingsUi.COLOR_ERROR : ExtraSettingsUi.COLOR_PRIMARY);
                badge.setBadgeTextColor(snap.attentionCount() > 0 ? Color.WHITE : ExtraSettingsUi.COLOR_ON_PRIMARY);
            }
        }

        private void ensureBottomPill(NavigationRailView rail) {
            if (pillView != null && pillView.getParent() == rail) {
                return;
            }
            View existing = rail.findViewWithTag(TAG_RAIL_WIDGET);
            if (existing instanceof LinearLayout) {
                pillView = (LinearLayout) existing;
                spinner = pillView.findViewWithTag("ws_rail_spin");
                labelView = pillView.findViewWithTag("ws_rail_lbl");
                subView = pillView.findViewWithTag("ws_rail_sub");
                return;
            }
            pillView = ExtraSettingsUi.vertical(activity);
            pillView.setTag(TAG_RAIL_WIDGET);
            pillView.setGravity(Gravity.CENTER_HORIZONTAL);
            pillView.setPadding(
                ExtraSettingsUi.dp(activity, 6),
                ExtraSettingsUi.dp(activity, 8),
                ExtraSettingsUi.dp(activity, 6),
                ExtraSettingsUi.dp(activity, 8)
            );
            pillView.setClickable(true);
            pillView.setFocusable(true);
            pillView.setOnClickListener(v -> activity.tabletOpenWorkshopDownloads());

            spinner = new ProgressBar(activity);
            spinner.setTag("ws_rail_spin");
            spinner.setIndeterminate(true);
            int sPx = ExtraSettingsUi.dp(activity, 18);
            LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(sPx, sPx);
            spLp.bottomMargin = ExtraSettingsUi.dp(activity, 3);
            pillView.addView(spinner, spLp);

            labelView = ExtraSettingsUi.text(activity, "", 11.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.BOLD);
            labelView.setTag("ws_rail_lbl");
            labelView.setGravity(Gravity.CENTER);
            labelView.setSingleLine(true);
            pillView.addView(labelView);

            subView = ExtraSettingsUi.text(activity, "", 9.5f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.NORMAL);
            subView.setTag("ws_rail_sub");
            subView.setGravity(Gravity.CENTER);
            subView.setSingleLine(true);
            pillView.addView(subView);

            pillView.setVisibility(View.GONE);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ExtraSettingsUi.dp(activity, 74),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
            );
            lp.bottomMargin = ExtraSettingsUi.dp(activity, 10);
            rail.addView(pillView, lp);
        }
    }
}
