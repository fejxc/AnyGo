package com.sunyun.anygo;

import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.elvishew.xlog.XLog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.sunyun.anygo.database.DataBaseFavorite;
import com.sunyun.anygo.utils.GoUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 位置收藏列表：点击选中位置（传回主界面地图），右上角菜单或长按删除
 */
public class FavoritesActivity extends BaseActivity {
    private static final int REQ_IMPORT_FAV = 2001;

    private static class FavoriteRecord {
        final long id;
        final String name;
        final String address;
        final String timeStr;
        final String coordDisplay;
        final String lngRaw;
        final String latRaw;

        FavoriteRecord(long id, String name, String address, String timeStr,
                       String coordDisplay, String lngRaw, String latRaw) {
            this.id = id;
            this.name = name;
            this.address = address;
            this.timeStr = timeStr;
            this.coordDisplay = coordDisplay;
            this.lngRaw = lngRaw;
            this.latRaw = latRaw;
        }
    }

    private SQLiteDatabase mFavDB;
    private RecyclerView mRecyclerView;
    private View mEmptyStateContainer;
    private View mSearchLayout;
    private TextView mNoRecordText;
    private TextView mEmptyHint;
    private FavoriteAdapter mAdapter;
    private final List<FavoriteRecord> mRecords = new ArrayList<>();
    private final List<FavoriteRecord> mDisplayRecords = new ArrayList<>();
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

        mEmptyStateContainer = findViewById(R.id.empty_state_container);
        ImageView emptyIcon = findViewById(R.id.empty_state_icon);
        emptyIcon.setImageResource(R.drawable.ic_fav);
        mNoRecordText = findViewById(R.id.record_no_textview);
        mNoRecordText.setText(R.string.fav_none);
        mEmptyHint = findViewById(R.id.empty_state_hint);
        mEmptyHint.setText(R.string.fav_empty_hint);
        mSearchLayout = findViewById(R.id.search_linear);

        initSearchView();

        mRecyclerView = findViewById(R.id.record_recycler_view);
        mRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new FavoriteAdapter();
        mRecyclerView.setAdapter(mAdapter);

        initDataBase();

