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
    private static final String PREF = "aim_config";
    private final String[] keys = {"fireX","fireY","aimX","aimY","pull","duration"};
    private final int[] defaultValues = {85,78,56,55,8,220};
    private final String[] labels = {
        "Posição X do disparo (%)",
        "Posição Y do disparo (%)",
        "Posição X do gesto de mira (%)",
        "Posição Y do gesto de mira (%)",
        "Deslocamento da mira (% da altura)",
        "Duração dos gestos (ms)"
    };
    private final EditText[] inputs = new EditText[6];
    private LinearLayout advanced;
    private TextView info;
    private TextView modeStatus;
    private Button lightButton, mediumButton, strongButton;
    private SharedPreferences prefs;
    private int profile;
    private boolean customizing;

    private int dp(float d) {
        return (int)(d*getResources().getDisplayMetrics().density+.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences(PREF,MODE_PRIVATE);
        profile=prefs.getInt("preset",1);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(8,15,27));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(24),dp(20),dp(30));
        scroll.addView(root);

        TextView heading=text("PULSE AIM  ⚡",29,0xff69f3b5);
        heading.setTypeface(null,1);
        root.addView(heading);
        root.addView(text("PRONTO PARA ATIVAR",12,0xffa5d8cb));
        root.addView(text("Escolha a intensidade e ative. Coordenadas e duração já vêm preenchidas.",15,0xffbed1dd));

        TextView modeHeading=text("INTENSIDADE DA PUXADA",13,Color.WHITE);
        modeHeading.setPadding(0,dp(20),0,dp(6));
        root.addView(modeHeading);

        LinearLayout modes=new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        lightButton=modeButton("LEVE");
        mediumButton=modeButton("MÉDIA");
        strongButton=modeButton("FORTE");
        modes.addView(lightButton, modeLayout());
        modes.addView(mediumButton, modeLayout());
        modes.addView(strongButton, modeLayout());
        root.addView(modes);
        modeStatus=text("",13,0xff92e0c9);
        root.addView(modeStatus);

        lightButton.setOnClickListener(v->chooseProfile(0));
        mediumButton.setOnClickListener(v->chooseProfile(1));
        strongButton.setOnClickListener(v->chooseProfile(2));

        Button launch=button("ATIVAR PULSE AIM",true);
        root.addView(launch);
        launch.setOnClickListener(v->start());

        Button stop=button("DESATIVAR OVERLAY",false);
        root.addView(stop);
        stop.setOnClickListener(v->{
            stopService(new Intent(this, OverlayService.class));
            Toast.makeText(this,"Overlay desligado",Toast.LENGTH_SHORT).show();
        });

        info=text("",13,0xffbed6dd);
        info.setPadding(0,dp(15),0,dp(8));
        root.addView(info);

        Button permission=button("CONFIGURAR PERMISSÕES (UMA VEZ)",false);
        root.addView(permission);
        permission.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())));
            } else if(GestureService.instance == null){
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else {
                Toast.makeText(this,"Permissões já ativadas",Toast.LENGTH_SHORT).show();
            }
        });

        Button more=button("AJUSTES AVANÇADOS (OPCIONAL)  ▾",false);
        root.addView(more);
        advanced=new LinearLayout(this);
        advanced.setOrientation(LinearLayout.VERTICAL);
        advanced.setVisibility(View.GONE);
        root.addView(advanced);
        more.setOnClickListener(v->{
            boolean show=advanced.getVisibility()!=View.VISIBLE;
            advanced.setVisibility(show?View.VISIBLE:View.GONE);
            more.setText(show?"OCULTAR AJUSTES  ▴":"AJUSTES AVANÇADOS (OPCIONAL)  ▾");
        });
        advanced.addView(text("As posições abaixo são porcentagens da tela. Só mude se seu HUD tiver botões em lugares diferentes.",13,0xffb6c1d3));
        for(int i=0;i<keys.length;i++){
            TextView label=text(labels[i],13,Color.WHITE);
            label.setPadding(0,dp(10),0,dp(2));
            advanced.addView(label);
            EditText field=new EditText(this);
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setSingleLine(true);
            field.setTextColor(Color.WHITE);
            field.setSelectAllOnFocus(true);
            field.setTextSize(16);
            field.setPadding(dp(14),dp(8),dp(14),dp(8));
            GradientDrawable bg=new GradientDrawable();
            bg.setColor(0xff172a3d);
            bg.setCornerRadius(dp(10));
            bg.setStroke(dp(1),0xff3b556b);
            field.setBackground(bg);
            advanced.addView(field);
            inputs[i]=field;
        }
        Button save=button("SALVAR AJUSTES MANUAIS",true);
        advanced.addView(save);
        save.setOnClickListener(v->saveInputs(true));
        Button reset=button("RESTAURAR PADRÃO DO PERFIL",false);
        advanced.addView(reset);
        reset.setOnClickListener(v->chooseProfile(profile));

        root.addView(text("Funciona por gesto manual. Não detecta inimigos, não é aimbot ou ESP e não inclui bypass. A compatibilidade com jogos depende do Android e do HUD.",12,0xff94a4b7));

        setContentView(scroll);
        chooseProfile(profile);
        refresh();
    }

    private LinearLayout.LayoutParams modeLayout() {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(53),1f);
        params.setMargins(dp(2),dp(4),dp(2),dp(4));
        return params;
    }
    private Button modeButton(String title) {
        Button b=new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(13);
        return b;
    }
    private int pullFor(int preset) {
        return preset==0?4:preset==1?8:13;
    }
    private int durationFor(int preset) {
        return preset==0?160:preset==1?220:300;
    }
    private void chooseProfile(int preset) {
        if(preset<0 || preset>2) preset=1;
        profile=preset;
        SharedPreferences.Editor ed=prefs.edit();
        ed.putInt("preset",profile);
        ed.putInt("pull",pullFor(profile));
        ed.putInt("duration",durationFor(profile));
        // Mantém posições de botões salvas pelo usuário. A intensidade só altera a puxada.
        for(int i=0;i<4;i++) if(!prefs.contains(keys[i])) ed.putInt(keys[i],defaultValues[i]);
        ed.apply();
        for(int i=0;i<inputs.length;i++)inputs[i].setText(String.valueOf(prefs.getInt(keys[i],defaultValues[i])));
        lightButton.setBackground(shape(profile==0?0xff5bf3b8:0xff20344a,profile==0?0xff5bf3b8:0xff426078));
        mediumButton.setBackground(shape(profile==1?0xff5bf3b8:0xff20344a,profile==1?0xff5bf3b8:0xff426078));
        strongButton.setBackground(shape(profile==2?0xff5bf3b8:0xff20344a,profile==2?0xff5bf3b8:0xff426078));
        lightButton.setTextColor(profile==0?0xff061e19:Color.WHITE);
        mediumButton.setTextColor(profile==1?0xff061e19:Color.WHITE);
        strongButton.setTextColor(profile==2?0xff061e19:Color.WHITE);
        modeStatus.setText(profile==0?"Puxada curta • 160 ms":profile==1?"Puxada média • 220 ms":"Puxada longa • 300 ms");
    }

    private boolean saveInputs(boolean toast) {
        int[] values=new int[6];
        try{
            for(int i=0;i<6;i++)values[i]=Integer.parseInt(inputs[i].getText().toString().trim());
        }catch(Exception e){
            Toast.makeText(this,"Preencha os campos com números",Toast.LENGTH_SHORT).show();
            return false;
        }
        for(int i=0;i<6;i++){
            int min=i==5?70:1;
            int max=i==5?1000:(i==4?40:99);
            if(values[i]<min || values[i]>max){
                Toast.makeText(this,labels[i]+": "+min+" a "+max,Toast.LENGTH_LONG).show();
                return false;
            }
        }
        SharedPreferences.Editor ed=prefs.edit();
        for(int i=0;i<6;i++)ed.putInt(keys[i],values[i]);
        ed.apply();
        if(toast)Toast.makeText(this,"Ajustes salvos",Toast.LENGTH_SHORT).show();
        return true;
    }
    private void start(){
        if(!Settings.canDrawOverlays(this)){
            Toast.makeText(this,"Permita a sobreposição para continuar",Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:"+getPackageName())));
            return;
        }
        if(GestureService.instance == null){
            Toast.makeText(this,"Ative PULSE AIM na Acessibilidade",Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        if(advanced.getVisibility()==View.VISIBLE && !saveInputs(false))return;
        startForegroundService(new Intent(this,OverlayService.class));
        Toast.makeText(this,"PULSE AIM ativado",Toast.LENGTH_SHORT).show();
        refresh();
    }
    private void refresh(){
        if(info==null)return;
        boolean overlay=Settings.canDrawOverlays(this);
        boolean gesture=GestureService.instance!=null;
        info.setText("Sobreposição: "+(overlay?"OK":"permissão pendente")
            +"  •  Acessibilidade: "+(gesture?"OK":"permissão pendente"));
    }
    @Override protected void onResume(){super.onResume();refresh();}
    private TextView text(String t,int size,int color){
        TextView v=new TextView(this);
        v.setText(t);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(0,dp(6),0,dp(6));return v;
    }
    private GradientDrawable shape(int color,int border){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setStroke(dp(1),border);d.setCornerRadius(dp(12));return d;
    }
    private Button button(String label,boolean primary) {
        Button b=new Button(this);
        b.setText(label);b.setAllCaps(false);b.setTextSize(14);
        b.setTextColor(primary?0xff061e19:Color.WHITE);
        b.setBackground(shape(primary?0xff60f5b9:0xff20344a,primary?0xff60f5b9:0xff426078));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));
        lp.topMargin=dp(12);b.setLayoutParams(lp);return b;
    }
}
