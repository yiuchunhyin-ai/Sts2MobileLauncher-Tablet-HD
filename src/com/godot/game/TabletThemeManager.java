package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.navigationrail.NavigationRailView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

/**
 * 双维主题引擎 v1.5.0（打磨版）：
 * - 外观模式：跟随系统（默认）/ 浅色（白天）/ 深色（夜间）—— 行内胶囊直选，零弹窗；
 * - 6 套原创配色：森屿翠（默认）/ 赤陶绯 / 松苔绿 / 琥珀金 / 暮山紫 / 晴空蓝 —— 行内色点直选，零弹窗；
 * - 修复样式名点号查找（Theme.Sts2ExtraSettings.<color>.<light|dark>），全站弹窗 / 抽屉 / 开关同步生效；
 * - 维护每个 Activity 的主题签名，onResume 时若变化自动 recreate()（彻底解决工坊残留旧主题）。
 */
public final class TabletThemeManager {
    private static final String TAG = "Sts2Theme";
    private static final String PREFS = "tablet_display_prefs";
    private static final String KEY_MODE = "theme_mode";
    private static final String KEY_COLOR = "theme_color";

    public static final String MODE_FOLLOW_SYSTEM = "follow_system";
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";

    public static final String COLOR_SPIRE_GREEN = "spire_green";
    public static final String COLOR_IRONCLAD_RED = "ironclad_red";
    public static final String COLOR_SILENT_EMERALD = "silent_emerald";
    public static final String COLOR_DEFECT_GOLD = "defect_gold";
    public static final String COLOR_WATCHER_VIOLET = "watcher_violet";
    public static final String COLOR_COLORLESS_BLUE = "colorless_blue";

    public static final String[] COLOR_KEYS = new String[] {
        COLOR_SPIRE_GREEN,
        COLOR_IRONCLAD_RED,
        COLOR_SILENT_EMERALD,
        COLOR_DEFECT_GOLD,
        COLOR_WATCHER_VIOLET,
        COLOR_COLORLESS_BLUE
    };

    public static final int[] COLOR_SEEDS = new int[] {
        0xFF2E8B99, // 玄岩青（默认）
        0xFFC24A4A, // 赤陶绯
        0xFF3F8A4B, // 松苔绿
        0xFFD2A72E, // 琥珀金
        0xFF6F4C93, // 暮山紫
        0xFF2196F3  // 晴空蓝
    };

    private static final WeakHashMap<Activity, String> APPLIED_SIG = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> APPLIED_DARK = new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> SECONDARY_ACTIVITIES = new WeakHashMap<>();
    private static volatile boolean currentDark = true;
    private static volatile String currentColorKey = COLOR_SPIRE_GREEN;
    private static volatile boolean initialized = false;
    private static volatile boolean sPendingReopenSettings = false;
    private static volatile boolean sThemeRecreating = false;
    private static volatile boolean sReadinessDone = false;
    private static volatile Bitmap sTransitionSnapshot = null;
    private static volatile boolean sOverlayReleaseScheduled = false;
    private static WeakReference<ImageView> sActiveOverlayRef = null;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private TabletThemeManager() {
    }

