package com.monotorch.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.widget.RemoteViews;

/** Keeps the light alive in the background and shows the control banner. */
public class TorchService extends Service {
    static final String TOGGLE = "com.monotorch.app.TOGGLE";
    static final String LEVEL_UP = "com.monotorch.app.LEVEL_UP";
    static final String LEVEL_DOWN = "com.monotorch.app.LEVEL_DOWN";
    static final String SPEED_UP = "com.monotorch.app.SPEED_UP";
    static final String SPEED_DOWN = "com.monotorch.app.SPEED_DOWN";
    static final String MODE = "com.monotorch.app.MODE";
    static final String SYNC = "com.monotorch.app.SYNC";

    private static final int ID = 1;
    private static final String CHANNEL = "torch";
    private static TorchService running;

    static PendingIntent action(Context c, String action, String source) {
        Intent i = new Intent(c, TorchService.class).setAction(action).putExtra("source", source);
        return PendingIntent.getForegroundService(c, (action + source).hashCode(), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void sync(Context c) {
        boolean wanted = TorchEngine.get(c).isOn() || new Prefs(c).get("banner", false);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (running != null) {
            if (wanted) nm.notify(ID, build(c));
            else running.finish();
        } else if (wanted) {
            try {
                c.startForegroundService(new Intent(c, TorchService.class).setAction(SYNC));
            } catch (RuntimeException notAllowedFromBackground) {
                nm.notify(ID, build(c));
            }
        } else {
            nm.cancel(ID);
        }
    }

    private static void channel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Torch controls",
                NotificationManager.IMPORTANCE_LOW);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    private static Notification build(Context c) {
        channel(c);
        TorchEngine e = TorchEngine.get(c);
        boolean on = e.isOn();
        Profile p = on ? e.live() : new Prefs(c).profile(e.source());
        String title = on ? "Torch ON" : "Torch OFF";

        RemoteViews small = new RemoteViews(c.getPackageName(), R.layout.notification_small);
        RemoteViews big = new RemoteViews(c.getPackageName(), R.layout.notification_big);
        for (RemoteViews v : new RemoteViews[]{small, big}) {
            v.setTextViewText(R.id.status, title + " · " + p.summary());
            v.setTextViewText(R.id.toggle, on ? "OFF" : "ON");
            v.setOnClickPendingIntent(R.id.toggle, action(c, TOGGLE, null));
        }
        big.setOnClickPendingIntent(R.id.mode, action(c, MODE, null));
        big.setOnClickPendingIntent(R.id.levelDown, action(c, LEVEL_DOWN, null));
        big.setOnClickPendingIntent(R.id.levelUp, action(c, LEVEL_UP, null));
        big.setOnClickPendingIntent(R.id.speedDown, action(c, SPEED_DOWN, null));
        big.setOnClickPendingIntent(R.id.speedUp, action(c, SPEED_UP, null));

        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_torch)
                .setContentTitle(title)
                .setContentText(p.summary())
                .setCustomContentView(small)
                .setCustomBigContentView(big)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, build(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, build(this));
        }
        running = this;
        TorchEngine e = TorchEngine.get(this);
        String a = intent == null ? null : intent.getAction();
        if (TOGGLE.equals(a)) {
            String from = intent.getStringExtra("source");
            e.toggle(from == null ? e.source() : from);
        } else if (LEVEL_UP.equals(a)) {
            e.adjust(1, 0, false);
        } else if (LEVEL_DOWN.equals(a)) {
            e.adjust(-1, 0, false);
        } else if (SPEED_UP.equals(a)) {
            e.adjust(0, 1, false);
        } else if (SPEED_DOWN.equals(a)) {
            e.adjust(0, -1, false);
        } else if (MODE.equals(a)) {
            e.adjust(0, 0, true);
        }
        if (!e.isOn() && !new Prefs(this).get("banner", false)) finish();
        return START_NOT_STICKY;
    }

    private void finish() {
        running = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
