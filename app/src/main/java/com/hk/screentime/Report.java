package com.hk.screentime;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Day / week / month totals from stored sessions. Sessions crossing midnight are split. */
public class Report {
    public static class AppTotal { public long ms; public int opens; }

    public LocalDate first, last;                       // inclusive
    public long total;
    public long[] bars;                                 // day: 24 hours, otherwise one per date
    public final Map<String, AppTotal> apps = new LinkedHashMap<>();
    public final List<SessionBuilder.Session> timeline = new ArrayList<>(); // day view only

    /** @param range "day", "week" or "month". @param offset 0 = current, -1 = previous ... */
    public static LocalDate[] period(String range, int offset, LocalDate today) {
        if ("week".equals(range)) {
            LocalDate mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset);
            return new LocalDate[]{mon, mon.plusDays(6)};
        }
        if ("month".equals(range)) {
            LocalDate one = today.withDayOfMonth(1).plusMonths(offset);
            return new LocalDate[]{one, one.plusMonths(1).minusDays(1)};
        }
        LocalDate d = today.plusDays(offset);
        return new LocalDate[]{d, d};
    }

    public static long startMillis(LocalDate d, ZoneId zone) {
        return d.atStartOfDay(zone).toInstant().toEpochMilli();
    }

    public static Report make(List<SessionBuilder.Session> sessions, String range,
                              LocalDate first, LocalDate last, ZoneId zone) {
        Report r = new Report();
        r.first = first; r.last = last;
        boolean day = "day".equals(range);
        r.bars = new long[day ? 24 : (int) ChronoUnit.DAYS.between(first, last) + 1];
        long from = startMillis(first, zone), to = startMillis(last.plusDays(1), zone);

        for (SessionBuilder.Session s : sessions) {
            long a = Math.max(s.start, from), b = Math.min(s.end, to);
            if (b <= a) continue;
            AppTotal t = r.apps.computeIfAbsent(s.pkg, k -> new AppTotal());
            t.ms += b - a; t.opens++; r.total += b - a;
            if (day) r.timeline.add(new SessionBuilder.Session(s.pkg, a, b));
            while (a < b) {                              // spread over hour or date bars
                ZonedDateTime z = Instant.ofEpochMilli(a).atZone(zone);
                long next = (day ? z.truncatedTo(ChronoUnit.HOURS).plusHours(1)
                                 : z.toLocalDate().plusDays(1).atStartOfDay(zone))
                        .toInstant().toEpochMilli();
                int i = day ? z.getHour() : (int) ChronoUnit.DAYS.between(first, z.toLocalDate());
                long cut = Math.min(b, next);
                r.bars[i] += cut - a;
                a = cut;
            }
        }
        return r;
    }
}
