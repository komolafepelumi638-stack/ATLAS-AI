package com.atlas.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.security.GeneralSecurityException;

public class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL_ID = "atlas_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {
        int reminderId = intent.getIntExtra("reminder_id", 0);
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            AtlasReminderStore.remove(context, reminderId);
            return;
        }
        String ciphertext = intent.getStringExtra("reminder_ciphertext");
        String iv = intent.getStringExtra("reminder_iv");
        if (ciphertext == null || iv == null) return;
        String reminderText;
        try {
            reminderText = KeystoreCrypto.decrypt(ciphertext, iv);
        } catch (GeneralSecurityException e) {
            AtlasReminderStore.remove(context, reminderId);
            showUnlockFailure(context, reminderId);
            return;
        }
        AtlasReminderStore.remove(context, reminderId);
        if (reminderText.trim().isEmpty()) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "ATLAS reminders", NotificationManager.IMPORTANCE_HIGH);
            manager.createNotificationChannel(channel);
        }

        Intent openAtlas = new Intent(context, VoiceActivationActivity.class);
        openAtlas.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
            context, reminderId, openAtlas,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder notification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(context, CHANNEL_ID)
            : new Notification.Builder(context);
        notification.setSmallIcon(R.drawable.atlas_mic_icon)
            .setContentTitle("ATLAS reminder")
            .setContentText(reminderText)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(R.drawable.atlas_mic_icon, "Talk to ATLAS", openPendingIntent);
        Notification.Builder publicNotification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(context, CHANNEL_ID)
            : new Notification.Builder(context);
        publicNotification.setSmallIcon(R.drawable.atlas_mic_icon)
            .setContentTitle("ATLAS reminder")
            .setContentText("You have a reminder, Boss.");
        notification.setPublicVersion(publicNotification.build());
        manager.notify(reminderId, notification.build());
    }

    private void showUnlockFailure(Context context, int reminderId) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "ATLAS reminders", NotificationManager.IMPORTANCE_HIGH));
        }
        Intent openAtlas = new Intent(context, MainActivity.class);
        openAtlas.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
            context, reminderId, openAtlas,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(context, CHANNEL_ID)
            : new Notification.Builder(context);
        notification.setSmallIcon(R.drawable.atlas_mic_icon)
            .setContentTitle("ATLAS reminder")
            .setContentText("I couldn't unlock a reminder. Open ATLAS to create it again.")
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE);
        manager.notify(reminderId, notification.build());
    }
}