        fetchAll();
        showList();
    }

    @Override
    protected void onResume() {
        super.onResume();

        fetchAll();
        showList();
    }

    @Override
    protected void onDestroy() {
        if (mFavDB != null) {
            mFavDB.close();
        }
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_favorites, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        } else if (item.getItemId() == R.id.action_export) {
            exportFavorites();
            return true;
        } else if (item.getItemId() == R.id.action_import) {
            pickFavoritesFile();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /* ============================== 备份：导出 / 导入 ============================== */

    private void exportFavorites() {
        if (mRecords.isEmpty()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_none));
            return;
        }

        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (FavoriteRecord rec : mRecords) {
                org.json.JSONObject obj = new org.json.JSONObject();
                obj.put("name", rec.name);
                obj.put("address", rec.address);
                obj.put("lng", rec.lngRaw);
                obj.put("lat", rec.latRaw);
                arr.put(obj);
            }

            File dir = getExternalFilesDir("Export");
            if (dir == null) {
                GoUtils.DisplayToast(this, getResources().getString(R.string.fav_export_fail));
                return;
            }
            File file = new File(dir, "AnyGo收藏-" + System.currentTimeMillis() + ".json");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(arr.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }

            com.sunyun.anygo.utils.ShareUtils.shareFile(this, file, "AnyGo收藏备份");
        } catch (Exception e) {
            XLog.e("FAVORITES: export error " + e.getMessage());
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_export_fail));
        }
    }

    private void pickFavoritesFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_IMPORT_FAV);
        } catch (Exception e) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_import_fail));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT_FAV && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importFavorites(data.getData());
        }
    }

    private void importFavorites(Uri uri) {
        // 外部传入的 URI 不可信：只接受 system picker 返回的 content:// URI，
        // 并将路径规范化后拒绝仍指向应用私有 /data 目录的地址，防止越权读取私有文件。
        if (uri == null || uri.getScheme() == null || !"content".equalsIgnoreCase(uri.getScheme())
                || uri.getAuthority() == null || uri.getAuthority().isEmpty()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_import_fail));
            return;
        }
        String rawPath = uri.getPath();
        if (rawPath == null) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_import_fail));
            return;
        }
        Path normalized = FileSystems.getDefault().getPath(rawPath).normalize();
        if (normalized.startsWith("/data")) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_import_fail));
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[4096];
            int n;
            try (java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                sb.append(new String(bos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
            }

            org.json.JSONArray arr = new org.json.JSONArray(sb.toString());
            int imported = 0;
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject obj = arr.getJSONObject(i);
                ContentValues cv = new ContentValues();
                cv.put(DataBaseFavorite.DB_COLUMN_NAME, obj.getString("name"));
                cv.put(DataBaseFavorite.DB_COLUMN_ADDRESS, obj.optString("address", ""));
                cv.put(DataBaseFavorite.DB_COLUMN_LONGITUDE, obj.getString("lng"));
                cv.put(DataBaseFavorite.DB_COLUMN_LATITUDE, obj.getString("lat"));
                cv.put(DataBaseFavorite.DB_COLUMN_TIMESTAMP, System.currentTimeMillis() / 1000);
                DataBaseFavorite.saveFavorite(mFavDB, cv);
                imported++;
            }

            fetchAll();
            showList();
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_imported, imported));
        } catch (Exception e) {
            XLog.e("FAVORITES: import error " + e.getMessage());
            GoUtils.DisplayToast(this, getResources().getString(R.string.fav_import_fail));
        }
    }

    private void initDataBase() {
        DataBaseFavorite dbHelper = new DataBaseFavorite(getApplicationContext());
        mFavDB = dbHelper.getWritableDatabase();
    }

    private void fetchAll() {
        mRecords.clear();

        try (Cursor cursor = mFavDB.query(DataBaseFavorite.TABLE_NAME, null,
                DataBaseFavorite.DB_COLUMN_ID + " > ?", new String[]{"0"},
                null, null, DataBaseFavorite.DB_COLUMN_TIMESTAMP + " DESC", null)) {

            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                String name = cursor.getString(1);
                String address = cursor.getString(2);
                String lngRaw = cursor.getString(3);
                String latRaw = cursor.getString(4);
                double lng = Double.parseDouble(lngRaw);
                double lat = Double.parseDouble(latRaw);
                long timestamp = cursor.getLong(5);

                mRecords.add(new FavoriteRecord(
                        id,
                        name == null ? "" : name,
                        address == null ? "" : address,
                        GoUtils.timeStamp2Date(Long.toString(timestamp)),
                        String.format(Locale.US, "%.5f, %.5f", lng, lat),
                        lngRaw,
                        latRaw));
            }
        } catch (Exception e) {
            XLog.e("FAVORITES: ERROR - fetchAll");
        }
    }

    private void initSearchView() {
        SearchView searchView = findViewById(R.id.searchView);
        searchView.onActionViewExpanded();
        searchView.setSubmitButtonEnabled(false);
        searchView.setFocusable(false);
        searchView.clearFocus();
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                mCurrentQuery = newText == null ? "" : newText.trim();
                showList();
                return false;
            }
        });
    }

    private void showList() {
        mDisplayRecords.clear();
        if (TextUtils.isEmpty(mCurrentQuery)) {
            mDisplayRecords.addAll(mRecords);
        } else {
            String q = mCurrentQuery.toLowerCase(Locale.ROOT);
            for (FavoriteRecord rec : mRecords) {
                if (rec.name.toLowerCase(Locale.ROOT).contains(q)
                        || rec.address.toLowerCase(Locale.ROOT).contains(q)
                        || rec.coordDisplay.toLowerCase(Locale.ROOT).contains(q)
                        || rec.timeStr.toLowerCase(Locale.ROOT).contains(q)) {
                    mDisplayRecords.add(rec);
                }
            }
        }

        if (mRecords.isEmpty()) {
            mSearchLayout.setVisibility(View.GONE);
            mRecyclerView.setVisibility(View.GONE);
            mNoRecordText.setText(R.string.fav_none);
            mEmptyHint.setVisibility(View.VISIBLE);
            mEmptyStateContainer.setVisibility(View.VISIBLE);
        } else if (mDisplayRecords.isEmpty()) {
            mSearchLayout.setVisibility(View.VISIBLE);
            mRecyclerView.setVisibility(View.GONE);
            mNoRecordText.setText(R.string.fav_search_empty);
            mEmptyHint.setVisibility(View.GONE);
            mEmptyStateContainer.setVisibility(View.VISIBLE);
        } else {
            mSearchLayout.setVisibility(View.VISIBLE);
            mEmptyStateContainer.setVisibility(View.GONE);
            mRecyclerView.setVisibility(View.VISIBLE);
        }
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
    }

    private void showEditDialog(FavoriteRecord rec) {
        float density = getResources().getDisplayMetrics().density;
        int padH = Math.round(20 * density);
        int padTop = Math.round(8 * density);

        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.style.Widget_MaterialComponents_TextInputLayout_OutlinedBox);
        til.setHint(getString(R.string.fav_add_hint));
        til.setBoxCornerRadii(12 * density, 12 * density, 12 * density, 12 * density);
        til.setPadding(padH, padTop, padH, 0);

        TextInputEditText input = new TextInputEditText(til.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(rec.name);
        if (rec.name != null) {
            input.setSelection(rec.name.length());
        }
        til.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.fav_edit_title)
                .setView(til)
                .setPositiveButton("确认", (dialog, which) -> {
                    String newName = input.getText() == null ? "" : input.getText().toString().trim();
                    if (newName.isEmpty()) {
                        GoUtils.DisplayToast(this, getString(R.string.app_error_input_null));
                        return;
                    }
                    DataBaseFavorite.updateFavoriteName(mFavDB, rec.id, newName);
                    fetchAll();
                    showList();
                    GoUtils.DisplayToast(this, getString(R.string.fav_updated));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDeleteDialog(FavoriteRecord rec) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(rec.name)
                .setMessage(R.string.fav_delete_confirm)
                .setPositiveButton("确定", (d, w) -> {
                    DataBaseFavorite.deleteFavorite(mFavDB, rec.id);
                    fetchAll();
                    showList();
                    GoUtils.DisplayToast(this, getResources().getString(R.string.fav_deleted));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showFavoriteMenu(View anchor, FavoriteRecord rec) {
        PopupMenu popupMenu = new PopupMenu(this, anchor);
        popupMenu.setGravity(Gravity.END);
        popupMenu.getMenu().add(R.string.action_edit);
        popupMenu.getMenu().add(R.string.action_delete);
        popupMenu.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (title.equals(getString(R.string.action_edit))) {
                showEditDialog(rec);
                return true;
            } else if (title.equals(getString(R.string.action_delete))) {
                showDeleteDialog(rec);
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private class FavoriteAdapter extends RecyclerView.Adapter<FavoriteAdapter.ViewHolder> {
        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_location_card, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            FavoriteRecord rec = mDisplayRecords.get(position);
            holder.badgeIcon.setImageResource(R.drawable.ic_fav);
            holder.title.setText(rec.name);
            if (TextUtils.isEmpty(rec.address)) {
                holder.subtitle.setVisibility(View.GONE);
            } else {
                holder.subtitle.setVisibility(View.VISIBLE);
                holder.subtitle.setText(rec.address);
            }
            holder.coord.setText(rec.coordDisplay);
            holder.meta.setText(rec.timeStr);
            holder.meta.setVisibility(View.VISIBLE);

            holder.itemView.setOnClickListener(v -> {
                MainActivity.showLocation(rec.name, rec.lngRaw, rec.latRaw);
                finish();
            });
            holder.itemView.setOnLongClickListener(v -> {
                showFavoriteMenu(holder.actionBtn, rec);
                return true;
            });
            holder.actionBtn.setOnClickListener(v -> showFavoriteMenu(v, rec));
        }

        @Override
        public int getItemCount() {
            return mDisplayRecords.size();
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
