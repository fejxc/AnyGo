package com.sunyun.anygo.database;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import com.elvishew.xlog.XLog;

/**
 * 路线存储：一条路线一行，航点序列以 JSON 文本存储（GCJ-02 坐标）。
 * JSON 结构：{"name":"...", "points":[[lng,lat],[lng,lat],...]}
 * 数据访问统一走 {@link AnyGoDatabase}（单库 anygo.db，旧库自动迁移）。
 */
public class DataBaseRoute {
    public static final String TABLE_NAME = "Routes";
    public static final String DB_COLUMN_ID = "DB_COLUMN_ID";
    public static final String DB_COLUMN_NAME = "DB_COLUMN_NAME";
    public static final String DB_COLUMN_POINTS = "DB_COLUMN_POINTS";
    public static final String DB_COLUMN_TIMESTAMP = "DB_COLUMN_TIMESTAMP";

    /** 同名路线覆盖保存（唯一索引兜底，并发下不产生重复行） */
    public static void saveRoute(SQLiteDatabase sqLiteDatabase, ContentValues contentValues) {
        try {
            String name = contentValues.getAsString(DB_COLUMN_NAME);
            sqLiteDatabase.delete(TABLE_NAME, DB_COLUMN_NAME + " = ?", new String[]{name});
            sqLiteDatabase.insert(TABLE_NAME, null, contentValues);
        } catch (Exception e) {
            XLog.e("DATABASE: route insert error");
        }
    }

    public static void deleteRoute(SQLiteDatabase sqLiteDatabase, long id) {
        try {
            sqLiteDatabase.delete(TABLE_NAME, DB_COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
        } catch (Exception e) {
            XLog.e("DATABASE: route delete error");
        }
    }
}