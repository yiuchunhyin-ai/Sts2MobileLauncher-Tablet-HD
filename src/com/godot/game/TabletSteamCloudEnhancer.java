package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * 游戏首页的「Steam 云存档与游玩时间」融合组件（横竖屏共用同一管理弹窗）：
 * - 横屏：无缝嵌入 Hero 右侧半透明玻璃统计面板第 4 行（零额外横条，保持一屏黄金比例）；
 * - 竖屏：以同材质紧凑玻璃卡呈现于状态栏下方；
 * - 点击任意入口均弹出统一的冷灰蓝 + 薄荷绿圆角控制弹窗（含开关、测试连接与云存档跳转）。
 */
public final class TabletSteamCloudEnhancer {
    private static final WeakHashMap<View, RowRefs> ROW_REFS = new WeakHashMap<>();

    private static final class RowRefs {
        View dot;
        TextView value;
        TextView sub;
        boolean heroGlassStyle;
    }

    private TabletSteamCloudEnhancer() {
    }

    /** 绑定横屏 Hero 玻璃统计面板第 4 行（valueView + subView）。 */
    public static void registerHeroStatRow(Context context, View rowView, TextView valueView, TextView subView) {
        if (rowView == null || valueView == null || subView == null) {
            return;
        }
        RowRefs refs = new RowRefs();
        refs.value = valueView;
        refs.sub = subView;
        refs.heroGlassStyle = true;
        ROW_REFS.put(rowView, refs);
        bindRowState(context, refs);
    }

