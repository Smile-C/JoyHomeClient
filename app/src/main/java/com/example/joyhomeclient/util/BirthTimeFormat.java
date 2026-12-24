package com.example.joyhomeclient.util;

import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 出生时间在服务端 ISO 字符串（yyyy-MM-dd'T'HH:mm:ss）与界面展示格式之间转换。
 */
public final class BirthTimeFormat {

    private static final String ISO_PATTERN = "yyyy-MM-dd'T'HH:mm:ss";
    private static final String DISPLAY_PATTERN = "yyyy年M月d日";

    private BirthTimeFormat() {
    }

    /** 解析出生时间；兼容省略秒或带毫秒的 ISO 字符串，无法解析返回 null。 */
    @Nullable
    public static Date parse(@Nullable String birthTime) {
        if (birthTime == null || birthTime.trim().isEmpty()) {
            return null;
        }
        String value = birthTime.trim();
        int dot = value.indexOf('.');
        if (dot > 0) {
            value = value.substring(0, dot);
        }
        String[] patterns = {ISO_PATTERN, "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd"};
        for (String pattern : patterns) {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.CHINA);
            parser.setLenient(false);
            try {
                Date date = parser.parse(value);
                if (date != null) {
                    return date;
                }
            } catch (ParseException ignored) {
                // 依次尝试下一种格式
            }
        }
        return null;
    }

    /** 格式化为服务端要求的 yyyy-MM-dd'T'HH:mm:ss。 */
    public static String formatIso(Date date) {
        return new SimpleDateFormat(ISO_PATTERN, Locale.CHINA).format(date);
    }

    /** 格式化为 yyyy年M月d日；无法解析时退化为原始字符串前 10 位。 */
    public static String formatDisplay(@Nullable String birthTime) {
        if (birthTime == null) {
            return "";
        }
        Date date = parse(birthTime);
        if (date != null) {
            return formatDisplay(date);
        }
        return birthTime.length() >= 10 ? birthTime.substring(0, 10) : birthTime;
    }

    public static String formatDisplay(Date date) {
        return new SimpleDateFormat(DISPLAY_PATTERN, Locale.CHINA).format(date);
    }
}
