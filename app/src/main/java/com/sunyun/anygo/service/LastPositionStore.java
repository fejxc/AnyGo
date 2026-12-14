package com.sunyun.anygo.service;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * 持久化最近一次模拟位置（WGS-84）与路线模拟状态。
 * ServiceGo 以 START_STICKY 被系统重启时收到 null Intent，进程内静态变量已丢失，
 * 需据此恢复被杀前的位置/路线，而不是回到默认点或静默退回手动模式。
 */
public final class LastPositionStore {
    public static final String PREFS_NAME = "service_state";
    static final String KEY_LNG = "last_lng";
    static final String KEY_LAT = "last_lat";
    static final String KEY_ALT = "last_alt";
    /* 路线状态：active=1 且 points/speed/seg 有效时恢复路线模式 */
    static final String KEY_ROUTE_ACTIVE = "route_active";
    static final String KEY_ROUTE_POINTS = "route_points";    // double[] {lng,lat,...} WGS-84
    static final String KEY_ROUTE_SPEED = "route_speed";      // m/s
    static final String KEY_ROUTE_SEG = "route_seg";          // 当前航段索引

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

    /** 保存路线模拟状态（非路线模式/空路线时写 active=0） */
    public static void saveRoute(SharedPreferences prefs, ArrayList<double[]> points, int seg, double speed, boolean active) {
        double[] flat;
        if (points == null || points.isEmpty()) {
            flat = null;
            active = false;
        } else {
            flat = new double[points.size() * 2];
            for (int i = 0; i < points.size(); i++) {
                flat[i * 2] = points.get(i)[0];
                flat[i * 2 + 1] = points.get(i)[1];
            }
        }
        SharedPreferences.Editor editor = prefs.edit()
                .putBoolean(KEY_ROUTE_ACTIVE, active);
        if (flat == null) {
            editor.remove(KEY_ROUTE_POINTS).remove(KEY_ROUTE_SPEED).remove(KEY_ROUTE_SEG);
        } else {
            editor.putString(KEY_ROUTE_POINTS, encode(flat))
                    .putFloat(KEY_ROUTE_SPEED, (float) speed)
                    .putInt(KEY_ROUTE_SEG, seg);
        }
        editor.apply();
    }

    /** 是否存在有效路线状态（active=1 且航点非空） */
    public static boolean isRouteActive(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_ROUTE_ACTIVE, false) && prefs.contains(KEY_ROUTE_POINTS);
    }

    /**
     * @return {@code {lng,lat,...}}；无记录或解码失败返回 null
     */
    public static double[] loadRoutePoints(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_ROUTE_POINTS, null);
        if (raw == null) {
            return null;
        }
        try {
            return decode(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static double loadRouteSpeed(SharedPreferences prefs) {
        float v = prefs.getFloat(KEY_ROUTE_SPEED, 1.2f);
        // 防御异常持久化值：非正速度按默认步行速处理
        return v > 0f ? v : 1.2;
    }

    public static int loadRouteSeg(SharedPreferences prefs) {
        return Math.max(0, prefs.getInt(KEY_ROUTE_SEG, 0));
    }

    /* double 数组 <-> 逗号分隔文本（doubleToLongBits 无损，避免字符串精度损失） */
    private static String encode(double[] values) {
        StringBuilder sb = new StringBuilder();
        for (double v : values) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(Double.doubleToLongBits(v));
        }
        return sb.toString();
    }

    private static double[] decode(String raw) {
        if (raw.isEmpty()) {
            return null;
        }
        String[] parts = raw.split(",");
        if (parts.length % 2 != 0) {
            throw new IllegalArgumentException("路线坐标数据损坏");
        }
        double[] out = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Double.longBitsToDouble(Long.parseLong(parts[i]));
        }
        return out;
    }
}
