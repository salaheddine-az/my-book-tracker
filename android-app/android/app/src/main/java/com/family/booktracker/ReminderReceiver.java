package com.family.booktracker;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Daily "time to read" reminder. Fires once a day at the chosen time, only if nothing was read that day. */
public class ReminderReceiver extends BroadcastReceiver {
    static final String CH = "reminder", ACTION = "com.family.booktracker.REMIND";

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel ch = new NotificationChannel(CH, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION);
        return PendingIntent.getBroadcast(c, 9, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class); PendingIntent pi = alarmIntent(c);
        am.cancel(pi);
        JSONObject d = Widgets.data(c), r = d.optJSONObject("reminder");
        if (r == null || !r.optBoolean("on", true)) return;
        String[] hm = r.optString("time", "20:00").split(":");
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, safe(hm, 0, 20)); cal.set(Calendar.MINUTE, safe(hm, 1, 0)); cal.set(Calendar.SECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 60_000) cal.add(Calendar.DAY_OF_YEAR, 1);
        am.setWindow(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), 10 * 60_000L, pi);
    }
    static int safe(String[] a, int i, int dflt) { try { return Integer.parseInt(a[i].trim()); } catch (Exception e) { return dflt; } }

    @Override public void onReceive(Context c, Intent intent) {
        if (ACTION.equals(intent.getAction())) {
            JSONObject d = Widgets.data(c);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            boolean readToday = d.optBoolean("readToday") && today.equals(c.getSharedPreferences("bt", Context.MODE_PRIVATE).getString("widgetDay", today));
            boolean allowed = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
            if (!readToday && allowed) {
                channel(c);
                boolean ar = Widgets.ar(d); int st = d.optInt("streak");
                Intent open = new Intent(c, MainActivity.class).putExtra("route", "session").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Notification n = new Notification.Builder(c, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF8A66)
                    .setContentTitle(ar ? "وقت القراءة" : "Time to read")
                    .setContentText(st > 0 ? (ar ? "حافظ على سلسلتك من " + st + " يوم: بضع صفحات الليلة؟" : "Keep your " + st + "-day streak: a few pages tonight?") : (ar ? "بضع صفحات قبل النوم؟" : "A few pages before bed?"))
                    .setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 11, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
                c.getSystemService(NotificationManager.class).notify(8, n);
            }
        }
        schedule(c);
        Widgets.refresh(c);
    }
}
