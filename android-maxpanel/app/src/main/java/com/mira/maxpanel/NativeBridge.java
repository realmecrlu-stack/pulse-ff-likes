package com.mira.maxpanel;
import android.content.Context;
import android.content.SharedPreferences;
public final class NativeBridge {
    public static final String PREF="max_panel_state";
    private static final boolean LOADED;
    static { boolean loaded=false; try {System.loadLibrary("maxpanel");loaded=true;}catch(Throwable ignored){} LOADED=loaded; }
    private static native void nativeUpdate(boolean aim,int fov,int smooth,boolean head);
    private static native String nativeSnapshot();
    public static boolean loaded(){return LOADED;}
    public static String snapshot(){return LOADED?nativeSnapshot():"JNI indisponível (Java ativo)";}
    public static void sync(Context context){
        SharedPreferences p=context.getSharedPreferences(PREF,0);
        if(LOADED)nativeUpdate(p.getBoolean("aim",false),p.getInt("fov",70),
            p.getInt("smooth",55),p.getBoolean("head",true));
    }
    public static void bool(Context c,String key,boolean value){
        c.getSharedPreferences(PREF,0).edit().putBoolean(key,value).apply();sync(c);
    }
    public static void number(Context c,String key,int value){
        c.getSharedPreferences(PREF,0).edit().putInt(key,value).apply();sync(c);
    }
}