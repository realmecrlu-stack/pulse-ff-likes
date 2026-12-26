package com.pulseff.mira;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private final String[] keys = {"fireX","fireY","aimX","aimY","pull","duration"};
    private final int[] defaults = {85,78,56,55,8,220};
    private final String[] labels = {
        "Botão de tiro: posição X (%)",
        "Botão de tiro: posição Y (%)",
        "Área da mira: posição X (%)",
        "Área da mira: posição Y (%)",
        "Puxada para cima (% da altura)",
        "Duração do disparo + puxada (ms)"
    };
    private final EditText[] fields = new EditText[6];
    private TextView status;

    private int dp(float d) { return (int)(d * getResources().getDisplayMetrics().density + .5f); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(9,15,27));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(26),dp(22),dp(32));
        scroll.addView(root);

        TextView title = text("PULSE AIM  ⚡", 28, Color.rgb(83,245,180));
        title.setTypeface(null, 1);
        root.addView(title);
        root.addView(text("Macro de disparo + puxada de mira por gesto • Android", 14, Color.rgb(188,208,221)));
        root.addView(text("Configure os pontos de toque conforme seu HUD. A ativação é manual pelo botão flutuante PULL + FIRE.", 13, Color.rgb(155,184,198)));

        SharedPreferences prefs = getSharedPreferences("aim_config", MODE_PRIVATE);
        for (int i=0;i<keys.length;i++) {
            TextView label = text(labels[i],14,Color.WHITE);
            label.setPadding(0,dp(12),0,dp(5));
            root.addView(label);
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setText(String.valueOf(prefs.getInt(keys[i],defaults[i])));
            input.setSelectAllOnFocus(true);
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
            input.setTextColor(Color.WHITE);
            input.setHintTextColor(Color.GRAY);
            input.setPadding(dp(14),dp(9),dp(14),dp(9));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.rgb(21,36,53));
            bg.setCornerRadius(dp(10));
            bg.setStroke(dp(1),Color.rgb(53,75,95));
            input.setBackground(bg);
            root.addView(input);
            fields[i]=input;
        }
        Button save = button("SALVAR CALIBRAÇÃO");
        root.addView(save);
        save.setOnClickListener(v->save());

        Button overlay = button("1. PERMITIR SOBREPOSIÇÃO");
        root.addView(overlay);
        overlay.setOnClickListener(v->{
            if (!Settings.canDrawOverlays(this)) {
                Intent intent=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()));
                startActivity(intent);
            } else Toast.makeText(this,"Sobreposição já autorizada",Toast.LENGTH_SHORT).show();
        });

        Button accessibility = button("2. HABILITAR ACESSIBILIDADE");
        root.addView(accessibility);
        accessibility.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button start = button("3. INICIAR MIRA + MACRO");
        root.addView(start);
        start.setOnClickListener(v->{
            if (!save()) return;
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this,"Permita sobreposição primeiro",Toast.LENGTH_LONG).show();return;
            }
            startForegroundService(new Intent(this, OverlayService.class));
            Toast.makeText(this,"Botão PULL + FIRE ativado",Toast.LENGTH_SHORT).show();
            refresh();
        });

        Button stop = button("PARAR BOTÃO E MIRA");
        root.addView(stop);
        stop.setOnClickListener(v->{
            stopService(new Intent(this,OverlayService.class));
            Toast.makeText(this,"Overlay parado",Toast.LENGTH_SHORT).show();
        });

        status = text("",13,Color.rgb(172,213,207));
        status.setPadding(0,dp(20),0,0);
        root.addView(status);
        root.addView(text("Não há detecção de inimigos, acesso à memória do jogo, wallhack ou bypass. O Android pode cancelar gestos dependendo do aparelho e jogo.",12,Color.rgb(147,164,184)));
        setContentView(scroll);
        refresh();
    }

    private boolean save() {
        int[] values=new int[fields.length];
        try {
            for(int i=0;i<fields.length;i++) values[i]=Integer.parseInt(fields[i].getText().toString().trim());
        } catch(Exception e) {
            Toast.makeText(this,"Preencha todos os campos com números",Toast.LENGTH_SHORT).show();
            return false;
        }
        for(int i=0;i<values.length;i++) {
            int min=i==5?70:1;
            int max=i==5?1000:(i==4?40:99);
            if(values[i]<min || values[i]>max) {
                Toast.makeText(this,labels[i]+": informe "+min+" a "+max,Toast.LENGTH_LONG).show();
                return false;
            }
        }
        SharedPreferences.Editor editor=getSharedPreferences("aim_config",MODE_PRIVATE).edit();
        for(int i=0;i<values.length;i++) editor.putInt(keys[i],values[i]);
        editor.apply();
        Toast.makeText(this,"Calibração salva",Toast.LENGTH_SHORT).show();
        return true;
    }

    private void refresh() {
        if(status!=null)status.setText("Overlay: "+(Settings.canDrawOverlays(this)?"permitido":"pendente")
            +"  •  Acessibilidade: "+(GestureService.instance!=null?"ativa":"não ativada"));
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private TextView text(String value,int size,int color) {
        TextView view=new TextView(this);
        view.setText(value);view.setTextColor(color);view.setTextSize(size);
        view.setPadding(0,dp(7),0,dp(7));
        return view;
    }

    private Button button(String label) {
        Button btn=new Button(this);
        btn.setText(label);btn.setAllCaps(false);
        btn.setTextColor(Color.rgb(3,23,28));
        btn.setTextSize(14);
        GradientDrawable d=new GradientDrawable();
        d.setColor(Color.rgb(92,225,180));
        d.setCornerRadius(dp(12));
        btn.setBackground(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,dp(49));
        lp.topMargin=dp(12);
        btn.setLayoutParams(lp);
        return btn;
    }
}
