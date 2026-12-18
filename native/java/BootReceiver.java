package com.radioescucha.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Vuelve a programar la alarma al reiniciar el teléfono o cambiar la hora. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (AlarmStore.isOn(c)) AlarmStore.schedule(c);
    }
}
