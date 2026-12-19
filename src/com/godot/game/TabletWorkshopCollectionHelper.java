package com.godot.game;

import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;

public final class TabletWorkshopCollectionHelper {
    public static final class CollectionItem {
        public final String publishedFileId;
        public final String title;
        public final String author;
        public final String previewUrl;

        public CollectionItem(String publishedFileId, String title, String author, String previewUrl) {
            this.publishedFileId = publishedFileId != null ? publishedFileId : "";
            this.title = title != null ? title : "";
            this.author = author != null ? author : "";
            this.previewUrl = previewUrl != null ? previewUrl : "";
        }
    }

    private static final class TagOption {
        final String tagValue;
        final String zhCn;
        final String zhTw;
        final String en;

        TagOption(String tagValue, String zhCn, String zhTw, String en) {
            this.tagValue = tagValue;
            this.zhCn = zhCn;
            this.zhTw = zhTw;
            this.en = en;
        }
    }

    private static final TagOption[] TAG_OPTIONS = new TagOption[] {
        new TagOption("", "全部标签", "全部標籤", "All Tags"),
        new TagOption("Characters", "角色", "角色", "Characters"),
        new TagOption("Cards", "卡牌", "卡牌", "Cards"),
        new TagOption("Relics", "遗物", "遺物", "Relics"),
        new TagOption("UI", "界面", "介面", "UI"),
        new TagOption("Quality of Life", "便捷", "便捷", "QoL"),
        new TagOption("Skins", "皮肤", "皮膚", "Skins")
    };

    private static final String PREFS_NAME = "tablet_workshop_prefs";
    private static final String KEY_SEARCH_HISTORY = "search_history";
    private static final int MAX_HISTORY = 8;

    private static final String STATE_SCREEN = "tablet_ws_screen";
    private static final String STATE_QUERY = "tablet_ws_query";
    private static final String STATE_SUBS = "tablet_ws_subs";
    private static final String STATE_TAG = "tablet_ws_tag";
    private static final String STATE_DETAIL_ID = "tablet_ws_detail_id";

