package com.example.joyhomeclient.data;

import android.content.Context;
import android.text.TextUtils;

import com.example.joyhomeclient.model.User;
import com.google.gson.Gson;

/** 缓存最近一次成功获取的资料，让首次进入个人中心先展示本地信息。 */
public final class ProfileCache {

    private static final String PREFS_NAME = "joyhome_profile_cache";
    private static final String KEY_ACTIVE_PHONE = "active_phone";
    private static final String KEY_PROFILE = "profile_json";
    private static final Gson GSON = new Gson();

    private ProfileCache() {
    }

    public static void setActivePhone(Context context, String phone) {
        context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_ACTIVE_PHONE, phone).apply();
    }

    /** 注册成功后先保存最小资料，登录后个人中心可以立即展示姓名和性别。 */
    public static void saveDraft(Context context, String name, int gender, String phone) {
        save(context, User.createCached(name, gender, phone));
    }

    public static void save(Context context, User user) {
        if (user == null || TextUtils.isEmpty(user.getPhone())) {
            return;
        }
        context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PROFILE, GSON.toJson(user))
                .apply();
    }

    public static User load(Context context) {
        android.content.SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String activePhone = prefs.getString(KEY_ACTIVE_PHONE, null);
        String json = prefs.getString(KEY_PROFILE, null);
        if (TextUtils.isEmpty(activePhone) || TextUtils.isEmpty(json)) {
            return null;
        }
        try {
            User user = GSON.fromJson(json, User.class);
            return user != null && activePhone.equals(user.getPhone()) ? user : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
