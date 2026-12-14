package com.sunyun.anygo.database;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import com.elvishew.xlog.XLog;

/**
 * 位置收藏：GCJ-02 坐标按名称唯一存储。
 * 数据访问统一走 {@link AnyGoDatabase}（单库 anygo.db，旧库自动迁移）。
 */
public class DataBaseFavorite {
    public static final String TABLE_NAME = "Favorites";
    public static final String DB_COLUMN_ID = "DB_COLUMN_ID";
    public static final String DB_COLUMN_NAME = "DB_COLUMN_NAME";
    public static final String DB_COLUMN_ADDRESS = "DB_COLUMN_ADDRESS";
    public static final String DB_COLUMN_LONGITUDE = "DB_COLUMN_LONGITUDE";
    public static final String DB_COLUMN_LATITUDE = "DB_COLUMN_LATITUDE";
    public static final String DB_COLUMN_TIMESTAMP = "DB_COLUMN_TIMESTAMP";

    /** 同名收藏覆盖保存（唯一索引兜底，并发下不产生重复行） */
    public static void saveFavorite(SQLiteDatabase sqLiteDatabase, ContentValues contentValues) {
        try {
            String name = contentValues.getAsString(DB_COLUMN_NAME);
            sqLiteDatabase.delete(TABLE_NAME, DB_COLUMN_NAME + " = ?", new String[]{name});
            sqLiteDatabase.insert(TABLE_NAME, null, contentValues);
        } catch (Exception e) {
            XLog.e("DATABASE: favorite insert error");
        }
    }

    public static void deleteFavorite(SQLiteDatabase sqLiteDatabase, long id) {
        try {
            sqLiteDatabase.delete(TABLE_NAME, DB_COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
        } catch (Exception e) {
            XLog.e("DATABASE: favorite delete error");
        }
    }
}