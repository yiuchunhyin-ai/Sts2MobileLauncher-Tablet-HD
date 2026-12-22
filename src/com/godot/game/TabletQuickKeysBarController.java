package com.godot.game;

import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.godotengine.godot.Godot;
import org.godotengine.godot.input.GodotInputHandler;
import org.json.JSONArray;

public final class TabletQuickKeysBarController {
    public static final class QuickKeyDef {
        public final int keyCode;
        public final String label;
        public final String descZh;
        public final String descEn;

        public QuickKeyDef(int keyCode, String label, String descZh, String descEn) {
            this.keyCode = keyCode;
            this.label = label;
            this.descZh = descZh;
            this.descEn = descEn;
        }
    }

    private static final String PREFS = "tablet_quick_keys";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_COLLAPSED = "collapsed";
    private static final String KEY_ALPHA = "alpha_pct";
    private static final String KEY_POS_X = "pos_x";
    private static final String KEY_POS_Y = "pos_y";
    private static final String KEY_SLOTS = "slots_json";
    private static final int MAX_KEYS = 6;

    private static final QuickKeyDef[] KEY_CATALOG = new QuickKeyDef[] {
        new QuickKeyDef(KeyEvent.KEYCODE_SPACE, "Space", "结束回合/确认", "End Turn / Confirm"),
        new QuickKeyDef(KeyEvent.KEYCODE_E, "E", "查看抽牌堆", "Draw Pile"),
        new QuickKeyDef(KeyEvent.KEYCODE_D, "D", "查看弃牌堆", "Discard Pile"),
        new QuickKeyDef(KeyEvent.KEYCODE_X, "X", "查看消耗堆", "Exhaust Pile"),
        new QuickKeyDef(KeyEvent.KEYCODE_M, "M", "打开地图", "Toggle Map"),
        new QuickKeyDef(KeyEvent.KEYCODE_ESCAPE, "Esc", "菜单/取消", "Menu / Back"),
        new QuickKeyDef(KeyEvent.KEYCODE_ENTER, "Enter", "回车确认", "Enter"),
        new QuickKeyDef(KeyEvent.KEYCODE_TAB, "Tab", "切换/预览", "Tab"),
        new QuickKeyDef(KeyEvent.KEYCODE_1, "1", "数字 1", "Key 1"),
        new QuickKeyDef(KeyEvent.KEYCODE_2, "2", "数字 2", "Key 2"),
        new QuickKeyDef(KeyEvent.KEYCODE_3, "3", "数字 3", "Key 3"),
        new QuickKeyDef(KeyEvent.KEYCODE_4, "4", "数字 4", "Key 4"),
        new QuickKeyDef(KeyEvent.KEYCODE_5, "5", "数字 5", "Key 5"),
        new QuickKeyDef(KeyEvent.KEYCODE_F1, "F1", "Mod 热键 F1", "Mod F1"),
        new QuickKeyDef(KeyEvent.KEYCODE_F2, "F2", "Mod 热键 F2", "Mod F2"),
        new QuickKeyDef(KeyEvent.KEYCODE_F3, "F3", "Mod 热键 F3", "Mod F3"),
        new QuickKeyDef(KeyEvent.KEYCODE_DPAD_UP, "↑", "方向上", "Up"),
        new QuickKeyDef(KeyEvent.KEYCODE_DPAD_DOWN, "↓", "方向下", "Down"),
        new QuickKeyDef(KeyEvent.KEYCODE_DPAD_LEFT, "←", "方向左", "Left"),
        new QuickKeyDef(KeyEvent.KEYCODE_DPAD_RIGHT, "→", "方向右", "Right")
    };

    private static View activeBar;
    private static FrameLayout activeRoot;

    private TabletQuickKeysBarController() {
    }

