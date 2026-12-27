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

/**
 * TRICK V4: acessibilidade sem root. O único alvo do gesto é o ponto
 * escolhido pelo próprio operador; não há leitura ou busca de adversários.
 */
public final class GestureService extends AccessibilityService {
    private static final String PREFS = "trick_lock_v3";
    private static final int DIAMETER_DP = 62;
    private static final int COOLDOWN_MIN_MS = 200;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private TextView trick;
    private SharedPreferences prefs;
    private boolean locked;
    private boolean dispatching;
    private long lastTriggerMs = -100000L;
    private int endpointX, endpointY;
    private int originX, originY;

    private final SharedPreferences.OnSharedPreferenceChangeListener changes =
        (shared, key) -> {
            if ("locked".equals(key)) {
                locked = shared.getBoolean("locked", false);
                updateAppearance();
            }
        };

    private int dp(float value) {
        return (int) (getResources().getDisplayMetrics().density * value + .5f);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private Point realScreen() {
        Point point = new Point();
        if (wm != null) {
            Display display = wm.getDefaultDisplay();
            if (display != null) display.getRealSize(point);
        }
        return point;
    }

    private String xPref() {
        Point p = realScreen();
        return p.x >= p.y ? "land_x" : "port_x";
    }
    private String yPref() {
        Point p = realScreen();
        return p.x >= p.y ? "land_y" : "port_y";
    }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(changes);
        locked = prefs.getBoolean("locked", false);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        showCircle();
    }

