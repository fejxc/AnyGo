package com.sunyun.anygo.database;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import com.elvishew.xlog.XLog;

/**
 * 搜索历史：关键字与搜索结果按 key 唯一存储。
 * 数据访问统一走 {@link AnyGoDatabase}（单库 anygo.db，旧库自动迁移）。
 */
public class DataBaseHistorySearch {
    public static final String TABLE_NAME = "HistorySearch";
    public static final String DB_COLUMN_ID = "DB_COLUMN_ID";
    public static final String DB_COLUMN_KEY = "DB_COLUMN_KEY";
    public static final String DB_COLUMN_DESCRIPTION = "DB_COLUMN_DESCRIPTION";
    public static final String DB_COLUMN_TIMESTAMP = "DB_COLUMN_TIMESTAMP";
    public static final String DB_COLUMN_IS_LOCATION = "DB_COLUMN_IS_LOCATION";
    public static final String DB_COLUMN_LONGITUDE_WGS84 = "DB_COLUMN_LONGITUDE_WGS84";
    public static final String DB_COLUMN_LATITUDE_WGS84 = "DB_COLUMN_LATITUDE_WGS84";
    public static final String DB_COLUMN_LONGITUDE_CUSTOM = "DB_COLUMN_LONGITUDE_CUSTOM";
    public static final String DB_COLUMN_LATITUDE_CUSTOM = "DB_COLUMN_LATITUDE_CUSTOM";
    // 搜索的关键字
    public static final int DB_SEARCH_TYPE_KEY = 0;
    // 搜索结果
    public static final int DB_SEARCH_TYPE_RESULT = 1;

    public static void saveHistorySearch(SQLiteDatabase sqLiteDatabase, ContentValues contentValues) {
        try {
            // 先删除原来的记录，再插入新记录（同 key 覆盖，唯一索引兜底）
            String searchKey = contentValues.getAsString(DB_COLUMN_KEY);
            sqLiteDatabase.delete(TABLE_NAME, DB_COLUMN_KEY + " = ?", new String[]{searchKey});
            sqLiteDatabase.insert(TABLE_NAME, null, contentValues);
        } catch (Exception e) {
            XLog.e("DATABASE: insert error");
        }
    }
}