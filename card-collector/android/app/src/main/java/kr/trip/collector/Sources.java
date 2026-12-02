package kr.trip.collector;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;

final class Sources {
    private Sources() {}

    static SharedPreferences prefs(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("collector", Context.MODE_PRIVATE);
        synchronized (TripConnection.class) {
            if (prefs.contains("endpoint") && !prefs.contains("collector_session")) {
                // A manually entered token from an older APK cannot identify this WebView's user.
                prefs.edit().remove("endpoint").remove("token").apply();
            }
        }
        return prefs;
    }

    static boolean hasNotificationAccess(Context context) {
        ComponentName service = new ComponentName(context, CardNotificationListener.class);
        if (Build.VERSION.SDK_INT >= 27) {
            return context.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(service);
        }
        String list = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (list != null) for (String entry : list.split(":")) {
            if (service.equals(ComponentName.unflattenFromString(entry))) return true;
        }
        return false;
    }
}