    private static final Pattern ID_PARAM_PATTERN = Pattern.compile("(?:[?&]|^)id=(\\d+)");
    private static final Pattern PURE_DIGITS_PATTERN = Pattern.compile("^\\d{5,}$");
    private static final Pattern COLLECTION_ITEM_OPEN = Pattern.compile(
        "<div\\b[^>]*class\\s*=\\s*\"[^\"]*\\bcollectionItem\\b[^\"]*\"[^>]*>",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ITEM_ID_IN_BLOCK = Pattern.compile(
        "(?:id\\s*=\\s*\"sharedfile_(\\d+)\"|data-publishedfileid\\s*=\\s*\"(\\d+)\"|filedetails/\\?id=(\\d+))",
        Pattern.CASE_INSENSITIVE
    );
    private static final Pattern WORKSHOP_TITLE_PATTERN = Pattern.compile(
        "<div\\b[^>]*class\\s*=\\s*\"[^\"]*\\bworkshopItemTitle\\b[^\"]*\"[^>]*>(.*?)</div>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern WORKSHOP_AUTHOR_PATTERN = Pattern.compile(
        "<div\\b[^>]*class\\s*=\\s*\"[^\"]*\\bworkshopItemAuthorName\\b[^\"]*\"[^>]*>(.*?)</div>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern PREVIEW_IMG_PATTERN = Pattern.compile(
        "<img\\b[^>]*class\\s*=\\s*\"[^\"]*\\bworkshopItemPreviewImage\\b[^\"]*\"[^>]*src\\s*=\\s*\"([^\"]+)\"",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private static volatile String selectedTag = "";
    private static volatile HorizontalScrollView activeTagBar;

    private TabletWorkshopCollectionHelper() {
    }

    public static String getSelectedTag() {
        return selectedTag;
    }

    public static void setSelectedTag(String tag) {
        selectedTag = tag != null ? tag : "";
    }

    public static void applySelectedTagQuery(HttpUrl.Builder builder) {
        String tag = selectedTag;
        if (builder != null && tag != null && !tag.isEmpty()) {
            builder.addQueryParameter("requiredtags[]", tag);
        }
    }

    public static void attachBrowseTagBar(final SteamWorkshopActivity activity, LinearLayout listScreen) {
        if (activity == null || listScreen == null) {
            return;
        }
        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        int hPad = ExtraSettingsUi.pageHorizontalPadding(activity);
        hsv.setPadding(hPad, ExtraSettingsUi.dp(activity, 8), hPad, ExtraSettingsUi.dp(activity, 4));
        SystemBarInsetsHelper.applySystemBarPadding(hsv, false, true, false, true);

        final LinearLayout chipRow = ExtraSettingsUi.horizontal(activity);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        hsv.addView(chipRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        activeTagBar = hsv;
        rebuildTagChips(activity, chipRow);

        // Insert right under the top AppBar (index 1, before progressWrap)
        int insertIndex = listScreen.getChildCount() > 0 ? 1 : 0;
        listScreen.addView(hsv, insertIndex, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void rebuildTagChips(final SteamWorkshopActivity activity, final LinearLayout chipRow) {
        chipRow.removeAllViews();
        String current = selectedTag != null ? selectedTag : "";
        for (int i = 0; i < TAG_OPTIONS.length; i++) {
            final TagOption opt = TAG_OPTIONS[i];
            boolean selected = current.equals(opt.tagValue);
            TextView pill = buildChipView(
                activity,
                TabletUiHelper.tr(activity, opt.zhCn, opt.zhTw, opt.en),
                selected,
                false
            );
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selectedTag.equals(opt.tagValue)) {
                        return;
                    }
                    selectedTag = opt.tagValue;
                    rebuildTagChips(activity, chipRow);
                    String q = activity.currentQuery != null ? activity.currentQuery : "";
                    activity.tabletRequestFirstPage(q, false);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.setMarginStart(ExtraSettingsUi.dp(activity, 8));
            }
            chipRow.addView(pill, lp);
        }

        // Trailing Collection Import button
        TextView collectionBtn = buildChipView(
            activity,
            "+ " + TabletUiHelper.tr(activity, "合集导入", "合集匯入", "Collection"),
            false,
            true
        );
        collectionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCollectionImportDialog(activity, "");
            }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.setMarginStart(ExtraSettingsUi.dp(activity, 10));
        chipRow.addView(collectionBtn, cLp);
    }

    private static TextView buildChipView(Context ctx, String label, boolean selected, boolean accentOutline) {
        int bgColor = selected ? ExtraSettingsUi.COLOR_PRIMARY_CONTAINER : ExtraSettingsUi.COLOR_SURFACE_CONTAINER;
        int strokeColor = selected
            ? ExtraSettingsUi.COLOR_PRIMARY
            : (accentOutline ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_OUTLINE);
        int textColor = selected
            ? ExtraSettingsUi.COLOR_ON_PRIMARY_CONTAINER
            : (accentOutline ? ExtraSettingsUi.COLOR_PRIMARY : ExtraSettingsUi.COLOR_ON_SURFACE);

        TextView tv = ExtraSettingsUi.text(ctx, label, 12.5f, textColor, selected || accentOutline ? Typeface.BOLD : Typeface.NORMAL);
        tv.setSingleLine(true);
        tv.setPadding(ExtraSettingsUi.dp(ctx, 12), ExtraSettingsUi.dp(ctx, 6), ExtraSettingsUi.dp(ctx, 12), ExtraSettingsUi.dp(ctx, 6));
        tv.setBackground(TabletUiHelper.makeRoundedBg(
            bgColor,
            strokeColor,
            ExtraSettingsUi.dp(ctx, 1),
            ExtraSettingsUi.dp(ctx, 999)
        ));
        return tv;
    }

    public static String parseCollectionId(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (PURE_DIGITS_PATTERN.matcher(s).matches()) {
            return s;
        }
        Matcher m = ID_PARAM_PATTERN.matcher(s);
        if (m.find()) {
            return m.group(1);
        }
        return "";
    }

    public static boolean isCollectionHtml(String html) {
        if (html == null || html.isEmpty()) {
            return false;
        }
        return COLLECTION_ITEM_OPEN.matcher(html).find() || html.contains("collectionChildren");
    }

    public static List<CollectionItem> parseCollectionItems(String html) {
        List<CollectionItem> results = new ArrayList<>();
        if (html == null || html.isEmpty()) {
            return results;
        }
        Set<String> seenIds = new LinkedHashSet<>();
        Matcher blockMatcher = COLLECTION_ITEM_OPEN.matcher(html);
        List<Integer> starts = new ArrayList<>();
        while (blockMatcher.find()) {
            starts.add(blockMatcher.start());
        }
        for (int i = 0; i < starts.size(); i++) {
            int start = starts.get(i);
            int end = (i + 1 < starts.size()) ? starts.get(i + 1) : Math.min(html.length(), start + 8192);
            String block = html.substring(start, end);

            String id = "";
            Matcher idM = ITEM_ID_IN_BLOCK.matcher(block);
            if (idM.find()) {
                for (int g = 1; g <= 3; g++) {
                    if (idM.group(g) != null && !idM.group(g).isEmpty()) {
                        id = idM.group(g);
                        break;
                    }
                }
            }
            if (id.isEmpty() || !seenIds.add(id)) {
                continue;
            }

            String title = "";
            Matcher tm = WORKSHOP_TITLE_PATTERN.matcher(block);
            if (tm.find()) {
                title = stripHtmlSimple(tm.group(1));
            }
            if (title.isEmpty()) {
                title = "Workshop #" + id;
            }

            String author = "";
            Matcher am = WORKSHOP_AUTHOR_PATTERN.matcher(block);
            if (am.find()) {
                author = stripHtmlSimple(am.group(1));
            }

            String previewUrl = "";
            Matcher pm = PREVIEW_IMG_PATTERN.matcher(block);
            if (pm.find()) {
                previewUrl = pm.group(1).trim();
                if (previewUrl.startsWith("//")) {
                    previewUrl = "https:" + previewUrl;
                }
            }

            results.add(new CollectionItem(id, title, author, previewUrl));
        }
        return results;
    }

    private static String stripHtmlSimple(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.replaceAll("<[^>]+>", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    public static void showCollectionImportDialog(final SteamWorkshopActivity activity, String prefill) {
        if (activity == null || activity.destroyed) {
            return;
        }
        LinearLayout container = ExtraSettingsUi.vertical(activity);
        container.setPadding(ExtraSettingsUi.dp(activity, 20), ExtraSettingsUi.dp(activity, 12), ExtraSettingsUi.dp(activity, 20), 0);

        TextView hint = ExtraSettingsUi.body(
            activity,
            TabletUiHelper.tr(
                activity,
                "粘贴 Steam 创意工坊合集链接或数字合集 ID，将解析其中所有 MOD 供批量勾选加入下载队列。",
                "貼上 Steam 創意工坊合集連結或數字合集 ID，將解析其中所有 MOD 供批次勾選加入下載佇列。",
                "Paste a Steam Workshop collection URL or numeric ID to parse all items for batch download."
            )
        );
        container.addView(hint);

        final EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
        input.setHintTextColor(ExtraSettingsUi.COLOR_MUTED);
        input.setHint("https://steamcommunity.com/sharedfiles/filedetails/?id=...");
        if (prefill != null && !prefill.isEmpty()) {
            input.setText(prefill);
            input.setSelection(prefill.length());
        }
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp.topMargin = ExtraSettingsUi.dp(activity, 10);
        container.addView(input, inLp);

        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "解析并导入 Steam 合集", "解析並匯入 Steam 合集", "Import Steam Collection"))
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(activity, "解析合集", "解析合集", "Parse"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String raw = input.getText() != null ? input.getText().toString() : "";
                    String colId = parseCollectionId(raw);
                    if (colId.isEmpty()) {
                        activity.tabletShowToast(TabletUiHelper.tr(activity, "请输入有效的合集链接或数字 ID", "請輸入有效的合集連結或數字 ID", "Enter a valid collection URL or ID"));
                        return;
                    }
                    fetchAndShowCollectionPicker(activity, colId);
                }
            })
            .show();
    }

