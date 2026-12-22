package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.WeakHashMap;

/**
 * 升级后首次打开时展示的极简大白话更新提示（按版本号自动匹配，不再写死旧版内容）。
 */
public final class TabletWhatsNewDialog {
    private static final WeakHashMap<Activity, Boolean> SHOWN_THIS_PROCESS = new WeakHashMap<>();

    private TabletWhatsNewDialog() {
    }

    public static void maybeShow(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (Boolean.TRUE.equals(SHOWN_THIS_PROCESS.get(activity))) {
            return;
        }
        String currentVersion = readVersionName(activity);
        if (TextUtils.isEmpty(currentVersion)) {
            return;
        }
        String lastShown = TabletModMetaStore.getLastWhatsNewVersion(activity);
        if (currentVersion.equals(lastShown)) {
            return;
        }
        SHOWN_THIS_PROCESS.put(activity, Boolean.TRUE);
        final String versionFinal = currentVersion;
        activity.getWindow().getDecorView().post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                showDialog(activity, versionFinal);
            }
        });
    }

    private static String[] notesForVersion(Context ctx, String versionName) {
        if (versionName != null && versionName.startsWith("1.5.2")) {
            return new String[] {
                TabletUiHelper.tr(ctx, "修复浅色主题下状态栏时间与图标看不清", "修復淺色主題下狀態列時間與圖示看不清", "Fixed status bar icons being hard to see in light mode"),
                TabletUiHelper.tr(ctx, "切换外观与主题配色更快，并从点击处向外扩散", "切換外觀與主題配色更快，並從點擊處向外擴散", "Faster theme switching with an outward circular reveal from your tap"),
                TabletUiHelper.tr(ctx, "游戏首页与关于页压缩为一屏展示，切页不再白闪", "遊戲首頁與關於頁壓縮為一屏展示，切頁不再白閃", "Home and About now fit one screen, with no page-switch flash"),
                TabletUiHelper.tr(ctx, "长按检查更新/切换外观不再出现方块背景", "長按檢查更新/切換外觀不再出現方塊背景", "No more square highlight when holding icon buttons")
            };
        }
        if (versionName != null && versionName.startsWith("1.5.1")) {
            return new String[] {
                TabletUiHelper.tr(ctx, "修复设置页统计「完整数据」大小时闪退", "修復設定頁統計「完整資料」大小時閃退", "Fixed a crash when calculating the data size in Settings"),
                TabletUiHelper.tr(ctx, "统计更快更稳，大存档与大量 MOD 也能顺畅显示", "統計更快更穩，大存檔與大量 MOD 也能順暢顯示", "Faster and safer size calculation for large saves and mod sets")
            };
        }
        if (versionName != null && versionName.startsWith("1.5.0")) {
            return new String[] {
                TabletUiHelper.tr(ctx, "新增白天/暗黑模式，可跟随系统并切换 6 种主题色", "新增淺色/深色模式，可跟隨系統並切換 6 種主題色", "Light/dark mode with system sync and 6 accent colors"),
                TabletUiHelper.tr(ctx, "切页动效更顺滑，工坊与主界面一致", "切頁動效更順滑，工坊與主介面一致", "Smoother, consistent transitions across Workshop and tabs"),
                TabletUiHelper.tr(ctx, "未装游戏时直接引导登录 Steam 或去版本页下载", "未裝遊戲時直接引導登入 Steam 或去版本頁下載", "Clearer setup guide linking straight to Steam and Versions"),
                TabletUiHelper.tr(ctx, "启动动画提示更准确，黑屏查看时保留计时胶囊", "啟動動畫提示更準確，黑畫面檢視時保留計時膠囊", "More accurate boot alerts and floating timer pill when minimized")
            };
        }
        return new String[] {
            TabletUiHelper.tr(ctx, "日常体验优化与问题修复", "日常體驗優化與問題修復", "General improvements and bug fixes")
        };
    }

    private static void showDialog(final Context ctx, final String versionName) {
        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        int padH = ExtraSettingsUi.dp(ctx, 22);
        root.setPadding(padH, ExtraSettingsUi.dp(ctx, 18), padH, ExtraSettingsUi.dp(ctx, 6));

        LinearLayout header = ExtraSettingsUi.horizontal(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = ExtraSettingsUi.text(ctx, "v" + versionName, 11.5f, ExtraSettingsUi.COLOR_ON_PRIMARY, Typeface.BOLD);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(ExtraSettingsUi.COLOR_PRIMARY);
        badgeBg.setCornerRadius(ExtraSettingsUi.dp(ctx, 999));
        badge.setBackground(badgeBg);
        badge.setPadding(ExtraSettingsUi.dp(ctx, 9), ExtraSettingsUi.dp(ctx, 3), ExtraSettingsUi.dp(ctx, 9), ExtraSettingsUi.dp(ctx, 3));
        header.addView(badge);

        TextView title = ExtraSettingsUi.text(
            ctx,
            TabletUiHelper.tr(ctx, "更新说明", "更新說明", "What's New"),
            18f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(ctx, 10));
        header.addView(title, tLp);
        root.addView(header);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout list = ExtraSettingsUi.vertical(ctx);
        String[] notes = notesForVersion(ctx, versionName);
        for (int i = 0; i < notes.length; i++) {
            addSimpleRow(ctx, list, notes[i], i > 0);
        }

        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = ExtraSettingsUi.dp(ctx, 14);
        scLp.weight = 1f;
        root.addView(scroll, scLp);

        new MaterialAlertDialogBuilder(ctx)
            .setView(root)
            .setPositiveButton(TabletUiHelper.tr(ctx, "知道了", "知道了", "Got it"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    TabletModMetaStore.setLastWhatsNewVersion(ctx, versionName);
                }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override
                public void onCancel(DialogInterface dialog) {
                    TabletModMetaStore.setLastWhatsNewVersion(ctx, versionName);
                }
            })
            .show();
    }

    private static void addSimpleRow(Context ctx, LinearLayout parent, String text, boolean topMargin) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 12));
        bg.setStroke(ExtraSettingsUi.dp(ctx, 1), TabletThemeManager.subtleStroke());
        row.setBackground(bg);
        int ph = ExtraSettingsUi.dp(ctx, 13);
        int pv = ExtraSettingsUi.dp(ctx, 11);
        row.setPadding(ph, pv, ph, pv);

        TextView dot = ExtraSettingsUi.text(ctx, "•", 15f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
        row.addView(dot);

        TextView tv = ExtraSettingsUi.text(ctx, text, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.NORMAL);
        tv.setLineSpacing(ExtraSettingsUi.dp(ctx, 2), 1f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvLp.setMarginStart(ExtraSettingsUi.dp(ctx, 8));
        row.addView(tv, tvLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topMargin) {
            lp.topMargin = ExtraSettingsUi.dp(ctx, 8);
        }
        parent.addView(row, lp);
    }

    private static String readVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
