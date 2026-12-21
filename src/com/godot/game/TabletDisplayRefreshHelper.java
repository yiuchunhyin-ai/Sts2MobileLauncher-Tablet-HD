package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import java.util.WeakHashMap;

/**
 * 启动器与工坊页面刷新率优化助手：
 * 1) 默认零功耗副作用：在窗口 Resume / Focus 时请求当前分辨率下最高 Display.Mode（preferredRefreshRate + preferredDisplayModeId）；
 * 2) 可选「实验性强制高刷（1px LTPO 保活，默认关）」（参考 SlayTheAmethystModded ForceHighRefreshRateController）：
 *    在屏幕底边挂载 1px 高、不可触摸、独立硬件加速 Surface 的极淡保活条，仅每帧微调 alpha(1~5)，不触发主 UI 树重绘。
 */
public final class TabletDisplayRefreshHelper {
    private static final String TAG = "Sts2RefreshRate";
    private static final String PREFS = "tablet_display_prefs";
    private static final String KEY_FORCE_HIGH_REFRESH = "force_high_refresh_rate";

    private static final WeakHashMap<Activity, KeepActiveHost> HOSTS = new WeakHashMap<>();

    private TabletDisplayRefreshHelper() {
    }

    public static boolean isForceHighRefreshEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_FORCE_HIGH_REFRESH, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setForceHighRefreshEnabled(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        try {
            context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FORCE_HIGH_REFRESH, enabled)
                .apply();
        } catch (Throwable ignored) {
        }
        refreshAllActiveHosts();
    }

    /** 在 Activity 的 onResume / onWindowFocusChanged 调用：请求最高刷新率并按开关同步 1px 保活条。 */
    public static void onResumed(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        applyWindowPreferredRefreshRate(activity);
        KeepActiveHost host = HOSTS.get(activity);
        if (host == null) {
            host = new KeepActiveHost(activity);
            HOSTS.put(activity, host);
        }
        host.resumed = true;
        final KeepActiveHost targetHost = host;
        Window window = activity.getWindow();
        if (window != null && window.getDecorView() != null) {
            window.getDecorView().removeCallbacks(targetHost.refreshRunnable);
            window.getDecorView().post(targetHost.refreshRunnable);
        }
    }

    public static void onPaused(Activity activity) {
        if (activity == null) {
            return;
        }
        KeepActiveHost host = HOSTS.get(activity);
        if (host != null) {
            host.pause();
        }
    }

    public static void onDestroyed(Activity activity) {
        if (activity == null) {
            return;
        }
        KeepActiveHost host = HOSTS.remove(activity);
        if (host != null) {
            host.pause();
        }
    }

    private static void refreshAllActiveHosts() {
        for (KeepActiveHost host : HOSTS.values()) {
            if (host != null) {
                host.refreshRunnable.run();
            }
        }
    }

    private static void applyWindowPreferredRefreshRate(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return;
            }
            Display display = resolveDisplay(activity);
            if (display == null) {
                return;
            }
            Display.Mode best = findHighestModeAtCurrentResolution(display);
            if (best == null) {
                return;
            }
            WindowManager.LayoutParams lp = window.getAttributes();
            boolean changed = false;
            if (Math.abs(lp.preferredRefreshRate - best.getRefreshRate()) > 0.5f) {
                lp.preferredRefreshRate = best.getRefreshRate();
                changed = true;
            }
            if (lp.preferredDisplayModeId != best.getModeId()) {
                lp.preferredDisplayModeId = best.getModeId();
                changed = true;
            }
            if (changed) {
                window.setAttributes(lp);
            }
        } catch (Throwable t) {
            Log.w(TAG, "applyWindowPreferredRefreshRate skipped", t);
        }
    }

    private static Display resolveDisplay(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Display d = activity.getDisplay();
                if (d != null) {
                    return d;
                }
            }
            WindowManager wm = activity.getWindowManager();
            return wm != null ? wm.getDefaultDisplay() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Display.Mode findHighestModeAtCurrentResolution(Display display) {
        Display.Mode current = display.getMode();
        if (current == null) {
            return null;
        }
        int curW = current.getPhysicalWidth();
        int curH = current.getPhysicalHeight();
        Display.Mode[] modes = display.getSupportedModes();
        if (modes == null || modes.length == 0) {
            return current;
        }
        Display.Mode best = current;
        for (Display.Mode m : modes) {
            if (m == null) {
                continue;
            }
            if (m.getPhysicalWidth() == curW && m.getPhysicalHeight() == curH) {
                if (m.getRefreshRate() > best.getRefreshRate() + 0.1f) {
                    best = m;
                }
            }
        }
        return best;
    }

    private static final class KeepActiveHost {
        final Activity activity;
        boolean resumed = false;
        private KeepActiveLine line;

        final Runnable refreshRunnable = new Runnable() {
            @Override
            public void run() {
                update(isForceHighRefreshEnabled(activity), resumed);
            }
        };

        KeepActiveHost(Activity activity) {
            this.activity = activity;
        }

        void pause() {
            resumed = false;
            Window w = activity.getWindow();
            if (w != null && w.getDecorView() != null) {
                w.getDecorView().removeCallbacks(refreshRunnable);
            }
            detach();
        }

        void update(boolean enabled, boolean isResumed) {
            if (enabled && isResumed && !activity.isFinishing() && !activity.isDestroyed()) {
                if (line == null) {
                    attach();
                }
            } else {
                detach();
            }
        }

        private void attach() {
            try {
                Window window = activity.getWindow();
                if (window == null || window.getDecorView() == null) {
                    return;
                }
                if (window.getDecorView().getWindowToken() == null) {
                    return;
                }
                Display display = resolveDisplay(activity);
                Display.Mode best = display != null ? findHighestModeAtCurrentResolution(display) : null;

                KeepActiveLine view = new KeepActiveLine(activity);
                WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT
                );
                params.token = window.getDecorView().getWindowToken();
                params.gravity = Gravity.BOTTOM | Gravity.START;
                if (best != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    params.preferredRefreshRate = best.getRefreshRate();
                    params.preferredDisplayModeId = best.getModeId();
                }
                params.setTitle("LTPO keep-active");
                activity.getWindowManager().addView(view, params);
                line = view;
            } catch (Throwable t) {
                Log.w(TAG, "Keep-active 1px surface unavailable", t);
            }
        }

        private void detach() {
            KeepActiveLine target = line;
            if (target == null) {
                return;
            }
            line = null;
            target.stop();
            try {
                activity.getWindowManager().removeViewImmediate(target);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class KeepActiveLine extends View implements Choreographer.FrameCallback {
        private final Choreographer choreographer = Choreographer.getInstance();
        private boolean running = false;
        private int frame = 0;

        KeepActiveLine(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setFocusable(false);
            setClickable(false);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateAnimation();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            updateAnimation();
        }

        private void updateAnimation() {
            if (isAttachedToWindow() && getWindowVisibility() == VISIBLE) {
                if (!running) {
                    running = true;
                    choreographer.postFrameCallback(this);
                }
            } else {
                stop();
            }
        }

        void stop() {
            running = false;
            try {
                choreographer.removeFrameCallback(this);
            } catch (Throwable ignored) {
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            stop();
            super.onDetachedFromWindow();
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running) {
                return;
            }
            frame = (frame + 1) % 5;
            invalidate();
            choreographer.postFrameCallback(this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.argb(frame + 1, 0, 0, 0));
        }
    }
}
