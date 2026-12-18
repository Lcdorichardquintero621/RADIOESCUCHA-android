package com.radioescucha.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import androidx.core.app.NotificationCompat;

/** Reproduce la emisora de la alarma (volumen máximo o creciente). Si falla, usa el sonido de alarma del teléfono. */
public class AlarmService extends Service {
    public static final String ACTION_START = "com.radioescucha.app.START";
    public static final String ACTION_STOP = "com.radioescucha.app.STOP";
    public static final String ACTION_SNOOZE = "com.radioescucha.app.SNOOZE";
    public static final String ACTION_CLOSE = "com.radioescucha.app.CLOSE";
    static final String CH = "alarma";
    static final int NID = 77;

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private PowerManager.WakeLock wl;
    private Vibrator vib;
    private AudioManager am;
    private int oldVol = -1;
    private long t0;
    private boolean ramp = true;
    private int rampSecs = 60;
    private boolean started = false;
    private boolean running = false;
    private boolean usingFallback = false;

    private final Runnable rampTick = new Runnable() {
        @Override
        public void run() {
            if (mp == null) return;
            float v = 1f;
            if (ramp) {
                v = Math.min(1f, 0.05f + 0.95f * ((System.currentTimeMillis() - t0) / (rampSecs * 1000f)));
            }
            try { mp.setVolume(v, v); } catch (Exception ignored) { }
            h.postDelayed(this, 500);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            stopAll();
            return START_NOT_STICKY;
        }
        if (ACTION_SNOOZE.equals(a)) {
            AlarmStore.scheduleAt(this, System.currentTimeMillis() + 5 * 60000L, true);
            stopAll();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        running = true;
        begin();
        return START_NOT_STICKY;
    }

    private void begin() {
        SharedPreferences p = AlarmStore.sp(this);
        String name = p.getString("name", "");
        String place = p.getString("place", "");
        String url = p.getString("url", "");
        ramp = "ramp".equals(p.getString("mode", "ramp"));
        rampSecs = Math.max(5, p.getInt("ramp", 60));
        String label = name.isEmpty() ? "Despertador" : name;

        createChannel();
        Intent act = new Intent(this, AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("name", label).putExtra("place", place);
        int imm = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent full = PendingIntent.getActivity(this, 2001, act, imm);
        PendingIntent stop = PendingIntent.getService(this, 2002,
                new Intent(this, AlarmService.class).setAction(ACTION_STOP), imm);
        PendingIntent snz = PendingIntent.getService(this, 2003,
                new Intent(this, AlarmService.class).setAction(ACTION_SNOOZE), imm);
        Notification n = new NotificationCompat.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏰ " + label)
                .setContentText(place.isEmpty() ? "Toca para abrir" : place)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .addAction(0, "Detener", stop)
                .addAction(0, "Posponer 5 min", snz)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NID, n);
        }

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "radioescucha:alarma");
        wl.acquire(31 * 60 * 1000L);

        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        try {
            oldVol = am.getStreamVolume(AudioManager.STREAM_ALARM);
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
        } catch (Exception ignored) { }

        vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        try {
            long[] pat = {0, 500, 700};
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createWaveform(pat, 0));
            else vib.vibrate(pat, 0);
        } catch (Exception ignored) { }

        try { startActivity(act); } catch (Exception ignored) { }

        t0 = System.currentTimeMillis();
        if (url.startsWith("http")) play(Uri.parse(url));
        else fallback();
        h.postDelayed(new Runnable() {
            @Override
            public void run() { if (!started) fallback(); }
        }, 20000);
        h.postDelayed(new Runnable() {
            @Override
            public void run() { stopAll(); }
        }, 30 * 60 * 1000L);
    }

    private void play(Uri u) {
        try {
            releaseMp();
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(this, u);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer m) {
                    started = true;
                    float v = ramp ? 0.05f : 1f;
                    m.setVolume(v, v);
                    m.start();
                    h.post(rampTick);
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer m, int what, int extra) {
                    if (!usingFallback) fallback();
                    return true;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer m) {
                    if (!usingFallback) fallback();
                }
            });
            mp.prepareAsync();
        } catch (Exception e) {
            fallback();
        }
    }

    private void fallback() {
        if (usingFallback || !running) return;
        usingFallback = true;
        started = true;
        h.removeCallbacks(rampTick);
        try {
            releaseMp();
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(this, u);
            mp.setLooping(true);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer m) {
                    m.start();
                    h.post(rampTick);
                }
            });
            mp.prepareAsync();
        } catch (Exception ignored) { }
    }

    private void releaseMp() {
        if (mp != null) {
            try { mp.stop(); } catch (Exception ignored) { }
            try { mp.release(); } catch (Exception ignored) { }
            mp = null;
        }
    }

    private void stopAll() {
        running = false;
        h.removeCallbacksAndMessages(null);
        releaseMp();
        try { if (vib != null) vib.cancel(); } catch (Exception ignored) { }
        try { if (am != null && oldVol >= 0) am.setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0); } catch (Exception ignored) { }
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception ignored) { }
        sendBroadcast(new Intent(ACTION_CLOSE).setPackage(getPackageName()));
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        releaseMp();
        super.onDestroy();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "Alarma", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }
}
