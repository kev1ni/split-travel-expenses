package kr.trip.collector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CollectorSettingsActivity extends Activity {
    private static final int SURFACE = Color.rgb(245, 250, 239);
    private static final int INK = Color.rgb(37, 53, 41);
    private static final int MUTED = Color.rgb(80, 99, 82);
    private static final int GREEN = Color.rgb(165, 228, 106);
    private static final int SELECTED = Color.rgb(225, 245, 210);
    private SharedPreferences prefs;
    private Button appChoice, grantAccess, chooseTrip;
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
        description.setText("선택한 앱의 카드 결제 알림을 수집해요.");
        description.setTextColor(MUTED);
        description.setTextSize(15);
        page.addView(description, rowWithMargin(6));

        appChoice = button("앱 선택", GREEN, v -> showApps());
        appChoice.setMinHeight(dp(56));
        page.addView(appChoice, rowWithMargin(24));

        status = new TextView(this);
        status.setTextColor(MUTED);
        status.setTextSize(14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(status, rowWithMargin(10));

        grantAccess = button("알림 접근 허용", Color.WHITE, v -> openNotificationAccess());
        page.addView(grantAccess, rowWithMargin(10));
        chooseTrip = button("여행 선택", Color.WHITE, v -> { setResult(RESULT_OK); finish(); });
        page.addView(chooseTrip, rowWithMargin(10));
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        if (Sources.hasNotificationAccess(this)) CollectorStore.retry(this);
    }

    private void refresh() {
        ApplicationInfo selectedApp = selectedApp();
        String appName = selectedApp == null ? "" : label(selectedApp);
        appChoice.setText(selectedApp == null ? "앱 선택" : appName + "  변경");
        appChoice.setContentDescription(selectedApp == null ? "앱 선택" : "선택한 앱 " + appName + ", 앱 변경");
        Drawable icon = selectedApp == null ? null : selectedApp.loadIcon(getPackageManager());
        if (icon != null) icon.setBounds(0, 0, dp(30), dp(30));
        appChoice.setCompoundDrawablesRelative(icon, null, null, null);
        appChoice.setCompoundDrawablePadding(dp(10));

        boolean ready = selectedApp != null && prefs.getBoolean("enabled", false);
        boolean hasAccess = Sources.hasNotificationAccess(this);
        TripConnection connection = TripConnection.current(prefs);
        grantAccess.setVisibility(ready && !hasAccess ? View.VISIBLE : View.GONE);
        chooseTrip.setVisibility(ready && hasAccess && connection == null ? View.VISIBLE : View.GONE);

        String summary = "";
        if (selectedApp != null && !ready) summary = "수집을 시작하려면 앱을 선택해 주세요.";
        else if (ready && hasAccess && connection != null) summary = "등록할 여행 · " + connection.title;
        status.setText(summary);
        status.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private ApplicationInfo selectedApp() {
        String selected = prefs.getString("card_package", "");
        if (!Sources.isEligibleCardPackage(this, selected)) return null;
        try {
            return getPackageManager().getApplicationInfo(selected, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void showApps() {
        PackageManager pm = getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> activities = pm.queryIntentActivities(launcher, 0);
        activities.sort(new ResolveInfo.DisplayNameComparator(pm));
        List<ApplicationInfo> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo item : activities) {
            ApplicationInfo app = item.activityInfo.applicationInfo;
            if (Sources.isEligibleCardPackage(this, app.packageName) && seen.add(app.packageName)) apps.add(app);
        }
        if (apps.isEmpty()) {
            toast("수집할 카드 앱을 먼저 설치해 주세요.");
            return;
        }

        // Show user-installed card apps above the preinstalled utilities.
        apps.sort(Comparator.comparingInt(app -> (app.flags & ApplicationInfo.FLAG_SYSTEM) == 0 ? 0 : 1));

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(68));
        grid.setHorizontalSpacing(dp(6));
        grid.setVerticalSpacing(dp(8));
        grid.setGravity(Gravity.CENTER);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        String previous = prefs.getString("card_package", "");
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return apps.size(); }
            @Override public ApplicationInfo getItem(int position) { return apps.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View recycled, ViewGroup parent) {
                LinearLayout cell = recycled == null ? appCell() : (LinearLayout) recycled;
                ApplicationInfo app = getItem(position);
                boolean chosen = previous.equals(app.packageName);
                String name = label(app);
                ((ImageView) cell.getChildAt(0)).setImageDrawable(app.loadIcon(pm));
                ((TextView) cell.getChildAt(1)).setText(name);
                cell.setContentDescription(name);
                cell.setSelected(chosen);
                cell.setBackground(round(chosen ? SELECTED : SURFACE, 15));
                return cell;
            }
        });

        LinearLayout content = new LinearLayout(this);
        content.setPadding(dp(18), dp(14), dp(18), 0);
        int gridHeight = Math.min(320, getResources().getConfiguration().screenHeightDp / 2);
        content.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(gridHeight)));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("수집할 앱 선택")
                .setView(content).setNegativeButton("닫기", null).create();
        grid.setOnItemClickListener((parent, view, position, id) -> {
            select(apps.get(position));
            dialog.dismiss();
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            toast(label(apps.get(position)));
            return true;
        });
        dialog.show();
    }

    private LinearLayout appCell() {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(7), dp(4), dp(7));
        cell.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView appName = new TextView(this);
        appName.setTextColor(INK);
        appName.setTextSize(12);
        appName.setGravity(Gravity.CENTER);
        appName.setMaxLines(2);
        appName.setEllipsize(TextUtils.TruncateAt.END);
        appName.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(appName, rowWithMargin(4));
        return cell;
    }

    private void select(ApplicationInfo app) {
        String pkg = app.packageName;
        String issuer = pkg.equals(prefs.getString("card_package", "")) ? prefs.getString("issuer", "") : "";
        if (pkg.equals(Sources.DEMO_CARD_PACKAGE) || issuer.trim().isEmpty()) issuer = label(app);
        int length = issuer.codePointCount(0, issuer.length());
        if (length > 50) issuer = issuer.substring(0, issuer.offsetByCodePoints(0, 50));
        prefs.edit().putString("card_package", pkg).putString("issuer", issuer).putBoolean("enabled", true).apply();
        refresh();
        if (Sources.hasNotificationAccess(this)) CollectorStore.retry(this);
    }

    private String label(ApplicationInfo app) {
        String name = app.loadLabel(getPackageManager()).toString().trim();
        return name.isEmpty() ? "카드 앱" : name;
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
