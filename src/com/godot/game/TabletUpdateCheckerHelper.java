package com.godot.game;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub 更新检查的容错入口。
 *
 * <p>优先使用 GitHub REST API；当匿名 API 触发 403 rate limit、429 或网络异常时，
 * 自动回退到 github.com 的 releases.atom 订阅源，最后再回退到 /releases/latest
 * 的重定向地址。这样即使共享出口 IP 被 GitHub 限流，启动器仍能正常检查更新。</p>
 *
 * <p>同时支持传入任意 repoSlug，供「原版启动器更新」与「HD 版更新」两条检查链路复用。</p>
 */
public final class TabletUpdateCheckerHelper {
    public static final String HD_REPO_SLUG = "yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD";
    public static final String UPSTREAM_REPO_SLUG = "ModinMobileSTS/Sts2MobileLauncher";
    public static final String UPSTREAM_CURRENT_VERSION = "v0.1.15";

    private static final String USER_AGENT = "Sts2MobileLauncher-Tablet-HD/1.4 Android";
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 6000;

    public static final class CheckResult {
        public final JSONObject release;
        public final String source;
        public final long elapsedMs;

        public CheckResult(JSONObject release, String source, long elapsedMs) {
            this.release = release;
            this.source = source;
            this.elapsedMs = elapsedMs;
        }
    }

