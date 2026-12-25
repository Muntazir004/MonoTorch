package com.monotorch.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;

/** Home screen widget: one tap uses the widget's own light settings. */
public class TorchWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, views(c));
    }

    static void refresh(Context c) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        int[] ids = manager.getAppWidgetIds(new ComponentName(c, TorchWidget.class));
        for (int id : ids) manager.updateAppWidget(id, views(c));
    }

    private static RemoteViews views(Context c) {
        boolean on = TorchEngine.get(c).isOn();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.toggle, on ? "TORCH ON" : "TORCH OFF");
        v.setInt(R.id.toggle, "setBackgroundResource", on ? R.drawable.chip_on : R.drawable.chip);
        v.setTextColor(R.id.toggle, on ? Color.BLACK : Color.WHITE);
        v.setTextViewText(R.id.info, new Prefs(c).profile(Prefs.WIDGET).summary());
        v.setOnClickPendingIntent(R.id.toggle, TorchService.action(c, TorchService.TOGGLE, Prefs.WIDGET));
        Intent settings = new Intent(c, MainActivity.class)
                .putExtra("tab", 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(R.id.settings, PendingIntent.getActivity(c, 2, settings,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
