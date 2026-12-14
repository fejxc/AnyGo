package com.sunyun.anygo.service;

import android.content.SharedPreferences;

/**
 * 持久化最近一次模拟位置（WGS-84）。
 * ServiceGo 以 START_STICKY 被系统重启时收到 null Intent，进程内静态变量已丢失，
 * 需据此恢复被杀前的位置，而不是回到默认点。
 */
public final class LastPositionStore {
    public static final String PREFS_NAME = "service_state";
    static final String KEY_LNG = "last_lng";
    static final String KEY_LAT = "last_lat";
    static final String KEY_ALT = "last_alt";

    private LastPositionStore() {
    }

    public static void save(SharedPreferences prefs, double lng, double lat, double alt) {
        prefs.edit()
                .putLong(KEY_LNG, Double.doubleToLongBits(lng))
                .putLong(KEY_LAT, Double.doubleToLongBits(lat))
                .putLong(KEY_ALT, Double.doubleToLongBits(alt))
                .apply();
    }

    /**
     * @return {@code {lng, lat, alt}}；从未保存过（三项任一缺失）时返回 null
     */
    public static double[] load(SharedPreferences prefs) {
        if (!prefs.contains(KEY_LNG) || !prefs.contains(KEY_LAT) || !prefs.contains(KEY_ALT)) {
            return null;
        }
        return new double[]{
                Double.longBitsToDouble(prefs.getLong(KEY_LNG, 0)),
                Double.longBitsToDouble(prefs.getLong(KEY_LAT, 0)),
                Double.longBitsToDouble(prefs.getLong(KEY_ALT, 0))};
    }
}
