package com.sunyun.anygo.service;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Message;
import android.os.Process;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.elvishew.xlog.XLog;

import java.util.ArrayList;
import com.sunyun.anygo.MainActivity;
import com.sunyun.anygo.R;
import com.sunyun.anygo.joystick.JoyStick;

public class ServiceGo extends Service {
    /* FUSED_PROVIDER 系统常量 API 31 起才有；字符串形式在低版本同样安全（查不到 Provider 时走降级逻辑） */
    private static final String FUSED_PROVIDER_NAME = "fused";
    // 定位相关变量
    public static final double DEFAULT_LAT = 36.667662;
    public static final double DEFAULT_LNG = 117.027707;
    public static final double DEFAULT_ALT = 55.0D;

    /* 进程内静态状态：Activity 被回收重建后据此恢复"模拟中"UI（ServiceGo 与 App 同进程，静态标记可靠） */
    public static volatile boolean sRunning = false;
    public static double sCurLng = DEFAULT_LNG;
    public static double sCurLat = DEFAULT_LAT;
    public static double sCurAlt = DEFAULT_ALT;
    private static OnMockStatusListener sStatusListener;
    private static boolean sFusedChecked = false;    // 当前机型是否已探测过 fused Provider
    private static boolean sFusedAvailable = true;   // fused Provider 是否可用

    /** 模拟位置状态回调（约 1s 一次，子线程回调，消费方自行切主线程） */
    public interface OnMockStatusListener {
        void onMockPosition(double lng, double lat, double alt);
        default void onMockStopped() {}
    }

    public static void setStatusListener(OnMockStatusListener l) {
        sStatusListener = l;
    }

    public static boolean isRunning() {
        return sRunning;
    }
    public static final float DEFAULT_BEA = 0.0F;
    private double mCurLat = DEFAULT_LAT;
    private double mCurLng = DEFAULT_LNG;
    private double mCurAlt = DEFAULT_ALT;
    private float mCurBea = DEFAULT_BEA;
    private double mSpeed = 1.2;        /* 默认的速度，单位 m/s */
    /* 模拟数据合理性：摇杆位移平滑步进 + 速度按实际位移计算 + 精度/卫星数随机化 */
    private final java.util.Random mRandom = new java.util.Random();
    private double mVelLngPerSec = 0;   // 摇杆速度：经度 度/秒
    private double mVelLatPerSec = 0;   // 摇杆速度：纬度 度/秒
    private long mMoveRemainMs = 0;     // 本轮摇杆位移的剩余时长（按真实时间差推进，不依赖固定 tick 周期）
    private double mPrevLng = 0;        // 上一次注入的位置（用于计算实际位移）
    private double mPrevLat = 0;
    private boolean mJumpFlag = true;   // 初始化/传送跳变后，首个 tick 速度置 0
    private float mCurSpeed = 0f;       // 当前 tick 注入的速度
    private long mLastTickMs = 0L;      // 上次推进位置的时间戳（elapsedRealtime）
    /* 注入节拍：静止 1Hz、移动 4Hz；NETWORK 粗定位 5s 或位移 ≥10m 一次；位置落盘 60s 一次 */
    private static final long TICK_STATIONARY_MS = 1000L;
    private static final long TICK_MOVING_MS = 250L;
    private static final long NETWORK_INJECT_INTERVAL_MS = 5000L;
    private static final double NETWORK_INJECT_MIN_MOVE_M = 10.0;
    private static final long PERSIST_INTERVAL_MS = 60_000L;
    private static final int UI_NOTIFY_INTERVAL_MS = 1000;
    private long mLastNetInjectMs = 0L;
    private double mLastNetLng = 0;
    private double mLastNetLat = 0;
    private long mLastUiNotifyMs = 0L;
    private long mLastPersistMs = 0L;
    /* tick 链代号：重新调度时递增，旧链消息在 handleMessage 中作废，避免主线程/Handler 线程并发产生双链 */
    private int mTickGen = 0;
    /* 最近一次落盘内容：静止未动时跳过重复写入 */
    private double mSavedLng = Double.NaN;
    private double mSavedLat = Double.NaN;
    private double mSavedAlt = Double.NaN;
    private boolean mSavedRoute = false;
    /* 注入失败日志只记一次，避免异常场景每 tick 写日志/闪存 */
    private boolean mGpsErrorLogged = false;
    private boolean mNetErrorLogged = false;
    private boolean mFusedErrorLogged = false;
    private static final int HANDLER_MSG_ID = 0;
    private static final String SERVICE_GO_HANDLER_NAME = "ServiceGoLocation";
    private LocationManager mLocManager;
    private HandlerThread mLocHandlerThread;
    private Handler mLocHandler;
    private boolean isStop = false;
    private boolean mProviderReady = false;
    // 通知栏消息
    /* 路线模拟 */
    public static final String EXTRA_ROUTE = "route_mode";
    public static final String EXTRA_ROUTE_POINTS = "route_points";   // double[] {lng,lat,...} WGS-84
    public static final String EXTRA_ROUTE_SPEED = "route_speed";     // m/s

