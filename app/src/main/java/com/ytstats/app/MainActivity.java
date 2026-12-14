package com.ytstats.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;
import java.util.List;

public class MainActivity extends Activity {
    private EditText apiKey, channel;
    private View setupCard, statsCard, videosHeader;
    private TextView status, title, handle, subs, subsExact, views, videos, delta, updated;
    private ImageView avatar;
    private LinearLayout videoList;
    private Button refreshBtn;
    private boolean loading;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        apiKey = findViewById(R.id.apiKey);
        channel = findViewById(R.id.channel);
        setupCard = findViewById(R.id.setupCard);
        statsCard = findViewById(R.id.statsCard);
        videosHeader = findViewById(R.id.videosHeader);
        status = findViewById(R.id.status);
        title = findViewById(R.id.title);
        handle = findViewById(R.id.handle);
        subs = findViewById(R.id.subs);
        subsExact = findViewById(R.id.subsExact);
        views = findViewById(R.id.views);
        videos = findViewById(R.id.videos);
        delta = findViewById(R.id.delta);
        updated = findViewById(R.id.updated);
        avatar = findViewById(R.id.avatar);
        videoList = findViewById(R.id.videoList);
        refreshBtn = findViewById(R.id.refresh);

        apiKey.setText(Store.apiKey(this));
        channel.setText(Store.channel(this));

        findViewById(R.id.save).setOnClickListener(v -> {
            String k = apiKey.getText().toString().trim();
            String ch = channel.getText().toString().trim();
            if (k.isEmpty() || ch.isEmpty()) {
                showStatus("Enter both the API key and a channel.", true);
                return;
            }
            Store.setConfig(this, k, ch);
            hideKeyboard();
            load();
        });
        refreshBtn.setOnClickListener(v -> load());
        findViewById(R.id.change).setOnClickListener(v ->
                setupCard.setVisibility(setupCard.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

        if (Store.configured(this)) {
            setupCard.setVisibility(View.GONE);
            showCached();
            load();
        } else {
            setupCard.setVisibility(View.VISIBLE);
            statsCard.setVisibility(View.GONE);
        }
    }

    private void load() {
        if (loading) return;
        loading = true;
        refreshBtn.setEnabled(false);
        showStatus("Loading…", false);
        new Thread(() -> {
            try {
                YouTubeApi.Channel ch = Store.refreshNow(this);
                List<YouTubeApi.Video> vids = null;
                try {
                    vids = YouTubeApi.fetchLatestVideos(Store.apiKey(this), ch.uploadsId, 5);
                } catch (Exception ignored) { }
                final List<YouTubeApi.Video> fv = vids;
                runOnUiThread(() -> {
                    showStatus(null, false);
                    showCached();
                    showVideos(fv);
                    setupCard.setVisibility(View.GONE);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    showStatus(e.getMessage(), true);
                    setupCard.setVisibility(View.VISIBLE);
                });
            } finally {
                StatsWidget.updateAll(this);
                runOnUiThread(() -> {
                    loading = false;
                    refreshBtn.setEnabled(true);
                });
            }
        }).start();
    }

    private void showCached() {
        if (!Store.hasStats(this)) {
            statsCard.setVisibility(View.GONE);
            return;
        }
        statsCard.setVisibility(View.VISIBLE);
        title.setText(Store.title(this));
        handle.setText(Store.handle(this));
        if (Store.hiddenSubs(this)) {
            subs.setText("Hidden");
            subsExact.setText("This channel hides its subscriber count");
        } else {
            subs.setText(Fmt.shortNum(Store.subs(this)));
            subsExact.setText(Fmt.exact(Store.subs(this)) + " subscribers");
        }
        views.setText(Fmt.shortNum(Store.views(this)));
        videos.setText(Fmt.exact(Store.videos(this)));
        String d = Store.deltaText(this);
        delta.setText(d);
        delta.setVisibility(d.isEmpty() ? View.GONE : View.VISIBLE);
        long t = Store.updatedAt(this);
        updated.setText("Updated " + DateFormat.getMediumDateFormat(this).format(new Date(t))
                + " " + DateFormat.getTimeFormat(this).format(new Date(t)));
        Bitmap a = Store.avatar(this);
        if (a != null) avatar.setImageBitmap(a);
        else avatar.setImageResource(R.drawable.ic_play);
    }

    private void showVideos(List<YouTubeApi.Video> list) {
        videoList.removeAllViews();
        if (list == null || list.isEmpty()) {
            videosHeader.setVisibility(View.GONE);
            return;
        }
        videosHeader.setVisibility(View.VISIBLE);
        float dp = getResources().getDisplayMetrics().density;
        for (YouTubeApi.Video v : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.card_bg);
            int pad = (int) (14 * dp);
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (10 * dp);
            row.setLayoutParams(lp);

            TextView t = new TextView(this);
            t.setText(v.title);
            t.setTextColor(0xFFFFFFFF);
            t.setTextSize(15);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setMaxLines(2);
            row.addView(t);

            TextView s = new TextView(this);
            s.setText(Fmt.shortNum(v.views) + " views  ·  " + Fmt.shortNum(v.likes) + " likes  ·  "
                    + Fmt.shortNum(v.comments) + " comments  ·  " + Fmt.ago(v.published));
            s.setTextColor(0xFFAAAAAA);
            s.setTextSize(13);
            s.setPadding(0, (int) (4 * dp), 0, 0);
            row.addView(s);

            final String id = v.id;
            row.setOnClickListener(x -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://youtu.be/" + id))));
            videoList.addView(row);
        }
    }

    private void showStatus(String msg, boolean error) {
        if (msg == null) {
            status.setVisibility(View.GONE);
            return;
        }
        status.setVisibility(View.VISIBLE);
        status.setText(msg);
        status.setTextColor(error ? 0xFFFF6B6B : 0xFFAAAAAA);
    }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        }
    }
}
