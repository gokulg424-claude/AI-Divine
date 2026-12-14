package com.ytstats.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Minimal YouTube Data API v3 client (no libraries). */
public class YouTubeApi {
    private static final String BASE = "https://www.googleapis.com/youtube/v3/";

    public static class Channel {
        public String id, title, handle, thumbUrl, uploadsId;
        public long subs, views, videos;
        public boolean hiddenSubs;
    }

    public static class Video {
        public String id, title, published;
        public long views, likes, comments;
    }

    /** Accepts @handle, handle, UC… channel id, or any youtube.com channel link. */
    static String normalize(String s) {
        s = s.trim();
        int i;
        if ((i = s.indexOf("/channel/")) >= 0) s = s.substring(i + 9);
        else if ((i = s.indexOf("/@")) >= 0) s = s.substring(i + 1);
        int j = s.indexOf('/');
        if (j >= 0) s = s.substring(0, j);
        j = s.indexOf('?');
        if (j >= 0) s = s.substring(0, j);
        return s;
    }

    public static Channel fetchChannel(String key, String input) throws Exception {
        String q = normalize(input);
        if (q.isEmpty()) throw new Exception("Enter a channel handle, ID or link");
        String sel = (q.startsWith("UC") && q.length() == 24)
                ? "id=" + enc(q)
                : "forHandle=" + enc(q.startsWith("@") ? q : "@" + q);
        JSONObject res = new JSONObject(get(BASE + "channels?part=snippet,statistics,contentDetails&" + sel + "&key=" + enc(key)));
        JSONArray items = res.optJSONArray("items");
        if (items == null || items.length() == 0) throw new Exception("Channel not found: " + input);
        JSONObject it = items.getJSONObject(0);
        JSONObject sn = it.getJSONObject("snippet");
        JSONObject st = it.getJSONObject("statistics");
        Channel c = new Channel();
        c.id = it.getString("id");
        c.title = sn.optString("title");
        c.handle = sn.optString("customUrl");
        JSONObject th = sn.optJSONObject("thumbnails");
        if (th != null) {
            JSONObject t = th.optJSONObject("medium");
            if (t == null) t = th.optJSONObject("default");
            if (t != null) c.thumbUrl = t.optString("url");
        }
        c.hiddenSubs = st.optBoolean("hiddenSubscriberCount", false);
        c.subs = st.optLong("subscriberCount", 0);
        c.views = st.optLong("viewCount", 0);
        c.videos = st.optLong("videoCount", 0);
        JSONObject cd = it.optJSONObject("contentDetails");
        if (cd != null && cd.optJSONObject("relatedPlaylists") != null)
            c.uploadsId = cd.getJSONObject("relatedPlaylists").optString("uploads");
        return c;
    }

    public static List<Video> fetchLatestVideos(String key, String uploadsId, int max) throws Exception {
        List<Video> out = new ArrayList<>();
        if (uploadsId == null || uploadsId.isEmpty()) return out;
        JSONObject pl = new JSONObject(get(BASE + "playlistItems?part=contentDetails&maxResults=" + max
                + "&playlistId=" + enc(uploadsId) + "&key=" + enc(key)));
        JSONArray items = pl.optJSONArray("items");
        if (items == null || items.length() == 0) return out;
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            if (i > 0) ids.append(',');
            ids.append(items.getJSONObject(i).getJSONObject("contentDetails").getString("videoId"));
        }
        JSONObject vr = new JSONObject(get(BASE + "videos?part=snippet,statistics&id=" + enc(ids.toString()) + "&key=" + enc(key)));
        JSONArray vs = vr.optJSONArray("items");
        if (vs == null) return out;
        for (int i = 0; i < vs.length(); i++) {
            JSONObject v = vs.getJSONObject(i);
            JSONObject sn = v.getJSONObject("snippet");
            JSONObject st = v.optJSONObject("statistics");
            Video x = new Video();
            x.id = v.getString("id");
            x.title = sn.optString("title");
            x.published = sn.optString("publishedAt");
            if (st != null) {
                x.views = st.optLong("viewCount", 0);
                x.likes = st.optLong("likeCount", 0);
                x.comments = st.optLong("commentCount", 0);
            }
            out.add(x);
        }
        return out;
    }

    public static Bitmap downloadBitmap(String url, int size) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            InputStream in = c.getInputStream();
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            if (b == null) return null;
            return Bitmap.createScaledBitmap(b, size, size, true);
        } catch (Exception e) {
            return null;
        }
    }

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = read(in);
        if (code >= 400) {
            String msg = body;
            try {
                msg = new JSONObject(body).getJSONObject("error").getString("message");
            } catch (Exception ignored) { }
            throw new Exception("YouTube API error " + code + ": " + msg);
        }
        return body;
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}
