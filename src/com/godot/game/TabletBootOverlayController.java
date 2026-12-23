package com.godot.game;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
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
 * 游戏启动动画覆盖层 v2（「尖塔星门 · 符文星轨」）：
 * - GodotApp.onCreate() 后 0ms 覆盖黑屏；
 * - 移除右下角「隐藏遮罩」按钮，依靠三重自动检测安全淡出：
 *   1) onGodotMainLoopStarted + PixelCopy 连续 2 帧采样非纯黑像素 >= 3%（参考 BootOverlayFrameDismissGate）；
 *   2) godot.log 出现主画面/预加载就绪关键字；
 *   3) 最长等待兜底超时（避免极端异常设备永久卡死遮罩）。
 * - 纯 Canvas 硬件加速绘制（粒子数组预分配、零 GC、低 CPU 开销不拖慢 Godot 加载）：
 *   深空漂浮余烬微粒 + 24 符文刻度环 + SweepGradient 流光主环 + 反向双星轨 + 能量脉冲涟漪 + 棱镜尖塔徽标 + 极光流动进度条。
 */
public final class TabletBootOverlayController {
    private static final String TAG = "Sts2BootOverlay";
    private static final long MIN_VISIBLE_MS = 1600L;
    private static final long LOG_POLL_INTERVAL_FAST_MS = 500L;
    private static final long LOG_POLL_INTERVAL_MED_MS = 1000L;
    private static final long LOG_POLL_INTERVAL_SLOW_MS = 1500L;
    private static final long PIXEL_CHECK_INTERVAL_MS = 1500L;
    private static final long ANIM_FRAME_MIN_MS = 34L; // ~29fps 节流，避免加载期 120Hz 抢占 Godot/Mono 资源
    private static final long FADE_OUT_MS = 520L;
    private static final int REQUIRED_NON_BLACK_FRAMES = 2;
    private static final int LOG_TAIL_MAX_BYTES = 64 * 1024;
    private static final long STUCK_CARD_THRESHOLD_MS = 45000L;
    private static final long STUCK_WARN_BORDER_MS = 180000L;
    private static final int READ_CHUNK_MAX_BYTES = 128 * 1024;
    private static final int SAMPLE_W = 16;
    private static final int SAMPLE_H = 9;
    private static final int NON_BLACK_THRESHOLD = 22;

    private static int accentColor(Context ctx) {
        try {
            String key = TabletThemeManager.getColorKey(ctx);
            return TabletThemeManager.computePalette(key, true).primary;
        } catch (Throwable ignored) {
            return Color.rgb(166, 211, 183);
        }
    }

    private static int accentBright(int accent) {
        return TabletThemeManager.blend(accent, Color.WHITE, 0.55f);
    }

    private static int accentCool(int accent) {
        return TabletThemeManager.blend(accent, Color.rgb(112, 188, 224), 0.45f);
    }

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
                if (activity.isFinishing() || activity.isDestroyed() || SESSIONS.containsKey(activity)) {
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
        SpireParticleFieldView particleView;
        SpireGateView gateView;
        AuroraBarView auroraBar;
        TextView stageView;
        TextView modCountView;
        TextView timerView;
        Bitmap sampleBitmap;
        volatile boolean disposed = false;
        volatile boolean dismissing = false;
        volatile boolean mainLoopStarted = false;
        volatile boolean pixelCopyInFlight = false;
        int consecutiveNonBlack = 0;
        volatile long lastLogLength = -1L;
        volatile long lastReadOffset = 0L;
        int idleTipIndex = 0;
        String lastLogStage = "";
        String lastLogLine = "";
        volatile long lastLogChangedAtMs = SystemClock.elapsedRealtime();
        volatile boolean hadStallCardShown = false;
        volatile boolean minimized = false;
        final java.util.LinkedHashMap<String, Integer> fatalScores = new java.util.LinkedHashMap<>();
        final java.util.HashMap<String, String> fatalReasons = new java.util.HashMap<>();
        final java.util.LinkedHashMap<String, Integer> compatWarnCounts = new java.util.LinkedHashMap<>();
        volatile LogAnalysis latestAnalysis = null;
        View centerContainer;
        LinearLayout miniPill;
        TextView miniPillText;
        TextView warnStripView;
        LinearLayout diagCard;
        TextView diagTitleView;
        TextView diagStageView;
        TextView diagModsView;
        GradientDrawable diagCardBg;
        int themeAccent;

        final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (disposed || dismissing) {
                    return;
                }
                long elapsedMs = SystemClock.elapsedRealtime() - startMs;
                long stalledMs = SystemClock.elapsedRealtime() - lastLogChangedAtMs;
                String formatted = formatElapsed(elapsedMs);
                if (timerView != null) {
                    timerView.setText(formatted);
                }
                if (miniPillText != null && minimized) {
                    miniPillText.setText("⏳ 加载中 · " + formatted + " · 点此恢复");
                }
                if (TextUtils.isEmpty(lastLogStage) && stageView != null && elapsedMs > 5000L && (elapsedMs / 4200L) != idleTipIndex) {
                    idleTipIndex = (int) (elapsedMs / 4200L);
                    stageView.setText(pickIdleTip(activity, idleTipIndex));
                }
                boolean hasFatal = latestAnalysis != null && latestAnalysis.hasFatal;
                if (diagCard != null && !minimized && elapsedMs >= STUCK_CARD_THRESHOLD_MS && (stalledMs >= STUCK_CARD_THRESHOLD_MS || hasFatal)) {
                    hadStallCardShown = true;
                    updateDiagCardContent(latestAnalysis, stalledMs);
                    if (diagCard.getVisibility() != View.VISIBLE) {
                        diagCard.setVisibility(View.VISIBLE);
                        diagCard.setAlpha(0f);
                        diagCard.animate().alpha(1f).setDuration(350L).start();
                    }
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
                long elapsed = SystemClock.elapsedRealtime() - startMs;
                long nextDelay = elapsed < 5000L
                    ? LOG_POLL_INTERVAL_FAST_MS
                    : (elapsed < 20000L ? LOG_POLL_INTERVAL_MED_MS : LOG_POLL_INTERVAL_SLOW_MS);
                MAIN.postDelayed(this, nextDelay);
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
            themeAccent = accentColor(activity);
            root = new FrameLayout(activity);
            root.setClickable(true);
            root.setFocusable(true);
            root.setBackground(buildBackgroundDrawable());

            // 1. 全屏漂浮星尘余烬层（显式硬件加速，避免软件 Canvas 抢 CPU）
            particleView = new SpireParticleFieldView(activity, themeAccent);
            particleView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            root.addView(particleView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));

            // 2. 中央「尖塔星门 · 符文星轨」视觉焦点
            LinearLayout center = ExtraSettingsUi.vertical(activity);
            centerContainer = center;
            center.setGravity(Gravity.CENTER_HORIZONTAL);

            int gatePx = ExtraSettingsUi.dp(activity, 152);
            gateView = new SpireGateView(activity, themeAccent);
            gateView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            center.addView(gateView, new LinearLayout.LayoutParams(gatePx, gatePx));

            TextView title = new TextView(activity);
            title.setText(TabletUiHelper.tr(activity, "杀戮尖塔 2 HD", "殺戮尖塔 2 HD", "Slay the Spire 2 HD"));
            title.setTextSize(23f);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(Color.rgb(241, 245, 250));
            title.setLetterSpacing(0.06f);
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = ExtraSettingsUi.dp(activity, 18);
            center.addView(title, tLp);

            stageView = new TextView(activity);
            stageView.setText(TabletUiHelper.tr(activity, "正在唤醒尖塔星门…", "正在喚醒尖塔星門…", "Awakening the Spire…"));
            stageView.setTextSize(13f);
            stageView.setTextColor(themeAccent);
            stageView.setGravity(Gravity.CENTER);
            stageView.setMaxLines(2);
            stageView.setEllipsize(TextUtils.TruncateAt.END);
            stageView.setMaxWidth(ExtraSettingsUi.dp(activity, 480));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = ExtraSettingsUi.dp(activity, 8);
            center.addView(stageView, sLp);

            // 细长极光流动进度条
            auroraBar = new AuroraBarView(activity, themeAccent);
            auroraBar.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ExtraSettingsUi.dp(activity, 248),
                ExtraSettingsUi.dp(activity, 4)
            );
            barLp.topMargin = ExtraSettingsUi.dp(activity, 16);
            center.addView(auroraBar, barLp);

