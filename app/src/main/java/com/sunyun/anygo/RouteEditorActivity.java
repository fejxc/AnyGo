package com.sunyun.anygo;

import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;

import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.model.BitmapDescriptor;
import com.amap.api.maps.model.BitmapDescriptorFactory;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.maps.model.Polyline;
import com.amap.api.maps.model.PolylineOptions;
import com.elvishew.xlog.XLog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.sunyun.anygo.database.DataBaseRoute;
import com.sunyun.anygo.service.ServiceGo;
import com.sunyun.anygo.utils.GoUtils;
import com.sunyun.anygo.utils.GpxUtils;
import com.sunyun.anygo.utils.MapUtils;
import com.sunyun.anygo.utils.PreconditionChecker;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 路线编辑器：地图点选航点 → 保存/载入/GPX 导入导出 → 启动沿路线连续移动模拟。
 * 航点一律 GCJ-02 存储（与收藏/历史一致），启动模拟时转 WGS-84 交给 ServiceGo。
 */
public class RouteEditorActivity extends BaseActivity {
    private static final int REQ_IMPORT_GPX = 1001;
    private static final String STATE_ROUTE_POINTS = "state_route_points";

    private MapView mMapView;
    private AMap mAMap;
    private TextView mCountText;

    private final ArrayList<double[]> mPoints = new ArrayList<>();     // GCJ-02 {lng, lat}
    private final ArrayList<Marker> mWayMarkers = new ArrayList<>();
    private Polyline mPolyline;

    private SQLiteDatabase mRouteDB;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(getResources().getColor(R.color.colorPrimary, this.getTheme()));

        setContentView(R.layout.activity_route);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        mCountText = findViewById(R.id.route_count);

