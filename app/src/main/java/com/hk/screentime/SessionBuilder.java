package com.hk.screentime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns raw Android usage events into app sessions. Time is counted only while
 * the screen is ON and the phone is UNLOCKED. Plain Java so it can be tested.
 */
public class SessionBuilder {
    // Same numbers as android.app.usage.UsageEvents.Event
    public static final int RESUMED = 1, PAUSED = 2, SCREEN_ON = 15, SCREEN_OFF = 16,
            LOCKED = 17, UNLOCKED = 18, SHUTDOWN = 26, STARTUP = 27;

    /** Two pieces of the same app closer than this are one session (screen changes inside an app). */
    private static final long MERGE_GAP_MS = 1500;

    public static class Event {
        final int type; final long time; final String pkg, cls;
        public Event(int type, long time, String pkg, String cls) {
            this.type = type; this.time = time; this.pkg = pkg; this.cls = cls;
        }
    }

    public static class Session {
        public final String pkg; public final long start; public long end;
        public Session(String pkg, long start, long end) {
            this.pkg = pkg; this.start = start; this.end = end;
        }
    }

    /** @param events in time order. @param now used to close a session that is still running. */
    public static List<Session> build(List<Event> events, long now) {
        List<Session> out = new ArrayList<>();
        Set<String> resumed = new HashSet<>();   // visible screens of the front app
        String front = null, openPkg = null;
        long openStart = 0, last = 0;
        boolean screenOn = true, locked = false;

        for (Event e : events) {
            if (e.type == STARTUP) {
                // Phone may have died without a shutdown event: never count the powered-off gap.
                if (openPkg != null) { add(out, openPkg, openStart, last); openPkg = null; }
                front = null; resumed.clear(); screenOn = true; locked = false;
            }
            switch (e.type) {
                case RESUMED:
                    if (!e.pkg.equals(front)) { front = e.pkg; resumed.clear(); }
                    resumed.add(String.valueOf(e.cls));
                    break;
                case PAUSED:
                    if (e.pkg.equals(front)) {
                        resumed.remove(String.valueOf(e.cls));
                        if (resumed.isEmpty()) front = null;
                    }
                    break;
                case SCREEN_ON:  screenOn = true;  break;
                case SCREEN_OFF: screenOn = false; break;
                case LOCKED:     locked = true;    break;
                case UNLOCKED:   locked = false;   break;
                case SHUTDOWN:   front = null; resumed.clear(); break;
                default: break;
            }
            String active = (screenOn && !locked) ? front : null;
            if (openPkg != null && !openPkg.equals(active)) {
                add(out, openPkg, openStart, e.time);
                openPkg = null;
            }
            if (openPkg == null && active != null) { openPkg = active; openStart = e.time; }
            last = e.time;
        }
        if (openPkg != null) add(out, openPkg, openStart, now);
        return out;
    }

    private static void add(List<Session> out, String pkg, long start, long end) {
        if (end <= start) return;
        if (!out.isEmpty()) {
            Session p = out.get(out.size() - 1);
            if (p.pkg.equals(pkg) && start - p.end <= MERGE_GAP_MS) { p.end = end; return; }
        }
        out.add(new Session(pkg, start, end));
    }
}