    private GradientDrawable circle(int color, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(2.5f), border);
        return d;
    }

    private void updateAppearance() {
        if (trick == null) return;
        trick.setText(locked ? "TRICK" : "TRICK\n↕");
        trick.setTextSize(locked ? 13f : 12f);
        trick.setBackground(locked
            ? circle(0xed123d32, 0xff68f5af)
            : circle(0xe05e3f1b, 0xffffc46b));
        trick.setContentDescription(locked
            ? "Trick travado, toque para disparo com puxada."
            : "Trick solto, arraste para posicionar.");
    }

    private void showCircle() {
        if (wm == null || trick != null) return;
        Point screen = realScreen();
        if (screen.x < 100 || screen.y < 100) return;

        trick = new TextView(this);
        trick.setGravity(Gravity.CENTER);
        trick.setTextColor(Color.WHITE);
        trick.setTypeface(null, 1);
        trick.setIncludeFontPadding(false);
        updateAppearance();

        lp = new WindowManager.LayoutParams(dp(DIAMETER_DP), dp(DIAMETER_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = clamp(prefs.getInt(xPref(), (int)(screen.x*.81f)),
            0, Math.max(0, screen.x - dp(DIAMETER_DP)));
        lp.y = clamp(prefs.getInt(yPref(), (int)(screen.y*.65f)),
            0, Math.max(0, screen.y - dp(DIAMETER_DP)));

        trick.setOnTouchListener(new View.OnTouchListener() {
            int startPosX, startPosY;
            float startRawX, startRawY;
            boolean moved;

            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startRawX = event.getRawX();
                        startRawY = event.getRawY();
                        startPosX = lp.x;
                        startPosY = lp.y;
                        moved = false;
                        // No modo travado, o gesto começa AO PRESSIONAR,
                        // não ao soltar e não depois de uma pressão longa.
                        if (locked) trigger();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!locked && !dispatching) {
                            int dx = Math.round(event.getRawX() - startRawX);
                            int dy = Math.round(event.getRawY() - startRawY);
                            if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5))
                                moved = true;
                            if (moved) {
                                Point s = realScreen();
                                lp.x = clamp(startPosX + dx, 0,
                                    Math.max(0, s.x-dp(DIAMETER_DP)));
                                lp.y = clamp(startPosY + dy, 0,
                                    Math.max(0, s.y-dp(DIAMETER_DP)));
                                try { wm.updateViewLayout(trick, lp); }
                                catch (RuntimeException ignored) { }
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!locked && moved) savePosition();
                        // NÃO destrava ao segurar: a trava é separada no aplicativo.
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                    default:
                        return false;
                }
            }
        });

        try { wm.addView(trick, lp); }
        catch (RuntimeException ex) { trick = null; lp = null; }
    }

    private void savePosition() {
        if (lp == null) return;
        prefs.edit().putInt(xPref(), lp.x).putInt(yPref(), lp.y).apply();
    }

    private void trigger() {
        if (!locked || dispatching || lp == null || trick == null) return;
        long now = SystemClock.uptimeMillis();
        int cooldown = clamp(prefs.getInt("cooldown_ms", 520),
            COOLDOWN_MIN_MS, 1800);
        if (now-lastTriggerMs < cooldown) return;

        lastTriggerMs = now;
        dispatching = true;
        Point screen = realScreen();
        originX = clamp(lp.x + dp(DIAMETER_DP)/2, 2, screen.x-2);
        originY = clamp(lp.y + dp(DIAMETER_DP)/2, 2, screen.y-2);
        int chosen = clamp(prefs.getInt("drag_px", 46), 8, 160);
        int maxTravel = Math.max(8, Math.round(Math.min(screen.x, screen.y)*.19f));
        endpointX = originX;
        endpointY = originY-clamp(chosen, 1, Math.min(Math.min(maxTravel, originY-3), 160));

        if (endpointY >= originY) {
            finishWithError("Posicione TRICK mais abaixo.");
            return;
        }
        prefs.edit().putInt("attempts", prefs.getInt("attempts", 0)+1).apply();

        // Desfaz interceptação da janela flutuante antes da injeção.
        lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.updateViewLayout(trick, lp);
        } catch (RuntimeException ex) {
            finishWithError("Falha ao liberar toque.");
            return;
        }
        main.postDelayed(this::startGesture, 55);
    }

    private void startGesture() {
        if (trick == null || !dispatching || lp == null) return;
        if (prefs.getBoolean("simple_mode", false)) {
            singleGesture();
            return;
        }

        // Fase 1: verdadeiro TOUCH_DOWN e breve sustentação no botão de tiro.
        Path holdStart = new Path();
        holdStart.moveTo(originX, originY);
        GestureDescription.StrokeDescription first =
            new GestureDescription.StrokeDescription(holdStart, 0L, 65L, true);
        dispatchPhase(first, () -> movePhase(first),
            "O Android cancelou a pressão inicial.");
    }

    private void movePhase(GestureDescription.StrokeDescription previous) {
        Path rising = risingPath();
        int ms = clamp(prefs.getInt("duration_ms", 185), 90, 450);
        GestureDescription.StrokeDescription move =
            previous.continueStroke(rising, 0L, ms, true);
        dispatchPhase(move, () -> holdAtTop(move),
            "O Android cancelou a subida.");
    }

    private Path risingPath() {
        Path p = new Path();
        p.moveTo(originX, originY);
        float dist = originY-endpointY;
        // Subida estritamente monotônica. Desacelera perto do teto.
        for (int i=1; i<=20; i++) {
            float t = i/20f;
            float ease = 1f - (1f-t)*(1f-t)*(1f-t);
            p.lineTo(originX, originY-ease*dist);
        }
        p.lineTo(originX, endpointY);
        return p;
    }

    private void holdAtTop(GestureDescription.StrokeDescription previous) {
        Path atTop = new Path();
        atTop.moveTo(endpointX, endpointY);
        int holdMs = clamp(prefs.getInt("hold_ms", 280), 50, 950);
        GestureDescription.StrokeDescription last =
            previous.continueStroke(atTop, 0L, holdMs, false);
        dispatchPhase(last, this::finishSuccess,
            "O Android cancelou a sustentação.");
    }

    private void dispatchPhase(GestureDescription.StrokeDescription stroke,
                               Runnable onComplete, String cancelMessage) {
        try {
            GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke).build();
            boolean accepted = dispatchGesture(gesture,
                new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) {
                        if (dispatching) onComplete.run();
                    }
                    @Override public void onCancelled(GestureDescription g) {
                        finishWithError(cancelMessage);
                    }
                }, main);
            if (!accepted) finishWithError("Android recusou o gesto.");
        } catch (RuntimeException ex) {
            finishWithError("Falha na sequência de gestos.");
        }
    }

    // Compatibilidade: uma única trajetória se o OEM cancelar strokes continuados.
    private void singleGesture() {
        Path rising = risingPath();
        long duration = clamp(prefs.getInt("duration_ms", 185), 90, 450);
        GestureDescription.StrokeDescription stroke =
            new GestureDescription.StrokeDescription(rising, 0L, duration, false);
        dispatchPhase(stroke, this::finishSuccess,
            "O Android cancelou o gesto simples.");
    }

    private void finishSuccess() {
        prefs.edit().putInt("completed", prefs.getInt("completed", 0)+1).apply();
        resetAfterGesture();
    }

    private void finishWithError(String detail) {
        if (prefs != null) {
            prefs.edit().putInt("cancelled", prefs.getInt("cancelled", 0)+1).apply();
        }
        Toast.makeText(this, detail, Toast.LENGTH_SHORT).show();
        resetAfterGesture();
    }

    private void resetAfterGesture() {
        main.postDelayed(() -> {
            dispatching = false;
            if (trick != null && lp != null) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try { wm.updateViewLayout(trick, lp); }
                catch (RuntimeException ignored) { }
            }
        }, 75L);
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        main.postDelayed(() -> {
            if (trick == null || lp == null || dispatching) return;
            Point s = realScreen();
            lp.x = clamp(prefs.getInt(xPref(), (int)(s.x*.81f)),
                0, Math.max(0,s.x-dp(DIAMETER_DP)));
            lp.y = clamp(prefs.getInt(yPref(), (int)(s.y*.65f)),
                0, Math.max(0,s.y-dp(DIAMETER_DP)));
            try { wm.updateViewLayout(trick, lp); }
            catch (RuntimeException ignored) { }
        }, 180L);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { resetAfterGesture(); }

    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(changes);
        if (trick != null && wm != null) {
            try { wm.removeView(trick); }
            catch (RuntimeException ignored) { }
        }
        trick = null;
        lp = null;
        super.onDestroy();
    }
}
