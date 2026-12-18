package com.radioescucha.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Calendar;

/** Guarda la alarma y la programa en el sistema (AlarmManager.setAlarmClock). */
public class AlarmStore {
    static final String PREFS = "radio_alarm";
    public static final String ACTION_ALARM = "com.radioescucha.app.ALARM";

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void save(Context c, int hour, int min, String days, String mode, int ramp,
                            String name, String place, String url) {
        sp(c).edit().putBoolean("on", true).putInt("hour", hour).putInt("min", min)
                .putString("days", days == null ? "" : days).apply();
        saveSound(c, mode, ramp, name, place, url);
    }

    public static void saveSound(Context c, String mode, int ramp, String name, String place, String url) {
        sp(c).edit().putString("mode", mode == null ? "ramp" : mode).putInt("ramp", ramp)
                .putString("name", name == null ? "" : name).putString("place", place == null ? "" : place)
                .putString("url", url == null ? "" : url).apply();
    }

    public static boolean isOn(Context c) {
        return sp(c).getBoolean("on", false);
    }

    public static void setOn(Context c, boolean on) {
        sp(c).edit().putBoolean("on", on).apply();
    }

    /** Próxima vez que debe sonar (milisegundos), o -1. Los días usan 0 = domingo ... 6 = sábado. */
    public static long nextTime(Context c) {
        SharedPreferences p = sp(c);
        String days = p.getString("days", "");
        Calendar now = Calendar.getInstance();
        for (int d = 0; d < 8; d++) {
            Calendar t = Calendar.getInstance();
            t.set(Calendar.HOUR_OF_DAY, p.getInt("hour", 6));
            t.set(Calendar.MINUTE, p.getInt("min", 0));
            t.set(Calendar.SECOND, 0);
            t.set(Calendar.MILLISECOND, 0);
            t.add(Calendar.DAY_OF_YEAR, d);
            if (t.after(now)) {
                int js = t.get(Calendar.DAY_OF_WEEK) - 1;
                if (days.isEmpty() || ("," + days + ",").contains("," + js + ",")) {
                    return t.getTimeInMillis();
                }
            }
        }
        return -1;
    }

    static PendingIntent firePI(Context c, boolean snooze) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_ALARM).putExtra("snooze", snooze);
        return PendingIntent.getBroadcast(c, snooze ? 1002 : 1001, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void scheduleAt(Context c, long when, boolean snooze) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent show = PendingIntent.getActivity(c, 1003, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), firePI(c, snooze));
    }

    public static void schedule(Context c) {
        long t = nextTime(c);
        if (t > 0) scheduleAt(c, t, false);
    }

    public static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(firePI(c, false));
        am.cancel(firePI(c, true));
        setOn(c, false);
    }
}
