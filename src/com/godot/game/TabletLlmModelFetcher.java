package com.godot.game;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** 日志助手配置：从 OpenAI 兼容服务的 /models 拉取模型列表并回填 Model ID。 */
public final class TabletLlmModelFetcher {
    private TabletLlmModelFetcher() {
    }

    public static void attach(
        final Activity activity,
        LinearLayout form,
        final TextInputEditText urlField,
        final TextInputEditText keyField,
        final TextInputEditText modelField
    ) {
        if (activity == null || form == null || urlField == null || keyField == null || modelField == null) {
            return;
        }
        final MaterialButton button = new MaterialButton(activity);
        button.setText(TabletUiHelper.tr(activity, "获取模型列表", "取得模型清單", "Fetch models"));
        button.setAllCaps(false);
        button.setTextSize(13f);
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        buttonLp.topMargin = ExtraSettingsUi.dp(activity, 8);
        form.addView(button, buttonLp);

        final TextView status = ExtraSettingsUi.caption(activity, "");
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusLp.topMargin = ExtraSettingsUi.dp(activity, 4);
        form.addView(status, statusLp);

        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String rawUrl = value(urlField);
                final String key = value(keyField);
                if (rawUrl.isEmpty() || key.isEmpty()) {
                    showStatus(activity, status, TabletUiHelper.tr(
                        activity,
                        "请先填写 API 地址和 API Key",
                        "請先填寫 API 位址和 API Key",
                        "Enter the API URL and key first"
                    ), true);
                    return;
                }
                button.setEnabled(false);
                button.setText(TabletUiHelper.tr(activity, "获取中…", "取得中…", "Loading…"));
                showStatus(activity, status, TabletUiHelper.tr(
                    activity,
                    "正在请求模型列表…",
                    "正在請求模型清單…",
                    "Requesting model list…"
                ), false);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            final String body = httpGet(modelsUrl(rawUrl), key);
                            final List<String> ids = parseModels(body);
                            activity.runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    button.setEnabled(true);
                                    button.setText(TabletUiHelper.tr(activity, "获取模型列表", "取得模型清單", "Fetch models"));
                                    if (ids.isEmpty()) {
                                        showStatus(activity, status, TabletUiHelper.tr(
                                            activity,
                                            "服务没有返回模型：",
                                            "服務沒有回傳模型：",
                                            "No models returned: "
                                        ) + snippet(body), true);
                                        return;
                                    }
                                    showStatus(activity, status, TabletUiHelper.tr(
                                        activity,
                                        "已获取 " + ids.size() + " 个模型，点击选择",
                                        "已取得 " + ids.size() + " 個模型，點擊選擇",
                                        ids.size() + " models found, tap to choose"
                                    ), false);
                                    chooseModel(activity, ids, modelField, status);
                                }
                            });
                        } catch (final Exception e) {
                            activity.runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    button.setEnabled(true);
                                    button.setText(TabletUiHelper.tr(activity, "获取模型列表", "取得模型清單", "Fetch models"));
                                    showStatus(activity, status, TabletUiHelper.tr(
                                        activity,
                                        "获取模型失败：",
                                        "取得模型失敗：",
                                        "Fetch failed: "
                                    ) + e.getMessage(), true);
                                }
                            });
                        }
                    }
                }).start();
            }
        });
    }

    private static void chooseModel(
        Activity activity,
        final List<String> ids,
        final TextInputEditText modelField,
        final TextView status
    ) {
        final String[] items = ids.toArray(new String[0]);
        new MaterialAlertDialogBuilder(activity)
            .setTitle(TabletUiHelper.tr(activity, "选择模型", "選擇模型", "Choose model"))
            .setItems(items, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    modelField.setText(items[which]);
                    showStatus(activity, status, TabletUiHelper.tr(
                        activity,
                        "已选择：" + items[which],
                        "已選擇：" + items[which],
                        "Selected: " + items[which]
                    ), false);
                }
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private static void showStatus(Activity activity, TextView status, String text, boolean error) {
        if (status == null) {
            return;
        }
        status.setText(text);
        status.setTextColor(error ? ExtraSettingsUi.COLOR_ERROR : ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT);
    }

    private static String value(TextInputEditText field) {
        if (field == null || field.getText() == null) {
            return "";
        }
        return field.getText().toString().trim();
    }

    private static String modelsUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.endsWith("/chat/completions")) {
            url = url.substring(0, url.length() - "/chat/completions".length());
        }
        if (url.endsWith("/v1")) {
            return url + "/models";
        }
        if (url.matches("^https?://[^/]+$")) {
            return url + "/v1/models";
        }
        return url + "/models";
    }

    private static String httpGet(String url, String apiKey) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            connection.setRequestProperty("User-Agent", "Sts2MobileLauncher-Tablet-HD");
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
            String body = read(stream);
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + (body.isEmpty() ? "" : "：" + snippet(body)));
            }
            return body;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static List<String> parseModels(String body) throws Exception {
        List<String> ids = new ArrayList<String>();
        JSONObject root = new JSONObject(body);
        JSONArray data = root.optJSONArray("data");
        if (data == null) {
            data = root.optJSONArray("models");
        }
        if (data == null) {
            return ids;
        }
        for (int i = 0; i < data.length(); i++) {
            Object item = data.opt(i);
            String id = null;
            if (item instanceof JSONObject) {
                id = ((JSONObject) item).optString("id", "");
            } else if (item != null) {
                id = String.valueOf(item);
            }
            if (id != null && !id.trim().isEmpty() && !ids.contains(id.trim())) {
                ids.add(id.trim());
            }
        }
        return ids;
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
        char[] buffer = new char[4096];
        int count;
        while ((count = reader.read(buffer)) >= 0 && builder.length() < 512 * 1024) {
            builder.append(buffer, 0, count);
        }
        reader.close();
        return builder.toString();
    }

    private static String snippet(String body) {
        if (body == null) {
            return "";
        }
        String value = body.replace('\n', ' ').replace('\r', ' ').trim();
        return value.length() <= 300 ? value : value.substring(0, 300) + "…";
    }
}
