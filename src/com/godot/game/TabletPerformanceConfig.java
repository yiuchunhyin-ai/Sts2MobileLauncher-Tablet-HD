package com.godot.game;

import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.system.Os;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * 性能与启动调优统一配置中心（P1）：
 * 1) 游戏日志通道精简模式（标准 / 精简 / 完整诊断），避免高频 Actions/VisualSync 拖慢帧率；
 * 2) 实验性 Mono SGen GC 调优（默认关闭，仅在用户主动开启后于 Mono 初始化前注入 MONO_GC_PARAMS）；
 * 3) 调试符号 (.pdb) 复制开关（默认关闭，节省复制耗时与存储）；
 * 4) 一键失效启动指纹缓存（「强制下次完整校验运行库」）；
 * 5) 在「设置 → 启动、性能与调试」页提供统一卡片与上次冷启动耗时明细展示。
 */
public final class TabletPerformanceConfig {
    private static final String TAG = "Sts2PerfCfg";
    private static final String PREFS = "tablet_perf_prefs";
    private static final String KEY_LOG_PROFILE = "game_log_profile";         // balanced | compact | full
    private static final String KEY_MONO_GC_TUNE = "mono_gc_tune_enabled";    // default false
    private static final String KEY_KEEP_PDB = "keep_debug_symbols";          // default false
    private static final String KEY_AUTO_PAUSE_DL = "auto_pause_downloads_in_game"; // default true
    private static final String DESKTOP_COMPAT_KILL_FLAG = "launcher/disable_desktop_compat.flag";

    public static final String LOG_PROFILE_COMPACT = "compact";
    public static final String LOG_PROFILE_BALANCED = "balanced";
    public static final String LOG_PROFILE_FULL = "full";

    private static volatile boolean monoEnvApplied = false;

    private TabletPerformanceConfig() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getLogProfile(Context ctx) {
        if (ctx == null) {
            return LOG_PROFILE_BALANCED;
        }
        try {
            String v = prefs(ctx).getString(KEY_LOG_PROFILE, LOG_PROFILE_BALANCED);
            if (LOG_PROFILE_COMPACT.equals(v) || LOG_PROFILE_FULL.equals(v)) {
                return v;
            }
            return LOG_PROFILE_BALANCED;
        } catch (Throwable ignored) {
            return LOG_PROFILE_BALANCED;
        }
    }

