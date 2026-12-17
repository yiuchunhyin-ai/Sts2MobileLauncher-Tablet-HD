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
 */
public final class TabletUpdateCheckerHelper {
    private static final String REPO_SLUG = "yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD";
    private static final String RELEASES_API_URL = "https://api.github.com/repos/" + REPO_SLUG + "/releases?per_page=20";
    private static final String RELEASES_ATOM_URL = "https://github.com/" + REPO_SLUG + "/releases.atom";
    private static final String RELEASES_LATEST_URL = "https://github.com/" + REPO_SLUG + "/releases/latest";
    private static final String RELEASES_PAGE_URL = "https://github.com/" + REPO_SLUG + "/releases";
    private static final String USER_AGENT = "Sts2MobileLauncher-Tablet-HD/1.0 Android";
    private static final int TIMEOUT_MS = 8000;

    private static final Pattern ATOM_ENTRY_PATTERN = Pattern.compile("<entry\\b[^>]*>(.*?)</entry>", Pattern.DOTALL);
    private static final Pattern ATOM_LINK_PATTERN = Pattern.compile("<link\\b[^>]*href=\"([^\"]+)\"", Pattern.DOTALL);
    private static final Pattern ATOM_TITLE_PATTERN = Pattern.compile("<title\\b[^>]*>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern ATOM_CONTENT_PATTERN = Pattern.compile("<content\\b[^>]*>(.*?)</content>", Pattern.DOTALL);
    private static final Pattern ATOM_ID_PATTERN = Pattern.compile("<id\\b[^>]*>(.*?)</id>", Pattern.DOTALL);

    private TabletUpdateCheckerHelper() {
    }

    /**
     * 返回与 GitHub Releases API 兼容的 JSONObject（tag_name/name/body/html_url/prerelease/draft）。
     */
    public static JSONObject requestLatestRelease() throws Exception {
        Exception apiError = null;
        try {
            return requestFromApi();
        } catch (Exception e) {
            apiError = e;
        }

        try {
            return requestFromAtom();
        } catch (Exception ignored) {
            // 继续尝试最后一个回退通道
        }

        try {
            return requestFromLatestRedirect();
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

    private static JSONObject requestFromApi() throws Exception {
        String body = httpGet(RELEASES_API_URL, true);
        JSONArray releases = new JSONArray(body);
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release != null && !release.optBoolean("draft", false)) {
                return release;
            }
        }
        throw new IOException("No published GitHub release entry found.");
    }

    private static JSONObject requestFromAtom() throws Exception {
        String xml = httpGet(RELEASES_ATOM_URL, true);
        Matcher entryMatcher = ATOM_ENTRY_PATTERN.matcher(xml);
        if (!entryMatcher.find()) {
            throw new IOException("GitHub releases.atom has no entry.");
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
            throw new IOException("GitHub releases.atom entry has no usable tag.");
        }

        JSONObject release = new JSONObject();
        release.put("tag_name", tag);
        release.put("name", title.isEmpty() ? tag : title);
        release.put("body", content);
        release.put("html_url", link.isEmpty() ? RELEASES_PAGE_URL : link);
        release.put("prerelease", false);
        release.put("draft", false);
        return release;
    }

    private static JSONObject requestFromLatestRedirect() throws Exception {
        HttpURLConnection conn = open(RELEASES_LATEST_URL, false);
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
            throw new IOException("GitHub releases/latest returned HTTP " + code + " without a tag.");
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
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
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
}
