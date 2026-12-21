package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.WeakHashMap;

/**
 * 大版本升级首次打开时展示的精简更新说明弹窗（参考 SlayTheAmethystModded 的 WhatsNewScreen）。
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

    private static void showDialog(final Context ctx, final String versionName) {
        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        int padH = ExtraSettingsUi.dp(ctx, 22);
        root.setPadding(padH, ExtraSettingsUi.dp(ctx, 18), padH, ExtraSettingsUi.dp(ctx, 6));

        // 顶部版本徽章 + 标题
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
            TabletUiHelper.tr(ctx, "版本更新亮点", "版本更新亮點", "What's New"),
            18f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(ctx, 10));
        header.addView(title, tLp);
        root.addView(header);

        TextView sub = ExtraSettingsUi.caption(
            ctx,
            TabletUiHelper.tr(ctx, "模组管理与启动体验全面升级", "模組管理與啟動體驗全面升級", "Major upgrade to mods & startup experience")
        );
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = ExtraSettingsUi.dp(ctx, 6);
        root.addView(sub, sLp);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout list = ExtraSettingsUi.vertical(ctx);

        addItem(ctx, list,
            TabletUiHelper.tr(ctx, "全新双栏模组管理", "全新雙欄模組管理", "Two-column Mods workspace"),
            TabletUiHelper.tr(ctx, "宽屏左侧常驻搜索、状态/类型筛选与排序（支持升降序与按大小排序），右侧两列卡片墙更清爽。",
                "寬螢幕左側常駐搜尋、狀態/類型篩選與排序（支援升降冪與依大小排序），右側雙欄卡片牆更清爽。",
                "Persistent left filters & sorting with a clean 2-column card wall on tablets.")
        );
        addItem(ctx, list,
            TabletUiHelper.tr(ctx, "工坊封面 + 详情弹窗升级", "工坊封面 + 詳情彈窗升級", "Covers & upgraded detail dialog"),
            TabletUiHelper.tr(ctx, "工坊模组自动显示真实封面图，点击卡片弹出完整详情（体积、一键复制 ID/路径、直达工坊页面）。",
                "工坊模組自動顯示真實封面圖，點擊卡片彈出完整詳情（體積、一鍵複製 ID/路徑、直達工坊頁面）。",
                "Workshop mods show cached covers; tap any card for size, copyable ID/path, and Workshop link.")
        );
        addItem(ctx, list,
            TabletUiHelper.tr(ctx, "自动启用前置依赖 + 收藏与「新」徽章", "自動啟用前置依賴 + 收藏與「新」徽章", "Auto-enable dependencies, Favorites & New badges"),
            TabletUiHelper.tr(ctx, "开启模组时自动勾选已安装但未启用的前置并支持一键撤销；支持收藏置顶与新导入模组高亮提示。",
                "開啟模組時自動勾選已安裝但未啟用的前置並支援一鍵復原；支援收藏置頂與新匯入模組高亮提示。",
                "Enabling a mod auto-enables installed prerequisites with undo; star favorites and spot new imports.")
        );
        addItem(ctx, list,
            TabletUiHelper.tr(ctx, "全新游戏启动动画", "全新遊戲啟動動畫", "Game startup animation overlay"),
            TabletUiHelper.tr(ctx, "告别加载大量模组时的长时间黑屏：显示实时耗时与加载阶段，并在原生进度条出现后自动平滑淡出。",
                "告別載入大量模組時的長時間黑畫面：顯示即時耗時與載入階段，並在原生進度條出現後自動平滑淡出。",
                "Replaces startup black screens with a live timer, stage status, and automatic fade-out on first frame.")
        );

        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = ExtraSettingsUi.dp(ctx, 12);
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

    private static void addItem(Context ctx, LinearLayout parent, String title, String desc) {
        LinearLayout card = ExtraSettingsUi.vertical(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, 12));
        bg.setStroke(ExtraSettingsUi.dp(ctx, 1), Color.argb(38, 143, 150, 165));
        card.setBackground(bg);
        int p = ExtraSettingsUi.dp(ctx, 12);
        card.setPadding(p, p, p, p);

        TextView t = ExtraSettingsUi.text(ctx, "• " + title, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
        card.addView(t);

        TextView d = ExtraSettingsUi.caption(ctx, desc);
        d.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        d.setLineSpacing(ExtraSettingsUi.dp(ctx, 2), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = ExtraSettingsUi.dp(ctx, 4);
        card.addView(d, dLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (parent.getChildCount() > 0) {
            lp.topMargin = ExtraSettingsUi.dp(ctx, 8);
        }
        parent.addView(card, lp);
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
