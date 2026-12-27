package com.pulseff.mira;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;
import android.widget.Toast;

public final class GestureService extends AccessibilityService {
    private static final String PREFS = "trick_lock_v3";
    private static final int BUTTON_WIDTH = 74;
    private static final int BUTTON_HEIGHT = 60;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private TextView button;
    private SharedPreferences prefs;
    private boolean locked;
    private boolean running;
    private long lastRun = -100000L;

    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (p, key) -> {
        if ("locked".equals(key)) {
            locked = p.getBoolean("locked", false);
            paintButton();
        }
    };

    private int dp(float value) {
        return (int) (getResources().getDisplayMetrics().density * value + .5f);
    }

    private static int clamp(int number, int low, int high) {
        return Math.max(low, Math.min(high, number));
    }

    private Point displaySize() {
        Point p = new Point();
        if (windowManager != null) {
            Display display = windowManager.getDefaultDisplay();
            if (display != null) display.getRealSize(p);
        }
        return p;
    }

    private boolean landscape() {
        Point p = displaySize();
        return p.x >= p.y;
    }

    private String xKey() { return landscape() ? "land_x" : "port_x"; }
    private String yKey() { return landscape() ? "land_y" : "port_y"; }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        locked = prefs.getBoolean("locked", false);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        showButton();
    }

    private GradientDrawable shape(int fill, int outline) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(fill);
        result.setCornerRadius(dp(17));
        result.setStroke(dp(2), outline);
        return result;
    }

    private void paintButton() {
        if (button == null) return;
        button.setText(locked ? "TRICK\nFIXO" : "TRICK\nMOVER");
        button.setBackground(locked
            ? shape(0xf21c5444, 0xff75f7ba)
            : shape(0xf26c4a1b, 0xffffca71));
        button.setContentDescription(locked
            ? "Trick travado. Toque para puxada; segure para destravar."
            : "Trick livre. Arraste até o botão de tiro; segure para travar.");
    }

    private void showButton() {
        if (windowManager == null || button != null) return;
        Point screen = displaySize();
        if (screen.x < 50 || screen.y < 50) return;
        button = new TextView(this);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(Color.WHITE);
        button.setTextSize(13f);
        button.setTypeface(null, 1);
        paintButton();
        params = new WindowManager.LayoutParams(
            dp(BUTTON_WIDTH), dp(BUTTON_HEIGHT),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = clamp(prefs.getInt(xKey(), (int)(screen.x * .82f)),
                         0, Math.max(0, screen.x - dp(BUTTON_WIDTH)));
        params.y = clamp(prefs.getInt(yKey(), (int)(screen.y * .63f)),
                         0, Math.max(0, screen.y - dp(BUTTON_HEIGHT)));

        button.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY;
            int originX, originY;
            long pressAt;
            boolean moved;

            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getRawX();
                        startY = event.getRawY();
                        originX = params.x;
                        originY = params.y;
                        pressAt = SystemClock.uptimeMillis();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(event.getRawX() - startX);
                        int dy = Math.round(event.getRawY() - startY);
                        if (Math.abs(dx) > dp(10) || Math.abs(dy) > dp(10)) moved = true;
                        if (!locked && moved) {
                            Point screen = displaySize();
                            params.x = clamp(originX + dx, 0,
                                             Math.max(0, screen.x - dp(BUTTON_WIDTH)));
                            params.y = clamp(originY + dy, 0,
                                             Math.max(0, screen.y - dp(BUTTON_HEIGHT)));
                            try { windowManager.updateViewLayout(button, params); }
                            catch (RuntimeException ignored) { }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            if (!locked) savePosition();
                        } else if (SystemClock.uptimeMillis() - pressAt >= 600L) {
                            locked = !locked;
                            prefs.edit().putBoolean("locked", locked).apply();
                            paintButton();
                            Toast.makeText(GestureService.this,
                                locked ? "TRICK travado" : "TRICK destravado",
                                Toast.LENGTH_SHORT).show();
                        } else if (locked) {
                            trigger();
                        } else {
                            Toast.makeText(GestureService.this,
                                "Arraste e segure TRICK para travar",
                                Toast.LENGTH_SHORT).show();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            windowManager.addView(button, params);
        } catch (RuntimeException e) {
            button = null;
            params = null;
        }
    }

    private void savePosition() {
        if (params == null) return;
        prefs.edit().putInt(xKey(), params.x).putInt(yKey(), params.y).apply();
    }

    private void trigger() {
        if (!locked || running || button == null || params == null) return;
        long now = SystemClock.uptimeMillis();
        int cooldown = clamp(prefs.getInt("cooldown_ms", 550), 250, 1500);
        if (now - lastRun < cooldown) return;
        lastRun = now;
        running = true;

        // Uma janela de acessibilidade é considerada confiável pelo Android.
        // Desativa a captura de toque antes de injetar o gesto na janela de baixo.
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            windowManager.updateViewLayout(button, params);
        } catch (RuntimeException e) {
            finishGesture();
            return;
        }
        handler.postDelayed(this::injectStroke, 50L);
    }

    private void injectStroke() {
        if (button == null || params == null) {
            finishGesture();
            return;
        }
        Point screen = displaySize();
        int centerX = clamp(params.x + dp(BUTTON_WIDTH) / 2, 2, screen.x - 2);
        int centerY = clamp(params.y + dp(BUTTON_HEIGHT) / 2, 2, screen.y - 2);

        int configured = clamp(prefs.getInt("drag_px", 42), 12, 125);
        int limit = Math.max(12, Math.min(125,
            Math.round(Math.min(screen.x, screen.y) * .14f)));
        int distance = Math.min(configured, Math.min(limit, centerY - 2));
        int durationMs = clamp(prefs.getInt("duration_ms", 180), 120, 350);

        if (distance < 1) {
            finishGesture();
            return;
        }

        // Subida monotônica com desaceleração progressiva: nunca retorna para baixo.
        Path path = new Path();
        path.moveTo(centerX, centerY);
        for (int i = 1; i <= 16; i++) {
            float t = i / 16f;
            float eased = 1f - (1f - t) * (1f - t);
            path.lineTo(centerX, centerY - distance * eased);
        }

        GestureDescription description = new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build();
        try {
            boolean accepted = dispatchGesture(description, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription g) { finishGesture(); }
                @Override public void onCancelled(GestureDescription g) { finishGesture(); }
            }, handler);
            if (!accepted) finishGesture();
        } catch (RuntimeException ex) {
            finishGesture();
        }
    }

    private void finishGesture() {
        handler.postDelayed(() -> {
            running = false;
            if (params != null && button != null) {
                params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try { windowManager.updateViewLayout(button, params); }
                catch (RuntimeException ignored) { }
            }
        }, 65L);
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        handler.postDelayed(() -> {
            if (button == null || params == null || running) return;
            Point screen = displaySize();
            params.x = clamp(prefs.getInt(xKey(), (int)(screen.x * .82f)),
                0, Math.max(0, screen.x - dp(BUTTON_WIDTH)));
            params.y = clamp(prefs.getInt(yKey(), (int)(screen.y * .63f)),
                0, Math.max(0, screen.y - dp(BUTTON_HEIGHT)));
            try { windowManager.updateViewLayout(button, params); }
            catch (RuntimeException ignored) { }
        }, 200L);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { finishGesture(); }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(listener);
        if (button != null && windowManager != null) {
            try { windowManager.removeView(button); }
            catch (RuntimeException ignored) { }
        }
        button = null;
        params = null;
        super.onDestroy();
    }
}
