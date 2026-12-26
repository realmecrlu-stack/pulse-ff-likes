package com.pulseff.mira;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.graphics.Point;
import android.view.WindowManager;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class GestureService extends AccessibilityService {
    public static volatile GestureService instance;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // O serviço injeta gestos apenas sob comando do usuário.
    }

    @Override public void onInterrupt() {}

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    private static int clamp(int value, int lo, int hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    public void performMacro() {
        try {
            SharedPreferences prefs = getSharedPreferences("aim_config", MODE_PRIVATE);
            WindowManager wm = (WindowManager)getSystemService(WINDOW_SERVICE);
            Point size = new Point();
            Display display = wm.getDefaultDisplay();
            display.getRealSize(size);
            if (size.x < 100 || size.y < 100) {
                Toast.makeText(this, "Tela não detectada", Toast.LENGTH_SHORT).show();
                return;
            }

            float fireX = size.x * clamp(prefs.getInt("fireX", 85), 1, 99) / 100f;
            float fireY = size.y * clamp(prefs.getInt("fireY", 78), 1, 99) / 100f;
            float aimX  = size.x * clamp(prefs.getInt("aimX", 56), 1, 99) / 100f;
            float aimY  = size.y * clamp(prefs.getInt("aimY", 55), 1, 99) / 100f;
            float endY  = Math.max(3f, aimY - size.y * clamp(prefs.getInt("pull", 8), 1, 40) / 100f);
            int ms = clamp(prefs.getInt("duration", 220), 70, 1000);

            // Pressiona o botão de tiro enquanto desliza a câmera para cima.
            Path shoot = new Path();
            shoot.moveTo(fireX, fireY);
            shoot.lineTo(fireX + 0.5f, fireY);
            Path aim = new Path();
            aim.moveTo(aimX, aimY);
            aim.lineTo(aimX, endY);

            GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(shoot, 0, ms))
                .addStroke(new GestureDescription.StrokeDescription(aim, 0, ms))
                .build();

            boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
                @Override public void onCancelled(GestureDescription gd) {
                    Toast.makeText(GestureService.this, "Gesto cancelado pelo sistema", Toast.LENGTH_SHORT).show();
                }
            }, null);
            if (!accepted) Toast.makeText(this, "O Android recusou o gesto", Toast.LENGTH_SHORT).show();
        } catch (Exception exception) {
            Toast.makeText(this, "Falha ao executar gesto", Toast.LENGTH_SHORT).show();
        }
    }
}
