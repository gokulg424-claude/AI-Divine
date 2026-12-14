package com.ytstats.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Date;

/** Home-screen widget: subscribers, views, videos, 24h growth. Tap ⟳ to refresh, tap elsewhere to open the app. */
public class StatsWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.ytstats.app.WIDGET_REFRESH";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, build(ctx, false));
        refreshInBackground(ctx, goAsync());
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            for (int id : ids(ctx)) mgr.updateAppWidget(id, build(ctx, true));
            refreshInBackground(ctx, goAsync());
            return;
        }
        super.onReceive(ctx, intent);
    }

    private static void refreshInBackground(Context ctx, PendingResult pr) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                if (Store.configured(app)) Store.refreshNow(app);
            } catch (Exception ignored) {
                // error is saved in Store and shown on the widget
            } finally {
                updateAll(app);
                if (pr != null) pr.finish();
            }
        }).start();
    }

    private static int[] ids(Context ctx) {
        return AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, StatsWidget.class));
    }

    public static void updateAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        RemoteViews rv = build(ctx, false);
        for (int id : ids(ctx)) mgr.updateAppWidget(id, rv);
    }

    static RemoteViews build(Context ctx, boolean refreshing) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget);

        Intent open = new Intent(ctx, MainActivity.class);
        rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        Intent refresh = new Intent(ctx, StatsWidget.class).setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.w_refresh, PendingIntent.getBroadcast(ctx, 1, refresh,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        if (!Store.configured(ctx) || !Store.hasStats(ctx)) {
            rv.setTextViewText(R.id.w_title, "YT Stats");
            rv.setTextViewText(R.id.w_subs, "—");
            rv.setTextViewText(R.id.w_views, "");
            rv.setTextViewText(R.id.w_videos, "");
            rv.setViewVisibility(R.id.w_delta, View.GONE);
            rv.setTextViewText(R.id.w_updated, Store.configured(ctx) ? (refreshing ? "Refreshing…" : "Tap ⟳ to load") : "Tap to set up");
            rv.setImageViewResource(R.id.w_avatar, R.drawable.ic_play);
            return rv;
        }

        rv.setTextViewText(R.id.w_title, Store.title(ctx));
        rv.setTextViewText(R.id.w_subs, Store.subsText(ctx));
        long tv = Store.totalViews(ctx);
        rv.setTextViewText(R.id.w_views, tv >= 0
                ? "👁 " + Fmt.shortNum(tv) + " views"
                : "👁 " + Fmt.shortNum(Store.recentViews(ctx)) + " recent views");
        rv.setTextViewText(R.id.w_videos, "▶ " + Store.videosText(ctx) + " videos");

        String d = Store.deltaText(ctx);
        rv.setViewVisibility(R.id.w_delta, d.isEmpty() ? View.GONE : View.VISIBLE);
        rv.setTextViewText(R.id.w_delta, d);

        String err = Store.error(ctx);
        String upd;
        if (refreshing) upd = "Refreshing…";
        else if (err != null) upd = "⚠ " + err;
        else upd = "Updated " + DateFormat.getTimeFormat(ctx).format(new Date(Store.updatedAt(ctx)));
        rv.setTextViewText(R.id.w_updated, upd);

        Bitmap a = Store.avatar(ctx);
        if (a != null) rv.setImageViewBitmap(R.id.w_avatar, a);
        else rv.setImageViewResource(R.id.w_avatar, R.drawable.ic_play);
        return rv;
    }
}
