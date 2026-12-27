package com.proxyvision.ff;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public final class MainActivity extends Activity{
  private static final int CAPTURE=987;
  private SharedPreferences prefs;
  private LinearLayout content;
  private TextView diagnostics;

  private int dp(float number){return (int)(getResources().getDisplayMetrics().density*number+.5f);}

  @Override public void onCreate(Bundle state){
    super.onCreate(state);
    prefs=getSharedPreferences("proxy_vision",MODE_PRIVATE);
    ScrollView scroll=new ScrollView(this);
    scroll.setFillViewport(true);scroll.setBackgroundColor(0xff07131d);
    content=new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(18),dp(20),dp(18),dp(30));
    scroll.addView(content);
    label("PROXY VISION FF",29,0xff63f7b1);
    label("MENU AIMBOT VISUAL • SEM ROOT • ANDROID 16",12,0xffa3ddc5);
    label("Aparelho: Realme C75 4G. A IA analisa a imagem autorizada da tela, procura pessoas e estima o ponto da cabeça pela caixa detectada.",15,Color.WHITE);
    label("Não é um proxy HTTP: esta versão usa MediaProjection, TensorFlow Lite e gestos Android.",14,0xffc3d6e0);
    action("1. PERMITIR SOBREPOSIÇÃO",()->startActivity(
      new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:"+getPackageName()))));
    action("2. ATIVAR ACESSIBILIDADE",()->startActivity(
      new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    action("3. INICIAR PROXY AIM VISION",()->{
      if(!Settings.canDrawOverlays(this)){
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:"+getPackageName())));return;
      }
      MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
      startActivityForResult(manager.createScreenCaptureIntent(),CAPTURE);
    });
    action("PARAR CAPTURA",()->stopService(new Intent(this,VisionService.class)));

    label("MÓDULOS DO MENU",17,0xff63f7b1);
    label("AIM: correção automática quando houver detecção válida. AIM AGORA: uma correção manual. ESP: caixa e marcador de cabeça prevista no jogo.",14,Color.WHITE);
    slider("Confiança mínima","confidence",42,20,90," %");
    slider("Campo de visão","fov",60,20,95," %");
    slider("Força de correção","gain",22,5,95," %");
    slider("Tempo do gesto","duration",160,80,350," ms");
    diagnostics=label("",14,0xff96eec6);
    action("ATUALIZAR DIAGNÓSTICO",this::update);
    label("Para iniciar, autorize a captura de TELA INTEIRA e entre no Free Fire. A ferramenta não lê memória nem modifica o jogo. O Android pode cancelar um toque do jogador ao executar a correção.",13,0xffc6d5df);
    label("A detecção utiliza um modelo genérico de pessoas. Não há headshot garantido, Aim Silent por memória ou rastreio através das paredes. O funcionamento ainda depende de teste no aparelho.",13,0xffaebdcc);
    setContentView(scroll);update();
  }

  @Override protected void onActivityResult(int request,int result,Intent data){
    super.onActivityResult(request,result,data);
    if(request==CAPTURE&&result==RESULT_OK&&data!=null){
      Intent start=new Intent(this,VisionService.class);
      start.putExtra("projection_result",result);
      start.putExtra("projection_intent",data);
      try{startForegroundService(start);}
      catch(Exception e){android.widget.Toast.makeText(this,
        "Captura: "+e.getMessage(),android.widget.Toast.LENGTH_LONG).show();}
    }
  }

  private TextView label(String s,int size,int color){
    TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
    t.setPadding(0,dp(8),0,dp(8));content.addView(t);return t;
  }

  private GradientDrawable shape(){
    GradientDrawable g=new GradientDrawable();g.setColor(0xff1b5445);
    g.setCornerRadius(dp(13));g.setStroke(dp(1),0xff6af5b7);return g;
  }

  private void action(String s,Runnable callback){
    Button button=new Button(this);button.setText(s);button.setAllCaps(false);
    button.setTextSize(13);button.setTextColor(Color.WHITE);button.setBackground(shape());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(51));
    lp.setMargins(0,dp(6),0,dp(6));content.addView(button,lp);
    button.setOnClickListener(v->callback.run());
  }

  private void slider(String name,String key,int def,int min,int max,String suffix){
    TextView text=label("",14,Color.WHITE);
    int current=prefs.getInt(key,def);
    text.setText(name+": "+current+suffix);
    SeekBar bar=new SeekBar(this);
    bar.setMax(max-min);bar.setProgress(Math.max(0,Math.min(max-min,current-min)));
    bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      @Override public void onProgressChanged(SeekBar s,int step,boolean fromUser){
        int value=min+step;text.setText(name+": "+value+suffix);
        if(fromUser)prefs.edit().putInt(key,value).apply();
      }
      @Override public void onStartTrackingTouch(SeekBar s){}
      @Override public void onStopTrackingTouch(SeekBar s){}
    });
    content.addView(bar);
  }

  private void update(){
    if(diagnostics==null)return;
    diagnostics.setText("Captura: "+(VisionService.running?"ATIVA":"PARADA")
      +" | Análises: "+VisionService.processed
      +"\nAlvo na tela: "+(VisionService.target!=null?"SIM":"NÃO")
      +"\nAcessibilidade: "+(AimService.instance!=null?"OK":"DESATIVADA")
      +"\nGestos: "+AimService.accepted+" aceitos / "+AimService.completed+
      " concluídos / "+AimService.cancelled+" cancelados"
      +(VisionService.error.isEmpty()?"":"\nErro: "+VisionService.error));
  }
  @Override protected void onResume(){super.onResume();if(prefs!=null)update();}
}