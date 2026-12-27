package com.proxyvision.ff;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

public final class AimService extends AccessibilityService {
  public static volatile AimService instance;
  public static volatile int accepted,completed,cancelled;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private volatile boolean busy;
  private long lastMs;
  @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
  public void aimAt(float targetX,float targetY,int width,int height,float gain,int duration){
    ui.post(()->{
      if(busy||SystemClock.uptimeMillis()-lastMs<260)return;
      float dx=Math.max(-90f,Math.min(90f,(targetX-.5f)*width*gain));
      float dy=Math.max(-90f,Math.min(90f,(targetY-.5f)*height*gain));
      if(Math.abs(dx)<3&&Math.abs(dy)<3)return;
      float x=width*.8f,y=height*.66f;
      Path path=new Path();path.moveTo(x,y);
      for(int i=1;i<=15;i++){float t=i/15f,e=t*t*(3-2*t);path.lineTo(x+dx*e,y+dy*e);}
      GestureDescription g=new GestureDescription.Builder()
        .addStroke(new GestureDescription.StrokeDescription(path,0,Math.max(80,Math.min(350,duration)))).build();
      try{
        busy=true;lastMs=SystemClock.uptimeMillis();
        if(dispatchGesture(g,new GestureResultCallback(){
          @Override public void onCompleted(GestureDescription d){busy=false;completed++;}
          @Override public void onCancelled(GestureDescription d){busy=false;cancelled++;}
        },ui)){accepted++;}else{busy=false;cancelled++;}
      }catch(Exception e){busy=false;cancelled++;}
    });
  }
  @Override public void onAccessibilityEvent(AccessibilityEvent e){}
  @Override public void onInterrupt(){}
  @Override public void onDestroy(){if(instance==this)instance=null;busy=false;super.onDestroy();}
}