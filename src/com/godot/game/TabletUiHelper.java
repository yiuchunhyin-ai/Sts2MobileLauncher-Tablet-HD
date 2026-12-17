package com.godot.game;

import android.content.Context;
import android.content.res.Configuration;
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

    /** 给 view 的顶部外边距至少补足状态栏高度，用于把侧边导航栏整体下移到状态栏下方。 */
    public static void applyTopMarginInset(Context context, View view) {
        if (view == null || context == null) {
            return;
        }
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
        int inset = statusBarInsetPx(context);
        if (mlp.topMargin < inset) {
            mlp.topMargin = inset;
            view.setLayoutParams(mlp);
        }
    }

    /**
     * 在状态栏下沿叠加一条低对比度细分隔线（横贯全宽），
     * 让导航栏/内容与状态栏区域之间成为有意的分割线而不是生硬色块边缘。
     */
    public static void attachStatusBarDivider(android.app.Activity activity) {
        if (activity == null) {
            return;
        }
        int inset = statusBarInsetPx(activity);
        if (inset <= 0) {
            return;
        }
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) {
            return;
        }
        ViewGroup root = (ViewGroup) content;
        View divider = root.findViewWithTag("tablet_status_bar_divider");
        if (divider == null) {
            divider = new View(activity);
            divider.setTag("tablet_status_bar_divider");
            int lineColor = (ExtraSettingsUi.COLOR_OUTLINE & 0x00FFFFFF) | 0x55000000;
            divider.setBackgroundColor(lineColor);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, ExtraSettingsUi.dp(activity, 1))
            );
            lp.gravity = Gravity.TOP;
            lp.topMargin = inset;
            root.addView(divider, lp);
        } else {
            ViewGroup.LayoutParams lp = divider.getLayoutParams();
            if (lp instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) lp).topMargin = inset;
                divider.setLayoutParams(lp);
            }
        }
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

    public static String cleanWorkshopSummaryText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String s = raw.replace("\uFFFC", "").replace('\u00A0', ' ');
        if (s.indexOf('[') >= 0) {
            s = s.replaceAll("(?is)\\[img\\][^\\[]*?\\[/img\\]", " ")
                .replaceAll("(?is)\\[previewicon=[^\\]]*\\][^\\[]*?\\[/previewicon\\]", " ")
                .replaceAll("(?i)\\[hr\\]\\s*\\[/hr\\]|\\[hr\\]", " ")
                .replaceAll("(?is)\\[h[1-6]\\]\\s*(.*?)\\s*\\[/h[1-6]\\]\\s*", "$1 · ")
                .replaceAll("(?i)\\[\\*\\]", " · ")
                .replaceAll("(?is)\\[url=[^\\]]+\\](.*?)\\[/url\\]", "$1")
                .replaceAll("(?i)\\[/?(?:b|i|u|strike|spoiler|code|quote|list|olist|noparse|img|previewicon|url|h[1-6]|table|tr|th|td|center)(?:=[^\\]]*)?\\]", "");
        }
        return s.replaceAll("\\s+", " ").replaceAll("(?:\\s*·\\s*)+$", "").trim();
    }
}
