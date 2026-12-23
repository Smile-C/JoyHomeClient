package com.example.joyhomeclient.data;

import android.content.Context;
import android.text.TextUtils;

/**
 * 登录态存储：登录成功后保存 JWT，请求 /api/auth/me 时使用。
 */
public final class SessionManager {

    private static final String PREFS_NAME = "joyhome_session";
    private static final String KEY_TOKEN = "token";

    private SessionManager() {
    }

    public static void saveToken(Context context, String token) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TOKEN, token)
                .apply();
    }

    public static String getToken(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TOKEN, null);
    }

    public static boolean isLoggedIn(Context context) {
        return !TextUtils.isEmpty(getToken(context));
    }

    public static void clear(Context context) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply();
    }
}
