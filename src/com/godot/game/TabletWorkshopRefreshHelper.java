package com.godot.game;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;

/**
 * 创意工坊列表刷新组合方案：
 * 1) 顶栏刷新按钮（主入口，同时刷新远端列表与本地工坊库）；
 * 2) 列表下拉刷新（在列表滚动到顶部时下拉触发）；
 * 3) 列表为空/加载失败时居中显示「重新加载」入口。
 * 刷新反馈统一为内容区居中的圆形转圈 + 文案，不再移动整页或在顶部弹胶囊。
 */
public final class TabletWorkshopRefreshHelper {
    private TabletWorkshopRefreshHelper() {
    }

    public static void styleRefreshButton(final SteamWorkshopActivity activity, final MaterialButton button) {
        if (activity == null || button == null) {
            return;
        }
        button.setContentDescription(TabletUiHelper.tr(
            activity,
            "刷新创意工坊列表",
            "重新整理創意工坊列表",
            "Refresh workshop list"
        ));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    activity.tabletRefreshWorkshopList();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public static View wrapListScreen(SteamWorkshopActivity activity, View screen) {
        if (activity == null || screen == null || screen instanceof PullRefreshLayout) {
            return screen;
        }
        PullRefreshLayout container = new PullRefreshLayout(activity);
        container.attach(activity, screen);
        return container;
    }

    public static final class PullRefreshLayout extends FrameLayout {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final int touchSlop;
        private final int maxPullPx;
        private final int triggerPx;

        private SteamWorkshopActivity activity;
        private View screen;
        private RecyclerView recyclerView;
        private LinearLayout refreshOverlay;
        private ProgressBar refreshSpinner;
        private TextView refreshLabel;
        private LinearLayout reloadBox;
        private TextView reloadTitle;
        private TextView reloadButton;

        private boolean lastLoadingState;
        private boolean refreshing;
        private boolean sawLoading;
        private long refreshStartedAt;
        private boolean trackingTouch;
        private boolean dragging;
        private float downX;
        private float downY;
        private float pullOffset;

        private final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                tick();
                handler.postDelayed(this, 180L);
            }
        };

