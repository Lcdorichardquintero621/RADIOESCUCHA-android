package com.radioescucha.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.content.ContextCompat;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        boolean snooze = i.getBooleanExtra("snooze", false);
        if (!snooze) {
            if (!AlarmStore.isOn(c)) return;
            String days = AlarmStore.sp(c).getString("days", "");
            if (days.isEmpty()) AlarmStore.setOn(c, false); // una sola vez
            else AlarmStore.schedule(c);                    // se repite: programa la siguiente
        }
        Intent s = new Intent(c, AlarmService.class).setAction(AlarmService.ACTION_START);
        ContextCompat.startForegroundService(c, s);
    }
}
