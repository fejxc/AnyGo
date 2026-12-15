package com.sunyun.anygo.service;

import android.content.SharedPreferences;

/**
 * 持久化最近一次模拟位置与路线状态（WGS-84）。
 * ServiceGo 以 START_STICKY 被系统重启时收到 null Intent，进程内静态变量已丢失，
 * 需据此恢复被杀前的位置或路线，而不是回到默认点。
 */
public final class LastPositionStore {
    public static final String PREFS_NAME = "service_state";
    static final String KEY_LNG = "last_lng";
    static final String KEY_LAT = "last_lat";
    static final String KEY_ALT = "last_alt";

    static final String KEY_ROUTE_MODE = "route_mode";
    static final String KEY_ROUTE_POINTS = "route_points";
    static final String KEY_ROUTE_SPEED = "route_speed";
    static final String KEY_ROUTE_SEG = "route_seg";
    static final String KEY_ROUTE_SEG_DONE = "route_seg_done";

    public static final class RouteState {
        public final double[] points;
        public final double speed;
        public final int segIndex;
        public final double segDone;

        public RouteState(double[] points, double speed, int segIndex, double segDone) {
            this.points = points;
            this.speed = speed;
            this.segIndex = segIndex;
            this.segDone = segDone;
        }
    }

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

    public static void saveRoute(SharedPreferences prefs, double[] flatPts, double speed, int segIndex, double segDone) {
        if (flatPts == null || flatPts.length < 4 || flatPts.length % 2 != 0) {
            clearRoute(prefs);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < flatPts.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(flatPts[i]);
        }
        prefs.edit()
                .putBoolean(KEY_ROUTE_MODE, true)
                .putString(KEY_ROUTE_POINTS, sb.toString())
                .putLong(KEY_ROUTE_SPEED, Double.doubleToLongBits(speed))
                .putInt(KEY_ROUTE_SEG, segIndex)
                .putLong(KEY_ROUTE_SEG_DONE, Double.doubleToLongBits(segDone))
                .apply();
    }

    public static void clearRoute(SharedPreferences prefs) {
        prefs.edit()
                .putBoolean(KEY_ROUTE_MODE, false)
                .remove(KEY_ROUTE_POINTS)
                .remove(KEY_ROUTE_SPEED)
                .remove(KEY_ROUTE_SEG)
                .remove(KEY_ROUTE_SEG_DONE)
                .apply();
    }

    public static RouteState loadRoute(SharedPreferences prefs) {
        if (!prefs.getBoolean(KEY_ROUTE_MODE, false)) {
            return null;
        }
        String raw = prefs.getString(KEY_ROUTE_POINTS, null);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String[] parts = raw.split(",");
        if (parts.length < 4 || parts.length % 2 != 0) {
            return null;
        }
        double[] pts = new double[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                pts[i] = Double.parseDouble(parts[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        double speed = prefs.contains(KEY_ROUTE_SPEED)
                ? Double.longBitsToDouble(prefs.getLong(KEY_ROUTE_SPEED, 0))
                : 1.2;
        if (speed <= 0 || Double.isNaN(speed)) {
            speed = 1.2;
        }
        int seg = Math.max(0, prefs.getInt(KEY_ROUTE_SEG, 0));
        int pointCount = pts.length / 2;
        if (seg >= pointCount - 1) {
            seg = 0;
        }
        double segDone = prefs.contains(KEY_ROUTE_SEG_DONE)
                ? Double.longBitsToDouble(prefs.getLong(KEY_ROUTE_SEG_DONE, 0))
                : 0.0;
        if (segDone < 0 || Double.isNaN(segDone)) {
            segDone = 0.0;
        }
        return new RouteState(pts, speed, seg, segDone);
    }
}
