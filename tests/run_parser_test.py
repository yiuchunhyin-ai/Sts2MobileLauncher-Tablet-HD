import os
import shutil
import subprocess

scratch = r'C:\Users\Administrator\.gemini\antigravity\brain\a7dfa19b-1a88-4d48-a633-21ee5db5b9b3\scratch\parser_test'
if os.path.exists(scratch):
    shutil.rmtree(scratch)
os.makedirs(scratch)


def write(rel, txt):
    p = os.path.join(scratch, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        f.write(txt)


write(
    'android/os/Build.java',
    'package android.os; public class Build { public static class VERSION { public static int SDK_INT = 35; } }',
)
write(
    'android/text/Spanned.java',
    'package android.text; public interface Spanned extends CharSequence {}',
)
write(
    'android/text/TextUtils.java',
    """package android.text;
public class TextUtils {
    public enum TruncateAt { START, MIDDLE, END, MARQUEE }
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static boolean equals(CharSequence a, CharSequence b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.toString().equals(b.toString());
    }
    public static String join(CharSequence delimiter, Iterable<?> tokens) {
        if (tokens == null) return "";
        StringBuilder sb = new StringBuilder();
        String d = delimiter != null ? delimiter.toString() : "";
        boolean first = true;
        for (Object t : tokens) {
            if (!first) sb.append(d);
            sb.append(String.valueOf(t));
            first = false;
        }
        return sb.toString();
    }
}
""",
)
write(
    'android/util/Base64.java',
    """package android.util;
public class Base64 {
    public static final int DEFAULT = 0;
    public static final int NO_WRAP = 2;
    public static String encodeToString(byte[] input, int flags) {
        return java.util.Base64.getEncoder().encodeToString(input);
    }
    public static byte[] decode(String str, int flags) {
        return java.util.Base64.getDecoder().decode(str.trim());
    }
}
""",
)
write(
    'android/text/Html.java',
    """package android.text;
public class Html {
    public static final int FROM_HTML_MODE_LEGACY = 0;
    private static class StrSpanned implements Spanned {
        private final String s;
        StrSpanned(String s) { this.s = s; }
        public int length() { return s.length(); }
        public char charAt(int i) { return s.charAt(i); }
        public CharSequence subSequence(int a, int b) { return s.subSequence(a, b); }
        public String toString() { return s; }
    }
    public static Spanned fromHtml(String s, int flags) {
        String plain = s.replaceAll("<[^>]+>", "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ");
        return new StrSpanned(plain);
    }
    public static Spanned fromHtml(String s) { return fromHtml(s, 0); }
}
""",
)
write(
    'org/json/JSONArray.java',
    """package org.json;
import java.util.*;
public class JSONArray {
    final List<Object> items = new ArrayList<>();
    public JSONArray() {}
    public JSONArray(String s) {
        String t = s.trim();
        if (t.startsWith("[") && t.endsWith("]")) t = t.substring(1, t.length() - 1).trim();
        if (t.isEmpty()) return;
        int depth = 0, start = 0; boolean inStr = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '"' && (i == 0 || t.charAt(i - 1) != '\\\\')) inStr = !inStr;
            if (!inStr) {
                if (c == '{' || c == '[') depth++;
                else if (c == '}' || c == ']') depth--;
                else if (c == ',' && depth == 0) {
                    addRaw(t.substring(start, i).trim());
                    start = i + 1;
                }
            }
        }
        addRaw(t.substring(start).trim());
    }
    private void addRaw(String v) {
        if (v.startsWith("{")) items.add(new JSONObject(v));
        else if (v.startsWith("\\"") && v.endsWith("\\"")) items.add(v.substring(1, v.length() - 1));
    }
    public JSONArray put(Object v) { items.add(v); return this; }
    public int length() { return items.size(); }
    public JSONObject optJSONObject(int i) { Object o = items.get(i); return o instanceof JSONObject ? (JSONObject) o : null; }
    public String optString(int i, String d) { Object o = i < items.size() ? items.get(i) : null; return o != null ? o.toString() : d; }
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(",");
            Object v = items.get(i);
            sb.append(v instanceof JSONObject ? v.toString() : "\\"" + String.valueOf(v).replace("\\"", "\\\\\\"") + "\\"");
        }
        return sb.append("]").toString();
    }
}
""",
)
write(
    'org/json/JSONObject.java',
    """package org.json;
import java.util.*;
public class JSONObject {
    private final Map<String, Object> map = new LinkedHashMap<>();
    public JSONObject() {}
    public JSONObject(String s) {
        String t = s.trim();
        if (t.startsWith("{") && t.endsWith("}")) t = t.substring(1, t.length() - 1).trim();
        int i = 0;
        while (i < t.length()) {
            while (i < t.length() && (t.charAt(i) == ',' || Character.isWhitespace(t.charAt(i)))) i++;
            if (i >= t.length() || t.charAt(i) != '"') break;
            int kEnd = t.indexOf('"', i + 1);
            String key = t.substring(i + 1, kEnd);
            i = t.indexOf(':', kEnd) + 1;
            while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++;
            if (t.charAt(i) == '"') {
                int vEnd = i + 1;
                while (vEnd < t.length() && !(t.charAt(vEnd) == '"' && t.charAt(vEnd - 1) != '\\\\')) vEnd++;
                map.put(key, t.substring(i + 1, vEnd).replace("\\\\\\"", "\\""));
                i = vEnd + 1;
            } else if (t.charAt(i) == '[') {
                int d = 0, vStart = i; boolean inStr = false;
                while (i < t.length()) {
                    char c = t.charAt(i);
                    if (c == '"' && t.charAt(i - 1) != '\\\\') inStr = !inStr;
                    if (!inStr) { if (c == '[') d++; else if (c == ']') { d--; if (d == 0) { i++; break; } } }
                    i++;
                }
                map.put(key, new JSONArray(t.substring(vStart, i)));
            } else {
                int vStart = i;
                while (i < t.length() && t.charAt(i) != ',') i++;
                map.put(key, t.substring(vStart, i).trim());
            }
        }
    }
    public JSONObject put(String k, Object v) { map.put(k, v); return this; }
    public JSONObject put(String k, int v) { map.put(k, v); return this; }
    public JSONObject put(String k, boolean v) { map.put(k, v); return this; }
    public int optInt(String k, int d) { Object o = map.get(k); try { return o != null ? Integer.parseInt(o.toString()) : d; } catch (Exception e) { return d; } }
    public boolean optBoolean(String k, boolean d) {
        Object o = map.get(k);
        if (o instanceof Boolean) return (Boolean) o;
        if (o != null) {
            String s = o.toString().trim().toLowerCase(Locale.ROOT);
            if ("true".equals(s)) return true;
            if ("false".equals(s)) return false;
        }
        return d;
    }
    public String optString(String k, String d) { Object o = map.get(k); return o != null ? o.toString() : d; }
    public JSONArray optJSONArray(String k) { Object o = map.get(k); return o instanceof JSONArray ? (JSONArray) o : null; }
    public String toString() {
        StringBuilder sb = new StringBuilder("{");
        int idx = 0;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (idx++ > 0) sb.append(",");
            sb.append("\\"").append(e.getKey()).append("\\":");
            Object v = e.getValue();
            if (v instanceof Number || v instanceof JSONArray || v instanceof JSONObject) sb.append(v.toString());
            else sb.append("\\"").append(String.valueOf(v).replace("\\"", "\\\\\\"")).append("\\"");
        }
        return sb.append("}").toString();
    }
}
""",
)

write(
    'WorkshopDownloadTestHelper.java',
    """package com.godot.game;

import java.util.Arrays;
import java.util.List;

public final class WorkshopDownloadTestHelper {
    private static TabletWorkshopDownloadManager.TaskSnapshot snap(
        String id,
        String title,
        TabletWorkshopDownloadManager.TaskState state
    ) {
        return new TabletWorkshopDownloadManager.TaskSnapshot(
            id,
            title,
            "Author",
            "",
            "public",
            "steamcmd",
            false,
            state,
            50,
            false,
            512L,
            1024L,
            1024L,
            10L,
            "",
            "",
            "",
            "",
            0,
            1000L,
            state == TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION ? 1 : 0
        );
    }

    public static void runAll() {
        if (TabletWorkshopDownloadManager.clampConcurrent(0) != 1) throw new AssertionError("clamp min");
        if (TabletWorkshopDownloadManager.clampConcurrent(3) != 3) throw new AssertionError("clamp mid");
        if (TabletWorkshopDownloadManager.clampConcurrent(99) != 5) throw new AssertionError("clamp max");
        if (!"".equals(TabletWorkshopDownloadManager.sanitizeBranch(null))) throw new AssertionError("sanitize null");
        if (!"beta".equals(TabletWorkshopDownloadManager.sanitizeBranch(" beta "))) throw new AssertionError("sanitize trim");

        if (!"0 B".equals(TabletWorkshopDownloadManager.formatBytes(0L))) throw new AssertionError("bytes 0");
        if (!"512 B".equals(TabletWorkshopDownloadManager.formatBytes(512L))) throw new AssertionError("bytes 512");
        if (!"1.5 KB".equals(TabletWorkshopDownloadManager.formatBytes(1536L))) throw new AssertionError("bytes KB");
        if (!"1.5 MB".equals(TabletWorkshopDownloadManager.formatBytes(1572864L))) throw new AssertionError("bytes MB");
        if (!"2.00 GB".equals(TabletWorkshopDownloadManager.formatBytes(2147483648L))) throw new AssertionError("bytes GB");

        if (!"".equals(TabletWorkshopDownloadManager.formatSpeed(0L))) throw new AssertionError("speed 0");
        if (!"2.0 MB/s".equals(TabletWorkshopDownloadManager.formatSpeed(2097152L))) throw new AssertionError("speed MB/s");

        if (!"".equals(TabletWorkshopDownloadManager.formatEta(-1L))) throw new AssertionError("eta neg");
        if (!"45s".equals(TabletWorkshopDownloadManager.formatEta(45L))) throw new AssertionError("eta sec");
        if (!"2m5s".equals(TabletWorkshopDownloadManager.formatEta(125L))) throw new AssertionError("eta min");
        if (!"1h1m".equals(TabletWorkshopDownloadManager.formatEta(3660L))) throw new AssertionError("eta hour");

        if (!TabletWorkshopDownloadManager.TaskState.RESOLVING_BRANCH.isRunning()) throw new AssertionError("resolving running");
        if (!TabletWorkshopDownloadManager.TaskState.RESOLVING_BRANCH.isActiveInQueue()) throw new AssertionError("resolving active");

        List<TabletWorkshopDownloadManager.TaskSnapshot> snaps = Arrays.asList(
            snap("101", "Mod A", TabletWorkshopDownloadManager.TaskState.DOWNLOADING),
            snap("102", "Mod B", TabletWorkshopDownloadManager.TaskState.QUEUED),
            snap("103", "Mod C", TabletWorkshopDownloadManager.TaskState.PAUSED),
            snap("104", "Mod D", TabletWorkshopDownloadManager.TaskState.FAILED),
            snap("105", "Mod E", TabletWorkshopDownloadManager.TaskState.NEEDS_CONFLICT_ACTION),
            snap("106", "Mod F", TabletWorkshopDownloadManager.TaskState.COMPLETED)
        );
        if (TabletWorkshopDownloadsPage.filterTasks(snaps, TabletWorkshopDownloadsPage.FILTER_QUEUE).size() != 3) {
            throw new AssertionError("FILTER_QUEUE expected 3 got " + TabletWorkshopDownloadsPage.filterTasks(snaps, TabletWorkshopDownloadsPage.FILTER_QUEUE).size());
        }
        List<TabletWorkshopDownloadManager.TaskSnapshot> attention = TabletWorkshopDownloadsPage.filterTasks(
            snaps,
            TabletWorkshopDownloadsPage.FILTER_ATTENTION
        );
        if (attention.size() != 3) {
            throw new AssertionError("FILTER_ATTENTION expected 3 got " + attention.size());
        }

        SteamWorkshopLibrary.Entry e1 = new SteamWorkshopLibrary.Entry();
        e1.publishedFileId = "30001";
        e1.title = "Spire Relic Pack";
        e1.importedModIds = Arrays.asList("spire_relics");

        SteamWorkshopLibrary.Entry e2 = new SteamWorkshopLibrary.Entry();
        e2.publishedFileId = "30002";
        e2.title = "Chinese Font Fix";
        e2.importedModIds = Arrays.asList("font_cn");

        List<SteamWorkshopLibrary.Entry> lib = Arrays.asList(e1, e2);
        if (TabletWorkshopDownloadsPage.filterLibraryEntries(lib, "").size() != 2) throw new AssertionError("lib all");
        if (TabletWorkshopDownloadsPage.filterLibraryEntries(lib, "30002").size() != 1) throw new AssertionError("lib id");
        if (TabletWorkshopDownloadsPage.filterLibraryEntries(lib, "relic").size() != 1) throw new AssertionError("lib title");
        if (TabletWorkshopDownloadsPage.filterLibraryEntries(lib, "font_cn").size() != 1) throw new AssertionError("lib modId");

        // 6-item NavigationRail / BottomNav badge spec tests
        TabletRailDownloadWidget.RailStatusSnapshot alertStatus = new TabletRailDownloadWidget.RailStatusSnapshot(
            false, false, 7, true, true
        );
        TabletWorkshopDownloadManager.ManagerSnapshot dlSnap = new TabletWorkshopDownloadManager.ManagerSnapshot(
            snaps, 1, 1, 1, 1, 1, 1, 0L, 40, 3
        );
        TabletRailDownloadWidget.BadgeSpec b1 = TabletRailDownloadWidget.computeBadgeSpec(1, dlSnap, alertStatus);
        if (!b1.visible || b1.showNumber) throw new AssertionError("order 1 game unready dot");
        TabletRailDownloadWidget.BadgeSpec b2 = TabletRailDownloadWidget.computeBadgeSpec(2, dlSnap, alertStatus);
        if (!b2.visible || !b2.showNumber || b2.number != 7) throw new AssertionError("order 2 enabled mods count");
        TabletRailDownloadWidget.BadgeSpec b3 = TabletRailDownloadWidget.computeBadgeSpec(3, dlSnap, alertStatus);
        if (!b3.visible || !b3.showNumber || b3.number != 3) throw new AssertionError("order 3 workshop attention count");
        TabletRailDownloadWidget.BadgeSpec b4 = TabletRailDownloadWidget.computeBadgeSpec(4, dlSnap, alertStatus);
        if (!b4.visible || b4.showNumber) throw new AssertionError("order 4 payload missing dot");
        TabletRailDownloadWidget.BadgeSpec b5 = TabletRailDownloadWidget.computeBadgeSpec(5, dlSnap, alertStatus);
        if (!b5.visible || b5.showNumber) throw new AssertionError("order 5 pending crash dot");
        TabletRailDownloadWidget.BadgeSpec b6 = TabletRailDownloadWidget.computeBadgeSpec(6, dlSnap, alertStatus);
        if (!b6.visible || b6.showNumber) throw new AssertionError("order 6 update dot");

        TabletRailDownloadWidget.RailStatusSnapshot cleanStatus = new TabletRailDownloadWidget.RailStatusSnapshot(
            true, true, 0, false, false
        );
        if (TabletRailDownloadWidget.computeBadgeSpec(1, null, cleanStatus).visible) throw new AssertionError("clean 1");
        if (TabletRailDownloadWidget.computeBadgeSpec(2, null, cleanStatus).visible) throw new AssertionError("clean 2");
        if (TabletRailDownloadWidget.computeBadgeSpec(3, null, cleanStatus).visible) throw new AssertionError("clean 3");
        if (TabletRailDownloadWidget.computeBadgeSpec(4, null, cleanStatus).visible) throw new AssertionError("clean 4");
        if (TabletRailDownloadWidget.computeBadgeSpec(5, null, cleanStatus).visible) throw new AssertionError("clean 5");
        if (TabletRailDownloadWidget.computeBadgeSpec(6, null, cleanStatus).visible) throw new AssertionError("clean 6");

        // Workshop badge unified rules: attention tasks (red) > updatable + active tasks (green)
        TabletRailDownloadWidget.RailStatusSnapshot updStatus = new TabletRailDownloadWidget.RailStatusSnapshot(
            true, true, 0, false, false, 3
        );
        TabletRailDownloadWidget.BadgeSpec updIdle = TabletRailDownloadWidget.computeBadgeSpec(3, null, updStatus);
        if (!updIdle.visible || !updIdle.showNumber || updIdle.number != 3) throw new AssertionError("order 3 idle updatable count");
        TabletRailDownloadWidget.BadgeSpec updBusy = TabletRailDownloadWidget.computeBadgeSpec(3, dlSnap, updStatus);
        if (!updBusy.visible || !updBusy.showNumber || updBusy.number != 3) throw new AssertionError("order 3 attention count priority");
        if (TabletWorkshopDownloadsPage.unifiedBadgeCount(4, dlSnap) != 3) throw new AssertionError("unified attention count");
        if (!TabletWorkshopDownloadsPage.unifiedBadgeIsAlert(dlSnap)) throw new AssertionError("unified alert flag");
        TabletWorkshopDownloadManager.ManagerSnapshot activeOnly = new TabletWorkshopDownloadManager.ManagerSnapshot(
            snaps, 1, 2, 0, 0, 0, 0, 0L, 10, 3
        );
        if (TabletWorkshopDownloadsPage.unifiedBadgeCount(4, activeOnly) != 7) throw new AssertionError("unified green sum");
        if (TabletWorkshopDownloadsPage.unifiedBadgeIsAlert(activeOnly)) throw new AssertionError("unified active not alert");
    }
}
""",
)
write(
    'TestRunner.java',
    """import com.godot.game.ExtraSettingsRepository;
import com.godot.game.LocalSaveSnapshotManager;
import com.godot.game.TabletCrashDiagnosticsHelper;
import com.godot.game.TabletModAssistantHelper;
import com.godot.game.TabletSnapshotHelper;
import com.godot.game.TabletUiHelper;
import com.godot.game.TabletWorkshopCollectionHelper;
import com.godot.game.WorkshopCommentModels;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class TestRunner {
    public static void main(String[] args) {
        String html = "<html><script>InitializeCommentThread(\\"PublishedFile_Public\\", \\"PublishedFile_Public_76561198000000001_3456789012\\", {\\"total_count\\":42,\\"pagesize\\":10});</script>"
            + "<div class=\\"workshopItemDescription\\" id=\\"highlightContent\\"><div class=\\"bb_h1\\">Mod Title</div><br>Line 1<div class=\\"bb_code\\">Nested div content</div><br>Line 2</div>"
            + "<div class=\\"commentthread_comments\\" id=\\"commentthread_PublishedFile_Public_76561198000000001_3456789012_comments\\">"
            + "  <div class=\\"commentthread_comment responsive_body_text\\" id=\\"comment_991122\\">"
            + "    <div class=\\"commentthread_comment_avatar\\"><a href=\\"#\\"><img src=\\"//avatars.steamstatic.com/abc_medium.jpg\\"></a></div>"
            + "    <div class=\\"commentthread_comment_content\\">"
            + "      <div class=\\"commentthread_comment_author\\"><a class=\\"commentthread_author_link\\" href=\\"#\\"><bdi>ModCreator</bdi></a><span class=\\"commentthread_workshop_authorbadge\\"></span><span class=\\"commentthread_comment_timestamp\\" title=\\"2026-12-17\\">2 hours ago</span></div>"
            + "      <div class=\\"commentthread_comment_text\\" id=\\"comment_content_991122\\">Hello!<div class=\\"bb_quote\\">Quoted text</div><br>Works great &amp; cleanly!</div>"
            + "    </div>"
            + "  </div>"
            + "</div></html>";

        String desc = TabletUiHelper.extractWorkshopDescription(html);
        assertTrue(desc.contains("Mod Title") && desc.contains("Line 1") && desc.contains("Nested div content") && desc.contains("Line 2"), "Desc missing nested content: " + desc);

        String summary = TabletUiHelper.cleanWorkshopSummaryText("[h1]酒鬼女神酏儿替换商人/假商人[/h1]\\n[img]https://example.com/a.png[/img][b]简介[/b]内容 [url=https://steam.test]链接[/url]");
        assertTrue(!summary.contains("[h1]") && !summary.contains("[/h1]") && !summary.contains("[img]") && !summary.contains("[b]"), "Summary still has BBCode: " + summary);
        assertTrue(summary.contains("酒鬼女神酏儿替换商人/假商人 · 简介内容 链接"), "Unexpected summary format: " + summary);
        assertTrue(TabletUiHelper.cleanWorkshopSummaryText("[img]https://example.com/a.png[/img]\\n[hr]").isEmpty(), "Expected image-only BBCode summary to collapse to empty");

        String detailBb = TabletUiHelper.formatWorkshopDetailDescription("[h1]Mod Header[/h1]\\n[img]https://example.com/a.png[/img]\\nParagraph 1\\n[*]Bullet A\\n[previewicon=123;sizeOriginal,inline;a.png][/previewicon]");
        assertTrue(!detailBb.contains("[h1]") && !detailBb.contains("[img]") && !detailBb.contains("[previewicon"), "Detail still has BBCode: " + detailBb);
        assertTrue(detailBb.contains("Mod Header") && detailBb.contains("Paragraph 1") && detailBb.contains("• Bullet A"), "Detail missing expected lines: " + detailBb);

        WorkshopCommentModels.CommentThreadState state = WorkshopCommentModels.parseCommunityCommentsFromPage(html, "3456789012");
        assertTrue("76561198000000001".equals(state.ownerSteamId), "Bad owner: " + state.ownerSteamId);
        assertTrue(state.totalCount == 42, "Bad totalCount: " + state.totalCount);
        assertTrue(state.hasMore, "Expected hasMore=true");
        assertTrue(state.comments.size() == 1, "Expected 1 comment, got " + state.comments.size());
        WorkshopCommentModels.CommentItem c = state.comments.get(0);
        assertTrue("991122".equals(c.commentId), "Bad id: " + c.commentId);
        assertTrue("ModCreator".equals(c.authorName), "Bad author: " + c.authorName);
        assertTrue(c.isAuthor, "Expected isAuthor=true");
        assertTrue("https://avatars.steamstatic.com/abc_medium.jpg".equals(c.avatarUrl), "Bad avatar: " + c.avatarUrl);
        assertTrue("2 hours ago".equals(c.timestampText), "Bad ts: " + c.timestampText);
        assertTrue(c.bodyText.contains("Quoted text") && c.bodyText.contains("Works great & cleanly!"), "Bad body: " + c.bodyText);

        // Collection parsing tests
        assertTrue("345678901".equals(TabletWorkshopCollectionHelper.parseCollectionId("https://steamcommunity.com/sharedfiles/filedetails/?id=345678901&searchtext=x")), "Bad URL collection ID");
        assertTrue("987654321".equals(TabletWorkshopCollectionHelper.parseCollectionId(" 987654321 ")), "Bad raw collection ID");
        String colHtml = "<div class=\\"collectionChildren\\">"
            + "<div class=\\"collectionItem\\" id=\\"sharedfile_111111111\\"><img class=\\"workshopItemPreviewImage\\" src=\\"//steamcdn.test/1.png\\"><div class=\\"workshopItemTitle\\">Better UI &amp; Icons</div><div class=\\"workshopItemAuthorName\\">Alice</div></div>"
            + "<div class=\\"collectionItem\\" data-publishedfileid=\\"222222222\\"><div class=\\"workshopItemTitle\\">RitsuLib</div><div class=\\"workshopItemAuthorName\\">Bob</div></div>"
            + "</div>";
        assertTrue(TabletWorkshopCollectionHelper.isCollectionHtml(colHtml), "Expected collection HTML detection");
        List<TabletWorkshopCollectionHelper.CollectionItem> colItems = TabletWorkshopCollectionHelper.parseCollectionItems(colHtml);
        assertTrue(colItems.size() == 2, "Expected 2 collection items, got " + colItems.size());
        assertTrue("111111111".equals(colItems.get(0).publishedFileId) && "Better UI & Icons".equals(colItems.get(0).title) && "https://steamcdn.test/1.png".equals(colItems.get(0).previewUrl), "Bad item 0");
        assertTrue("222222222".equals(colItems.get(1).publishedFileId) && "Bob".equals(colItems.get(1).author), "Bad item 1");

        // Share code encode/decode/diff tests
        List<ExtraSettingsRepository.ModEntry> installed = new ArrayList<>();
        ExtraSettingsRepository.ModEntry e1 = new ExtraSettingsRepository.ModEntry();
        e1.modId = "ritsulib"; e1.displayName = "RitsuLib";
        ExtraSettingsRepository.ModEntry e2 = new ExtraSettingsRepository.ModEntry();
        e2.modId = "quick_restart"; e2.displayName = "Quick Restart";
        installed.add(e1); installed.add(e2);

        List<ExtraSettingsRepository.ModEntry> sharedList = new ArrayList<>();
        sharedList.add(e1);
        ExtraSettingsRepository.ModEntry e3 = new ExtraSettingsRepository.ModEntry();
        e3.modId = "missing_hero"; e3.displayName = "Missing Hero";
        sharedList.add(e3);

        String code = TabletModAssistantHelper.encodeShareCode("CoopPreset", sharedList);
        assertTrue(code.startsWith("STS2MODS:"), "Share code missing prefix");
        TabletModAssistantHelper.SharePayload decoded = TabletModAssistantHelper.decodeShareCode("好友方案如下：\\n" + code + " 请导入");
        assertTrue(decoded != null && "CoopPreset".equals(decoded.profileName) && decoded.mods.size() == 2, "Bad share decode");
        TabletModAssistantHelper.ShareDiff diff = TabletModAssistantHelper.diffSharePayload(decoded, installed);
        assertTrue(diff.matched.size() == 1 && "ritsulib".equals(diff.matched.get(0).modId), "Expected 1 matched mod");
        assertTrue(diff.missing.size() == 1 && "missing_hero".equals(diff.missing.get(0).modId), "Expected 1 missing mod");

        // Bisect convergence test (16 mods -> pinpoint mod_11 in 4 steps)
        List<String> suspects = new ArrayList<>();
        for (int i = 0; i < 16; i++) suspects.add("mod_" + i);
        String culprit = "mod_11";
        int steps = 0;
        while (suspects.size() > 1) {
            List<String> half = TabletModAssistantHelper.getBisectTestHalf(suspects);
            boolean crashedInHalf = half.contains(culprit);
            suspects = TabletModAssistantHelper.bisectStepNext(suspects, crashedInHalf);
            steps++;
        }
        assertTrue(suspects.size() == 1 && culprit.equals(suspects.get(0)) && steps == 4, "Bisect failed: " + suspects + " steps=" + steps);

        // Batch 2: Crash log attribution tests
        List<String> crashLines = Arrays.asList(
            "Loading mods from /data/user/0/.../mods/ritsulib",
            "ERROR: System.NullReferenceException at quick_restart.Patch() line 42",
            "FATAL: Exception in quick_restart hook"
        );
        TabletCrashDiagnosticsHelper.CrashReport cr = TabletCrashDiagnosticsHelper.analyzeLogs(crashLines, installed);
        assertTrue(cr.errorLines.size() == 2, "Expected 2 error lines, got " + cr.errorLines.size());
        assertTrue(!cr.suspectedMods.isEmpty() && "quick_restart".equals(cr.suspectedMods.get(0).modId), "Expected quick_restart top suspect");

        // Batch 2: Snapshot pinning prune test
        List<LocalSaveSnapshotManager.Snapshot> snaps = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            LocalSaveSnapshotManager.Snapshot s = new LocalSaveSnapshotManager.Snapshot();
            s.id = "snap_" + i + ".zip";
            snaps.add(s);
        }
        Set<String> pinned = new LinkedHashSet<>(Arrays.asList("snap_1.zip", "snap_3.zip"));
        List<String> pruned = TabletSnapshotHelper.selectPruneFileIds(snaps, 1, pinned);
        assertTrue(pruned.size() == 1 && "snap_2.zip".equals(pruned.get(0)), "Unexpected prune targets: " + pruned);

        com.godot.game.WorkshopDownloadTestHelper.runAll();

        System.out.println("ALL_BATCH1_AND_BATCH2_AND_WORKSHOP_DL_TESTS_OK: desc_len=" + desc.length() + ", col=" + colItems.size() + ", bisect_steps=" + steps + ", pruned=" + pruned);
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }
}
""",
)

stubs_dir = r'C:\Users\Administrator\.gemini\antigravity\scratch\tablet_hd_build\stubs'
src_dir = r'C:\Users\Administrator\.gemini\antigravity\scratch\tablet_hd_build\src'
android_jar = r'C:\dev\tools\android-sdk\platforms\android-35\android.jar'
out_dir = os.path.join(scratch, 'out')
os.makedirs(out_dir, exist_ok=True)

subprocess.check_call([
    'javac', '-encoding', 'UTF-8', '--release', '17',
    '-cp', f'{android_jar};{stubs_dir}',
    '-d', out_dir,
    os.path.join(scratch, 'android/os/Build.java'),
    os.path.join(scratch, 'android/text/Spanned.java'),
    os.path.join(scratch, 'android/text/TextUtils.java'),
    os.path.join(scratch, 'android/util/Base64.java'),
    os.path.join(scratch, 'android/text/Html.java'),
    os.path.join(scratch, 'org/json/JSONArray.java'),
    os.path.join(scratch, 'org/json/JSONObject.java'),
    os.path.join(stubs_dir, 'okhttp3/Call.java'),
    os.path.join(stubs_dir, 'okhttp3/HttpUrl.java'),
    os.path.join(stubs_dir, 'okhttp3/OkHttpClient.java'),
    os.path.join(stubs_dir, 'okhttp3/Request.java'),
    os.path.join(stubs_dir, 'okhttp3/Response.java'),
    os.path.join(stubs_dir, 'okhttp3/ResponseBody.java'),
    os.path.join(stubs_dir, 'androidx/appcompat/app/AlertDialog.java'),
    os.path.join(stubs_dir, 'com/google/android/material/dialog/MaterialAlertDialogBuilder.java'),
    os.path.join(stubs_dir, 'kotlin/Unit.java'),
    os.path.join(stubs_dir, 'kotlin/jvm/functions/Function1.java'),
    os.path.join(stubs_dir, 'com/godot/game/ExtraSettingsActions.java'),
    os.path.join(stubs_dir, 'com/godot/game/ExtraSettingsRepository.java'),
    os.path.join(stubs_dir, 'com/godot/game/ExtraSettingsUi.java'),
    os.path.join(stubs_dir, 'com/godot/game/GameSettingsActivity.java'),
    os.path.join(stubs_dir, 'com/godot/game/MaterialSymbols.java'),
    os.path.join(stubs_dir, 'com/godot/game/ModsPage.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopActivity.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopCatalog.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopDownloadCleaner.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopDownloader.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopLibrary.java'),
    os.path.join(stubs_dir, 'com/godot/game/SteamWorkshopPreferences.java'),
    os.path.join(stubs_dir, 'com/godot/game/StartupHealthTracker.java'),
    os.path.join(stubs_dir, 'com/godot/game/PayloadManager.java'),
    os.path.join(stubs_dir, 'com/godot/game/LaunchProfileManager.java'),
    os.path.join(stubs_dir, 'com/godot/game/RuntimeLogFiles.java'),
    os.path.join(stubs_dir, 'com/godot/game/LocalSaveSnapshotManager.java'),
    os.path.join(stubs_dir, 'com/godot/game/WorkshopImageViewerActivity.java'),
    os.path.join(stubs_dir, 'com/godot/game/SystemBarInsetsHelper.java'),
    os.path.join(stubs_dir, 'com/godot/game/R.java'),
    os.path.join(stubs_dir, 'androidx/recyclerview/widget/RecyclerView.java'),
    os.path.join(stubs_dir, 'androidx/recyclerview/widget/GridLayoutManager.java'),
    os.path.join(stubs_dir, 'androidx/recyclerview/widget/LinearLayoutManager.java'),
    os.path.join(stubs_dir, 'com/google/android/material/badge/BadgeDrawable.java'),
    os.path.join(stubs_dir, 'com/google/android/material/bottomnavigation/BottomNavigationView.java'),
    os.path.join(stubs_dir, 'com/google/android/material/bottomsheet/BottomSheetBehavior.java'),
    os.path.join(stubs_dir, 'com/google/android/material/bottomsheet/BottomSheetDialog.java'),
    os.path.join(stubs_dir, 'com/google/android/material/button/MaterialButton.java'),
    os.path.join(stubs_dir, 'com/google/android/material/card/MaterialCardView.java'),
    os.path.join(stubs_dir, 'com/google/android/material/navigationrail/NavigationRailView.java'),
    os.path.join(stubs_dir, 'com/google/android/material/textfield/TextInputEditText.java'),
    os.path.join(stubs_dir, 'androidx/cardview/widget/CardView.java'),
    os.path.join(stubs_dir, 'com/google/android/material/R.java'),
    os.path.join(src_dir, 'com/godot/game/GridSpacingItemDecoration.java'),
    os.path.join(src_dir, 'com/godot/game/TabletUiHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletUpdateCheckerHelper.java'),
    os.path.join(src_dir, 'com/godot/game/WorkshopCommentModels.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopDownloadManager.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopDownloadService.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopDownloadsPage.java'),
    os.path.join(src_dir, 'com/godot/game/WorkshopUpdateBlockStore.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopCollectionHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopDetailLayout.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopRotationHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletRailDownloadWidget.java'),
    os.path.join(src_dir, 'com/godot/game/TabletWorkshopAutoUpdateHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletModAssistantHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletCrashDiagnosticsHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletImageGalleryHelper.java'),
    os.path.join(src_dir, 'com/godot/game/TabletSnapshotHelper.java'),
    os.path.join(scratch, 'WorkshopDownloadTestHelper.java'),
    os.path.join(scratch, 'TestRunner.java'),
])
subprocess.check_call(['java', '-cp', f'{out_dir};{android_jar}', 'TestRunner'])
