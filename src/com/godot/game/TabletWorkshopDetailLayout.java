package com.godot.game;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import java.util.List;

public final class TabletWorkshopDetailLayout {
    private static final int COMMENTS_PAGE_SIZE = 15;
    private static final int COLLAPSED_MAX_LINES = 6;
    private static final int TAG_DUAL_PANE = 0x57534450;

    private TabletWorkshopDetailLayout() {
    }

    public static void resetDetailHost(LinearLayout detailContainer) {
        if (detailContainer == null) {
            return;
        }
        ViewParent parent = detailContainer.getParent();
        if (!(parent instanceof ScrollView)) {
            return;
        }
        ScrollView scroll = (ScrollView) parent;
        scroll.setVisibility(View.VISIBLE);
        ViewParent grandParent = scroll.getParent();
        if (grandParent instanceof ViewGroup) {
            ViewGroup screen = (ViewGroup) grandParent;
            for (int i = screen.getChildCount() - 1; i >= 0; i--) {
                View child = screen.getChildAt(i);
                if (Integer.valueOf(TAG_DUAL_PANE).equals(child.getTag())) {
                    screen.removeViewAt(i);
                }
            }
        }
    }

    public static View buildRequiredItemRow(
        final SteamWorkshopActivity activity,
        final SteamWorkshopCatalog.RequiredItem required
    ) {
        LinearLayout row = ExtraSettingsUi.horizontal(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ExtraSettingsUi.dp(activity, 8);
        row.setPadding(pad, pad, pad, pad);
        row.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            0,
            0,
            ExtraSettingsUi.dp(activity, 12)
        ));
        ExtraSettingsUi.applyRipple(row);