    public static void attach(FrameLayout overlayRoot, final GodotApp activity) {
        detach();
        if (overlayRoot == null || activity == null) {
            return;
        }
        if (!isEnabled(activity)) {
            return;
        }
        activeRoot = overlayRoot;

        final LinearLayout bar = ExtraSettingsUi.horizontal(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int padH = ExtraSettingsUi.dp(activity, 8);
        int padV = ExtraSettingsUi.dp(activity, 5);
        bar.setPadding(padH, padV, padH, padV);
        bar.setBackground(TabletUiHelper.makeRoundedBg(
            Color.argb(225, 22, 26, 30),
            Color.argb(140, 125, 210, 165),
            ExtraSettingsUi.dp(activity, 1),
            ExtraSettingsUi.dp(activity, 999)
        ));
        bar.setElevation(ExtraSettingsUi.dp(activity, 6));
        bar.setAlpha(getAlphaPercent(activity) / 100f);

        activeBar = bar;
        rebuildBarChildren(activity, bar);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        overlayRoot.addView(bar, lp);

        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        float savedX = prefs.getFloat(KEY_POS_X, -1f);
        float savedY = prefs.getFloat(KEY_POS_Y, -1f);
        if (savedX >= 0f && savedY >= 0f) {
            bar.setX(savedX);
            bar.setY(savedY);
        } else {
            bar.setX(ExtraSettingsUi.dp(activity, 18));
            bar.setY(ExtraSettingsUi.dp(activity, 96));
        }

        overlayRoot.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                clampPosition(bar, v);
            }
        });
        bar.post(new Runnable() {
            @Override
            public void run() {
                clampPosition(bar, overlayRoot);
            }
        });
    }

    public static void detach() {
        if (activeRoot != null && activeBar != null) {
            activeRoot.removeView(activeBar);
        }
        activeBar = null;
        activeRoot = null;
    }

    private static void rebuildBarChildren(final GodotApp activity, final LinearLayout bar) {
        bar.removeAllViews();
        final boolean collapsed = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_COLLAPSED, false);

        TextView grip = ExtraSettingsUi.text(
            activity,
            collapsed ? "⌨ 展开" : "⋮",
            12f,
            Color.rgb(160, 235, 190),
            Typeface.BOLD
        );
        grip.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4));
        attachDragAndToggle(activity, bar, grip);
        bar.addView(grip);

        if (collapsed) {
            return;
        }

        List<QuickKeyDef> keys = loadActiveKeys(activity);
        for (int i = 0; i < keys.size(); i++) {
            final QuickKeyDef kd = keys.get(i);
            TextView keyBtn = ExtraSettingsUi.text(activity, kd.label, 12.5f, Color.WHITE, Typeface.BOLD);
            keyBtn.setSingleLine(true);
            keyBtn.setGravity(Gravity.CENTER);
            keyBtn.setMinWidth(ExtraSettingsUi.dp(activity, 34));
            keyBtn.setPadding(ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 5), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 5));
            keyBtn.setBackground(TabletUiHelper.makeRoundedBg(
                Color.argb(215, 42, 50, 56),
                Color.argb(110, 180, 200, 195),
                ExtraSettingsUi.dp(activity, 1),
                ExtraSettingsUi.dp(activity, 12)
            ));
            keyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    v.animate().scaleX(0.90f).scaleY(0.90f).setDuration(60).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            v.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                        }
                    }).start();
                    dispatchKeyCode(activity, kd.keyCode);
                }
            });
            keyBtn.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showConfigDialog(activity, new Runnable() {
                        @Override
                        public void run() {
                            if (activeBar instanceof LinearLayout) {
                                if (!isEnabled(activity)) {
                                    detach();
                                } else {
                                    activeBar.setAlpha(getAlphaPercent(activity) / 100f);
                                    rebuildBarChildren(activity, (LinearLayout) activeBar);
                                }
                            }
                        }
                    });
                    return true;
                }
            });
            LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            kLp.setMarginStart(ExtraSettingsUi.dp(activity, 5));
            bar.addView(keyBtn, kLp);
        }

        TextView gear = ExtraSettingsUi.text(activity, "⚙", 12.5f, Color.rgb(190, 205, 200), Typeface.BOLD);
        gear.setPadding(ExtraSettingsUi.dp(activity, 7), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 4));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfigDialog(activity, new Runnable() {
                    @Override
                    public void run() {
                        if (activeBar instanceof LinearLayout) {
                            if (!isEnabled(activity)) {
                                detach();
                            } else {
                                activeBar.setAlpha(getAlphaPercent(activity) / 100f);
                                rebuildBarChildren(activity, (LinearLayout) activeBar);
                            }
                        }
                    }
                });
            }
        });
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.setMarginStart(ExtraSettingsUi.dp(activity, 4));
        bar.addView(gear, gLp);
    }

    private static void attachDragAndToggle(final GodotApp activity, final LinearLayout bar, View handle) {
        final float touchSlop = ExtraSettingsUi.dp(activity, 8);
        handle.setOnTouchListener(new View.OnTouchListener() {
            float downRawX, downRawY, startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = ev.getRawX();
                        downRawY = ev.getRawY();
                        startX = bar.getX();
                        startY = bar.getY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = ev.getRawX() - downRawX;
                        float dy = ev.getRawY() - downRawY;
                        if (!moved && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                            moved = true;
                        }
                        if (moved) {
                            bar.setX(startX + dx);
                            bar.setY(startY + dy);
                            clampPosition(bar, activeRoot);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                .edit()
                                .putFloat(KEY_POS_X, bar.getX())
                                .putFloat(KEY_POS_Y, bar.getY())
                                .apply();
                        } else {
                            SharedPreferences p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                            boolean next = !p.getBoolean(KEY_COLLAPSED, false);
                            p.edit().putBoolean(KEY_COLLAPSED, next).apply();
                            rebuildBarChildren(activity, bar);
                            bar.post(new Runnable() {
                                @Override
                                public void run() {
                                    clampPosition(bar, activeRoot);
                                }
                            });
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private static void clampPosition(View bar, View parent) {
        if (bar == null || parent == null) {
            return;
        }
        int pw = parent.getWidth();
        int ph = parent.getHeight();
        int bw = bar.getWidth();
        int bh = bar.getHeight();
        if (pw <= 0 || ph <= 0 || bw <= 0 || bh <= 0) {
            return;
        }
        float maxX = Math.max(0f, pw - bw);
        float maxY = Math.max(0f, ph - bh);
        float cx = Math.max(0f, Math.min(maxX, bar.getX()));
        float cy = Math.max(0f, Math.min(maxY, bar.getY()));
        if (cx != bar.getX()) bar.setX(cx);
        if (cy != bar.getY()) bar.setY(cy);
    }

    public static void dispatchKeyCode(GodotApp activity, int keyCode) {
        if (activity == null || keyCode == 0) {
            return;
        }
        Godot godot = activity.getGodot();
        GodotInputHandler handler = BuiltinKeyboardDispatcher.resolveHandler(godot);
        if (handler == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0);
        KeyEvent up = KeyEvent.changeAction(down, KeyEvent.ACTION_UP);
        try {
            handler.onKeyDown(keyCode, down);
            handler.onKeyUp(keyCode, up);
        } catch (RuntimeException ignored) {
        }
    }

    // --- Settings Page Entry (Portrait + Landscape) ---

    public static void appendSettingsRow(final Context context, LinearLayout container) {
        if (context == null || container == null) {
            return;
        }
        com.google.android.material.card.MaterialCardView rowCard = ExtraSettingsUi.card(context);
        rowCard.setRadius(ExtraSettingsUi.dp(context, 16));
        rowCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        rowCard.setStrokeWidth(0);
        rowCard.setClickable(true);
        rowCard.setFocusable(true);
        LinearLayout inner = ExtraSettingsUi.cardContent(context, rowCard);
        int ph = ExtraSettingsUi.dp(context, 14);
        int pv = ExtraSettingsUi.dp(context, 12);
        inner.setPadding(ph, pv, ph, pv);

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.ImageView icon = ExtraSettingsUi.icon(
            context,
            R.drawable.ic_keyboard_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            22
        );
        row.addView(icon);

        LinearLayout textCol = ExtraSettingsUi.vertical(context);
        TextView title = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "局内自定义浮动快捷键条", "局內自訂浮動快捷鍵列", "In-Game Quick Keys Bar"),
            15f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        );
        textCol.addView(title);

        final TextView subtitle = ExtraSettingsUi.caption(context, buildStatusSummary(context));
        textCol.addView(subtitle);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(context, 12));
        tLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
        row.addView(textCol, tLp);

        TextView action = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "配置 ›", "設定 ›", "Config ›"),
            13f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        action.setSingleLine(true);
        row.addView(action);
        inner.addView(row);

        rowCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfigDialog(context, new Runnable() {
                    @Override
                    public void run() {
                        subtitle.setText(buildStatusSummary(context));
                    }
                });
            }
        });
        ExtraSettingsUi.addSmallSpacing(container, rowCard);
    }

    private static String buildStatusSummary(Context ctx) {
        boolean on = isEnabled(ctx);
        List<QuickKeyDef> keys = loadActiveKeys(ctx);
        StringBuilder labels = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) labels.append(" / ");
            labels.append(keys.get(i).label);
        }
        return (on
            ? TabletUiHelper.tr(ctx, "已开启", "已開啟", "Enabled")
            : TabletUiHelper.tr(ctx, "已关闭", "已關閉", "Disabled"))
            + " · " + labels.toString();
    }

    public static void showConfigDialog(final Context ctx, final Runnable onSaved) {
        if (ctx == null) {
            return;
        }
        final SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final boolean[] enabledState = new boolean[] { isEnabled(ctx) };
        final int[] alphaState = new int[] { getAlphaPercent(ctx) };
        final Set<Integer> selectedCodes = new LinkedHashSet<>(loadSelectedCodes(ctx));

        LinearLayout root = ExtraSettingsUi.vertical(ctx);
        root.setPadding(ExtraSettingsUi.dp(ctx, 20), ExtraSettingsUi.dp(ctx, 10), ExtraSettingsUi.dp(ctx, 20), 0);

        CheckBox enableCb = new CheckBox(ctx);
        enableCb.setText(TabletUiHelper.tr(ctx, "在游戏画面显示可拖拽浮动快捷键条", "在遊戲畫面顯示可拖曳浮動快捷鍵列", "Show draggable quick keys bar in-game"));
        enableCb.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        enableCb.setChecked(enabledState[0]);
        enableCb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enabledState[0] = ((CheckBox) v).isChecked();
            }
        });
        root.addView(enableCb);

        final CheckBox alphaCb = new CheckBox(ctx);
        alphaCb.setText(TabletUiHelper.tr(ctx, "高透明度模式（60% 半透明减少遮挡）", "高透明度模式（60% 半透明減少遮擋）", "Translucent mode (60% opacity)"));
        alphaCb.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        alphaCb.setChecked(alphaState[0] <= 65);
        alphaCb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                alphaState[0] = ((CheckBox) v).isChecked() ? 60 : 88;
            }
        });
        root.addView(alphaCb);

        TextView limitHint = ExtraSettingsUi.caption(
            ctx,
            TabletUiHelper.tr(ctx, "勾选最多 " + MAX_KEYS + " 颗快捷键（长按局内按键也可随时修改）：", "勾選最多 " + MAX_KEYS + " 顆快捷鍵：", "Select up to " + MAX_KEYS + " keys:")
        );
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = ExtraSettingsUi.dp(ctx, 8);
        root.addView(limitHint, hLp);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout list = ExtraSettingsUi.vertical(ctx);
        scroll.addView(list);
        for (int i = 0; i < KEY_CATALOG.length; i++) {
            final QuickKeyDef def = KEY_CATALOG[i];
            final CheckBox cb = new CheckBox(ctx);
            cb.setText(def.label + "  —  " + TabletUiHelper.tr(ctx, def.descZh, def.descZh, def.descEn));
            cb.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            cb.setChecked(selectedCodes.contains(def.keyCode));
            cb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean now = ((CheckBox) v).isChecked();
                    if (now) {
                        if (selectedCodes.size() >= MAX_KEYS) {
                            ((CheckBox) v).setChecked(false);
                            return;
                        }
                        selectedCodes.add(def.keyCode);
                    } else {
                        selectedCodes.remove(def.keyCode);
                    }
                }
            });
            list.addView(cb);
        }

        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ExtraSettingsUi.dp(ctx, 250));
        scLp.topMargin = ExtraSettingsUi.dp(ctx, 6);
        root.addView(scroll, scLp);

        new MaterialAlertDialogBuilder(ctx)
            .setTitle(TabletUiHelper.tr(ctx, "局内快捷键条配置", "局內快捷鍵列設定", "Quick Keys Config"))
            .setView(root)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(TabletUiHelper.tr(ctx, "恢复默认组", "恢復預設組", "Reset Default"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    prefs.edit().remove(KEY_SLOTS).putBoolean(KEY_ENABLED, true).putInt(KEY_ALPHA, 88).apply();
                    if (onSaved != null) onSaved.run();
                }
            })
            .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    JSONArray arr = new JSONArray();
                    for (Integer code : selectedCodes) {
                        arr.put(code);
                    }
                    prefs.edit()
                        .putBoolean(KEY_ENABLED, enabledState[0])
                        .putInt(KEY_ALPHA, alphaState[0])
                        .putString(KEY_SLOTS, arr.toString())
                        .apply();
                    if (onSaved != null) onSaved.run();
                }
            })
            .show();
    }

    public static boolean isEnabled(Context ctx) {
        return ctx != null && ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true);
    }

    private static int getAlphaPercent(Context ctx) {
        return ctx != null ? ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ALPHA, 88) : 88;
    }

    private static List<Integer> loadSelectedCodes(Context ctx) {
        List<Integer> codes = new ArrayList<>();
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SLOTS, "");
        if (!raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    int code = Integer.parseInt(arr.optString(i, "0"));
                    if (code > 0 && codes.size() < MAX_KEYS) {
                        codes.add(code);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (codes.isEmpty()) {
            codes.add(KeyEvent.KEYCODE_SPACE);
            codes.add(KeyEvent.KEYCODE_E);
            codes.add(KeyEvent.KEYCODE_D);
            codes.add(KeyEvent.KEYCODE_X);
            codes.add(KeyEvent.KEYCODE_M);
            codes.add(KeyEvent.KEYCODE_ESCAPE);
        }
        return codes;
    }

    private static List<QuickKeyDef> loadActiveKeys(Context ctx) {
        List<Integer> codes = loadSelectedCodes(ctx);
        List<QuickKeyDef> out = new ArrayList<>();
        for (Integer code : codes) {
            for (QuickKeyDef def : KEY_CATALOG) {
                if (def.keyCode == code) {
                    out.add(def);
                    break;
                }
            }
        }
        return out;
    }
}
