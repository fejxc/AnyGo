package com.sunyun.anygo.service;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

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

    @Test
    public void saveRoute_thenLoadRoute_roundTripsValues() {
        FakePreferences prefs = new FakePreferences();
        double[] pts = new double[]{116.397, 39.908, 116.407, 39.918, 116.417, 39.928};

        LastPositionStore.saveRoute(prefs, pts, 3.6, 1, 42.5);
        LastPositionStore.RouteState state = LastPositionStore.loadRoute(prefs);

        org.junit.Assert.assertNotNull(state);
        assertArrayEquals(pts, state.points, 1e-9);
        org.junit.Assert.assertEquals(3.6, state.speed, 1e-9);
        org.junit.Assert.assertEquals(1, state.segIndex);
        org.junit.Assert.assertEquals(42.5, state.segDone, 1e-9);
    }

    @Test
    public void clearRoute_removesRouteMode() {
        FakePreferences prefs = new FakePreferences();
        LastPositionStore.saveRoute(prefs, new double[]{116.3, 39.9, 116.4, 40.0}, 1.2, 0, 10.0);
        LastPositionStore.clearRoute(prefs);

        assertNull(LastPositionStore.loadRoute(prefs));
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
