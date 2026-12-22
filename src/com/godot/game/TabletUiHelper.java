package com.godot.game;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Html;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TabletUiHelper {
    private TabletUiHelper() {
    }

    private static final String TAG_BACK_TO_MORE = "sts2_back_to_more";

    /** 圆形按钮专用水波纹：椭圆遮罩，长按/慢按都不会出现方形背景块。 */
    public static void applyCircleRipple(View view) {
        if (view == null) {
            return;
        }
        try {
            int color = ExtraSettingsUi.COLOR_PRIMARY;
            int alphaColor = android.graphics.Color.argb(
                0x40,
                android.graphics.Color.red(color),
                android.graphics.Color.green(color),
                android.graphics.Color.blue(color)
            );
            android.graphics.drawable.RippleDrawable ripple =
                new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(alphaColor),
                    null,
                    new android.graphics.drawable.ShapeDrawable(
                        new android.graphics.drawable.shapes.OvalShape()
                    )
                );
            view.setForeground(ripple);
        } catch (Throwable ignored) {
        }
    }

    /** 设置/关于页顶部的「‹ 更多」返回入口：点击回到「更多」页。重复调用不会重复添加。 */
    public static void insertBackToMoreChip(final Context context, final LinearLayout container) {
        if (!(context instanceof GameSettingsActivity) || container == null) {
            return;
        }
        if (container.findViewWithTag(TAG_BACK_TO_MORE) != null) {
            return;
        }
        TextView chip = new TextView(context);
        chip.setTag(TAG_BACK_TO_MORE);
        chip.setText(tr(context, "‹ 更多", "‹ 更多", "‹ More"));
        chip.setTextSize(13f);
        chip.setTextColor(ExtraSettingsUi.COLOR_PRIMARY);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setSingleLine(true);
        int padH = ExtraSettingsUi.dp(context, 10);
        int padV = ExtraSettingsUi.dp(context, 6);
        chip.setPadding(padH, padV, padH, padV);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ((GameSettingsActivity) context).openMore();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        container.addView(chip, 0, lp);
    }

    public static boolean isLargeTabletLandscape(Context context) {
        Configuration cfg = context.getResources().getConfiguration();
        return cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenWidthDp >= 900;
    }

    /**
     * 状态栏/刘海高度（px）：优先取当前窗口真实 WindowInsets，
     * 再退回系统 dimen，最后退回 24dp。
     * （该构建里原有 insets 监听未真正下发，且部分 ROM 的 status_bar_height 资源值不可靠）
     */
    public static int statusBarInsetPx(Context context) {
        if (context == null) {
            return 0;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowManager wm =
                    (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) {
                    android.view.WindowInsets wi = wm.getCurrentWindowMetrics().getWindowInsets();
                    int top = wi.getInsets(
                        android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.displayCutout()
                    ).top;
                    if (top > 0) {
                        return top;
                    }
                }
            } catch (Exception e) {
                android.util.Log.w("TabletInset", "windowMetrics insets failed", e);
            }
        }
        try {
            int resId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) {
                int px = context.getResources().getDimensionPixelSize(resId);
                // 部分 ROM 该资源是 1px 占位值，视为无效
                if (px > 1) {
                    return px;
                }
            }
        } catch (Exception ignored) {
        }
        return Math.round(24f * context.getResources().getDisplayMetrics().density);
    }

    /** 保证 view 顶部内边距至少为 状态栏高度 + extraDp，只增不减。 */
    public static void ensureTopInset(Context context, View view, int extraDp) {
        if (view == null || context == null) {
            return;
        }
        int inset = statusBarInsetPx(context);
        int target = inset + ExtraSettingsUi.dp(context, extraDp);
        if (view.getPaddingTop() < target) {
            view.setPadding(view.getPaddingLeft(), target, view.getPaddingRight(), view.getPaddingBottom());
        }
    }

    /**
     * 沉浸式状态栏：导航栏背景保持通顶连续延伸，仅用顶部内边距避让状态栏（状态栏高度 + 原有 12dp），
     * 不做外边距下移、不画横向分隔线。
     */
    public static void ensureNavRailInset(View view) {
        if (view == null) {
            return;
        }
        ensureTopInset(view.getContext(), view, 12);
    }

    /** 侧边挖孔（竖屏顶部药丸/横屏左侧药丸）占用宽度，用于给左侧导航栏让位。 */
    public static int leftCutoutInsetPx(Context context) {
        if (context == null || Build.VERSION.SDK_INT < 30) {
            return 0;
        }
        try {
            android.view.WindowManager wm =
                (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                android.view.WindowInsets wi = wm.getCurrentWindowMetrics().getWindowInsets();
                int left = wi.getInsets(android.view.WindowInsets.Type.displayCutout()).left;
                if (left > 0) {
                    return left;
                }
            }
        } catch (Exception e) {
            android.util.Log.w("TabletInset", "left cutout insets failed", e);
        }
        return 0;
    }

    /**
     * 横屏左侧导航栏：背景通顶 + 左侧挖孔让位，导航项保持原有紧凑排列。
     */
    public static void configureImmersiveRail(Context context, View rail) {
        if (context == null || rail == null) {
            return;
        }
        int cutoutLeft = leftCutoutInsetPx(context);
        int padTop = statusBarInsetPx(context) + ExtraSettingsUi.dp(context, 12);
        int padBottom = ExtraSettingsUi.dp(context, 12);
        rail.setPadding(cutoutLeft, padTop, rail.getPaddingRight(), padBottom);

        ViewGroup.LayoutParams lp = rail.getLayoutParams();
        if (lp != null && lp.width > 0 && cutoutLeft > 0) {
            lp.width = lp.width + cutoutLeft;
            rail.setLayoutParams(lp);
        }
    }

    /**
     * 竖屏页面状态栏留白：与横屏同一套逻辑，只对主界面五个页面生效。
     * 页面根为纵向 LinearLayout 时给首个顶栏子 view 补内边距，否则补给页面根本身（如 ScrollView）。
     */
    public static void ensurePageChromeInset(View page) {
        if (page == null) {
            return;
        }
        Context context = page.getContext();
        if (context == null || ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        int inset = statusBarInsetPx(context);
        if (inset <= 0) {
            return;
        }
        View target = page;
        if (page instanceof LinearLayout
            && ((LinearLayout) page).getOrientation() == LinearLayout.VERTICAL
            && ((LinearLayout) page).getChildCount() > 0) {
            View first = ((LinearLayout) page).getChildAt(0);
            ViewGroup.LayoutParams firstLp = first.getLayoutParams();
            if (firstLp != null && firstLp.height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                target = first;
            }
        }
        Object done = target.getTag();
        if ("tablet_chrome_inset_done".equals(done)) {
            return;
        }
        target.setPadding(
            target.getPaddingLeft(),
            target.getPaddingTop() + inset,
            target.getPaddingRight(),
            target.getPaddingBottom()
        );
        target.setTag("tablet_chrome_inset_done");
    }

    /** 版本管理页操作按钮紧凑单行样式，避免「Steam」在窄三等分按钮中换行。 */
    public static void compactActionButton(View view) {
        if (!(view instanceof com.google.android.material.button.MaterialButton)) {
            return;
        }
        com.google.android.material.button.MaterialButton button =
            (com.google.android.material.button.MaterialButton) view;
        Context context = view.getContext();
        button.setSingleLine(true);
        button.setMaxLines(1);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
        int padH = ExtraSettingsUi.dp(context, 6);
        button.setPadding(padH, button.getPaddingTop(), padH, button.getPaddingBottom());
        button.setIconSize(ExtraSettingsUi.dp(context, 16));
        button.setIconPadding(ExtraSettingsUi.dp(context, 2));
        button.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
    }

    /**
     * 从页面内容向上找到「页容器」（首个包含多个子节点且自身不是首个子节点），
     * 给其第一个子节点（顶部标题栏）补状态栏内边距。
     */
    public static void padPageTopHeader(Context context, View content, int extraDp) {
        View node = content;
        for (int depth = 0; depth < 6 && node != null; depth++) {
            ViewParent parent = node.getParent();
            if (!(parent instanceof ViewGroup)) {
                return;
            }
            ViewGroup group = (ViewGroup) parent;
            if (group.getChildCount() >= 2 && group.getChildAt(0) != node) {
                View header = group.getChildAt(0);
                if (!(header instanceof android.widget.ScrollView)) {
                    ensureTopInset(context, header, extraDp);
                    return;
                }
            }
            node = group;
        }
    }

    public static String tr(Context context, String hans, String hant, String en) {
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        if (locale == null) {
            return en;
        }
        String lang = locale.getLanguage();
        if (!"zh".equalsIgnoreCase(lang)) {
            return en;
        }
        String script = locale.getScript();
        String country = locale.getCountry();
        if ("Hant".equalsIgnoreCase(script) || "TW".equalsIgnoreCase(country) || "HK".equalsIgnoreCase(country) || "MO".equalsIgnoreCase(country)) {
            return hant;
        }
        return hans;
    }

    public static List<View> extractChildren(ViewGroup parent) {
        List<View> children = new ArrayList<>();
        if (parent == null) {
            return children;
        }
        while (parent.getChildCount() > 0) {
            View child = parent.getChildAt(0);
            parent.removeViewAt(0);
            children.add(child);
        }
        return children;
    }

    public static MaterialCardView buildSectionCard(Context context, int iconRes, String titleText, String subtitleText, View trailing) {
        MaterialCardView card = ExtraSettingsUi.card(context);
        LinearLayout content = ExtraSettingsUi.cardContent(context, card);
        LinearLayout header = ExtraSettingsUi.horizontal(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(ExtraSettingsUi.iconCircle(context, iconRes, ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER));

        LinearLayout texts = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(ExtraSettingsUi.dp(context, 14));
        header.addView(texts, textParams);
        texts.addView(ExtraSettingsUi.sectionTitle(context, titleText));
        if (subtitleText != null && !subtitleText.isEmpty()) {
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subParams.topMargin = ExtraSettingsUi.dp(context, 4);
            texts.addView(ExtraSettingsUi.body(context, subtitleText), subParams);
        }
        if (trailing != null) {
            header.addView(trailing);
        }
        content.addView(header);
        return card;
    }

    public static LinearLayout getCardInnerLinear(MaterialCardView card) {
        if (card.getChildCount() > 0 && card.getChildAt(0) instanceof LinearLayout) {
            return (LinearLayout) card.getChildAt(0);
        }
        return null;
    }

    public static void addColumnRow(Context context, LinearLayout root, View left, View right, float leftWeight, float rightWeight, int gapDp) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.TOP);

        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, leftWeight);
        row.addView(left, lpLeft);

        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, rightWeight);
        lpRight.setMarginStart(ExtraSettingsUi.dp(context, gapDp));
        row.addView(right, lpRight);

        ExtraSettingsUi.addCardSpacing(root, row);
    }

    public static void addEqualGridRow(Context context, LinearLayout root, int gapDp, int spacingTopDp, View... views) {
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.TOP);
        for (int i = 0; i < views.length; i++) {
            boolean isEmpty = views[i] == null;
            View child = !isEmpty ? views[i] : new View(context);
            int childHeight = isEmpty ? 1 : ViewGroup.LayoutParams.MATCH_PARENT;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, childHeight, 1f);
            if (i > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(context, gapDp));
            }
            row.addView(child, lp);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = root.getChildCount() == 0 ? 0 : ExtraSettingsUi.dp(context, spacingTopDp);
        root.addView(row, rowParams);
    }

    public static void stretchCardToFill(View cardView, boolean anchorLastToBottom) {
        if (!(cardView instanceof ViewGroup)) {
            return;
        }
        ViewGroup vg = (ViewGroup) cardView;
        if (vg.getChildCount() == 0) {
            return;
        }
        View inner = vg.getChildAt(0);
        ViewGroup.LayoutParams lp = inner.getLayoutParams();
        if (lp != null) {
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            inner.setLayoutParams(lp);
        }
        if (anchorLastToBottom && inner instanceof LinearLayout) {
            LinearLayout ll = (LinearLayout) inner;
            if (ll.getChildCount() >= 2) {
                ll.addView(
                    new View(cardView.getContext()),
                    ll.getChildCount() - 1,
                    new LinearLayout.LayoutParams(1, 0, 1f)
                );
            }
        }
    }

    public static void centerSingleRowCardContent(View cardView) {
        if (!(cardView instanceof ViewGroup)) {
            return;
        }
        ViewGroup vg = (ViewGroup) cardView;
        if (vg.getChildCount() == 0) {
            return;
        }
        View inner = vg.getChildAt(0);
        ViewGroup.LayoutParams lp = inner.getLayoutParams();
        if (lp != null) {
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            inner.setLayoutParams(lp);
        }
        if (inner instanceof LinearLayout) {
            ((LinearLayout) inner).setGravity(Gravity.CENTER_VERTICAL);
        }
    }

    public static void clampSettingsCardItems(View cardView, int maxDescLines) {
        if (!(cardView instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = getCardInnerLinear((MaterialCardView) cardView);
        if (inner == null) {
            return;
        }
        // Start from index 1 to preserve the top section header untouched
        for (int i = 1; i < inner.getChildCount(); i++) {
            clampSingleSettingItem(inner.getChildAt(i), maxDescLines);
        }
    }

    public static void clampSingleSettingItem(View itemView, int maxDescLines) {
        if (!(itemView instanceof MaterialCardView)) {
            return;
        }
        LinearLayout rowContent = getCardInnerLinear((MaterialCardView) itemView);
        if (rowContent == null || rowContent.getChildCount() == 0) {
            return;
        }
        View rowView = rowContent.getChildAt(0);
        if (!(rowView instanceof LinearLayout)) {
            return;
        }
        LinearLayout row = (LinearLayout) rowView;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child instanceof LinearLayout && ((LinearLayout) child).getOrientation() == LinearLayout.VERTICAL) {
                LinearLayout textCol = (LinearLayout) child;
                for (int t = 1; t < textCol.getChildCount(); t++) {
                    View tv = textCol.getChildAt(t);
                    if (tv instanceof TextView) {
                        TextView desc = (TextView) tv;
                        desc.setMaxLines(maxDescLines);
                        desc.setEllipsize(TextUtils.TruncateAt.END);
                    }
                }
            }
        }
    }

    public static void constrainBottomSheetInLandscape(BottomSheetDialog dialog) {
        if (dialog == null) {
            return;
        }
        Context context = dialog.getContext();
        if (!ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bottomSheet != null) {
            int widthPx = context.getResources().getDisplayMetrics().widthPixels;
            int maxPx = Math.min(widthPx - ExtraSettingsUi.dp(context, 48), ExtraSettingsUi.dp(context, 560));
            ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
            if (lp != null) {
                lp.width = maxPx;
                if (lp instanceof FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) lp).gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
                }
                bottomSheet.setLayoutParams(lp);
            }
        }
    }

    public static GradientDrawable makeRoundedBg(int color, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(color);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    private static final Pattern WORKSHOP_DESC_OPEN_PATTERN = Pattern.compile(
        "<div\\b[^>]*(?:id\\s*=\\s*\"highlightContent\"|class\\s*=\\s*\"[^\"]*\\bworkshopItemDescription\\b[^\"]*\")[^>]*>",
        Pattern.CASE_INSENSITIVE
    );

    public static String extractWorkshopDescription(String payload) {
        if (payload == null || payload.isEmpty()) {
            return "";
        }
        Matcher m = WORKSHOP_DESC_OPEN_PATTERN.matcher(payload);
        if (!m.find()) {
            return "";
        }
        int innerStart = m.end();
        String lower = payload.toLowerCase(Locale.ROOT);
        int cursor = innerStart;
        int depth = 1;
        int len = payload.length();

        while (cursor < len && depth > 0) {
            int nextOpen = findTagBoundary(lower, "<div", cursor);
            int nextClose = findTagBoundary(lower, "</div", cursor);
            if (nextClose < 0) {
                // Unclosed tag fallback: take rest of block up to next major Steam section if present
                int endFallback = len;
                cursor = endFallback;
                return cleanWorkshopHtmlToText(payload.substring(innerStart, endFallback));
            }
            if (nextOpen >= 0 && nextOpen < nextClose) {
                depth++;
                cursor = nextOpen + 4;
            } else {
                depth--;
                if (depth == 0) {
                    return cleanWorkshopHtmlToText(payload.substring(innerStart, nextClose));
                }
                cursor = nextClose + 5;
            }
        }
        return "";
    }

    private static int findTagBoundary(String lower, String tagPrefix, int fromIndex) {
        int idx = fromIndex;
        int prefixLen = tagPrefix.length();
        while (true) {
            int found = lower.indexOf(tagPrefix, idx);
            if (found < 0) {
                return -1;
            }
            int nextPos = found + prefixLen;
            if (nextPos >= lower.length()) {
                return found;
            }
            char c = lower.charAt(nextPos);
            if (c == '>' || c == '/' || Character.isWhitespace(c)) {
                return found;
            }
            idx = nextPos;
        }
    }

    @SuppressWarnings("deprecation")
    public static String cleanWorkshopHtmlToText(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        String s = html
            .replaceAll("(?is)<script\\b[^>]*>.*?</script>", "")
            .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
            .replaceAll("(?i)<br\\s*/?>", "\n")
            .replaceAll("(?i)<hr\\s*/?>", "\n────────\n")
            .replaceAll("(?i)<li\\b[^>]*>", "\n• ")
            .replaceAll("(?i)</(?:div|p|h[1-6]|li|tr|blockquote|pre|ul|ol|table)>", "\n");
        String decoded = Build.VERSION.SDK_INT >= 24
            ? Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
            : Html.fromHtml(s).toString();
        return formatWorkshopDetailDescription(decoded);
    }

    public static String formatWorkshopDetailDescription(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String s = text
            .replace("\uFFFC", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n');

        // Clean Steam BBCode tags if description came from ISteamRemoteStorage / IPublishedFileService JSON
        if (s.indexOf('[') >= 0) {
            s = s.replaceAll("(?is)\\[img\\][^\\[]*?\\[/img\\]", "")
                .replaceAll("(?is)\\[previewicon=[^\\]]*\\][^\\[]*?\\[/previewicon\\]", "")
                .replaceAll("(?i)\\[hr\\]\\s*\\[/hr\\]|\\[hr\\]", "\n────────\n")
                .replaceAll("(?is)\\[h[1-6]\\](.*?)\\[/h[1-6]\\]", "\n$1\n")
                .replaceAll("(?i)\\[\\*\\]", "\n• ")
                .replaceAll("(?is)\\[url=([^\\]]+)\\](.*?)\\[/url\\]", "$2 ($1)")
                .replaceAll("(?i)\\[/?(?:b|i|u|strike|spoiler|code|quote|list|olist|noparse|img|previewicon|url|h[1-6]|table|tr|th|td|center)(?:=[^\\]]*)?\\]", "");
        }

        // Collapse spaces/tabs within lines while preserving paragraph newlines
        String[] lines = s.split("\n", -1);
        StringBuilder sb = new StringBuilder(s.length());
        int blankRun = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].replace('\u00A0', ' ').replaceAll("[ \\t]+", " ").trim();
            if (line.isEmpty()) {
                if (sb.length() > 0 && blankRun < 1) {
                    sb.append('\n');
                    blankRun++;
                }
            } else {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(line);
                blankRun = 0;
            }
        }
        return sb.toString().trim();
    }

    private static final java.util.regex.Pattern P_IMG = java.util.regex.Pattern.compile("(?is)\\[img\\][^\\[]*?\\[/img\\]");
    private static final java.util.regex.Pattern P_PREVIEW = java.util.regex.Pattern.compile("(?is)\\[previewicon=[^\\]]*\\][^\\[]*?\\[/previewicon\\]");
    private static final java.util.regex.Pattern P_HR = java.util.regex.Pattern.compile("(?i)\\[hr\\]\\s*\\[/hr\\]|\\[hr\\]");
    private static final java.util.regex.Pattern P_HEADING = java.util.regex.Pattern.compile("(?is)\\[h[1-6]\\]\\s*(.*?)\\s*\\[/h[1-6]\\]\\s*");
    private static final java.util.regex.Pattern P_BULLET = java.util.regex.Pattern.compile("(?i)\\[\\*\\]");
    private static final java.util.regex.Pattern P_URL = java.util.regex.Pattern.compile("(?is)\\[url=[^\\]]+\\](.*?)\\[/url\\]");
    private static final java.util.regex.Pattern P_TAGS = java.util.regex.Pattern.compile("(?i)\\[/?(?:b|i|u|strike|spoiler|code|quote|list|olist|noparse|img|previewicon|url|h[1-6]|table|tr|th|td|center)(?:=[^\\]]*)?\\]");
    private static final java.util.regex.Pattern P_WS = java.util.regex.Pattern.compile("\\s+");
    private static final java.util.regex.Pattern P_TRAIL_DOT = java.util.regex.Pattern.compile("(?:\\s*·\\s*)+$");
    private static final android.util.LruCache<String, String> SUMMARY_CACHE = new android.util.LruCache<>(256);

    public static String cleanWorkshopSummaryText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String key = raw.length() > 300 ? raw.substring(0, 300) : raw;
        String cached = SUMMARY_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        String s = key.replace("\uFFFC", "").replace('\u00A0', ' ');
        if (s.indexOf('[') >= 0) {
            s = P_IMG.matcher(s).replaceAll(" ");
            s = P_PREVIEW.matcher(s).replaceAll(" ");
            s = P_HR.matcher(s).replaceAll(" ");
            s = P_HEADING.matcher(s).replaceAll("$1 · ");
            s = P_BULLET.matcher(s).replaceAll(" · ");
            s = P_URL.matcher(s).replaceAll("$1");
            s = P_TAGS.matcher(s).replaceAll("");
        }
        String cleaned = P_TRAIL_DOT.matcher(P_WS.matcher(s).replaceAll(" ")).replaceAll("").trim();
        SUMMARY_CACHE.put(key, cleaned);
        return cleaned;
    }
}