    public static void setLogProfile(Context ctx, String profile) {
        if (ctx == null) {
            return;
        }
        String normalized = LOG_PROFILE_BALANCED;
        if (LOG_PROFILE_COMPACT.equals(profile) || LOG_PROFILE_FULL.equals(profile)) {
            normalized = profile;
        }
        try {
            prefs(ctx).edit().putString(KEY_LOG_PROFILE, normalized).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 供 GodotApp.appendSts2LogLevelCommandLineArgs 过滤要启用的 STS2 日志通道。 */
    public static String[] resolveSts2LogChannels(Context ctx) {
        String profile = getLogProfile(ctx);
        if (LOG_PROFILE_COMPACT.equals(profile)) {
            // 精简模式：仅保留 Generic 与 Network，去掉高频 Actions/GameSync/VisualSync 写盘开销
            return new String[] { "Generic", "Network" };
        }
        if (LOG_PROFILE_FULL.equals(profile)) {
            return new String[] { "Generic", "Network", "Actions", "GameSync", "VisualSync" };
        }
        // 均衡模式：保留 Generic / Network / Actions，关闭高频逐帧 VisualSync / GameSync
        return new String[] { "Generic", "Network", "Actions" };
    }

    public static boolean isMonoGcTuneEnabled(Context ctx) {
        if (ctx == null) {
            return false;
        }
        try {
            return prefs(ctx).getBoolean(KEY_MONO_GC_TUNE, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setMonoGcTuneEnabled(Context ctx, boolean enabled) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit().putBoolean(KEY_MONO_GC_TUNE, enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isKeepDebugSymbolsEnabled(Context ctx) {
        if (ctx == null) {
            return false;
        }
        try {
            return prefs(ctx).getBoolean(KEY_KEEP_PDB, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setKeepDebugSymbolsEnabled(Context ctx, boolean enabled) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit().putBoolean(KEY_KEEP_PDB, enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isAutoPauseDownloadsEnabled(Context ctx) {
        if (ctx == null) {
            return true;
        }
        try {
            return prefs(ctx).getBoolean(KEY_AUTO_PAUSE_DL, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setAutoPauseDownloadsEnabled(Context ctx, boolean enabled) {
        if (ctx == null) {
            return;
        }
        try {
            prefs(ctx).edit().putBoolean(KEY_AUTO_PAUSE_DL, enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isDesktopCompatEnabled(Context ctx) {
        if (ctx == null) {
            return true;
        }
        try {
            return !new java.io.File(ctx.getFilesDir(), DESKTOP_COMPAT_KILL_FLAG).exists();
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setDesktopCompatEnabled(Context ctx, boolean enabled) {
        if (ctx == null) {
            return;
        }
        try {
            java.io.File flag = new java.io.File(ctx.getFilesDir(), DESKTOP_COMPAT_KILL_FLAG);
            if (enabled) {
                if (flag.exists()) {
                    flag.delete();
                }
            } else {
                java.io.File parent = flag.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                if (!flag.exists()) {
                    flag.createNewFile();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 在 AndroidRuntimeEnvironment.configure() 中调用（Mono 启动前）：
     * 若用户开启了实验性 SGen GC 调优，增大 nursery 并开启温和软堆限制以减少战斗 Minor GC 停顿。
     */
    public static void applyMonoEnvIfEnabled(Context ctx) {
        if (ctx == null || monoEnvApplied) {
            return;
        }
        monoEnvApplied = true;
        if (!isMonoGcTuneEnabled(ctx)) {
            return;
        }
        try {
            Os.setenv("MONO_GC_PARAMS", "nursery-size=8m,soft-heap-limit=1024m", true);
            Log.i(TAG, "Applied experimental MONO_GC_PARAMS=nursery-size=8m,soft-heap-limit=1024m");
        } catch (Throwable t) {
            Log.w(TAG, "Failed to apply MONO_GC_PARAMS", t);
        }
    }

    /** 在「设置 → 启动、性能与调试」页面追加性能优化卡片。 */
    public static void appendSettingsCard(final Context ctx, LinearLayout parent) {
        if (ctx == null || parent == null) {
            return;
        }
        MaterialCardView card = ExtraSettingsUi.card(ctx);
        card.setRadius(ExtraSettingsUi.dp(ctx, 14));
        card.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
        card.setStrokeWidth(ExtraSettingsUi.dp(ctx, 1));
        card.setStrokeColor(TabletThemeManager.cardBorderColor());

        LinearLayout inner = ExtraSettingsUi.cardContent(ctx, card);
        inner.addView(ExtraSettingsUi.text(
            ctx,
            TabletUiHelper.tr(ctx, "加载提速与游戏流畅度", "載入提速與遊戲流暢度", "Performance & Mod Loading"),
            15f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        ));
        inner.addView(ExtraSettingsUi.caption(
            ctx,
            TabletUiHelper.tr(
                ctx,
                "重启游戏后生效；实验性 Mono GC 默认关闭，如遇异常可随时关闭。",
                "重啟遊戲後生效；實驗性 Mono GC 預設關閉，如遇異常可隨時關閉。",
                "Takes effect on next launch. Experimental Mono GC is off by default."
            )
        ));

        // 1. 日志通道模式
        final TextView logBtn = ExtraSettingsUi.text(
            ctx,
            TabletUiHelper.tr(ctx, "游戏日志通道：", "遊戲日誌通道：", "Log channels: ") + logProfileLabel(ctx),
            13.5f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        logBtn.setPadding(0, ExtraSettingsUi.dp(ctx, 10), 0, ExtraSettingsUi.dp(ctx, 8));
        logBtn.setOnClickListener(v -> showLogProfileDialog(ctx, logBtn));
        inner.addView(logBtn);

        // 2. 游戏中自动暂停工坊下载
        addSwitchRow(
            ctx, inner,
            TabletUiHelper.tr(ctx, "游戏中自动暂停工坊下载", "遊戲中自動暫停工坊下載", "Auto-pause downloads in game"),
            TabletUiHelper.tr(ctx, "避免后台解压写盘抢占 CPU/存储导致掉帧，退出游戏自动恢复", "避免背景解壓寫盤搶占資源導致掉影格，退出後自動恢復", "Prevents CPU/IO contention while playing; resumes on exit"),
            isAutoPauseDownloadsEnabled(ctx),
            checked -> setAutoPauseDownloadsEnabled(ctx, checked)
        );

        // 3. 实验性 Mono GC 调优
        addSwitchRow(
            ctx, inner,
            TabletUiHelper.tr(ctx, "实验性 Mono GC 调优（增大新生代）", "實驗性 Mono GC 調優", "Experimental Mono GC tuning"),
            TabletUiHelper.tr(ctx, "设置 nursery-size=8m,soft-heap-limit=1024m 减少 GC 卡顿（默认关）", "減少小物件 GC 停頓（預設關）", "Sets nursery-size=8m,soft-heap-limit=1024m (default off)"),
            isMonoGcTuneEnabled(ctx),
            checked -> setMonoGcTuneEnabled(ctx, checked)
        );

        // 4. 桌面版 MOD 底层兼容增强（STS2DesktopCompat.dll）
        addSwitchRow(
            ctx, inner,
            TabletUiHelper.tr(ctx, "桌面版 MOD 底层兼容增强", "桌面版 MOD 底層相容增強", "Desktop MOD runtime compat shim"),
            TabletUiHelper.tr(ctx, "统一程序集版本仲裁、Windows 反斜杠/大小写路径回退与原生库诊断（默认开）", "統一程式集版本仲裁、Windows 路徑相容與原生庫診斷（預設開）", "AssemblyResolve arbitration, Windows path/case shim & DllImport guard"),
            isDesktopCompatEnabled(ctx),
            checked -> setDesktopCompatEnabled(ctx, checked)
        );

        // 5. 保留调试符号 .pdb
        addSwitchRow(
            ctx, inner,
            TabletUiHelper.tr(ctx, "复制调试符号（.pdb）", "複製除錯符號（.pdb）", "Copy debug symbols (.pdb)"),
            TabletUiHelper.tr(ctx, "默认关闭以节省启动 I/O；仅在开发排障堆栈时开启", "預設關閉以節省啟動 I/O", "Off by default to speed up launch"),
            isKeepDebugSymbolsEnabled(ctx),
            checked -> setKeepDebugSymbolsEnabled(ctx, checked)
        );

        // 5. 上次启动耗时摘要 + 强制校验按钮
        final TextView timingTv = ExtraSettingsUi.caption(ctx, TabletLaunchFastPath.formatSummaryText(ctx));
        timingTv.setPadding(0, ExtraSettingsUi.dp(ctx, 8), 0, ExtraSettingsUi.dp(ctx, 4));
        inner.addView(timingTv);

        LinearLayout actionsRow = ExtraSettingsUi.horizontal(ctx);
        actionsRow.setGravity(Gravity.END);
        TextView forceBtn = ExtraSettingsUi.text(
            ctx,
            TabletUiHelper.tr(ctx, "强制下次完整校验运行库", "強制下次完整校驗執行庫", "Force full verify next launch"),
            12.5f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        forceBtn.setPadding(ExtraSettingsUi.dp(ctx, 8), ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 4), ExtraSettingsUi.dp(ctx, 4));
        forceBtn.setOnClickListener(v -> {
            TabletLaunchFastPath.invalidateAll(ctx);
            Toast.makeText(
                ctx,
                TabletUiHelper.tr(ctx, "已清除启动缓存指纹，下次启动将执行完整校验", "已清除啟動快取指紋，下次將完整校驗", "Launch fast-path cache cleared"),
                Toast.LENGTH_SHORT
            ).show();
        });
        actionsRow.addView(forceBtn);
        inner.addView(actionsRow);

        ExtraSettingsUi.addCardSpacing(parent, card);
    }

    private interface SwitchCallback {
        void onChanged(boolean checked);
    }

    private static void addSwitchRow(Context ctx, LinearLayout parent, String title, String sub, boolean initial, final SwitchCallback cb) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ExtraSettingsUi.dp(ctx, 6), 0, ExtraSettingsUi.dp(ctx, 6));
        LinearLayout textCol = ExtraSettingsUi.vertical(ctx);
        textCol.addView(ExtraSettingsUi.text(ctx, title, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD));
        textCol.addView(ExtraSettingsUi.caption(ctx, sub));
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialSwitch sw = new MaterialSwitch(ctx);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (cb != null) {
                cb.onChanged(isChecked);
            }
        });
        row.addView(sw);
        parent.addView(row);
    }

    private static String logProfileLabel(Context ctx) {
        String p = getLogProfile(ctx);
        if (LOG_PROFILE_COMPACT.equals(p)) {
            return TabletUiHelper.tr(ctx, "精简（最流畅）", "精簡（最流暢）", "Compact (Fastest)");
        }
        if (LOG_PROFILE_FULL.equals(p)) {
            return TabletUiHelper.tr(ctx, "完整诊断（含 VisualSync）", "完整診斷", "Full (Diagnostics)");
        }
        return TabletUiHelper.tr(ctx, "均衡（默认推荐）", "均衡（預設推薦）", "Balanced (Default)");
    }

    private static void showLogProfileDialog(final Context ctx, final TextView labelView) {
        final String[] values = new String[] { LOG_PROFILE_COMPACT, LOG_PROFILE_BALANCED, LOG_PROFILE_FULL };
        final String[] labels = new String[] {
            TabletUiHelper.tr(ctx, "精简（仅 Generic/Network，最流畅）", "精簡（最流暢）", "Compact (Generic/Network)"),
            TabletUiHelper.tr(ctx, "均衡（Generic/Network/Actions，推荐）", "均衡（推薦）", "Balanced (Default)"),
            TabletUiHelper.tr(ctx, "完整诊断（含 GameSync/VisualSync，写盘较多）", "完整診斷", "Full (All 5 channels)")
        };
        int checked = 1;
        String cur = getLogProfile(ctx);
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(cur)) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "选择游戏日志通道", "選擇遊戲日誌通道", "Game Log Channels"))
            .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    setLogProfile(ctx, values[which]);
                    if (labelView != null) {
                        labelView.setText(TabletUiHelper.tr(ctx, "游戏日志通道：", "遊戲日誌通道：", "Log channels: ") + logProfileLabel(ctx));
                    }
                    dialog.dismiss();
                }
            })
            .setNegativeButton(TabletUiHelper.tr(ctx, "取消", "取消", "Cancel"), null)
            .show();
    }
}
