package dev.rivervalley.landlord.core;

import java.time.Instant;
import java.time.ZoneOffset;

/** Wall clock in seconds. Work in thirds of a second so offline catch-up never rounds away. */
public final class Time {
    private Time() {}

    public static final int MINUTE = 60, HOUR = 3600, DAY = 86400;
    public static final int MINUTE_WORK = 3 * MINUTE, HOUR_WORK = 3 * HOUR;
    public static final long NEVER = Long.MAX_VALUE / 4;

    public static long monthsAfter(long start, int months) {
        return Instant.ofEpochSecond(start).atZone(ZoneOffset.UTC).plusMonths(months).toEpochSecond();
    }

    public static long secondsFor(long remaining, int rate) {
        return Math.max(1, (remaining + rate - 1) / rate);
    }

    public static String duration(long seconds) {
        if (seconds <= 0) return "现在";
        if (seconds < 60) return seconds + "秒";
        if (seconds < HOUR) return seconds / MINUTE + "分" + seconds % MINUTE + "秒";
        if (seconds < DAY) return seconds / HOUR + "时" + seconds / MINUTE % 60 + "分";
        return seconds / DAY + "天" + seconds / HOUR % 24 + "时";
    }
}
