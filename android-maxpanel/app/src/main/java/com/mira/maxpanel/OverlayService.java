package com.mira.maxpanel;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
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
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
public final class OverlayService extends Service {
  private WindowManager wm;
  private WindowManager.LayoutParams bubbleParams,menuParams;
  private TextView bubble;
  private LinearLayout menu;
  private SharedPreferences prefs;
  private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
  private static int clamp(int v,int a,int b){return Math.max(a,Math.min(b,v));}
  private Point screen(){Point p=new Point();wm.getDefaultDisplay().getRealSize(p);return p;}
  private GradientDrawable bg(int color,int outline,boolean round){
    GradientDrawable d=new GradientDrawable();
    if(round)d.setShape(GradientDrawable.OVAL);
    else d.setCornerRadius(dp(14));
    d.setColor(color);d.setStroke(dp(2),outline);return d;
  }
  @Override public void onCreate(){
    super.onCreate();
    prefs=getSharedPreferences(NativeBridge.PREF,0);
    ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
      new NotificationChannel("panel","MAX Panel",NotificationManager.IMPORTANCE_LOW));
    Notification n=new Notification.Builder(this,"panel")
      .setSmallIcon(android.R.drawable.ic_menu_preferences)
      .setContentTitle("MAX Panel").setContentText("Painel flutuante ativo")
      .setOngoing(true).build();
    startForeground(43,n);
    wm=(WindowManager)getSystemService(WINDOW_SERVICE);
    NativeBridge.sync(this);
  }
  @Override public int onStartCommand(Intent i,int flags,int id){
    if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
    if(bubble==null)buildBubble();
    return START_STICKY;
  }
  private void buildBubble(){
    bubble=new TextView(this);
    bubble.setText("MAX");bubble.setTextColor(Color.WHITE);bubble.setTypeface(null,1);
    bubble.setGravity(Gravity.CENTER);bubble.setTextSize(14);
    bubble.setBackground(bg(0xfa145344,0xff6dffbb,true));
    Point s=screen();
    bubbleParams=new WindowManager.LayoutParams(dp(60),dp(60),
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
    bubbleParams.gravity=Gravity.LEFT|Gravity.TOP;
    bubbleParams.x=clamp(prefs.getInt("bx",dp(20)),0,Math.max(0,s.x-dp(60)));
    bubbleParams.y=clamp(prefs.getInt("by",dp(150)),0,Math.max(0,s.y-dp(60)));
    bubble.setOnTouchListener(new View.OnTouchListener(){
      float startX,startY;int oldX,oldY;boolean moved;
      @Override public boolean onTouch(View v,MotionEvent e){
        switch(e.getActionMasked()){
          case MotionEvent.ACTION_DOWN:
            startX=e.getRawX();startY=e.getRawY();oldX=bubbleParams.x;oldY=bubbleParams.y;
            moved=false;return true;
          case MotionEvent.ACTION_MOVE:
            int dx=Math.round(e.getRawX()-startX),dy=Math.round(e.getRawY()-startY);
            if(Math.abs(dx)>dp(6)||Math.abs(dy)>dp(6))moved=true;
            if(moved){
              Point size=screen();
              bubbleParams.x=clamp(oldX+dx,0,Math.max(0,size.x-dp(60)));
              bubbleParams.y=clamp(oldY+dy,0,Math.max(0,size.y-dp(60)));
              try{wm.updateViewLayout(bubble,bubbleParams);}catch(Exception ignored){}
            }
            return true;
          case MotionEvent.ACTION_UP:
            if(moved)prefs.edit().putInt("bx",bubbleParams.x).putInt("by",bubbleParams.y).apply();
            else toggle();return true;
          default:return true;
        }
      }
    });
    wm.addView(bubble,bubbleParams);
  }
  private TextView label(String message,int size,int color){
    TextView t=new TextView(this);t.setText(message);t.setTextSize(size);
    t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));menu.addView(t);return t;
  }
  private void checkbox(String title,String key,boolean value){
    Switch sw=new Switch(this);sw.setText(title);sw.setTextColor(Color.WHITE);
    sw.setTextSize(14);sw.setChecked(value);menu.addView(sw);
    sw.setOnCheckedChangeListener((button,checked)->NativeBridge.bool(this,key,checked));
  }
  private void slider(String title,String key,int min,int max,int value,String suffix){
    TextView t=label(title+": "+value+suffix,14,Color.WHITE);
    SeekBar s=new SeekBar(this);s.setMax(max-min);s.setProgress(value-min);menu.addView(s);
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      @Override public void onProgressChanged(SeekBar bar,int progress,boolean manual){
        int newVal=min+progress;t.setText(title+": "+newVal+suffix);
        if(manual)NativeBridge.number(OverlayService.this,key,newVal);
      }
      @Override public void onStartTrackingTouch(SeekBar bar){}
      @Override public void onStopTrackingTouch(SeekBar bar){}
    });
  }
  private void toggle(){
    if(menu!=null){hide();return;}
    menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
    menu.setPadding(dp(14),dp(14),dp(14),dp(14));
    menu.setBackground(bg(0xf5122432,0xff68edb2,false));
    label("MAX • MOD MENU",19,0xff6bffbb);
    label("Estado local em tempo real",12,0xffadc8d4);
    checkbox("Aimbot ON/OFF","aim",prefs.getBoolean("aim",false));
    slider("FOV","fov",10,180,prefs.getInt("fov",70),"°");
    slider("Suavização","smooth",0,100,prefs.getInt("smooth",55),"%");
    checkbox("Priorizar cabeça","head",prefs.getBoolean("head",true));
    label("Painel externo, sem hook no Free Fire MAX.",11,0xffffd096);
    Button close=new Button(this);close.setText("FECHAR");close.setAllCaps(false);
    close.setTextColor(Color.WHITE);close.setBackground(bg(0xff145142,0xff55dfab,false));
    menu.addView(close);close.setOnClickListener(v->hide());
    Point size=screen();
    menuParams=new WindowManager.LayoutParams(dp(280),WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
      WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
    menuParams.gravity=Gravity.TOP|Gravity.LEFT;
    menuParams.x=clamp(bubbleParams.x+dp(64),0,Math.max(0,size.x-dp(280)));
    menuParams.y=clamp(bubbleParams.y,0,Math.max(0,size.y-dp(350)));
    try{wm.addView(menu,menuParams);}catch(Exception e){menu=null;}
  }
  private void hide(){
    if(menu!=null){try{wm.removeView(menu);}catch(Exception ignored){}menu=null;}
  }
  @Override public void onDestroy(){
    hide();
    if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}bubble=null;}
    super.onDestroy();
  }
  @Override public IBinder onBind(Intent intent){return null;}
}