        mMapView = findViewById(R.id.route_map);
        mMapView.onCreate(savedInstanceState);
        mAMap = mMapView.getMap();
        mAMap.getUiSettings().setZoomControlsEnabled(false);
        mAMap.setOnMapClickListener(this::addPoint);
        mAMap.setOnMarkerClickListener(marker -> {
            Object tag = marker.getObject();
            if (tag instanceof Integer) {
                int idx = (Integer) tag;
                if (idx >= 0 && idx < mPoints.size()) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.route_waypoint_delete_title)
                            .setMessage(getString(R.string.route_waypoint_delete_msg, idx + 1))
                            .setPositiveButton(R.string.action_delete, (d, w) -> {
                                if (idx < mPoints.size()) {
                                    mPoints.remove(idx);
                                    redrawOverlays();
                                }
                            })
                            .setNegativeButton(R.string.precheck_close, null)
                            .show();
                }
            }
            return true;
        });

        mRouteDB = new DataBaseRoute(getApplicationContext()).getWritableDatabase();

        findViewById(R.id.btn_route_undo).setOnClickListener(v -> undoPoint());
        findViewById(R.id.btn_route_clear).setOnClickListener(v -> clearPoints());
        findViewById(R.id.btn_route_load).setOnClickListener(v -> showLoadDialog());
        findViewById(R.id.btn_route_save).setOnClickListener(v -> saveRoute());
        findViewById(R.id.btn_route_import).setOnClickListener(v -> pickGpx());
        findViewById(R.id.btn_route_export).setOnClickListener(v -> exportGpx());
        findViewById(R.id.btn_route_start).setOnClickListener(v -> startRoute());
        findViewById(R.id.route_zoom_in).setOnClickListener(v -> mAMap.animateCamera(CameraUpdateFactory.zoomIn()));
        findViewById(R.id.route_zoom_out).setOnClickListener(v -> mAMap.animateCamera(CameraUpdateFactory.zoomOut()));

        if (savedInstanceState != null) {
            double[] savedPts = savedInstanceState.getDoubleArray(STATE_ROUTE_POINTS);
            if (savedPts != null && savedPts.length >= 2) {
                for (int i = 0; i + 1 < savedPts.length; i += 2) {
                    mPoints.add(new double[]{savedPts[i], savedPts[i + 1]});
                }
                redrawOverlays();
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!mPoints.isEmpty()) {
            double[] flat = new double[mPoints.size() * 2];
            for (int i = 0; i < mPoints.size(); i++) {
                flat[i * 2] = mPoints.get(i)[0];
                flat[i * 2 + 1] = mPoints.get(i)[1];
            }
            outState.putDoubleArray(STATE_ROUTE_POINTS, flat);
        }
    }

    @Override
    protected void onResume() {
        mMapView.onResume();
        super.onResume();
    }

    @Override
    protected void onPause() {
        mMapView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mRouteDB.close();
        mMapView.onDestroy();
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /* ============================== 航点编辑 ============================== */

    private void addPoint(LatLng point) {
        mPoints.add(new double[]{point.longitude, point.latitude});
        redrawOverlays();
    }

    private void undoPoint() {
        if (!mPoints.isEmpty()) {
            mPoints.remove(mPoints.size() - 1);
            redrawOverlays();
        }
    }

    private void clearPoints() {
        mPoints.clear();
        redrawOverlays();
    }

    private void redrawOverlays() {
        for (Marker m : mWayMarkers) {
            m.remove();
        }
        mWayMarkers.clear();

        if (mPolyline != null) {
            mPolyline.remove();
            mPolyline = null;
        }

        int total = mPoints.size();
        if (total > 0) {
            PolylineOptions po = new PolylineOptions();
            for (int i = 0; i < total; i++) {
                double[] pt = mPoints.get(i);
                LatLng ll = new LatLng(pt[1], pt[0]);
                Marker marker = mAMap.addMarker(new MarkerOptions()
                        .position(ll)
                        .anchor(0.5f, 0.5f)
                        .icon(createWaypointDescriptor(i, total)));
                marker.setObject(i);
                mWayMarkers.add(marker);
                po.add(ll);
            }
            if (total >= 2) {
                mPolyline = mAMap.addPolyline(po.width(10f).color(0xFF1A73E8));
            }
        }

        if (total == 0) {
            mCountText.setText(R.string.route_points_zero);
        } else if (total == 1) {
            mCountText.setText(getResources().getString(R.string.route_points_fmt, 1));
        } else {
            mCountText.setText(getResources().getString(
                    R.string.route_points_dist_fmt, total, formatDistance(calcTotalDistanceMeters())));
        }
    }

    /** 绘制圆形编号航点徽标：起点绿「起」、终点红「终」、途经点蓝「序号」 */
    private BitmapDescriptor createWaypointDescriptor(int index, int total) {
        float density = getResources().getDisplayMetrics().density;
        int sizePx = Math.round(28 * density);
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        float cx = sizePx / 2f;
        float cy = sizePx / 2f;
        float radius = sizePx / 2f - 2f * density;

        int fillColor;
        String label;
        if (index == 0) {
            fillColor = 0xFF16A34A;
            label = getString(R.string.route_start_tag);
        } else if (index == total - 1) {
            fillColor = 0xFFDC2626;
            label = getString(R.string.route_end_tag);
        } else {
            fillColor = 0xFF1A73E8;
            label = String.valueOf(index + 1);
        }

        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(0x330F172A);
        canvas.drawCircle(cx, cy + density, radius + density * 0.5f, shadowPaint);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setColor(fillColor);
        canvas.drawCircle(cx, cy, radius, fillPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2f * density);
        strokePaint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, radius, strokePaint);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize((label.length() > 2 ? 9.5f : 11.5f) * density);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, cx, textY, textPaint);

        return BitmapDescriptorFactory.fromBitmap(bmp);
    }

    private double calcTotalDistanceMeters() {
        double sum = 0.0;
        for (int i = 0; i + 1 < mPoints.size(); i++) {
            double[] a = mPoints.get(i);
            double[] b = mPoints.get(i + 1);
            sum += distanceMeters(a[1], a[0], b[1], b[0]);
        }
        return sum;
    }

    private static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        final double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * R * Math.asin(Math.min(1.0, Math.sqrt(Math.max(0.0, h))));
    }

    private static String formatDistance(double meters) {
        if (meters < 1000.0) {
            return String.format(Locale.US, "%.0f 米", meters);
        }
        return String.format(Locale.US, "%.2f 公里", meters / 1000.0);
    }

    /* ============================== 保存 / 载入 ============================== */

    private void saveRoute() {
        if (mPoints.size() < 2) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_need_points));
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(20 * density);
        int padTop = Math.round(8 * density);

        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.style.Widget_MaterialComponents_TextInputLayout_OutlinedBox);
        til.setHint(getString(R.string.route_name_hint));
        til.setBoxCornerRadii(12 * density, 12 * density, 12 * density, 12 * density);
        til.setPadding(padH, padTop, padH, 0);

        TextInputEditText input = new TextInputEditText(til.getContext());
        til.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.route_save)
                .setView(til)
                .setPositiveButton(R.string.route_save, (d, w) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = String.format(Locale.US, "路线-%tF %<tT", System.currentTimeMillis());
                    }

                    ContentValues cv = new ContentValues();
                    cv.put(DataBaseRoute.DB_COLUMN_NAME, name);
                    cv.put(DataBaseRoute.DB_COLUMN_POINTS, toJson());
                    cv.put(DataBaseRoute.DB_COLUMN_TIMESTAMP, System.currentTimeMillis() / 1000);
                    DataBaseRoute.saveRoute(mRouteDB, cv);
                    GoUtils.DisplayToast(this, getResources().getString(R.string.route_saved));
                })
                .setNegativeButton(R.string.precheck_close, null)
                .show();
    }

    private void showLoadDialog() {
        List<String> names = new ArrayList<>();
        List<double[][]> pointSets = new ArrayList<>();
        List<long[]> ids = new ArrayList<>();

        try (Cursor c = mRouteDB.query(DataBaseRoute.TABLE_NAME, null, null, null, null, null,
                DataBaseRoute.DB_COLUMN_TIMESTAMP + " DESC")) {
            while (c.moveToNext()) {
                String name = c.getString(1);
                double[][] pts = fromJson(c.getString(2));
                if (pts.length >= 2) {
                    names.add(name);
                    pointSets.add(pts);
                    ids.add(new long[]{c.getLong(0)});
                }
            }
        } catch (Exception e) {
            XLog.e("ROUTE: load list error");
        }

        if (names.isEmpty()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_none_saved));
            return;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.route_load)
                .setItems(names.toArray(new String[0]), (d, w) -> {
                    mPoints.clear();
                    for (double[] pt : pointSets.get(w)) {
                        mPoints.add(pt);
                    }
                    redrawOverlays();
                    mAMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                            new LatLng(mPoints.get(0)[1], mPoints.get(0)[0]), 14f));
                    GoUtils.DisplayToast(this, getResources().getString(R.string.route_loaded, names.get(w)));
                })
                .setNeutralButton(R.string.route_manage, (d, w) -> showManageDialog(names, ids))
                .setNegativeButton(R.string.precheck_close, null)
                .show();
    }

    private void showManageDialog(List<String> names, List<long[]> ids) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.route_manage_title)
                .setItems(names.toArray(new String[0]), (d, w) -> {
                    String currentName = names.get(w);
                    long routeId = ids.get(w)[0];
                    String[] actions = new String[]{
                            getString(R.string.route_rename),
                            getString(R.string.action_delete)
                    };
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(currentName)
                            .setItems(actions, (d2, which) -> {
                                if (which == 0) {
                                    showRenameRouteDialog(routeId, currentName);
                                } else {
                                    DataBaseRoute.deleteRoute(mRouteDB, routeId);
                                    GoUtils.DisplayToast(this, getResources().getString(R.string.fav_deleted));
                                }
                            })
                            .setNegativeButton(R.string.precheck_close, null)
                            .show();
                })
                .setNegativeButton(R.string.precheck_close, null)
                .show();
    }

    private void showRenameRouteDialog(long routeId, String currentName) {
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(20 * density);
        int padTop = Math.round(8 * density);

        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.style.Widget_MaterialComponents_TextInputLayout_OutlinedBox);
        til.setHint(getString(R.string.route_name_hint));
        til.setBoxCornerRadii(12 * density, 12 * density, 12 * density, 12 * density);
        til.setPadding(padH, padTop, padH, 0);

        TextInputEditText input = new TextInputEditText(til.getContext());
        input.setText(currentName);
        if (currentName != null) {
            input.setSelection(currentName.length());
        }
        til.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.route_rename)
                .setView(til)
                .setPositiveButton("确定", (d, w) -> {
                    String newName = input.getText() == null ? "" : input.getText().toString().trim();
                    if (newName.isEmpty()) {
                        GoUtils.DisplayToast(this, getString(R.string.app_error_input_null));
                        return;
                    }
                    DataBaseRoute.renameRoute(mRouteDB, routeId, newName);
                    GoUtils.DisplayToast(this, getString(R.string.route_renamed));
                })
                .setNegativeButton(R.string.precheck_close, null)
                .show();
    }

    /* ============================== GPX 导入导出 ============================== */

    private void pickGpx() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_IMPORT_GPX);
        } catch (Exception e) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_fail));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT_GPX && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importGpx(data.getData());
        }
    }

    private void importGpx(Uri uri) {
        // 外部传入的 URI 不可信：只接受 system picker 返回的 content:// URI，
        // 并将路径规范化后拒绝仍指向应用私有 /data 目录的地址，防止越权读取私有文件。
        if (uri == null || uri.getScheme() == null || !"content".equalsIgnoreCase(uri.getScheme())
                || uri.getAuthority() == null || uri.getAuthority().isEmpty()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_fail));
            return;
        }
        String rawPath = uri.getPath();
        if (rawPath == null) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_fail));
            return;
        }
        Path normalized = FileSystems.getDefault().getPath(rawPath).normalize();
        if (normalized.startsWith("/data")) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_fail));
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            GpxUtils.GpxTrack track = GpxUtils.parse(in);
            if (track.points.isEmpty()) {
                GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_none));
                return;
            }

            mPoints.clear();
            for (double[] wgs : track.points) {
                double[] gcj = MapUtils.wgs2gcj02(wgs[0], wgs[1]);
                mPoints.add(new double[]{gcj[0], gcj[1]});
            }
            redrawOverlays();
            mAMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(mPoints.get(0)[1], mPoints.get(0)[0]), 14f));
        } catch (Exception e) {
            XLog.e("ROUTE: gpx import error " + e.getMessage());
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_import_fail));
        }
    }

    private void exportGpx() {
        if (mPoints.size() < 2) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_need_points));
            return;
        }

        try {
            List<double[]> wgsPoints = new ArrayList<>();
            for (double[] gcj : mPoints) {
                wgsPoints.add(MapUtils.gcj2wgs(gcj[0], gcj[1]));
            }

            String name = "AnyGo路线-" + System.currentTimeMillis();
            File dir = getExternalFilesDir("Export");
            if (dir == null) {
                GoUtils.DisplayToast(this, getResources().getString(R.string.route_export_fail));
                return;
            }
            File file = new File(dir, name + ".gpx");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(GpxUtils.build(name, wgsPoints).getBytes(StandardCharsets.UTF_8));
            }

            com.sunyun.anygo.utils.ShareUtils.shareFile(this, file, name);
        } catch (Exception e) {
            XLog.e("ROUTE: gpx export error " + e.getMessage());
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_export_fail));
        }
    }

    /* ============================== 启动路线模拟 ============================== */

    private void startRoute() {
        if (mPoints.size() < 2) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_need_points));
            return;
        }

        List<PreconditionChecker.Item> unmet = PreconditionChecker.checkUnmet(this);
        if (!unmet.isEmpty()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.route_unmet, unmet.get(0).name));
            return;
        }

        // 速度模式（米/秒，读取设置页的步行/跑步/骑行速度，与摇杆档位一致）
        android.content.SharedPreferences prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        RadioGroup rg = findViewById(R.id.route_speed_group);
        double speed;
        int checked = rg.getCheckedRadioButtonId();
        if (checked == R.id.route_run) {
            speed = parsePrefSpeed(prefs, "setting_run", 3.6);
        } else if (checked == R.id.route_bike) {
            speed = parsePrefSpeed(prefs, "setting_bike", 10.0);
        } else {
            speed = parsePrefSpeed(prefs, "setting_walk", 1.2);
        }
        RadioButton checkedBtn = findViewById(checked == View.NO_ID ? R.id.route_walk : checked);
        checkedBtn.setChecked(true);

        // GCJ-02 -> WGS-84，扁平化 {lng,lat,...}
        ArrayList<Double> flat = new ArrayList<>();
        for (double[] gcj : mPoints) {
            double[] wgs = MapUtils.gcj2wgs(gcj[0], gcj[1]);
            flat.add(wgs[0]);
            flat.add(wgs[1]);
        }
        double[] pts = new double[flat.size()];
        for (int i = 0; i < flat.size(); i++) {
            pts[i] = flat.get(i);
        }

        Intent intent = new Intent(this, ServiceGo.class);
        intent.putExtra(ServiceGo.EXTRA_ROUTE, true);
        intent.putExtra(ServiceGo.EXTRA_ROUTE_POINTS, pts);
        intent.putExtra(ServiceGo.EXTRA_ROUTE_SPEED, speed);
        startForegroundService(intent);
        bindService(new Intent(this, ServiceGo.class), new ServiceGoConnection(), 0);

        Toast.makeText(this, R.string.route_started, Toast.LENGTH_LONG).show();
        finish();
    }

    private static double parsePrefSpeed(android.content.SharedPreferences prefs, String key, double fallback) {
        try {
            double v = Double.parseDouble(prefs.getString(key, String.valueOf(fallback)));
            return v > 0 ? v : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** 仅用于把服务拉起后立刻解绑（路线模式无 Binder 交互，状态恢复走 MainActivity.onStart） */
    private class ServiceGoConnection implements android.content.ServiceConnection {
        @Override
        public void onServiceConnected(android.content.ComponentName name, android.os.IBinder service) {
            try {
                unbindService(this);
            } catch (IllegalArgumentException ignored) {
            }
        }

        @Override
        public void onServiceDisconnected(android.content.ComponentName name) {
        }
    }

    /* ============================== JSON 序列化 ============================== */

    private String toJson() {
        try {
            JSONArray points = new JSONArray();
            for (double[] pt : mPoints) {
                points.put(new JSONArray().put(pt[0]).put(pt[1]));
            }
            return new JSONObject().put("points", points).toString();
        } catch (Exception e) {
            return "{\"points\":[]}";
        }
    }

    private double[][] fromJson(String json) {
        ArrayList<double[]> list = new ArrayList<>();
        try {
            JSONArray points = new JSONObject(json).getJSONArray("points");
            for (int i = 0; i < points.length(); i++) {
                JSONArray pt = points.getJSONArray(i);
                list.add(new double[]{pt.getDouble(0), pt.getDouble(1)});
            }
        } catch (Exception e) {
            XLog.e("ROUTE: json parse error");
        }
        return list.toArray(new double[0][]);
    }
}
