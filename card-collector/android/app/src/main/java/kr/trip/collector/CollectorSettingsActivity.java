package kr.trip.collector;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class CollectorSettingsActivity extends Activity {
    private static final int SURFACE = Color.rgb(245, 250, 239);
    private static final int INK = Color.rgb(37, 53, 41);
    private static final int MUTED = Color.rgb(80, 99, 82);
    private static final int GREEN = Color.rgb(165, 228, 106);
    private SharedPreferences prefs;
    private Button grantAccess, chooseTrip;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Sources.prefs(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(SURFACE);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light, light);
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(12), dp(24), dp(28));
        scroll.addView(page);

        Button back = button("‹ 여행으로", SURFACE, v -> finish());
        page.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));

        TextView heading = new TextView(this);
        heading.setText("카드 수집 설정");
        heading.setTextSize(26);
        heading.setTextColor(INK);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        page.addView(heading, rowWithMargin(12));

        TextView description = new TextView(this);
        description.setText("N빵트립의 테스트 결제 알림을 여행 지출에 등록해요.");
        description.setTextColor(MUTED);
        description.setTextSize(15);
        page.addView(description, rowWithMargin(6));

        status = new TextView(this);
        status.setTextColor(MUTED);
        status.setTextSize(14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(status, rowWithMargin(10));

        grantAccess = button("알림 접근 허용", Color.WHITE, v -> openNotificationAccess());
        page.addView(grantAccess, rowWithMargin(10));
        chooseTrip = button("여행 선택", Color.WHITE, v -> { setResult(RESULT_OK); finish(); });
        page.addView(chooseTrip, rowWithMargin(10));
        page.addView(button("테스트 결제 알림 보내기", GREEN,
                v -> startActivity(new Intent(this, DemoPaymentActivity.class))), rowWithMargin(24));
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        if (Sources.hasNotificationAccess(this)) CollectorStore.retry(this);
    }

    private void refresh() {
        boolean hasAccess = Sources.hasNotificationAccess(this);
        TripConnection connection = TripConnection.current(prefs);
        chooseTrip.setVisibility(connection == null ? View.VISIBLE : View.GONE);
        grantAccess.setVisibility(connection != null && !hasAccess ? View.VISIBLE : View.GONE);
        status.setText(connection == null ? "지출을 등록할 여행을 연결해 주세요."
                : "등록할 여행 · " + connection.title);
    }

    private void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (ActivityNotFoundException e) {
            toast("기기 설정에서 N빵트립의 알림 접근을 허용해 주세요.");
        }
    }

    private Button button(String text, int background, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(INK);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setPadding(dp(14), dp(6), dp(14), dp(6));
        button.setMinHeight(dp(48));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x26000000), round(background, 16), null));
        button.setOnClickListener(action);
        return button;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private LinearLayout.LayoutParams rowWithMargin(int top) {
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        row.topMargin = dp(top);
        return row;
    }

    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
}