        ImageView thumb = new ImageView(activity);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_CONTAINER,
            0,
            0,
            ExtraSettingsUi.dp(activity, 8)
        ));
        int thumbPx = ExtraSettingsUi.dp(activity, 42);
        row.addView(thumb, new LinearLayout.LayoutParams(thumbPx, thumbPx));
        if (activity.imageLoader != null && !TextUtils.isEmpty(required.getPreviewUrl())) {
            activity.imageLoader.load(required.getPreviewUrl(), thumb);
        }

        LinearLayout texts = ExtraSettingsUi.vertical(activity);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(activity, 12));
        row.addView(texts, tLp);

        TextView title = ExtraSettingsUi.text(activity, required.getTitle(), 14f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);
        texts.addView(ExtraSettingsUi.caption(activity, "#" + required.getPublishedFileId()));

        String reqId = required.getPublishedFileId();
        SteamWorkshopLibrary.Entry installedEntry = activity.tabletFindLibraryEntry(reqId);
        boolean installed = installedEntry != null && activity.tabletIsLibraryEntryInstalled(installedEntry);
        boolean busy = TabletWorkshopDownloadManager.getInstance(activity).isItemBusy(reqId);

        String badgeText;
        int badgeBg;
        int badgeFg;
        if (installed) {
            badgeText = TabletUiHelper.tr(activity, "已安装", "已安裝", "Installed");
            badgeBg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
            badgeFg = ExtraSettingsUi.COLOR_PRIMARY;
        } else if (busy) {
            badgeText = TabletUiHelper.tr(activity, "队列中", "佇列中", "Queued");
            badgeBg = ExtraSettingsUi.COLOR_PRIMARY_CONTAINER;
            badgeFg = ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER;
        } else {
            badgeText = TabletUiHelper.tr(activity, "未安装 · 查看", "未安裝 · 查看", "Missing · Open");
            badgeBg = TabletThemeManager.warningTint(45, 32);
            badgeFg = ExtraSettingsUi.COLOR_WARNING;
        }

        TextView badge = ExtraSettingsUi.text(activity, badgeText, 11f, badgeFg, Typeface.BOLD);
        badge.setSingleLine(true);
        badge.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4));
        badge.setBackground(TabletUiHelper.makeRoundedBg(badgeBg, 0, 0, ExtraSettingsUi.dp(activity, 999)));
        row.addView(badge);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!TextUtils.isEmpty(reqId)) {
                    activity.tabletOpenItemById(reqId);
                } else {
                    activity.tabletOpenWorkshopUrl(required.getWorkshopUrl());
                }
            }
        });
        return row;
    }

    public static void applyDetailLayout(
        SteamWorkshopActivity activity,
        LinearLayout detailContainer,
        SteamWorkshopCatalog.Item item
    ) {
        if (activity == null || detailContainer == null || item == null) {
            return;
        }

        resetDetailHost(detailContainer);

        List<View> originalChildren = TabletUiHelper.extractChildren(detailContainer);
        if (originalChildren.isEmpty()) {
            return;
        }

        View commentsSection = buildCommentsSection(activity, item);

        if (ExtraSettingsUi.isWideLayout(activity)
            && detailContainer.getParent() instanceof ScrollView
            && detailContainer.getParent().getParent() instanceof LinearLayout) {
            ScrollView origScroll = (ScrollView) detailContainer.getParent();
            LinearLayout screen = (LinearLayout) origScroll.getParent();

            LinearLayout dualPaneRow = ExtraSettingsUi.horizontal(activity);
            dualPaneRow.setTag(TAG_DUAL_PANE);
            dualPaneRow.setBaselineAligned(false);
            dualPaneRow.setGravity(Gravity.TOP);
            int hPad = ExtraSettingsUi.pageHorizontalPadding(activity);
            dualPaneRow.setPadding(hPad, 0, hPad, 0);
            SystemBarInsetsHelper.applySystemBarPadding(dualPaneRow, false, true, false, true);

            // Left independent ScrollView: Cover + Stats + Actions + Screenshots + Required + Description + InfoGrid
            ScrollView leftScroll = new ScrollView(activity);
            leftScroll.setVerticalScrollBarEnabled(true);
            leftScroll.setClipToPadding(false);
            LinearLayout leftCol = ExtraSettingsUi.vertical(activity);
            leftCol.setClipToPadding(false);
            leftCol.setPadding(0, ExtraSettingsUi.dp(activity, 16), ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 32));
            SystemBarInsetsHelper.applySystemBarPadding(leftCol, false, false, true, false);
            for (int i = 0; i < originalChildren.size(); i++) {
                View child = originalChildren.get(i);
                if (i == 0) {
                    leftCol.addView(child, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                } else {
                    ExtraSettingsUi.addCardSpacing(leftCol, child);
                }
            }
            leftScroll.addView(leftCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            dualPaneRow.addView(leftScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));

            // Right independent ScrollView: Comments ONLY
            ScrollView rightScroll = new ScrollView(activity);
            rightScroll.setVerticalScrollBarEnabled(true);
            rightScroll.setClipToPadding(false);
            LinearLayout rightCol = ExtraSettingsUi.vertical(activity);
            rightCol.setClipToPadding(false);
            rightCol.setPadding(ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 16), 0, ExtraSettingsUi.dp(activity, 32));
            SystemBarInsetsHelper.applySystemBarPadding(rightCol, false, false, true, false);
            rightCol.addView(commentsSection, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            rightScroll.addView(rightCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.95f);
            rightLp.setMarginStart(ExtraSettingsUi.dp(activity, 16));
            dualPaneRow.addView(rightScroll, rightLp);

            origScroll.setVisibility(View.GONE);
            screen.addView(dualPaneRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            // Portrait: preserve exact vertical order and place comments at the very bottom
            for (int i = 0; i < originalChildren.size(); i++) {
                View child = originalChildren.get(i);
                if (i == 0) {
                    detailContainer.addView(child, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                } else {
                    ExtraSettingsUi.addCardSpacing(detailContainer, child);
                }
            }
            ExtraSettingsUi.addCardSpacing(detailContainer, commentsSection);
        }
    }

    private static View buildCommentsSection(SteamWorkshopActivity activity, SteamWorkshopCatalog.Item item) {
        final String fileId = item.getPublishedFileId();
        final String modAuthorName = item.getAuthorName() != null ? item.getAuthorName().trim() : "";
        final int capturedGen = activity.detailGeneration;

        MaterialCardView card = ExtraSettingsUi.card(activity);
        card.setRadius(ExtraSettingsUi.dp(activity, 16));
        card.setStrokeColor(TabletThemeManager.subtleStroke());
        card.setStrokeWidth(ExtraSettingsUi.dp(activity, 1));
        LinearLayout content = ExtraSettingsUi.cardContent(activity, card);

        // Header row: Icon + Title + Count badge + "Open on Steam" action
        LinearLayout header = ExtraSettingsUi.horizontal(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView headerIcon = ExtraSettingsUi.icon(activity, R.drawable.ic_groups_24, ExtraSettingsUi.COLOR_PRIMARY, 20);
        header.addView(headerIcon);

        TextView titleView = ExtraSettingsUi.sectionTitle(
            activity,
            TabletUiHelper.tr(activity, "玩家评论", "玩家評論", "Comments")
        );
        titleView.setSingleLine(true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
        header.addView(titleView, titleLp);

        final TextView countBadge = ExtraSettingsUi.text(activity, "", 12f, ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER, Typeface.BOLD);
        countBadge.setSingleLine(true);
        countBadge.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 2), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 2));
        countBadge.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0, 0, ExtraSettingsUi.dp(activity, 999)));
        countBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
        header.addView(countBadge, badgeLp);

        header.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView openSteamLink = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "去 Steam 评论", "前往 Steam 評論", "Open in Steam"),
            12.5f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        openSteamLink.setSingleLine(true);
        openSteamLink.setPadding(ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 6));
        openSteamLink.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_SURFACE_VARIANT, 0, 0, ExtraSettingsUi.dp(activity, 999)));
        openSteamLink.setClickable(true);
        openSteamLink.setFocusable(true);
        openSteamLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.tabletOpenWorkshopUrl("https://steamcommunity.com/sharedfiles/filedetails/?id=" + fileId);
            }
        });
        header.addView(openSteamLink);

        content.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final LinearLayout commentsList = ExtraSettingsUi.vertical(activity);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        listLp.topMargin = ExtraSettingsUi.dp(activity, 12);
        content.addView(commentsList, listLp);

        final LinearLayout footerBox = ExtraSettingsUi.vertical(activity);
        footerBox.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = ExtraSettingsUi.dp(activity, 10);
        content.addView(footerBox, footLp);

        WorkshopCommentModels.CommentThreadState existing = WorkshopCommentModels.getCachedState(fileId);
        if (existing == null) {
            long creatorId = item.getCreatorSteamId();
            existing = new WorkshopCommentModels.CommentThreadState(fileId, creatorId > 0 ? String.valueOf(creatorId) : "", 0);
            WorkshopCommentModels.putCachedState(existing);
        } else if (existing.ownerSteamId.isEmpty() && item.getCreatorSteamId() > 0) {
            WorkshopCommentModels.CommentThreadState upgraded = new WorkshopCommentModels.CommentThreadState(
                fileId,
                String.valueOf(item.getCreatorSteamId()),
                existing.totalCount
            );
            upgraded.appendComments(existing.comments, existing.totalCount, 0, existing.comments.size());
            upgraded.hasMore = existing.totalCount > upgraded.nextStart;
            existing = upgraded;
            WorkshopCommentModels.putCachedState(existing);
        }

        final WorkshopCommentModels.CommentThreadState state = existing;
        final int[] renderedCount = new int[]{0};

        if (!state.comments.isEmpty()) {
            appendRenderedComments(activity, commentsList, state.comments, renderedCount, modAuthorName);
            updateCountBadge(activity, countBadge, state.totalCount, state.comments.size());
            if (state.hasMore) {
                showLoadMoreFooter(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
            } else {
                showLoadedAllFooter(activity, footerBox, state.comments.size());
            }
        } else if (state.parsedFromPage && state.totalCount == 0) {
            updateCountBadge(activity, countBadge, 0, 0);
            showEmptyCommentsState(activity, footerBox);
        } else if (!state.ownerSteamId.isEmpty()) {
            updateCountBadge(activity, countBadge, state.totalCount, 0);
            triggerFetchNextPage(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
        } else {
            // Attempt direct community HTML fetch if detail came from API cache without community HTML
            fetchCommunityPageFallback(activity, footerBox, commentsList, countBadge, fileId, renderedCount, modAuthorName, capturedGen);
        }

        return card;
    }

    private static void appendRenderedComments(
        Context context,
        LinearLayout commentsList,
        List<WorkshopCommentModels.CommentItem> allComments,
        int[] renderedCount,
        String modAuthorName
    ) {
        SteamWorkshopActivity activity = context instanceof SteamWorkshopActivity ? (SteamWorkshopActivity) context : null;
        for (int i = renderedCount[0]; i < allComments.size(); i++) {
            WorkshopCommentModels.CommentItem c = allComments.get(i);
            View itemView = buildSingleCommentCard(activity, c, modAuthorName);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (commentsList.getChildCount() > 0) {
                lp.topMargin = ExtraSettingsUi.dp(context, 10);
            }
            commentsList.addView(itemView, lp);
        }
        renderedCount[0] = allComments.size();
    }

    private static View buildSingleCommentCard(
        SteamWorkshopActivity activity,
        WorkshopCommentModels.CommentItem comment,
        String modAuthorName
    ) {
        MaterialCardView rowCard = ExtraSettingsUi.card(activity);
        rowCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        rowCard.setStrokeWidth(0);
        rowCard.setRadius(ExtraSettingsUi.dp(activity, 12));

        LinearLayout inner = ExtraSettingsUi.vertical(activity);
        int padH = ExtraSettingsUi.dp(activity, 14);
        int padV = ExtraSettingsUi.dp(activity, 12);
        inner.setPadding(padH, padV, padH, padV);

        // Author header row
        LinearLayout metaRow = ExtraSettingsUi.horizontal(activity);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        int avatarSize = ExtraSettingsUi.dp(activity, 34);
        MaterialCardView avatarWrap = ExtraSettingsUi.card(activity);
        avatarWrap.setRadius(avatarSize / 2f);
        avatarWrap.setStrokeWidth(0);
        avatarWrap.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_CONTAINER);

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setLayoutParams(new ViewGroup.LayoutParams(avatarSize, avatarSize));
        avatarWrap.addView(avatar, new ViewGroup.LayoutParams(avatarSize, avatarSize));
        if (activity.imageLoader != null) {
            activity.imageLoader.load(comment.avatarUrl, avatar);
        }
        metaRow.addView(avatarWrap, new LinearLayout.LayoutParams(avatarSize, avatarSize));

        LinearLayout authorInfo = ExtraSettingsUi.vertical(activity);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));

        LinearLayout nameLine = ExtraSettingsUi.horizontal(activity);
        nameLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView authorTv = ExtraSettingsUi.text(activity, comment.authorName, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.BOLD);
        authorTv.setSingleLine(true);
        authorTv.setEllipsize(TextUtils.TruncateAt.END);
        nameLine.addView(authorTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean authorMatch = comment.isAuthor
            || (!modAuthorName.isEmpty() && modAuthorName.equalsIgnoreCase(comment.authorName.trim()));
        if (authorMatch) {
            TextView authorTag = ExtraSettingsUi.text(
                activity,
                TabletUiHelper.tr(activity, "作者", "作者", "Author"),
                10.5f,
                ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER,
                Typeface.BOLD
            );
            authorTag.setPadding(ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 1), ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 1));
            authorTag.setBackground(TabletUiHelper.makeRoundedBg(ExtraSettingsUi.COLOR_PRIMARY_CONTAINER, 0, 0, ExtraSettingsUi.dp(activity, 6)));
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tagLp.setMarginStart(ExtraSettingsUi.dp(activity, 6));
            nameLine.addView(authorTag, tagLp);
        }
        authorInfo.addView(nameLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (comment.timestampText != null && !comment.timestampText.isEmpty()) {
            TextView timeTv = ExtraSettingsUi.text(activity, comment.timestampText, 11.5f, ExtraSettingsUi.COLOR_MUTED, Typeface.NORMAL);
            timeTv.setSingleLine(true);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = ExtraSettingsUi.dp(activity, 1);
            authorInfo.addView(timeTv, tLp);
        }
        metaRow.addView(authorInfo, infoLp);
        inner.addView(metaRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Body text with default 6-line folding for long comments
        final TextView bodyTv = ExtraSettingsUi.text(activity, comment.bodyText, 13.5f, ExtraSettingsUi.COLOR_ON_SURFACE, Typeface.NORMAL);
        bodyTv.setLineSpacing(ExtraSettingsUi.dp(activity, 3f), 1.0f);
        bodyTv.setMaxLines(COLLAPSED_MAX_LINES);
        bodyTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = ExtraSettingsUi.dp(activity, 8);
        inner.addView(bodyTv, bodyLp);

        final TextView expandBtn = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "展开全文", "展開全文", "Read more"),
            12.5f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        expandBtn.setPadding(0, ExtraSettingsUi.dp(activity, 6), ExtraSettingsUi.dp(activity, 8), 0);
        expandBtn.setVisibility(View.GONE);
        inner.addView(expandBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final boolean[] expanded = new boolean[]{false};
        expandBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                if (expanded[0]) {
                    bodyTv.setMaxLines(Integer.MAX_VALUE);
                    bodyTv.setEllipsize(null);
                    expandBtn.setText(TabletUiHelper.tr(activity, "收起", "收起", "Collapse"));
                } else {
                    bodyTv.setMaxLines(COLLAPSED_MAX_LINES);
                    bodyTv.setEllipsize(TextUtils.TruncateAt.END);
                    expandBtn.setText(TabletUiHelper.tr(activity, "展开全文", "展開全文", "Read more"));
                }
            }
        });

        bodyTv.post(new Runnable() {
            @Override
            public void run() {
                if (bodyTv.getLayout() != null) {
                    int lc = bodyTv.getLayout().getLineCount();
                    if (lc > COLLAPSED_MAX_LINES || (lc == COLLAPSED_MAX_LINES && bodyTv.getLayout().getEllipsisCount(lc - 1) > 0)) {
                        expandBtn.setVisibility(View.VISIBLE);
                    }
                }
            }
        });

        rowCard.addView(inner, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return rowCard;
    }

    private static void triggerFetchNextPage(
        final SteamWorkshopActivity activity,
        final LinearLayout footerBox,
        final LinearLayout commentsList,
        final TextView countBadge,
        final WorkshopCommentModels.CommentThreadState state,
        final int[] renderedCount,
        final String modAuthorName,
        final int capturedGen
    ) {
        showLoadingFooter(activity, footerBox);
        activity.tabletRunBg("sts2-workshop-comments", new Runnable() {
            @Override
            public void run() {
                Exception error = null;
                try {
                    okhttp3.OkHttpClient client = activity.catalog != null ? activity.catalog.tabletHttpClient() : null;
                    WorkshopCommentModels.fetchCommentPage(client, state, state.nextStart, COMMENTS_PAGE_SIZE);
                } catch (Exception e) {
                    error = e;
                }
                final Exception finalErr = error;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.destroyed || activity.detailGeneration != capturedGen) {
                            return;
                        }
                        if (finalErr != null) {
                            showRetryFooter(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
                            return;
                        }
                        appendRenderedComments(activity, commentsList, state.comments, renderedCount, modAuthorName);
                        updateCountBadge(activity, countBadge, state.totalCount, state.comments.size());
                        if (state.comments.isEmpty()) {
                            showEmptyCommentsState(activity, footerBox);
                        } else if (state.hasMore) {
                            showLoadMoreFooter(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
                        } else {
                            showLoadedAllFooter(activity, footerBox, state.comments.size());
                        }
                    }
                });
            }
        });
    }

    private static void fetchCommunityPageFallback(
        final SteamWorkshopActivity activity,
        final LinearLayout footerBox,
        final LinearLayout commentsList,
        final TextView countBadge,
        final String fileId,
        final int[] renderedCount,
        final String modAuthorName,
        final int capturedGen
    ) {
        showLoadingFooter(activity, footerBox);
        activity.tabletRunBg("sts2-workshop-comments-page", new Runnable() {
            @Override
            public void run() {
                WorkshopCommentModels.CommentThreadState fetched = null;
                Exception error = null;
                try {
                    okhttp3.OkHttpClient client = activity.catalog != null ? activity.catalog.tabletHttpClient() : null;
                    if (client == null) {
                        throw new java.io.IOException("Catalog HTTP client unavailable");
                    }
                    String url = "https://steamcommunity.com/sharedfiles/filedetails/?id=" + fileId + "&l=schinese";
                    okhttp3.Request req = new okhttp3.Request.Builder()
                        .url(url)
                        .header("User-Agent", "WorkshopOnAndroid/1.0")
                        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                        .build();
                    try (okhttp3.Response resp = client.newCall(req).execute()) {
                        if (!resp.isSuccessful()) {
                            throw new java.io.IOException("HTTP " + resp.code());
                        }
                        String html = resp.body() != null ? resp.body().string() : "";
                        fetched = WorkshopCommentModels.parseCommunityCommentsFromPage(html, fileId);
                        WorkshopCommentModels.putCachedState(fetched);
                    }
                } catch (Exception e) {
                    error = e;
                }
                final WorkshopCommentModels.CommentThreadState finalState = fetched;
                final Exception finalErr = error;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.destroyed || activity.detailGeneration != capturedGen) {
                            return;
                        }
                        if (finalErr != null || finalState == null) {
                            showEmptyCommentsState(activity, footerBox);
                            return;
                        }
                        appendRenderedComments(activity, commentsList, finalState.comments, renderedCount, modAuthorName);
                        updateCountBadge(activity, countBadge, finalState.totalCount, finalState.comments.size());
                        if (finalState.comments.isEmpty() && !finalState.hasMore) {
                            showEmptyCommentsState(activity, footerBox);
                        } else if (finalState.hasMore) {
                            showLoadMoreFooter(activity, footerBox, commentsList, countBadge, finalState, renderedCount, modAuthorName, capturedGen);
                        } else {
                            showLoadedAllFooter(activity, footerBox, finalState.comments.size());
                        }
                    }
                });
            }
        });
    }

    private static void updateCountBadge(Context context, TextView badge, int totalCount, int loadedCount) {
        int displayCount = Math.max(totalCount, loadedCount);
        if (displayCount <= 0) {
            badge.setText("0");
        } else {
            badge.setText(TabletUiHelper.tr(context, displayCount + " 条", displayCount + " 則", String.valueOf(displayCount)));
        }
        badge.setVisibility(View.VISIBLE);
    }

    private static void showLoadingFooter(Context context, LinearLayout footerBox) {
        footerBox.removeAllViews();
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, ExtraSettingsUi.dp(context, 8), 0, ExtraSettingsUi.dp(context, 4));
        ProgressBar pb = new ProgressBar(context);
        int size = ExtraSettingsUi.dp(context, 20);
        row.addView(pb, new LinearLayout.LayoutParams(size, size));
        TextView tv = ExtraSettingsUi.caption(context, TabletUiHelper.tr(context, "正在加载评论…", "正在載入評論…", "Loading comments..."));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
        row.addView(tv, tLp);
        footerBox.addView(row);
    }

    private static void showEmptyCommentsState(Context context, LinearLayout footerBox) {
        footerBox.removeAllViews();
        TextView tv = ExtraSettingsUi.caption(context, TabletUiHelper.tr(context, "暂无玩家评论", "暫無玩家評論", "No comments yet"));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, ExtraSettingsUi.dp(context, 8), 0, ExtraSettingsUi.dp(context, 8));
        footerBox.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void showLoadedAllFooter(Context context, LinearLayout footerBox, int totalLoaded) {
        footerBox.removeAllViews();
        TextView tv = ExtraSettingsUi.caption(
            context,
            TabletUiHelper.tr(context, "已展示全部 " + totalLoaded + " 条评论", "已顯示全部 " + totalLoaded + " 則評論", "Showing all " + totalLoaded + " comments")
        );
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, ExtraSettingsUi.dp(context, 4), 0, ExtraSettingsUi.dp(context, 2));
        footerBox.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void showLoadMoreFooter(
        final SteamWorkshopActivity activity,
        final LinearLayout footerBox,
        final LinearLayout commentsList,
        final TextView countBadge,
        final WorkshopCommentModels.CommentThreadState state,
        final int[] renderedCount,
        final String modAuthorName,
        final int capturedGen
    ) {
        footerBox.removeAllViews();
        String label = TabletUiHelper.tr(
            activity,
            "加载更多评论（已加载 " + state.comments.size() + " / " + state.totalCount + "）",
            "載入更多評論（已載入 " + state.comments.size() + " / " + state.totalCount + "）",
            "Load more comments (" + state.comments.size() + " / " + state.totalCount + ")"
        );
        TextView btn = buildFooterPillButton(activity, label, ExtraSettingsUi.COLOR_PRIMARY);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerFetchNextPage(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
            }
        });
        footerBox.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void showRetryFooter(
        final SteamWorkshopActivity activity,
        final LinearLayout footerBox,
        final LinearLayout commentsList,
        final TextView countBadge,
        final WorkshopCommentModels.CommentThreadState state,
        final int[] renderedCount,
        final String modAuthorName,
        final int capturedGen
    ) {
        footerBox.removeAllViews();
        TextView btn = buildFooterPillButton(
            activity,
            TabletUiHelper.tr(activity, "评论加载失败，点击重试", "評論載入失敗，點擊重試", "Failed to load comments. Tap to retry"),
            ExtraSettingsUi.COLOR_ERROR
        );
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerFetchNextPage(activity, footerBox, commentsList, countBadge, state, renderedCount, modAuthorName, capturedGen);
            }
        });
        footerBox.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static TextView buildFooterPillButton(Context context, String label, int textColor) {
        TextView btn = ExtraSettingsUi.text(context, label, 13f, textColor, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(ExtraSettingsUi.dp(context, 42));
        btn.setPadding(ExtraSettingsUi.dp(context, 16), ExtraSettingsUi.dp(context, 10), ExtraSettingsUi.dp(context, 16), ExtraSettingsUi.dp(context, 10));
        btn.setBackground(TabletUiHelper.makeRoundedBg(
            ExtraSettingsUi.COLOR_SURFACE_VARIANT,
            TabletThemeManager.subtleStroke(),
            ExtraSettingsUi.dp(context, 1),
            ExtraSettingsUi.dp(context, 999)
        ));
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }
}
