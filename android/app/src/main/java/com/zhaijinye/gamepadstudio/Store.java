package com.zhaijinye.gamepadstudio;

import android.content.Context;
import android.content.SharedPreferences;

/** 本地持久化：服务器地址、登录态、校准、映射方案都存这里。 */
public final class Store {

    private static final String PREF = "gamepad_studio";

    public static final String KEY_BASE = "server_base";
    public static final String KEY_TOKEN = "token";
    public static final String KEY_USER = "user_json";
    public static final String KEY_CALIB = "calibration";
    public static final String KEY_MAPPING = "mapping";
    public static final String KEY_TAB = "last_tab";

    private Store() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String get(Context ctx, String key, String def) {
        return prefs(ctx).getString(key, def);
    }

    public static void set(Context ctx, String key, String value) {
        prefs(ctx).edit().putString(key, value).apply();
    }

    public static void clear(Context ctx, String key) {
        prefs(ctx).edit().remove(key).apply();
    }
}
