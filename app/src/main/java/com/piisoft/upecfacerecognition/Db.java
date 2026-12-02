package com.piisoft.upecfacerecognition;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Captured intruder photos (files stay in the app's private storage). */
public final class Db extends SQLiteOpenHelper {
    public static final String PENDING = "pending", SENT = "sent", FAILED = "failed", LOCAL = "local";
    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) { super(c, "intruder.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cap(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, file TEXT, lat REAL, lon REAL, acc REAL, attempts INTEGER, status TEXT, error TEXT, tries INTEGER DEFAULT 0)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    public static final class Capture {
        public long id, time; public String file, status, error; public double lat, lon, acc; public int attempts, tries;
        public boolean hasLocation() { return lat != 0 || lon != 0; }
        public String mapLink() { return "https://maps.google.com/?q=" + lat + "," + lon; }
    }

    public long add(long time, String file, double lat, double lon, double acc, int attempts, String status) {
        ContentValues v = new ContentValues();
        v.put("time", time); v.put("file", file); v.put("lat", lat); v.put("lon", lon); v.put("acc", acc);
        v.put("attempts", attempts); v.put("status", status);
        return getWritableDatabase().insert("cap", null, v);
    }

    public void setStatus(long id, String status, String error) {
        getWritableDatabase().execSQL("UPDATE cap SET status=?, error=?, tries=tries+1 WHERE id=?", new Object[]{status, error, id});
    }

    public List<Capture> list(String onlyStatus) {
        List<Capture> out = new ArrayList<>();
        String where = onlyStatus == null ? "" : " WHERE status='" + onlyStatus + "'";
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,time,file,lat,lon,acc,attempts,status,error,tries FROM cap" + where + " ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                Capture x = new Capture();
                x.id = c.getLong(0); x.time = c.getLong(1); x.file = c.getString(2); x.lat = c.getDouble(3); x.lon = c.getDouble(4);
                x.acc = c.getDouble(5); x.attempts = c.getInt(6); x.status = c.getString(7); x.error = c.getString(8); x.tries = c.getInt(9);
                out.add(x);
            }
        }
        return out;
    }

    public void delete(Capture x) {
        if (x.file != null) new File(x.file).delete();
        getWritableDatabase().delete("cap", "id=?", new String[]{String.valueOf(x.id)});
    }

    public void deleteAll() { for (Capture x : list(null)) delete(x); }
}
