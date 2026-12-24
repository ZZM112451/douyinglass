package com.cry.earbudtracker;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

public class TodayWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
    }

    public static void updateAll(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            ComponentName comp = new ComponentName(context, TodayWidgetProvider.class);
            int[] ids = manager.getAppWidgetIds(comp);
            if (ids == null || ids.length == 0) return;

            long today = Store.totalMillis(context, Store.startOfToday(),
                    System.currentTimeMillis());
            long totalMin = today / 60000;
            String duration = totalMin >= 60
                    ? (totalMin / 60) + "h " + (totalMin % 60) + "min"
                    : totalMin + "min";
            String cur = Store.currentDevice(context);
            String status = cur != null ? "● 正在使用 " + cur : "等待耳机连接";

            int layoutId = context.getResources().getIdentifier(
                    "widget_today", "layout", context.getPackageName());
            int durId = context.getResources().getIdentifier(
                    "widget_duration", "id", context.getPackageName());
            int statusId = context.getResources().getIdentifier(
                    "widget_status", "id", context.getPackageName());
            if (layoutId == 0) return;

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
            if (durId != 0) views.setTextViewText(durId, duration);
            if (statusId != 0) views.setTextViewText(statusId, status);
            Intent open = new Intent(context, MainActivity.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            views.setOnClickPendingIntent(durId,
                    PendingIntent.getActivity(context, 0, open, flags));
            manager.updateAppWidget(ids, views);
        } catch (Exception ignored) {
        }
    }
}
