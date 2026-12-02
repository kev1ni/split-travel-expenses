package kr.trip.collector;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public final class DemoPaymentActivity extends kr.trip.demo.notifier.MainActivity {
    static final String ISSUER = "시연카드";
    static final String BINDING_EXTRA = "kr.trip.collector.demo_binding";

    static boolean isDemoChannel(String channel) {
        return CHANNEL.equals(channel);
    }

    static String binding(TripConnection connection) {
        // A notification never contains the account's collector token.
        return CollectorStore.hash("notification-demo|" + connection.token);
    }

    @Override protected void onResume() {
        super.onResume();
        TripConnection connection = TripConnection.current(Sources.prefs(this));
        boolean canCollect = Sources.hasNotificationAccess(this);
        TextView destination = findViewById(R.id.demo_destination);
        if (connection == null) {
            destination.setText("휴대폰에 테스트 알림을 띄워요. 여행에 연결하면 지출에도 등록돼요.");
        } else if (canCollect) {
            destination.setText("‘" + connection.title + "’에 테스트 지출이 등록돼요.");
        } else {
            destination.setText("‘" + connection.title + "’에 등록하려면 알림 접근을 허용해 주세요.");
        }
        Button allow = findViewById(R.id.allow_collection);
        allow.setVisibility(connection != null && !canCollect ? View.VISIBLE : View.GONE);
        allow.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "기기 설정에서 알림 접근을 허용해 주세요.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override protected Bundle paymentExtras() {
        TripConnection current = TripConnection.current(Sources.prefs(this));
        Bundle extras = new Bundle();
        if (current != null && Sources.hasNotificationAccess(this)) {
            extras.putString(BINDING_EXTRA, binding(current));
        }
        return extras;
    }
}
