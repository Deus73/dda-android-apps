package com.example.chata;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class Notifier {
    public static final String CHANNEL_MESSAGES = "dda_messages";
    public static final String CHANNEL_UPDATES = "dda_updates";
    private static final int NOTIF_MESSAGE = 1001;
    private static final int NOTIF_UPDATE = 1002;

    private Notifier() {}

    public static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel messages = new NotificationChannel(
                CHANNEL_MESSAGES, context.getString(R.string.notif_channel_messages), NotificationManager.IMPORTANCE_HIGH);
        messages.setDescription("Meldingen voor nieuwe berichten");
        nm.createNotificationChannel(messages);

        NotificationChannel updates = new NotificationChannel(
                CHANNEL_UPDATES, context.getString(R.string.notif_channel_updates), NotificationManager.IMPORTANCE_DEFAULT);
        updates.setDescription("Meldingen over app-updates");
        nm.createNotificationChannel(updates);
    }

    public static void notifyNewMessage(Context context, String message) {
        ensureChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        android.app.Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new android.app.Notification.Builder(context, CHANNEL_MESSAGES);
        } else {
            b = new android.app.Notification.Builder(context);
            b.setPriority(android.app.Notification.PRIORITY_HIGH);
        }
        b.setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(context.getString(R.string.notif_new_message))
                .setContentText(message == null ? "" : message)
                .setStyle(new android.app.Notification.BigTextStyle().bigText(message == null ? "" : message))
                .setAutoCancel(true)
                .setContentIntent(pi);

        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_MESSAGE, b.build());
    }

    public static void notifyUpdateAvailable(Context context, String versionName) {
        ensureChannels(context);
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("open_update", true);
        PendingIntent pi = PendingIntent.getActivity(
                context, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        String text = "Update beschikbaar. Tik om nu te updaten naar " + versionName + ".";
        android.app.Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new android.app.Notification.Builder(context, CHANNEL_UPDATES);
        } else {
            b = new android.app.Notification.Builder(context);
            b.setPriority(android.app.Notification.PRIORITY_DEFAULT);
        }
        b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Update beschikbaar — update nu")
                .setContentText(text)
                .setStyle(new android.app.Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi);

        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_UPDATE, b.build());
    }
}
