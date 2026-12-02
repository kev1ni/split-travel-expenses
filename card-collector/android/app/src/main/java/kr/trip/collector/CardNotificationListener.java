package kr.trip.collector;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public final class CardNotificationListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        CollectorStore.retry(this);
    }

    @Override public void onNotificationPosted(StatusBarNotification posted) {
        SharedPreferences prefs = Sources.prefs(this);
        if (!prefs.getBoolean("enabled", false) || posted == null) return;
        String pkg = posted.getPackageName();
        if (!pkg.equals(prefs.getString("card_package", "")) || !Sources.isEligibleCardPackage(this, pkg)) return;
        Notification notice = posted.getNotification();
        if (notice == null || (notice.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || notice.extras == null) return;

        Bundle extras = notice.extras;
        String title = asText(extras.getCharSequence(Notification.EXTRA_TITLE));
        String body = asText(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (body.isEmpty()) {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null && lines.length > 1) {
                // An inbox-style notification may summarize multiple payments.
                return;
            }
            body = asText(extras.getCharSequence(Notification.EXTRA_TEXT));
            if (body.isEmpty() && lines != null && lines.length == 1) body = asText(lines[0]);
        }
        if (title.isEmpty() && body.isEmpty()) return;
        String issuer = pkg.equals(Sources.DEMO_CARD_PACKAGE) ? "N빵카드" : prefs.getString("issuer", "");
        CollectorStore.capture(this, issuer, title, body, posted.getPostTime(), posted.getKey());
    }

    private static String asText(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
