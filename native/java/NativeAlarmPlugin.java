package com.radioescucha.app;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import androidx.core.app.NotificationManagerCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Puente entre la app web y la alarma nativa de Android. */
@CapacitorPlugin(name = "NativeAlarm")
public class NativeAlarmPlugin extends Plugin {

    @PluginMethod
    public void set(PluginCall call) {
        Context c = getContext();
        AlarmStore.save(c, call.getInt("hour", 6), call.getInt("min", 0), call.getString("days", ""),
                call.getString("mode", "ramp"), call.getInt("ramp", 60), call.getString("name", ""),
                call.getString("place", ""), call.getString("url", ""));
        AlarmStore.schedule(c);
        JSObject r = new JSObject();
        r.put("next", AlarmStore.nextTime(c));
        call.resolve(r);
    }

    @PluginMethod
    public void cancel(PluginCall call) {
        AlarmStore.cancel(getContext());
        call.resolve();
    }

    /** Hace sonar la alarma en 8 segundos para probarla (no cambia la alarma programada). */
    @PluginMethod
    public void test(PluginCall call) {
        Context c = getContext();
        AlarmStore.saveSound(c, call.getString("mode", "ramp"), call.getInt("ramp", 60),
                call.getString("name", ""), call.getString("place", ""), call.getString("url", ""));
        AlarmStore.scheduleAt(c, System.currentTimeMillis() + 8000L, true);
        call.resolve();
    }

    @PluginMethod
    public void status(PluginCall call) {
        Context c = getContext();
        JSObject r = new JSObject();
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            exact = ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
        }
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        boolean battery = Build.VERSION.SDK_INT < 23 || pm.isIgnoringBatteryOptimizations(c.getPackageName());
        r.put("on", AlarmStore.isOn(c));
        r.put("exact", exact);
        r.put("battery", battery);
        r.put("notif", NotificationManagerCompat.from(c).areNotificationsEnabled());
        call.resolve(r);
    }

    @PluginMethod
    public void batterySettings(PluginCall call) {
        Context c = getContext();
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent j = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                j.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(j);
            } catch (Exception ignored) { }
        }
        call.resolve();
    }

    @PluginMethod
    public void appSettings(PluginCall call) {
        Context c = getContext();
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception ignored) { }
        call.resolve();
    }
}
