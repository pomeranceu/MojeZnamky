package cz.bakaprumery.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Widget „Novinky“: posledních pár oznámených známek, změn v rozvrhu a zpráv.
 * Položky přidává kontrola oznámení (add), uložené šifrovaně; klepnutí na řádek otevře
 * stejné místo jako oznámení.
 */
public class NewsWidget extends AppWidgetProvider {
    private static final String PREFS_NAME = "baka_preferences";
    // SecurePreferences ho šifruje a při odhlášení maže (clearAccountData).
    private static final String FEED_KEY = "notif_news_widget";
    private static final int[] ROWS = {
            R.id.widget_row1, R.id.widget_row2, R.id.widget_row3, R.id.widget_row4, R.id.widget_row5
    };

    /** Přidá právě oznámené položky na začátek seznamu a překreslí widgety. */
    static synchronized void add(Context context, List<NotificationJobService.NoticeItem> items) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        JSONArray old = readFeed(context, prefs);
        JSONArray feed = new JSONArray();
        long now = System.currentTimeMillis();
        try {
            for (NotificationJobService.NoticeItem item : items) {
                if (feed.length() >= ROWS.length) break;
                feed.put(new JSONObject().put("key", item.key).put("kind", item.kind)
                        .put("title", item.title).put("text", item.text)
                        .put("group", item.group).put("time", now));
            }
            for (int i = 0; i < old.length() && feed.length() < ROWS.length; i++) {
                JSONObject entry = old.optJSONObject(i);
                if (entry != null && !containsKey(items, entry.optString("key"))) feed.put(entry);
            }
        } catch (org.json.JSONException ignored) {
            // put() s platnými hodnotami nevyhazuje.
        }
        SecurePreferences.putString(context, prefs, FEED_KEY, feed.toString());
        updateAll(context);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, NewsWidget.class));
        if (ids != null && ids.length > 0) render(context, manager, ids);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids);
    }

    private static void render(Context context, AppWidgetManager manager, int[] ids) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_news);
        views.setOnClickPendingIntent(R.id.widget_root, android.app.PendingIntent.getActivity(
                context, 48180, new Intent(context, MainActivity.class),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE));
        views.setTextViewText(R.id.widget_title, "Novinky");
        for (int row : ROWS) views.setViewVisibility(row, View.GONE);

        JSONArray feed = readFeed(context, prefs);
        if (feed.length() == 0) {
            String reason = NotificationJobService.notificationUnavailableReason(context, prefs);
            views.setTextViewText(ROWS[0], reason == null ? "Zatím nic nového."
                    : "Widget ukazuje nová oznámení – zapni je v Nastavení aplikace.");
            views.setViewVisibility(ROWS[0], View.VISIBLE);
        }
        for (int i = 0; i < feed.length() && i < ROWS.length; i++) {
            JSONObject entry = feed.optJSONObject(i);
            if (entry == null) continue;
            String kind = entry.optString("kind");
            views.setTextViewText(ROWS[i], rowText(entry, kind));
            views.setOnClickPendingIntent(ROWS[i], NotificationJobService.openIntent(
                    context, kind, 48181 + i, entry.optString("group")));
            views.setViewVisibility(ROWS[i], View.VISIBLE);
        }
        for (int id : ids) manager.updateAppWidget(id, views);
    }

    /** „Známka · 14:05“ barevně, pod tím tučně nadpis a popis. */
    private static CharSequence rowText(JSONObject entry, String kind) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        int all = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        text.append(NotificationJobService.kindLabel(kind)).append(" · ")
                .append(when(entry.optLong("time")));
        text.setSpan(new ForegroundColorSpan(NotificationJobService.colorFor(kind) | 0xFF404040),
                0, text.length(), all);
        text.append('\n');
        int titleStart = text.length();
        text.append(entry.optString("title"));
        text.setSpan(new StyleSpan(Typeface.BOLD), titleStart, text.length(), all);
        String detail = entry.optString("text");
        if (!detail.isEmpty()) text.append("  ").append(detail);
        return text;
    }

    private static String when(long millis) {
        LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        String time = String.format(java.util.Locale.ROOT, "%d:%02d", at.getHour(), at.getMinute());
        if (at.toLocalDate().equals(today)) return time;
        if (at.toLocalDate().equals(today.minusDays(1))) return "včera " + time;
        return at.getDayOfMonth() + ". " + at.getMonthValue() + ".";
    }

    private static JSONArray readFeed(Context context, SharedPreferences prefs) {
        String raw = SecurePreferences.getString(context, prefs, FEED_KEY, null);
        try {
            return raw == null || raw.isEmpty() ? new JSONArray() : new JSONArray(raw);
        } catch (org.json.JSONException e) {
            return new JSONArray();
        }
    }

    private static boolean containsKey(List<NotificationJobService.NoticeItem> items, String key) {
        for (NotificationJobService.NoticeItem item : items) if (item.key.equals(key)) return true;
        return false;
    }
}
