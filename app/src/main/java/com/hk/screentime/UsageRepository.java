package com.hk.screentime;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads Android usage events, saves sessions on the phone, and builds reports. */
public class UsageRepository extends SQLiteOpenHelper {
    private static final long LOOKBACK_MS = 10L * 24 * 60 * 60 * 1000;
    private static UsageRepository instance;
    private volatile long lastSync;

    private final Context context;
    private final SharedPreferences overrides;

    public static synchronized UsageRepository get(Context c) {
        if (instance == null) instance = new UsageRepository(c.getApplicationContext());
        return instance;
    }

    private UsageRepository(Context c) {
        super(c, "screentime.db", null, 1);
        context = c;
        overrides = c.getSharedPreferences("categories", Context.MODE_PRIVATE);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sessions(start INTEGER PRIMARY KEY, end INTEGER NOT NULL, pkg TEXT NOT NULL)");
        db.execSQL("CREATE TABLE apps(pkg TEXT PRIMARY KEY, label TEXT, syscat INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }

    /** Copies recent usage into our own database, because Android keeps events only for a few days. */
    public synchronized void sync() {
        UsageStatsManager usm = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        UsageEvents events = usm.queryEvents(now - LOOKBACK_MS, now);
        if (events == null) return;
        List<SessionBuilder.Event> list = new ArrayList<>();
        UsageEvents.Event e = new UsageEvents.Event();
        while (events.getNextEvent(e)) {
            list.add(new SessionBuilder.Event(e.getEventType(), e.getTimeStamp(),
                    e.getPackageName(), e.getClassName()));
        }
        List<SessionBuilder.Session> sessions = SessionBuilder.build(list, now);
        if (sessions.isEmpty()) return;

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // Replace everything from the first recomputed session onward; keep older history.
            String first = String.valueOf(sessions.get(0).start);
            db.delete("sessions", "start >= ?", new String[]{first});
            db.execSQL("UPDATE sessions SET end = ? WHERE end > ?", new Object[]{first, first});
            for (SessionBuilder.Session s : sessions) {
                ContentValues v = new ContentValues();
                v.put("start", s.start); v.put("end", s.end); v.put("pkg", s.pkg);
                db.insertWithOnConflict("sessions", null, v, SQLiteDatabase.CONFLICT_REPLACE);
                remember(db, s.pkg);
            }
            db.setTransactionSuccessful();
            lastSync = now;
        } finally {
            db.endTransaction();
        }
    }

    /** Saves the app name so it still shows after the app is uninstalled. */
    private void remember(SQLiteDatabase db, String pkg) {
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            ContentValues v = new ContentValues();
            v.put("pkg", pkg);
            v.put("label", pm.getApplicationLabel(info).toString());
            v.put("syscat", info.category);
            db.insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (PackageManager.NameNotFoundException ignored) { }
    }

    public void setCategory(String pkg, String category) {
        overrides.edit().putString(pkg, category).apply();
    }

    public synchronized String report(String range, int offset) throws JSONException {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate[] p = Report.period(range, offset, today);
        long from = Report.startMillis(p[0], zone), to = Report.startMillis(p[1].plusDays(1), zone);

        SQLiteDatabase db = getReadableDatabase();
        List<SessionBuilder.Session> sessions = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT pkg, start, end FROM sessions WHERE end > ? AND start < ? ORDER BY start",
                new String[]{String.valueOf(from), String.valueOf(to)})) {
            while (c.moveToNext()) {
                sessions.add(new SessionBuilder.Session(c.getString(0), c.getLong(1), c.getLong(2)));
            }
        }
        long oldest = System.currentTimeMillis();
        try (Cursor c = db.rawQuery("SELECT MIN(start) FROM sessions", null)) {
            if (c.moveToFirst() && !c.isNull(0)) oldest = c.getLong(0);
        }
        LocalDate oldestDate = Instant.ofEpochMilli(oldest).atZone(zone).toLocalDate();

        Report r = Report.make(sessions, range, p[0], p[1], zone);
        JSONObject out = new JSONObject();
        out.put("range", range);
        out.put("first", r.first.toString());
        out.put("last", r.last.toString());
        out.put("today", today.toString());
        out.put("oldest", oldestDate.toString());
        out.put("total", r.total);
        out.put("synced", lastSync);
        JSONArray bars = new JSONArray();
        for (long b : r.bars) bars.put(b);
        out.put("bars", bars);

        JSONArray apps = new JSONArray();
        for (Map.Entry<String, Report.AppTotal> a : r.apps.entrySet()) {
            String pkg = a.getKey(), label = pkg;
            int syscat = -1;
            try (Cursor c = db.rawQuery("SELECT label, syscat FROM apps WHERE pkg = ?", new String[]{pkg})) {
                if (c.moveToFirst()) { label = c.getString(0); syscat = c.getInt(1); }
            }
            JSONObject o = new JSONObject();
            o.put("pkg", pkg);
            o.put("name", label);
            o.put("category", overrides.getString(pkg, Categories.of(pkg, syscat)));
            o.put("ms", a.getValue().ms);
            o.put("opens", a.getValue().opens);
            apps.put(o);
        }
        out.put("apps", apps);

        JSONArray timeline = new JSONArray();
        for (SessionBuilder.Session s : r.timeline) {
            timeline.put(new JSONObject().put("pkg", s.pkg).put("start", s.start).put("end", s.end));
        }
        out.put("timeline", timeline);
        return out.toString();
    }
}
