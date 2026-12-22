package com.godot.game;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/**
 * 统一页面切换过渡动效引擎（v1.5.0 · 方案 B）：
 * - 全部 6 个一级模块互切（游戏=1、模组=2、工坊=3、版本=4、诊断=5、更多=6）完全一致：±96dp + fade 320ms；
 * - 修正真实导航 ID 映射：R.id.nav_settings=诊断(5)、R.id.nav_about=更多(6)；
 * - 跨 Activity 接力时同步预设初始位移/透明度（防旧页闪帧），并在 postOnAnimation 首帧起播，消除与同窗口切换的节奏差异；
 * - 纯 ViewPropertyAnimator + withLayer() 硬件合成，连点自动 cancel 防残留。
 */
public final class TabletPageTransition {
    private static final String PREFS = "tablet_display_prefs";
    private static final String KEY_ENABLED = "page_transition_enabled";

    private static final long TAB_DURATION_MS = 220L;
    private static final long SUB_FORWARD_MS = 240L;
    private static final long SUB_BACK_MS = 220L;
    private static final long FILTER_DURATION_MS = 140L;
    private static final long CROSS_EXPIRE_MS = 1800L;

    private static final float TAB_SHIFT_DP = 24f;
    private static final float SUB_FORWARD_SHIFT_DP = 48f;
    private static final float SUB_BACK_SHIFT_DP = 36f;
    private static final float FILTER_SHIFT_DP = 8f;
    private static final float TAB_START_ALPHA = 0.65f;

