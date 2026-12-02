package kr.trip.collector;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public final class CardNotificationListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        CollectorStore.retry(this);
    }

    @Override public void onNotificationPosted(StatusBarNotification posted) {
        if (posted == null || !getPackageName().equals(posted.getPackageName())) return;
        Notification notice = posted.getNotification();
        if (notice == null || !DemoPaymentActivity.isDemoChannel(notice.getChannelId())
                || (notice.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || notice.extras == null) return;

        Bundle extras = notice.extras;
        String binding = extras.getString(DemoPaymentActivity.BINDING_EXTRA);
        if (binding == null) return;
        String title = asText(extras.getCharSequence(Notification.EXTRA_TITLE));
        String body = asText(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (body.isEmpty()) return;
        CollectorStore.capture(this, title, body, posted.getPostTime(), posted.getKey(), binding);
    }

    private static String asText(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
