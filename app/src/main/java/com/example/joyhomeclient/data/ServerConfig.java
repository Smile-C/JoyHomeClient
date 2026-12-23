package com.example.joyhomeclient.data;

import android.content.Context;
import android.text.TextUtils;

import okhttp3.HttpUrl;

/**
 * 后端服务器地址配置。
 * 真机调试时填写开发电脑的局域网 IP（如 http://172.20.10.2:8080/），
 * 模拟器访问电脑本机则用 http://10.0.2.2:8080/。
 */
public final class ServerConfig {

    public static final String DEFAULT_BASE_URL = "http://172.20.10.2:8080/";

    private static final String PREFS_NAME = "joyhome_server";
    private static final String KEY_BASE_URL = "base_url";

    private ServerConfig() {
    }

    public static String getBaseUrl(Context context) {
        String url = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_BASE_URL, null);
        return TextUtils.isEmpty(url) ? DEFAULT_BASE_URL : url;
    }

    public static void setBaseUrl(Context context, String baseUrl) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BASE_URL, baseUrl)
                .apply();
    }

    /**
     * 规范化用户输入的服务器地址：补全 http:// 与结尾 "/"，并校验合法性。
     *
     * @return 规范化后的地址；格式非法时返回 null
     */
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String url = input.trim();
        if (url.isEmpty()) {
            return null;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://" + url;
        }
        if (!url.endsWith("/")) {
            url += "/";
        }
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null) {
            return null;
        }
        String normalized = parsed.toString();
        return normalized.endsWith("/") ? normalized : normalized + "/";
    }
}