    private boolean mRouteMode = false;
    private ArrayList<double[]> mRoutePts = new ArrayList<>();        // WGS-84 {lng, lat}
    private int mRouteSeg = 0;          // 当前航段索引（p[i] -> p[i+1]）
    private double mSegDone = 0;        // 当前航段已走米数
    private double mRouteSpeed = 1.2;
    private boolean mRouteDone = false; // 非环回模式走完后的停住状态
    private double[] mRouteFlatPts = null; // 缓存扁平航点数组供持久化恢复

    private static final int SERVICE_GO_NOTE_ID = 1;
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW = "ShowJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE = "HideJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_STOP = "StopMock";
    private static final String SERVICE_GO_NOTE_CHANNEL_ID = "SERVICE_GO_NOTE";
    private static final String SERVICE_GO_NOTE_CHANNEL_NAME = "SERVICE_GO_NOTE";
    private NoteActionReceiver mActReceiver;
    // 摇杆相关
    private JoyStick mJoyStick;

    private final ServiceGoBinder mBinder = new ServiceGoBinder();

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        mLocManager = (LocationManager) this.getSystemService(Context.LOCATION_SERVICE);

        removeTestProviderNetwork();
        addTestProviderNetwork();

        removeTestProviderGPS();
        mProviderReady = addTestProviderGPS();

        // 融合定位 Provider（国产 ROM 与微信/Keep 等常用），部分机型不存在该 Provider，失败忽略
        removeTestProviderFused();
        addTestProviderFused();

        initNotification();

        if (!mProviderReady) {
            sRunning = false;
            stopSelf();
            return;
        }

        sRunning = true;
        sCurLng = mCurLng;
        sCurLat = mCurLat;
        sCurAlt = mCurAlt;

        initGoLocation();

