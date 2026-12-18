package com.godot.game;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 设置页顶部搜索：按卡片内条目文本过滤，清空后恢复。 */
public final class TabletSettingsSearchHelper {
    private static final String SEARCH_TAG = "tablet_settings_search";
    private static final String EMPTY_TAG = "tablet_settings_search_empty";
    private static final List<View> HIDDEN = new ArrayList<>();

    private TabletSettingsSearchHelper() {
    }

    public static void attach(Context context, LinearLayout root) {
        if (context == null || root == null) {
            return;
        }
        removeEmptyHint(root);
        restoreAll();
        if (root.findViewWithTag(SEARCH_TAG) != null) {
            return;
        }

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setTag(SEARCH_TAG);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setTextSize(14f);
        input.setHint(TabletUiHelper.tr(context, "搜索设置项…", "搜尋設定項…", "Search settings…"));
        input.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
        input.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setPadding(
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 8),
            ExtraSettingsUi.dp(context, 14),
            ExtraSettingsUi.dp(context, 8)
        );
        GradientDrawable background = new GradientDrawable();
        background.setColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        background.setCornerRadius(ExtraSettingsUi.dp(context, 12));
        background.setStroke(ExtraSettingsUi.dp(context, 1), ExtraSettingsUi.COLOR_OUTLINE);
        input.setBackground(background);

        row.addView(input, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ExtraSettingsUi.dp(context, 42)
        ));

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowLp.bottomMargin = ExtraSettingsUi.dp(context, 10);
        root.addView(row, 0, rowLp);

        final Context appContext = context.getApplicationContext();
        final LinearLayout content = root;
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter(appContext, content, s == null ? "" : s.toString().trim());
            }
        });
    }

    private static void applyFilter(Context context, LinearLayout root, String query) {
        restoreAll();
        removeEmptyHint(root);
        if (query.isEmpty()) {
            return;
        }

        List<MaterialCardView> cards = new ArrayList<>();
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child != null && SEARCH_TAG.equals(child.getTag())) {
                continue;
            }
            collectCards(child, cards);
        }

        String needle = query.toLowerCase(Locale.getDefault());
        int visibleCards = 0;
        for (MaterialCardView card : cards) {
            if (filterCard(card, needle)) {
                visibleCards++;
            }
        }

        if (visibleCards == 0) {
            TextView empty = ExtraSettingsUi.caption(
                context,
                TabletUiHelper.tr(context, "没有匹配的设置项", "沒有符合的設定項", "No matching settings")
            );
            empty.setTag(EMPTY_TAG);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.topMargin = ExtraSettingsUi.dp(context, 16);
            root.addView(empty, lp);
        }
    }

    private static void collectCards(View view, List<MaterialCardView> out) {
        if (view instanceof MaterialCardView) {
            out.add((MaterialCardView) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectCards(group.getChildAt(i), out);
            }
        }
    }

    /**
     * 卡片内每个直接子 view 视为一个设置条目（标题行/开关行）；
     * 有匹配条目则保留卡片，否则整卡隐藏。
     */
    private static boolean filterCard(MaterialCardView card, String needle) {
        if (card.getChildCount() == 0 || !(card.getChildAt(0) instanceof ViewGroup)) {
            boolean matched = subtreeMatches(card, needle);
            if (!matched) {
                hide(card);
            }
            return matched;
        }
        ViewGroup content = (ViewGroup) card.getChildAt(0);
        boolean any = false;
        for (int i = 0; i < content.getChildCount(); i++) {
            View row = content.getChildAt(i);
            if (subtreeMatches(row, needle)) {
                any = true;
            } else {
                hide(row);
            }
        }
        if (!any) {
            hide(card);
        }
        return any;
    }

    private static boolean subtreeMatches(View view, String needle) {
        if (view == null) {
            return false;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.toString().toLowerCase(Locale.getDefault()).contains(needle)) {
                return true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (subtreeMatches(group.getChildAt(i), needle)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void hide(View view) {
        if (view != null && view.getVisibility() == View.VISIBLE) {
            view.setVisibility(View.GONE);
            HIDDEN.add(view);
        }
    }

    private static void restoreAll() {
        for (View view : HIDDEN) {
            if (view != null) {
                view.setVisibility(View.VISIBLE);
            }
        }
        HIDDEN.clear();
    }

    private static void removeEmptyHint(LinearLayout root) {
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View child = root.getChildAt(i);
            if (child != null && EMPTY_TAG.equals(child.getTag())) {
                root.removeViewAt(i);
            }
        }
    }
}
