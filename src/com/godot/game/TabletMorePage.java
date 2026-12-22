package com.godot.game;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;

/** 「更多」一级页：把设置与关于收进一个入口。 */
public final class TabletMorePage {
    private TabletMorePage() {
    }

    public static View create(final GameSettingsActivity activity) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = ExtraSettingsUi.vertical(activity);
        int pad = ExtraSettingsUi.dp(activity, 28);
        content.setPadding(pad, ExtraSettingsUi.dp(activity, 24), pad, ExtraSettingsUi.dp(activity, 32));

        content.addView(ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "更多", "更多", "More"),
            26f,
            ExtraSettingsUi.COLOR_ON_SURFACE,
            Typeface.BOLD
        ));
        content.addView(ExtraSettingsUi.caption(
            activity,
            TabletUiHelper.tr(
                activity,
                "设置与关于收在这里，左侧栏把位置留给更常用的诊断。",
                "設定與關於收在這裡，左側欄把位置留給更常用的診斷。",
                "Settings and About live here; the rail now keeps room for Diagnostics."
            )
        ));

        addCard(
            content,
            activity,
            R.drawable.ic_settings_24,
            TabletUiHelper.tr(activity, "设置", "設定", "Settings"),
            TabletUiHelper.tr(activity, "画面、操作、存档、系统与高级设置", "畫面、操作、存檔、系統與進階設定", "Display, controls, saves, system and advanced settings"),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activity.openSettings();
                }
            }
        );
        addCard(
            content,
            activity,
            R.drawable.ic_info_24,
            TabletUiHelper.tr(activity, "关于", "關於", "About"),
            TabletUiHelper.tr(activity, "版本、更新检查、作者与相关链接", "版本、更新檢查、作者與相關連結", "Version, updates, author and links"),
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activity.openAbout();
                }
            }
        );

        scroll.addView(content, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return scroll;
    }

    private static void addCard(
        LinearLayout parent,
        android.content.Context context,
        int iconRes,
        String title,
        String subtitle,
        View.OnClickListener listener
    ) {
        MaterialCardView card = ExtraSettingsUi.card(context);
        card.setRadius(ExtraSettingsUi.dp(context, 14));
        card.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE);
        card.setStrokeWidth(ExtraSettingsUi.dp(context, 1));
        card.setStrokeColor(TabletThemeManager.cardBorderColor());
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout inner = ExtraSettingsUi.cardContent(context, card);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ExtraSettingsUi.iconCircle(
            context,
            iconRes,
            ExtraSettingsUi.COLOR_PRIMARY_CONTAINER,
            ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
        ));

        LinearLayout texts = ExtraSettingsUi.vertical(context);
        texts.addView(ExtraSettingsUi.text(context, title, 15f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD));
        texts.addView(ExtraSettingsUi.caption(context, subtitle));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginStart(ExtraSettingsUi.dp(context, 14));
        row.addView(texts, textLp);
        row.addView(ExtraSettingsUi.icon(
            context,
            R.drawable.ic_ms_chevron_right_24,
            ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT,
            20
        ));
        inner.addView(row);
        card.setOnClickListener(listener);
        ExtraSettingsUi.addCardSpacing(parent, card);
    }
}