    private static void fetchAndShowCollectionPicker(final SteamWorkshopActivity activity, final String colId) {
        if (activity.catalog == null) {
            return;
        }
        activity.tabletShowToast(TabletUiHelper.tr(activity, "正在解析合集 #" + colId + "...", "正在解析合集 #" + colId + "...", "Fetching collection #" + colId + "..."));
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        activity.tabletRunBg("collection-" + colId, new Runnable() {
            @Override
            public void run() {
                try {
                    OkHttpClient client = activity.catalog.tabletHttpClient();
                    String url = "https://steamcommunity.com/sharedfiles/filedetails/?id=" + colId + "&l=schinese";
                    Request req = new Request.Builder()
                        .url(url)
                        .header("User-Agent", "WorkshopOnAndroid/1.0")
                        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                        .build();
                    final String html;
                    try (Response resp = client.newCall(req).execute()) {
                        if (!resp.isSuccessful()) {
                            throw new IOException("HTTP " + resp.code());
                        }
                        ResponseBody body = resp.body();
                        html = body != null ? body.string() : "";
                    }
                    final List<CollectionItem> items = parseCollectionItems(html);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (activity.destroyed) {
                                return;
                            }
                            if (items.isEmpty()) {
                                activity.tabletShowToast(TabletUiHelper.tr(
                                    activity,
                                    "未从该页面解析到合集条目，请确认该 ID 是 Steam 合集",
                                    "未從該頁面解析到合集條目，請確認該 ID 是 Steam 合集",
                                    "No collection items found for ID #" + colId
                                ));
                                return;
                            }
                            showCollectionChecklistDialog(activity, colId, items);
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!activity.destroyed) {
                                activity.tabletShowToast(TabletUiHelper.tr(activity, "合集解析失败: ", "合集解析失敗: ", "Collection parse failed: ") + e.getMessage());
                            }
                        }
                    });
                }
            }
        });
    }

    private static void showCollectionChecklistDialog(final SteamWorkshopActivity activity, String colId, final List<CollectionItem> items) {
        LinearLayout root = ExtraSettingsUi.vertical(activity);
        root.setPadding(ExtraSettingsUi.dp(activity, 20), ExtraSettingsUi.dp(activity, 10), ExtraSettingsUi.dp(activity, 20), 0);

        final boolean[] checked = new boolean[items.size()];
        for (int i = 0; i < checked.length; i++) {
            checked[i] = true;
        }

        LinearLayout toolbar = ExtraSettingsUi.horizontal(activity);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView countTv = ExtraSettingsUi.body(
            activity,
            TabletUiHelper.tr(activity, "共解析到 " + items.size() + " 个 MOD", "共解析到 " + items.size() + " 個 MOD", "Found " + items.size() + " items")
        );
        toolbar.addView(countTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final List<CheckBox> boxes = new ArrayList<>();
        TextView toggleAll = ExtraSettingsUi.text(
            activity,
            TabletUiHelper.tr(activity, "全选/反选", "全選/反選", "Toggle All"),
            13f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        toggleAll.setPadding(ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4), ExtraSettingsUi.dp(activity, 8), ExtraSettingsUi.dp(activity, 4));
        toggleAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean anyUnchecked = false;
                for (boolean b : checked) {
                    if (!b) {
                        anyUnchecked = true;
                        break;
                    }
                }
                boolean target = anyUnchecked;
                for (int i = 0; i < boxes.size(); i++) {
                    checked[i] = target;
                    boxes.get(i).setChecked(target);
                }
            }
        });
        toolbar.addView(toggleAll);
        root.addView(toolbar);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = ExtraSettingsUi.vertical(activity);
        scroll.addView(list);
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            CollectionItem item = items.get(i);
            CheckBox cb = new CheckBox(activity);
            String label = item.title;
            if (!item.author.isEmpty()) {
                label += " (" + item.author + ")";
            }
            cb.setText(label);
            cb.setTextColor(ExtraSettingsUi.COLOR_ON_SURFACE);
            cb.setChecked(true);
            cb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    checked[idx] = ((CheckBox) v).isChecked();
                }
            });
            boxes.add(cb);
            list.addView(cb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        int maxListH = ExtraSettingsUi.dp(activity, ExtraSettingsUi.isWideLayout(activity) ? 300 : 380);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListH);
        scLp.topMargin = ExtraSettingsUi.dp(activity, 8);
        root.addView(scroll, scLp);

        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "合集 #" + colId, "合集 #" + colId, "Collection #" + colId))
            .setView(root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(TabletUiHelper.tr(activity, "批量加入队列", "批次加入佇列", "Download Selected"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    List<CollectionItem> selected = new ArrayList<>();
                    for (int i = 0; i < items.size(); i++) {
                        if (checked[i]) {
                            selected.add(items.get(i));
                        }
                    }
                    int queued = TabletWorkshopDownloadManager.getInstance(activity)
                        .enqueueCollectionBatch(selected, activity.tabletResolvePreferredBranch());
                    if (queued > 0) {
                        TabletWorkshopDownloadsPage.maybeRequestNotificationPermission(activity);
                    }
                    activity.tabletShowToast(TabletUiHelper.tr(
                        activity,
                        "已将 " + queued + " 个 MOD 加入后台下载队列",
                        "已將 " + queued + " 個 MOD 加入背景下載佇列",
                        "Queued " + queued + " Workshop items"
                    ));
                }
            })
            .show();
    }

    // --- Search history ---

    public static void recordSearchHistory(Context context, String query) {
        if (context == null || query == null) {
            return;
        }
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        List<String> existing = getSearchHistory(context);
        List<String> updated = new ArrayList<>();
        updated.add(trimmed);
        for (String item : existing) {
            if (!item.equalsIgnoreCase(trimmed) && updated.size() < MAX_HISTORY) {
                updated.add(item);
            }
        }
        saveHistoryList(context, updated);
    }

    public static List<String> getSearchHistory(Context context) {
        List<String> list = new ArrayList<>();
        if (context == null) {
            return list;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_SEARCH_HISTORY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String val = arr.optString(i, "").trim();
                if (!val.isEmpty()) {
                    list.add(val);
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static void saveHistoryList(Context context, List<String> items) {
        if (context == null) {
            return;
        }
        JSONArray arr = new JSONArray();
        for (String s : items) {
            arr.put(s);
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SEARCH_HISTORY, arr.toString())
            .apply();
    }

    public static View wrapSearchDialogContent(final Context context, View searchInputLayout, final EditText searchEdit) {
        if (context == null || searchInputLayout == null) {
            return searchInputLayout;
        }
        List<String> history = getSearchHistory(context);
        if (history.isEmpty() || searchEdit == null) {
            return searchInputLayout;
        }
        LinearLayout wrapper = ExtraSettingsUi.vertical(context);
        wrapper.addView(searchInputLayout, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final LinearLayout historyBlock = ExtraSettingsUi.vertical(context);
        LinearLayout hdr = ExtraSettingsUi.horizontal(context);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView hdrTitle = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "最近搜索", "最近搜尋", "Recent Searches"),
            12f,
            ExtraSettingsUi.COLOR_MUTED,
            Typeface.BOLD
        );
        hdr.addView(hdrTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView clearBtn = ExtraSettingsUi.text(
            context,
            TabletUiHelper.tr(context, "清空历史", "清空歷史", "Clear"),
            12f,
            ExtraSettingsUi.COLOR_PRIMARY,
            Typeface.BOLD
        );
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveHistoryList(context, new ArrayList<String>());
                historyBlock.setVisibility(View.GONE);
            }
        });
        hdr.addView(clearBtn);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.topMargin = ExtraSettingsUi.dp(context, 12);
        historyBlock.addView(hdr, hdrLp);

        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        for (int i = 0; i < history.size(); i++) {
            final String term = history.get(i);
            TextView chip = buildChipView(context, term, false, false);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    searchEdit.setText(term);
                    searchEdit.setSelection(term.length());
                }
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                cLp.setMarginStart(ExtraSettingsUi.dp(context, 8));
            }
            row.addView(chip, cLp);
        }
        hsv.addView(row);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.topMargin = ExtraSettingsUi.dp(context, 6);
        historyBlock.addView(hsv, hsvLp);
        wrapper.addView(historyBlock);
        return wrapper;
    }

    // --- Rotation state preservation ---

    public static void saveActivityState(Bundle outState, SteamWorkshopActivity activity) {
        if (outState == null || activity == null) {
            return;
        }
        int screen = 0;
        if (activity.screenHost != null && activity.screenHost.getTag() instanceof Integer) {
            screen = (Integer) activity.screenHost.getTag();
        }
        outState.putInt(STATE_SCREEN, screen);
        outState.putString(STATE_QUERY, activity.currentQuery != null ? activity.currentQuery : "");
        outState.putBoolean(STATE_SUBS, activity.showingSubscriptions);
        outState.putString(STATE_TAG, selectedTag != null ? selectedTag : "");
        String detailId = "";
        if (activity.pendingDetail != null && !TextUtils.isEmpty(activity.pendingDetail.getPublishedFileId())) {
            detailId = activity.pendingDetail.getPublishedFileId();
        } else if (activity.lastDetailResult != null && activity.lastDetailResult.getItem() != null) {
            detailId = activity.lastDetailResult.getItem().getPublishedFileId();
        }
        outState.putString(STATE_DETAIL_ID, detailId != null ? detailId : "");
    }

    public static void restoreOrLoadInitial(final SteamWorkshopActivity activity, Bundle savedInstanceState) {
        if (activity == null) {
            return;
        }
        if (savedInstanceState == null) {
            selectedTag = "";
            activity.tabletRequestFirstPage("", false);
            handleOpenDownloadsIntent(activity, activity.getIntent());
            return;
        }
        String savedTag = savedInstanceState.getString(STATE_TAG, "");
        String savedQuery = savedInstanceState.getString(STATE_QUERY, "");
        boolean savedSubs = savedInstanceState.getBoolean(STATE_SUBS, false);
        int savedScreen = savedInstanceState.getInt(STATE_SCREEN, 0);
        final String detailId = savedInstanceState.getString(STATE_DETAIL_ID, "");

        selectedTag = savedTag != null ? savedTag : "";
        if (activeTagBar != null && activeTagBar.getChildCount() > 0 && activeTagBar.getChildAt(0) instanceof LinearLayout) {
            rebuildTagChips(activity, (LinearLayout) activeTagBar.getChildAt(0));
        }

        activity.tabletRequestFirstPage(savedQuery != null ? savedQuery : "", savedSubs);
        if (savedScreen == 1 && !detailId.isEmpty()) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    if (!activity.destroyed) {
                        activity.tabletOpenItemById(detailId);
                    }
                }
            });
        }
    }

    public static void handleOpenDownloadsIntent(final SteamWorkshopActivity activity, android.content.Intent intent) {
        if (activity == null || intent == null) {
            return;
        }
        if (intent.getBooleanExtra(TabletWorkshopDownloadService.EXTRA_OPEN_DOWNLOADS, false)) {
            intent.removeExtra(TabletWorkshopDownloadService.EXTRA_OPEN_DOWNLOADS);
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    if (!activity.destroyed) {
                        TabletWorkshopDownloadsPage.showDownloadManager(activity);
                    }
                }
            });
        }
    }
}
