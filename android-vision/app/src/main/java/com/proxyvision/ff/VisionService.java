package com.proxyvision.ff;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.nio.ByteBuffer;
import java.util.Locale;

public final class VisionService extends Service {
  public static volatile boolean running;
  public static volatile int processed;
  public static volatile String error="";
  public static volatile PersonDetector.Target target;

  private WindowManager wm;
  private MediaProjection projection;
  private VirtualDisplay virtual;
  private ImageReader reader;
  private HandlerThread thread;
  private Handler worker;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private SharedPreferences prefs;
  private PersonDetector detector;
  private View graphics;
  private LinearLayout menu;
  private WindowManager.LayoutParams menuParams;
  private int width,height;
  private volatile boolean alive;
  private long lastFrame;

  @Override public void onCreate(){
    super.onCreate();
    prefs=getSharedPreferences("proxy_vision",MODE_PRIVATE);
    wm=(WindowManager)getSystemService(WINDOW_SERVICE);
    ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
       new NotificationChannel("proxy_cv","Proxy Vision AI",NotificationManager.IMPORTANCE_LOW));
  }

  @Override public int onStartCommand(Intent intent,int flags,int startId){
    if(intent!=null&&"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
    if(running)return START_NOT_STICKY;
    Notification notice=new Notification.Builder(this,"proxy_cv")
      .setSmallIcon(android.R.drawable.ic_menu_view)
      .setContentTitle("PROXY VISION FF")
      .setContentText("Detecção visual e menu ativos")
      .setOngoing(true).build();
    if(Build.VERSION.SDK_INT>=29){
      startForeground(71,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    }else startForeground(71,notice);
    try{
      if(intent==null)throw new IllegalStateException("Faltou consentimento para captura");
      Intent token=intent.getParcelableExtra("projection_intent");
      int result=intent.getIntExtra("projection_result",0);
      if(token==null)throw new IllegalStateException("Permissão de captura ausente");
      MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
      projection=mgr.getMediaProjection(result,token);
      if(projection==null)throw new IllegalStateException("Captura recusada");
      Point size=new Point();
      wm.getDefaultDisplay().getRealSize(size);
      width=size.x;height=size.y;
      if(width<100||height<100)throw new IllegalStateException("Tela não detectada");
      detector=new PersonDetector(this);
      thread=new HandlerThread("proxy_vision_inference");thread.start();
      worker=new Handler(thread.getLooper());
      projection.registerCallback(new MediaProjection.Callback(){
        @Override public void onStop(){ui.post(VisionService.this::stopSelf);}
        @Override public void onCapturedContentResize(int w,int h){
          if(w<100||h<100||!alive||virtual==null)return;
          ui.post(()->resize(w,h));
        }
      },ui);
      reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,3);
      virtual=projection.createVirtualDisplay("proxy-ai",width,height,
        getResources().getDisplayMetrics().densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
      alive=true;running=true;error="";
      reader.setOnImageAvailableListener(this::analyze,worker);
      if(Settings.canDrawOverlays(this))ui.post(this::showMenu);
    }catch(Exception ex){
      error=ex.getMessage()==null?"Falha ao iniciar":ex.getMessage();
      ui.post(this::stopSelf);
    }
    return START_NOT_STICKY;
  }

  private void resize(int newWidth,int newHeight){
    if(!alive||virtual==null||reader==null)return;
    try{
      ImageReader next=ImageReader.newInstance(newWidth,newHeight,PixelFormat.RGBA_8888,3);
      virtual.setSurface(null);
      virtual.resize(newWidth,newHeight,getResources().getDisplayMetrics().densityDpi);
      virtual.setSurface(next.getSurface());
      ImageReader old=reader;
      reader=next;width=newWidth;height=newHeight;
      next.setOnImageAvailableListener(this::analyze,worker);
      old.close();
    }catch(Exception e){error="Mudança de tela: "+e.getMessage();}
  }

  private void analyze(ImageReader source){
    Image frame=null;
    try{
      frame=source.acquireLatestImage();
      if(frame==null||!alive||detector==null)return;
      long time=SystemClock.uptimeMillis();
      if(time-lastFrame<180)return;
      lastFrame=time;
      Image.Plane plane=frame.getPlanes()[0];
      ByteBuffer data=plane.getBuffer();
      int padding=plane.getRowStride()-plane.getPixelStride()*width;
      int storageWidth=width+Math.max(0,padding/plane.getPixelStride());
      Bitmap padded=Bitmap.createBitmap(storageWidth,height,Bitmap.Config.ARGB_8888);
      padded.copyPixelsFromBuffer(data);
      Bitmap visible=Bitmap.createBitmap(padded,0,0,width,height);
      padded.recycle();
      PersonDetector.Target result=detector.detect(visible,
        prefs.getInt("confidence",42)/100f,prefs.getInt("fov",60)/100f);
      visible.recycle();
      target=result;processed++;
      if(graphics!=null)ui.post(graphics::invalidate);
      if(result!=null&&prefs.getBoolean("auto",false)&&AimService.instance!=null){
        AimService.instance.aimAt(result.x,result.y,width,height,
           prefs.getInt("gain",22)/100f,prefs.getInt("duration",160));
      }
    }catch(Throwable ex){error="Análise: "+ex.getClass().getSimpleName();}
    finally{if(frame!=null)frame.close();}
  }

  private static GradientDrawable background(int fill,int border){
    GradientDrawable shape=new GradientDrawable();
    shape.setColor(fill);shape.setStroke(2,border);shape.setCornerRadius(20);
    return shape;
  }

  private Button makeButton(String title,Runnable action){
    Button b=new Button(this);
    b.setText(title);b.setTextColor(Color.WHITE);b.setTextSize(11);
    b.setAllCaps(false);b.setBackground(background(0xee143c35,0xff66f2b2));
    LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,52);
    params.setMargins(3,4,3,4);
    menu.addView(b,params);b.setOnClickListener(v->action.run());
    return b;
  }

  private void showMenu(){
    if(menu!=null||!alive||!Settings.canDrawOverlays(this))return;
    graphics=new View(this){
      final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override protected void onDraw(Canvas canvas){
        if(!prefs.getBoolean("esp",true))return;
        PersonDetector.Target t=target;
        if(t==null)return;
        paint.setColor(0xff61f9a6);paint.setStrokeWidth(3);paint.setStyle(Paint.Style.STROKE);
        canvas.drawRect(new RectF(t.left*getWidth(),t.top*getHeight(),
           t.right*getWidth(),t.bottom*getHeight()),paint);
        paint.setColor(0xffffd264);paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(t.x*getWidth(),t.y*getHeight(),8,paint);
      }
    };
    WindowManager.LayoutParams box=new WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
    wm.addView(graphics,box);

    menu=new LinearLayout(this);
    menu.setPadding(8,7,8,8);
    menu.setOrientation(LinearLayout.VERTICAL);
    menu.setBackground(background(0xe5081722,0xff64efae));
    TextView title=new TextView(this);
    title.setText("PROXY • AIM AI");
    title.setTextColor(Color.WHITE);title.setTextSize(12);
    title.setGravity(Gravity.CENTER);
    title.setPadding(0,7,0,9);
    menu.addView(title);
    Button aim=makeButton("AIM: OFF",()->{});
    Runnable sync=()->aim.setText("AIM: "+(prefs.getBoolean("auto",false)?"ON":"OFF"));
    aim.setOnClickListener(v->{
      prefs.edit().putBoolean("auto",!prefs.getBoolean("auto",false)).apply();sync.run();
    });sync.run();
    makeButton("AIM AGORA",()->{
      PersonDetector.Target t=target;
      if(t==null){Toast.makeText(this,"Nenhuma pessoa detectada",Toast.LENGTH_SHORT).show();return;}
      if(AimService.instance==null){Toast.makeText(this,"Ative a Acessibilidade",Toast.LENGTH_SHORT).show();return;}
      AimService.instance.aimAt(t.x,t.y,width,height,
        prefs.getInt("gain",22)/100f,prefs.getInt("duration",160));
    });
    Button esp=makeButton("ESP VISUAL: ON",()->{});
    esp.setOnClickListener(v->{
      boolean next=!prefs.getBoolean("esp",true);
      prefs.edit().putBoolean("esp",next).apply();
      esp.setText("ESP VISUAL: "+(next?"ON":"OFF"));
      if(graphics!=null)graphics.invalidate();
    });
    makeButton("PARAR",this::stopSelf);
    menuParams=new WindowManager.LayoutParams(200,
      WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
       WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
      PixelFormat.TRANSLUCENT);
    menuParams.gravity=Gravity.TOP|Gravity.LEFT;
    menuParams.x=Math.max(0,width-210);
    menuParams.y=60;
    title.setOnTouchListener(new View.OnTouchListener(){
      float downX,downY;int startX,startY;
      @Override public boolean onTouch(View v,MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
          downX=e.getRawX();downY=e.getRawY();
          startX=menuParams.x;startY=menuParams.y;return true;
        }
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
          menuParams.x=Math.max(0,Math.min(width-180,startX+Math.round(e.getRawX()-downX)));
          menuParams.y=Math.max(0,Math.min(height-100,startY+Math.round(e.getRawY()-downY)));
          try{wm.updateViewLayout(menu,menuParams);}catch(Exception ignored){}
          return true;
        }
        return e.getActionMasked()==MotionEvent.ACTION_UP;
      }
    });
    wm.addView(menu,menuParams);
  }

  @Override public void onDestroy(){
    alive=false;running=false;target=null;
    if(reader!=null){reader.close();reader=null;}
    if(virtual!=null){virtual.release();virtual=null;}
    if(projection!=null){MediaProjection old=projection;projection=null;old.stop();}
    if(thread!=null){thread.quitSafely();thread=null;}
    if(detector!=null){detector.close();detector=null;}
    if(wm!=null){
      if(menu!=null){try{wm.removeView(menu);}catch(Exception ignored){}menu=null;}
      if(graphics!=null){try{wm.removeView(graphics);}catch(Exception ignored){}graphics=null;}
    }
    super.onDestroy();
  }
  @Override public IBinder onBind(Intent i){return null;}
}