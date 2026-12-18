package com.godot.game;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

public final class ExtraSettingsUi {
    public static int COLOR_BACKGROUND;
    public static int COLOR_SURFACE;
    public static int COLOR_SURFACE_CONTAINER;
    public static int COLOR_SURFACE_VARIANT;
    public static int COLOR_OUTLINE;
    public static int COLOR_ON_SURFACE;
    public static int COLOR_ON_SURFACE_VARIANT;
    public static int COLOR_MUTED;
    public static int COLOR_PRIMARY;
    public static int COLOR_ON_PRIMARY;
    public static int COLOR_PRIMARY_CONTAINER;
    public static int COLOR_ON_PRIMARY_CONTAINER;
    public static int COLOR_SECONDARY_CONTAINER;
    public static int COLOR_WARNING;
    public static int COLOR_ERROR;

    public static int dp(Context context, float value) { return 0; }
    public static boolean isTablet(Context context) { return true; }
    public static boolean isWideLayout(Context context) { return false; }
    public static int contentMaxWidth(Context context) { return 0; }
    public static int pageHorizontalPadding(Context context) { return 0; }
    public static void addResponsiveScrollContent(Context context, ScrollView scrollView, View content) {}
    public static FrameLayout.LayoutParams centeredContentParams(Context context) { return null; }
    public static LinearLayout vertical(Context context) { return null; }
    public static LinearLayout horizontal(Context context) { return null; }
    public static MaterialCardView card(Context context) { return null; }
    public static MaterialCardView clickableCard(Context context) { return null; }
    public static LinearLayout cardContent(Context context, MaterialCardView card) { return null; }
    public static void addCardSpacing(LinearLayout parent, View child) {}
    public static void addSmallSpacing(LinearLayout parent, View child) {}
    public static void applyRipple(View view) {}
    public static View divider(Context context) { return null; }
    public static TextView title(Context context, int stringRes) { return null; }
    public static TextView sectionTitle(Context context, int stringRes) { return null; }
    public static TextView sectionTitle(Context context, String value) { return null; }
    public static TextView body(Context context, int stringRes) { return null; }
    public static TextView body(Context context, String value) { return null; }
    public static TextView caption(Context context, String value) { return null; }
    public static TextView text(Context context, String value, float sp, int color, int style) { return null; }
    public static ImageView icon(Context context, int iconRes, int tint, int sizeDp) { return null; }
    public static MaterialButton iconButton(Context context, int iconRes) { return null; }
    public static MaterialButton filledButton(Context context, int textRes, int iconRes) { return null; }
    public static MaterialButton outlineButton(Context context, int textRes, int iconRes) { return null; }
    public static MaterialButton tonalButton(Context context, int textRes, int iconRes) { return null; }
    public static MaterialButton textButton(Context context, String label, int iconRes) { return null; }
    public static View iconCircle(Context context, int iconRes, int circleColor, int iconTint) { return null; }
    public static LinearLayout iconTitleRow(Context context, int iconRes, int titleRes, int subtitleRes, View trailing) { return null; }
}
