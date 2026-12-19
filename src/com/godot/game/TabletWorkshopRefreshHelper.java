package com.godot.game;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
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
            "刷新创意工坊",
            "重新整理創意工坊",
            "Refresh workshop"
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
        private final int refreshingOffsetPx;

        private SteamWorkshopActivity activity;
        private View screen;
        private RecyclerView recyclerView;
        private LinearLayout refreshPill;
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
            refreshingOffsetPx = ExtraSettingsUi.dp(context, 48);
            setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);
            setClipChildren(false);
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
            // 顶部刷新提示胶囊（下拉过程中/刷新中显示）
            refreshPill = new LinearLayout(context);
            refreshPill.setOrientation(LinearLayout.HORIZONTAL);
            refreshPill.setGravity(Gravity.CENTER_VERTICAL);
            int pillHPad = ExtraSettingsUi.dp(context, 14);
            int pillVPad = ExtraSettingsUi.dp(context, 7);
            refreshPill.setPadding(pillHPad, pillVPad, pillHPad, pillVPad);
            refreshPill.setBackground(TabletUiHelper.makeRoundedBg(
                ExtraSettingsUi.COLOR_SURFACE_VARIANT,
                ExtraSettingsUi.COLOR_OUTLINE,
                ExtraSettingsUi.dp(context, 1),
                ExtraSettingsUi.dp(context, 999)
            ));
            refreshSpinner = new ProgressBar(context);
            refreshSpinner.setIndeterminate(true);
            int spinnerSize = ExtraSettingsUi.dp(context, 18);
            refreshPill.addView(refreshSpinner, new LinearLayout.LayoutParams(spinnerSize, spinnerSize));
            refreshLabel = TextView.class.cast(ExtraSettingsUi.text(
                context,
                TabletUiHelper.tr(context, "正在刷新…", "正在重新整理…", "Refreshing…"),
                12.5f,
                ExtraSettingsUi.COLOR_ON_SURFACE,
                0
            ));
            refreshLabel.setSingleLine(true);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            labelLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
            refreshPill.addView(refreshLabel, labelLp);
            refreshPill.setVisibility(View.GONE);
            FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
            );
            pillLp.topMargin = ExtraSettingsUi.dp(context, 8);
            addView(refreshPill, pillLp);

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
            reloadTitle = TextView.class.cast(ExtraSettingsUi.text(
                context,
                TabletUiHelper.tr(context, "暂无内容", "暫無內容", "Nothing here"),
                13f,
                ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
                0
            ));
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

        private Runnable pendingTickerStart;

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
            showRefreshPill(true);
            animateScreenOffset(refreshingOffsetPx);
            try {
                activity.tabletRefreshWorkshopList();
            } catch (Throwable ignored) {
            }
        }

        private void finishRefresh() {
            refreshing = false;
            sawLoading = false;
            showRefreshPill(false);
            if (!dragging) {
                animateScreenOffset(0);
            }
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
                // 顶栏刷新按钮触发：加载态从 false -> true 时同步显示胶囊
                refreshing = true;
                sawLoading = true;
                refreshStartedAt = SystemClock.uptimeMillis();
                showRefreshPill(true);
                animateScreenOffset(refreshingOffsetPx);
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
            boolean show = isScreenVisible() && empty && !refreshing && !isLoading();
            int target = show ? View.VISIBLE : View.GONE;
            if (reloadBox.getVisibility() != target) {
                reloadBox.setVisibility(target);
            }
        }

        private void showRefreshPill(boolean show) {
            if (refreshPill == null) {
                return;
            }
            if (show) {
                refreshPill.setVisibility(View.VISIBLE);
                refreshPill.setAlpha(1f);
            } else {
                refreshPill.setVisibility(View.GONE);
            }
        }

        private void animateScreenOffset(int offsetPx) {
            if (screen == null) {
                return;
            }
            screen.animate().cancel();
            screen.animate().translationY(offsetPx).setDuration(160L).start();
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
                    if (screen.animate() != null) {
                        screen.animate().cancel();
                    }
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
                screen.setTranslationY(pullOffset);
                if (pullOffset > 1f && refreshPill != null) {
                    refreshPill.setVisibility(View.VISIBLE);
                    float alpha = Math.min(1f, pullOffset / (float) triggerPx);
                    refreshPill.setAlpha(alpha);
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
                    showRefreshPill(false);
                    animateScreenOffset(0);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                trackingTouch = false;
                pullOffset = 0f;
                if (!refreshing) {
                    showRefreshPill(false);
                    animateScreenOffset(0);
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
