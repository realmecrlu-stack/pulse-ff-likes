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
    private static final String PREF = "trick_lock_v3";
    private SharedPreferences prefs;
    private LinearLayout column;
    private TextView status;
    private TextView diagnostics;
    private Button toggleMode;

    private int dp(float x) {
        return (int)(getResources().getDisplayMetrics().density*x+.5f);
    }

    @Override public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        prefs = getSharedPreferences(PREF, MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff08151b);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(column);

        addLabel("TRICK  V4", 32, 0xff74f7b1);
        addLabel("BOTÃO REDONDO  •  SEM ROOT  •  ANDROID 16", 12, 0xffadd9cc);
        addLabel("Mudança principal: ao PRESSIONAR o TRICK travado, o gesto começa imediatamente. Segurar o TRICK não destrava mais.", 16, Color.WHITE);
        addLabel("O gesto mantém o tiro no ponto escolhido, arrasta para cima e segura no topo. Não tem correção para baixo nem oscilação lateral.", 14, 0xffd6e6ef);

        status = addLabel("", 15, 0xff89ffb8);
        Button lock = actionButton("TRAVAR / DESTRAVAR POSIÇÃO");
        lock.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean("locked", false);
            prefs.edit().putBoolean("locked", next).apply();
            refresh();
        });
        addLabel("TRICK laranja: arraste em cima do tiro. Depois volte aqui e TRAVE. TRICK verde: toque e execute.", 13, 0xffa9c4d4);

        slider("Subida máxima (calibre por distância)", "drag_px",
            46, 8, 160, " px");
        slider("Duração da puxada", "duration_ms", 185, 90, 450, " ms");
        slider("Segurar no topo", "hold_ms", 280, 50, 950, " ms");
        slider("Intervalo entre ativações", "cooldown_ms", 520, 200, 1800, " ms");

        toggleMode = actionButton("");
        toggleMode.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean("simple_mode", false);
            prefs.edit().putBoolean("simple_mode", next).apply();
            refresh();
        });

        Button reset = actionButton("RESTAURAR AJUSTES ESTÁVEIS");
        reset.setOnClickListener(v -> {
            prefs.edit().putInt("drag_px", 46)
                .putInt("duration_ms", 185).putInt("hold_ms", 280)
                .putInt("cooldown_ms", 520).putBoolean("simple_mode", false)
                .apply();
            recreate();
        });

        Button permission = actionButton("ATIVAR / VERIFICAR ACESSIBILIDADE");
        permission.setOnClickListener(v -> startActivity(
            new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        diagnostics = addLabel("", 13, 0xff94d5ed);
        Button refresh = actionButton("ATUALIZAR DIAGNÓSTICO");
        refresh.setOnClickListener(v -> refresh());

        addLabel("1. Ative Trick Lock V4 na acessibilidade. Se usou V3, desative e reative o serviço depois de instalar.", 14, Color.WHITE);
        addLabel("2. Abra o treino do Free Fire, arraste o círculo laranja sobre o centro exato do seu botão de tiro.", 14, Color.WHITE);
        addLabel("3. Volte à tela do app e toque TRAVAR. O círculo fica verde na posição salva.", 14, Color.WHITE);
        addLabel("4. Toque no TRICK verde: envia toque de tiro, subida suave e sustentação. Se o jogo só reconhecer um toque, troque para MODO SIMPLES.", 14, Color.WHITE);
        addLabel("A subida é um limite fixo, não um travamento de cabeça. Sem identificação do alvo não há garantia de HS ou de compensação do recuo próprio da arma.", 13, 0xffb0becd);

        setContentView(scroll);
        refresh();
    }

    private TextView addLabel(String text, int fontSize, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(fontSize);
        v.setTextColor(color);
        v.setPadding(0,dp(7),0,dp(9));
        column.addView(v);
        return v;
    }

    private Button actionButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xff1c5848);
        background.setCornerRadius(dp(13));
        background.setStroke(dp(1), 0xff74f7b1);
        b.setBackground(background);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1,dp(52));
        l.setMargins(0,dp(7),0,dp(6));
        column.addView(b,l);
        return b;
    }

    private void slider(String title, String key, int defaultValue,
                        int min, int max, String suffix) {
        TextView info = addLabel("", 15, 0xffe2eaf2);
        int current = Math.max(min,Math.min(max,prefs.getInt(key,defaultValue)));
        info.setText(title+": "+current+suffix);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max-min);
        bar.setProgress(current-min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress,
                                                     boolean user) {
                int actual = progress + min;
                info.setText(title+": "+actual+suffix);
                if (user) prefs.edit().putInt(key,actual).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        column.addView(bar);
    }

    private void refresh() {
        if (status == null) return;
        status.setText(prefs.getBoolean("locked",false)
            ? "TRICK TRAVADO  ● VERDE" : "TRICK SOLTO  ● LARANJA");
        toggleMode.setText(prefs.getBoolean("simple_mode",false)
            ? "MODO: GESTO SIMPLES (toque + arrasto)"
            : "MODO: PRESSÃO + ARRASTO + SEGURAR");
        diagnostics.setText("Gestos iniciados: "+prefs.getInt("attempts",0)+
            "   •   Concluídos: "+prefs.getInt("completed",0)+
            "   •   Cancelados: "+prefs.getInt("cancelled",0));
    }

    @Override protected void onResume() {
        super.onResume();
        if (prefs != null) refresh();
    }
}
