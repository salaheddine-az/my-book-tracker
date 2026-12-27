package com.family.booktracker;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.io.File;

/** Draws the two home-screen widgets from the data the app last saved. */
final class Widgets {
    static JSONObject data(Context c) {
        try { return new JSONObject(c.getSharedPreferences("bt", Context.MODE_PRIVATE).getString("widget", "{}")); } catch (Exception e) { return new JSONObject(); }
    }
    static boolean ar(JSONObject d) { return "ar".equals(d.optString("lang")); }
    static PendingIntent open(Context c, String route, int code) {
        Intent i = new Intent(c, MainActivity.class).putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 100 + code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static Bitmap cover(Context c, String id, int maxW) {
        if (id == null || id.isEmpty() || !id.matches("[a-z0-9]{4,60}")) return null;
        File f = new File(MainActivity.blobs(c), id); if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int s = 1; while (o.outWidth / s > maxW * 2) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s; Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (b == null) return null;
        int h = Math.round(b.getHeight() * (maxW / (float) b.getWidth()));
        return Bitmap.createScaledBitmap(b, maxW, Math.max(1, h), true);
    }
    static Bitmap blur(Bitmap b) {
        if (b == null) return null;
        Bitmap tiny = Bitmap.createScaledBitmap(b, 8, Math.max(2, 8 * b.getHeight() / b.getWidth()), true);
        return Bitmap.createScaledBitmap(tiny, 200, Math.max(2, 200 * b.getHeight() / b.getWidth()), true);
    }

    static void reading(Context c, AppWidgetManager m, int[] ids) {
        JSONObject d = data(c), bk = d.optJSONObject("book"); boolean ar = ar(d);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_reading);
        v.setTextViewText(R.id.label, ar ? "أقرأ الآن" : "CURRENTLY READING");
        v.setTextViewText(R.id.read, ar ? "▶ اقرأ" : "▶ Read");
        v.setTextViewText(R.id.update, ar ? "تحديث" : "Update");
        if (bk == null) {
            v.setTextViewText(R.id.title, ar ? "ماذا تقرأ؟" : "What are you reading?");
            v.setTextViewText(R.id.sub, ar ? "اضغط لإضافة كتاب" : "Tap to add a book");
            v.setProgressBar(R.id.bar, 100, 0, false);
            v.setImageViewBitmap(R.id.cover, null); v.setImageViewBitmap(R.id.glow, null);
            v.setOnClickPendingIntent(R.id.root, open(c, "add", 1));
            v.setOnClickPendingIntent(R.id.read, open(c, "add", 1));
            v.setOnClickPendingIntent(R.id.update, open(c, "add", 1));
        } else {
            v.setTextViewText(R.id.title, bk.optString("title"));
            String unit = bk.optString("unit"), sub;
            if ("percent".equals(unit)) sub = bk.optInt("cur") + "%";
            else if ("minutes".equals(unit)) sub = bk.optInt("cur") + " / " + bk.optInt("pages") + (ar ? " دقيقة" : " min");
            else sub = (ar ? "الصفحة " : "Page ") + bk.optInt("cur") + (bk.optInt("pages") > 0 ? " / " + bk.optInt("pages") : "");
            v.setTextViewText(R.id.sub, sub);
            v.setProgressBar(R.id.bar, 100, bk.optInt("pct"), false);
            Bitmap cv = cover(c, bk.optString("cover"), 180);
            v.setImageViewBitmap(R.id.cover, cv);
            v.setImageViewBitmap(R.id.glow, blur(cv));
            v.setOnClickPendingIntent(R.id.root, open(c, "home", 2));
            v.setOnClickPendingIntent(R.id.read, open(c, "session", 3));
            v.setOnClickPendingIntent(R.id.update, open(c, "update", 4));
        }
        m.updateAppWidget(ids, v);
    }

    static void streak(Context c, AppWidgetManager m, int[] ids) {
        JSONObject d = data(c); boolean ar = ar(d);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_streak);
        v.setTextViewText(R.id.num, String.valueOf(d.optInt("streak")));
        v.setTextViewText(R.id.lab, ar ? "يوم متتالٍ" : "day streak");
        v.setTextViewText(R.id.today, d.optBoolean("readToday") ? (ar ? "قرأت اليوم ✓" : "Read today ✓") : (ar ? "لم تقرأ اليوم بعد" : "Not read today yet"));
        v.setTextColor(R.id.today, d.optBoolean("readToday") ? 0xFF5ED3B3 : 0xFFFFB199);
        v.setTextViewText(R.id.goal, (ar ? "الهدف: " : "Goal: ") + d.optInt("done") + " / " + d.optInt("goal"));
        v.setOnClickPendingIntent(R.id.root, open(c, "home", 5));
        m.updateAppWidget(ids, v);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] r = m.getAppWidgetIds(new ComponentName(c, ReadingWidget.class)); if (r.length > 0) reading(c, m, r);
        int[] s = m.getAppWidgetIds(new ComponentName(c, StreakWidget.class)); if (s.length > 0) streak(c, m, s);
    }
}
