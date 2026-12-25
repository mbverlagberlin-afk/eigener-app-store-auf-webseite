package de.onemultimedia.holdirapps;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Benachrichtigungen. */
final class Melder {
    static final String LADEN = "laden", NEUES = "neues";

    private Melder() {}

    static NotificationManager amt(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(LADEN, "Downloads", NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel(NEUES, "Neue Apps und Updates", NotificationManager.IMPORTANCE_DEFAULT));
        return m;
    }

    static Notification baue(Context c, String kanal, String titel, String text, String ziel, boolean laeuft) {
        amt(c);
        Intent i = new Intent(c, MainActivity.class).putExtra("ziel", ziel).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return new Notification.Builder(c, kanal).setSmallIcon(R.drawable.i_melden).setColor(c.getColor(R.color.rot))
                .setContentTitle(titel).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(c, ziel.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(laeuft).setAutoCancel(!laeuft).build();
    }
}
