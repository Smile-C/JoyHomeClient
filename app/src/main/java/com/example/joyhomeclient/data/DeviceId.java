package com.example.joyhomeclient.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.UUID;

/**
 * 本机设备标识：首次使用时生成 UUID 并持久化，退出登录不会清除。
 * 同账号多设备时，服务端靠它区分不同设备的心跳。
 */
public final class DeviceId {

    private static final String PREFS_NAME = "joyhome_device";
    private static final String KEY_DEVICE_ID = "device_id";

    private static final Object LOCK = new Object();

    private static String cached;

    private DeviceId() {
    }

    public static String get(Context context) {
        synchronized (LOCK) {
            if (cached != null) {
                return cached;
            }
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String id = prefs.getString(KEY_DEVICE_ID, null);
            if (TextUtils.isEmpty(id)) {
                id = UUID.randomUUID().toString();
                prefs.edit().putString(KEY_DEVICE_ID, id).apply();
            }
            cached = id;
            return id;
        }
    }
}
