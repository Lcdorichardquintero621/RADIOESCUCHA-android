package com.radioescucha.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Pantalla que aparece sobre el bloqueo cuando suena la alarma. */
public class AlarmActivity extends Activity {
    private final BroadcastReceiver closer = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { finish(); }
    };
    private boolean registered = false;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private Button button(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(22);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72));
        lp.topMargin = dp(16);
        b.setLayoutParams(lp);
        return b;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF0F1A3A);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));

        TextView time = new TextView(this);
        time.setText(new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date()));
        time.setTextColor(0xFFFFFFFF);
        time.setTextSize(56);
        time.setGravity(Gravity.CENTER);

        String name = getIntent().getStringExtra("name");
        TextView title = new TextView(this);
        title.setText("⏰ " + (name == null ? "Despertador" : name));
        title.setTextColor(0xFFBFD4FF);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);

        Button stop = button("Detener", 0xFFFF5A4F);
        Button snooze = button("Posponer 5 min", 0xFF2B3A67);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startService(new Intent(AlarmActivity.this, AlarmService.class).setAction(AlarmService.ACTION_STOP));
                finish();
            }
        });
        snooze.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startService(new Intent(AlarmActivity.this, AlarmService.class).setAction(AlarmService.ACTION_SNOOZE));
                finish();
            }
        });

        root.addView(time);
        root.addView(title);
        root.addView(stop);
        root.addView(snooze);
        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!registered) {
            ContextCompat.registerReceiver(this, closer, new IntentFilter(AlarmService.ACTION_CLOSE),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            registered = true;
        }
    }

    @Override
    protected void onDestroy() {
        if (registered) {
            try { unregisterReceiver(closer); } catch (Exception ignored) { }
            registered = false;
        }
        super.onDestroy();
    }
}
