package com.family.booktracker;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;

import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;

/** The reading-session notification. Its buttons change the session here, without opening the app;
 *  the app picks the change up (takeSession) the next time it is open. */
final class Session {
    static final String CH = "session";
    static final int ID = 7, ID_IDLE = 9, ID_DONE = 10;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("bt", Context.MODE_PRIVATE); }

    static SesState load(Context c) {
        try {
            String j = prefs(c).getString("ses", ""); if (j.isEmpty()) return null;
            JSONObject o = new JSONObject(j); SesState s = new SesState();
            s.book = o.optString("book"); s.title = o.optString("title"); s.lang = o.optString("lang", "en");
            s.page = o.optInt("page"); s.from = o.optInt("from"); s.acc = o.optLong("acc"); s.t0 = o.optLong("t0");
            s.lastAct = o.optLong("lastAct", s.t0); s.ended = o.optLong("ended"); s.run = o.optBoolean("run"); s.changed = o.optBoolean("changed");
            return s;
        } catch (Exception e) { return null; }
    }
    static void save(Context c, SesState s) {
        try {
            JSONObject o = new JSONObject().put("book", s.book).put("title", s.title).put("lang", s.lang).put("page", s.page).put("from", s.from)
                .put("acc", s.acc).put("t0", s.t0).put("lastAct", s.lastAct).put("ended", s.ended).put("run", s.run).put("changed", s.changed);
            prefs(c).edit().putString("ses", o.toString()).commit();
        } catch (Exception ignored) { }
    }
    static void clear(Context c) {
        prefs(c).edit().remove("ses").commit();
        NotificationManager nm = c.getSystemService(NotificationManager.class); nm.cancel(ID); nm.cancel(ID_IDLE);
        c.getSystemService(AlarmManager.class).cancel(action(c, SessionReceiver.IDLE, 20));
    }
    /** the app sends its current state: store it (the app is the source of truth now) and show it */
    static void fromApp(Context c, String json) {
        try {
            JSONObject o = new JSONObject(json); SesState s = new SesState();
            s.book = o.optString("book"); s.title = o.optString("title"); s.lang = o.optString("lang", "en");
            s.page = o.optInt("page"); s.from = o.optInt("from"); s.acc = o.optLong("acc"); s.t0 = o.optLong("t0");
            s.lastAct = o.optLong("lastAct", s.t0); s.run = o.optBoolean("run", true); s.ended = 0; s.changed = false;
            save(c, s); show(c, s); scheduleIdle(c, s);
            c.getSystemService(NotificationManager.class).cancel(ID_IDLE);
        } catch (Exception ignored) { }
    }

    static boolean ar(SesState s) { return "ar".equals(s.lang); }
    static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED; }
    static PendingIntent action(Context c, String a, int code) {
        Intent i = new Intent(c, SessionReceiver.class).setAction(a);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static PendingIntent open(Context c, String route, int code) {
        Intent i = new Intent(c, MainActivity.class).putExtra("route", route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static Notification.Action btn(Context c, String label, PendingIntent pi) {
        return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_stat), label, pi).build();
    }
    static String time(Context c, long t) { return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(t)); }

    static void show(Context c, SesState s) {
        if (!allowed(c) || s == null) return;
        boolean ar = ar(s); long now = System.currentTimeMillis();
        Notification.Builder b = new Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF8A66)
            .setContentTitle(s.title + (ar ? " · ص " : " · p. ") + s.page)
            .setContentText(s.run ? (ar ? "تقرأ الآن" : "Reading now") : (ar ? "متوقف مؤقتاً" : "Paused"))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_PROGRESS).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open(c, "session", 1))
            .addAction(btn(c, s.run ? (ar ? "إيقاف مؤقت" : "Pause") : (ar ? "متابعة" : "Resume"), action(c, SessionReceiver.PAUSE, 21)))
            .addAction(btn(c, ar ? "+١ صفحة" : "+1 page", action(c, SessionReceiver.PAGE, 22)))
            .addAction(btn(c, ar ? "إنهاء" : "End", action(c, SessionReceiver.END, 23)));
        if (s.run) b.setUsesChronometer(true).setWhen(s.base(now)).setShowWhen(true);
        else { b.setShowWhen(false); b.setSubText(fmt(s.elapsed(now))); }
        c.getSystemService(NotificationManager.class).notify(ID, b.build());
    }
    static String fmt(long ms) { long m = ms / 60000; return m >= 60 ? (m / 60) + ":" + String.format(java.util.Locale.US, "%02d", m % 60) + " h" : m + " min"; }

    static void showEnded(Context c, SesState s) {
        NotificationManager nm = c.getSystemService(NotificationManager.class); nm.cancel(ID); nm.cancel(ID_IDLE);
        if (!allowed(c)) return; boolean ar = ar(s);
        Notification n = new Notification.Builder(c, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF8A66)
            .setContentTitle(ar ? "انتهت الجلسة · " + s.minutes(s.ended) + " د" : "Session ended · " + s.minutes(s.ended) + " min")
            .setContentText(ar ? s.title + " · ص " + s.page + " · تُحفظ في مكتبتك عند فتح التطبيق" : s.title + " · p. " + s.page + " · saved to your library when you open the app")
            .setAutoCancel(true).setContentIntent(open(c, "home", 2)).build();
        nm.notify(ID_DONE, n);
    }
    static void showIdle(Context c, SesState s) {
        if (!allowed(c)) return; boolean ar = ar(s); String at = time(c, Math.max(s.lastAct, s.t0));
        Notification n = new Notification.Builder(c, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF8A66)
            .setContentTitle(ar ? "هل ما زلت تقرأ؟" : "Still reading?")
            .setContentText(ar ? "المؤقت يعمل منذ آخر صفحة عند " + at : "The timer has run since your last page at " + at)
            .setAutoCancel(true).setContentIntent(open(c, "session", 3))
            .addAction(btn(c, ar ? "نعم" : "Yes", action(c, SessionReceiver.STILL, 24)))
            .addAction(btn(c, ar ? "أوقف عند " + at : "Stop at " + at, action(c, SessionReceiver.STOP_AT, 25)))
            .addAction(btn(c, ar ? "أنهِ عند " + at : "End at " + at, action(c, SessionReceiver.END_AT, 26))).build();
        c.getSystemService(NotificationManager.class).notify(ID_IDLE, n);
    }
    static void scheduleIdle(Context c, SesState s) {
        AlarmManager am = c.getSystemService(AlarmManager.class); PendingIntent pi = action(c, SessionReceiver.IDLE, 20);
        am.cancel(pi);
        if (s == null || !s.run || s.ended != 0) return;
        long at = Math.max(s.lastAct, s.t0) + SesState.IDLE_MS;
        am.setWindow(AlarmManager.RTC_WAKEUP, Math.max(at, System.currentTimeMillis() + 60_000L), 5 * 60_000L, pi);
    }
    /** tell the app right away if it is open */
    static void ping() { MainActivity a = MainActivity.live == null ? null : MainActivity.live.get(); if (a != null) a.js("window.__syncSession&&window.__syncSession()"); }
}