        public PullRefreshLayout(Context context) {
            super(context);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            maxPullPx = ExtraSettingsUi.dp(context, 132);
            triggerPx = ExtraSettingsUi.dp(context, 62);
            setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);
        }

        void attach(SteamWorkshopActivity activity, View listScreen) {
            this.activity = activity;
            this.screen = listScreen;
            addView(listScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            recyclerView = findRecyclerView(listScreen);
            buildOverlays();
            try {
                lastLoadingState = activity.tabletIsWorkshopListLoading();
            } catch (Throwable ignored) {
                lastLoadingState = false;
            }
        }

        private void buildOverlays() {
            Context context = getContext();
            // 居中加载反馈：圆形转圈 + 文案（覆盖在列表内容区中央，不占顶栏/不移动页面）
            refreshOverlay = new LinearLayout(context);
            refreshOverlay.setOrientation(LinearLayout.VERTICAL);
            refreshOverlay.setGravity(Gravity.CENTER_HORIZONTAL);
            refreshOverlay.setClickable(false);
            refreshOverlay.setFocusable(false);
            refreshSpinner = new ProgressBar(context);
            refreshSpinner.setIndeterminate(true);
            try {
                refreshSpinner.setIndeterminateTintList(ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY));
            } catch (Throwable ignored) {
            }
            int spinnerSize = ExtraSettingsUi.dp(context, 42);
            refreshOverlay.addView(refreshSpinner, new LinearLayout.LayoutParams(spinnerSize, spinnerSize));
            refreshLabel = ExtraSettingsUi.text(
                context,
                TabletUiHelper.tr(context, "正在刷新…", "正在重新整理…", "Refreshing…"),
                13f,
                ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
                0
            );
            refreshLabel.setSingleLine(true);
            refreshLabel.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            labelLp.topMargin = ExtraSettingsUi.dp(context, 10);
            refreshOverlay.addView(refreshLabel, labelLp);
            refreshOverlay.setVisibility(View.GONE);
            FrameLayout.LayoutParams overlayLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            );
            addView(refreshOverlay, overlayLp);

            // 空态/错误态重载卡片
            reloadBox = new LinearLayout(context);
            reloadBox.setOrientation(LinearLayout.VERTICAL);
            reloadBox.setGravity(Gravity.CENTER);
            int cardPad = ExtraSettingsUi.dp(context, 22);
            reloadBox.setPadding(cardPad, cardPad, cardPad, cardPad);
            reloadBox.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
                ExtraSettingsUi.COLOR_OUTLINE,
                ExtraSettingsUi.dp(context, 1),
                ExtraSettingsUi.dp(context, 18)
            ));
            reloadBox.setClickable(true);
            reloadTitle = ExtraSettingsUi.text(
                context,
                TabletUiHelper.tr(context, "暂无内容", "暫無內容", "Nothing here"),
                13f,
                ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
                0
            );
            reloadTitle.setGravity(Gravity.CENTER);
            reloadBox.addView(reloadTitle);
            reloadButton = new TextView(context);
            reloadButton.setText(TabletUiHelper.tr(context, "重新加载", "重新載入", "Reload"));
            reloadButton.setTextSize(14f);
            reloadButton.setGravity(Gravity.CENTER);
            reloadButton.setTextColor(ExtraSettingsUi.COLOR_ON_PRIMARY);
            int btnHPad = ExtraSettingsUi.dp(context, 22);
            int btnVPad = ExtraSettingsUi.dp(context, 10);
            reloadButton.setPadding(btnHPad, btnVPad, btnHPad, btnVPad);
            reloadButton.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_PRIMARY,
                0,
                0,
                ExtraSettingsUi.dp(context, 999)
            ));
            reloadButton.setClickable(true);
            reloadButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startRefresh();
                }
            });
            LinearLayout.LayoutParams rbtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rbtnLp.topMargin = ExtraSettingsUi.dp(context, 12);
            reloadBox.addView(reloadButton, rbtnLp);
            reloadBox.setVisibility(View.GONE);
            FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            );
            addView(reloadBox, boxLp);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }

        @Override
        protected void onDetachedFromWindow() {
            handler.removeCallbacks(ticker);
            super.onDetachedFromWindow();
        }

        private boolean isScreenVisible() {
            return screen != null && screen.getVisibility() == View.VISIBLE;
        }

        private boolean isLoading() {
            if (activity == null) {
                return false;
            }
            try {
                return activity.tabletIsWorkshopListLoading();
            } catch (Throwable ignored) {
                return false;
            }
        }

        private void startRefresh() {
            if (refreshing || activity == null) {
                return;
            }
            refreshing = true;
            sawLoading = false;
            refreshStartedAt = SystemClock.uptimeMillis();
            showRefreshOverlay(1f, TabletUiHelper.tr(getContext(), "正在刷新…", "正在重新整理…", "Refreshing…"));
            try {
                activity.tabletRefreshWorkshopList();
            } catch (Throwable ignored) {
            }
        }

        private void finishRefresh() {
            refreshing = false;
            sawLoading = false;
            hideRefreshOverlay();
            updateReloadOverlay();
        }

        private void tick() {
            if (activity == null || activity.destroyed) {
                return;
            }
            boolean loading = isLoading();
            if (refreshing) {
                if (loading) {
                    sawLoading = true;
                }
                long elapsed = SystemClock.uptimeMillis() - refreshStartedAt;
                if (!loading && (sawLoading || elapsed > 650L)) {
                    finishRefresh();
                }
            } else if (loading && !lastLoadingState && isScreenVisible()) {
                // 顶栏刷新按钮触发：加载态从 false -> true 时显示居中加载反馈
                refreshing = true;
                sawLoading = true;
                refreshStartedAt = SystemClock.uptimeMillis();
                showRefreshOverlay(1f, TabletUiHelper.tr(getContext(), "正在刷新…", "正在重新整理…", "Refreshing…"));
            }
            lastLoadingState = loading;
            updateReloadOverlay();
        }

        private void updateReloadOverlay() {
            if (reloadBox == null) {
                return;
            }
            boolean empty = true;
            if (recyclerView != null) {
                RecyclerView.Adapter<?> adapter = recyclerView.getAdapter();
                empty = adapter == null || adapter.getItemCount() <= 0;
            }
            boolean show = isScreenVisible()
                && empty
                && !refreshing
                && !isLoading()
                && (refreshOverlay == null || refreshOverlay.getVisibility() != View.VISIBLE);
            int target = show ? View.VISIBLE : View.GONE;
            if (reloadBox.getVisibility() != target) {
                reloadBox.setVisibility(target);
            }
        }

        private void showRefreshOverlay(float alpha, String text) {
            if (refreshOverlay == null) {
                return;
            }
            if (text != null && refreshLabel != null) {
                refreshLabel.setText(text);
            }
            refreshOverlay.setVisibility(View.VISIBLE);
            refreshOverlay.setAlpha(alpha);
            setNativeProgressAlpha(0f);
            if (reloadBox != null) {
                reloadBox.setVisibility(View.GONE);
            }
        }

        private void hideRefreshOverlay() {
            if (refreshOverlay != null) {
                refreshOverlay.setVisibility(View.GONE);
                refreshOverlay.setAlpha(1f);
            }
            setNativeProgressAlpha(1f);
        }

        /** 隐藏列表页自带的顶部小转圈，避免与居中转圈同时出现。 */
        private void setNativeProgressAlpha(float alpha) {
            if (screen != null) {
                applyProgressAlpha(screen, alpha);
            }
        }

        private static void applyProgressAlpha(View view, float alpha) {
            if (view instanceof ProgressBar) {
                view.setAlpha(alpha);
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    applyProgressAlpha(group.getChildAt(i), alpha);
                }
            }
        }

        private Rect recyclerRect() {
            Rect rect = new Rect();
            if (recyclerView == null || !recyclerView.getGlobalVisibleRect(rect)) {
                return null;
            }
            return rect;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (screen == null || recyclerView == null || activity == null || activity.destroyed) {
                return super.onInterceptTouchEvent(ev);
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                trackingTouch = false;
                dragging = false;
                downX = ev.getX();
                downY = ev.getY();
                if (!refreshing && isScreenVisible()) {
                    Rect rect = recyclerRect();
                    if (rect != null && rect.contains((int) ev.getRawX(), (int) ev.getRawY())) {
                        trackingTouch = true;
                    }
                }
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE && trackingTouch && !dragging && !refreshing) {
                float dy = ev.getY() - downY;
                float dx = ev.getX() - downX;
                if (dy > touchSlop && dy > Math.abs(dx) && !recyclerView.canScrollVertically(-1)) {
                    dragging = true;
                    pullOffset = 0f;
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                trackingTouch = false;
                dragging = false;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (!dragging || screen == null) {
                return super.onTouchEvent(ev);
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_MOVE) {
                float dy = ev.getY() - downY;
                float rawOffset = (dy - touchSlop) * 0.5f;
                if (rawOffset < 0f) {
                    rawOffset = 0f;
                }
                if (rawOffset > maxPullPx) {
                    rawOffset = maxPullPx;
                }
                pullOffset = rawOffset;
                Context context = getContext();
                if (pullOffset > ExtraSettingsUi.dp(context, 6)) {
                    boolean armed = pullOffset >= triggerPx;
                    float alpha = Math.max(0.55f, Math.min(1f, pullOffset / (float) triggerPx));
                    String text = armed
                        ? TabletUiHelper.tr(context, "松开刷新", "放開重新整理", "Release to refresh")
                        : TabletUiHelper.tr(context, "下拉刷新", "下拉重新整理", "Pull to refresh");
                    showRefreshOverlay(alpha, text);
                } else if (!refreshing) {
                    hideRefreshOverlay();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                boolean trigger = pullOffset >= triggerPx;
                dragging = false;
                trackingTouch = false;
                pullOffset = 0f;
                if (trigger) {
                    startRefresh();
                } else {
                    hideRefreshOverlay();
                    updateReloadOverlay();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                trackingTouch = false;
                pullOffset = 0f;
                if (!refreshing) {
                    hideRefreshOverlay();
                    updateReloadOverlay();
                }
                return true;
            }
            return true;
        }

        private static RecyclerView findRecyclerView(View view) {
            if (view instanceof RecyclerView) {
                return (RecyclerView) view;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    RecyclerView found = findRecyclerView(group.getChildAt(i));
                    if (found != null) {
                        return found;
                    }
                }
            }
            return null;
        }
    }
}
