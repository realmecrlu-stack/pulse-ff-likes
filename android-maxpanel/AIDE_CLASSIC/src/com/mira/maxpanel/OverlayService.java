package com.mira.maxpanel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * [5] iOS DARK FLOATING CONTROL
 *
 * BLOCO A: notificação e serviço.
 * BLOCO B: bolha circular, movível com o dedo.
 * BLOCO C: cartão flutuante dark com Switch e sliders.
 * BLOCO D: atualizações AO VIVO usando NativeBridge.
 *
 * Para mudar cores e tamanhos, edite somente UiTheme.java.
 * O menu não faz hooks de ESP, nem da câmera do Free Fire MAX.
 */
public final class OverlayService extends Service {
    private WindowManager wm;
    private WindowManager.LayoutParams bubbleParams,panelParams;
    private TextView bubble;
    private ScrollView panelScroll;
    private LinearLayout panel;
    private TextView nativeState;
    private SharedPreferences prefs;

    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private static int clamp(int v,int low,int high){return Math.max(low,Math.min(high,v));}

    private Point screen(){
        Point p=new Point();
        wm.getDefaultDisplay().getRealSize(p);
        return p;
    }

    private GradientDrawable background(int fill,int radius,boolean circle){
        GradientDrawable shape=new GradientDrawable();
        if(circle)shape.setShape(GradientDrawable.OVAL);
        else shape.setCornerRadius(dp(radius));
        shape.setColor(fill);
        return shape;
    }

    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences(NativeBridge.PREF,Context.MODE_PRIVATE);
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("aim_ios",
            "Aim Dark",NotificationManager.IMPORTANCE_LOW));
        Notification n=new Notification.Builder(this,"aim_ios")
            .setSmallIcon(android.R.drawable.ic_menu_preferences)
            .setContentTitle(UiTheme.APP_TITLE)
            .setContentText("Menu flutuante do motor local")
            .setOngoing(true).build();
        startForeground(74,n);
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        NativeBridge.apply(this);
        try{ProfileManager.load(this);}catch(Exception ignored){}
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(!Settings.canDrawOverlays(this)){
            stopSelf();return START_NOT_STICKY;
        }
        if(bubble==null)createBubble();
        return START_STICKY;
    }

    // BLOCO B: posicionamento e arraste do botão redondo.
    private void createBubble(){
        bubble=new TextView(this);
        bubble.setText(UiTheme.BUBBLE_TEXT);
        bubble.setTextSize(12);
        bubble.setTypeface(null,1);
        bubble.setTextColor(UiTheme.WHITE);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackground(background(UiTheme.BLUE_DIM,29,true));
        Point screen=screen();
        int d=dp(UiTheme.BUBBLE_DP);
        bubbleParams=new WindowManager.LayoutParams(d,d,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        bubbleParams.gravity=Gravity.TOP|Gravity.LEFT;
        bubbleParams.x=clamp(prefs.getInt("bubble_x",dp(18)),0,Math.max(0,screen.x-d));
        bubbleParams.y=clamp(prefs.getInt("bubble_y",dp(142)),0,Math.max(0,screen.y-d));
        bubble.setOnTouchListener(new View.OnTouchListener(){
            float downX,downY;
            int originX,originY;
            boolean moved;
            @Override public boolean onTouch(View v,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=event.getRawX();downY=event.getRawY();
                        originX=bubbleParams.x;originY=bubbleParams.y;
                        moved=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        int x=Math.round(event.getRawX()-downX);
                        int y=Math.round(event.getRawY()-downY);
                        if(Math.abs(x)>dp(7)||Math.abs(y)>dp(7))moved=true;
                        if(moved){
                            Point s=screen();
                            bubbleParams.x=clamp(originX+x,0,Math.max(0,s.x-d));
                            bubbleParams.y=clamp(originY+y,0,Math.max(0,s.y-d));
                            try{wm.updateViewLayout(bubble,bubbleParams);}
                            catch(Exception ignored){}
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(moved)prefs.edit().putInt("bubble_x",bubbleParams.x)
                            .putInt("bubble_y",bubbleParams.y).apply();
                        else togglePanel();
                        return true;
                    default:return true;
                }
            }
        });
        wm.addView(bubble,bubbleParams);
    }

    private TextView text(String content,int size,int color){
        TextView label=new TextView(this);
        label.setText(content);label.setTextColor(color);
        label.setTextSize(size);label.setPadding(0,dp(6),0,dp(8));
        panel.addView(label);
        return label;
    }

    private void addSwitch(String title,String key,boolean value){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12),dp(10),dp(10),dp(10));
        row.setBackground(background(UiTheme.CARD_ALT,14,false));
        LinearLayout.LayoutParams outer=new LinearLayout.LayoutParams(-1,-2);
        outer.setMargins(0,dp(5),0,dp(5));
        panel.addView(row,outer);
        TextView text=new TextView(this);
        text.setText(title);text.setTextColor(UiTheme.WHITE);text.setTextSize(14);
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1f));
        Switch toggle=new Switch(this);
        toggle.setButtonTintList(null);
        toggle.setThumbTintList(ColorStateList.valueOf(UiTheme.WHITE));
        toggle.setTrackTintList(new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{UiTheme.GREEN,UiTheme.DIVIDER}));
        toggle.setChecked(value);
        row.addView(toggle);
        row.setOnClickListener(v->toggle.setChecked(!toggle.isChecked()));
        toggle.setOnCheckedChangeListener((button,checked)->{
            NativeBridge.setBoolean(this,key,checked);refreshState();
        });
    }

    private void addSlider(String title,String key,int min,int max,int value,String suffix){
        TextView caption=text(title+"  ·  "+value+suffix,14,UiTheme.WHITE);
        SeekBar slider=new SeekBar(this);
        slider.setMax(max-min);
        slider.setProgress(clamp(value,min,max)-min);
        slider.setProgressTintList(ColorStateList.valueOf(UiTheme.BLUE));
        slider.setThumbTintList(ColorStateList.valueOf(UiTheme.BLUE));
        panel.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar view,int progress,boolean user){
                int next=progress+min;
                caption.setText(title+"  ·  "+next+suffix);
                if(user){NativeBridge.setNumber(OverlayService.this,key,next);refreshState();}
            }
            @Override public void onStartTrackingTouch(SeekBar view){}
            @Override public void onStopTrackingTouch(SeekBar view){}
        });
    }

    // BLOCO C: único módulo AIM. ESP foi removido do projeto inteiro.
    private void togglePanel(){
        if(panelScroll!=null){hidePanel();return;}
        panelScroll=new ScrollView(this);
        panelScroll.setFillViewport(false);
        panelScroll.setBackground(background(UiTheme.CARD,UiTheme.RADIUS_DP,false));
        panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(17),dp(15),dp(17),dp(17));
        panelScroll.addView(panel);
        text("AIM CONTROL",20,UiTheme.WHITE);
        text("iOS Dark · configurações em tempo real",11,UiTheme.SECONDARY);
        text("MOTOR: CÁLCULO LOCAL  •  JOGO: DESCONECTADO",11,UiTheme.WARNING);
        addSwitch("Aimbot core (ON/OFF)","aim",prefs.getBoolean("aim",false));
        addSwitch("Priorizar cabeça","head",prefs.getBoolean("head",true));
        text("AJUSTES",12,UiTheme.SECONDARY);
        addSlider("Campo de visão","fov",10,180,prefs.getInt("fov",65),"°");
        addSlider("Suavização","smooth",0,100,prefs.getInt("smooth",60),"%");
        nativeState=text("",11,UiTheme.SECONDARY);
        Button close=new Button(this);
        close.setText("Concluído");close.setAllCaps(false);close.setTextSize(14);
        close.setTextColor(UiTheme.WHITE);
        close.setBackground(background(UiTheme.BLUE,14,false));
        LinearLayout.LayoutParams button=new LinearLayout.LayoutParams(-1,dp(46));
        button.setMargins(0,dp(6),0,0);
        panel.addView(close,button);
        close.setOnClickListener(v->hidePanel());

        Point s=screen();
        int width=Math.min(dp(UiTheme.PANEL_DP),Math.max(dp(200),s.x-dp(18)));
        int height=Math.min(dp(460),Math.max(dp(230),s.y-dp(12)));
        panelParams=new WindowManager.LayoutParams(width,height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        panelParams.gravity=Gravity.TOP|Gravity.LEFT;
        panelParams.x=clamp(bubbleParams.x+dp(UiTheme.BUBBLE_DP+8),0,Math.max(0,s.x-width));
        panelParams.y=clamp(bubbleParams.y,0,Math.max(0,s.y-height));
        try{wm.addView(panelScroll,panelParams);refreshState();}
        catch(Exception ex){panel=null;panelScroll=null;nativeState=null;}
    }

    private void refreshState(){
        if(nativeState!=null)nativeState.setText(
            NativeBridge.ready()?
            "Estado JNI atualizado. Nenhum hook instalado no jogo.":
            "Biblioteca JNI não disponível.");
    }

    private void hidePanel(){
        if(panelScroll!=null){
            try{wm.removeView(panelScroll);}catch(Exception ignored){}
            panelScroll=null;panel=null;nativeState=null;
        }
    }

    @Override public void onDestroy(){
        hidePanel();
        if(bubble!=null){
            try{wm.removeView(bubble);}catch(Exception ignored){}
            bubble=null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent){return null;}
}