package com.ytstats.app;

import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;

public class Fmt {
    public static String shortNum(long n) {
        long a = Math.abs(n);
        if (a < 1000) return String.valueOf(n);
        if (a < 1_000_000) return trim(n / 1000.0) + "K";
        if (a < 1_000_000_000) return trim(n / 1_000_000.0) + "M";
        return trim(n / 1_000_000_000.0) + "B";
    }

    private static String trim(double d) {
        String s = Math.abs(d) >= 100 ? String.format(Locale.US, "%.0f", d)
                : Math.abs(d) >= 10 ? String.format(Locale.US, "%.1f", d)
                : String.format(Locale.US, "%.2f", d);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    public static String exact(long n) {
        return NumberFormat.getIntegerInstance().format(n);
    }

    public static String signed(long n) {
        return (n >= 0 ? "+" : "") + shortNum(n);
    }

    public static String ago(String iso) {
        try {
            Duration d = Duration.between(OffsetDateTime.parse(iso).toInstant(), Instant.now());
            long m = d.toMinutes();
            if (m < 60) return m + "m ago";
            long h = d.toHours();
            if (h < 48) return h + "h ago";
            long days = d.toDays();
            if (days < 60) return days + "d ago";
            if (days < 730) return (days / 30) + "mo ago";
            return (days / 365) + "y ago";
        } catch (Exception e) {
            return "";
        }
    }
}
