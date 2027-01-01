package com.sunyun.anygo.joystick;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.PixelFormat;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SimpleAdapter;
import android.widget.TextView;
import android.widget.SearchView;

import androidx.preference.PreferenceManager;

import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdate;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.TextureMapView;
import com.amap.api.maps.model.BitmapDescriptorFactory;
import com.amap.api.maps.model.CameraPosition;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.services.help.Inputtips;
import com.amap.api.services.help.InputtipsQuery;
import com.amap.api.services.help.Tip;
import com.sunyun.anygo.database.DataBaseHistoryLocation;
import com.sunyun.anygo.HistoryActivity;
import com.sunyun.anygo.MainActivity;
import com.sunyun.anygo.R;
import com.sunyun.anygo.utils.GoUtils;
import com.sunyun.anygo.utils.MapUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JoyStick extends View {
    private static final int DivGo = 1000;    /* 移动的时间间隔，单位 ms */
    private static final int WINDOW_TYPE_JOYSTICK = 0;
    private static final int WINDOW_TYPE_MAP = 1;
    private static final int WINDOW_TYPE_HISTORY = 2;
    private static final int WINDOW_TYPE_COLLAPSED = 3;

    private final Context mContext;
    private WindowManager.LayoutParams mWindowParamCurrent;
    private WindowManager mWindowManager;
    private int mCurWin = WINDOW_TYPE_JOYSTICK;
    private final LayoutInflater inflater;
    private boolean isWalk;
    private ImageButton btnWalk;
    private boolean isRun;
    private ImageButton btnRun;
    private boolean isBike;
    private ImageButton btnBike;
    private RockerView mRockerView;
    private ButtonView mButtonView;
    private JoyStickClickListener mListener;

    // 移动
    private View mJoystickLayout;
    private View mCollapsedLayout;
    private GoUtils.TimeCount mTimer;
    private boolean isMove;
    private double mSpeed = 1.2;        /* 默认的速度，单位 m/s */
    private double mAltitude = 55.0;
    private double mAngle = 0;
    private double mR = 0;
    private double disLng = 0;
    private double disLat = 0;
    private final SharedPreferences sharedPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefListener = (prefs, key) -> {
        if (key == null) {
            return;
        }
        switch (key) {
            case "setting_joystick_type":
                if (mTimer != null) {
                    mTimer.cancel();
                }
                isMove = false;
                applyJoystickType();
                break;
            case "setting_walk":
                if (isWalk) {
                    mSpeed = readSpeedPref("setting_walk", R.string.setting_walk_default, 1.2);
                }
                break;
            case "setting_run":
                if (isRun) {
                    mSpeed = readSpeedPref("setting_run", R.string.setting_run_default, 3.6);
                }
                break;
            case "setting_bike":
                if (isBike) {
                    mSpeed = readSpeedPref("setting_bike", R.string.setting_bike_default, 10.0);
                }
                break;
            case "setting_altitude":
                mAltitude = readDoublePref("setting_altitude", 55.0);
                break;
            default:
                break;
        }
    };
    private static final String KEY_RAW_WGS_LNG = "KEY_RAW_WGS_LNG";
    private static final String KEY_RAW_WGS_LAT = "KEY_RAW_WGS_LAT";

    /* 历史记录悬浮窗相关 */
    private FrameLayout mHistoryLayout;
    private final List<Map<String, Object>> mAllRecord = new ArrayList<>();
    private List<Map<String, Object>> mDisplayRecord = new ArrayList<>();
    private TextView noRecordText;
    private ListView mRecordListView;
    /* 地图悬浮窗相关 */
    private FrameLayout mMapLayout;
    private TextureMapView mMapView;
    private AMap mAMap;
    private LatLng mCurMapLngLat;
    private LatLng mMarkMapLngLat;
    private Marker mCurPosMarker;      // 当前位置蓝点（复用，不随每次刷新重建）
    private Marker mMarkMarker;        // 选点标记（复用）
    private Inputtips mInputtips;
    private ListView mSearchList;
    private LinearLayout mSearchLayout;

    public JoyStick(Context context) {
        super(context);
        this.mContext = context;
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        inflater = LayoutInflater.from(mContext);
        initAll();
    }

    public JoyStick(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        this.mContext = context;
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        inflater = LayoutInflater.from(mContext);
        initAll();
    }

    public JoyStick(Context context, AttributeSet attrs) {
        super(context, attrs);
        this.mContext = context;
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        inflater = LayoutInflater.from(mContext);
        initAll();
    }

    private void initAll() {
        initWindowManager();
        mAltitude = readDoublePref("setting_altitude", 55.0);
        if (inflater != null) {
            initJoyStickView();
            initCollapsedView();
            // 悬浮地图懒加载：TextureMapView 较重，首次打开地图浮窗时才创建（见 ensureMapOverlay）
            initHistoryView();
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(mPrefListener);
    }

    public void setCurrentPosition(double lng, double lat, double alt) {
        double[] lngLat = MapUtils.wgs2gcj02(lng, lat);
        mCurMapLngLat = new LatLng(lngLat[1], lngLat[0]);
        mAltitude = alt;

        resetJoystickMap();
    }

    public void show() {
        switch (mCurWin) {
            case WINDOW_TYPE_MAP:
                ensureMapOverlay();
                removeIfAttached(mJoystickLayout, false);
                removeIfAttached(mHistoryLayout, false);
                removeIfAttached(mCollapsedLayout, false);
                if (mMapLayout.getParent() == null) {
                    resetJoystickMap();
                    mWindowManager.addView(mMapLayout, mWindowParamCurrent);
                }
                if (mMapView != null) {
                    mMapView.onResume();
                }
                break;
            case WINDOW_TYPE_HISTORY:
                if (mMapLayout != null && mMapLayout.getParent() != null) {
                    if (mMapView != null) {
                        mMapView.onPause();
                    }
                    mWindowManager.removeView(mMapLayout);
                }
                removeIfAttached(mJoystickLayout, false);
                removeIfAttached(mCollapsedLayout, false);
                fetchAllRecord();
                showHistory(mAllRecord);
                if (mHistoryLayout.getParent() == null) {
                    mWindowManager.addView(mHistoryLayout, mWindowParamCurrent);
                }
                break;
            case WINDOW_TYPE_COLLAPSED:
                if (mMapLayout != null && mMapLayout.getParent() != null) {
                    if (mMapView != null) {
                        mMapView.onPause();
                    }
                    mWindowManager.removeView(mMapLayout);
                }
                removeIfAttached(mJoystickLayout, false);
                removeIfAttached(mHistoryLayout, false);
                if (mCollapsedLayout != null && mCollapsedLayout.getParent() == null) {
                    mWindowManager.addView(mCollapsedLayout, mWindowParamCurrent);
                }
                break;
            case WINDOW_TYPE_JOYSTICK:
                if (mMapLayout != null && mMapLayout.getParent() != null) {
                    if (mMapView != null) {
                        mMapView.onPause();
                    }
                    mWindowManager.removeView(mMapLayout);
                }
                removeIfAttached(mHistoryLayout, false);
                removeIfAttached(mCollapsedLayout, false);
                if (mJoystickLayout.getParent() == null) {
                    mWindowManager.addView(mJoystickLayout, mWindowParamCurrent);
                    mJoystickLayout.post(() -> clampToScreen(mJoystickLayout));
                }
                break;
        }
    }

    /** 悬浮地图懒加载：首次切到地图浮窗时才 inflate 布局并创建 TextureMapView/AMap */
    private void ensureMapOverlay() {
        if (mMapLayout == null && inflater != null) {
            initJoyStickMapView();
        }
    }

    private void clampToScreen(View view) {
        if (view == null || view.getParent() == null || view.getWidth() <= 0) {
            return;
        }
        int screenW = mContext.getResources().getDisplayMetrics().widthPixels;
        int screenH = mContext.getResources().getDisplayMetrics().heightPixels;
        int maxX = Math.max(0, screenW - view.getWidth());
        int maxY = Math.max(0, screenH - view.getHeight());
        int clampedX = Math.max(0, Math.min(maxX, mWindowParamCurrent.x));
        int clampedY = Math.max(0, Math.min(maxY, mWindowParamCurrent.y));
        if (clampedX != mWindowParamCurrent.x || clampedY != mWindowParamCurrent.y) {
            mWindowParamCurrent.x = clampedX;
            mWindowParamCurrent.y = clampedY;
            mWindowManager.updateViewLayout(view, mWindowParamCurrent);
        }
    }

    public void hide() {
        if (mMapLayout != null && mMapLayout.getParent() != null && mMapView != null) {
            mMapView.onPause();
        }
        removeIfAttached(mMapLayout, true);
        removeIfAttached(mJoystickLayout, true);
        removeIfAttached(mHistoryLayout, true);
        removeIfAttached(mCollapsedLayout, true);
    }

    public void destroy() {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(mPrefListener);
        // 先停自动移动计时器：onFinish 会自我重启，不 cancel 会以 1Hz 永久回调并泄漏 Service 与全部悬浮窗
        if (mTimer != null) {
            mTimer.cancel();
        }
        isMove = false;

        hide();

        if (mMapView != null) {
            mMapView.onDestroy();
        }
    }

    private void removeIfAttached(View view, boolean immediate) {
        if (view != null && view.getParent() != null) {
            if (immediate) {
                mWindowManager.removeViewImmediate(view);
            } else {
                mWindowManager.removeView(view);
            }
        }
    }

    public void setListener(JoyStickClickListener mListener) {
        this.mListener = mListener;
    }

    private void initWindowManager() {
        mWindowManager = (WindowManager) mContext.getSystemService(Context.WINDOW_SERVICE);
        mWindowParamCurrent = new WindowManager.LayoutParams();
        mWindowParamCurrent.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        mWindowParamCurrent.format = PixelFormat.RGBA_8888;
        mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE      // 不添加这个将导致游戏无法启动（MIUI12）,添加之后导致键盘无法显示
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        mWindowParamCurrent.gravity = Gravity.START | Gravity.TOP;
        mWindowParamCurrent.width = WindowManager.LayoutParams.WRAP_CONTENT;
        mWindowParamCurrent.height = WindowManager.LayoutParams.WRAP_CONTENT;
        mWindowParamCurrent.x = 300;
        mWindowParamCurrent.y = 300;
    }

    @SuppressLint("InflateParams")
    private void initJoyStickView() {
        /* 移动计时器 */
        mTimer = new GoUtils.TimeCount(DivGo, DivGo);
        mTimer.setListener(new GoUtils.TimeCount.TimeCountListener() {
            @Override
            public void onTick(long millisUntilFinished) {

            }

            @Override
            public void onFinish() {
                // 注意：这里的 x y 与 圆中角度的对应问题（以 X 轴正向为 0 度）且转换为 km
                disLng = mSpeed * (double)(DivGo / 1000) * mR * Math.cos(mAngle * 2 * Math.PI / 360) / 1000;// 注意安卓中的三角函数使用的是弧度
                disLat = mSpeed * (double)(DivGo / 1000) * mR * Math.sin(mAngle * 2 * Math.PI / 360) / 1000;// 注意安卓中的三角函数使用的是弧度
                if (mListener != null) {
                    mListener.onMoveInfo(mSpeed, disLng, disLat, 90.0F - mAngle);
                }
                mTimer.start();
            }
        });
        // 获取参数区设置的速度
        try {
            mSpeed = Double.parseDouble(sharedPreferences.getString("setting_walk", getResources().getString(R.string.setting_walk_default)));
        } catch (NumberFormatException e) {  // GOOD: The exception is caught.
            mSpeed = 1.2;
        }
        mJoystickLayout = inflater.inflate(R.layout.joystick, null);

        /* 整个摇杆拖动事件处理 */
        mJoystickLayout.setOnTouchListener(new JoyStickOnTouchListener());

        /* 位置按钮点击事件处理 */
        ImageButton btnPosition = mJoystickLayout.findViewById(R.id.joystick_position);
        btnPosition.setOnClickListener(v -> {
            if (mMapLayout == null || mMapLayout.getParent() == null) {
                mCurWin = WINDOW_TYPE_MAP;
                show();
            }
        });

        /* 历史按钮点击事件处理 */
        ImageButton btnHistory = mJoystickLayout.findViewById(R.id.joystick_history);
        btnHistory.setOnClickListener(v -> {
            if (mHistoryLayout.getParent() == null) {
                mCurWin = WINDOW_TYPE_HISTORY;
                show();
            }
        });

        /* 收起成小圆球 */
        ImageButton btnCollapse = mJoystickLayout.findViewById(R.id.joystick_collapse);
        btnCollapse.setOnClickListener(v -> {
            mCurWin = WINDOW_TYPE_COLLAPSED;
            show();
        });

        /* 步行按键的点击处理 */
        btnWalk = mJoystickLayout.findViewById(R.id.joystick_walk);
        btnWalk.setOnClickListener(v -> {
            if (!isWalk) {
                btnWalk.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));
                isWalk = true;
                btnRun.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isRun = false;
                btnBike.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isBike = false;
                try {
                    mSpeed = Double.parseDouble(sharedPreferences.getString("setting_walk", getResources().getString(R.string.setting_walk_default)));
                } catch (NumberFormatException e) {  // GOOD: The exception is caught.
                    mSpeed = 1.2;
                }
            }
        });
        /* 默认为步行 */
        isWalk = true;
        btnWalk.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));
        /* 跑步按键的点击处理 */
        isRun = false;
        btnRun = mJoystickLayout.findViewById(R.id.joystick_run);
        btnRun.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
        btnRun.setOnClickListener(v -> {
            if (!isRun) {
                btnRun.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));
                isRun = true;
                btnWalk.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isWalk = false;
                btnBike.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isBike = false;
                try {
                    mSpeed = Double.parseDouble(sharedPreferences.getString("setting_run", getResources().getString(R.string.setting_run_default)));
                } catch (NumberFormatException e) {  // GOOD: The exception is caught.
                    mSpeed = 3.6;
                }
            }
        });
        /* 自行车按键的点击处理 */
        isBike = false;
        btnBike = mJoystickLayout.findViewById(R.id.joystick_bike);
        btnBike.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
        btnBike.setOnClickListener(v -> {
            if (!isBike) {
                btnBike.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));
                isBike = true;
                btnWalk.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isWalk = false;
                btnRun.setColorFilter(getResources().getColor(R.color.icon_normal, mContext.getTheme()));
                isRun = false;
                try {
                    mSpeed = Double.parseDouble(sharedPreferences.getString("setting_bike", getResources().getString(R.string.setting_bike_default)));
                } catch (NumberFormatException e) {  // GOOD: The exception is caught.
                    mSpeed = 10.0;
                }
            }
        });
        /* 方向键点击处理 */
        mRockerView = mJoystickLayout.findViewById(R.id.joystick_rocker);
        mRockerView.setListener(this::processDirection);

        /* 方向键点击处理 */
        mButtonView = mJoystickLayout.findViewById(R.id.joystick_button);
        mButtonView.setListener(this::processDirection);

        applyJoystickType();
    }

    private void applyJoystickType() {
        if (mRockerView == null || mButtonView == null) {
            return;
        }
        if ("0".equals(sharedPreferences.getString("setting_joystick_type", "0"))) {
            mRockerView.setVisibility(VISIBLE);
            mButtonView.setVisibility(GONE);
        } else {
            mRockerView.setVisibility(GONE);
            mButtonView.setVisibility(VISIBLE);
        }
    }

    private double readSpeedPref(String key, int defaultResId, double fallback) {
        try {
            String v = sharedPreferences.getString(key, getResources().getString(defaultResId));
            return v == null ? fallback : Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private double readDoublePref(String key, double fallback) {
        try {
            String v = sharedPreferences.getString(key, String.valueOf(fallback));
            return v == null ? fallback : Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void initCollapsedView() {
        mCollapsedLayout = inflater.inflate(R.layout.joystick_collapsed, null);
        mCollapsedLayout.setOnTouchListener(new JoyStickOnTouchListener(true));
        mCollapsedLayout.setOnClickListener(v -> {
            mCurWin = WINDOW_TYPE_JOYSTICK;
            show();
        });
    }

    private void processDirection(boolean auto, double angle, double r) {
        if (r <= 0) {
            mTimer.cancel();
            isMove = false;
        } else {
            mAngle = angle;
            mR = r;
            if (auto) {
                if (!isMove) {
                    mTimer.start();
                    isMove = true;
                }
            } else {
                mTimer.cancel();
                isMove = false;
                // 注意：这里的 x y 与 圆中角度的对应问题（以 X 轴正向为 0 度）且转换为 km
                disLng = mSpeed * (double)(DivGo / 1000) * mR * Math.cos(mAngle * 2 * Math.PI / 360) / 1000;// 注意安卓中的三角函数使用的是弧度
                disLat = mSpeed * (double)(DivGo / 1000) * mR * Math.sin(mAngle * 2 * Math.PI / 360) / 1000;// 注意安卓中的三角函数使用的是弧度
                if (mListener != null) {
                    mListener.onMoveInfo(mSpeed, disLng, disLat, 90.0F - mAngle);
                }
            }
        }
    }

    private class JoyStickOnTouchListener implements OnTouchListener {
        private final boolean mExpandOnClick;
        private int x;
        private int y;
        private int startX;
        private int startY;

        JoyStickOnTouchListener() {
            this(false);
        }

        JoyStickOnTouchListener(boolean expandOnClick) {
            this.mExpandOnClick = expandOnClick;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    x = (int) event.getRawX();
                    y = (int) event.getRawY();
                    startX = x;
                    startY = y;
                    break;
                case MotionEvent.ACTION_MOVE:
                    int nowX = (int) event.getRawX();
                    int nowY = (int) event.getRawY();
                    int movedX = nowX - x;
                    int movedY = nowY - y;
                    x = nowX;
                    y = nowY;

                    int screenW = mContext.getResources().getDisplayMetrics().widthPixels;
                    int screenH = mContext.getResources().getDisplayMetrics().heightPixels;
                    int maxX = Math.max(0, screenW - view.getWidth());
                    int maxY = Math.max(0, screenH - view.getHeight());
                    mWindowParamCurrent.x = Math.max(0, Math.min(maxX, mWindowParamCurrent.x + movedX));
                    mWindowParamCurrent.y = Math.max(0, Math.min(maxY, mWindowParamCurrent.y + movedY));
                    mWindowManager.updateViewLayout(view, mWindowParamCurrent);
                    break;
                case MotionEvent.ACTION_UP:
                    float slop = 6f * mContext.getResources().getDisplayMetrics().density;
                    if (mExpandOnClick && Math.hypot(event.getRawX() - startX, event.getRawY() - startY) <= slop) {
                        view.performClick();
                        return true;
                    }
                    if (!mExpandOnClick) {
                        view.performClick();
                    }
                    break;
                default:
                    break;
            }
            return mExpandOnClick;
        }
    }

    public interface JoyStickClickListener {
        void onMoveInfo(double speed, double disLng, double disLat, double angle);
        void onPositionInfo(double lng, double lat, double alt);
    }


    @SuppressLint({"InflateParams", "ClickableViewAccessibility"})
    private void initJoyStickMapView() {
        mMapLayout = (FrameLayout)inflater.inflate(R.layout.joystick_map, null);
        mMapLayout.setOnTouchListener(new JoyStickOnTouchListener());

        mSearchList = mMapLayout.findViewById(R.id.map_search_list_view);
        mSearchLayout = mMapLayout.findViewById(R.id.map_search_linear);
        mSearchList.setOnItemClickListener((parent, view, position, id) -> {
            mSearchLayout.setVisibility(View.GONE);

            String lng = ((TextView) view.findViewById(R.id.poi_longitude)).getText().toString();
            String lat = ((TextView) view.findViewById(R.id.poi_latitude)).getText().toString();
            markJoystickMap(new LatLng(Double.parseDouble(lat), Double.parseDouble(lng)));
        });

        TextView tips = mMapLayout.findViewById(R.id.joystick_map_tips);
        SearchView mSearchView = mMapLayout.findViewById(R.id.joystick_map_searchView);
        mSearchView.setOnSearchClickListener(v -> {
            tips.setVisibility(GONE);

            // 特殊处理：这里让搜索框获取焦点，以显示输入法
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);
        });
        mSearchView.setOnCloseListener(() -> {
            tips.setVisibility(VISIBLE);
            mSearchLayout.setVisibility(GONE);

            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);

            return false;       /* 这里必须返回false，否则需要自行处理搜索框的折叠 */
        });
        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (newText != null && newText.length() > 0) {
                    requestSearchSuggestion(newText);
                } else {
                    mSearchLayout.setVisibility(GONE);
                }

                return true;
            }
        });

        ImageButton btnGo = mMapLayout.findViewById(R.id.btnGo);
        btnGo.setOnClickListener(v -> {
            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);

            tips.setVisibility(VISIBLE);
            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();

            if (mMarkMapLngLat == null) {
                GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_error_location));
            } else {
                if (!mMarkMapLngLat.equals(mCurMapLngLat)) {
                    mCurMapLngLat = mMarkMapLngLat;
                    mMarkMapLngLat = null;

                    double[] lngLat = MapUtils.gcj2wgs(mCurMapLngLat.longitude, mCurMapLngLat.latitude);
                    if (mListener != null) {
                        mListener.onPositionInfo(lngLat[0], lngLat[1], mAltitude);
                    }

                    resetJoystickMap();

                    GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_location_ok));
                }
            }
        });
        btnGo.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));

        ImageButton btnClose = mMapLayout.findViewById(R.id.map_close);
        btnClose.setOnClickListener(v -> {
            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

            tips.setVisibility(VISIBLE);
            mSearchLayout.setVisibility(GONE);
            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();

            mCurWin = WINDOW_TYPE_JOYSTICK;
            show();
        });

        ImageButton btnBack = mMapLayout.findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> resetJoystickMap());
        btnBack.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));

        initJoystickMap();
    }

    private void initJoystickMap() {
        mMapView = mMapLayout.findViewById(R.id.map_joystick);
        mMapView.onCreate(null);    // 悬浮窗无 Activity 生命周期，手动补 onCreate
        mAMap = mMapView.getMap();
        mAMap.setMapType(AMap.MAP_TYPE_NORMAL);
        mAMap.getUiSettings().setZoomControlsEnabled(false);

        mAMap.setOnMapClickListener(this::markJoystickMap);

        mAMap.setOnMapLongClickListener(this::markJoystickMap);
    }

    // 将当前模拟位置显示为蓝色点标记并移动视野（复用蓝点 Marker，避免每次 clear + 重建位图描述符）
    private void resetJoystickMap() {
        if (mAMap == null || mCurMapLngLat == null) {
            return;
        }

        if (mCurPosMarker == null) {
            mCurPosMarker = mAMap.addMarker(new MarkerOptions().position(mCurMapLngLat)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE)));
        } else {
            mCurPosMarker.setPosition(mCurMapLngLat);
        }
        mCurPosMarker.setVisible(true);
        if (mMarkMarker != null) {
            mMarkMarker.setVisible(false);      // 等价原 clear()：回到当前位置视图时隐藏选点标记
        }

        CameraUpdate update = CameraUpdateFactory.newCameraPosition(new CameraPosition(mCurMapLngLat, 18.0f, 0, 0));
        mAMap.moveCamera(update);
    }

    private void markJoystickMap(LatLng latLng) {
        mMarkMapLngLat = latLng;

        if (mMarkMarker == null) {
            mMarkMarker = mAMap.addMarker(new MarkerOptions().position(latLng).icon(MainActivity.getMapIndicator()));
        } else {
            mMarkMarker.setPosition(latLng);
        }
        mMarkMarker.setVisible(true);
        if (mCurPosMarker != null) {
            mCurPosMarker.setVisible(false);    // 等价原 clear()：选点期间只显示选点标记
        }

        CameraUpdate update = CameraUpdateFactory.newCameraPosition(new CameraPosition(latLng, 18.0f, 0, 0));
        mAMap.moveCamera(update);
    }

    // 高德输入提示搜索
    private void requestSearchSuggestion(String keyword) {
        try {
            InputtipsQuery query = new InputtipsQuery(keyword, MainActivity.mCurrentCity == null ? "" : MainActivity.mCurrentCity);
            query.setCityLimit(false);      // 不严格限定当前城市
            mInputtips = new Inputtips(mContext.getApplicationContext(), query);
            android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            mInputtips.setInputtipsListener((tips, rCode) -> mainHandler.post(() -> {
                if (rCode == 1000 && tips != null && !tips.isEmpty()) {
                    List<Map<String, Object>> data = new ArrayList<>();

                    for (Tip tip : tips) {
                        if (tip.getPoint() == null) {
                            continue;
                        }

                        Map<String, Object> poiItem = new HashMap<>();
                        poiItem.put(MainActivity.POI_NAME, tip.getName());
                        poiItem.put(MainActivity.POI_ADDRESS, tip.getDistrict());
                        poiItem.put(MainActivity.POI_LONGITUDE, "" + tip.getPoint().getLongitude());
                        poiItem.put(MainActivity.POI_LATITUDE, "" + tip.getPoint().getLatitude());
                        data.add(poiItem);
                    }

                    SimpleAdapter simAdapt = new SimpleAdapter(
                            mContext,
                            data,
                            R.layout.search_poi_item,
                            new String[] {MainActivity.POI_NAME, MainActivity.POI_ADDRESS, MainActivity.POI_LONGITUDE, MainActivity.POI_LATITUDE}, // 与下面数组元素要一一对应
                            new int[] {R.id.poi_name, R.id.poi_address, R.id.poi_longitude, R.id.poi_latitude});
                    mSearchList.setAdapter(simAdapt);
                    mSearchLayout.setVisibility(View.VISIBLE);
                } else if (rCode != 1000) {
                    GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_error_search));
                }
            }));
            mInputtips.requestInputtipsAsyn();
        } catch (Exception e) {
            GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_error_search));
            e.printStackTrace();
        }
    }


    @SuppressLint({"InflateParams", "ClickableViewAccessibility"})
    private void initHistoryView() {
        mHistoryLayout = (FrameLayout)inflater.inflate(R.layout.joystick_history, null);
        mHistoryLayout.setOnTouchListener(new JoyStickOnTouchListener());

        TextView tips = mHistoryLayout.findViewById(R.id.joystick_his_tips);
        SearchView mSearchView = mHistoryLayout.findViewById(R.id.joystick_his_searchView);
        mSearchView.setOnSearchClickListener(v -> {
            tips.setVisibility(GONE);

            // 特殊处理：这里让搜索框获取焦点，以显示输入法
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);
        });
        mSearchView.setOnCloseListener(() -> {
            tips.setVisibility(VISIBLE);

            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);

            return false;       /* 这里必须返回false，否则需要自行处理搜索框的折叠 */
        });
        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {// 当点击搜索按钮时触发该方法
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {// 当搜索内容改变时触发该方法
                if (TextUtils.isEmpty(newText)) {
                    showHistory(mAllRecord);
                } else {
                    String q = newText.trim().toLowerCase(java.util.Locale.ROOT);
                    List<Map<String, Object>> searchRet = new ArrayList<>();
                    for (Map<String, Object> item : mAllRecord) {
                        String loc = String.valueOf(item.get(HistoryActivity.KEY_LOCATION)).toLowerCase(java.util.Locale.ROOT);
                        String time = String.valueOf(item.get(HistoryActivity.KEY_TIME)).toLowerCase(java.util.Locale.ROOT);
                        String wgs = String.valueOf(item.get(HistoryActivity.KEY_LNG_LAT_WGS)).toLowerCase(java.util.Locale.ROOT);
                        String gcj = String.valueOf(item.get(HistoryActivity.KEY_LNG_LAT_CUSTOM)).toLowerCase(java.util.Locale.ROOT);
                        if (loc.contains(q) || time.contains(q) || wgs.contains(q) || gcj.contains(q)) {
                            searchRet.add(item);
                        }
                    }

                    if (!searchRet.isEmpty()) {
                        showHistory(searchRet);
                    } else {
                        GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_search_null));
                        showHistory(mAllRecord);
                    }
                }

                return false;
            }
        });

        noRecordText = mHistoryLayout.findViewById(R.id.joystick_his_record_no_textview);
        mRecordListView = mHistoryLayout.findViewById(R.id.joystick_his_record_list_view);
        mRecordListView.setOnItemClickListener((adapterView, view, i, l) -> {
            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);

            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();
            tips.setVisibility(VISIBLE);

            if (i < 0 || i >= mDisplayRecord.size()) {
                return;
            }
            Map<String, Object> row = mDisplayRecord.get(i);
            Object lngObj = row.get(KEY_RAW_WGS_LNG);
            Object latObj = row.get(KEY_RAW_WGS_LAT);
            if (!(lngObj instanceof Double) || !(latObj instanceof Double)) {
                return;
            }
            double wgsLng = (Double) lngObj;
            double wgsLat = (Double) latObj;
            if (mListener != null) {
                mListener.onPositionInfo(wgsLng, wgsLat, mAltitude);
            }

            double[] gcjFromWgs = MapUtils.wgs2gcj02(wgsLng, wgsLat);
            mCurMapLngLat = new LatLng(gcjFromWgs[1], gcjFromWgs[0]);
            resetJoystickMap();

            GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_location_ok));
        });

        ImageButton btnClose = mHistoryLayout.findViewById(R.id.joystick_his_close);
        btnClose.setOnClickListener(v -> {
            // 关闭时清除焦点
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();
            tips.setVisibility(VISIBLE);

            mCurWin = WINDOW_TYPE_JOYSTICK;
            show();
        });
    }

    private void fetchAllRecord() {
        mAllRecord.clear();
        SQLiteDatabase mHistoryLocationDB = null;

        try {
            DataBaseHistoryLocation hisLocDBHelper = new DataBaseHistoryLocation(mContext.getApplicationContext());
            mHistoryLocationDB = hisLocDBHelper.getReadableDatabase();

            try (Cursor cursor = mHistoryLocationDB.query(DataBaseHistoryLocation.TABLE_NAME, null,
                    DataBaseHistoryLocation.DB_COLUMN_ID + " > ?", new String[] {"0"},
                    null, null, DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP + " DESC", null)) {

                while (cursor.moveToNext()) {
                    Map<String, Object> item = new HashMap<>();
                    int ID = cursor.getInt(0);
                    String Location = cursor.getString(1);
                    String Longitude = cursor.getString(2);
                    String Latitude = cursor.getString(3);
                    long TimeStamp = cursor.getInt(4);
                    double rawWgsLng = Double.parseDouble(Longitude);
                    double rawWgsLat = Double.parseDouble(Latitude);
                    // WGS-84 列（第 2/3 列）新旧数据均正确；地图显示坐标由其转 GCJ-02 得出
                    double[] gcjFetched = MapUtils.wgs2gcj02(rawWgsLng, rawWgsLat);
                    BigDecimal bigDecimalLongitude = BigDecimal.valueOf(rawWgsLng);
                    BigDecimal bigDecimalLatitude = BigDecimal.valueOf(rawWgsLat);
                    BigDecimal bigDecimalGcjLongitude = BigDecimal.valueOf(gcjFetched[0]);
                    BigDecimal bigDecimalGcjLatitude = BigDecimal.valueOf(gcjFetched[1]);
                    double doubleLongitude = bigDecimalLongitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                    double doubleLatitude = bigDecimalLatitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                    double doubleGcjLongitude = bigDecimalGcjLongitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                    double doubleGcjLatitude = bigDecimalGcjLatitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                    item.put(HistoryActivity.KEY_ID, Integer.toString(ID));
                    item.put(HistoryActivity.KEY_LOCATION, Location);
                    item.put(HistoryActivity.KEY_TIME, GoUtils.timeStamp2Date(Long.toString(TimeStamp)));
                    item.put(HistoryActivity.KEY_LNG_LAT_WGS, "[经度:" + doubleLongitude + " 纬度:" + doubleLatitude + "]");
                    item.put(HistoryActivity.KEY_LNG_LAT_CUSTOM, "[经度:" + doubleGcjLongitude + " 纬度:" + doubleGcjLatitude + "]");
                    item.put(KEY_RAW_WGS_LNG, rawWgsLng);
                    item.put(KEY_RAW_WGS_LAT, rawWgsLat);
                    mAllRecord.add(item);
                }
            }
        } catch (Exception e) {
            Log.e("JOYSTICK", "ERROR - fetchAllRecord", e);
        } finally {
            if (mHistoryLocationDB != null) {
                mHistoryLocationDB.close();
            }
        }
    }

    private void showHistory(List<Map<String, Object>> list) {
        mDisplayRecord = new ArrayList<>(list);
        if (mDisplayRecord.isEmpty()) {
            mRecordListView.setVisibility(View.GONE);
            noRecordText.setVisibility(View.VISIBLE);
        } else {
            noRecordText.setVisibility(View.GONE);
            mRecordListView.setVisibility(View.VISIBLE);

            try {
                SimpleAdapter simAdapt = new SimpleAdapter(
                        mContext,
                        mDisplayRecord,
                        R.layout.history_item,
                        new String[]{HistoryActivity.KEY_ID, HistoryActivity.KEY_LOCATION, HistoryActivity.KEY_TIME, HistoryActivity.KEY_LNG_LAT_WGS, HistoryActivity.KEY_LNG_LAT_CUSTOM}, // 与下面数组元素要一一对应
                        new int[]{R.id.LocationID, R.id.LocationText, R.id.TimeText, R.id.WGSLatLngText, R.id.BDLatLngText});
                mRecordListView.setAdapter(simAdapt);
            } catch (Exception e) {
                Log.e("JOYSTICK", "ERROR - showHistory");
            }
        }
    }
}
