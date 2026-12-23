package com.example.joyhomeclient.util;

import android.text.TextUtils;
import android.util.Base64;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;

/**
 * 解析 JWT payload，读取过期时间，避免启动时无谓地请求服务端。
 */
public final class JwtUtils {

    private JwtUtils() {
    }

    /** 返回 JWT payload 中的 exp（秒）；解析失败返回 null。 */
    public static Long getExpirationEpochSeconds(String token) {
        if (TextUtils.isEmpty(token)) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            byte[] payload = Base64.decode(parts[1],
                    Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            JsonObject json = JsonParser.parseString(
                    new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("exp")) {
                return null;
            }
            return json.get("exp").getAsLong();
        } catch (Exception e) {
            return null;
        }
    }

    /** exp 缺失或无法解析时视为未过期，交由服务端做最终判定。 */
    public static boolean isExpired(String token) {
        Long exp = getExpirationEpochSeconds(token);
        return exp != null && exp * 1000L <= System.currentTimeMillis();
    }
}
