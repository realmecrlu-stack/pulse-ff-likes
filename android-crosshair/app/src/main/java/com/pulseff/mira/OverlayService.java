package com.pulseff.mira;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.Toast;

public class OverlayService extends Service {
    private WindowManager wm;
    private View sight;
    private Button macro;
    private final int windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;

    private int dp(float x) { return (int)(x * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("pulse_aim", "PULSE AIM", NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, "pulse_aim")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("PULSE AIM ativo")
            .setContentText("Mira e botão de puxada flutuantes")
            .setOngoing(true)
            .build();
        startForeground(42, n);
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Ative a permissão de overlay", Toast.LENGTH_SHORT).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (sight != null) return START_STICKY;
        try {
            sight = new SightView();
            WindowManager.LayoutParams sightParams = new WindowManager.LayoutParams(
                dp(100), dp(100), windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            sightParams.gravity = Gravity.CENTER;
            wm.addView(sight, sightParams);

            macro = new Button(this);
            macro.setText("PULL\n+ FIRE");
            macro.setTextColor(Color.WHITE);
            macro.setAllCaps(false);
            macro.setTextSize(12);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(Color.rgb(12, 42, 37));
            shape.setStroke(dp(1), Color.rgb(75, 245, 176));
            shape.setCornerRadius(dp(15));
            macro.setBackground(shape);
            macro.setOnClickListener(v -> {
                GestureService service = GestureService.instance;
                if (service != null) {
                    service.performMacro();
                } else {
                    Toast.makeText(OverlayService.this, "Ative PULSE AIM na Acessibilidade", Toast.LENGTH_SHORT).show();
                }
            });
            WindowManager.LayoutParams buttonParams = new WindowManager.LayoutParams(
                dp(86), dp(70), windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            buttonParams.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
            buttonParams.x = dp(8);
            buttonParams.y = -dp(28);
            wm.addView(macro, buttonParams);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível desenhar overlay", Toast.LENGTH_SHORT).show();
            stopSelf();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (wm != null) {
            if (sight != null) {
                try { wm.removeView(sight); } catch (Exception ignored) {}
                sight = null;
            }
            if (macro != null) {
                try { wm.removeView(macro); } catch (Exception ignored) {}
                macro = null;
            }
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    class SightView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        SightView() { super(OverlayService.this); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(Color.argb(180, 70, 255, 177));
            p.setStrokeWidth(dp(2f));
            canvas.drawCircle(cx, cy, dp(19), p);
            canvas.drawLine(cx-dp(27), cy, cx-dp(10), cy, p);
            canvas.drawLine(cx+dp(10), cy, cx+dp(27), cy, p);
            canvas.drawLine(cx, cy-dp(27), cx, cy-dp(10), p);
            canvas.drawLine(cx, cy+dp(10), cx, cy+dp(27), p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, dp(2.5f), p);
        }
    }
}
