package com.atlas.assistant;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.os.Bundle;
import java.util.ArrayDeque;
import java.util.ArrayList;

public class AtlasNotificationListener extends NotificationListenerService {
    private static final int MAX_NOTIFICATIONS = 5;
    private static final ArrayDeque<String> recentNotifications = new ArrayDeque<>();

    @Override
    public void onNotificationPosted(StatusBarNotification notification) {
        if (notification == null || getPackageName().equals(notification.getPackageName())
                || notification.getNotification() == null) return;
        Bundle extras = notification.getNotification().extras;
        if (extras == null) return;
        CharSequence titleValue = extras.getCharSequence("android.title");
        CharSequence textValue = extras.getCharSequence("android.text");
        String title = titleValue == null ? "" : titleValue.toString().trim();
        String text = textValue == null ? "" : textValue.toString().trim();
        if (TextUtils.isEmpty(title) && TextUtils.isEmpty(text)) return;
        String summary = TextUtils.isEmpty(text) ? title
            : TextUtils.isEmpty(title) ? text : title + ": " + text;
        if (summary.length() > 300) summary = summary.substring(0, 300);
        synchronized (recentNotifications) {
            recentNotifications.addFirst(summary);
            while (recentNotifications.size() > MAX_NOTIFICATIONS) {
                recentNotifications.removeLast();
            }
        }
    }

    static ArrayList<String> getRecentNotifications() {
        synchronized (recentNotifications) {
            return new ArrayList<>(recentNotifications);
        }
    }
}