            // 元信息胶囊：已启用模组数 · 实时耗时
            LinearLayout metaPill = ExtraSettingsUi.horizontal(activity);
            metaPill.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.argb(115, 22, 27, 36));
            pillBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(66, Color.red(themeAccent), Color.green(themeAccent), Color.blue(themeAccent)));
            pillBg.setCornerRadius(ExtraSettingsUi.dp(activity, 999));
            metaPill.setBackground(pillBg);
            metaPill.setPadding(ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 5), ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 5));

            modCountView = new TextView(activity);
            modCountView.setText(TabletUiHelper.tr(activity, "正在读取模组配置…", "正在讀取模組設定…", "Reading mod config…"));
            modCountView.setTextSize(12f);
            modCountView.setTextColor(Color.rgb(200, 206, 218));
            metaPill.addView(modCountView);

            TextView sep = new TextView(activity);
            sep.setText("  ·  ");
            sep.setTextSize(12f);
            sep.setTextColor(Color.rgb(112, 124, 138));
            metaPill.addView(sep);

            timerView = new TextView(activity);
            timerView.setText("00:00");
            timerView.setTextSize(12f);
            timerView.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
            timerView.setTextColor(themeAccent);
            metaPill.addView(timerView);

            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mLp.topMargin = ExtraSettingsUi.dp(activity, 14);
            center.addView(metaPill, mLp);

            // 有报错/兼容提示时的克制一行微提示
            warnStripView = new TextView(activity);
            warnStripView.setTextSize(11.5f);
            warnStripView.setTextColor(Color.rgb(245, 202, 118));
            warnStripView.setGravity(Gravity.CENTER);
            warnStripView.setMaxLines(1);
            warnStripView.setEllipsize(TextUtils.TruncateAt.END);
            int maxCardW = Math.min(
                activity.getResources().getDisplayMetrics().widthPixels - ExtraSettingsUi.dp(activity, 40),
                ExtraSettingsUi.dp(activity, 480)
            );
            warnStripView.setMaxWidth(maxCardW);
            warnStripView.setVisibility(View.GONE);
            LinearLayout.LayoutParams wsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wsLp.topMargin = ExtraSettingsUi.dp(activity, 10);
            center.addView(warnStripView, wsLp);

            // 加载诊断卡片（45s 静音或存在致命报错时展开）
            diagCard = ExtraSettingsUi.vertical(activity);
            diagCardBg = new GradientDrawable();
            diagCardBg.setColor(Color.argb(196, 20, 25, 34));
            diagCardBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(72, Color.red(themeAccent), Color.green(themeAccent), Color.blue(themeAccent)));
            diagCardBg.setCornerRadius(ExtraSettingsUi.dp(activity, 16));
            diagCard.setBackground(diagCardBg);
            int dp14 = ExtraSettingsUi.dp(activity, 14);
            diagCard.setPadding(dp14, ExtraSettingsUi.dp(activity, 12), dp14, ExtraSettingsUi.dp(activity, 12));
            diagCard.setVisibility(View.GONE);

            diagTitleView = new TextView(activity);
            diagTitleView.setText(TabletUiHelper.tr(activity, "模组仍在后台加载", "模組仍在背景載入", "Still loading in background"));
            diagTitleView.setTextSize(13f);
            diagTitleView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            diagTitleView.setTextColor(themeAccent);
            diagCard.addView(diagTitleView);

            diagStageView = new TextView(activity);
            diagStageView.setTextSize(11.5f);
            diagStageView.setTextColor(Color.rgb(214, 220, 232));
            diagStageView.setMaxLines(2);
            diagStageView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dsLp.topMargin = ExtraSettingsUi.dp(activity, 6);
            diagCard.addView(diagStageView, dsLp);

            diagModsView = new TextView(activity);
            diagModsView.setTextSize(11.5f);
            diagModsView.setTextColor(Color.rgb(190, 198, 212));
            diagModsView.setMaxLines(3);
            diagModsView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dmLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dmLp.topMargin = ExtraSettingsUi.dp(activity, 5);
            diagCard.addView(diagModsView, dmLp);

            LinearLayout btnRow = ExtraSettingsUi.horizontal(activity);
            TextView peekBtn = makeDiagBtn(activity, TabletUiHelper.tr(activity, "查看画面", "檢視畫面", "View screen"), false, themeAccent);
            peekBtn.setOnClickListener(v -> handlePeekScreen());
            TextView modsBtn = makeDiagBtn(activity, TabletUiHelper.tr(activity, "返回关 MOD", "返回關 MOD", "Back to Mods"), true, themeAccent);
            modsBtn.setOnClickListener(v -> {
                TabletRailDownloadWidget.requestOpenModsOnResume();
                disposeImmediate();
                activity.finish();
            });
            btnRow.addView(peekBtn, new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(activity, 34), 1f));
            LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(activity, 34), 1f);
            mbLp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            btnRow.addView(modsBtn, mbLp);
            LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brLp.topMargin = ExtraSettingsUi.dp(activity, 10);
            diagCard.addView(btnRow, brLp);

            LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(maxCardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            dcLp.topMargin = ExtraSettingsUi.dp(activity, 12);
            center.addView(diagCard, dcLp);

            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            );
            root.addView(center, cLp);

            // 左上角防黑屏最小化悬浮胶囊（仅在点「查看画面」且游戏仍黑屏时显示）
            miniPill = ExtraSettingsUi.horizontal(activity);
            miniPill.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable miniBg = new GradientDrawable();
            miniBg.setColor(Color.argb(210, 18, 22, 30));
            miniBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(120, Color.red(themeAccent), Color.green(themeAccent), Color.blue(themeAccent)));
            miniBg.setCornerRadius(ExtraSettingsUi.dp(activity, 999));
            miniPill.setBackground(miniBg);
            miniPill.setPadding(ExtraSettingsUi.dp(activity, 14), ExtraSettingsUi.dp(activity, 7), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 7));
            miniPill.setVisibility(View.GONE);
            miniPill.setClickable(true);
            miniPill.setFocusable(true);
            miniPill.setOnClickListener(v -> restoreFromMiniPill());

            miniPillText = new TextView(activity);
            miniPillText.setText("⏳ 加载中 · 00:00 · 点此恢复");
            miniPillText.setTextSize(12f);
            miniPillText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            miniPillText.setTextColor(Color.rgb(235, 240, 248));
            miniPill.addView(miniPillText);

            TextView miniCloseMods = new TextView(activity);
            miniCloseMods.setText(TabletUiHelper.tr(activity, "关 MOD", "關 MOD", "Mods"));
            miniCloseMods.setTextSize(11f);
            miniCloseMods.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            miniCloseMods.setTextColor(Color.rgb(255, 202, 128));
            GradientDrawable mcBg = new GradientDrawable();
            mcBg.setColor(Color.argb(55, 245, 166, 91));
            mcBg.setCornerRadius(ExtraSettingsUi.dp(activity, 999));
            miniCloseMods.setBackground(mcBg);
            miniCloseMods.setPadding(ExtraSettingsUi.dp(activity, 9), ExtraSettingsUi.dp(activity, 3), ExtraSettingsUi.dp(activity, 9), ExtraSettingsUi.dp(activity, 3));
            miniCloseMods.setOnClickListener(v -> {
                TabletRailDownloadWidget.requestOpenModsOnResume();
                disposeImmediate();
                activity.finish();
            });
            LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mcLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
            miniPill.addView(miniCloseMods, mcLp);

            FrameLayout.LayoutParams mpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START
            );
            mpLp.leftMargin = ExtraSettingsUi.dp(activity, 16);
            mpLp.topMargin = ExtraSettingsUi.dp(activity, 16);
            root.addView(miniPill, mpLp);

            host.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            particleView.start();
            gateView.start();
            auroraBar.start();

            loadModCountAsync();
            MAIN.postDelayed(tickRunnable, 500L);
            MAIN.postDelayed(logPollRunnable, 600L);
            MAIN.postDelayed(pixelCheckRunnable, MIN_VISIBLE_MS);
            Log.i(TAG, "attached boot overlay v2 (no skip button)");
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

        private void handlePeekScreen() {
            if (disposed || dismissing) {
                return;
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.isFinishing() || activity.isDestroyed()) {
                enterMiniPillMode();
                return;
            }
            SurfaceView sv = findGameSurfaceView(activity.getWindow().getDecorView());
            if (sv == null || sv.getWidth() < 100 || sv.getHeight() < 100
                || sv.getHolder() == null || sv.getHolder().getSurface() == null
                || !sv.getHolder().getSurface().isValid()) {
                enterMiniPillMode();
                return;
            }
            final Bitmap probe = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
            try {
                PixelCopy.request(sv, probe, new PixelCopy.OnPixelCopyFinishedListener() {
                    @Override
                    public void onPixelCopyFinished(int copyResult) {
                        boolean hasFrame = false;
                        if (copyResult == PixelCopy.SUCCESS && !probe.isRecycled()) {
                            int nonBlack = 0;
                            int total = SAMPLE_W * SAMPLE_H;
                            for (int y = 0; y < SAMPLE_H; y++) {
                                for (int x = 0; x < SAMPLE_W; x++) {
                                    int px = probe.getPixel(x, y);
                                    if (Color.red(px) > NON_BLACK_THRESHOLD
                                        || Color.green(px) > NON_BLACK_THRESHOLD
                                        || Color.blue(px) > NON_BLACK_THRESHOLD) {
                                        nonBlack++;
                                    }
                                }
                            }
                            hasFrame = (nonBlack * 100 >= total * 3);
                        }
                        if (!probe.isRecycled()) {
                            probe.recycle();
                        }
                        if (hasFrame) {
                            fadeOutAndDispose("peek_has_frame");
                        } else {
                            enterMiniPillMode();
                        }
                    }
                }, MAIN);
            } catch (Throwable ignored) {
                if (!probe.isRecycled()) {
                    probe.recycle();
                }
                enterMiniPillMode();
            }
        }

        private void enterMiniPillMode() {
            if (disposed || dismissing || root == null) {
                return;
            }
            minimized = true;
            root.setClickable(false);
            root.setFocusable(false);
            root.setBackgroundColor(Color.TRANSPARENT);
            if (particleView != null) {
                particleView.stop();
                particleView.setVisibility(View.GONE);
            }
            if (gateView != null) {
                gateView.stop();
            }
            if (auroraBar != null) {
                auroraBar.stop();
            }
            if (centerContainer != null) {
                centerContainer.setVisibility(View.GONE);
            }
            if (miniPill != null) {
                if (miniPillText != null) {
                    miniPillText.setText("⏳ 加载中 · " + formatElapsed(SystemClock.elapsedRealtime() - startMs) + " · 点此恢复");
                }
                miniPill.setVisibility(View.VISIBLE);
            }
            try {
                android.widget.Toast.makeText(
                    activity,
                    TabletUiHelper.tr(activity, "游戏尚未出画，已保留计时与诊断", "遊戲尚未出畫，已保留計時與診斷", "Game hasn't rendered yet — timer kept"),
                    android.widget.Toast.LENGTH_SHORT
                ).show();
            } catch (Throwable ignored) {
            }
        }

        private void restoreFromMiniPill() {
            if (disposed || dismissing || root == null) {
                return;
            }
            minimized = false;
            root.setClickable(true);
            root.setFocusable(true);
            root.setBackground(buildBackgroundDrawable());
            if (miniPill != null) {
                miniPill.setVisibility(View.GONE);
            }
            if (particleView != null) {
                particleView.setVisibility(View.VISIBLE);
                particleView.start();
            }
            if (gateView != null) {
                gateView.start();
            }
            if (auroraBar != null) {
                auroraBar.start();
            }
            if (centerContainer != null) {
                centerContainer.setVisibility(View.VISIBLE);
            }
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
                        if (len <= 0) {
                            return;
                        }
                        // 日志被清空/重新生成时自动复位会话状态
                        if (len < lastReadOffset) {
                            lastReadOffset = 0L;
                            lastLogLength = -1L;
                            fatalScores.clear();
                            fatalReasons.clear();
                            compatWarnCounts.clear();
                            lastLogLine = "";
                            lastLogStage = "";
                        }
                        if (len == lastLogLength) {
                            return;
                        }
                        lastLogLength = len;
                        lastLogChangedAtMs = SystemClock.elapsedRealtime();

                        String delta = readDelta(logFile, lastReadOffset, READ_CHUNK_MAX_BYTES);
                        lastReadOffset = len;
                        if (TextUtils.isEmpty(delta)) {
                            return;
                        }
                        String lower = delta.toLowerCase(Locale.ROOT);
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
                        final LogAnalysis analysis = accumulateLogChunk(delta);
                        latestAnalysis = analysis;
                        final String stageHint = !TextUtils.isEmpty(analysis.stageDisplay)
                            ? analysis.stageDisplay
                            : extractLatestStage(activity, delta);
                        if (!TextUtils.isEmpty(stageHint)) {
                            lastLogStage = stageHint;
                        }
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (disposed || dismissing) {
                                    return;
                                }
                                if (!TextUtils.isEmpty(stageHint) && stageView != null) {
                                    stageView.setText(stageHint);
                                }
                                if (warnStripView != null) {
                                    if (!TextUtils.isEmpty(analysis.shortWarnLine)) {
                                        warnStripView.setText(analysis.shortWarnLine);
                                        warnStripView.setTextColor(analysis.hasFatal ? Color.rgb(255, 166, 154) : Color.rgb(190, 200, 214));
                                        warnStripView.setVisibility(View.VISIBLE);
                                    } else {
                                        warnStripView.setVisibility(View.GONE);
                                    }
                                }
                                if (diagCard != null && diagCard.getVisibility() == View.VISIBLE) {
                                    updateDiagCardContent(analysis, SystemClock.elapsedRealtime() - lastLogChangedAtMs);
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            });
        }

        private LogAnalysis accumulateLogChunk(String chunk) {
            String[] lines = chunk.split("\\r?\\n");
            String stageDisplay = "";
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) {
                    continue;
                }
                lastLogLine = line;
                String low = line.toLowerCase(Locale.ROOT);
                boolean isStackNoise = low.contains("runtimemethodinfo") || low.contains("internalinvoke");
                if (low.contains("[error]") || low.contains("failed to load")
                    || low.contains("unhandled exception") || low.contains("typeloadexception")
                    || low.contains("missingmethodexception")
                    || (low.contains("nullreferenceexception") && !isStackNoise)) {
                    String mod = extractModIdFromLine(line);
                    if (!TextUtils.isEmpty(mod)) {
                        Integer prev = fatalScores.get(mod);
                        fatalScores.put(mod, (prev == null ? 0 : prev) + 1);
                        fatalReasons.put(mod, low.contains("failed to load") ? "加载失败" : "运行报错");
                    }
                } else if (low.contains("applied nothing") || low.contains("was changed by another patch")
                    || low.contains("falling back to") || low.contains("harmony skip")) {
                    String mod = extractModIdFromLine(line);
                    if (!TextUtils.isEmpty(mod)) {
                        Integer prev = compatWarnCounts.get(mod);
                        compatWarnCounts.put(mod, (prev == null ? 0 : prev) + 1);
                    }
                }
            }

            if (!TextUtils.isEmpty(lastLogLine)) {
                String mod = extractModIdFromLine(lastLogLine);
                if (!TextUtils.isEmpty(mod)) {
                    String shortMod = mod.contains("-") ? mod.substring(mod.lastIndexOf('-') + 1) : mod;
                    String low = lastLogLine.toLowerCase(Locale.ROOT);
                    if (low.contains("applying ") && low.contains("patch")) {
                        stageDisplay = "正在处理 " + shortMod + " · 应用动态补丁…";
                    } else if (low.contains(".pck")) {
                        stageDisplay = "正在挂载 " + shortMod + " 资源包…";
                    } else if (low.contains(".dll")) {
                        stageDisplay = "正在加载 " + shortMod + " 程序集…";
                    }
                }
            }

            boolean hasFatal = !fatalScores.isEmpty();
            String fatalSummary = "";
            String shortWarnLine = "";
            if (hasFatal) {
                java.util.List<java.util.Map.Entry<String, Integer>> list = new java.util.ArrayList<>(fatalScores.entrySet());
                list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
                StringBuilder sb = new StringBuilder();
                int limit = Math.min(3, list.size());
                for (int i = 0; i < limit; i++) {
                    String mod = list.get(i).getKey();
                    if (i > 0) sb.append(" · ");
                    sb.append(mod);
                    String r = fatalReasons.get(mod);
                    if (r != null) sb.append("(").append(r).append(")");
                }
                fatalSummary = sb.toString();
                shortWarnLine = list.size() == 1
                    ? "⚠ 检测到 " + list.get(0).getKey() + " 加载报错"
                    : "⚠ 检测到 " + list.get(0).getKey() + " 等 " + list.size() + " 个模组报错";
            } else if (!compatWarnCounts.isEmpty()) {
                shortWarnLine = "兼容提示：" + compatWarnCounts.size() + " 个模组跳过部分补丁（通常不影响进入游戏）";
            }
            return new LogAnalysis(stageDisplay, lastLogLine, shortWarnLine, fatalSummary, hasFatal, compatWarnCounts.size());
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
                                if (Color.red(px) > NON_BLACK_THRESHOLD
                                    || Color.green(px) > NON_BLACK_THRESHOLD
                                    || Color.blue(px) > NON_BLACK_THRESHOLD) {
                                    nonBlack++;
                                }
                            }
                        }
                        // 连续 2 帧采样非纯黑 >= 3%，防止 Godot 初始闪帧导致过早淡出
                        if (nonBlack * 100 >= total * 3) {
                            consecutiveNonBlack++;
                            if (consecutiveNonBlack >= REQUIRED_NON_BLACK_FRAMES) {
                                fadeOutAndDispose("pixel_confirmed:" + nonBlack + "/" + total);
                            }
                        } else {
                            consecutiveNonBlack = 0;
                        }
                    }
                }, MAIN);
            } catch (Throwable ignored) {
                pixelCopyInFlight = false;
            }
        }

        void fadeOutAndDispose(final String reason) {
            if (disposed || dismissing) {
                return;
            }
            dismissing = true;
            stopCallbacks();
            final long elapsed = SystemClock.elapsedRealtime() - startMs;
            Log.i(TAG, "boot_overlay_ms=" + elapsed + " reason=" + reason);
            final Context appCtx = activity.getApplicationContext();
            IO.execute(new Runnable() {
                @Override
                public void run() {
                    TabletLaunchFastPath.markLaunchCleanReady(appCtx);
                    TabletLaunchFastPath.flushLaunchPerfJson(appCtx, elapsed, reason);
                }
            });
            if (root == null) {
                disposeImmediate();
                return;
            }
            root.setClickable(false);
            root.setFocusable(false);
            root.animate().alpha(0f).scaleX(1.03f).scaleY(1.03f).setDuration(FADE_OUT_MS).withEndAction(new Runnable() {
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
            if (particleView != null) {
                particleView.stop();
                particleView = null;
            }
            if (gateView != null) {
                gateView.stop();
                gateView = null;
            }
            if (auroraBar != null) {
                auroraBar.stop();
                auroraBar = null;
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

        private void updateDiagCardContent(LogAnalysis analysis, long stalledMs) {
            long stalledSec = Math.max(0L, stalledMs / 1000L);
            boolean hasFatal = analysis != null && analysis.hasFatal;
            int compatCount = analysis != null ? analysis.compatCount : 0;
            boolean severeStall = stalledMs >= STUCK_WARN_BORDER_MS;

            if (diagTitleView != null && diagCardBg != null) {
                if (hasFatal) {
                    diagTitleView.setText(TabletUiHelper.tr(activity, "检测到模组加载报错 · 可排查", "偵測到模組載入報錯 · 可排查", "Mod load errors detected"));
                    diagTitleView.setTextColor(Color.rgb(255, 166, 154));
                    diagCardBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(185, 255, 148, 134));
                } else if (severeStall) {
                    diagTitleView.setText(TabletUiHelper.tr(activity, "长时间未刷新 · 可排查", "長時間未重新整理 · 可排查", "No log activity for a long time"));
                    diagTitleView.setTextColor(Color.rgb(245, 202, 118));
                    diagCardBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(185, 245, 166, 91));
                } else if (hadStallCardShown && stalledSec < 10L) {
                    diagTitleView.setText(TabletUiHelper.tr(activity, "加载已恢复推进", "載入已恢復推進", "Loading resumed"));
                    diagTitleView.setTextColor(themeAccent);
                    diagCardBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(95, Color.red(themeAccent), Color.green(themeAccent), Color.blue(themeAccent)));
                } else {
                    diagTitleView.setText(TabletUiHelper.tr(activity, "模组仍在后台加载", "模組仍在背景載入", "Still loading in background"));
                    diagTitleView.setTextColor(themeAccent);
                    diagCardBg.setStroke(ExtraSettingsUi.dp(activity, 1), Color.argb(72, Color.red(themeAccent), Color.green(themeAccent), Color.blue(themeAccent)));
                }
            }

            if (diagStageView != null) {
                String lastLine = (analysis != null && !TextUtils.isEmpty(analysis.lastLine))
                    ? analysis.lastLine
                    : TabletUiHelper.tr(activity, "暂未读取到新日志行", "暫未讀取到新日誌行", "No new log line");
                String prefix = stalledSec >= 10L ? ("暂未刷新 " + stalledSec + "s · ") : "最新进度 · ";
                diagStageView.setText(prefix + lastLine);
            }
            if (diagModsView != null) {
                if (hasFatal && analysis != null && !TextUtils.isEmpty(analysis.suspectSummary)) {
                    String extra = compatCount > 0 ? ("\n兼容提示：" + compatCount + " 个（通常不影响进入）") : "";
                    diagModsView.setText("报错模组：" + analysis.suspectSummary + extra);
                    diagModsView.setTextColor(Color.rgb(255, 186, 174));
                } else if (compatCount > 0) {
                    diagModsView.setText("大型整合包首次启动可能需 5~10 分钟；另有 " + compatCount + " 个兼容提示（通常不影响进入游戏）");
                    diagModsView.setTextColor(Color.rgb(190, 198, 212));
                } else {
                    diagModsView.setText("未发现明确报错。大型整合包首次加载通常需要 5~10 分钟，请耐心等待。");
                    diagModsView.setTextColor(Color.rgb(190, 198, 212));
                }
                diagModsView.setVisibility(View.VISIBLE);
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

    private static String readDelta(File file, long fromOffset, int maxBytes) {
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(file, "r");
            long len = raf.length();
            long start = Math.max(0L, Math.min(fromOffset, len));
            if (len - start > maxBytes) {
                start = len - maxBytes;
            }
            int toRead = (int) (len - start);
            if (toRead <= 0) {
                return "";
            }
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

    private static final java.util.regex.Pattern P_BRACKET_MOD = java.util.regex.Pattern.compile("\\[([A-Za-z0-9._\\-]{2,48})\\]");

    public static final class LogAnalysis {
        public final String stageDisplay;
        public final String lastLine;
        public final String shortWarnLine;
        public final String suspectSummary;
        public final boolean hasFatal;
        public final int compatCount;

        LogAnalysis(String stageDisplay, String lastLine, String shortWarnLine, String suspectSummary, boolean hasFatal, int compatCount) {
            this.stageDisplay = stageDisplay;
            this.lastLine = lastLine;
            this.shortWarnLine = shortWarnLine;
            this.suspectSummary = suspectSummary;
            this.hasFatal = hasFatal;
            this.compatCount = compatCount;
        }
    }

    /** 实时分析 godot.log 尾部：提取最后推进的 [Mod] 阶段并统计错误/补丁失效/冲突/回退可疑 MOD Top 3。 */
    public static LogAnalysis analyzeLogTail(Context ctx, String tail) {
        if (TextUtils.isEmpty(tail)) {
            return new LogAnalysis("", "", "", "", false, 0);
        }
        String[] lines = tail.split("\\r?\\n");
        String lastLine = "";
        String stageDisplay = "";
        java.util.LinkedHashMap<String, Integer> scores = new java.util.LinkedHashMap<>();
        java.util.HashMap<String, String> reasons = new java.util.HashMap<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            lastLine = line;
            String low = line.toLowerCase(Locale.ROOT);
            int weight = 0;
            String reason = null;
            if (low.contains("applied nothing")) {
                weight = 3;
                reason = "补丁失效";
            } else if (low.contains("was changed by another patch")) {
                weight = 4;
                reason = "补丁冲突";
            } else if (low.contains("falling back to")) {
                weight = 3;
                reason = "版本回退";
            } else if (low.contains("harmony skip")) {
                weight = 2;
                reason = "补丁跳过";
            } else if (low.contains("[error]") || low.contains("failed to load")
                || (low.contains("exception") && !low.contains("runtimeMethodInfo".toLowerCase(Locale.ROOT)) && !low.contains("internalinvoke"))) {
                weight = 5;
                reason = "加载报错";
            }
            if (weight > 0) {
                String mod = extractModIdFromLine(line);
                if (!TextUtils.isEmpty(mod)) {
                    Integer prev = scores.get(mod);
                    scores.put(mod, (prev == null ? 0 : prev) + weight);
                    if (!reasons.containsKey(mod) || weight >= 4) {
                        reasons.put(mod, reason);
                    }
                }
            }
        }

        if (!TextUtils.isEmpty(lastLine)) {
            String mod = extractModIdFromLine(lastLine);
            if (!TextUtils.isEmpty(mod)) {
                String shortMod = mod.contains("-") ? mod.substring(mod.lastIndexOf('-') + 1) : mod;
                String low = lastLine.toLowerCase(Locale.ROOT);
                if (low.contains("applying ") && low.contains("patch")) {
                    stageDisplay = "正在处理 " + shortMod + " · 应用动态补丁…";
                } else if (low.contains(".pck")) {
                    stageDisplay = "正在挂载 " + shortMod + " 资源包…";
                } else if (low.contains(".dll")) {
                    stageDisplay = "正在加载 " + shortMod + " 程序集…";
                }
            }
        }

        String suspectSummary = "";
        String shortWarnLine = "";
        if (!scores.isEmpty()) {
            java.util.List<java.util.Map.Entry<String, Integer>> list = new java.util.ArrayList<>(scores.entrySet());
            list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            StringBuilder sb = new StringBuilder();
            int limit = Math.min(3, list.size());
            for (int i = 0; i < limit; i++) {
                String mod = list.get(i).getKey();
                if (i > 0) {
                    sb.append(" · ");
                }
                sb.append(mod);
                String r = reasons.get(mod);
                if (r != null) {
                    sb.append("(").append(r).append(")");
                }
            }
            suspectSummary = sb.toString();
            String topMod = list.get(0).getKey();
            shortWarnLine = list.size() == 1
                ? "⚠ 检测到 " + topMod + " 存在启动告警"
                : "⚠ 检测到 " + topMod + " 等 " + list.size() + " 个模组存在补丁告警";
        }
        return new LogAnalysis(stageDisplay, lastLine, shortWarnLine, suspectSummary, !scores.isEmpty(), 0);
    }

    private static String extractModIdFromLine(String line) {
        java.util.regex.Matcher m = P_BRACKET_MOD.matcher(line);
        while (m.find()) {
            String tok = m.group(1);
            boolean allDigits = true;
            for (int k = 0; k < tok.length(); k++) {
                if (!Character.isDigit(tok.charAt(k))) {
                    allDigits = false;
                    break;
                }
            }
            if (allDigits) {
                continue;
            }
            String low = tok.toLowerCase(Locale.ROOT);
            if ("info".equals(low) || "warn".equals(low) || "warning".equals(low) || "error".equals(low)
                || "debug".equals(low) || "patcher".equals(low) || "harmony".equals(low)
                || "content".equals(low) || "keywords".equals(low) || "cardtags".equals(low)
                || "cardpiles".equals(low) || "autoregister".equals(low) || "compat".equals(low)
                || "baselib".equals(low) || "contentpack".equals(low) || "updatecheck".equals(low)) {
                continue;
            }
            if (tok.endsWith(".Loader")) {
                return tok.substring(0, tok.length() - 7);
            }
            return tok;
        }
        if (line.contains("The Mancer:")) {
            return "TheMancer";
        }
        return "";
    }

    private static TextView makeDiagBtn(Context ctx, String text, boolean primary, int accent) {
        TextView btn = new TextView(ctx);
        btn.setText(text);
        btn.setTextSize(12f);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setTextColor(primary ? Color.rgb(18, 22, 28) : Color.rgb(220, 226, 236));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? accent : Color.argb(65, 143, 150, 165));
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 999));
        btn.setBackground(bg);
        ExtraSettingsUi.applyRipple(btn);
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    private static String extractLatestStage(Context ctx, String tail) {
        String[] lines = tail.split("\\r?\\n");
        for (int i = lines.length - 1; i >= Math.max(0, lines.length - 40); i--) {
            String raw = lines[i].trim();
            if (raw.isEmpty()) continue;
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
        return TabletUiHelper.tr(ctx, "游戏画面就绪后本动画会自动淡出", "遊戲畫面就緒後本動畫會自動淡出", "This animation fades out automatically when ready");
    }

    private static String formatElapsed(long ms) {
        long sec = Math.max(0L, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
    }

    private static GradientDrawable buildBackgroundDrawable() {
        return new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[] { Color.rgb(12, 22, 26), Color.rgb(11, 14, 21), Color.rgb(10, 20, 24) }
        );
    }

    /** 16 颗漂浮余烬微粒背景（预分配数组，零 GC，~29fps 节流降低冷启动抢占）。 */
    private static final class SpireParticleFieldView extends View {
        private static final int COUNT = 16;
        private long lastFrameMs = 0L;
        private final float[] px = new float[COUNT];
        private final float[] py = new float[COUNT];
        private final float[] speed = new float[COUNT];
        private final float[] radius = new float[COUNT];
        private final float[] phase = new float[COUNT];
        private final int[] colors = new int[COUNT];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator animator;
        private final int accent;
        private final int glowTint;
        private float t = 0f;
        private float lastW = 0f;
        private float lastH = 0f;

        SpireParticleFieldView(Context context, int accent) {
            super(context);
            this.accent = accent;
            this.glowTint = accentCool(accent);
            int bright = accentBright(accent);
            long seed = 0x51A7E29FL;
            for (int i = 0; i < COUNT; i++) {
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                px[i] = ((seed >>> 16) & 0xFFFF) / 65535f;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                py[i] = ((seed >>> 16) & 0xFFFF) / 65535f;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                speed[i] = 0.018f + (((seed >>> 16) & 0xFFFF) / 65535f) * 0.032f;
                radius[i] = ExtraSettingsUi.dp(context, 1.4f + (i % 4) * 0.7f);
                phase[i] = (i * 0.73f);
                colors[i] = (i % 3 == 0) ? glowTint : (i % 2 == 0 ? accent : bright);
            }
        }

        void start() {
            if (animator != null && animator.isRunning()) return;
            animator = ValueAnimator.ofFloat(0f, 100f);
            animator.setDuration(100000L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastFrameMs < ANIM_FRAME_MIN_MS) {
                        return;
                    }
                    lastFrameMs = now;
                    t = (Float) animation.getAnimatedValue();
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
            if (w <= 0 || h <= 0) return;

            if (w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                bgGlow.setShader(new RadialGradient(
                    w * 0.5f, h * 0.45f, Math.max(w, h) * 0.55f,
                    Color.argb(46, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                ));
            }
            canvas.drawRect(0, 0, w, h, bgGlow);

            for (int i = 0; i < COUNT; i++) {
                float yNorm = (py[i] - t * speed[i]) % 1f;
                if (yNorm < 0f) yNorm += 1f;
                float xNorm = px[i] + (float) Math.sin(t * 0.9f + phase[i]) * 0.012f;
                float fade = (float) Math.sin(yNorm * Math.PI);
                float twinkle = 0.55f + 0.45f * (float) Math.sin(t * 2.4f + phase[i]);
                int alpha = Math.max(0, Math.min(255, (int) (fade * twinkle * 155f)));
                int c = colors[i];
                paint.setColor(Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c)));
                canvas.drawCircle(xNorm * w, yNorm * h, radius[i], paint);
            }
        }
    }

    /** 「尖塔星门 · 符文星轨」核心动画：24 符文刻度 + SweepGradient 流光主环 + 反向双星轨 + 脉冲涟漪 + 棱镜尖塔徽标。 */
    private static final class SpireGateView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerOrbitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cometPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path spirePath = new Path();
        private final RectF outerRect = new RectF();
        private final RectF innerRect = new RectF();
        private final android.graphics.Matrix rotMatrix = new android.graphics.Matrix();
        private SweepGradient sweepShader;
        private ValueAnimator animator;
        private RadialGradient glowShader;
        private long lastFrameMs = 0L;
        private float progress = 0f;
        private float lastDim = 0f;
        private final int accent;
        private final int bright;
        private final int cool;

        SpireGateView(Context context, int accent) {
            super(context);
            this.accent = accent;
            this.bright = accentBright(accent);
            this.cool = accentCool(accent);
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 1.5f));
            trackPaint.setColor(Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent)));

            tickPaint.setStyle(Paint.Style.STROKE);
            tickPaint.setStrokeCap(Paint.Cap.ROUND);
            tickPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 1.8f));

            ripplePaint.setStyle(Paint.Style.STROKE);
            ripplePaint.setStrokeWidth(ExtraSettingsUi.dp(context, 1.5f));

            sweepPaint.setStyle(Paint.Style.STROKE);
            sweepPaint.setStrokeCap(Paint.Cap.ROUND);
            sweepPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 4.2f));

            innerOrbitPaint.setStyle(Paint.Style.STROKE);
            innerOrbitPaint.setStrokeCap(Paint.Cap.ROUND);
            innerOrbitPaint.setStrokeWidth(ExtraSettingsUi.dp(context, 2.2f));
            innerOrbitPaint.setColor(Color.argb(190, Color.red(cool), Color.green(cool), Color.blue(cool)));

            cometPaint.setStyle(Paint.Style.FILL);
            cometPaint.setColor(bright);

            centerEdgePaint.setStyle(Paint.Style.STROKE);
            centerEdgePaint.setStrokeWidth(ExtraSettingsUi.dp(context, 1.2f));
            centerEdgePaint.setColor(Color.argb(210, Color.red(bright), Color.green(bright), Color.blue(bright)));
        }

        void start() {
            if (animator != null && animator.isRunning()) return;
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(2800L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastFrameMs < ANIM_FRAME_MIN_MS) {
                        return;
                    }
                    lastFrameMs = now;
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
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.42f;
            float tickOuterR = maxR * 1.13f;
            float tickInnerR = maxR * 1.06f;
            float innerR = maxR * 0.69f;

            if (lastDim != Math.min(w, h)) {
                lastDim = Math.min(w, h);
                sweepShader = new SweepGradient(
                    cx, cy,
                    new int[] {
                        Color.TRANSPARENT,
                        Color.argb(45, Color.red(cool), Color.green(cool), Color.blue(cool)),
                        accent,
                        bright,
                        Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.48f, 0.80f, 0.94f, 1f }
                );
                sweepPaint.setShader(sweepShader);
                glowShader = new RadialGradient(
                    cx, cy, maxR * 1.15f,
                    Color.argb(72, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                );
                glowPaint.setShader(glowShader);
            }

            float pulse = 0.5f + 0.5f * (float) Math.sin(progress * Math.PI * 2.0);

            // 1. 呼吸光晕（复用预构建 Shader，避免每帧分配 RadialGradient）
            glowPaint.setAlpha((int) (175 + pulse * 80));
            canvas.drawCircle(cx, cy, maxR * (0.95f + pulse * 0.25f), glowPaint);

            // 2. 周期扩散能量涟漪环
            float rip1 = progress;
            float ripR = maxR * (0.45f + rip1 * 0.72f);
            ripplePaint.setColor(Color.argb((int) ((1f - rip1) * 90f), Color.red(accent), Color.green(accent), Color.blue(accent)));
            canvas.drawCircle(cx, cy, ripR, ripplePaint);

            // 3. 外层 24 符文刻度环
            for (int i = 0; i < 24; i++) {
                double a = Math.toRadians(i * 15.0 + progress * 20f);
                float cos = (float) Math.cos(a);
                float sin = (float) Math.sin(a);
                boolean major = (i % 6 == 0);
                float wave = 0.45f + 0.55f * (float) Math.sin(progress * Math.PI * 2.0 - i * 0.45);
                int alpha = Math.max(25, Math.min(220, (int) ((major ? 190 : 105) * wave)));
                tickPaint.setColor(Color.argb(alpha, Color.red(accent), Color.green(accent), Color.blue(accent)));
                float rIn = major ? maxR * 1.02f : tickInnerR;
                float rOut = major ? maxR * 1.16f : tickOuterR;
                canvas.drawLine(cx + cos * rIn, cy + sin * rIn, cx + cos * rOut, cy + sin * rOut, tickPaint);
            }

            // 4. 外环底轨 + SweepGradient 流光旋转环
            outerRect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR);
            canvas.drawOval(outerRect, trackPaint);
            float outerAngle = progress * 360f;
            rotMatrix.setRotate(outerAngle, cx, cy);
            sweepShader.setLocalMatrix(rotMatrix);
            canvas.drawArc(outerRect, outerAngle - 20f, 320f, false, sweepPaint);

            // 主环彗星头部高光
            double cRad = Math.toRadians(outerAngle - 22f);
            float hx = cx + (float) Math.cos(cRad) * maxR;
            float hy = cy + (float) Math.sin(cRad) * maxR;
            canvas.drawCircle(hx, hy, sweepPaint.getStrokeWidth() * 0.95f, cometPaint);

            // 5. 内环反向双星轨
            innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
            float innerAngle = -progress * 360f * 1.6f;
            canvas.drawArc(innerRect, innerAngle, 96f, false, innerOrbitPaint);
            canvas.drawArc(innerRect, innerAngle + 180f, 64f, false, innerOrbitPaint);

            // 6. 中央呼吸棱镜尖塔徽标
            float s = maxR * (0.24f + pulse * 0.035f);
            centerPaint.setShader(new LinearGradient(
                cx, cy - s * 1.4f, cx, cy + s * 1.4f,
                bright,
                TabletThemeManager.blend(accent, Color.rgb(30, 48, 52), 0.35f),
                Shader.TileMode.CLAMP
            ));
            spirePath.reset();
            spirePath.moveTo(cx, cy - s * 1.45f);
            spirePath.lineTo(cx + s * 0.78f, cy + s * 0.1f);
            spirePath.lineTo(cx, cy + s * 1.35f);
            spirePath.lineTo(cx - s * 0.78f, cy + s * 0.1f);
            spirePath.close();
            canvas.drawPath(spirePath, centerPaint);
            canvas.drawPath(spirePath, centerEdgePaint);
        }
    }

    /** 底部细长极光流动进度条。 */
    private static final class AuroraBarView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private ValueAnimator animator;
        private long lastFrameMs = 0L;
        private float pos = 0f;
        private final int accent;
        private final int cool;

        AuroraBarView(Context context, int accent) {
            super(context);
            this.accent = accent;
            this.cool = accentCool(accent);
            trackPaint.setColor(Color.argb(42, 143, 150, 165));
        }

        void start() {
            if (animator != null && animator.isRunning()) return;
            animator = ValueAnimator.ofFloat(-0.4f, 1.4f);
            animator.setDuration(1900L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastFrameMs < ANIM_FRAME_MIN_MS) {
                        return;
                    }
                    lastFrameMs = now;
                    pos = (Float) animation.getAnimatedValue();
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
            if (w <= 0 || h <= 0) return;
            float r = h * 0.5f;
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            float segW = w * 0.36f;
            float left = pos * w - segW * 0.5f;
            float right = left + segW;
            barPaint.setShader(new LinearGradient(
                left, 0, right, 0,
                new int[] { Color.TRANSPARENT, cool, accent, Color.TRANSPARENT },
                new float[] { 0f, 0.35f, 0.65f, 1f },
                Shader.TileMode.CLAMP
            ));
            canvas.save();
            canvas.clipRect(0, 0, w, h);
            rect.set(left, 0, right, h);
            canvas.drawRoundRect(rect, r, r, barPaint);
            canvas.restore();
        }
    }
}