        initJoyStick();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!mProviderReady) {
            stopSelf();
            return START_NOT_STICKY;
        }
        // START_STICKY：进程被杀后系统以 null Intent 重启服务。进程内存已丢失，
        // 从持久化记录恢复被杀前的位置（无记录才落到默认点），避免用户被静默传到默认位置
        if (intent != null) {
            mCurLng = intent.getDoubleExtra(MainActivity.LNG_MSG_ID, DEFAULT_LNG);
            mCurLat = intent.getDoubleExtra(MainActivity.LAT_MSG_ID, DEFAULT_LAT);
            mCurAlt = intent.getDoubleExtra(MainActivity.ALT_MSG_ID, DEFAULT_ALT);
            mJumpFlag = true;
            mMoveRemainMs = 0;
            mRouteMode = false;
            mRouteFlatPts = null;

            // 路线模式：注入航点序列，沿路线连续移动
            if (intent.getBooleanExtra(EXTRA_ROUTE, false)) {
                double[] pts = intent.getDoubleArrayExtra(EXTRA_ROUTE_POINTS);
                if (pts != null && pts.length >= 4) {
                    mRoutePts.clear();
                    for (int i = 0; i + 1 < pts.length; i += 2) {
                        mRoutePts.add(new double[]{pts[i], pts[i + 1]});
                    }
                    mRouteFlatPts = pts;
                    mRouteSpeed = intent.getDoubleExtra(EXTRA_ROUTE_SPEED, 1.2);
                    mRouteMode = true;
                    mRouteSeg = 0;
                    mSegDone = 0;
                    mRouteDone = false;
                    // 起点 = 第一个航点
                    mCurLng = mRoutePts.get(0)[0];
                    mCurLat = mRoutePts.get(0)[1];
                    mJumpFlag = true;
                }
            }
        } else {
            SharedPreferences prefs = getSharedPreferences(LastPositionStore.PREFS_NAME, MODE_PRIVATE);
            LastPositionStore.RouteState routeState = LastPositionStore.loadRoute(prefs);
            if (routeState != null) {
                mRoutePts.clear();
                for (int i = 0; i + 1 < routeState.points.length; i += 2) {
                    mRoutePts.add(new double[]{routeState.points[i], routeState.points[i + 1]});
                }
                mRouteFlatPts = routeState.points;
                mRouteSpeed = routeState.speed;
                mRouteSeg = routeState.segIndex;
                mSegDone = routeState.segDone;
                mRouteMode = true;
                mRouteDone = false;
            }
            double[] last = LastPositionStore.load(prefs);
            if (last != null) {
                mCurLng = last[0];
                mCurLat = last[1];
                mCurAlt = last[2];
            } else if (mRouteMode && !mRoutePts.isEmpty()) {
                mCurLng = mRoutePts.get(0)[0];
                mCurLat = mRoutePts.get(0)[1];
            }
            mJumpFlag = true;
            mMoveRemainMs = 0;
        }
        sCurLng = mCurLng;
        sCurLat = mCurLat;
        sCurAlt = mCurAlt;

        // 传送/重启后的首个 tick：立即注入一次 NETWORK、立即刷新界面状态
        mLastNetInjectMs = 0L;
        mLastUiNotifyMs = 0L;

        if (mJoyStick != null) {
            mJoyStick.setCurrentPosition(mCurLng, mCurLat, mCurAlt);
        }
        persistLastPosition();

        return START_STICKY;
    }

    /** 把当前模拟位置及路线状态落盘（apply 异步写），供 START_STICKY 重启时恢复；内容未变则跳过写入 */
    private void persistLastPosition() {
        boolean route = mRouteMode && mRouteFlatPts != null;
        if (!route && !mSavedRoute
                && mSavedLng == mCurLng && mSavedLat == mCurLat && mSavedAlt == mCurAlt) {
            mLastPersistMs = SystemClock.elapsedRealtime();   // 静止未动：只续期，不重复写闪存
            return;
        }
        SharedPreferences prefs = getSharedPreferences(LastPositionStore.PREFS_NAME, MODE_PRIVATE);
        LastPositionStore.save(prefs, mCurLng, mCurLat, mCurAlt);
        if (route) {
            LastPositionStore.saveRoute(prefs, mRouteFlatPts, mRouteSpeed, mRouteSeg, mSegDone);
        } else {
            LastPositionStore.clearRoute(prefs);
        }
        mSavedLng = mCurLng;
        mSavedLat = mCurLat;
        mSavedAlt = mCurAlt;
        mSavedRoute = route;
        mLastPersistMs = SystemClock.elapsedRealtime();
    }

    @Override
    public void onDestroy() {
        // 退出前把最终位置落盘（正常运行时已降频到 60s 一次，避免丢失最后一段位移）
        if (sRunning) {
            persistLastPosition();
        }
        isStop = true;
        if (mLocHandler != null) {
            mLocHandler.removeMessages(HANDLER_MSG_ID);
        }
        if (mLocHandlerThread != null) {
            mLocHandlerThread.quitSafely();
        }

        if (mJoyStick != null) {
            mJoyStick.destroy();
        }

        removeTestProviderNetwork();
        removeTestProviderGPS();
        removeTestProviderFused();

        sRunning = false;
        OnMockStatusListener l = sStatusListener;
        sStatusListener = null;
        if (l != null) {
            l.onMockStopped();
        }

        if (mActReceiver != null) {
            try {
                unregisterReceiver(mActReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mActReceiver = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);

        super.onDestroy();
    }

    private void initNotification() {
        mActReceiver = new NoteActionReceiver();
        IntentFilter filter = new IntentFilter();
        filter.addAction(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW);
        filter.addAction(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE);
        filter.addAction(SERVICE_GO_NOTE_ACTION_STOP);
        registerReceiver(mActReceiver, filter);

        NotificationChannel mChannel = new NotificationChannel(SERVICE_GO_NOTE_CHANNEL_ID, SERVICE_GO_NOTE_CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT);
        NotificationManager notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        if (notificationManager != null) {
            notificationManager.createNotificationChannel(mChannel);
        }

        //准备intent
        Intent clickIntent = new Intent(this, MainActivity.class);
        PendingIntent clickPI = PendingIntent.getActivity(this, 1, clickIntent, PendingIntent.FLAG_IMMUTABLE);
        Intent showIntent = new Intent(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW);
        PendingIntent showPendingPI = PendingIntent.getBroadcast(this, 0, showIntent, PendingIntent.FLAG_IMMUTABLE);
        Intent hideIntent = new Intent(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE);
        PendingIntent hidePendingPI = PendingIntent.getBroadcast(this, 3, hideIntent, PendingIntent.FLAG_IMMUTABLE);
        Intent stopIntent = new Intent(SERVICE_GO_NOTE_ACTION_STOP);
        PendingIntent stopPendingPI = PendingIntent.getBroadcast(this, 2, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, SERVICE_GO_NOTE_CHANNEL_ID)
                .setChannelId(SERVICE_GO_NOTE_CHANNEL_ID)
                .setContentTitle(getResources().getString(R.string.app_name))
                .setContentText(getResources().getString(R.string.app_service_tips))
                .setContentIntent(clickPI)
                .addAction(new NotificationCompat.Action(null, getResources().getString(R.string.note_show), showPendingPI))
                .addAction(new NotificationCompat.Action(null, getResources().getString(R.string.note_hide), hidePendingPI))
                .addAction(new NotificationCompat.Action(null, getResources().getString(R.string.note_stop), stopPendingPI))
                .setSmallIcon(R.drawable.ic_notification_pin)
                .build();

        startForeground(SERVICE_GO_NOTE_ID, notification);
    }

    private void initJoyStick() {
        mJoyStick = new JoyStick(this);
        mJoyStick.setListener(new JoyStick.JoyStickClickListener() {
            @Override
            public void onMoveInfo(double speed, double disLng, double disLat, double angle) {
                if (mRouteMode) {
                    return;     // 路线模式下忽略摇杆
                }
                mSpeed = speed;
                // 根据当前的经纬度和距离，计算下一个经纬度
                // Latitude: 1 deg = 110.574 km // 纬度的每度的距离大约为 110.574km
                // Longitude: 1 deg = 111.320*cos(latitude) km  // 经度的每度的距离从0km到111km不等
                // 具体见：http://wp.mlab.tw/?p=2200
                // 1s 位移换算为“度/秒”，由 tick 按真实时间差推进（不再假定固定 100ms 步进，注入可降到 4Hz）
                mVelLngPerSec = disLng / (111.320 * Math.cos(Math.abs(mCurLat) * Math.PI / 180));
                mVelLatPerSec = disLat / 110.574;
                mMoveRemainMs = 1000L;
                mCurBea = (float) angle;
                // 立即切到移动节拍，避免静止 1s 的长间隔吞掉起步位移
                mLastTickMs = SystemClock.elapsedRealtime();
                requestTickNow();
            }

            @Override
            public void onPositionInfo(double lng, double lat, double alt) {
                mCurLng = lng;
                mCurLat = lat;
                mCurAlt = alt;
            }
        });
        mJoyStick.show();
    }

    private void initGoLocation() {
        // 创建 HandlerThread 实例，第一个参数是线程的名字
        mLocHandlerThread = new HandlerThread(SERVICE_GO_HANDLER_NAME, Process.THREAD_PRIORITY_FOREGROUND);
        // 启动 HandlerThread 线程
        mLocHandlerThread.start();
        // Handler 对象与 HandlerThread 的 Looper 对象的绑定
        mLocHandler = new Handler(mLocHandlerThread.getLooper()) {
            // 这里的Handler对象可以看作是绑定在HandlerThread子线程中，所以handlerMessage里的操作是在子线程中运行的
            @Override
            public void handleMessage(@NonNull Message msg) {
                final int gen = msg.arg1;
                if (isStop || gen != mTickGen) {
                    return;         // 已被重新调度的旧链消息，直接丢弃
                }

                long now = SystemClock.elapsedRealtime();
                long elapsedMs = mLastTickMs == 0L ? TICK_STATIONARY_MS : Math.max(1L, now - mLastTickMs);
                mLastTickMs = now;

                // 内部状态按真实时间差推进（路线插值 / 摇杆位移），与注入节拍解耦
                long advanceMs = Math.min(elapsedMs, 1000L);
                if (mRouteMode && !mRouteDone) {
                    advanceRoute(advanceMs);
                } else if (mMoveRemainMs > 0) {
                    long use = Math.min(advanceMs, mMoveRemainMs);
                    mCurLng += mVelLngPerSec * use / 1000.0;
                    mCurLat += mVelLatPerSec * use / 1000.0;
                    mMoveRemainMs -= use;
                }

                // 速度按实际位移与真实时间差计算：静止=0，摇杆移动≈设定速度，传送跳变置0防尖峰
                double disp = distanceMeters(mPrevLat, mPrevLng, mCurLat, mCurLng);
                if (mJumpFlag) {
                    mCurSpeed = 0f;
                    mJumpFlag = false;
                } else {
                    mCurSpeed = (float) (disp * 1000.0 / elapsedMs);
                }
                mPrevLng = mCurLng;
                mPrevLat = mCurLat;

                // GPS / FUSED 每个 tick 注入；NETWORK 是粗定位，5s 或位移 ≥10m 才注入一次
                setLocationGPS();
                setLocationFused();
                if (mLastNetInjectMs == 0L
                        || now - mLastNetInjectMs >= NETWORK_INJECT_INTERVAL_MS
                        || distanceMeters(mLastNetLat, mLastNetLng, mCurLat, mCurLng) >= NETWORK_INJECT_MIN_MOVE_M) {
                    setLocationNetwork();
                    mLastNetInjectMs = now;
                    mLastNetLng = mCurLng;
                    mLastNetLat = mCurLat;
                }

                // 界面状态条/模拟点约 1s 同步一次
                if (mLastUiNotifyMs == 0L || now - mLastUiNotifyMs >= UI_NOTIFY_INTERVAL_MS) {
                    mLastUiNotifyMs = now;
                    sCurLng = mCurLng;
                    sCurLat = mCurLat;
                    sCurAlt = mCurAlt;
                    OnMockStatusListener l = sStatusListener;
                    if (l != null) {
                        l.onMockPosition(mCurLng, mCurLat, mCurAlt);
                    }
                }

                // 位置/路线状态每 60s 落盘一次（原先 10s），降低闪存写入
                if (mLastPersistMs == 0L || now - mLastPersistMs >= PERSIST_INTERVAL_MS) {
                    persistLastPosition();
                }

                // 静止 1Hz、移动 4Hz 自适应节拍
                scheduleNextTick(gen);
            }
        };

        requestTickNow();
    }

    /** 续期下一条 tick：仅当链代号仍是当前代号时才调度，旧链自然终止 */
    private void scheduleNextTick(int gen) {
        if (isStop || mLocHandler == null || gen != mTickGen) {
            return;
        }
        Message m = Message.obtain(mLocHandler, HANDLER_MSG_ID, gen, 0);
        mLocHandler.sendMessageDelayed(m, isMoving() ? TICK_MOVING_MS : TICK_STATIONARY_MS);
    }

    /** 立即触发一次 tick 并作废旧链（可在任意线程调用；tick 实际仍在 Handler 线程串行执行） */
    private void requestTickNow() {
        if (mLocHandler == null) {
            return;
        }
        mTickGen++;
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        Message m = Message.obtain(mLocHandler, HANDLER_MSG_ID, mTickGen, 0);
        mLocHandler.sendMessage(m);
    }

    /** 当前是否处于移动状态（路线模拟或摇杆位移未完成）：移动 4Hz 注入，静止 1Hz */
    private boolean isMoving() {
        return (mRouteMode && !mRouteDone) || mMoveRemainMs > 0;
    }

    private void removeTestProviderGPS() {
        try {
            if (mLocManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false);
                mLocManager.removeTestProvider(LocationManager.GPS_PROVIDER);
            }
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - removeTestProviderGPS");
        }
    }

    // 注意下面临时添加 @SuppressLint("wrongconstant") 以处理 addTestProvider 参数值的 lint 错误
    @SuppressLint("wrongconstant")
    private boolean addTestProviderGPS() {
        try {
            // 注意，由于 android api 问题，下面的参数会提示错误(以下参数是通过相关API获取的真实GPS参数，不是随便写的)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mLocManager.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false,
                        false, true, true, true, ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE);
            } else {
                mLocManager.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false,
                        false, true, true, true, Criteria.POWER_HIGH, Criteria.ACCURACY_FINE);
            }
            if (!mLocManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true);
            }
            return true;
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - addTestProviderGPS", e);
            return false;
        }
    }

    private void setLocationGPS() {
        try {
            // 尽可能模拟真实的 GPS 数据
            Location loc = new Location(LocationManager.GPS_PROVIDER);
            loc.setAccuracy(4f + mRandom.nextFloat() * 10f);   // 精度随机 4~14 米（真实 GPS 量级，恒 1 米过于完美）
            loc.setAltitude(mCurAlt);                     // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(mCurBea);                       // 方向（度）
            loc.setLatitude(mCurLat);                   // 纬度（度）
            loc.setLongitude(mCurLng);                  // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed(mCurSpeed);                    // 实际位移速度（静止为 0）
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            // 真实 GPS 附带的辅助精度字段（SDK 默认值过于完美）
            loc.setVerticalAccuracyMeters(5f + mRandom.nextFloat() * 10f);
            loc.setSpeedAccuracyMetersPerSecond(1f + mRandom.nextFloat() * 2f);
            loc.setBearingAccuracyDegrees(5f + mRandom.nextFloat() * 15f);
            Bundle bundle = new Bundle();
            bundle.putInt("satellites", 5 + mRandom.nextInt(8));   // 卫星数随机 5~12
            loc.setExtras(bundle);

            mLocManager.setTestProviderLocation(LocationManager.GPS_PROVIDER, loc);
        } catch (Exception e) {
            if (!mGpsErrorLogged) {     // 异常场景只记一次，避免每 tick 写日志文件
                mGpsErrorLogged = true;
                XLog.e("SERVICEGO: ERROR - setLocationGPS");
            }
        }
    }

    private void removeTestProviderNetwork() {
        try {
            if (mLocManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.NETWORK_PROVIDER, false);
                mLocManager.removeTestProvider(LocationManager.NETWORK_PROVIDER);
            }
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - removeTestProviderNetwork");
        }
    }

    // 注意下面临时添加 @SuppressLint("wrongconstant") 以处理 addTestProvider 参数值的 lint 错误
    @SuppressLint("wrongconstant")
    private void addTestProviderNetwork() {
        try {
            // 注意，由于 android api 问题，下面的参数会提示错误(以下参数是通过相关API获取的真实NETWORK参数，不是随便写的)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mLocManager.addTestProvider(LocationManager.NETWORK_PROVIDER, true, false,
                        true, true, true, true,
                        true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_COARSE);
            } else {
                mLocManager.addTestProvider(LocationManager.NETWORK_PROVIDER, true, false,
                        true, true, true, true,
                        true, Criteria.POWER_LOW, Criteria.ACCURACY_COARSE);
            }
            if (!mLocManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.NETWORK_PROVIDER, true);
            }
        } catch (SecurityException e) {
            XLog.e("SERVICEGO: ERROR - addTestProviderNetwork");
        }
    }

    private void removeTestProviderFused() {
        if (!sFusedAvailable) {
            return;
        }
        try {
            if (mLocManager.isProviderEnabled(FUSED_PROVIDER_NAME)) {
                mLocManager.setTestProviderEnabled(FUSED_PROVIDER_NAME, false);
                mLocManager.removeTestProvider(FUSED_PROVIDER_NAME);
            }
        } catch (Exception e) {
            // 部分机型无 fused Provider，忽略
            XLog.e("SERVICEGO: ERROR - removeTestProviderFused");
        }
    }

    @SuppressLint("wrongconstant")
    private void addTestProviderFused() {
        if (!sFusedAvailable && sFusedChecked) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mLocManager.addTestProvider(FUSED_PROVIDER_NAME, true, true,
                        true, true, true, true,
                        true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE);
            } else {
                mLocManager.addTestProvider(FUSED_PROVIDER_NAME, true, true,
                        true, true, true, true,
                        true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            }
            mLocManager.setTestProviderEnabled(FUSED_PROVIDER_NAME, true);
            sFusedChecked = true;
        } catch (Exception e) {
            // 部分机型无 fused Provider：只记一次日志，之后静默跳过（原先每 100ms 刷一条）
            sFusedChecked = true;
            sFusedAvailable = false;
            XLog.e("SERVICEGO: fused Provider 不可用，已停用融合定位模拟");
        }
    }

    private void setLocationFused() {
        if (!sFusedAvailable) {
            return;
        }
        try {
            Location loc = new Location(FUSED_PROVIDER_NAME);
            loc.setAccuracy(4f + mRandom.nextFloat() * 10f);   // 精度随机 4~14 米
            loc.setAltitude(mCurAlt);
            loc.setBearing(mCurBea);
            loc.setLatitude(mCurLat);
            loc.setLongitude(mCurLng);
            loc.setTime(System.currentTimeMillis());
            loc.setSpeed(mCurSpeed);
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            loc.setVerticalAccuracyMeters(5f + mRandom.nextFloat() * 10f);
            loc.setSpeedAccuracyMetersPerSecond(1f + mRandom.nextFloat() * 2f);
            loc.setBearingAccuracyDegrees(5f + mRandom.nextFloat() * 15f);

            mLocManager.setTestProviderLocation(FUSED_PROVIDER_NAME, loc);
        } catch (Exception e) {
            if (!mFusedErrorLogged) {
                mFusedErrorLogged = true;
                XLog.e("SERVICEGO: ERROR - setLocationFused");
            }
        }
    }

    private void setLocationNetwork() {
        try {
            // 尽可能模拟真实的 NETWORK 数据
            Location loc = new Location(LocationManager.NETWORK_PROVIDER);
            loc.setAccuracy(20f + mRandom.nextFloat() * 40f);  // 精度随机 20~60 米（真实基站/WiFi 量级）
            loc.setAltitude(mCurAlt);                     // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(mCurBea);                       // 方向（度）
            loc.setLatitude(mCurLat);                   // 纬度（度）
            loc.setLongitude(mCurLng);                  // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed(mCurSpeed);
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());

            mLocManager.setTestProviderLocation(LocationManager.NETWORK_PROVIDER, loc);
        } catch (Exception e) {
            if (!mNetErrorLogged) {
                mNetErrorLogged = true;
                XLog.e("SERVICEGO: ERROR - setLocationNetwork");
            }
        }
    }

    /** 路线推进：沿当前航段按速度与真实时间差插值前进，走完一段进入下一段；末段环回起点 */
    private void advanceRoute(long elapsedMs) {
        double step = mRouteSpeed * (elapsedMs / 1000.0);
        int guard = 0;
        while (step > 1e-9 && guard++ < 1000) {
            double[] a = mRoutePts.get(mRouteSeg);
            double[] b = mRoutePts.get(mRouteSeg + 1);
            double segLen = Math.max(distanceMeters(a[1], a[0], b[1], b[0]), 1e-6);
            double remain = segLen - mSegDone;

            if (step < remain) {
                mSegDone += step;
                double t = mSegDone / segLen;
                mCurLng = a[0] + (b[0] - a[0]) * t;
                mCurLat = a[1] + (b[1] - a[1]) * t;
                mCurBea = (float) bearingDeg(a[1], a[0], b[1], b[0]);
                step = 0;
            } else {
                step -= remain;
                mRouteSeg++;
                mSegDone = 0;
                if (mRouteSeg >= mRoutePts.size() - 1) {
                    // 末段走完：环回起点（跳变不产生速度尖峰）或停住
                    mRouteSeg = 0;
                    mJumpFlag = true;
                    break;
                }
            }
        }
    }

    /** 起点指向终点的方位角（度，0=北，顺时针） */
    private static double bearingDeg(double lat1, double lng1, double lat2, double lng2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLng = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLng) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLng);
        return (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0;
    }

    /** 两点间球面距离（米），用于按实际位移计算速度 */
    private static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        final double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * R * Math.asin(Math.min(1.0, Math.sqrt(Math.max(0.0, h))));
    }

    public class NoteActionReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action != null) {
                if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW) && mJoyStick != null) {
                    mJoyStick.show();
                }

                if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE) && mJoyStick != null) {
                    mJoyStick.hide();
                }

                if (action.equals(SERVICE_GO_NOTE_ACTION_STOP)) {
                    // 通知栏一键停止：移除悬浮窗后由系统走 onDestroy 完整清理
                    if (mJoyStick != null) {
                        mJoyStick.hide();
                    }
                    stopSelf();
                }
            }
        }
    }

    public class ServiceGoBinder extends Binder {
        public void setPosition(double lng, double lat, double alt) {
            mRouteMode = false;         // 手动传送优先，退出路线模式
            mRouteFlatPts = null;
            mCurLng = lng;
            mCurLat = lat;
            mCurAlt = alt;
            mJumpFlag = true;           // 传送跳变：下一 tick 速度置 0，不产生瞬移速度尖峰
            mMoveRemainMs = 0;
            sCurLng = lng;
            sCurLat = lat;
            sCurAlt = alt;
            persistLastPosition();
            if (mJoyStick != null) {
                mJoyStick.setCurrentPosition(mCurLng, mCurLat, mCurAlt);
            }
            requestTickNow();

            // 立即通知监听方，传送后界面无需等待下一个 1s 节流周期
            OnMockStatusListener l = sStatusListener;
            if (l != null) {
                l.onMockPosition(lng, lat, alt);
            }
        }
    }
}


