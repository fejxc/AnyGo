package com.sunyun.anygo.service;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LastPositionStoreTest {

    @Test
    public void load_returnsNull_whenNothingSaved() {
        assertNull(LastPositionStore.load(new FakePreferences()));
    }

    @Test
    public void save_thenLoad_roundTripsExactValues() {
        FakePreferences prefs = new FakePreferences();
        double lng = 116.39742800000001;
        double lat = 39.909230000000003;
        double alt = 55.0;

        LastPositionStore.save(prefs, lng, lat, alt);

        assertArrayEquals(new double[]{lng, lat, alt}, LastPositionStore.load(prefs), 0.0);
    }

    @Test
    public void load_returnsNull_whenAnyKeyMissing() {
        FakePreferences prefs = new FakePreferences();
        LastPositionStore.save(prefs, 117.0, 36.6, 55.0);
        prefs.mValues.remove(LastPositionStore.KEY_ALT);

        assertNull(LastPositionStore.load(prefs));
    }

    @Test
    public void save_overwritesPreviousPosition() {
        FakePreferences prefs = new FakePreferences();
        LastPositionStore.save(prefs, 117.0, 36.6, 55.0);
        LastPositionStore.save(prefs, 121.4737, 31.2304, 10.0);

        assertArrayEquals(new double[]{121.4737, 31.2304, 10.0}, LastPositionStore.load(prefs), 0.0);
    }

    /* ============================== 路线状态持久化 ============================== */

    @Test
    public void route_isInactive_byDefault() {
        assertFalse(LastPositionStore.isRouteActive(new FakePreferences()));
    }

    @Test
    public void route_saveThenLoad_roundTripsExactPoints() {
        FakePreferences prefs = new FakePreferences();
        ArrayList<double[]> points = new ArrayList<>();
        points.add(new double[]{116.39742800000001, 39.909230000000003});
        points.add(new double[]{116.40, 39.91});
        points.add(new double[]{116.41, 39.92});

        LastPositionStore.saveRoute(prefs, points, 1, 3.6, true);

        assertTrue(LastPositionStore.isRouteActive(prefs));
        assertArrayEquals(new double[]{116.39742800000001, 39.909230000000003, 116.40, 39.91, 116.41, 39.92},
                LastPositionStore.loadRoutePoints(prefs), 0.0);
        assertEquals(1, LastPositionStore.loadRouteSeg(prefs));
        assertEquals(3.6, LastPositionStore.loadRouteSpeed(prefs), 1e-6);
    }

    @Test
    public void route_saveClearsWhenPointsEmpty() {
        FakePreferences prefs = new FakePreferences();
        LastPositionStore.saveRoute(prefs, null, 0, 1.2, true);

        assertFalse(LastPositionStore.isRouteActive(prefs));
        assertNull(LastPositionStore.loadRoutePoints(prefs));
    }

    @Test
    public void route_saveInactive_keepsPointsButFlagOff() {
        FakePreferences prefs = new FakePreferences();
        ArrayList<double[]> points = new ArrayList<>();
        points.add(new double[]{116.4, 39.9});
        points.add(new double[]{116.5, 40.0});
        LastPositionStore.saveRoute(prefs, points, 0, 1.2, false);

        assertFalse(LastPositionStore.isRouteActive(prefs));
    }

    @Test
    public void route_loadPoints_returnsNullOnCorruptData() {
        FakePreferences prefs = new FakePreferences();
        ArrayList<double[]> points = new ArrayList<>();
        points.add(new double[]{116.4, 39.9});
        points.add(new double[]{116.5, 40.0});
        LastPositionStore.saveRoute(prefs, points, 0, 1.2, true);
        // 破坏存储：奇数个逗号分隔项
        prefs.mValues.put(LastPositionStore.KEY_ROUTE_POINTS, "1,2,3");

        assertNull(LastPositionStore.loadRoutePoints(prefs));
    }

    @Test
    public void route_loadSpeed_guardsNonPositive() {
        FakePreferences prefs = new FakePreferences();
        LastPositionStore.saveRoute(prefs, null, 0, 0, false);
        prefs.mValues.put(LastPositionStore.KEY_ROUTE_SPEED, -1.0f);

        assertEquals(1.2, LastPositionStore.loadRouteSpeed(prefs), 0.0);
    }

    @Test
    public void route_loadSeg_guardsNegative() {
        FakePreferences prefs = new FakePreferences();
        prefs.mValues.put(LastPositionStore.KEY_ROUTE_SEG, -3);

        assertEquals(0, LastPositionStore.loadRouteSeg(prefs));
    }

    /** 最小内存实现：只支撑 LastPositionStore 用到的 contains/getLong/putLong */
    private static final class FakePreferences implements SharedPreferences {
        final Map<String, Object> mValues = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(mValues);
        }

        @Override
        public String getString(String key, String defValue) {
            return (String) mValues.getOrDefault(key, defValue);
        }

        @Override
        public Set<String> getStringSet(String key, Set<String> defValues) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int getInt(String key, int defValue) {
            return (Integer) mValues.getOrDefault(key, defValue);
        }

        @Override
        public long getLong(String key, long defValue) {
            return (Long) mValues.getOrDefault(key, defValue);
        }

        @Override
        public float getFloat(String key, float defValue) {
            return (Float) mValues.getOrDefault(key, defValue);
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return (Boolean) mValues.getOrDefault(key, defValue);
        }

        @Override
        public boolean contains(String key) {
            return mValues.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> mPending = new HashMap<>();

                @Override
                public Editor putString(String key, String value) {
                    mPending.put(key, value);
                    return this;
                }

                @Override
                public Editor putStringSet(String key, Set<String> values) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Editor putInt(String key, int value) {
                    mPending.put(key, value);
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    mPending.put(key, value);
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    mPending.put(key, value);
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    mPending.put(key, value);
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    mPending.remove(key);
                    mValues.remove(key);
                    return this;
                }

                @Override
                public Editor clear() {
                    mValues.clear();
                    return this;
                }

                @Override
                public boolean commit() {
                    mValues.putAll(mPending);
                    return true;
                }

                @Override
                public void apply() {
                    mValues.putAll(mPending);
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }
    }
}