    private static final Pattern ATOM_ENTRY_PATTERN = Pattern.compile("<entry\\b[^>]*>(.*?)</entry>", Pattern.DOTALL);
    private static final Pattern ATOM_LINK_PATTERN = Pattern.compile("<link\\b[^>]*href=\"([^\"]+)\"", Pattern.DOTALL);
    private static final Pattern ATOM_TITLE_PATTERN = Pattern.compile("<title\\b[^>]*>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern ATOM_CONTENT_PATTERN = Pattern.compile("<content\\b[^>]*>(.*?)</content>", Pattern.DOTALL);
    private static final Pattern ATOM_ID_PATTERN = Pattern.compile("<id\\b[^>]*>(.*?)</id>", Pattern.DOTALL);
    private static final Pattern VERSION_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)*)");

    private TabletUpdateCheckerHelper() {
    }

    /**
     * 返回与 GitHub Releases API 兼容的 JSONObject（tag_name/name/body/html_url/prerelease/draft）。
     */
    public static JSONObject requestLatestRelease() throws Exception {
        return requestLatestRelease(HD_REPO_SLUG);
    }

    public static JSONObject requestLatestRelease(String repoSlug) throws Exception {
        return requestLatestReleaseDetailed(repoSlug, null).release;
    }

    public static CheckResult requestLatestReleaseDetailed(
        String repoSlug,
        java.util.concurrent.atomic.AtomicBoolean cancelled
    ) throws Exception {
        long start = android.os.SystemClock.elapsedRealtime();
        Exception apiError = null;
        try {
            return new CheckResult(requestFromApi(repoSlug), "API", android.os.SystemClock.elapsedRealtime() - start);
        } catch (Exception e) {
            apiError = e;
        }
        if (cancelled != null && cancelled.get()) {
            throw new IOException("cancelled");
        }

        try {
            return new CheckResult(requestFromAtom(repoSlug), "Atom", android.os.SystemClock.elapsedRealtime() - start);
        } catch (Exception ignored) {
            // 继续尝试最后一个回退通道
        }
        if (cancelled != null && cancelled.get()) {
            throw new IOException("cancelled");
        }

        try {
            return new CheckResult(requestFromLatestRedirect(repoSlug), "LatestRedirect", android.os.SystemClock.elapsedRealtime() - start);
        } catch (Exception ignored) {
            // 三个通道都失败，抛出原始 API 错误便于界面展示
        }

        String detail = apiError != null && apiError.getMessage() != null
            ? apiError.getMessage()
            : "network unavailable";
        throw new IOException(
            "GitHub 更新检查暂时受限（API 限流或网络异常），请稍后重试或手动前往 Release 页面：" + detail
        );
    }

    /**
     * 简单版本比较：仅比较前导数字段（例如 v1.0 / v0.1.15 / 1.0.1）。
     * 返回负数表示 left 更旧，0 表示相同，正数表示 left 更新。
     */
    public static int compareVersions(String left, String right) {
        int[] a = parseVersion(left);
        int[] b = parseVersion(right);
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return x < y ? -1 : 1;
            }
        }
        return 0;
    }

    public static String releasesPageUrl(String repoSlug) {
        return "https://github.com/" + repoSlug + "/releases";
    }

    private static int[] parseVersion(String raw) {
        if (raw == null) {
            return new int[0];
        }
        Matcher matcher = VERSION_PATTERN.matcher(raw);
        if (!matcher.find()) {
            return new int[0];
        }
        String[] parts = matcher.group(1).split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {
                out[i] = 0;
            }
        }
        return out;
    }

    private static JSONObject requestFromApi(String repoSlug) throws Exception {
        String apiUrl = "https://api.github.com/repos/" + repoSlug + "/releases?per_page=20";
        String body = httpGet(apiUrl, true);
        JSONArray releases = new JSONArray(body);
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release != null && !release.optBoolean("draft", false)) {
                return release;
            }
        }
        throw new IOException("No published GitHub release entry found for " + repoSlug + ".");
    }

    private static JSONObject requestFromAtom(String repoSlug) throws Exception {
        String atomUrl = "https://github.com/" + repoSlug + "/releases.atom";
        String xml = httpGet(atomUrl, true);
        Matcher entryMatcher = ATOM_ENTRY_PATTERN.matcher(xml);
        if (!entryMatcher.find()) {
            throw new IOException("GitHub releases.atom has no entry for " + repoSlug + ".");
        }
        String entry = entryMatcher.group(1);

        String link = firstMatch(ATOM_LINK_PATTERN, entry);
        String title = htmlToText(firstMatch(ATOM_TITLE_PATTERN, entry));
        String content = htmlToText(firstMatch(ATOM_CONTENT_PATTERN, entry));
        String atomId = htmlToText(firstMatch(ATOM_ID_PATTERN, entry));

        String tag = lastPathSegment(link);
        if (tag.isEmpty() && !atomId.isEmpty()) {
            tag = lastPathSegment(atomId);
        }
        if (tag.isEmpty() && !title.isEmpty()) {
            tag = title;
        }
        if (tag.isEmpty()) {
            throw new IOException("GitHub releases.atom entry has no usable tag for " + repoSlug + ".");
        }

        JSONObject release = new JSONObject();
        release.put("tag_name", tag);
        release.put("name", title.isEmpty() ? tag : title);
        release.put("body", content);
        release.put("html_url", link.isEmpty() ? releasesPageUrl(repoSlug) : link);
        release.put("prerelease", false);
        release.put("draft", false);
        return release;
    }

    private static JSONObject requestFromLatestRedirect(String repoSlug) throws Exception {
        String latestUrl = "https://github.com/" + repoSlug + "/releases/latest";
        HttpURLConnection conn = open(latestUrl, false);
        int code;
        String location;
        try {
            code = conn.getResponseCode();
            location = conn.getHeaderField("Location");
            if (location == null || location.isEmpty()) {
                location = conn.getURL().toString();
            }
        } finally {
            conn.disconnect();
        }

        String tag = lastPathSegment(location);
        if (tag.isEmpty() || "latest".equalsIgnoreCase(tag)) {
            throw new IOException("GitHub releases/latest for " + repoSlug + " returned HTTP " + code + " without a tag.");
        }

        JSONObject release = new JSONObject();
        release.put("tag_name", tag);
        release.put("name", tag);
        release.put("body", "");
        release.put("html_url", location);
        release.put("prerelease", false);
        release.put("draft", false);
        return release;
    }

    private static String httpGet(String url, boolean followRedirects) throws IOException {
        HttpURLConnection conn = open(url, followRedirects);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                InputStream error = conn.getErrorStream();
                String detail = error != null ? readAll(error) : "";
                throw new IOException("HTTP " + code + " from " + url + ": " + detail.trim());
            }
            InputStream stream = conn.getInputStream();
            String text = readAll(stream);
            stream.close();
            return text;
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection open(String url, boolean followRedirects) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setInstanceFollowRedirects(followRedirects);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept", "application/vnd.github+json, application/atom+xml, text/html;q=0.9, */*;q=0.8");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        return conn;
    }

    private static String readAll(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : "";
    }

    private static String lastPathSegment(String url) {
        if (url == null) {
            return "";
        }
        String value = url.trim();
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int fragment = value.indexOf('#');
        if (fragment >= 0) {
            value = value.substring(0, fragment);
        }
        int slash = value.lastIndexOf('/');
        if (slash >= 0) {
            value = value.substring(slash + 1);
        }
        try {
            value = URLDecoder.decode(value, "UTF-8");
        } catch (Exception ignored) {
            // 保留原始文本
        }
        return value.trim();
    }

    private static String htmlToText(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        String text = html
            .replaceAll("<(script|style)\\b[^>]*>.*?</\\1>", " ")
            .replaceAll("<br\\s*/?>", "\n")
            .replaceAll("</p\\s*>", "\n")
            .replaceAll("<[^>]+>", " ");
        text = text.replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&");
        return text.replaceAll("[ \\t\\x0B\\f\\r]+", " ")
            .replaceAll("\\n\\s*\\n+", "\n\n")
            .trim();
    }

    /**
     * 把 GitHub Release 的 Markdown 正文转换成适合 AlertDialog 展示的纯文本：
     * 去掉 # 标题前缀、粗体/斜体/行内代码标记、链接语法与分隔线，列表转为「•」。
     */
    public static String plainTextFromMarkdown(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return "";
        }
        String text = markdown.replace("\r\n", "\n").replace("\r", "\n");
        // GitHub API 返回 markdown；releases.atom 回退通道返回渲染后的 HTML，两种都要处理
        if (Pattern.compile(
            "<\\s*/?\\s*(h[1-6]|p|ul|ol|li|div|br|strong|em|code|pre|a|blockquote|span)\\b",
            Pattern.CASE_INSENSITIVE
        ).matcher(text).find()) {
            text = htmlReleaseToText(text);
        }
        text = text.replaceAll("(?s)<!--.*?-->", "");
        text = text.replaceAll("(?m)^\\s*```.*$", "");
        text = text.replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        text = text.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1");

        StringBuilder sb = new StringBuilder();
        String[] lines = text.split("\n", -1);
        boolean lastBlank = true;
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.isEmpty()) {
                if (!lastBlank) {
                    sb.append('\n');
                    lastBlank = true;
                }
                continue;
            }
            if (trimmed.matches("^([-*_]\\s*){3,}$")) {
                continue;
            }
            if (trimmed.startsWith("#")) {
                int level = 0;
                while (level < trimmed.length() && trimmed.charAt(level) == '#') {
                    level++;
                }
                trimmed = trimmed.substring(level).trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
            }
            while (trimmed.startsWith(">")) {
                trimmed = trimmed.substring(1).trim();
            }
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ")) {
                trimmed = "• " + trimmed.substring(2).trim();
            }
            trimmed = trimmed.replace("**", "")
                .replace("__", "")
                .replace("~~", "")
                .replace("`", "");
            if (trimmed.isEmpty()) {
                continue;
            }
            sb.append(trimmed).append('\n');
            lastBlank = false;
        }
        String plain = sb.toString().replaceAll("\\n{3,}", "\n\n").trim();
        return trimToUpdateSection(plain);
    }

    /** 只保留「本次更新内容」小节，去掉版本介绍、安装包、说明等发布信息段落。 */
    private static String trimToUpdateSection(String plain) {
        if (plain == null || plain.isEmpty()) {
            return "";
        }
        String[] starts = {"本次更新内容", "本次更新說明", "本次更新说明", "更新内容", "更新內容", "What's Changed", "Changes"};
        String[] stops = {
            "安装包", "安裝包", "安装说明", "安裝說明", "下载", "下載", "说明", "說明",
            "注意事项", "注意事項", "免责声明", "免責聲明",
            "Installation", "Downloads", "Notes", "Disclaimer", "Assets"
        };
        String[] lines = plain.split("\n", -1);
        int startIndex = -1;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.length() > 24) {
                continue;
            }
            for (String key : starts) {
                if (line.equals(key) || line.contains(key)) {
                    startIndex = i;
                    break;
                }
            }
            if (startIndex >= 0) {
                break;
            }
        }

        int from = startIndex >= 0 ? startIndex + 1 : 0;
        StringBuilder out = new StringBuilder();
        for (int i = from; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() <= 24) {
                boolean stop = false;
                for (String key : stops) {
                    if (line.equals(key) || line.startsWith(key)) {
                        stop = true;
                        break;
                    }
                }
                if (stop) {
                    break;
                }
            }
            out.append(lines[i]).append('\n');
        }
        String result = out.toString().replaceAll("\\n{3,}", "\n\n").trim();
        return result.isEmpty() ? plain : result;
    }

    private static String htmlReleaseToText(String html) {
        String t = html;
        t = t.replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>", "");
        t = t.replaceAll("(?is)<!--.*?-->", "");
        t = t.replaceAll("(?i)<br\\s*/?>", "\n");
        t = t.replaceAll("(?i)</p\\s*>", "\n\n");
        t = t.replaceAll("(?i)</h[1-6]\\s*>", "\n\n");
        t = t.replaceAll("(?i)<li\\b[^>]*>", "\n• ");
        t = t.replaceAll("(?i)</li\\s*>", "");
        t = t.replaceAll("(?i)</div\\s*>", "\n");
        t = t.replaceAll("(?i)</?(ul|ol|blockquote)\\b[^>]*>", "\n");
        t = t.replaceAll("(?i)</?(code|pre|strong|em|b|i|span|a)\\b[^>]*>", "");
        t = t.replaceAll("<[^>]+>", "");
        t = t.replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&");
        t = t.replaceAll("[ \\t\\x0B\\f]+", " ");
        t = t.replaceAll("\\n[ \\t]+", "\n");
        return t;
    }
}
