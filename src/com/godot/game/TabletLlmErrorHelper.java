package com.godot.game;

/** 把 OpenAI 兼容服务返回的 HTTP 错误正文带到界面上，避免只看到 403/401 而不知道原因。 */
public final class TabletLlmErrorHelper {
    private TabletLlmErrorHelper() {
    }

    public static String httpError(okhttp3.Response response) {
        int code = response == null ? 0 : response.code();
        String body = "";
        try {
            okhttp3.ResponseBody errorBody = response == null ? null : response.peekBody(4096);
            if (errorBody != null) {
                body = errorBody.string();
            }
        } catch (Throwable ignored) {
        }
        body = snippet(body);
        String lower = body.toLowerCase(java.util.Locale.ROOT);
        if (code == 429 || lower.contains("quota_exceeded") || lower.contains("tpm") || lower.contains("rate limit")) {
            return "模型服务额度/频率已用尽（HTTP " + code + "）：" + body
                + "。请稍后再试、减少日志量，或更换模型/提高配额。";
        }
        return "服务返回 HTTP " + code
            + (body.isEmpty() ? "" : "：" + body)
            + "；请检查地址、密钥、模型和工具支持";
    }

    private static String snippet(String body) {
        if (body == null) {
            return "";
        }
        String value = body.replace('\n', ' ').replace('\r', ' ').trim();
        return value.length() <= 300 ? value : value.substring(0, 300) + "…";
    }
}
