package com.godot.game;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * 游戏启动动画覆盖层（借鉴 SlayTheAmethystModded 的 BootOverlayController）：
 * - GodotApp.onCreate() 完成后 0ms 覆盖冷启动黑屏；
 * - 纯 Canvas 双环星轨动画（零位图分配，硬件加速，低开销不拖慢 Godot 加载）；
 * - 展示已启用 MOD 数量、实时已用时间计时器、低频扫描 godot.log 尾部的加载阶段文案；
 * - 三重自动安全退出：
 *   1) onGodotMainLoopStarted 后用 PixelCopy 对 SurfaceView 采样 16x9 缩略图，非纯黑像素 >= 3% 自动淡出；
 *   2) godot.log 出现游戏进度/主画面就绪关键字自动淡出；
 *   3) 3 秒后右下角淡入轻量「隐藏遮罩」按钮兜底。
 */
public final class TabletBootOverlayController {
    private static final String TAG = "Sts2BootOverlay";
    private static final long MIN_VISIBLE_MS = 1400L;
    private static final long LOG_POLL_INTERVAL_MS = 480L;
    private static final long PIXEL_CHECK_INTERVAL_MS = 1100L;
    private static final long SKIP_BTN_SHOW_DELAY_MS = 3000L;
    private static final long FADE_OUT_MS = 450L;
    private static final int LOG_TAIL_MAX_BYTES = 32 * 1024;
    private static final int SAMPLE_W = 16;
    private static final int SAMPLE_H = 9;
    private static final int NON_BLACK_THRESHOLD = 22;

