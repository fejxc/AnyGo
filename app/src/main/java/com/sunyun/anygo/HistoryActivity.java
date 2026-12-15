package com.sunyun.anygo;

import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.SearchView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.sunyun.anygo.database.DataBaseHistoryLocation;
import com.sunyun.anygo.utils.GoUtils;
import com.sunyun.anygo.utils.MapUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class HistoryActivity extends BaseActivity {
    public static final String KEY_ID = "KEY_ID";
    public static final String KEY_LOCATION = "KEY_LOCATION";
    public static final String KEY_TIME = "KEY_TIME";
    public static final String KEY_LNG_LAT_WGS = "KEY_LNG_LAT_WGS";
    public static final String KEY_LNG_LAT_CUSTOM = "KEY_LNG_LAT_CUSTOM";

    private static class HistoryRecord {
        final int id;
        final String location;
        final String time;
        final double wgsLng;
        final double wgsLat;
        final String coordDisplay;

        HistoryRecord(int id, String location, String time, double wgsLng, double wgsLat, String coordDisplay) {
            this.id = id;
            this.location = location;
            this.time = time;
            this.wgsLng = wgsLng;
            this.wgsLat = wgsLat;
            this.coordDisplay = coordDisplay;
        }
    }

    private RecyclerView mRecordRecyclerView;
    private View mEmptyStateContainer;
    private TextView noRecordText;
    private TextView emptyHintText;
    private View mSearchLayout;
    private SQLiteDatabase mHistoryLocationDB;
    private final List<HistoryRecord> mAllRecord = new ArrayList<>();
    private final List<HistoryRecord> mDisplayRecord = new ArrayList<>();
    private HistoryAdapter mAdapter;
    private SharedPreferences sharedPreferences;
    private String mCurrentQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(getResources().getColor(R.color.colorPrimary, this.getTheme()));

        setContentView(R.layout.activity_history);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);

        initLocationDataBase();
        initSearchView();
        initRecordListView();
    }

    @Override
    protected void onDestroy() {
        if (mHistoryLocationDB != null) {
            mHistoryLocationDB.close();
        }
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == android.R.id.home) {
            this.finish();
            return true;
        } else if (id == R.id.action_delete) {
            new MaterialAlertDialogBuilder(HistoryActivity.this)
                    .setTitle("警告")
                    .setMessage("确定要删除全部历史记录吗?")
                    .setPositiveButton("确定",
                            (dialog, which) -> {
                                if (deleteRecord(-1)) {
                                    GoUtils.DisplayToast(this, getResources().getString(R.string.history_delete_ok));
                                    updateRecordList();
                                }
                            })
                    .setNegativeButton("取消", null)
                    .show();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    private void initLocationDataBase() {
        try {
            DataBaseHistoryLocation hisLocDBHelper = new DataBaseHistoryLocation(getApplicationContext());
            mHistoryLocationDB = hisLocDBHelper.getWritableDatabase();
        } catch (Exception e) {
            Log.e("HistoryActivity", "ERROR - initLocationDataBase");
        }

        recordArchive();
    }

    private List<HistoryRecord> fetchAllRecord() {
        List<HistoryRecord> data = new ArrayList<>();

        try (Cursor cursor = mHistoryLocationDB.query(DataBaseHistoryLocation.TABLE_NAME, null,
                DataBaseHistoryLocation.DB_COLUMN_ID + " > ?", new String[]{"0"},
                null, null, DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP + " DESC", null)) {

            while (cursor.moveToNext()) {
                int id = cursor.getInt(0);
                String location = cursor.getString(1);
                double wgsLng = Double.parseDouble(cursor.getString(2));
                double wgsLat = Double.parseDouble(cursor.getString(3));
                long timeStamp = cursor.getInt(4);
                double[] gcjFetched = MapUtils.wgs2gcj02(wgsLng, wgsLat);
                String coordDisplay = String.format(Locale.US, "%.5f, %.5f", gcjFetched[0], gcjFetched[1]);
                data.add(new HistoryRecord(
                        id,
                        location == null ? "" : location,
                        GoUtils.timeStamp2Date(Long.toString(timeStamp)),
                        wgsLng,
                        wgsLat,
                        coordDisplay));
            }
        } catch (Exception e) {
            data.clear();
            Log.e("HistoryActivity", "ERROR - fetchAllRecord");
        }

        return data;
    }

    private void recordArchive() {
        double limits;
        try {
            limits = Double.parseDouble(sharedPreferences.getString(
                    "setting_history_expiration",
                    getResources().getString(R.string.history_expiration)));
        } catch (NumberFormatException e) {
            limits = 7;
        }
        if (limits <= 0) {
            limits = 7;
        }
        final long weekSecond = (long) (limits * 24 * 60 * 60);

        try {
            mHistoryLocationDB.delete(DataBaseHistoryLocation.TABLE_NAME,
                    DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP + " < ?", new String[]{Long.toString(System.currentTimeMillis() / 1000 - weekSecond)});
        } catch (Exception e) {
            Log.e("HistoryActivity", "ERROR - recordArchive");
        }
    }

    private boolean deleteRecord(int id) {
        boolean deleteRet = true;

        try {
            if (id <= -1) {
                mHistoryLocationDB.delete(DataBaseHistoryLocation.TABLE_NAME, null, null);
            } else {
                mHistoryLocationDB.delete(DataBaseHistoryLocation.TABLE_NAME,
                        DataBaseHistoryLocation.DB_COLUMN_ID + " = ?", new String[]{Integer.toString(id)});
            }
        } catch (Exception e) {
            deleteRet = false;
            Log.e("HistoryActivity", "ERROR - deleteRecord");
        }

        return deleteRet;
    }

    private void initSearchView() {
        SearchView mSearchView = findViewById(R.id.searchView);
        mSearchView.onActionViewExpanded();
        mSearchView.setSubmitButtonEnabled(false);
        mSearchView.setFocusable(false);
        mSearchView.clearFocus();
        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                mCurrentQuery = newText == null ? "" : newText.trim();
                applyFilterAndRefresh();
                return false;
            }
        });
    }

    private void applyFilterAndRefresh() {
        mDisplayRecord.clear();
        if (TextUtils.isEmpty(mCurrentQuery)) {
            mDisplayRecord.addAll(mAllRecord);
        } else {
            String q = mCurrentQuery.toLowerCase(Locale.ROOT);
            for (HistoryRecord rec : mAllRecord) {
                if (rec.location.toLowerCase(Locale.ROOT).contains(q)
                        || rec.time.toLowerCase(Locale.ROOT).contains(q)
                        || rec.coordDisplay.toLowerCase(Locale.ROOT).contains(q)) {
                    mDisplayRecord.add(rec);
                }
            }
        }

        if (mAllRecord.isEmpty()) {
            mSearchLayout.setVisibility(View.GONE);
            mRecordRecyclerView.setVisibility(View.GONE);
            noRecordText.setText(R.string.history_idle);
            emptyHintText.setVisibility(View.VISIBLE);
            mEmptyStateContainer.setVisibility(View.VISIBLE);
        } else if (mDisplayRecord.isEmpty()) {
            mSearchLayout.setVisibility(View.VISIBLE);
            mRecordRecyclerView.setVisibility(View.GONE);
            noRecordText.setText(R.string.history_error_search);
            emptyHintText.setVisibility(View.GONE);
            mEmptyStateContainer.setVisibility(View.VISIBLE);
        } else {
            mSearchLayout.setVisibility(View.VISIBLE);
            mEmptyStateContainer.setVisibility(View.GONE);
            mRecordRecyclerView.setVisibility(View.VISIBLE);
        }

        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
    }

    private void showDeleteDialog(String locID) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("警告")
                .setMessage("确定要删除该项历史记录吗?")
                .setPositiveButton("确定", (dialog, whichButton) -> {
                    if (deleteRecord(Integer.parseInt(locID))) {
                        GoUtils.DisplayToast(HistoryActivity.this, getResources().getString(R.string.history_delete_ok));
                        updateRecordList();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showInputDialog(String locID, String name) {
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(20 * density);
        int padTop = Math.round(8 * density);

        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.style.Widget_MaterialComponents_TextInputLayout_OutlinedBox);
        til.setHint("名称");
        til.setBoxCornerRadii(12 * density, 12 * density, 12 * density, 12 * density);
        til.setPadding(padH, padTop, padH, 0);

        TextInputEditText input = new TextInputEditText(til.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(name);
        if (name != null) {
            input.setSelection(name.length());
        }
        til.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle("编辑名称")
                .setView(til)
                .setPositiveButton("确认", (dialog, whichButton) -> {
                    String userInput = input.getText() == null ? "" : input.getText().toString();
                    DataBaseHistoryLocation.updateHistoryLocation(mHistoryLocationDB, locID, userInput);
                    updateRecordList();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private double parsePrefDouble(String key, double fallback) {
        try {
            String raw = sharedPreferences.getString(key, String.valueOf(fallback));
            return raw == null ? fallback : Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String[] randomOffset(String longitude, String latitude) {
        double fallbackOffset = 10.0;
        try {
            fallbackOffset = Double.parseDouble(getResources().getString(R.string.setting_random_offset_default));
        } catch (NumberFormatException ignored) {
        }
        double lon_max_offset = parsePrefDouble("setting_lon_max_offset", fallbackOffset);
        double lat_max_offset = parsePrefDouble("setting_lat_max_offset", fallbackOffset);
        double lon = Double.parseDouble(longitude);
        double lat = Double.parseDouble(latitude);

        double randomLonOffset = (Math.random() * 2 - 1) * lon_max_offset;
        double randomLatOffset = (Math.random() * 2 - 1) * lat_max_offset;

        lon += randomLonOffset / 111320;
        lat += randomLatOffset / 110574;

        String offsetMessage = String.format(Locale.US, "经度偏移: %.2f米\n纬度偏移: %.2f米", randomLonOffset, randomLatOffset);
        GoUtils.DisplayToast(this, offsetMessage);

        return new String[]{String.valueOf(lon), String.valueOf(lat)};
    }

    private void initRecordListView() {
        mEmptyStateContainer = findViewById(R.id.empty_state_container);
        ImageView emptyIcon = findViewById(R.id.empty_state_icon);
        emptyIcon.setImageResource(R.drawable.ic_history);
        noRecordText = findViewById(R.id.record_no_textview);
        emptyHintText = findViewById(R.id.empty_state_hint);
        mSearchLayout = findViewById(R.id.search_linear);

        mRecordRecyclerView = findViewById(R.id.record_recycler_view);
        mRecordRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new HistoryAdapter();
        mRecordRecyclerView.setAdapter(mAdapter);

        updateRecordList();
    }

    private void onRecordSelected(HistoryRecord rec) {
        double[] gcjFromWgs = MapUtils.wgs2gcj02(rec.wgsLng, rec.wgsLat);
        String gcjLongitude = String.valueOf(gcjFromWgs[0]);
        String gcjLatitude = String.valueOf(gcjFromWgs[1]);

        if (sharedPreferences.getBoolean("setting_random_offset", false)) {
            String[] offsetResult = randomOffset(gcjLongitude, gcjLatitude);
            gcjLongitude = offsetResult[0];
            gcjLatitude = offsetResult[1];
        }

        if (!MainActivity.showLocation(rec.location, gcjLongitude, gcjLatitude)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.history_error_location));
        }
        this.finish();
    }

    private void showRecordMenu(View anchor, HistoryRecord rec) {
        PopupMenu popupMenu = new PopupMenu(HistoryActivity.this, anchor);
        popupMenu.setGravity(Gravity.END);
        popupMenu.getMenu().add(R.string.action_edit);
        popupMenu.getMenu().add(R.string.action_delete);

        popupMenu.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (title.equals(getString(R.string.action_edit))) {
                showInputDialog(String.valueOf(rec.id), rec.location);
                return true;
            } else if (title.equals(getString(R.string.action_delete))) {
                showDeleteDialog(String.valueOf(rec.id));
                return true;
            }
            return false;
        });

        popupMenu.show();
    }

    private void updateRecordList() {
        mAllRecord.clear();
        mAllRecord.addAll(fetchAllRecord());
        applyFilterAndRefresh();
    }

    private class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {
        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_location_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            HistoryRecord rec = mDisplayRecord.get(position);
            holder.badgeIcon.setImageResource(R.drawable.ic_history);
            holder.title.setText(rec.location);
            holder.subtitle.setText(rec.time);
            holder.subtitle.setVisibility(View.VISIBLE);
            holder.coord.setText(rec.coordDisplay);
            holder.meta.setVisibility(View.GONE);

            holder.itemView.setOnClickListener(v -> onRecordSelected(rec));
            holder.itemView.setOnLongClickListener(v -> {
                showRecordMenu(holder.actionBtn, rec);
                return true;
            });
            holder.actionBtn.setOnClickListener(v -> showRecordMenu(v, rec));
        }

        @Override
        public int getItemCount() {
            return mDisplayRecord.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView badgeIcon;
            final TextView title;
            final TextView subtitle;
            final TextView coord;
            final TextView meta;
            final ImageButton actionBtn;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                badgeIcon = itemView.findViewById(R.id.item_badge_icon);
                title = itemView.findViewById(R.id.item_title);
                subtitle = itemView.findViewById(R.id.item_subtitle);
                coord = itemView.findViewById(R.id.item_coord);
                meta = itemView.findViewById(R.id.item_meta);
                actionBtn = itemView.findViewById(R.id.item_action_btn);
            }
        }
    }
}
