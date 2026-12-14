package com.ytstats.app;

import android.text.Html;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stats without an API key: the public channel page + YouTube's official RSS feed. */
public class YouTubePublic {

    public static class Page {
        public String id, title, handle, avatarUrl, subsText, videosText;
    }

    /** Accepts a channel link, @handle, or UC… channel id. */
    static String pageUrl(String input) {
        String s = input.trim();
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int i = s.indexOf("youtube.com/");
        if (i >= 0) {
            String path = s.substring(i + "youtube.com/".length());
            String[] parts = path.split("/");
            String p = parts[0];
            if ((p.equals("channel") || p.equals("c") || p.equals("user")) && parts.length > 1) p = p + "/" + parts[1];
            return "https://www.youtube.com/" + p + "?hl=en";
        }
        if (s.startsWith("UC") && s.length() == 24) return "https://www.youtube.com/channel/" + s + "?hl=en";
        if (!s.startsWith("@")) s = "@" + s;
        return "https://www.youtube.com/" + s + "?hl=en";
    }

    public static Page fetchPage(String input) throws Exception {
        if (input.trim().isEmpty()) throw new Exception("Enter a channel link or @handle");
        String html;
        try {
            html = get(pageUrl(input));
        } catch (java.io.FileNotFoundException e) {
            throw new Exception("Channel not found: " + input);
        }
        Page p = new Page();
        p.id = find(html, "\"externalId\":\"(UC[^\"]+)\"");
        if (p.id == null) p.id = find(html, "<meta property=\"og:url\" content=\"https://www.youtube.com/channel/(UC[^\"]+)\"");
        if (p.id == null) throw new Exception("Couldn't read this channel page. Check the link.");
        p.title = unescape(find(html, "<meta property=\"og:title\" content=\"([^\"]*)\""));
        p.avatarUrl = find(html, "<meta property=\"og:image\" content=\"([^\"]*)\"");
        if (p.avatarUrl != null) p.avatarUrl = unescape(p.avatarUrl).replace("=s900", "=s176");
        String vanity = find(html, "\"vanityChannelUrl\":\"[^\"]*/(@[^\"/]+)\"");
        p.handle = vanity != null ? vanity : "";
        p.subsText = find(html, "\"content\":\"([0-9.,]+[KMB]?) subscribers?\"");
        if (p.subsText == null) p.subsText = find(html, "\"subscriberCountText\":\\{\"simpleText\":\"([0-9.,]+[KMB]?) subscribers?\"");
        p.videosText = find(html, "\"content\":\"([0-9.,]+[KMB]?) videos?\"");
        return p;
    }

    public static List<YouTubeApi.Video> fetchFeed(String channelId) throws Exception {
        String xml = get("https://www.youtube.com/feeds/videos.xml?channel_id=" + channelId);
        List<YouTubeApi.Video> out = new ArrayList<>();
        XmlPullParser xp = Xml.newPullParser();
        xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        xp.setInput(new StringReader(xml));
        YouTubeApi.Video cur = null;
        int ev;
        while ((ev = xp.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = xp.getName();
                if ("entry".equals(n)) {
                    cur = new YouTubeApi.Video();
                } else if (cur != null) {
                    if ("yt:videoId".equals(n)) cur.id = xp.nextText();
                    else if ("title".equals(n)) cur.title = xp.nextText();
                    else if ("published".equals(n)) cur.published = xp.nextText();
                    else if ("media:statistics".equals(n)) cur.views = toLong(xp.getAttributeValue(null, "views"));
                    else if ("media:starRating".equals(n)) cur.likes = toLong(xp.getAttributeValue(null, "count"));
                }
            } else if (ev == XmlPullParser.END_TAG && "entry".equals(xp.getName()) && cur != null) {
                if (cur.id != null) out.add(cur);
                cur = null;
            }
        }
        return out;
    }

    /** "46.9M" → 46900000, "1,234" → 1234. */
    public static long parseCount(String s) {
        if (s == null) return 0;
        s = s.replace(",", "").trim();
        double mult = 1;
        if (s.endsWith("K")) mult = 1e3;
        else if (s.endsWith("M")) mult = 1e6;
        else if (s.endsWith("B")) mult = 1e9;
        if (mult > 1) s = s.substring(0, s.length() - 1);
        try {
            return Math.round(Double.parseDouble(s) * mult);
        } catch (Exception e) {
            return 0;
        }
    }

    private static long toLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String unescape(String s) {
        if (s == null) return "";
        return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
    }

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36");
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Cookie", "SOCS=CAI");
        int code = c.getResponseCode();
        if (code == 404) throw new java.io.FileNotFoundException(url);
        if (code >= 400) throw new Exception("YouTube returned error " + code);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
