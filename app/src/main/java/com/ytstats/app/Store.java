package com.ytstats.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Saved settings, last stats and a history of snapshots for growth deltas. */
public class Store {
    private static final long DAY = 24L * 60 * 60 * 1000;

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ytstats", Context.MODE_PRIVATE);
    }

    public static String apiKey(Context c) { return p(c).getString("apiKey", ""); }
    public static String channel(Context c) { return p(c).getString("channel", ""); }
    public static boolean configured(Context c) { return !apiKey(c).isEmpty() && !channel(c).isEmpty(); }

    public static void setConfig(Context c, String key, String channel) {
        p(c).edit().putString("apiKey", key.trim()).putString("channel", channel.trim()).apply();
    }

    public static boolean hasStats(Context c) { return p(c).contains("subs"); }

    /** Fetches the channel, saves the stats and avatar. Used by the app and the widget. */
    public static YouTubeApi.Channel refreshNow(Context c) throws Exception {
        YouTubeApi.Channel ch;
        try {
            ch = YouTubeApi.fetchChannel(apiKey(c), channel(c));
        } catch (Exception e) {
            p(c).edit().putString("error", e.getMessage()).apply();
            throw e;
        }
        saveStats(c, ch);
        if (ch.thumbUrl != null && !ch.thumbUrl.isEmpty()) {
            Bitmap b = YouTubeApi.downloadBitmap(ch.thumbUrl, 128);
            if (b != null) {
                try (FileOutputStream fo = new FileOutputStream(avatarFile(c))) {
                    b.compress(Bitmap.CompressFormat.PNG, 100, fo);
                } catch (Exception ignored) { }
            }
        }
        return ch;
    }

    static synchronized void saveStats(Context c, YouTubeApi.Channel ch) {
        SharedPreferences sp = p(c);
        long now = System.currentTimeMillis();
        JSONArray snaps;
        try {
            snaps = new JSONArray(sp.getString("snaps", "[]"));
        } catch (Exception e) {
            snaps = new JSONArray();
        }
        if (!ch.id.equals(sp.getString("chId", ""))) {
            snaps = new JSONArray();
            avatarFile(c).delete();
        }
        // Store a snapshot at most every 25 minutes, keep 8 days.
        long lastT = 0;
        if (snaps.length() > 0) lastT = snaps.optJSONArray(snaps.length() - 1).optLong(0);
        if (now - lastT >= 25L * 60 * 1000) {
            JSONArray s = new JSONArray();
            s.put(now); s.put(ch.subs); s.put(ch.views);
            snaps.put(s);
        }
        JSONArray kept = new JSONArray();
        for (int i = 0; i < snaps.length(); i++) {
            JSONArray s = snaps.optJSONArray(i);
            if (s != null && now - s.optLong(0) <= 8 * DAY) kept.put(s);
        }
        sp.edit()
                .putString("chId", ch.id)
                .putString("title", ch.title)
                .putString("handle", ch.handle)
                .putString("uploadsId", ch.uploadsId)
                .putLong("subs", ch.subs)
                .putLong("views", ch.views)
                .putLong("videos", ch.videos)
                .putBoolean("hiddenSubs", ch.hiddenSubs)
                .putLong("updatedAt", now)
                .putString("snaps", kept.toString())
                .remove("error")
                .apply();
    }

    public static String title(Context c) { return p(c).getString("title", ""); }
    public static String handle(Context c) { return p(c).getString("handle", ""); }
    public static String uploadsId(Context c) { return p(c).getString("uploadsId", ""); }
    public static long subs(Context c) { return p(c).getLong("subs", 0); }
    public static long views(Context c) { return p(c).getLong("views", 0); }
    public static long videos(Context c) { return p(c).getLong("videos", 0); }
    public static boolean hiddenSubs(Context c) { return p(c).getBoolean("hiddenSubs", false); }
    public static long updatedAt(Context c) { return p(c).getLong("updatedAt", 0); }
    public static String error(Context c) { return p(c).getString("error", null); }

    static File avatarFile(Context c) { return new File(c.getFilesDir(), "avatar.png"); }

    public static Bitmap avatar(Context c) {
        File f = avatarFile(c);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** e.g. "+1.2K subs · +45.6K views in 24h". */
    public static String deltaText(Context c) {
        SharedPreferences sp = p(c);
        if (!sp.contains("subs")) return "";
        long now = System.currentTimeMillis();
        long target = now - DAY;
        JSONArray snaps;
        try {
            snaps = new JSONArray(sp.getString("snaps", "[]"));
        } catch (Exception e) {
            return "";
        }
        if (snaps.length() == 0) return "";
        JSONArray best = null;
        for (int i = 0; i < snaps.length(); i++) {
            JSONArray s = snaps.optJSONArray(i);
            if (s != null && s.optLong(0) <= target) best = s;
        }
        boolean full = best != null;
        if (best == null) best = snaps.optJSONArray(0);
        if (best == null || now - best.optLong(0) < 60L * 60 * 1000)
            return "Tracking growth — check back in an hour";
        long ds = sp.getLong("subs", 0) - best.optLong(1);
        long dv = sp.getLong("views", 0) - best.optLong(2);
        String when = full ? "in 24h"
                : "since " + new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(new Date(best.optLong(0)));
        String subsPart = hiddenSubs(c) ? "" : Fmt.signed(ds) + " subs · ";
        return subsPart + Fmt.signed(dv) + " views " + when;
    }
}
