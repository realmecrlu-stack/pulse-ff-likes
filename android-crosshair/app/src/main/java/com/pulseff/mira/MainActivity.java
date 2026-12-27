package com.pulseff.mira;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String PREFS = "trick_lock_v3";
    private SharedPreferences config;
    private LinearLayout panel;
    private TextView lockStatus;

    private int dp(float x) {
        return (int)(x * getResources().getDisplayMetrics().density + .5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        config = getSharedPreferences(PREFS, MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff0d1723);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(25), dp(20), dp(36));
        scroll.addView(panel);

        label("TRICK LOCK V3", 29, 0xff6ef3b8);
        label("Realme C75 4G  |  Android 16  |  Sem root", 13, 0xffaac4d2);
        label("Posicione o botão TRICK em cima do botão de tiro. Segure TRICK por 0,6 segundo para travar ou destravar. Travado, um toque faz uma única puxada.", 16, Color.WHITE);
        label("Limite de subida e desaceleração mantêm a trajetória vertical. O aplicativo não identifica a cabeça dos inimigos.", 14, 0xffcedfe9);

        slider("Limite da puxada", "drag_px", 42, 12, 125, " px");
        slider("Duração suave", "duration_ms", 180, 120, 350, " ms");
        slider("Intervalo entre toques", "cooldown_ms", 550, 250, 1500, " ms");

        lockStatus = label("", 15, 0xff9fe8cd);
        updateLockStatus();
        Button lock = button("TRAVAR / DESTRAVAR TRICK");
        lock.setOnClickListener(v -> {
            boolean stateNow = !config.getBoolean("locked", false);
            config.edit().putBoolean("locked", stateNow).apply();
            updateLockStatus();
        });

        Button restore = button("RESTAURAR PUXADA ESTÁVEL");
        restore.setOnClickListener(v -> {
            config.edit().putInt("drag_px", 42)
                .putInt("duration_ms", 180)
                .putInt("cooldown_ms", 550).apply();
            recreate();
        });

        Button access = button("ATIVAR BOTÃO TRICK");
        access.setOnClickListener(v -> startActivity(
            new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        label("PASSO 1: toque em ATIVAR BOTÃO TRICK e habilite o serviço Trick Lock V3 em Acessibilidade.", 14, 0xffb9cadb);
        label("PASSO 2: abra Free Fire, arraste TRICK até cobrir o botão de tiro e segure para travar.", 14, 0xffb9cadb);
        label("PASSO 3: toque no TRICK travado. O controle fica na posição salva, inclusive após voltar ao jogo.", 14, 0xffb9cadb);
        label("Dica: comece com 42 px, teste em treino e reduza o limite se ultrapassar o ponto desejado. Não há rastreamento de alvos ou correção da mira após o gesto.", 13, 0xff94a9bb);
        setContentView(scroll);
    }

    private void updateLockStatus() {
        if (lockStatus != null) lockStatus.setText(
            "TRICK: " + (config.getBoolean("locked", false) ? "TRAVADO" : "LIVRE PARA ARRASTAR"));
    }

    @Override protected void onResume() {
        super.onResume();
        updateLockStatus();
    }

    private TextView label(String message, int size, int color) {
        TextView label = new TextView(this);
        label.setText(message);
        label.setTextColor(color);
        label.setTextSize(size);
        label.setGravity(Gravity.START);
        label.setPadding(0, dp(9), 0, dp(12));
        panel.addView(label);
        return label;
    }

    private Button button(String name) {
        Button button = new Button(this);
        button.setText(name);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xff205345);
        shape.setCornerRadius(dp(12));
        shape.setStroke(dp(1), 0xff62eeb3);
        button.setBackground(shape);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, dp(52));
        layout.setMargins(0, dp(9), 0, dp(9));
        panel.addView(button, layout);
        return button;
    }

    private void slider(String name, String key, int def, int min, int max, String unit) {
        TextView text = label("", 15, Color.WHITE);
        int value = Math.min(max, Math.max(min, config.getInt(key, def)));
        text.setText(name + ": " + value + unit);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max-min);
        seek.setProgress(value-min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int next = progress+min;
                text.setText(name + ": " + next + unit);
                if (fromUser) config.edit().putInt(key, next).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        panel.addView(seek);
    }
}
