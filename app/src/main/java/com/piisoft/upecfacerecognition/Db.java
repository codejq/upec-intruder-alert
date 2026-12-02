package com.piisoft.upecfacerecognition;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.nio.ByteBuffer;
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

    private Db(Context c) { super(c, "intruder.db", null, 2); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cap(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, file TEXT, lat REAL, lon REAL, acc REAL, attempts INTEGER, status TEXT, error TEXT, tries INTEGER DEFAULT 0, face TEXT)");
        db.execSQL("CREATE TABLE faces(id INTEGER PRIMARY KEY AUTOINCREMENT, person TEXT, emb BLOB, time INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) {
            db.execSQL("ALTER TABLE cap ADD COLUMN face TEXT");
            db.execSQL("CREATE TABLE faces(id INTEGER PRIMARY KEY AUTOINCREMENT, person TEXT, emb BLOB, time INTEGER)");
        }
    }

    // ---- enrolled face templates (numbers only, never images) ----
    public static final class FaceTemplate { public long id; public String person; public float[] embedding; }

    public void addFace(String person, float[] e) {
        ByteBuffer b = ByteBuffer.allocate(e.length * 4);
        for (float f : e) b.putFloat(f);
        ContentValues v = new ContentValues();
        v.put("person", person); v.put("emb", b.array()); v.put("time", System.currentTimeMillis());
        getWritableDatabase().insert("faces", null, v);
    }

    public List<FaceTemplate> faces() {
        List<FaceTemplate> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,person,emb FROM faces", null)) {
            while (c.moveToNext()) {
                FaceTemplate t = new FaceTemplate();
                t.id = c.getLong(0); t.person = c.getString(1);
                ByteBuffer b = ByteBuffer.wrap(c.getBlob(2));
                t.embedding = new float[b.remaining() / 4];
                for (int i = 0; i < t.embedding.length; i++) t.embedding[i] = b.getFloat();
                out.add(t);
            }
        }
        return out;
    }

    /** person -> number of templates */
    public java.util.LinkedHashMap<String, Integer> people() {
        java.util.LinkedHashMap<String, Integer> m = new java.util.LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT person, COUNT(*) FROM faces GROUP BY person ORDER BY MIN(id)", null)) {
            while (c.moveToNext()) m.put(c.getString(0), c.getInt(1));
        }
        return m;
    }

    public void deletePerson(String person) { getWritableDatabase().delete("faces", "person=?", new String[]{person}); }

    public static final class Capture {
        public long id, time; public String file, status, error, face; public double lat, lon, acc; public int attempts, tries;
        public boolean hasLocation() { return lat != 0 || lon != 0; }
        public String mapLink() { return "https://maps.google.com/?q=" + lat + "," + lon; }
    }

    public long add(long time, String file, double lat, double lon, double acc, int attempts, String status, String face) {
        ContentValues v = new ContentValues();
        v.put("face", face);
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
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,time,file,lat,lon,acc,attempts,status,error,tries,face FROM cap" + where + " ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                Capture x = new Capture();
                x.id = c.getLong(0); x.time = c.getLong(1); x.file = c.getString(2); x.lat = c.getDouble(3); x.lon = c.getDouble(4);
                x.acc = c.getDouble(5); x.attempts = c.getInt(6); x.status = c.getString(7); x.error = c.getString(8); x.tries = c.getInt(9); x.face = c.getString(10);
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
