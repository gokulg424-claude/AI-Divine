package com.ytstats.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Saved settings, last stats, cached video list and snapshots for growth. */
public class Store {
    private static final long DAY = 24L * 60 * 60 * 1000;

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("ytstats", Context.MODE_PRIVATE);
    }

    public static String apiKey(Context c) { return p(c).getString("apiKey", ""); }
    public static String channel(Context c) { return p(c).getString("channel", ""); }
    public static boolean configured(Context c) { return !channel(c).isEmpty(); }

    public static void setConfig(Context c, String key, String channel) {
        p(c).edit().putString("apiKey", key.trim()).putString("channel", channel.trim()).apply();
    }

    public static boolean hasStats(Context c) { return p(c).contains("chId"); }

    /** Fetches everything, saves it and the avatar. Used by the app and the widget. */
    public static void refreshNow(Context c) throws Exception {
        try {
            YouTubePublic.Page pg = YouTubePublic.fetchPage(channel(c));
            List<YouTubeApi.Video> vids = YouTubePublic.fetchFeed(pg.id);

            boolean hidden = pg.subsText == null;
            long subs = YouTubePublic.parseCount(pg.subsText);
            String subsText = hidden ? "Hidden" : pg.subsText;
            long videos = YouTubePublic.parseCount(pg.videosText);
            String videosText = pg.videosText == null ? "—" : pg.videosText;
            long total = -1;
            boolean exactSubs = false;

            String key = apiKey(c);
            if (!key.isEmpty()) {
                try {
                    YouTubeApi.Channel ch = YouTubeApi.fetchChannel(key, pg.id);
                    total = ch.views;
                    videos = ch.videos;
                    videosText = Fmt.exact(ch.videos);
                    if (!ch.hiddenSubs) {
                        subs = ch.subs;
                        subsText = Fmt.shortNum(ch.subs);
                        exactSubs = true;
                    }
                } catch (Exception ignored) {
                    // key optional: fall back to public numbers
                }
            }
            save(c, pg, vids, subs, subsText, hidden, exactSubs, videos, videosText, total);

            if (pg.avatarUrl != null && !pg.avatarUrl.isEmpty()) {
                Bitmap b = YouTubeApi.downloadBitmap(pg.avatarUrl, 128);
                if (b != null) {
                    try (FileOutputStream fo = new FileOutputStream(avatarFile(c))) {
                        b.compress(Bitmap.CompressFormat.PNG, 100, fo);
                    } catch (Exception ignored) { }
                }
            }
        } catch (Exception e) {
            p(c).edit().putString("error", e.getMessage()).apply();
            throw e;
        }
    }

    static synchronized void save(Context c, YouTubePublic.Page pg, List<YouTubeApi.Video> vids, long subs,
                                  String subsText, boolean hidden, boolean exactSubs, long videos,
                                  String videosText, long total) throws Exception {
        SharedPreferences sp = p(c);
        long now = System.currentTimeMillis();
        JSONArray snaps;
        try {
            snaps = new JSONArray(sp.getString("snaps2", "[]"));
        } catch (Exception e) {
            snaps = new JSONArray();
        }
        if (!pg.id.equals(sp.getString("chId", ""))) {
            snaps = new JSONArray();
            avatarFile(c).delete();
        }

        JSONArray vj = new JSONArray();
        JSONObject viewMap = new JSONObject();
        for (YouTubeApi.Video v : vids) {
            JSONObject o = new JSONObject();
            o.put("id", v.id);
            o.put("t", v.title == null ? "" : v.title);
            o.put("p", v.published == null ? "" : v.published);
            o.put("v", v.views);
            o.put("l", v.likes);
            vj.put(o);
            viewMap.put(v.id, v.views);
        }

        long lastT = 0;
        if (snaps.length() > 0) lastT = snaps.getJSONObject(snaps.length() - 1).optLong("t");
        if (now - lastT >= 55L * 60 * 1000) {
            JSONObject s = new JSONObject();
            s.put("t", now);
            s.put("s", hidden ? -1 : subs);
            s.put("v", viewMap);
            snaps.put(s);
        }
        JSONArray kept = new JSONArray();
        for (int i = 0; i < snaps.length(); i++) {
            JSONObject s = snaps.optJSONObject(i);
            if (s != null && now - s.optLong("t") <= 3 * DAY) kept.put(s);
        }

        sp.edit()
                .putString("chId", pg.id)
                .putString("title", pg.title)
                .putString("handle", pg.handle)
                .putLong("subs", subs)
                .putString("subsText", subsText)
                .putBoolean("hiddenSubs", hidden)
                .putBoolean("exactSubs", exactSubs)
                .putLong("videos", videos)
                .putString("videosText", videosText)
                .putLong("totalViews", total)
                .putString("vids", vj.toString())
                .putLong("updatedAt", now)
                .putString("snaps2", kept.toString())
                .remove("error")
                .apply();
    }

    public static String title(Context c) { return p(c).getString("title", ""); }
    public static String handle(Context c) { return p(c).getString("handle", ""); }
    public static long subs(Context c) { return p(c).getLong("subs", 0); }
    public static String subsText(Context c) { return p(c).getString("subsText", "—"); }
    public static boolean hiddenSubs(Context c) { return p(c).getBoolean("hiddenSubs", false); }
    public static boolean exactSubs(Context c) { return p(c).getBoolean("exactSubs", false); }
    public static String videosText(Context c) { return p(c).getString("videosText", "—"); }
    public static long totalViews(Context c) { return p(c).getLong("totalViews", -1); }
    public static long updatedAt(Context c) { return p(c).getLong("updatedAt", 0); }
    public static String error(Context c) { return p(c).getString("error", null); }

    public static List<YouTubeApi.Video> videos(Context c) {
        List<YouTubeApi.Video> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("vids", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                YouTubeApi.Video v = new YouTubeApi.Video();
                v.id = o.optString("id");
                v.title = o.optString("t");
                v.published = o.optString("p");
                v.views = o.optLong("v");
                v.likes = o.optLong("l");
                out.add(v);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static long recentViews(Context c) {
        long s = 0;
        for (YouTubeApi.Video v : videos(c)) s += v.views;
        return s;
    }

    public static long recentLikes(Context c) {
        long s = 0;
        for (YouTubeApi.Video v : videos(c)) s += v.likes;
        return s;
    }

    public static YouTubeApi.Video best(Context c) {
        YouTubeApi.Video b = null;
        for (YouTubeApi.Video v : videos(c)) if (b == null || v.views > b.views) b = v;
        return b;
    }

    static File avatarFile(Context c) { return new File(c.getFilesDir(), "avatar.png"); }

    public static Bitmap avatar(Context c) {
        File f = avatarFile(c);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** e.g. "+12.4K views on recent videos · +100 subs in 24h". */
    public static String deltaText(Context c) {
        SharedPreferences sp = p(c);
        if (!sp.contains("chId")) return "";
        long now = System.currentTimeMillis();
        long target = now - DAY;
        JSONArray snaps;
        try {
            snaps = new JSONArray(sp.getString("snaps2", "[]"));
        } catch (Exception e) {
            return "";
        }
        if (snaps.length() == 0) return "";
        JSONObject base = null;
        for (int i = 0; i < snaps.length(); i++) {
            JSONObject s = snaps.optJSONObject(i);
            if (s != null && s.optLong("t") <= target) base = s;
        }
        boolean full = base != null;
        if (base == null) base = snaps.optJSONObject(0);
        if (base == null || now - base.optLong("t") < 60L * 60 * 1000)
            return "Tracking growth — check back in an hour";

        long dv = 0;
        JSONObject bv = base.optJSONObject("v");
        if (bv != null) {
            for (YouTubeApi.Video v : videos(c)) {
                if (bv.has(v.id)) {
                    long d = v.views - bv.optLong(v.id);
                    if (d > 0) dv += d;
                }
            }
        }
        String text = Fmt.signed(dv) + " views on recent videos";
        long bs = base.optLong("s", -1);
        if (bs >= 0 && !hiddenSubs(c)) {
            long ds = subs(c) - bs;
            if (ds != 0) text += " · " + Fmt.signed(ds) + " subs";
        }
        String when = full ? " in 24h"
                : " since " + new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(new Date(base.optLong("t")));
        return text + when;
    }
}
