package com.mira.maxpanel;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;

/**
 * [4] TELA INICIAL DO APLICATIVO
 *
 * ALTERAR:
 *   - texto/título: UiTheme.APP_TITLE
 *   - cor de fundo: UiTheme.BACKGROUND
 *   - cartões: UiTheme.CARD
 *   - botão azul: UiTheme.BLUE
 *   - espaçamentos: dp(...) neste arquivo
 *
 * A interface é iOS-inspired Dark, feita com APIs Android nativas.
 */
public final class MainActivity extends Activity {
    private static final int PICK_PROFILE=1719;
    private LinearLayout root;
    private TextView profileState,engineState;

    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}

    private GradientDrawable shape(int color,int radius){
        GradientDrawable result=new GradientDrawable();
        result.setColor(color);
        result.setCornerRadius(dp(radius));
        return result;
    }

    private TextView text(LinearLayout parent,String message,int size,int color) {
        TextView t=new TextView(this);
        t.setText(message);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(4),0,dp(8));parent.addView(t);
        return t;
    }

    private LinearLayout card(){
        LinearLayout section=new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(17),dp(14),dp(17),dp(14));
        section.setBackground(shape(UiTheme.CARD,UiTheme.RADIUS_DP));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(10),0,dp(10));
        root.addView(section,p);
        return section;
    }

    private void action(LinearLayout parent,String title,boolean bright,Runnable callback){
        Button button=new Button(this);
        button.setText(title);button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(UiTheme.WHITE);
        button.setBackground(shape(bright?UiTheme.BLUE:UiTheme.CARD_ALT,14));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(51));
        p.setMargins(0,dp(7),0,dp(6));
        parent.addView(button,p);
        button.setOnClickListener(v->callback.run());
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(UiTheme.BACKGROUND);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(21),dp(26),dp(21),dp(38));
        scroll.addView(root);

        text(root,"●  CONTROL CENTER",12,UiTheme.BLUE);
        text(root,UiTheme.APP_TITLE,33,UiTheme.WHITE);
        text(root,"AIDE Pro  ·  ARM64  ·  Android 16",13,UiTheme.SECONDARY);

        LinearLayout state=card();
        text(state,"STATUS DA INTEGRAÇÃO",12,UiTheme.SECONDARY);
        text(state,"Motor matemático local disponível. O Free Fire MAX NÃO está conectado a este aplicativo.",15,UiTheme.WHITE);
        engineState=text(state,"",12,UiTheme.SECONDARY);

        LinearLayout actions=card();
        text(actions,"CONTROLE DO MENU",14,UiTheme.WHITE);
        action(actions,"Permitir sobreposição",false,()->startActivity(
            new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:"+getPackageName()))));
        action(actions,"Abrir painel flutuante",true,()->{
            if(!Settings.canDrawOverlays(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())));
                return;
            }
            NativeBridge.apply(this);
            try{startForegroundService(new Intent(this,OverlayService.class));}
            catch(Exception error){engineState.setText("Falha: "+error.getMessage());}
        });
        action(actions,"Fechar painel",false,()->stopService(
            new Intent(this,OverlayService.class)));

        LinearLayout version=card();
        text(version,"PERFIL DE VERSÃO",14,UiTheme.WHITE);
        text(version,"Use somente ffmax_profile.json para importar novos RVAs e o hash da versão. Não precisa editar cinco arquivos diferentes.",13,UiTheme.SECONDARY);
        profileState=text(version,"",12,UiTheme.WHITE);
        action(version,"Importar ffmax_profile.json",false,()->{
            Intent choose=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            choose.addCategory(Intent.CATEGORY_OPENABLE);
            choose.setType("*/*");
            startActivityForResult(choose,PICK_PROFILE);
        });

        LinearLayout debug=card();
        text(debug,"DIAGNÓSTICO",14,UiTheme.WHITE);
        action(debug,"Atualizar estado JNI",false,this::refresh);
        action(debug,"Testar seleção de alvo (dados fictícios)",false,()->{
            engineState.setText(NativeBridge.test());
        });
        text(debug,"O teste é sintético: não detecta nem movimenta adversários no jogo.",12,UiTheme.WARNING);

        text(root,"Código-fonte AIDE + C++17. Nenhum ESP. Nenhum hook nativo de Free Fire MAX instalado.",12,UiTheme.SECONDARY);

        setContentView(scroll);
        refresh();
    }

    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=PICK_PROFILE||result!=RESULT_OK||data==null||data.getData()==null)return;
        try(InputStream in=getContentResolver().openInputStream(data.getData())){
            if(in==null)throw new IllegalStateException("Não foi possível abrir arquivo");
            profileState.setText(ProfileManager.importFrom(this,in));
            refresh();
        }catch(Exception error){
            profileState.setText("Perfil inválido: "+error.getMessage());
        }
    }

    private void refresh(){
        NativeBridge.apply(this);
        try{profileState.setText(ProfileManager.load(this));}
        catch(Exception ex){profileState.setText("Perfil: "+ex.getMessage());}
        engineState.setText(NativeBridge.status());
    }

    @Override protected void onResume(){
        super.onResume();
        if(engineState!=null)refresh();
    }
}