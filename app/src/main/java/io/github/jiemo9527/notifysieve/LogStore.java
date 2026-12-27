package io.github.jiemo9527.notifysieve;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 本机通知记录，只保留最近 MAX_ROWS 条。 */
final class LogStore extends SQLiteOpenHelper {
    static final int MAX_ROWS = 2000;

    static final class Entry {
        long time;
        String pkg;
        String channel;
        String title;
        String text;
        boolean blocked;
        String reason;
        String rule;
    }

    private static LogStore instance;

    static synchronized LogStore get(Context c) {
        if (instance == null) instance = new LogStore(c.getApplicationContext());
        return instance;
    }

    private LogStore(Context c) {
        super(c, "logs.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE logs(_id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, pkg TEXT,"
                + " channel TEXT, title TEXT, text TEXT, blocked INTEGER, reason TEXT, rule TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
    }

    void add(ContentValues[] values) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (ContentValues v : values) db.insertOrThrow("logs", null, v);
            db.execSQL("DELETE FROM logs WHERE _id <= (SELECT MAX(_id) FROM logs) - " + MAX_ROWS);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<Entry> recent() {
        List<Entry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT time,pkg,channel,title,text,blocked,reason,rule FROM logs ORDER BY _id DESC", null)) {
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.time = c.getLong(0);
                e.pkg = c.getString(1);
                e.channel = c.getString(2);
                e.title = c.getString(3);
                e.text = c.getString(4);
                e.blocked = c.getInt(5) == 1;
                e.reason = c.getString(6);
                e.rule = c.getString(7);
                out.add(e);
            }
        }
        return out;
    }

    void clear() {
        getWritableDatabase().delete("logs", null, null);
    }
}
