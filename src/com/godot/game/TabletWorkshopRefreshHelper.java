package com.godot.game;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;

/**
 * 创意工坊列表刷新组合方案：
 * 1) 顶栏刷新按钮（固定不动，同时刷新远端列表与本地工坊库）；
 * 2) 下拉刷新（筛选栏 + 列表整体跟手位移，顶栏固定，顶栏下方露出指示器：
 *    下拉刷新 -> 松开刷新 -> 正在刷新转圈 -> 回弹）；
 * 3) 刷新期间保留旧列表内容，直到新数据返回再整体替换，避免列表闪空；
 * 4) 列表为空/加载失败时居中显示「重新加载」入口。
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
        private final int holdPx;

        private SteamWorkshopActivity activity;
        private View screen;
        private RecyclerView recyclerView;
        private PullIndicatorView indicatorView;
        private LinearLayout reloadBox;
        private TextView reloadButton;

        private boolean lastLoadingState;
        private boolean refreshing;
        private boolean sawLoading;
        private long refreshStartedAt;
        private boolean trackingTouch;
        private boolean dragging;
        private float downX;
        private float downY;
        private float pullDistance;
        private boolean indicatorVisible = true;
        private ValueAnimator pullAnimator;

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
            maxPullPx = ExtraSettingsUi.dp(context, 128);
            triggerPx = ExtraSettingsUi.dp(context, 64);
            holdPx = ExtraSettingsUi.dp(context, 60);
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
            indicatorView = new PullIndicatorView(getContext());
            addView(indicatorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            buildReloadBox();
            try {
                lastLoadingState = activity.tabletIsWorkshopListLoading();
            } catch (Throwable ignored) {
                lastLoadingState = false;
            }
        }

        private void buildReloadBox() {
            Context context = getContext();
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
            TextView reloadTitle = ExtraSettingsUi.text(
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
            cancelPullAnimator();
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

        private int appBarBottom() {
            if (screen instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) screen;
                if (group.getChildCount() > 0) {
                    View bar = group.getChildAt(0);
                    if (bar.getHeight() > 0) {
                        return bar.getBottom();
                    }
                }
            }
            return 0;
        }

        /** 筛选栏 + 进度区 + 列表整体跟手位移，顶栏（index 0）保持固定。 */
        private void applyPullDistance(float distance) {
            pullDistance = distance;
            if (screen instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) screen;
                for (int i = 1; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getTranslationY() != distance) {
                        child.setTranslationY(distance);
                    }
                }
            }
            updateIndicator();
        }

        private void updateIndicator() {
            if (indicatorView == null) {
                return;
            }
            Context context = getContext();
            String label;
            if (refreshing) {
                label = TabletUiHelper.tr(context, "正在刷新…", "正在重新整理…", "Refreshing…");
            } else if (pullDistance >= triggerPx) {
                label = TabletUiHelper.tr(context, "松开刷新", "放開重新整理", "Release to refresh");
            } else {
                label = TabletUiHelper.tr(context, "下拉刷新", "下拉重新整理", "Pull to refresh");
            }
            float progress = triggerPx > 0 ? Math.min(1f, Math.max(0f, pullDistance / (float) triggerPx)) : 0f;
            indicatorView.setState(
                appBarBottom(),
                pullDistance,
                progress,
                pullDistance >= triggerPx,
                refreshing,
                label,
                indicatorVisible
            );
        }

        private void cancelPullAnimator() {
            if (pullAnimator != null) {
                ValueAnimator animator = pullAnimator;
                pullAnimator = null;
                animator.removeAllUpdateListeners();
                animator.removeAllListeners();
                animator.cancel();
            }
        }

        private void animatePullTo(final float target, long duration, final Runnable onEnd) {
            cancelPullAnimator();
            final float start = pullDistance;
            if (Math.abs(target - start) < 0.5f) {
                applyPullDistance(target);
                if (onEnd != null) {
                    onEnd.run();
                }
                return;
            }
            ValueAnimator animator = ValueAnimator.ofFloat(start, target);
            animator.setDuration(duration);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    applyPullDistance((Float) animation.getAnimatedValue());
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (pullAnimator == animation) {
                        pullAnimator = null;
                    }
                    applyPullDistance(target);
                    if (onEnd != null) {
                        onEnd.run();
                    }
                }
            });
            pullAnimator = animator;
            animator.start();
        }

        private void startRefresh() {
            if (refreshing || activity == null) {
                return;
            }
            cancelPullAnimator();
            refreshing = true;
            sawLoading = false;
            refreshStartedAt = SystemClock.uptimeMillis();
            indicatorVisible = true;
            setNativeProgressAlpha(0f);
            updateReloadOverlay();
            updateIndicator();
            animatePullTo(holdPx, 180L, null);
            try {
                activity.tabletRefreshWorkshopList();
            } catch (Throwable ignored) {
            }
        }

        private void finishRefresh() {
            refreshing = false;
            sawLoading = false;
            indicatorVisible = false;
            updateIndicator();
            if (reloadBox != null) {
                reloadBox.setVisibility(View.GONE);
            }
            animatePullTo(0f, 200L, new Runnable() {
                @Override
                public void run() {
                    indicatorVisible = true;
                    updateIndicator();
                    setNativeProgressAlpha(1f);
                    updateReloadOverlay();
                }
            });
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
                // 顶栏刷新按钮触发：加载态从 false -> true 时播放同样的下拉刷新动画
                cancelPullAnimator();
                refreshing = true;
                sawLoading = true;
                refreshStartedAt = SystemClock.uptimeMillis();
                indicatorVisible = true;
                setNativeProgressAlpha(0f);
                updateReloadOverlay();
                updateIndicator();
                animatePullTo(holdPx, 180L, null);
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
                && !dragging
                && !isLoading()
                && pullDistance <= 1f;
            int target = show ? View.VISIBLE : View.GONE;
            if (reloadBox.getVisibility() != target) {
                reloadBox.setVisibility(target);
            }
        }

        /** 隐藏列表页自带的顶部小转圈，避免与下拉刷新指示器同时出现。 */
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
                if (!refreshing && !isLoading() && isScreenVisible() && pullDistance <= 1f) {
                    // 顶栏固定不参与下拉；顶栏以下（筛选栏 / 列表）且列表位于顶部时允许下拉
                    if (ev.getY() >= appBarBottom() && !recyclerView.canScrollVertically(-1)) {
                        trackingTouch = true;
                    }
                }
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE && trackingTouch && !dragging && !refreshing && !isLoading()) {
                float dy = ev.getY() - downY;
                float dx = ev.getX() - downX;
                if (dy > touchSlop && dy > Math.abs(dx) && !recyclerView.canScrollVertically(-1)) {
                    dragging = true;
                    cancelPullAnimator();
                    indicatorVisible = true;
                    pullDistance = 0f;
                    applyPullDistance(0f);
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
                float rawOffset = (dy - touchSlop) * 0.55f;
                if (rawOffset < 0f) {
                    rawOffset = 0f;
                }
                if (rawOffset > maxPullPx) {
                    rawOffset = maxPullPx;
                }
                applyPullDistance(rawOffset);
                updateReloadOverlay();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                boolean trigger = pullDistance >= triggerPx;
                dragging = false;
                trackingTouch = false;
                if (trigger) {
                    startRefresh();
                } else {
                    animatePullTo(0f, 180L, new Runnable() {
                        @Override
                        public void run() {
                            updateReloadOverlay();
                        }
                    });
                }
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                trackingTouch = false;
                if (!refreshing) {
                    animatePullTo(0f, 180L, new Runnable() {
                        @Override
                        public void run() {
                            updateReloadOverlay();
                        }
                    });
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

    /** 顶栏下方露出的下拉刷新指示器：圆形箭头（随进度旋转）+ 文案 / 刷新中转圈。 */
    static final class PullIndicatorView extends View {
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private final float density;
        private final int iconSizePx;

        private int topInset;
        private float pullDistance;
        private float progress;
        private boolean armed;
        private boolean refreshing;
        private String label = "";
        private boolean drawContent = true;
        private float spinDeg;

        PullIndicatorView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            iconSizePx = ExtraSettingsUi.dp(context, 24);
            setClickable(false);
            setFocusable(false);
            setWillNotDraw(false);
            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(dp(2.4f));
            arcPaint.setColor(ExtraSettingsUi.COLOR_PRIMARY);
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(dp(1.6f));
            trackPaint.setColor(TabletThemeManager.withAlpha(ExtraSettingsUi.COLOR_OUTLINE, 80));
            textPaint.setTextSize(sp(13f));
            textPaint.setColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        }

        private float dp(float value) {
            return value * density;
        }

        private float sp(float value) {
            return value * getResources().getDisplayMetrics().scaledDensity;
        }

        void setState(
            int topInset,
            float pullDistance,
            float progress,
            boolean armed,
            boolean refreshing,
            String label,
            boolean drawContent
        ) {
            this.topInset = topInset;
            this.pullDistance = pullDistance;
            this.progress = progress;
            this.armed = armed;
            this.refreshing = refreshing;
            this.label = label != null ? label : "";
            this.drawContent = drawContent;
            if (refreshing && drawContent) {
                postInvalidateOnAnimation();
            } else {
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!drawContent || pullDistance <= 1f || label == null) {
                return;
            }
            float top = topInset;
            float gap = pullDistance;
            float fade = Math.min(1f, gap / dp(22f));
            int alpha = Math.max(0, Math.min(255, (int) (255f * fade)));
            if (alpha <= 0) {
                return;
            }
            canvas.save();
            canvas.clipRect(0f, top, getWidth(), top + gap);

            float cx = getWidth() / 2f;
            float cy = top + gap / 2f;
            float radius = iconSizePx / 2f;
            float textWidth = textPaint.measureText(label);
            float spacing = dp(10f);
            float totalWidth = iconSizePx + spacing + textWidth;
            float startX = cx - totalWidth / 2f;
            float iconCx = startX + radius;
            float iconCy = cy;

            arcPaint.setAlpha(alpha);
            trackPaint.setAlpha(alpha);
            textPaint.setAlpha(alpha);

            if (refreshing) {
                arcRect.set(iconCx - radius, iconCy - radius, iconCx + radius, iconCy + radius);
                canvas.drawArc(arcRect, spinDeg, 285f, false, arcPaint);
                spinDeg = (spinDeg + 11f) % 360f;
                postInvalidateOnAnimation();
            } else {
                // 背景圆环
                canvas.drawCircle(iconCx, iconCy, radius, trackPaint);
                // 进度圆环 + 箭头，随下拉进度旋转 0 -> 180°
                canvas.save();
                canvas.rotate(progress * 180f, iconCx, iconCy);
                float ringRadius = radius - dp(1.2f);
                arcRect.set(iconCx - ringRadius, iconCy - ringRadius, iconCx + ringRadius, iconCy + ringRadius);
                canvas.drawArc(arcRect, -90f, 270f, false, arcPaint);
                float tipX = iconCx - ringRadius;
                float tipY = iconCy;
                float arm = dp(3.4f);
                canvas.drawLine(tipX, tipY, tipX - arm, tipY - arm, arcPaint);
                canvas.drawLine(tipX, tipY, tipX + arm, tipY - arm, arcPaint);
                canvas.restore();
            }

            float baseline = iconCy - (textPaint.descent() + textPaint.ascent()) / 2f;
            canvas.drawText(label, startX + iconSizePx + spacing, baseline, textPaint);
            canvas.restore();
        }
    }
}