    public static boolean isSteamSignedIn(Context context) {
        try {
            AuthSnapLite auth = readAuthSnapshotReflect(context);
            return auth != null && auth.signedIn;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 构建竖屏模式下的紧凑 Steam 云与时长入口卡片（点击打开与横屏相同的统一管理弹窗）。 */
    public static View buildPortraitSteamCard(final Context context) {
        LinearLayout card = ExtraSettingsUi.horizontal(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int ph = ExtraSettingsUi.dp(context, 16);
        int pv = ExtraSettingsUi.dp(context, 13);
        card.setPadding(ph, pv, ph, pv);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ExtraSettingsUi.COLOR_SURFACE);
        bg.setStroke(ExtraSettingsUi.dp(context, 1), TabletThemeManager.subtleStroke());
        bg.setCornerRadius(ExtraSettingsUi.dp(context, 18));
        card.setBackground(bg);
        ExtraSettingsUi.applyRipple(card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showManagementDialog(context);
            }
        });

        View dot = new View(context);
        int dotSize = ExtraSettingsUi.dp(context, 9);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
        dotLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        card.addView(dot, dotLp);

        LinearLayout info = ExtraSettingsUi.vertical(context);
        TextView title = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "Steam 云存档与游玩时间", "Steam 雲存檔與遊玩時間", "Steam Cloud & Playtime"),
            14f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);

        TextView sub = ExtraSettingsUi.caption(context, "");
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = ExtraSettingsUi.dp(context, 2);
        info.addView(sub, subLp);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = ExtraSettingsUi.text(context, "", 12.5f, ExtraSettingsUi.COLOR_PRIMARY, Typeface.BOLD);
        value.setSingleLine(true);
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
        card.addView(value, vLp);

        TextView arrow = ExtraSettingsUi.text(context, "›", 18f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.setMarginStart(ExtraSettingsUi.dp(context, 6));
        card.addView(arrow, aLp);

        RowRefs refs = new RowRefs();
        refs.dot = dot;
        refs.value = value;
        refs.sub = sub;
        refs.heroGlassStyle = false;
        ROW_REFS.put(card, refs);
        bindRowState(context, refs);
        return card;
    }

    public static void refreshAll(Context context) {
        if (context == null) {
            return;
        }
        for (RowRefs refs : ROW_REFS.values()) {
            if (refs != null) {
                bindRowState(context, refs);
            }
        }
    }

    private static void bindRowState(Context context, RowRefs refs) {
        AuthSnapLite auth = readAuthSnapshotReflect(context);
        TabletSteamPresenceService.LocalStats stats = TabletSteamPresenceService.readStats(context);
        String playShort = formatDurationShort(stats.totalPlayMs);

        if (refs.heroGlassStyle) {
            if (auth != null && auth.signedIn) {
                if (stats.blocked) {
                    refs.value.setText(TabletUiHelper.tr(context, "顶号中", "頂號中", "Busy"));
                    refs.value.setTextColor(TabletThemeManager.heroTextWarning());
                } else if (stats.enabled) {
                    refs.value.setText(TabletUiHelper.tr(context, "同步开", "同步開", "Sync On"));
                    refs.value.setTextColor(TabletThemeManager.heroAccentDot());
                } else if (auth.lastSyncMs > 0L) {
                    refs.value.setText(formatTimeShort(auth.lastSyncMs));
                    refs.value.setTextColor(TabletThemeManager.heroTextPrimary());
                } else {
                    refs.value.setText(TabletUiHelper.tr(context, "已登录", "已登入", "Ready"));
                    refs.value.setTextColor(TabletThemeManager.heroTextPrimary());
                }
                refs.sub.setText(TabletUiHelper.tr(context, "累计 " + playShort + " ›", "累計 " + playShort + " ›", playShort + " ›"));
            } else {
                refs.value.setText(TabletUiHelper.tr(context, "未登录", "未登入", "Off"));
                refs.value.setTextColor(TabletThemeManager.heroTextSecondary());
                refs.sub.setText(stats.totalPlayMs >= 60000L
                    ? TabletUiHelper.tr(context, "累计 " + playShort + " ›", "累計 " + playShort + " ›", playShort + " ›")
                    : TabletUiHelper.tr(context, "管理 / 登录 ›", "管理 / 登入 ›", "Manage ›"));
            }
        } else {
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            if (auth != null && auth.signedIn) {
                if (stats.blocked) {
                    dotBg.setColor(ExtraSettingsUi.COLOR_WARNING);
                    refs.value.setText(TabletUiHelper.tr(context, "顶号", "頂號", "Busy"));
                    refs.value.setTextColor(ExtraSettingsUi.COLOR_WARNING);
                } else if (stats.enabled) {
                    dotBg.setColor(ExtraSettingsUi.COLOR_PRIMARY);
                    refs.value.setText(TabletUiHelper.tr(context, "同步开", "同步開", "Sync On"));
                    refs.value.setTextColor(ExtraSettingsUi.COLOR_PRIMARY);
                } else {
                    dotBg.setColor(Color.rgb(0x88, 0xA8, 0xD0));
                    refs.value.setText(TabletUiHelper.tr(context, "已登录", "已登入", "Signed in"));
                    refs.value.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
                }
                String lastSync = auth.lastSyncMs > 0L ? formatTimeFull(auth.lastSyncMs) : TabletUiHelper.tr(context, "未同步", "未同步", "Never");
                String acct = TextUtils.isEmpty(auth.accountName) ? "" : auth.accountName + " · ";
                refs.sub.setText(acct + TabletUiHelper.tr(context, "云同步 ", "雲同步 ", "Sync ") + lastSync + " · " + playShort);
            } else {
                dotBg.setColor(ExtraSettingsUi.COLOR_MUTED);
                refs.value.setText(TabletUiHelper.tr(context, "未登录", "未登入", "Sign in"));
                refs.value.setTextColor(ExtraSettingsUi.COLOR_MUTED);
                refs.sub.setText(TabletUiHelper.tr(
                    context,
                    "点击登录或管理游玩时间 · 累计 " + playShort,
                    "點擊登入或管理遊玩時間 · 累計 " + playShort,
                    "Tap to sign in · " + playShort
                ));
            }
            if (refs.dot != null) {
                refs.dot.setBackground(dotBg);
            }
        }
    }

    /** 统一管理弹窗（横竖屏共用）。 */
    public static void showManagementDialog(final Context context) {
        if (context == null) {
            return;
        }
        if (context instanceof Activity) {
            Activity a = (Activity) context;
            if (a.isFinishing() || a.isDestroyed()) {
                return;
            }
        }
        final AuthSnapLite auth = readAuthSnapshotReflect(context);
        final TabletSteamPresenceService.LocalStats stats = TabletSteamPresenceService.readStats(context);

        LinearLayout root = ExtraSettingsUi.vertical(context);
        int padH = ExtraSettingsUi.dp(context, 22);
        root.setPadding(padH, ExtraSettingsUi.dp(context, 18), padH, ExtraSettingsUi.dp(context, 12));

        // 标题行
        LinearLayout header = ExtraSettingsUi.horizontal(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "Steam 云存档与游玩时间", "Steam 雲存檔與遊玩時間", "Steam Cloud & Playtime"),
            18f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = ExtraSettingsUi.text(context, "✕", 16f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
        closeBtn.setPadding(ExtraSettingsUi.dp(context, 8), ExtraSettingsUi.dp(context, 4), ExtraSettingsUi.dp(context, 4), ExtraSettingsUi.dp(context, 4));
        header.addView(closeBtn);
        root.addView(header);

        ScrollView scroll = new ScrollView(context);
        LinearLayout body = ExtraSettingsUi.vertical(context);

        // 状态信息卡
        LinearLayout infoCard = ExtraSettingsUi.vertical(context);
        infoCard.setBackground(makeRoundedBox(context, ExtraSettingsUi.COLOR_SURFACE_VARIANT, TabletThemeManager.subtleStroke(), 14));
        int ip = ExtraSettingsUi.dp(context, 14);
        infoCard.setPadding(ip, ip, ip, ip);

        boolean signedIn = auth != null && auth.signedIn;
        String acctLabel = signedIn
            ? (TextUtils.isEmpty(auth.accountName) ? "已登录 Steam" : auth.accountName)
            : TabletUiHelper.tr(context, "未登录 Steam 账号", "未登入 Steam 帳號", "Not signed in");
        addMetaLine(context, infoCard, TabletUiHelper.tr(context, "Steam 账号", "Steam 帳號", "Account"), acctLabel, signedIn ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_MUTED);
        addMetaLine(context, infoCard, TabletUiHelper.tr(context, "上次云同步", "上次雲同步", "Last cloud sync"),
            (signedIn && auth.lastSyncMs > 0L) ? formatTimeFull(auth.lastSyncMs) : TabletUiHelper.tr(context, "暂无记录", "暫無紀錄", "None"),
            ExtraSettingsUi.COLOR_ON_SURFACE);
        addMetaLine(context, infoCard, TabletUiHelper.tr(context, "本地累计游玩", "本機累計遊玩", "Local playtime"),
            formatDurationFull(stats.totalPlayMs), ExtraSettingsUi.COLOR_ON_SURFACE);
        if (stats.lastSessionMs >= 5000L) {
            addMetaLine(context, infoCard, TabletUiHelper.tr(context, "上次会话时长", "上次會話時長", "Last session"),
                formatDurationFull(stats.lastSessionMs), ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
        }
        String presenceLabel = stats.blocked
            ? TabletUiHelper.tr(context, "检测到其他设备游玩（暂停上报）", "偵測到其他裝置遊玩（暫停回報）", "Blocked by another device")
            : stats.lastState;
        if (!TextUtils.isEmpty(stats.lastError)) {
            presenceLabel = presenceLabel + " · " + stats.lastError;
        }
        addMetaLine(context, infoCard, TabletUiHelper.tr(context, "状态上报诊断", "狀態回報診斷", "Presence status"),
            presenceLabel, stats.blocked ? ExtraSettingsUi.COLOR_WARNING : ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);

        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        icLp.topMargin = ExtraSettingsUi.dp(context, 12);
        body.addView(infoCard, icLp);

        // 同步 Steam 游玩时间开关卡（默认关闭）
        LinearLayout swCard = ExtraSettingsUi.horizontal(context);
        swCard.setGravity(Gravity.CENTER_VERTICAL);
        swCard.setBackground(makeRoundedBox(context, ExtraSettingsUi.COLOR_SURFACE_VARIANT, TabletThemeManager.subtleStroke(), 14));
        swCard.setPadding(ip, ExtraSettingsUi.dp(context, 12), ip, ExtraSettingsUi.dp(context, 12));

        LinearLayout swInfo = ExtraSettingsUi.vertical(context);
        TextView swTitle = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "同步 Steam 游玩时间", "同步 Steam 遊玩時間", "Sync Steam playtime"),
            14f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        swInfo.addView(swTitle);
        TextView swDesc = ExtraSettingsUi.caption(
            context,
            TabletUiHelper.tr(
                context,
                "游戏运行期间上报在线状态，PC 同时游玩可能互相顶号，默认关闭。",
                "遊戲執行期間回報線上狀態，PC 同時遊玩可能互相頂號，預設關閉。",
                "Reports playing status while in-game. Off by default to avoid PC session conflicts."
            )
        );
        swDesc.setMaxLines(3);
        LinearLayout.LayoutParams sdLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sdLp.topMargin = ExtraSettingsUi.dp(context, 2);
        swInfo.addView(swDesc, sdLp);
        swCard.addView(swInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialSwitch sw = new MaterialSwitch(context);
        sw.setChecked(stats.enabled);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                TabletSteamPresenceService.setEnabled(context, isChecked);
                TabletHaptics.vibrateToggle(context);
                refreshAll(context);
            }
        });
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.setMarginStart(ExtraSettingsUi.dp(context, 10));
        swCard.addView(sw, swLp);

        LinearLayout.LayoutParams scCardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scCardLp.topMargin = ExtraSettingsUi.dp(context, 10);
        body.addView(swCard, scCardLp);

        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        root.addView(scroll, scLp);

        // 底部双主按钮
        LinearLayout actions = ExtraSettingsUi.horizontal(context);
        final MaterialButton testBtn = makeActionButton(
            context,
            TabletUiHelper.tr(context, "测试连接", "測試連線", "Test connection"),
            Color.argb(46, 143, 150, 165),
            ExtraSettingsUi.COLOR_ON_SURFACE
        );
        testBtn.setEnabled(signedIn);
        actions.addView(testBtn, new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(context, 42), 1f));

        MaterialButton cloudBtn = makeActionButton(
            context,
            signedIn
                ? TabletUiHelper.tr(context, "云存档管理", "雲存檔管理", "Manage cloud")
                : TabletUiHelper.tr(context, "登录 Steam", "登入 Steam", "Sign in Steam"),
            ExtraSettingsUi.COLOR_PRIMARY,
            ExtraSettingsUi.COLOR_ON_PRIMARY
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ExtraSettingsUi.dp(context, 42), 1f);
        cLp.setMarginStart(ExtraSettingsUi.dp(context, 10));
        actions.addView(cloudBtn, cLp);

        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = ExtraSettingsUi.dp(context, 14);
        root.addView(actions, actLp);

        final AlertDialog dialog;
        try {
            dialog = new MaterialAlertDialogBuilder(context).setView(root).show();
        } catch (Throwable ignored) {
            return;
        }
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        cloudBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openSteamAccount(context);
            }
        });
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testBtn.setEnabled(false);
                testBtn.setText(TabletUiHelper.tr(context, "连接中…", "連線中…", "Testing…"));
                TabletSteamPresenceService.testConnectionAsync(context, new TabletSteamPresenceService.TestCallback() {
                    @Override
                    public void onComplete(boolean success, String message) {
                        testBtn.setEnabled(true);
                        testBtn.setText(TabletUiHelper.tr(context, "测试连接", "測試連線", "Test connection"));
                        refreshAll(context);
                        if (context instanceof Activity) {
                            Activity a = (Activity) context;
                            if (a.isFinishing() || a.isDestroyed()) {
                                return;
                            }
                        }
                        try {
                            new MaterialAlertDialogBuilder(context)
                                .setTitle(success ? "Steam 连接正常" : "Steam 连接测试失败")
                                .setMessage(message)
                                .setPositiveButton(android.R.string.ok, null)
                                .show();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        });
    }

    private static void addMetaLine(Context ctx, LinearLayout parent, String label, String value, int valueColor) {
        LinearLayout row = ExtraSettingsUi.horizontal(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = ExtraSettingsUi.caption(ctx, label);
        k.setTextColor(ExtraSettingsUi.COLOR_MUTED);
        LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(ExtraSettingsUi.dp(ctx, 88), ViewGroup.LayoutParams.WRAP_CONTENT);
        row.addView(k, kLp);

        TextView v = ExtraSettingsUi.text(ctx, value, 12.5f, valueColor, Typeface.NORMAL);
        v.setMaxLines(2);
        v.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (parent.getChildCount() > 0) {
            rLp.topMargin = ExtraSettingsUi.dp(ctx, 6);
        }
        parent.addView(row, rLp);
    }

    private static MaterialButton makeActionButton(Context ctx, String label, int bgColor, int textColor) {
        MaterialButton btn = new MaterialButton(ctx);
        btn.setText(label);
        btn.setTextSize(13f);
        btn.setAllCaps(false);
        btn.setTextColor(textColor);
        btn.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        btn.setCornerRadius(ExtraSettingsUi.dp(ctx, 999));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        return btn;
    }

    private static GradientDrawable makeRoundedBox(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fillColor);
        bg.setStroke(ExtraSettingsUi.dp(ctx, 1), strokeColor);
        bg.setCornerRadius(ExtraSettingsUi.dp(ctx, radiusDp));
        return bg;
    }

    private static void openSteamAccount(Context context) {
        try {
            if (context instanceof GameSettingsActivity) {
                ((GameSettingsActivity) context).openSteamAccount();
                return;
            }
            Intent intent = new Intent();
            intent.setClassName(context.getPackageName(), "com.godot.game.SteamAccountActivity");
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    private static String formatDurationShort(long ms) {
        if (ms < 60000L) {
            return ms > 0L ? "<1m" : "0m";
        }
        long totalMin = ms / 60000L;
        long h = totalMin / 60L;
        long m = totalMin % 60L;
        if (h > 0L) {
            return h + "h " + m + "m";
        }
        return m + "m";
    }

    private static String formatDurationFull(long ms) {
        if (ms <= 0L) {
            return "0 分钟";
        }
        long totalMin = ms / 60000L;
        if (totalMin < 1L) {
            return "<1 分钟";
        }
        long h = totalMin / 60L;
        long m = totalMin % 60L;
        return h > 0L ? (h + " 小时 " + m + " 分钟") : (m + " 分钟");
    }

    private static String formatTimeShort(long ms) {
        try {
            return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ms));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String formatTimeFull(long ms) {
        try {
            return new SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(new Date(ms));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static final class AuthSnapLite {
        final boolean signedIn;
        final String accountName;
        final long lastSyncMs;

        AuthSnapLite(boolean signedIn, String accountName, long lastSyncMs) {
            this.signedIn = signedIn;
            this.accountName = accountName;
            this.lastSyncMs = lastSyncMs;
        }
    }

    private static AuthSnapLite readAuthSnapshotReflect(Context context) {
        try {
            Class<?> store = Class.forName("com.godot.game.steam.auth.SteamAuthStore");
            Object snap = store.getMethod("readSnapshot", Context.class).invoke(null, context);
            if (snap == null) {
                return null;
            }
            boolean configured = Boolean.TRUE.equals(snap.getClass().getField("refreshTokenConfigured").get(snap));
            String account = String.valueOf(snap.getClass().getField("accountName").get(snap));
            if ("null".equals(account)) {
                account = "";
            }
            long lastPull = snap.getClass().getField("lastPullAtMs").getLong(snap);
            long lastPush = snap.getClass().getField("lastPushAtMs").getLong(snap);
            return new AuthSnapLite(configured, account.trim(), Math.max(lastPull, lastPush));
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 宽屏平板下将「账号安全」底部按钮整合为单行 3 等宽按钮 + 右下紧凑「安全说明」。 */
    public static void compactSecurityActions(
        Context context,
        View loginBtn,
        View verifyBtn,
        View logoutBtn,
        View safetyBtn
    ) {
        if (context == null || !ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        try {
            if (logoutBtn != null && loginBtn != null && loginBtn.getParent() instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) loginBtn.getParent();
                if (logoutBtn.getParent() instanceof ViewGroup) {
                    ((ViewGroup) logoutBtn.getParent()).removeView(logoutBtn);
                }
                if (loginBtn.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) loginBtn.getLayoutParams();
                    lp.width = 0;
                    lp.weight = 1f;
                    lp.setMarginStart(0);
                    loginBtn.setLayoutParams(lp);
                }
                if (verifyBtn != null && verifyBtn.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) verifyBtn.getLayoutParams();
                    lp.width = 0;
                    lp.weight = 1f;
                    lp.setMarginStart(ExtraSettingsUi.dp(context, 10));
                    verifyBtn.setLayoutParams(lp);
                }
                LinearLayout.LayoutParams loLp = new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                );
                loLp.setMarginStart(ExtraSettingsUi.dp(context, 10));
                loLp.topMargin = 0;
                row.addView(logoutBtn, loLp);
            }
            if (safetyBtn != null && safetyBtn.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams sLp = (LinearLayout.LayoutParams) safetyBtn.getLayoutParams();
                sLp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                sLp.gravity = Gravity.END;
                safetyBtn.setLayoutParams(sLp);
                safetyBtn.setPadding(ExtraSettingsUi.dp(context, 18), 0, ExtraSettingsUi.dp(context, 18), 0);
            }
        } catch (Throwable ignored) {
        }
    }
}
