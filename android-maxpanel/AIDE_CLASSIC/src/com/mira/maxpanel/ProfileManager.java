package com.mira.maxpanel;

import android.content.Context;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * [3] ÚNICO ARQUIVO DE VERSÃO: ffmax_profile.json
 *
 * Para uma versão nova, altere os campos deste JSON e importe-o pelo menu.
 * O arquivo é salvo em filesDir/ffmax_profile.json, SEM recompilar o APK.
 *
 * Limitação: offsets corretos NÃO criam hooks automaticamente. Se a engine
 * trocar assinatura/layout ou medidas contra modificações, haverá código
 * adicional a adaptar. Nenhuma atualização é garantida só por JSON.
 */
public final class ProfileManager {
    public static final String NAME="ffmax_profile.json";
    private static final String[] RVA_KEYS={
        "actor_update","player_get_head","player_get_team",
        "camera_get","aim_rotation_set"
    };
    private ProfileManager() {}

    private static String read(InputStream in) throws Exception {
        byte[] buffer=new byte[65536];
        int size=0,read;
        while(size<buffer.length && (read=in.read(buffer,size,buffer.length-size))!=-1) {
            if(read==0)continue;
            size+=read;
        }
        if(size==buffer.length && in.read()!=-1)
            throw new IllegalArgumentException("JSON excede 64 KB");
        return new String(buffer,0,size,StandardCharsets.UTF_8);
    }

    private static String checkAndApply(String json) throws Exception {
        JSONObject root=new JSONObject(json);
        if(!"com.dts.freefiremax".equals(root.optString("package_name")))
            throw new IllegalArgumentException("package_name incompatível");
        if(!"arm64-v8a".equals(root.optString("abi")))
            throw new IllegalArgumentException("ABI diferente de arm64-v8a");
        String version=root.getString("version").trim();
        if(version.isEmpty()||version.length()>40)
            throw new IllegalArgumentException("Versão inválida");
        String sha=root.getString("libil2cpp_sha256");
        if(!sha.matches("[a-fA-F0-9]{64}"))
            throw new IllegalArgumentException("SHA-256 deve ter 64 hex");
        JSONObject config=root.getJSONObject("native_rvas");
        long[] addresses=new long[RVA_KEYS.length];
        for(int i=0;i<addresses.length;i++){
            String raw=config.getString(RVA_KEYS[i]);
            if(!raw.matches("0x[0-9a-fA-F]{1,12}"))
                throw new IllegalArgumentException("RVA inválido: "+RVA_KEYS[i]);
            long value=Long.parseUnsignedLong(raw.substring(2),16);
            if(value>0xffffffffL || (value!=0 && (value & 3)!=0))
                throw new IllegalArgumentException("RVA ARM64 desalinhado: "+RVA_KEYS[i]);
            addresses[i]=value;
        }
        // Atualiza os valores C++ apenas depois de validar o JSON inteiro.
        NativeBridge.updateProfile(version,addresses);
        return "MAX "+version+" • SHA "+sha.substring(0,12);
    }

    public static File file(Context ctx){return new File(ctx.getFilesDir(),NAME);}

    public static String load(Context ctx)throws Exception {
        File user=file(ctx);
        if(user.exists()){
            try(InputStream in=new FileInputStream(user)){
                return checkAndApply(read(in));
            }
        }
        try(InputStream in=ctx.getAssets().open(NAME)){
            return checkAndApply(read(in));
        }
    }

    public static String importFrom(Context ctx,InputStream in)throws Exception {
        String json=read(in);
        String description=checkAndApply(json);
        File output=file(ctx);
        File temp=new File(ctx.getFilesDir(),NAME+".tmp");
        try(FileOutputStream stream=new FileOutputStream(temp)){
            stream.write(json.getBytes(StandardCharsets.UTF_8));
            stream.getFD().sync();
        }
        if(!temp.renameTo(output)){
            try(FileOutputStream stream=new FileOutputStream(output)){
                stream.write(json.getBytes(StandardCharsets.UTF_8));
            }
            temp.delete();
        }
        return description;
    }
}