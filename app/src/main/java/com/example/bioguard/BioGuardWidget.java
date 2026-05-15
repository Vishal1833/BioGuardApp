package com.example.bioguard;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class BioGuardWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {

            // 1. Create an Intent that LOCKS the phone
            // We reuse the AlarmReceiver because it already has the code to "LockNow"
            Intent intent = new Intent(context, AlarmReceiver.class);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);

            // 2. Attach the click to the widget button
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_bioguard);
            views.setOnClickPendingIntent(R.id.widget_button, pendingIntent);

            // 3. Update the widget
            appWidgetManager.updateAppWidget(appWidgetId, views);
        }
    }
}