    private static final PathInterpolator DECEL = new PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);

    private static volatile int lastTabId = 0;
    private static volatile int lastNavOrder = 1;
    private static volatile int pendingCrossFromOrder = 0;
    private static volatile long pendingCrossAtMs = 0L;

    private TabletPageTransition() {
    }

    public static boolean isEnabled(Context context) {
        if (context == null) {
            return true;
        }
        try {
            if (!context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)) {
                return false;
            }
            float scale = Settings.Global.getFloat(
                context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            );
            return scale > 0.0f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        try {
            context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void markCrossActivityFrom(int fromOrder) {
        pendingCrossFromOrder = fromOrder > 0 ? fromOrder : lastNavOrder;
        pendingCrossAtMs = SystemClock.elapsedRealtime();
    }

    private static int consumePendingCrossOrder() {
        int order = pendingCrossFromOrder;
        long at = pendingCrossAtMs;
        pendingCrossFromOrder = 0;
        pendingCrossAtMs = 0L;
        if (order <= 0 || at <= 0L) {
            return 0;
        }
        if ((SystemClock.elapsedRealtime() - at) > CROSS_EXPIRE_MS) {
            return 0;
        }
        return order;
    }

    /** GameSettingsActivity.openTab(int tabId) 切入页面时调用。 */
    public static void animateGameSettingsTab(final View pageView, int tabId) {
        if (pageView == null) {
            return;
        }
        Context ctx = pageView.getContext();
        int toOrder = orderForTabId(ctx, tabId);
        int crossFrom = consumePendingCrossOrder();
        int fromOrder = crossFrom > 0 ? crossFrom : lastNavOrder;
        boolean sameTab = (crossFrom == 0 && tabId != 0 && tabId == lastTabId);
        lastTabId = tabId;
        if (toOrder > 0) {
            lastNavOrder = toOrder;
        }
        if (sameTab || !isEnabled(ctx)) {
            resetView(pageView);
            return;
        }
        boolean forward = toOrder >= fromOrder;
        float shiftDp = forward ? TAB_SHIFT_DP : -TAB_SHIFT_DP;
        if (crossFrom > 0) {
            // 跨 Activity 返回：同步预设初态防旧帧闪烁，首帧真正绘制后再起播
            runEnterDeferred(pageView, shiftDp, 0f, TAB_START_ALPHA, TAB_DURATION_MS);
        } else {
            // 同窗口切页同样延后到首帧后起播，避免动画与首帧绘制竞争导致“闪一下”
            runEnterDeferred(pageView, shiftDp, 0f, TAB_START_ALPHA, TAB_DURATION_MS);
        }
    }

    /** 清理子屏残留位移/透明度，防止二进二出工坊时出现动画起点错乱。 */
    public static void resetScreenHost(View screenHost) {
        if (screenHost == null) {
            return;
        }
        resetView(screenHost);
        if (screenHost instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) screenHost;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child != null) {
                    try {
                        child.animate().cancel();
                    } catch (Throwable ignored) {
                    }
                    resetView(child);
                }
            }
        }
    }

    /** SteamWorkshopActivity.onResume 时调用：与 GameSettingsActivity 一致，仅动画当前可见子屏。 */
    public static void consumeCrossActivityIntoWorkshop(View screenHost, int currentScreen) {
        if (screenHost == null) {
            return;
        }
        int from = consumePendingCrossOrder();
        if (from <= 0) {
            return;
        }
        lastTabId = 0;
        lastNavOrder = 3;
        View target = resolveScreenChild(screenHost, currentScreen);
        if (!isEnabled(screenHost.getContext())) {
            resetView(screenHost);
            resetView(target);
            return;
        }
        resetView(screenHost);
        if (target != screenHost) {
            resetView(target);
        }
        boolean forward = 3 >= from;
        runEnterDeferred(target, forward ? TAB_SHIFT_DP : -TAB_SHIFT_DP, 0f, TAB_START_ALPHA, TAB_DURATION_MS);
    }

    public static void consumeCrossActivityIntoWorkshop(View screenHost) {
        consumeCrossActivityIntoWorkshop(screenHost, 0);
    }

    /** SteamWorkshopActivity.showScreen(int screen) 切换列表 / 详情 / 已下载 / 设置时调用。 */
    public static void animateWorkshopScreen(View screenHost, int fromScreen, int toScreen) {
        if (screenHost == null || fromScreen == toScreen) {
            return;
        }
        View target = resolveScreenChild(screenHost, toScreen);
        if (!isEnabled(screenHost.getContext())) {
            resetView(target);
            return;
        }
        boolean forward = toScreen > fromScreen;
        runEnter(
            target,
            forward ? SUB_FORWARD_SHIFT_DP : -SUB_BACK_SHIFT_DP,
            0f,
            TAB_START_ALPHA,
            forward ? SUB_FORWARD_MS : SUB_BACK_MS
        );
    }

    public static void animateListFilterRefresh(View listView) {
        if (listView == null || !isEnabled(listView.getContext())) {
            return;
        }
        runEnter(listView, 0f, FILTER_SHIFT_DP, 0.72f, FILTER_DURATION_MS);
    }

    private static View resolveScreenChild(View screenHost, int index) {
        if (screenHost instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) screenHost;
            if (index >= 0 && index < vg.getChildCount()) {
                View child = vg.getChildAt(index);
                if (child != null) {
                    return child;
                }
            }
            if (vg.getChildCount() > 0 && vg.getChildAt(0) != null) {
                return vg.getChildAt(0);
            }
        }
        return screenHost;
    }

    /** 经 MuMu XML dump 实测：R.id.nav_settings 对应「诊断」(5)，R.id.nav_about 对应「更多」(6)。 */
    private static int orderForTabId(Context ctx, int tabId) {
        if (tabId == R.id.nav_game) return 1;
        if (tabId == R.id.nav_mods) return 2;
        if (tabId == R.id.nav_versions) return 4;
        if (tabId == R.id.nav_settings) return 5;
        if (tabId == R.id.nav_about) return 6;
        if (ctx != null && tabId != 0) {
            try {
                String name = ctx.getResources().getResourceEntryName(tabId);
                if ("nav_diagnostics".equals(name)) return 5;
                if ("nav_more".equals(name)) return 6;
                if ("button_open_settings".equals(name) || "button_about".equals(name)) return 7;
            } catch (Throwable ignored) {
            }
        }
        return 6;
    }

    private static void runEnterDeferred(final View view, float fromXDp, float fromYDp, float startAlpha, final long durationMs) {
        try {
            view.animate().cancel();
            float density = view.getResources().getDisplayMetrics().density;
            view.setAlpha(startAlpha);
            view.setTranslationX(fromXDp * density);
            view.setTranslationY(fromYDp * density);
            final Runnable starter = new Runnable() {
                @Override
                public void run() {
                    try {
                        view.animate()
                            .alpha(1f)
                            .translationX(0f)
                            .translationY(0f)
                            .setDuration(durationMs)
                            .setInterpolator(DECEL)
                            .withLayer()
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    resetView(view);
                                }
                            })
                            .start();
                    } catch (Throwable ignored) {
                        resetView(view);
                    }
                }
            };
            view.postOnAnimation(starter);
        } catch (Throwable ignored) {
            resetView(view);
        }
    }

    private static void runEnter(final View view, float fromXDp, float fromYDp, float startAlpha, long durationMs) {
        try {
            view.animate().cancel();
            float density = view.getResources().getDisplayMetrics().density;
            view.setAlpha(startAlpha);
            view.setTranslationX(fromXDp * density);
            view.setTranslationY(fromYDp * density);
            view.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(durationMs)
                .setInterpolator(DECEL)
                .withLayer()
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        resetView(view);
                    }
                })
                .start();
        } catch (Throwable ignored) {
            resetView(view);
        }
    }

    private static void resetView(View view) {
        if (view == null) {
            return;
        }
        try {
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setTranslationY(0f);
        } catch (Throwable ignored) {
        }
    }
}