    private static final WeakHashMap<GodotApp, Session> SESSIONS = new WeakHashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "sts2-boot-overlay");
        t.setDaemon(true);
        return t;
    });

    private static final String[] READY_KEYWORDS = new String[] {
        "main menu", "mainmenu", "nmainmenu", "logo animation", "loading screen",
        "preload complete", "finished loading", "game ready", "scene tree ready"
    };

    private TabletBootOverlayController() {
    }

    public static void attach(final GodotApp activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                if (SESSIONS.containsKey(activity)) {
                    return;
                }
                Session session = new Session(activity);
                SESSIONS.put(activity, session);
                session.show();
            }
        });
    }

    public static void onMainLoopStarted(final GodotApp activity) {
        if (activity == null) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Session s = SESSIONS.get(activity);
                if (s != null) {
                    s.markMainLoopStarted();
                }
            }
        });
    }

    public static void detach(final GodotApp activity) {
        if (activity == null) {
            return;
        }
        Session s = SESSIONS.remove(activity);
        if (s != null) {
            s.disposeImmediate();
        }
    }

    private static final class Session {
        final GodotApp activity;
        final long startMs = SystemClock.elapsedRealtime();
        FrameLayout root;
        OrbitRingView orbitView;
        TextView stageView;
        TextView modCountView;
        TextView timerView;
        TextView skipBtn;
        Bitmap sampleBitmap;
        volatile boolean disposed = false;
        volatile boolean dismissing = false;
        volatile boolean mainLoopStarted = false;
        volatile boolean pixelCopyInFlight = false;
        volatile long lastLogLength = -1L;
        int idleTipIndex = 0;
        String lastLogStage = "";

        final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (disposed || dismissing) {
                    return;
                }
                long elapsedMs = SystemClock.elapsedRealtime() - startMs;
                if (timerView != null) {
                    timerView.setText(formatElapsed(elapsedMs));
                }
                if (skipBtn != null && skipBtn.getVisibility() != View.VISIBLE && elapsedMs >= SKIP_BTN_SHOW_DELAY_MS) {
                    skipBtn.setVisibility(View.VISIBLE);
                    skipBtn.setAlpha(0f);
                    skipBtn.animate().alpha(1f).setDuration(260L).start();
                }
                if (TextUtils.isEmpty(lastLogStage) && stageView != null && elapsedMs > 5000L && (elapsedMs / 4000L) != idleTipIndex) {
                    idleTipIndex = (int) (elapsedMs / 4000L);
                    stageView.setText(pickIdleTip(activity, idleTipIndex));
                }
                MAIN.postDelayed(this, 500L);
            }
        };

        final Runnable logPollRunnable = new Runnable() {
            @Override
            public void run() {
                if (disposed || dismissing) {
                    return;
                }
                pollGodotLogAsync();
                MAIN.postDelayed(this, LOG_POLL_INTERVAL_MS);
            }
        };

        final Runnable pixelCheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (disposed || dismissing) {
                    return;
                }
                if (mainLoopStarted && (SystemClock.elapsedRealtime() - startMs) >= MIN_VISIBLE_MS) {
                    tryPixelCopyCheck();
                }
                MAIN.postDelayed(this, PIXEL_CHECK_INTERVAL_MS);
            }
        };

        Session(GodotApp activity) {
            this.activity = activity;
        }

        void show() {
            ViewGroup host = findHostView(activity);
            if (host == null) {
                return;
            }
            root = new FrameLayout(activity);
            root.setClickable(true); // 拦截启动期间误触背后黑屏
            root.setFocusable(true);
            root.setBackground(buildBackgroundDrawable());

            // 中央内容列
            LinearLayout center = ExtraSettingsUi.vertical(activity);
            center.setGravity(Gravity.CENTER_HORIZONTAL);

            int orbPx = ExtraSettingsUi.dp(activity, 108);
            orbitView = new OrbitRingView(activity);
            center.addView(orbitView, new LinearLayout.LayoutParams(orbPx, orbPx));

            TextView title = new TextView(activity);
            title.setText(TabletUiHelper.tr(activity, "正在启动杀戮尖塔 2", "正在啟動殺戮尖塔 2", "Launching Slay the Spire 2"));
            title.setTextSize(21f);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(Color.rgb(241, 244, 250));
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = ExtraSettingsUi.dp(activity, 20);
            center.addView(title, tLp);

            stageView = new TextView(activity);
            stageView.setText(TabletUiHelper.tr(activity, "正在初始化游戏引擎…", "正在初始化遊戲引擎…", "Initializing game engine…"));
            stageView.setTextSize(13f);
            stageView.setTextColor(Color.rgb(166, 211, 183));
            stageView.setGravity(Gravity.CENTER);
            stageView.setMaxLines(2);
            stageView.setEllipsize(TextUtils.TruncateAt.END);
            int maxW = ExtraSettingsUi.dp(activity, 460);
            stageView.setMaxWidth(maxW);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = ExtraSettingsUi.dp(activity, 10);
            center.addView(stageView, sLp);

            // 元信息胶囊：已启用模组数 · 已用时间
            LinearLayout metaPill = ExtraSettingsUi.horizontal(activity);
            metaPill.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.argb(120, 25, 29, 38));
            pillBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(54, 143, 150, 165));
            pillBg.setCornerRadius(ExtraSettingsUi.dp(activity, 999));
            metaPill.setBackground(pillBg);
            metaPill.setPadding(ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 5), ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 5));

            modCountView = new TextView(activity);
            modCountView.setText(TabletUiHelper.tr(activity, "正在读取模组配置…", "正在讀取模組設定…", "Reading mod config…"));
            modCountView.setTextSize(12f);
            modCountView.setTextColor(Color.rgb(194, 199, 211));
            metaPill.addView(modCountView);

            TextView sep = new TextView(activity);
            sep.setText("  ·  ");
            sep.setTextSize(12f);
            sep.setTextColor(Color.rgb(120, 128, 142));
            metaPill.addView(sep);

            timerView = new TextView(activity);
            timerView.setText("00:00");
            timerView.setTextSize(12f);
            timerView.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
            timerView.setTextColor(Color.rgb(166, 211, 183));
            metaPill.addView(timerView);

            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mLp.topMargin = ExtraSettingsUi.dp(activity, 14);
            center.addView(metaPill, mLp);

            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            root.addView(center, cLp);

            // 右下角「隐藏遮罩」兜底按钮（延迟 3s 显示）
            skipBtn = new TextView(activity);
            skipBtn.setText(TabletUiHelper.tr(activity, "隐藏遮罩", "隱藏遮罩", "Hide overlay"));
            skipBtn.setTextSize(12f);
            skipBtn.setTextColor(Color.rgb(194, 199, 211));
            GradientDrawable skipBg = new GradientDrawable();
            skipBg.setColor(Color.argb(145, 25, 29, 38));
            skipBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(72, 143, 150, 165));
            skipBg.setCornerRadius(ExtraSettingsUi.dp(activity, 999));
            skipBtn.setBackground(skipBg);
            skipBtn.setPadding(ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 7), ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 7));
            skipBtn.setClickable(true);
            skipBtn.setFocusable(true);
            skipBtn.setVisibility(View.GONE);
            skipBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    fadeOutAndDispose("user_skip");
                }
            });
            FrameLayout.LayoutParams skLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
            int margin = ExtraSettingsUi.dp(activity, 24);
            skLp.setMargins(margin, margin, margin, margin);
            root.addView(skipBtn, skLp);

            host.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            orbitView.start();

            loadModCountAsync();
            MAIN.postDelayed(tickRunnable, 500L);
            MAIN.postDelayed(logPollRunnable, 600L);
            MAIN.postDelayed(pixelCheckRunnable, MIN_VISIBLE_MS);
            Log.i(TAG, "attached boot overlay");
        }

        void markMainLoopStarted() {
            mainLoopStarted = true;
            if (!disposed && !dismissing && stageView != null && TextUtils.isEmpty(lastLogStage)) {
                stageView.setText(TabletUiHelper.tr(activity, "引擎已启动，正在加载模组与资源…", "引擎已啟動，正在載入模組與資源…", "Engine started, loading mods & assets…"));
            }
        }

        private void loadModCountAsync() {
            final Context appCtx = activity.getApplicationContext();
            IO.execute(new Runnable() {
                @Override
                public void run() {
                    String text;
                    try {
                        ExtraSettingsRepository repo = new ExtraSettingsRepository(appCtx);
                        JSONObject settings = repo.loadSettingsJson();
                        if (!repo.isModLoadingEnabled(settings)) {
                            text = TabletUiHelper.tr(appCtx, "原版模式（模组加载已关闭）", "原版模式（模組載入已關閉）", "Vanilla mode (mods off)");
                        } else {
                            List<ExtraSettingsRepository.ModEntry> mods = repo.listInstalledModManifests();
                            int enabled = 0;
                            if (mods != null) {
                                for (ExtraSettingsRepository.ModEntry e : mods) {
                                    if (e != null && !repo.isModDisabled(settings, e)) {
                                        enabled++;
                                    }
                                }
                            }
                            text = TabletUiHelper.tr(
                                appCtx,
                                "已启用 " + enabled + " 个模组",
                                "已啟用 " + enabled + " 個模組",
                                enabled + " mods enabled"
                            );
                        }
                    } catch (Throwable ignored) {
                        text = TabletUiHelper.tr(appCtx, "正在准备游戏环境…", "正在準備遊戲環境…", "Preparing runtime…");
                    }
                    final String finalLabel = text;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!disposed && !dismissing && modCountView != null) {
                                modCountView.setText(finalLabel);
                            }
                        }
                    });
                }
            });
        }

        private void pollGodotLogAsync() {
            IO.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String logsDir = GodotApp.getSelectedLogsDir();
                        if (TextUtils.isEmpty(logsDir)) {
                            return;
                        }
                        File logFile = new File(logsDir, "godot.log");
                        if (!logFile.isFile()) {
                            return;
                        }
                        long len = logFile.length();
                        if (len <= 0 || len == lastLogLength) {
                            return;
                        }
                        lastLogLength = len;
                        String tail = readTail(logFile, LOG_TAIL_MAX_BYTES);
                        if (TextUtils.isEmpty(tail)) {
                            return;
                        }
                        String lower = tail.toLowerCase(Locale.ROOT);
                        long elapsed = SystemClock.elapsedRealtime() - startMs;
                        if (elapsed >= MIN_VISIBLE_MS) {
                            for (String kw : READY_KEYWORDS) {
                                if (lower.contains(kw)) {
                                    MAIN.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            fadeOutAndDispose("log_ready:" + kw);
                                        }
                                    });
                                    return;
                                }
                            }
                        }
                        final String stageHint = extractLatestStage(activity, tail);
                        if (!TextUtils.isEmpty(stageHint)) {
                            lastLogStage = stageHint;
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!disposed && !dismissing && stageView != null) {
                                        stageView.setText(stageHint);
                                    }
                                }
                            });
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        private void tryPixelCopyCheck() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || pixelCopyInFlight || disposed || dismissing) {
                return;
            }
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            final SurfaceView surfaceView = findGameSurfaceView(activity.getWindow().getDecorView());
            if (surfaceView == null || surfaceView.getWidth() < 100 || surfaceView.getHeight() < 100) {
                return;
            }
            if (surfaceView.getHolder() == null || surfaceView.getHolder().getSurface() == null
                || !surfaceView.getHolder().getSurface().isValid()) {
                return;
            }
            if (sampleBitmap == null || sampleBitmap.isRecycled()) {
                sampleBitmap = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
            }
            final Bitmap target = sampleBitmap;
            pixelCopyInFlight = true;
            try {
                PixelCopy.request(surfaceView, target, new PixelCopy.OnPixelCopyFinishedListener() {
                    @Override
                    public void onPixelCopyFinished(int copyResult) {
                        pixelCopyInFlight = false;
                        if (disposed || dismissing || copyResult != PixelCopy.SUCCESS || target.isRecycled()) {
                            return;
                        }
                        int nonBlack = 0;
                        int total = SAMPLE_W * SAMPLE_H;
                        for (int y = 0; y < SAMPLE_H; y++) {
                            for (int x = 0; x < SAMPLE_W; x++) {
                                int px = target.getPixel(x, y);
                                int r = Color.red(px);
                                int g = Color.green(px);
                                int b = Color.blue(px);
                                if (r > NON_BLACK_THRESHOLD || g > NON_BLACK_THRESHOLD || b > NON_BLACK_THRESHOLD) {
                                    nonBlack++;
                                }
                            }
                        }
                        // 超过 3% 的采样点非纯黑 => Godot 原生进度条或画面已真正渲染出来
                        if (nonBlack * 100 >= total * 3) {
                            fadeOutAndDispose("pixel_non_black:" + nonBlack + "/" + total);
                        }
                    }
                }, MAIN);
            } catch (Throwable ignored) {
                pixelCopyInFlight = false;
            }
        }

        void fadeOutAndDispose(String reason) {
            if (disposed || dismissing) {
                return;
            }
            dismissing = true;
            stopCallbacks();
            long elapsed = SystemClock.elapsedRealtime() - startMs;
            Log.i(TAG, "boot_overlay_ms=" + elapsed + " reason=" + reason);
            if (root == null) {
                disposeImmediate();
                return;
            }
            root.setClickable(false);
            root.setFocusable(false);
            root.animate().alpha(0f).setDuration(FADE_OUT_MS).withEndAction(new Runnable() {
                @Override
                public void run() {
                    disposeImmediate();
                }
            }).start();
        }

        void disposeImmediate() {
            if (disposed) {
                return;
            }
            disposed = true;
            stopCallbacks();
            SESSIONS.remove(activity);
            if (orbitView != null) {
                orbitView.stop();
                orbitView = null;
            }
            if (root != null) {
                if (root.getParent() instanceof ViewGroup) {
                    ((ViewGroup) root.getParent()).removeView(root);
                }
                root = null;
            }
            if (sampleBitmap != null && !sampleBitmap.isRecycled()) {
                sampleBitmap.recycle();
                sampleBitmap = null;
            }
        }

        private void stopCallbacks() {
            MAIN.removeCallbacks(tickRunnable);
            MAIN.removeCallbacks(logPollRunnable);
            MAIN.removeCallbacks(pixelCheckRunnable);
        }
    }

    private static ViewGroup findHostView(GodotApp activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            if (decor instanceof ViewGroup) {
                return (ViewGroup) decor;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static SurfaceView findGameSurfaceView(View node) {
        if (node == null) {
            return null;
        }
        if (node instanceof SurfaceView && node.getWidth() >= 100 && node.getHeight() >= 100) {
            return (SurfaceView) node;
        }
        if (node instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) node;
            for (int i = 0; i < vg.getChildCount(); i++) {
                SurfaceView found = findGameSurfaceView(vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String readTail(File file, int maxBytes) {
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(file, "r");
            long len = raf.length();
            long start = Math.max(0L, len - maxBytes);
            int toRead = (int) (len - start);
            byte[] buf = new byte[toRead];
            raf.seek(start);
            raf.readFully(buf);
            return new String(buf, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (raf != null) {
                try { raf.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String extractLatestStage(Context ctx, String tail) {
        String[] lines = tail.split("\\r?\\n");
        for (int i = lines.length - 1; i >= Math.max(0, lines.length - 40); i--) {
            String raw = lines[i].trim();
            if (raw.isEmpty()) {
                continue;
            }
            String low = raw.toLowerCase(Locale.ROOT);
            if (low.contains(".pck")) {
                return TabletUiHelper.tr(ctx, "正在挂载模组资源包…", "正在掛載模組資源包…", "Mounting mod resource packs…");
            }
            if (low.contains("harmony") || low.contains("patch")) {
                return TabletUiHelper.tr(ctx, "正在应用模组补丁…", "正在套用模組修補…", "Applying mod patches…");
            }
            if (low.contains("modmanager") || low.contains("loading mod") || low.contains("initializing mod")) {
                return TabletUiHelper.tr(ctx, "正在初始化模组…", "正在初始化模組…", "Initializing mods…");
            }
            if (low.contains(".dll") || low.contains("assembly")) {
                return TabletUiHelper.tr(ctx, "正在加载模组程序集…", "正在載入模組組件…", "Loading mod assemblies…");
            }
            if (low.contains("shader") || low.contains("material") || low.contains("texture")) {
                return TabletUiHelper.tr(ctx, "正在预热材质与着色器…", "正在預熱材質與著色器…", "Warming up materials & shaders…");
            }
            if (low.contains("godot engine")) {
                return TabletUiHelper.tr(ctx, "Godot 引擎已启动，等待加载模组…", "Godot 引擎已啟動，等待載入模組…", "Godot started, waiting for mods…");
            }
        }
        return "";
    }

    private static String pickIdleTip(Context ctx, int idx) {
        int slot = Math.abs(idx) % 3;
        if (slot == 0) {
            return TabletUiHelper.tr(ctx, "模组较多时首次加载需要一些时间，请耐心等待…", "模組較多時首次載入需要一些時間，請耐心等待…", "Loading many mods may take a moment…");
        }
        if (slot == 1) {
            return TabletUiHelper.tr(ctx, "正在后台初始化模组资源与补丁…", "正在背景初始化模組資源與修補…", "Initializing mod assets & patches in background…");
        }
        return TabletUiHelper.tr(ctx, "游戏加载进度条出现后本画面会自动淡出", "遊戲載入進度條出現後本畫面會自動淡出", "This overlay fades out automatically when loading appears");
    }

    private static String formatElapsed(long ms) {
        long sec = Math.max(0L, ms / 1000L);
        long m = sec / 60L;
        long s = sec % 60L;
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private static GradientDrawable buildBackgroundDrawable() {
        GradientDrawable gd = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[] { Color.rgb(18, 26, 26), Color.rgb(15, 17, 23), Color.rgb(13, 19, 25) }
        );
        return gd;
    }

    /** 轻量化双环星轨 + 呼吸光晕纯 Canvas 动画视图（贴合全 App 薄荷绿主题）。 */
    private static final class OrbitRingView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path centerPath = new android.graphics.Path();
        private final RectF outerRect = new RectF();
        private final RectF innerRect = new RectF();
        private ValueAnimator animator;
        private float progress = 0f;

        OrbitRingView(Context context) {
            super(context);
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 3));
            trackPaint.setColor(Color.argb(36, 166, 211, 183));

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 3.5f));
            arcPaint.setColor(Color.rgb(166, 211, 183));

            innerArcPaint.setStyle(Paint.Style.STROKE);
            innerArcPaint.setStrokeCap(Paint.Cap.ROUND);
            innerArcPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 2.5f));
            innerArcPaint.setColor(Color.argb(180, 120, 174, 212));

            dotPaint.setStyle(Paint.Style.FILL);
            dotPaint.setColor(Color.rgb(225, 245, 233));
        }

        void start() {
            if (animator != null && animator.isRunning()) {
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(2400L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    progress = (Float) animation.getAnimatedValue();
                    invalidate();
                }
            });
            animator.start();
        }

        void stop() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.44f;
            float innerR = maxR * 0.68f;

            // 呼吸光晕
            float pulse = 0.5f + 0.5f * (float) Math.sin(progress * Math.PI * 2.0);
            float glowR = maxR * (0.9f + pulse * 0.25f);
            glowPaint.setShader(new RadialGradient(
                cx, cy, glowR,
                Color.argb((int) (46 + pulse * 30), 166, 211, 183),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, glowR, glowPaint);

            // 外环底轨 & 旋转主弧
            outerRect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR);
            canvas.drawOval(outerRect, trackPaint);
            float outerAngle = progress * 360f;
            canvas.drawArc(outerRect, outerAngle - 90f, 110f, false, arcPaint);

            // 轨道高亮光点
            double rad = Math.toRadians(outerAngle - 90f + 110f);
            float dx = cx + (float) (Math.cos(rad) * maxR);
            float dy = cy + (float) (Math.sin(rad) * maxR);
            canvas.drawCircle(dx, dy, arcPaint.getStrokeWidth() * 0.9f, dotPaint);

            // 内环反向细弧
            innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
            float innerAngle = -progress * 360f * 1.4f;
            canvas.drawArc(innerRect, innerAngle, 86f, false, innerArcPaint);
            canvas.drawArc(innerRect, innerAngle + 180f, 52f, false, innerArcPaint);

            // 中心小菱形（呼应尖塔徽标）
            float s = maxR * (0.19f + pulse * 0.03f);
            centerPaint.setShader(new LinearGradient(cx, cy - s, cx, cy + s,
                Color.rgb(200, 236, 214), Color.rgb(122, 186, 152), Shader.TileMode.CLAMP));
            centerPath.reset();
            centerPath.moveTo(cx, cy - s * 1.35f);
            centerPath.lineTo(cx + s * 0.85f, cy);
            centerPath.lineTo(cx, cy + s * 1.35f);
            centerPath.lineTo(cx - s * 0.85f, cy);
            centerPath.close();
            canvas.drawPath(centerPath, centerPaint);
        }
    }
}