    public static String getMode(Context context) {
        if (context == null) {
            return MODE_FOLLOW_SYSTEM;
        }
        try {
            String v = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_MODE, MODE_FOLLOW_SYSTEM);
            if (MODE_LIGHT.equals(v) || MODE_DARK.equals(v) || MODE_FOLLOW_SYSTEM.equals(v)) {
                return v;
            }
        } catch (Throwable ignored) {
        }
        return MODE_FOLLOW_SYSTEM;
    }

    public static void setMode(Context context, String mode) {
        if (context == null) {
            return;
        }
        String normalized = (MODE_LIGHT.equals(mode) || MODE_DARK.equals(mode)) ? mode : MODE_FOLLOW_SYSTEM;
        try {
            context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MODE, normalized)
                .apply();
        } catch (Throwable ignored) {
        }
    }

    public static String getColorKey(Context context) {
        if (context == null) {
            return COLOR_SPIRE_GREEN;
        }
        try {
            String v = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_COLOR, COLOR_SPIRE_GREEN);
            for (String k : COLOR_KEYS) {
                if (k.equals(v)) {
                    return k;
                }
            }
        } catch (Throwable ignored) {
        }
        return COLOR_SPIRE_GREEN;
    }

    public static void setColorKey(Context context, String colorKey) {
        if (context == null) {
            return;
        }
        String normalized = COLOR_SPIRE_GREEN;
        for (String k : COLOR_KEYS) {
            if (k.equals(colorKey)) {
                normalized = k;
                break;
            }
        }
        try {
            context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_COLOR, normalized)
                .apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean resolveIsDark(Context context) {
        String mode = getMode(context);
        if (MODE_LIGHT.equals(mode)) {
            return false;
        }
        if (MODE_DARK.equals(mode)) {
            return true;
        }
        if (context == null) {
            return true;
        }
        try {
            int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return uiMode != Configuration.UI_MODE_NIGHT_NO;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static String currentSignature(Context context) {
        return getColorKey(context) + "|" + resolveIsDark(context);
    }

    public static boolean isDark() {
        return currentDark;
    }

    public static String getCurrentColorKey() {
        return currentColorKey;
    }

    public static int seedForKey(String key) {
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            if (COLOR_KEYS[i].equals(key)) {
                return COLOR_SEEDS[i];
            }
        }
        return COLOR_SEEDS[0];
    }

    /** 必须在 Activity.super.onCreate(savedInstanceState) 之前调用。 */
    public static void apply(Activity activity) {
        if (activity == null) {
            return;
        }
        boolean dark = resolveIsDark(activity);
        String colorKey = getColorKey(activity);
        String sig = colorKey + "|" + dark;
        applyTokens(colorKey, dark);
        APPLIED_DARK.put(activity, Boolean.valueOf(dark));
        APPLIED_SIG.put(activity, sig);
        String clsName = activity.getClass().getName();
        if (!clsName.endsWith(".GameSettingsActivity")) {
            SECONDARY_ACTIVITIES.put(activity, Boolean.TRUE);
        }
        try {
            int styleRes = resolveThemeStyle(activity, colorKey, dark);
            if (styleRes != 0) {
                activity.setTheme(styleRes);
                Log.i(TAG, "applied theme " + colorKey + (dark ? ".dark" : ".light") + " -> 0x" + Integer.toHexString(styleRes));
            } else {
                Log.w(TAG, "theme resource NOT found for " + colorKey + (dark ? ".dark" : ".light"));
            }
        } catch (Throwable t) {
            Log.w(TAG, "apply theme error", t);
        }
        applySystemBars(activity, dark);
    }

    /** 解析当前配色/明暗对应的 style 资源（点号命名优先，下划线命名兜底）。 */
    private static int resolveThemeStyle(Context context, String colorKey, boolean dark) {
        if (context == null) {
            return 0;
        }
        try {
            String dotName = "Theme.Sts2ExtraSettings." + colorKey + (dark ? ".dark" : ".light");
            int styleRes = context.getResources().getIdentifier(dotName, "style", context.getPackageName());
            if (styleRes == 0) {
                styleRes = context.getResources().getIdentifier(
                    "Theme_Sts2ExtraSettings_" + colorKey + (dark ? "_dark" : "_light"),
                    "style",
                    context.getPackageName()
                );
            }
            return styleRes;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 在 onResume 调用：若跨 Activity 返回时主题/日夜模式已改变，立即重建以同步全页色彩。 */
    public static boolean ensureThemeCurrent(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        String applied = APPLIED_SIG.get(activity);
        String now = currentSignature(activity);
        if (applied != null && !applied.equals(now)) {
            Log.i(TAG, "theme changed (" + applied + " -> " + now + "), recreating " + activity.getClass().getSimpleName());
            activity.recreate();
            return true;
        }
        if (applied == null) {
            applyTokens(getColorKey(activity), resolveIsDark(activity));
            refreshSystemBars(activity);
        }
        return false;
    }

    /** 供 SteamWorkshopActivity 等声明了 configChanges="uiMode" 的页面调用。 */
    public static void onConfigurationChanged(Activity activity, Configuration newConfig) {
        if (activity == null || newConfig == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (!MODE_FOLLOW_SYSTEM.equals(getMode(activity))) {
            return;
        }
        int uiMode = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean newDark = uiMode != Configuration.UI_MODE_NIGHT_NO;
        Boolean applied = APPLIED_DARK.get(activity);
        if (applied != null && applied.booleanValue() != newDark) {
            activity.recreate();
        }
    }

    public static void ensureTokens(Context context) {
        if (initialized) {
            return;
        }
        applyTokens(getColorKey(context), resolveIsDark(context));
    }

    /** 供各 Activity 在 enableEdgeToEdge 之后重新声明系统栏明暗与底色（修复状态栏图标不可见）。 */
    public static void refreshSystemBars(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        applySystemBars(activity, resolveIsDark(activity));
    }

    public static void applySystemBars(Activity activity, boolean dark) {
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return;
            }
            window.setBackgroundDrawable(new ColorDrawable(ExtraSettingsUi.COLOR_BACKGROUND));
            window.setStatusBarColor(ExtraSettingsUi.COLOR_BACKGROUND);
            window.setNavigationBarColor(ExtraSettingsUi.COLOR_SURFACE);
            View decor = window.getDecorView();
            if (decor != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int flags = decor.getSystemUiVisibility();
                if (dark) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                } else {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                }
                decor.setSystemUiVisibility(flags);
            }
            // Android 15+ 强制 edge-to-edge 后 setStatusBarColor 失效，需再用 compat 控制器声明一次明暗
            if (decor != null) {
                try {
                    androidx.core.view.WindowInsetsControllerCompat controller =
                        androidx.core.view.WindowCompat.getInsetsController(window, decor);
                    if (controller != null) {
                        controller.setAppearanceLightStatusBars(!dark);
                        controller.setAppearanceLightNavigationBars(!dark);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 显式给 MaterialSwitch 着色，确保 100% 跟随当前主题色而非回退绿色。 */
    public static void tintSwitch(MaterialSwitch sw) {
        if (sw == null) {
            return;
        }
        try {
            int[][] states = new int[][] {
                new int[] { android.R.attr.state_checked },
                new int[] {}
            };
            int thumbOn = ExtraSettingsUi.COLOR_ON_PRIMARY;
            int thumbOff = ExtraSettingsUi.COLOR_OUTLINE;
            int trackOn = ExtraSettingsUi.COLOR_PRIMARY;
            int trackOff = currentDark
                ? blend(ExtraSettingsUi.COLOR_SURFACE_VARIANT, Color.WHITE, 0.08f)
                : blend(ExtraSettingsUi.COLOR_SURFACE_VARIANT, Color.BLACK, 0.06f);
            sw.setThumbTintList(new ColorStateList(states, new int[] { thumbOn, thumbOff }));
            sw.setTrackTintList(new ColorStateList(states, new int[] { trackOn, trackOff }));
            sw.setTrackDecorationTintList(new ColorStateList(states, new int[] {
                Color.TRANSPARENT,
                withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 110 : 120)
            }));
        } catch (Throwable ignored) {
        }
    }

    /** 核心：依据种子色 + 日夜模式同步刷新 ExtraSettingsUi 与 GamePage 全部颜色 token。 */
    public static void applyTokens(String colorKey, boolean dark) {
        currentColorKey = colorKey != null ? colorKey : COLOR_SPIRE_GREEN;
        currentDark = dark;
        initialized = true;

        Palette p = computePalette(currentColorKey, dark);
        ExtraSettingsUi.COLOR_BACKGROUND = p.background;
        ExtraSettingsUi.COLOR_SURFACE = p.surface;
        ExtraSettingsUi.COLOR_SURFACE_CONTAINER = p.surfaceContainer;
        ExtraSettingsUi.COLOR_SURFACE_VARIANT = p.surfaceVariant;
        ExtraSettingsUi.COLOR_OUTLINE = p.outline;
        ExtraSettingsUi.COLOR_ON_SURFACE = p.onSurface;
        ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT = p.onSurfaceVariant;
        ExtraSettingsUi.COLOR_MUTED = p.muted;
        ExtraSettingsUi.COLOR_PRIMARY = p.primary;
        ExtraSettingsUi.COLOR_ON_PRIMARY = p.onPrimary;
        ExtraSettingsUi.COLOR_PRIMARY_CONTAINER = p.primaryContainer;
        ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER = p.onPrimaryContainer;
        ExtraSettingsUi.COLOR_SECONDARY_CONTAINER = p.secondaryContainer;
        ExtraSettingsUi.COLOR_WARNING = p.warning;
        ExtraSettingsUi.COLOR_ERROR = p.error;

        syncGamePageFields(p);
    }

    private static void syncGamePageFields(Palette p) {
        try {
            Class<?> gp = Class.forName("com.godot.game.GamePage");
            setStaticInt(gp, "COLOR_BACKGROUND", p.background);
            setStaticInt(gp, "COLOR_SURFACE", p.surface);
            setStaticInt(gp, "COLOR_SURFACE_CONTAINER", p.surfaceContainer);
            setStaticInt(gp, "COLOR_SURFACE_CONTAINER_HIGH", p.surfaceVariant);
            setStaticInt(gp, "COLOR_PRIMARY", p.primary);
            setStaticInt(gp, "COLOR_ON_PRIMARY", p.onPrimary);
            setStaticInt(gp, "COLOR_PRIMARY_CONTAINER", p.primaryContainer);
            setStaticInt(gp, "COLOR_ON_PRIMARY_CONTAINER", p.onPrimaryContainer);
            setStaticInt(gp, "COLOR_SECONDARY_CONTAINER", p.secondaryContainer);
            setStaticInt(gp, "COLOR_ON_SECONDARY_CONTAINER", p.onPrimaryContainer);
            setStaticInt(gp, "COLOR_ON_SURFACE", p.onSurface);
            setStaticInt(gp, "COLOR_ON_SURFACE_VARIANT", p.onSurfaceVariant);
            setStaticInt(gp, "COLOR_RIPPLE", withAlpha(p.primary, 0x44));
        } catch (Throwable ignored) {
        }
    }

    private static void setStaticInt(Class<?> cls, String fieldName, int value) {
        try {
            Field f = cls.getDeclaredField(fieldName);
            f.setAccessible(true);
            f.setInt(null, value);
        } catch (Throwable ignored) {
        }
    }

    public static final class Palette {
        public int background;
        public int surface;
        public int surfaceContainer;
        public int surfaceVariant;
        public int outline;
        public int onSurface;
        public int onSurfaceVariant;
        public int muted;
        public int primary;
        public int onPrimary;
        public int primaryContainer;
        public int onPrimaryContainer;
        public int secondaryContainer;
        public int warning;
        public int error;
    }

    public static Palette computePalette(String colorKey, boolean dark) {
        Palette p = new Palette();
        int seed = seedForKey(colorKey);
        if (dark) {
            int darkBase = 0xFF101218;
            int darkOnBase = 0xFFEDEFF4;
            int darkOutlineBase = 0xFF7B8292;
            p.background = blend(seed, darkBase, 0.90f);
            p.surface = blend(seed, 0xFF171A22, 0.86f);
            p.surfaceContainer = blend(seed, 0xFF1E222B, 0.84f);
            p.surfaceVariant = blend(seed, 0xFF282D39, 0.80f);
            p.outline = blend(darkOutlineBase, seed, 0.24f);
            p.onSurface = blend(darkOnBase, seed, 0.05f);
            p.onSurfaceVariant = blend(0xFFC2C7D3, seed, 0.14f);
            p.muted = blend(0xFF9097A6, seed, 0.12f);
            p.primary = blend(seed, Color.WHITE, 0.44f);
            p.onPrimary = luminance(p.primary) > 0.44f ? 0xFF15171C : Color.WHITE;
            p.primaryContainer = blend(seed, darkBase, 0.46f);
            p.onPrimaryContainer = blend(seed, Color.WHITE, 0.84f);
            p.secondaryContainer = blend(seed, 0xFF2E3340, 0.72f);
            p.warning = Color.rgb(0xff, 0xc9, 0x6f);
            p.error = Color.rgb(0xff, 0xb4, 0xab);
        } else {
            int lightBase = 0xFFF7F8FC;
            int lightOnBase = 0xFF1A1D24;
            int lightOutlineBase = 0xFF737986;
            p.background = blend(seed, lightBase, 0.95f);
            p.surface = blend(seed, Color.WHITE, 0.92f);
            p.surfaceContainer = blend(seed, Color.WHITE, 0.96f);
            p.surfaceVariant = blend(seed, 0xFFE9ECF3, 0.86f);
            p.outline = blend(lightOutlineBase, seed, 0.24f);
            p.onSurface = blend(lightOnBase, seed, 0.06f);
            p.onSurfaceVariant = blend(0xFF454B57, seed, 0.16f);
            p.muted = blend(0xFF666D7C, seed, 0.12f);
            p.primary = adjustForLightPrimary(seed);
            p.onPrimary = luminance(p.primary) > 0.48f ? 0xFF171A20 : Color.WHITE;
            p.primaryContainer = blend(seed, Color.WHITE, 0.80f);
            p.onPrimaryContainer = blend(seed, 0xFF11151B, 0.62f);
            p.secondaryContainer = blend(seed, 0xFFE8ECF4, 0.80f);
            p.warning = Color.rgb(0xB2, 0x6A, 0x00);
            p.error = Color.rgb(0xBA, 0x1A, 0x1A);
        }
        return p;
    }

    // --- 语义色辅助（全局统一边框、底色、波纹、高亮） ---

    /** 全站主卡片统一柔和发丝边框（替代原本 100% 不透明生硬硬框）。 */
    public static int cardBorderColor() {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 42 : 34);
    }

    /** 首页右侧统计卡 / 底部功能按钮等嵌套面板统一清晰细边框。 */
    public static int panelBorderColor() {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 54 : 52);
    }

    public static int pickColor(int darkColor, int lightColor) {
        return currentDark ? darkColor : lightColor;
    }

    public static int subtleStroke() {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 42 : 38);
    }

    public static int softStroke(int darkAlpha, int lightAlpha) {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? darkAlpha : lightAlpha);
    }

    public static int subtleDivider() {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 36 : 36);
    }

    public static int primaryTint(int darkAlpha, int lightAlpha) {
        return withAlpha(ExtraSettingsUi.COLOR_PRIMARY, currentDark ? darkAlpha : lightAlpha);
    }

    public static int warningTint(int darkAlpha, int lightAlpha) {
        return withAlpha(ExtraSettingsUi.COLOR_WARNING, currentDark ? darkAlpha : lightAlpha);
    }

    public static int errorTint(int darkAlpha, int lightAlpha) {
        return withAlpha(ExtraSettingsUi.COLOR_ERROR, currentDark ? darkAlpha : lightAlpha);
    }

    public static int sidebarBackground() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_BACKGROUND, ExtraSettingsUi.COLOR_SURFACE, 0.45f)
            : blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_BACKGROUND, 0.35f);
    }

    public static int cardSurface() {
        return ExtraSettingsUi.COLOR_SURFACE;
    }

    public static int elevatedCardFill() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_SURFACE_VARIANT, 0.40f)
            : ExtraSettingsUi.COLOR_SURFACE;
    }

    public static int selectedRowFill() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0.65f)
            : ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
    }

    public static int enabledModCardFill() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0.42f)
            : blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0.32f);
    }

    public static int warnModCardFill() {
        return currentDark
            ? Color.rgb(46, 38, 26)
            : Color.rgb(255, 245, 224);
    }

    public static int tagBg() {
        return currentDark
            ? Color.argb(24, 255, 255, 255)
            : withAlpha(ExtraSettingsUi.COLOR_ON_SURFACE, 16);
    }

    public static int tagStroke() {
        return withAlpha(ExtraSettingsUi.COLOR_OUTLINE, currentDark ? 48 : 50);
    }

    public static int starGold() {
        return currentDark ? Color.rgb(245, 202, 118) : Color.rgb(210, 140, 0);
    }

    public static int railBackground() {
        return ExtraSettingsUi.COLOR_SURFACE;
    }

    public static int railIndicator() {
        return ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
    }

    public static int railRipple() {
        return withAlpha(ExtraSettingsUi.COLOR_PRIMARY, 0x36);
    }

    public static int railIconActive() {
        return ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
    }

    public static int railIconInactive() {
        return ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT;
    }

    public static int railTextActive() {
        return ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
    }

    public static int railTextInactive() {
        return ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT;
    }

    public static int heroCardFill() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_SURFACE, ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0.55f)
            : blend(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_SURFACE, 0.40f);
    }

    public static int heroSubtlePanel() {
        return currentDark
            ? blend(ExtraSettingsUi.COLOR_SURFACE, Color.BLACK, 0.14f)
            : withAlpha(Color.WHITE, 210);
    }

    public static int heroTextPrimary() {
        return currentDark ? 0xFFFFFFFF : ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
    }

    public static int heroTextSecondary() {
        return currentDark
            ? 0xB8FFFFFF
            : withAlpha(ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, 195);
    }

    public static int heroTextWarning() {
        // 跟随当前主题主色，避免固定琥珀色在蓝/绿等主题下显得像旧配色残留
        return ExtraSettingsUi.COLOR_PRIMARY;
    }

    public static int heroAccentDot() {
        return ExtraSettingsUi.COLOR_PRIMARY;
    }

    public static int overlayScrim() {
        return currentDark ? Color.argb(150, 4, 6, 10) : Color.argb(110, 18, 22, 32);
    }

    public static int drawerBg() {
        return ExtraSettingsUi.COLOR_SURFACE;
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(clamp255(alpha), Color.red(color), Color.green(color), Color.blue(color));
    }

    // --- 独立「外观」卡片（零弹窗行内直选 + 与全站卡片 100% 统一） ---

    public static MaterialCardView buildAppearanceCard(final Context context) {
        MaterialCardView card = TabletUiHelper.buildSectionCard(
            context,
            R.drawable.ic_auto_awesome_24,
            TabletUiHelper.tr(context, "外观", "外觀", "Appearance"),
            TabletUiHelper.tr(context, "明暗模式、主题配色与切换动效", "明暗模式、主題配色與切換動效", "Light/dark mode, accent colors & motion"),
            null
        );
        LinearLayout inner = TabletUiHelper.getCardInnerLinear(card);
        if (inner == null) {
            return card;
        }

        // 1. 外观模式：行内三段胶囊直选（零弹窗）
        ExtraSettingsUi.addSmallSpacing(inner, buildInlineModeRow(context));

        // 2. 主题配色：行内 6 色圆点直选（复刻参考项目 InlineThemeColorSwatches，零弹窗）
        ExtraSettingsUi.addSmallSpacing(inner, buildInlineColorRow(context));

        // 3. 页面切换过渡动画
        MaterialCardView transRow = TabletSettingsPageLayout.buildNativeSwitchCard(
            context,
            R.drawable.ic_layers_24,
            TabletUiHelper.tr(context, "页面切换过渡动画", "頁面切換過渡動畫", "Page transition animations"),
            TabletUiHelper.tr(context, "切换模块、工坊与筛选时播放平滑过渡动画", "切換模組、工坊與篩選時播放平滑過渡動畫", "Smooth transitions across tabs, workshop & filters"),
            TabletPageTransition.isEnabled(context),
            new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    TabletPageTransition.setEnabled(context, isChecked);
                    TabletHaptics.vibrateToggle(context);
                }
            }
        );
        ExtraSettingsUi.addSmallSpacing(inner, transRow);

        return card;
    }

    /** 竖屏分支调用：在系统卡片上方追加独立「外观」卡片。 */
    public static void addAppearanceCardIfPortrait(Context context, LinearLayout root) {
        if (context == null || root == null || ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        ExtraSettingsUi.addCardSpacing(root, buildAppearanceCard(context));
    }

    private static MaterialCardView buildInlineModeRow(final Context context) {
        MaterialCardView rowCard = ExtraSettingsUi.card(context);
        rowCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        rowCard.setStrokeWidth(0);
        rowCard.setRadius(ExtraSettingsUi.dp(context, 16));

        LinearLayout content = ExtraSettingsUi.cardContent(context, rowCard);
        int ph = ExtraSettingsUi.dp(context, 14);
        int pv = ExtraSettingsUi.dp(context, 11);
        content.setPadding(ph, pv, ph, pv);

        boolean wide = ExtraSettingsUi.isWideLayout(context);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ExtraSettingsUi.icon(context, R.drawable.ic_auto_awesome_24, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, 22));

        LinearLayout textCol = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(context, 12));
        tLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
        row.addView(textCol, tLp);
        textCol.addView(ExtraSettingsUi.text(context, TabletUiHelper.tr(context, "外观模式", "外觀模式", "Theme mode"), 15f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD));
        textCol.addView(ExtraSettingsUi.caption(context, TabletUiHelper.tr(context, "随系统自动切换白天与暗黑", "隨系統自動切換淺色與深色", "Auto-switch light and dark mode")));

        LinearLayout pillGroup = buildModePillGroup(context);
        if (wide) {
            row.addView(pillGroup, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(row);
        } else {
            content.addView(row);
            LinearLayout.LayoutParams pgLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pgLp.topMargin = ExtraSettingsUi.dp(context, 10);
            content.addView(pillGroup, pgLp);
        }
        return rowCard;
    }

    private static LinearLayout buildModePillGroup(final Context context) {
        LinearLayout group = ExtraSettingsUi.horizontal(context);
        group.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable track = new GradientDrawable();
        track.setColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);
        track.setStroke(ExtraSettingsUi.dp(context, 1), cardBorderColor());
        track.setCornerRadius(ExtraSettingsUi.dp(context, 999));
        group.setBackground(track);
        int gp = ExtraSettingsUi.dp(context, 3);
        group.setPadding(gp, gp, gp, gp);

        String currentMode = getMode(context);
        String[] keys = new String[] { MODE_FOLLOW_SYSTEM, MODE_LIGHT, MODE_DARK };
        String[] labels = new String[] {
            TabletUiHelper.tr(context, "跟随系统", "跟隨系統", "System"),
            TabletUiHelper.tr(context, "浅色", "淺色", "Light"),
            TabletUiHelper.tr(context, "深色", "深色", "Dark")
        };
        boolean wide = ExtraSettingsUi.isWideLayout(context);

        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            boolean sel = key.equals(currentMode);
            TextView pill = ExtraSettingsUi.text(
                context,
                labels[i],
                12f,
                sel ? ExtraSettingsUi.COLOR_ON_PRIMARY : ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
                sel ? Typeface.BOLD : Typeface.NORMAL
            );
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            GradientDrawable pBg = new GradientDrawable();
            pBg.setCornerRadius(ExtraSettingsUi.dp(context, 999));
            pBg.setColor(sel ? ExtraSettingsUi.COLOR_PRIMARY : Color.TRANSPARENT);
            pill.setBackground(pBg);
            pill.setPadding(ExtraSettingsUi.dp(context, 13), ExtraSettingsUi.dp(context, 6), ExtraSettingsUi.dp(context, 13), ExtraSettingsUi.dp(context, 6));
            pill.setClickable(true);
            pill.setFocusable(true);
            ExtraSettingsUi.applyRipple(pill);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!key.equals(getMode(context)) && !isThemeTransitioning()) {
                        setMode(context, key);
                        TabletHaptics.vibrateToggle(context);
                        float[] point = centerOnScreen(v);
                        prepareSmoothThemeSwitch(context, true, point[0], point[1]);
                    }
                }
            });
            LinearLayout.LayoutParams lp = wide
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            group.addView(pill, lp);
        }
        return group;
    }

    private static MaterialCardView buildInlineColorRow(final Context context) {
        MaterialCardView rowCard = ExtraSettingsUi.card(context);
        rowCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        rowCard.setStrokeWidth(0);
        rowCard.setRadius(ExtraSettingsUi.dp(context, 16));

        LinearLayout content = ExtraSettingsUi.cardContent(context, rowCard);
        int ph = ExtraSettingsUi.dp(context, 14);
        int pv = ExtraSettingsUi.dp(context, 12);
        content.setPadding(ph, pv, ph, pv);

        String currentKey = getColorKey(context);
        boolean wide = ExtraSettingsUi.isWideLayout(context);

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ExtraSettingsUi.icon(context, R.drawable.ic_tune_24, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, 22));

        LinearLayout textCol = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(context, 12));
        tLp.setMarginEnd(ExtraSettingsUi.dp(context, 10));
        row.addView(textCol, tLp);
        textCol.addView(ExtraSettingsUi.text(context, TabletUiHelper.tr(context, "主题配色", "主題配色", "Accent color"), 15f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD));
        textCol.addView(ExtraSettingsUi.caption(context, TabletUiHelper.tr(context, "当前：", "目前：", "Current: ") + labelForColor(context, currentKey)));

        LinearLayout swatches = buildInlineSwatches(context, currentKey);
        if (wide) {
            row.addView(swatches, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(row);
        } else {
            content.addView(row);
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            swLp.topMargin = ExtraSettingsUi.dp(context, 10);
            swLp.gravity = Gravity.START;
            swLp.setMarginStart(ExtraSettingsUi.dp(context, 34));
            content.addView(swatches, swLp);
        }
        return rowCard;
    }

    /** 复刻参考项目 InlineThemeColorSwatches：6 颗圆形色点直接内联点选，零弹窗。 */
    private static LinearLayout buildInlineSwatches(final Context context, final String selectedKey) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int gap = ExtraSettingsUi.dp(context, 8);
        int outerSelected = ExtraSettingsUi.dp(context, 30);
        int innerSelected = ExtraSettingsUi.dp(context, 18);
        int normalSize = ExtraSettingsUi.dp(context, 22);
        int ringGap = ExtraSettingsUi.COLOR_SURFACE_VARIANT;

        for (int i = 0; i < COLOR_KEYS.length; i++) {
            final String key = COLOR_KEYS[i];
            int color = previewColorForKey(key);
            boolean selected = key.equals(selectedKey);

            FrameLayout hit = new FrameLayout(context);
            hit.setClickable(true);
            hit.setFocusable(true);
            hit.setContentDescription(labelForColor(context, key));

            if (selected) {
                GradientDrawable outerBg = new GradientDrawable();
                outerBg.setShape(GradientDrawable.OVAL);
                outerBg.setColor(ringGap);
                outerBg.setStroke(ExtraSettingsUi.dp(context, 2.5f), color);
                hit.setBackground(outerBg);

                View dot = new View(context);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(color);
                dot.setBackground(dotBg);
                FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(innerSelected, innerSelected, Gravity.CENTER);
                hit.addView(dot, dLp);
            } else {
                View dot = new View(context);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(color);
                dotBg.setStroke(ExtraSettingsUi.dp(context, 1), withAlpha(ExtraSettingsUi.COLOR_ON_SURFACE, 48));
                dot.setBackground(dotBg);
                FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(normalSize, normalSize, Gravity.CENTER);
                hit.addView(dot, dLp);
            }

            hit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!key.equals(getColorKey(context)) && !isThemeTransitioning()) {
                        setColorKey(context, key);
                        TabletHaptics.vibrateToggle(context);
                        float[] point = centerOnScreen(v);
                        prepareSmoothThemeSwitch(context, true, point[0], point[1]);
                    }
                }
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(outerSelected, outerSelected);
            if (i > 0) {
                lp.setMarginStart(gap);
            }
            row.addView(hit, lp);
        }
        return row;
    }

    public static boolean isThemeRecreating() {
        return sThemeRecreating;
    }

    /** 供 GameSettingsActivity.onCreate() 标记首次目录就绪检查已完成。 */
    public static void markReadinessDone() {
        sReadinessDone = true;
    }

    /** 仅在主题切换触发重建且本进程已完成过首次目录检查时，跳过全屏「正在扫描已安装 MOD...」页。 */
    public static boolean shouldSkipModReadinessOnRecreate() {
        boolean skip = sThemeRecreating && sReadinessDone;
        if (skip) {
            Log.i(TAG, "skipping ModInstallReadiness during theme recreate");
        }
        return skip;
    }

    /** 供游戏首页右上角快捷按钮使用：截取当前帧并丝滑切换到浅色/深色。 */
    public static void toggleLightDarkQuick(Activity activity) {
        toggleLightDarkQuick(activity, null);
    }

    /** anchor 用于圆形扩散揭示的圆心（可空，空则从内容区中心扩散）。 */
    public static void toggleLightDarkQuick(Activity activity, View anchor) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (isThemeTransitioning()) {
            return;
        }
        boolean currentlyDark = resolveIsDark(activity);
        setMode(activity, currentlyDark ? MODE_LIGHT : MODE_DARK);
        TabletHaptics.vibrateToggle(activity);
        float[] point = centerOnScreen(anchor);
        prepareSmoothThemeSwitch(activity, false, point[0], point[1]);
    }

    public static void prepareSmoothThemeSwitch(Context context, boolean reopenSettings) {
        prepareSmoothThemeSwitch(context, reopenSettings, Float.NaN, Float.NaN);
    }

    /**
     * 统一丝滑主题切换入口：
     * - GameSettingsActivity：原位刷新当前页 + 从点击点圆形扩散揭示（280ms），不再 recreate；
     * - 其它 Activity：保留旧帧快照 + recreate 的兼容路径。
     */
    public static void prepareSmoothThemeSwitch(Context context, boolean reopenSettings, float screenX, float screenY) {
        if (!(context instanceof Activity)) {
            return;
        }
        Activity activity = (Activity) context;
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (activity instanceof GameSettingsActivity
            && applyThemeInPlace((GameSettingsActivity) activity, screenX, screenY)) {
            return;
        }
        clearTransitionSnapshot();
        if (TabletPageTransition.isEnabled(activity)) {
            sTransitionSnapshot = captureDecorSnapshot(activity);
        }
        sPendingReopenSettings = reopenSettings;
        sThemeRecreating = true;
        sOverlayReleaseScheduled = false;
        finishStaleSecondaryActivities(activity);
        try {
            activity.overridePendingTransition(0, 0);
        } catch (Throwable ignored) {
        }
        activity.recreate();
    }

    private static volatile ImageView sRevealLayer = null;
    private static volatile View sRevealTarget = null;
    private static volatile android.animation.Animator sRevealAnimator = null;
    private static volatile long sRevealStartAtMs = 0L;
    private static volatile boolean sPendingFinishStale = false;
    private static WeakReference<Activity> sPendingKeepRef = null;

    /** 主题原位扩散动画是否正在进行（用于防连点打断动画与误触相邻按钮）。 */
    public static boolean isThemeTransitioning() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (sRevealLayer != null) {
            return true;
        }
        android.animation.Animator anim = sRevealAnimator;
        if (anim != null && anim.isRunning()) {
            return true;
        }
        return sRevealStartAtMs > 0L && (now - sRevealStartAtMs) < 180L;
    }

    /**
     * 原位切换主题（v1.5.4 GPU RenderThread 版）：
     * 1) 先抓整窗 ARGB_8888 快照铺在底层（覆盖整窗，零闪帧）；
     * 2) 隐藏真实 shell 后原位换肤（token / 样式 / 系统栏 / 侧栏 / 清空设置页缓存 / 重建当前页）；
     * 3) 恢复 shell 并交由 RenderThread 执行原生 createCircularReveal（620ms 柔缓曲线），
     *    彻底告别旧版 CPU clipOutPath 逐帧重绘卡顿。
     */
    public static boolean applyThemeInPlace(final GameSettingsActivity activity, float screenX, float screenY) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        FrameLayout contentFrame;
        try {
            contentFrame = activity.tabletContentFrame();
        } catch (Throwable t) {
            contentFrame = null;
        }
        if (contentFrame == null || contentFrame.getWidth() <= 0 || contentFrame.getHeight() <= 0) {
            return false;
        }
        final ViewGroup host = (ViewGroup) activity.findViewById(android.R.id.content);
        if (host == null || host.getChildCount() == 0) {
            return false;
        }
        final View targetShell = host.getChildAt(0);
        if (targetShell == null) {
            return false;
        }
        try {
            final boolean dark = resolveIsDark(activity);
            final String colorKey = getColorKey(activity);
            sRevealStartAtMs = android.os.SystemClock.elapsedRealtime();
            removeActiveRevealLayer();

            // 1) 先抓旧帧快照（RGB_565 + 1120px 上限，比 ARGB_8888@1600 快 3× 以上且几乎无色差）
            final boolean animEnabled = TabletPageTransition.isEnabled(activity);
            Bitmap snapshot = animEnabled ? captureDecorSnapshot(activity) : null;
            ImageView layer = null;
            if (snapshot != null) {
                layer = new ImageView(activity);
                layer.setScaleType(ImageView.ScaleType.FIT_XY);
                layer.setImageBitmap(snapshot);
                layer.setClickable(false);
                layer.setFocusable(false);
                // 插在 shell 正下方作为旧主题底图；shell 换肤完成前先置 INVISIBLE
                host.addView(layer, 0, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ));
                targetShell.setVisibility(View.INVISIBLE);
                sRevealLayer = layer;
                sRevealTarget = targetShell;
            }

            // 2) 换肤（此时旧帧垫底且 shell 隐藏，绝不会闪出半变色中间帧）
            applyTokens(colorKey, dark);
            int styleRes = resolveThemeStyle(activity, colorKey, dark);
            if (styleRes != 0) {
                activity.setTheme(styleRes);
            }
            applySystemBars(activity, dark);
            recolorNavigationRail(activity);
            // 确保 shell 自身有不透明新主题底色，防止圆形揭示内部透出旧快照
            targetShell.setBackgroundColor(ExtraSettingsUi.COLOR_BACKGROUND);
            APPLIED_SIG.put(activity, colorKey + "|" + dark);
            APPLIED_DARK.put(activity, Boolean.valueOf(dark));
            try {
                TabletSettingsPageLayout.clearSegmentCache();
            } catch (Throwable ignored) {
            }
            // 后台旧主题 Activity 延迟到揭示动画结束后再 finish()，避免同步 IPC 拖慢切肤首帧
            sPendingFinishStale = true;
            sPendingKeepRef = new WeakReference<>(activity);
            activity.tabletRebuildCurrentPage();

            if (layer == null) {
                targetShell.setVisibility(View.VISIBLE);
                sRevealStartAtMs = 0L;
                flushPendingFinishStale();
                return true;
            }
            final int width = targetShell.getWidth() > 0 ? targetShell.getWidth() : host.getWidth();
            final int height = targetShell.getHeight() > 0 ? targetShell.getHeight() : host.getHeight();
            int[] hostLoc = new int[2];
            host.getLocationOnScreen(hostLoc);
            float cx = width / 2f;
            float cy = height / 2f;
            if (!Float.isNaN(screenX) && !Float.isNaN(screenY)) {
                cx = screenX - hostLoc[0];
                cy = screenY - hostLoc[1];
            }
            cx = Math.max(0f, Math.min(width, cx));
            cy = Math.max(0f, Math.min(height, cy));
            final int centerX = Math.round(cx);
            final int centerY = Math.round(cy);
            final float maxRadius = (float) Math.ceil(
                Math.hypot(Math.max(cx, width - cx), Math.max(cy, height - cy))
            );
            if (maxRadius <= 0f) {
                targetShell.setVisibility(View.VISIBLE);
                removeActiveRevealLayer();
                return true;
            }

            final ImageView oldLayer = layer;
            // 在下一个 vsync 立刻启动 RenderThread 原生圆形揭示，避免排队等待非关键任务
            host.postOnAnimation(new Runnable() {
                @Override
                public void run() {
                    if (sRevealLayer != oldLayer || activity.isFinishing() || activity.isDestroyed()) {
                        targetShell.setVisibility(View.VISIBLE);
                        if (sRevealLayer == oldLayer) {
                            detachRevealLayer();
                        }
                        return;
                    }
                    targetShell.setVisibility(View.VISIBLE);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && targetShell.isAttachedToWindow()) {
                        try {
                            android.animation.Animator reveal = android.view.ViewAnimationUtils.createCircularReveal(
                                targetShell,
                                centerX,
                                centerY,
                                0f,
                                maxRadius
                            );
                            reveal.setDuration(520L);
                            // 舒缓自然：起步利落、中段舒展、收尾轻落
                            reveal.setInterpolator(new PathInterpolator(0.32f, 0.08f, 0.22f, 1f));
                            reveal.addListener(new android.animation.AnimatorListenerAdapter() {
                                @Override
                                public void onAnimationEnd(android.animation.Animator animation) {
                                    detachRevealLayer();
                                }

                                @Override
                                public void onAnimationCancel(android.animation.Animator animation) {
                                    detachRevealLayer();
                                }
                            });
                            sRevealAnimator = reveal;
                            reveal.start();
                            return;
                        } catch (Throwable t) {
                            Log.w(TAG, "createCircularReveal failed, fallback to fade", t);
                        }
                    }
                    // 低版本或异常回退：柔顺交叉淡入
                    targetShell.setAlpha(0f);
                    targetShell.animate()
                        .alpha(1f)
                        .setDuration(260L)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                targetShell.setAlpha(1f);
                                detachRevealLayer();
                            }
                        })
                        .start();
                }
            });
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "applyThemeInPlace failed, fallback to recreate", t);
            targetShell.setVisibility(View.VISIBLE);
            removeActiveRevealLayer();
            return false;
        }
    }

    /** 旧帧「挖洞」Drawable：圆外绘制旧主题，圆内透明露出新主题，形成从圆心向外扩散的揭示。 */
    private static final class InverseRevealDrawable extends android.graphics.drawable.Drawable {
        private final Bitmap bitmap;
        private final android.graphics.Paint paint =
            new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        private final android.graphics.Path circle = new android.graphics.Path();
        private float cx;
        private float cy;
        private float radius;

        InverseRevealDrawable(Bitmap bitmap) {
            this.bitmap = bitmap;
        }

        void setReveal(float cx, float cy, float radius) {
            this.cx = cx;
            this.cy = cy;
            this.radius = radius;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            if (bitmap == null || bitmap.isRecycled()) {
                return;
            }
            android.graphics.Rect bounds = getBounds();
            int save = canvas.save();
            circle.reset();
            circle.addCircle(cx, cy, Math.max(0f, radius), android.graphics.Path.Direction.CW);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canvas.clipOutPath(circle);
            } else {
                canvas.clipPath(circle, android.graphics.Region.Op.DIFFERENCE);
            }
            canvas.drawBitmap(bitmap, null, bounds, paint);
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** 侧栏（NavigationRail）与竖屏底栏（BottomNavigationView）原位换色，避免重建 Activity。 */
    public static void recolorNavigationRail(GameSettingsActivity activity) {
        if (activity == null) {
            return;
        }
        try {
            int[][] states = new int[][] {
                new int[] { android.R.attr.state_checked },
                new int[] {}
            };
            ColorStateList iconColors = new ColorStateList(
                states,
                new int[] { railIconActive(), railIconInactive() }
            );
            ColorStateList textColors = new ColorStateList(
                states,
                new int[] { railTextActive(), railTextInactive() }
            );
            ColorStateList ripple = ColorStateList.valueOf(withAlpha(ExtraSettingsUi.COLOR_PRIMARY, 0x33));
            ColorStateList indicator = ColorStateList.valueOf(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER);

            NavigationRailView rail = activity.navigationRailView;
            if (rail != null) {
                rail.setBackgroundColor(railBackground());
                recolorNavMenuIcons(activity, rail.getMenu(), iconColors);
                rail.setItemIconTintList(iconColors);
                rail.setItemTextColor(textColors);
                rail.setItemRippleColor(ripple);
                rail.setItemActiveIndicatorColor(indicator);
            }

            // 竖屏底栏独立换色与图标重建（此前 rail == null 时直接 return，导致竖屏底栏完全不换色）
            com.google.android.material.bottomnavigation.BottomNavigationView bottom = activity.bottomNavigationView;
            if (bottom != null) {
                bottom.setBackgroundColor(railBackground());
                recolorNavMenuIcons(activity, bottom.getMenu(), iconColors);
                bottom.setItemIconTintList(iconColors);
                bottom.setItemTextColor(textColors);
                bottom.setItemRippleColor(ripple);
                bottom.setItemActiveIndicatorColor(indicator);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void recolorNavMenuIcons(Activity activity, android.view.Menu menu, ColorStateList iconColors) {
        if (activity == null || menu == null || iconColors == null) {
            return;
        }
        for (int i = 0; i < menu.size(); i++) {
            android.view.MenuItem mi = menu.getItem(i);
            if (mi == null) {
                continue;
            }
            String symbol = null;
            int order = mi.getOrder();
            if (order == 1) symbol = "stadia_controller";
            else if (order == 2) symbol = "extension";
            else if (order == 4) symbol = "layers";
            else if (order == 5) symbol = "bug_report";
            else if (order == 6) symbol = "more_horiz";
            if (symbol != null) {
                mi.setIcon(MaterialSymbols.drawable(activity, symbol, iconColors, 24));
            }
        }
    }

    private static float[] centerOnScreen(View anchor) {
        float[] point = new float[] { Float.NaN, Float.NaN };
        if (anchor == null) {
            return point;
        }
        try {
            int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            point[0] = loc[0] + anchor.getWidth() / 2f;
            point[1] = loc[1] + anchor.getHeight() / 2f;
        } catch (Throwable ignored) {
        }
        return point;
    }

    private static void flushPendingFinishStale() {
        if (!sPendingFinishStale) {
            return;
        }
        sPendingFinishStale = false;
        final Activity keep = sPendingKeepRef != null ? sPendingKeepRef.get() : null;
        sPendingKeepRef = null;
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                finishStaleSecondaryActivities(keep);
            }
        });
    }

    private static void detachRevealLayer() {
        ImageView layer = sRevealLayer;
        View target = sRevealTarget;
        sRevealLayer = null;
        sRevealTarget = null;
        sRevealAnimator = null;
        sRevealStartAtMs = 0L;
        if (target != null) {
            try {
                target.setVisibility(View.VISIBLE);
                target.setAlpha(1f);
            } catch (Throwable ignored) {
            }
        }
        flushPendingFinishStale();
        if (layer == null) {
            return;
        }
        ViewParent parent = layer.getParent();
        if (parent instanceof ViewGroup) {
            try {
                ((ViewGroup) parent).removeView(layer);
            } catch (Throwable ignored) {
            }
        }
        try {
            android.graphics.drawable.Drawable drawable = layer.getDrawable();
            layer.setImageDrawable(null);
            Bitmap bmp = null;
            if (drawable instanceof InverseRevealDrawable) {
                bmp = ((InverseRevealDrawable) drawable).bitmap;
            } else if (drawable instanceof android.graphics.drawable.BitmapDrawable) {
                bmp = ((android.graphics.drawable.BitmapDrawable) drawable).getBitmap();
            }
            if (bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void removeActiveRevealLayer() {
        android.animation.Animator animator = sRevealAnimator;
        sRevealAnimator = null;
        if (animator != null) {
            try {
                animator.cancel();
            } catch (Throwable ignored) {
            }
        }
        detachRevealLayer();
    }

    private static Bitmap captureDecorSnapshot(Activity activity) {
        try {
            Window w = activity.getWindow();
            if (w == null) {
                return null;
            }
            View decor = w.getDecorView();
            if (decor == null) {
                return null;
            }
            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }
            // RGB_565 + 1120px 上限：相比 ARGB_8888@1600 减少 ~75% 内存与 CPU 软绘耗时，点击即刻起播
            float scale = 1f;
            int maxDim = Math.max(width, height);
            if (maxDim > 1120) {
                scale = 1120f / maxDim;
            }
            int bw = Math.max(1, Math.round(width * scale));
            int bh = Math.max(1, Math.round(height * scale));
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(bmp);
            if (scale != 1f) {
                canvas.scale(scale, scale);
            }
            decor.draw(canvas);
            return bmp;
        } catch (Throwable t) {
            Log.w(TAG, "captureDecorSnapshot failed", t);
            return null;
        }
    }

    /** 在 recreated Activity 的 showMainShell() 刚 setContentView() 后立刻贴上旧帧快照，遮盖首帧重绘。 */
    public static void attachCrossfadeOverlay(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Bitmap snap = sTransitionSnapshot;
        if (snap == null || snap.isRecycled()) {
            return;
        }
        try {
            Window w = activity.getWindow();
            if (w == null) {
                clearTransitionSnapshot();
                return;
            }
            ViewGroup decor = (ViewGroup) w.getDecorView();
            if (decor == null) {
                clearTransitionSnapshot();
                return;
            }
            removeActiveOverlay();
            final ImageView overlay = new ImageView(activity);
            overlay.setTag("tablet_theme_crossfade_overlay");
            overlay.setImageBitmap(snap);
            overlay.setScaleType(ImageView.ScaleType.FIT_XY);
            overlay.setAlpha(1f);
            overlay.setClickable(true);
            overlay.setFocusable(false);
            decor.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ));
            sActiveOverlayRef = new WeakReference<>(overlay);
            // 兜底保护：无论发生什么异常，650ms 后必须淡出并释放快照
            MAIN_HANDLER.postDelayed(new Runnable() {
                @Override
                public void run() {
                    fadeOutOverlayNow(overlay, 220L);
                }
            }, 650L);
        } catch (Throwable t) {
            Log.w(TAG, "attachCrossfadeOverlay failed", t);
            clearTransitionSnapshot();
        }
    }

    /** 当底层新页面（首页或设置→系统）就绪后平滑淡出旧帧快照。 */
    public static void releaseCrossfadeOverlayWhenReady(final Activity activity, long extraDelayMs) {
        if (sOverlayReleaseScheduled) {
            return;
        }
        final ImageView overlay = sActiveOverlayRef != null ? sActiveOverlayRef.get() : null;
        if (overlay == null) {
            clearTransitionSnapshot();
            return;
        }
        sOverlayReleaseScheduled = true;
        final Runnable startFade = new Runnable() {
            @Override
            public void run() {
                if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                    removeActiveOverlay();
                    clearTransitionSnapshot();
                    return;
                }
                fadeOutOverlayNow(overlay, 280L);
            }
        };
        if (extraDelayMs > 0L) {
            overlay.postDelayed(startFade, extraDelayMs);
        } else {
            overlay.post(startFade);
        }
    }

    private static void fadeOutOverlayNow(final ImageView overlay, long durationMs) {
        if (overlay == null) {
            clearTransitionSnapshot();
            return;
        }
        if ("fading".equals(overlay.getTag(R.id.nav_game))) {
            return;
        }
        try {
            if (overlay.getParent() == null) {
                clearTransitionSnapshot();
                return;
            }
            overlay.setTag(R.id.nav_game, "fading");
            overlay.animate()
                .alpha(0f)
                .setDuration(durationMs)
                .setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        removeActiveOverlay();
                        clearTransitionSnapshot();
                    }
                })
                .start();
        } catch (Throwable t) {
            removeActiveOverlay();
            clearTransitionSnapshot();
        }
    }

    private static void removeActiveOverlay() {
        try {
            ImageView old = sActiveOverlayRef != null ? sActiveOverlayRef.get() : null;
            if (old != null && old.getParent() instanceof ViewGroup) {
                old.animate().cancel();
                ((ViewGroup) old.getParent()).removeView(old);
            }
        } catch (Throwable ignored) {
        }
        sActiveOverlayRef = null;
        sOverlayReleaseScheduled = false;
    }

    private static void clearTransitionSnapshot() {
        Bitmap bmp = sTransitionSnapshot;
        sTransitionSnapshot = null;
        if (bmp != null && !bmp.isRecycled()) {
            try {
                bmp.recycle();
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean hasPendingReopenSettings() {
        return sPendingReopenSettings;
    }

    public static void clearThemeRecreating() {
        sThemeRecreating = false;
    }

    /** 切换主题时立即销毁后台旧主题的辅助 Activity（如 SteamWorkshopActivity），杜绝浅切深白闪。 */
    public static void finishStaleSecondaryActivities(Context keep) {
        try {
            java.util.ArrayList<Activity> toFinish = new java.util.ArrayList<>();
            for (Activity a : SECONDARY_ACTIVITIES.keySet()) {
                if (a != null && a != keep && !a.isFinishing() && !a.isDestroyed()) {
                    toFinish.add(a);
                }
            }
            for (Activity a : toFinish) {
                try {
                    a.finish();
                    a.overridePendingTransition(0, 0);
                } catch (Throwable ignored) {
                }
            }
            SECONDARY_ACTIVITIES.clear();
        } catch (Throwable ignored) {
        }
    }

    private static void recreateIfActivity(Context context) {
        if (context instanceof Activity) {
            Activity a = (Activity) context;
            if (!a.isFinishing() && !a.isDestroyed()) {
                a.recreate();
            }
        }
    }

    /** 供 GameSettingsActivity.showMainShell(I) 在重建后恢复到「设置 → 系统」，并驱动首页/设置交叉淡出。 */
    public static boolean consumePendingReopenSettings(final Activity activity) {
        markReadinessDone();
        if (!sPendingReopenSettings) {
            if (sThemeRecreating || sTransitionSnapshot != null) {
                // 游戏首页直接切换浅/深色：等待 Hero / 引导卡渲染就绪后再平滑淡出快照
                releaseCrossfadeOverlayWhenReady(activity, 95L);
                MAIN_HANDLER.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        sThemeRecreating = false;
                    }
                }, 400L);
            } else {
                sThemeRecreating = false;
            }
            return false;
        }
        sPendingReopenSettings = false;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            sThemeRecreating = false;
            removeActiveOverlay();
            clearTransitionSnapshot();
            return false;
        }
        Log.i(TAG, "reopening Settings after theme recreate");
        try {
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            final Runnable r = new Runnable() {
                @Override
                public void run() {
                    if (activity.isFinishing() || activity.isDestroyed()) {
                        sThemeRecreating = false;
                        removeActiveOverlay();
                        clearTransitionSnapshot();
                        return;
                    }
                    try {
                        java.lang.reflect.Method m = activity.getClass().getMethod("openSettings");
                        m.invoke(activity);
                        Log.i(TAG, "reopenSettings invoked");
                    } catch (Throwable t) {
                        Log.w(TAG, "reopenSettings failed", t);
                    }
                    // 等 Settings 页完成 1 帧布局后再淡出旧帧快照，彻底杜绝闪一下首页
                    releaseCrossfadeOverlayWhenReady(activity, 80L);
                    MAIN_HANDLER.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            sThemeRecreating = false;
                        }
                    }, 360L);
                }
            };
            if (decor != null) {
                decor.post(r);
            } else {
                r.run();
            }
            return true;
        } catch (Throwable t) {
            sThemeRecreating = false;
            removeActiveOverlay();
            clearTransitionSnapshot();
            Log.w(TAG, "reopenSettings dispatch failed", t);
            return false;
        }
    }

    public static int previewColorForKey(String key) {
        return seedForKey(key);
    }

    public static String labelForMode(Context ctx, String mode) {
        if (MODE_LIGHT.equals(mode)) {
            return TabletUiHelper.tr(ctx, "浅色", "淺色", "Light");
        }
        if (MODE_DARK.equals(mode)) {
            return TabletUiHelper.tr(ctx, "深色", "深色", "Dark");
        }
        return TabletUiHelper.tr(ctx, "跟随系统", "跟隨系統", "System");
    }

    /** 6 套全新原创自然雅致配色命名（与参考项目完全区分）。 */
    public static String labelForColor(Context ctx, String key) {
        if (COLOR_IRONCLAD_RED.equals(key)) {
            return TabletUiHelper.tr(ctx, "赤陶绯", "赤陶緋", "Terracotta");
        }
        if (COLOR_SILENT_EMERALD.equals(key)) {
            return TabletUiHelper.tr(ctx, "松苔绿", "松苔綠", "Moss Pine");
        }
        if (COLOR_DEFECT_GOLD.equals(key)) {
            return TabletUiHelper.tr(ctx, "琥珀金", "琥珀金", "Amber Gold");
        }
        if (COLOR_WATCHER_VIOLET.equals(key)) {
            return TabletUiHelper.tr(ctx, "暮山紫", "暮山紫", "Dusk Violet");
        }
        if (COLOR_COLORLESS_BLUE.equals(key)) {
            return TabletUiHelper.tr(ctx, "晴空蓝", "晴空藍", "Sky Blue");
        }
        return TabletUiHelper.tr(ctx, "玄岩青", "玄岩青", "Slate Teal");
    }

    public static int blend(int startColor, int endColor, float ratio) {
        float r = ratio < 0f ? 0f : (ratio > 1f ? 1f : ratio);
        float inv = 1f - r;
        int a = Math.round(Color.alpha(startColor) * inv + Color.alpha(endColor) * r);
        int red = Math.round(Color.red(startColor) * inv + Color.red(endColor) * r);
        int green = Math.round(Color.green(startColor) * inv + Color.green(endColor) * r);
        int blue = Math.round(Color.blue(startColor) * inv + Color.blue(endColor) * r);
        return Color.argb(clamp255(a), clamp255(red), clamp255(green), clamp255(blue));
    }

    private static int adjustForLightPrimary(int seed) {
        float[] hsv = new float[3];
        Color.colorToHSV(seed, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.05f);
        hsv[2] = Math.min(0.76f, hsv[2] * 0.88f);
        if (hsv[0] >= 35f && hsv[0] <= 65f) {
            hsv[2] = Math.min(hsv[2], 0.64f);
            hsv[1] = Math.min(1f, hsv[1] * 1.12f);
        }
        return Color.HSVToColor(hsv);
    }

    private static float luminance(int color) {
        float r = Color.red(color) / 255f;
        float g = Color.green(color) / 255f;
        float b = Color.blue(color) / 255f;
        r = r <= 0.03928f ? r / 12.92f : (float) Math.pow((r + 0.055f) / 1.055f, 2.4);
        g = g <= 0.03928f ? g / 12.92f : (float) Math.pow((g + 0.055f) / 1.055f, 2.4);
        b = b <= 0.03928f ? b / 12.92f : (float) Math.pow((b + 0.055f) / 1.055f, 2.4);
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
