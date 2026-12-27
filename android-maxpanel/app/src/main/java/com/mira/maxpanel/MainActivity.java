package com.mira.maxpanel;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private LinearLayout root;
    private TextView status;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private TextView text(String message,int size,int color){
        TextView t=new TextView(this);t.setText(message);t.setTextSize(size);
        t.setTextColor(color);t.setPadding(0,dp(8),0,dp(8));root.addView(t);return t;
    }
    private void action(String text,Runnable callback){
        Button button=new Button(this);button.setText(text);button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(0xff175548);shape.setStroke(dp(1),0xff76ffbd);shape.setCornerRadius(dp(13));
        button.setBackground(shape);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(53));
        p.setMargins(0,dp(7),0,dp(7));root.addView(button,p);
        button.setOnClickListener(v->callback.run());
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff09141d);
        root=new LinearLayout(this);root.setPadding(dp(20),dp(20),dp(20),dp(30));
        root.setOrientation(LinearLayout.VERTICAL);scroll.addView(root);
        text("MAX PANEL • AIDE",28,0xff6ef9b6);
        text("Android 16  |  ARM64  |  Sem root",13,0xffb0d7d1);
        text("Menu real de configurações com botão redondo flutuante. Alterna Aimbot ON/OFF, FOV, suavização e alvo cabeça. Não injeta código no Free Fire MAX.",15,Color.WHITE);
        action("PERMITIR SOBREPOSIÇÃO",()->startActivity(
            new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:"+getPackageName()))));
        action("ABRIR MENU",()->{
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())));return;
            }
            try{startForegroundService(new Intent(this,OverlayService.class));}
            catch(Exception ex){status.setText("Falha: "+ex.getMessage());}
        });
        action("FECHAR MENU",()->stopService(new Intent(this,OverlayService.class)));
        action("ATUALIZAR JNI",()->refresh());
        status=text("",13,0xffa5f6c9);
        text("Este aplicativo é um painel independente. Não inclui Aimbot implementado, anti-ban nem Free Fire MAX modificado.",13,0xffffd69a);
        setContentView(scroll);refresh();
    }
    private void refresh(){if(status!=null){NativeBridge.sync(this);status.setText(NativeBridge.snapshot());}}
    @Override protected void onResume(){super.onResume();refresh();}
}