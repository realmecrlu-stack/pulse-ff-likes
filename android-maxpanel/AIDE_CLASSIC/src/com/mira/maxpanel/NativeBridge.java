package com.mira.maxpanel;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * [2] ESTADO EM TEMPO REAL (JAVA -> JNI -> C++)
 *
 * Toda mudança de Switch ou SeekBar chama apply().
 * O JNI recebe o valor sem reiniciar o serviço.
 *
 * IMPORTANTE: isso altera SOMENTE o motor de cálculo local. Não existem
 * hooks/rotinas que alterem a câmera ou o tiro do Free Fire MAX.
 */
public final class NativeBridge {
    public static final String PREF="aim_ios_state";
    private static final boolean LOADED;
    static {
        boolean ok;
        try {System.loadLibrary("maxpanel");ok=true;}
        catch(Throwable error){ok=false;}
        LOADED=ok;
    }

    private NativeBridge() {}
    private static native void nativeUpdate(boolean enable,int fov,int smooth,boolean head);
    private static native void nativeSetProfile(String version,long[] rvas);
    private static native String nativeSnapshot();
    private static native String nativeRunSelfTest();

    public static boolean ready(){return LOADED;}
    public static String status(){return LOADED?nativeSnapshot():"Biblioteca JNI ARM64 não carregada";}
    public static String test(){return LOADED?nativeRunSelfTest():"Teste indisponível: libmaxpanel.so ausente";}

    public static void updateProfile(String version,long[] rvas){
        if(LOADED && rvas!=null && rvas.length==5)nativeSetProfile(version,rvas);
    }

    public static void apply(Context ctx){
        SharedPreferences pref=ctx.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        if(LOADED)nativeUpdate(pref.getBoolean("aim",false),
            pref.getInt("fov",65),pref.getInt("smooth",60),
            pref.getBoolean("head",true));
    }
    public static void setBoolean(Context ctx,String key,boolean on){
        ctx.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit()
            .putBoolean(key,on).apply();
        apply(ctx);
    }
    public static void setNumber(Context ctx,String key,int value){
        int safe="fov".equals(key)?Math.max(10,Math.min(180,value)):
            Math.max(0,Math.min(100,value));
        ctx.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit()
            .putInt(key,safe).apply();
        apply(ctx);
    }
}