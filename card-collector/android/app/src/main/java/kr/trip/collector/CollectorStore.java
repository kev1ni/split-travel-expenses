package kr.trip.collector;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class CollectorStore extends SQLiteOpenHelper {
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static CollectorStore instance;

    private CollectorStore(Context context) {
        super(context.getApplicationContext(), "card-outbox.db", null, 4);
    }

    private static synchronized CollectorStore db(Context context) {
        if (instance == null) instance = new CollectorStore(context);
        return instance;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE events (event_id TEXT PRIMARY KEY, payload TEXT NOT NULL,"
                + " binding TEXT NOT NULL, notification_hash TEXT UNIQUE, state TEXT NOT NULL,"
                + " last_http INTEGER, is_demo INTEGER NOT NULL DEFAULT 0)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 3) {
            // Legacy tokens were manually pasted and have no verified account/trip identity.
            db.execSQL("UPDATE events SET state='local', last_http=NULL, binding='' WHERE state='pending'");
        }
        if (oldVersion < 4) db.execSQL("ALTER TABLE events ADD COLUMN is_demo INTEGER NOT NULL DEFAULT 0");
    }

    private static JSONObject payload(String issuer,
                                      Map<String, String> fields, long receivedMs) {
        try {
            JSONObject json = new JSONObject();
            json.put("event_id", UUID.randomUUID().toString());
            json.put("source", "app_push");
            json.put("message_format", JSONObject.NULL);
            json.put("issuer", issuer);
            for (String key : new String[]{"event_type", "amount", "currency", "merchant", "approval_ref", "occurred_at"}) {
                String value = fields.get(key);
                json.put(key, value == null ? JSONObject.NULL : value);
            }
            json.put("received_at", Instant.ofEpochMilli(receivedMs).toString());
            return json;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static void capture(Context context, String issuer, String title, String body, long receivedMs,
                        String notificationKey, String demoBinding) {
        SharedPreferences prefs = Sources.prefs(context);
        TripConnection connection = TripConnection.current(prefs);
        boolean demo = demoBinding != null;
        if (demo && (connection == null || !demoBinding.equals(DemoPaymentActivity.binding(connection)))) return;
        if (connection == null && prefs.contains("collector_session")) return;
        Map<String, String> fields = CardParser.parse(issuer, title, body, receivedMs);
        if (fields == null) return;

        JSONObject event = payload(issuer, fields, receivedMs);
        ContentValues row = new ContentValues();
        row.put("event_id", event.optString("event_id"));
        row.put("payload", event.toString());
        row.put("is_demo", demo ? 1 : 0);
        row.put("binding", connection == null ? "" : connection.scope);
        row.put("state", connection == null ? "local" : "pending");
        if (notificationKey != null) {
            // Android notification IDs can be reused for a later purchase.
            row.put("notification_hash", hash(notificationKey + "|" + receivedMs + "\n" + receivedMs + "\n" + title + "\n" + body));
        }
        long id = db(context).getWritableDatabase().insertWithOnConflict(
                "events", null, row, SQLiteDatabase.CONFLICT_IGNORE);
        if (id != -1 && connection != null) retry(context);
    }

    static void retry(Context context) {
        Context app = context.getApplicationContext();
        NETWORK.execute(() -> flush(app));
    }

    private static void flush(Context app) {
        SharedPreferences prefs = Sources.prefs(app);
        TripConnection connection = TripConnection.current(prefs);
        if (connection == null) return;
        SQLiteDatabase db = db(app).getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT event_id, payload, is_demo FROM events WHERE state='pending'"
                + " AND binding=? ORDER BY rowid", new String[]{connection.scope})) {
            while (c.moveToNext()) {
                if (!connection.stillCurrent(prefs)) return;
                if (c.getInt(2) == 0 && !prefs.getBoolean("enabled", false)) continue;
                int code;
                try {
                    code = post(connection.token, c.getString(1));
                } catch (IOException e) {
                    code = 0;
                }
                ContentValues update = new ContentValues();
                update.put("last_http", code);
                if (code >= 200 && code < 300) update.put("state", "sent");
                db.update("events", update, "event_id=?", new String[]{c.getString(0)});
                if (code == 401 || code == 403) TripConnection.invalidate(prefs, connection.token);
                if (code == 0 || code == 401 || code == 403 || code == 429 || code >= 500) return;
            }
        }
    }

    static String hash(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                out.append(Character.forDigit((b >>> 4) & 15, 16));
                out.append(Character.forDigit(b & 15, 16));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static int post(String token, String payload) throws IOException {
        HttpsURLConnection c = (HttpsURLConnection) new URL(TripConnection.EVENTS_URL).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Authorization", "Bearer " + token);
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(bytes);
            }
            return c.getResponseCode();
        } finally {
            c.disconnect();
        }
    }
}
