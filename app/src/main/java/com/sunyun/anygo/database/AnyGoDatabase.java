package com.sunyun.anygo.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单库数据源：旧版每表一个 .db 文件，现收敛为 anygo.db，
 * 首次启动时把旧库数据原样迁移进同名表，之后只认新库。
 *
 * 迁移策略：旧库文件存在且新库尚未建表时，用 ATTACH 跨库 INSERT...SELECT 整表拷贝，
 * 数据不丢；迁移完成后把旧库文件重命名为 .migrated 备份（不再打开）。
 *
 * 坐标列沿用 TEXT 存储是刻意保持的：旧数据即 TEXT，且各处按字符串原样读取/回写
 * （收藏导出 JSON、历史列表显示），改 REAL 会引入精度与格式回归。
 */
public final class AnyGoDatabase {
    public static final String DB_NAME = "anygo.db";
    private static final int DB_VERSION = 2;

    private static SQLiteDatabase sDatabase;

    private AnyGoDatabase() {
    }

    /** 全局唯一数据库实例（进程内共享，勿自行 close） */
    public static synchronized SQLiteDatabase get(Context context) {
        if (sDatabase == null || !sDatabase.isOpen()) {
            Context app = context.getApplicationContext();
            sDatabase = app.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null);
            sDatabase.beginTransaction();
            try {
                ensureSchema(sDatabase);
                migrateLegacyDatabases(app, sDatabase);
                sDatabase.setTransactionSuccessful();
            } finally {
                sDatabase.endTransaction();
            }
        }
        return sDatabase;
    }

    /**
     * 表结构与旧版逐库版本完全一致（含列序），保证 SimpleAdapter 按列下标读取、
     * 导出 JSON 字段序等既有行为不变。
     * 注意：旧库迁移在 ensureSchema 之前执行（新表为空时 dedupe 无副作用），
     * 且迁移路径自带去重，这里的首次建表不会遇到重复行。
     */
    private static void ensureSchema(SQLiteDatabase db) {
        db.execSQL("create table if not exists " + DataBaseHistoryLocation.TABLE_NAME +
                " (DB_COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT, DB_COLUMN_LOCATION TEXT, " +
                "DB_COLUMN_LONGITUDE_WGS84 TEXT NOT NULL, DB_COLUMN_LATITUDE_WGS84 TEXT NOT NULL, " +
                "DB_COLUMN_TIMESTAMP BIGINT NOT NULL, DB_COLUMN_LONGITUDE_CUSTOM TEXT NOT NULL, " +
                "DB_COLUMN_LATITUDE_CUSTOM TEXT NOT NULL)");
        db.execSQL("create table if not exists " + DataBaseFavorite.TABLE_NAME +
                " (DB_COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT, DB_COLUMN_NAME TEXT NOT NULL, " +
                "DB_COLUMN_ADDRESS TEXT, DB_COLUMN_LONGITUDE TEXT NOT NULL, DB_COLUMN_LATITUDE TEXT NOT NULL, " +
                "DB_COLUMN_TIMESTAMP BIGINT NOT NULL)");
        db.execSQL("create table if not exists " + DataBaseRoute.TABLE_NAME +
                " (DB_COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT, DB_COLUMN_NAME TEXT NOT NULL, " +
                "DB_COLUMN_POINTS TEXT NOT NULL, DB_COLUMN_TIMESTAMP BIGINT NOT NULL)");
        db.execSQL("create table if not exists " + DataBaseHistorySearch.TABLE_NAME +
                " (DB_COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT, DB_COLUMN_KEY TEXT NOT NULL, " +
                "DB_COLUMN_DESCRIPTION TEXT, DB_COLUMN_TIMESTAMP BIGINT NOT NULL, DB_COLUMN_IS_LOCATION INTEGER NOT NULL, " +
                "DB_COLUMN_LONGITUDE_WGS84 TEXT, DB_COLUMN_LATITUDE_WGS84 TEXT, " +
                "DB_COLUMN_LONGITUDE_CUSTOM TEXT, DB_COLUMN_LATITUDE_CUSTOM TEXT)");

        // 按名称唯一：与旧版“先 delete 再 insert”语义对齐，并由唯一索引兜底并发重复。
        // 旧库若已有重复行（旧版无唯一索引），直接建索引会失败：
        // 先按唯一键去重（保留最新一条）再建
        dedupeBeforeIndex(db, DataBaseFavorite.TABLE_NAME, DataBaseFavorite.DB_COLUMN_NAME);
        dedupeBeforeIndex(db, DataBaseRoute.TABLE_NAME, DataBaseRoute.DB_COLUMN_NAME);
        dedupeBeforeIndex(db, DataBaseHistorySearch.TABLE_NAME, DataBaseHistorySearch.DB_COLUMN_KEY);

        db.execSQL("create unique index if not exists idx_fav_name on " + DataBaseFavorite.TABLE_NAME + "(" + DataBaseFavorite.DB_COLUMN_NAME + ")");
        db.execSQL("create unique index if not exists idx_route_name on " + DataBaseRoute.TABLE_NAME + "(" + DataBaseRoute.DB_COLUMN_NAME + ")");
        db.execSQL("create unique index if not exists idx_search_key on " + DataBaseHistorySearch.TABLE_NAME + "(" + DataBaseHistorySearch.DB_COLUMN_KEY + ")");

        // 历史位置表允许同坐标多条（与旧版行为一致），不加唯一索引，仅建时间索引供过期清理
        db.execSQL("create index if not exists idx_hisl_ts on " + DataBaseHistoryLocation.TABLE_NAME + "(" + DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP + ")");
    }

    /** 建唯一索引前的防御性去重：同 key 只保留 id 最大（最新）一条 */
    private static void dedupeBeforeIndex(SQLiteDatabase db, String table, String keyColumn) {
        try {
            db.execSQL("delete from " + table + " where " + DataBaseFavorite.DB_COLUMN_ID +
                    " not in (select max(" + DataBaseFavorite.DB_COLUMN_ID + ") from " + table +
                    " group by " + keyColumn + ")");
        } catch (Exception e) {
            android.util.Log.w("AnyGoDatabase", "去重失败: " + table + " - " + e.getMessage());
        }
    }

    private static void migrateLegacyDatabases(Context context, SQLiteDatabase db) {
        // 旧库文件名 -> 新库表名
        Map<String, String> legacy = new LinkedHashMap<>();
        legacy.put("HistoryLocation.db", DataBaseHistoryLocation.TABLE_NAME);
        legacy.put("Favorites.db", DataBaseFavorite.TABLE_NAME);
        legacy.put("Routes.db", DataBaseRoute.TABLE_NAME);
        legacy.put("HistorySearch.db", DataBaseHistorySearch.TABLE_NAME);

        for (Map.Entry<String, String> entry : legacy.entrySet()) {
            java.io.File legacyFile = context.getDatabasePath(entry.getKey());
            if (!legacyFile.exists()) {
                continue;
            }
            try {
                String alias = "legacy";
                db.execSQL("attach database '" + legacyFile.getAbsolutePath() + "' as " + alias);
                copyTable(db, alias, entry.getKey(), entry.getValue());
                db.execSQL("detach database " + alias);

                // 重命名留底：下次启动不再迁移；失败也仅记日志，旧库仍在但不影响新库
                java.io.File migrated = new java.io.File(legacyFile.getParentFile(), entry.getKey() + ".migrated");
                if (migrated.exists() && !migrated.delete()) {
                    continue;
                }
                if (!legacyFile.renameTo(migrated)) {
                    android.util.Log.w("AnyGoDatabase", "旧库重命名失败: " + legacyFile);
                }
            } catch (Exception e) {
                android.util.Log.e("AnyGoDatabase", "旧库迁移失败: " + entry.getKey() + " - " + e);
                com.elvishew.xlog.XLog.e("AnyGoDatabase: 迁移失败 " + entry.getKey() + " - " + e.getMessage());
                try {
                    db.execSQL("detach database legacy");
                } catch (Exception ignored) {
                    // 未 attach 成功
                }
            }
        }

        // 历史位置表允许同坐标多条（旧版行为一致），不去重
    }

    /** 整表拷贝：列名显式列出，两库 schema 一致；新表已有数据时跳过（防重复迁移） */
    private static void copyTable(SQLiteDatabase db, String alias, String legacyName, String tableName) {
        android.database.Cursor count = db.rawQuery(
                "select count(*) from " + alias + "." + legacyName, null);
        int legacyRows = 0;
        if (count.moveToFirst()) {
            legacyRows = count.getInt(0);
        }
        count.close();
        if (legacyRows == 0) {
            return;
        }

        android.database.Cursor cols = db.rawQuery(
                "pragma " + alias + ".table_info(" + legacyName + ")", null);
        StringBuilder names = new StringBuilder();
        while (cols.moveToNext()) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(cols.getString(1));
        }
        cols.close();

        // 新表已有数据视为已迁移过，避免重复插入
        android.database.Cursor existing = db.rawQuery("select count(*) from " + tableName, null);
        boolean hasData = false;
        if (existing.moveToFirst()) {
            hasData = existing.getInt(0) > 0;
        }
        existing.close();
        if (hasData) {
            return;
        }

        db.execSQL("insert into " + tableName + " (" + names + ") " +
                "select " + names + " from " + alias + "." + legacyName);
    }
}