package com.proxyforge.mobile;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private LinearLayout column;
    private TextView status, stats, error;
    private EditText blocked;
    private SharedPreferences prefs;
    private Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private int dp(float f) {
        return (int)(getResources().getDisplayMetrics().density * f + .5f);
    }

    @Override public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        prefs = getSharedPreferences("proxyforge", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff071018);
        column = new LinearLayout(this);
        column.setPadding(dp(20),dp(22),dp(20),dp(28));
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column);
        label("PROXY FORGE", 32, 0xff62ffb2, true);
        label("MOD MENU • ANDROID 16 • SEM ROOT", 12, 0xff99c9ba, false);
        label("Proxy HTTP/HTTPS local funcional, com túnel CONNECT, contadores e bloqueio opcional de domínios.", 15, Color.WHITE, false);
        status = label("Servidor: desligado", 17, 0xfff4b96c, true);
        stats = label("", 13, 0xffb9e4d9, false);
        error = label("", 12, 0xffffab9f, false);

        button("▶  INICIAR PROXY", () -> {
            try {
                startForegroundService(new Intent(this, ProxyService.class));
                Toast.makeText(this, "Iniciando proxy local", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this,"Falha: "+e.getMessage(),Toast.LENGTH_LONG).show();
            }
            refresh();
        }, true);
        button("■  PARAR SERVIDOR", () -> {
            stopService(new Intent(this, ProxyService.class));
            Toast.makeText(this, "Remova a configuração de proxy do Android antes de navegar", Toast.LENGTH_LONG).show();
            refresh();
        }, false);

        label("CONFIGURAÇÃO VIA DEPURAÇÃO SEM FIO", 16, 0xff62ffb2, true);
        label("Depois de ativar Shizuku por Depuração sem fio, execute estes comandos num terminal com acesso ao shell do Shizuku (ex.: aShell). Não requer root.", 13, Color.WHITE, false);
        label("Ativar proxy no sistema:", 13, 0xffb8cad1, false);
        code("settings put global http_proxy 127.0.0.1:8888");
        button("COPIAR COMANDO ATIVAR", () ->
            copy("settings put global http_proxy 127.0.0.1:8888"), false);
        label("Remover proxy do Android:", 13, 0xffb8cad1, false);
        code("settings put global http_proxy :0");
        button("COPIAR COMANDO REMOVER", () ->
            copy("settings put global http_proxy :0"), false);
        button("ABRIR OPÇÕES DE DESENVOLVEDOR", () -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this,"Abra Opções do desenvolvedor nas Configurações.",Toast.LENGTH_LONG).show(); }
        }, false);

        label("MÓDULO DE REDE • FILTRO DE DOMÍNIOS", 16, 0xff62ffb2, true);
        label("Separe os domínios por vírgula. O proxy responde 403 a esses destinos. Deixe vazio para não bloquear nada.", 13, 0xffbdd3dd, false);
        blocked = new EditText(this);
        blocked.setSingleLine(false);
        blocked.setMinLines(2);
        blocked.setInputType(InputType.TYPE_CLASS_TEXT);
        blocked.setText(prefs.getString("blocked", ""));
        blocked.setTextColor(Color.WHITE);
        blocked.setHint("exemplo.com, publicidade.exemplo");
        blocked.setHintTextColor(0xff80999b);
        blocked.setTextSize(14);
        blocked.setPadding(dp(12),dp(12),dp(12),dp(12));
        blocked.setBackground(background(0xff152b35, 0xff356a69));
        column.addView(blocked);
        button("SALVAR FILTRO", () -> {
            prefs.edit().putString("blocked", blocked.getText().toString()).apply();
            Toast.makeText(this,"Filtro atualizado",Toast.LENGTH_SHORT).show();
        }, false);

        label("LIMITES REAIS",16,0xff62ffb2,true);
        label("Funciona para aplicativos que respeitam o proxy HTTP do Android. Não intercepta UDP, não descriptografa TLS e não modifica dano, hitbox, headshot ou lógica do servidor do Free Fire.",13,0xffc9dce5,false);
        label("Shizuku apenas ajuda a alterar a configuração do sistema via depuração sem fio. Não concede root nem faz um proxy mudar a mira.",13,0xffaabcc9,false);
        label("IMPORTANTE: remova o proxy global antes de parar o servidor, senão alguns aplicativos perderão conexão com a internet.",13,0xffffc47e,false);
        setContentView(scroll);
        refresh();
    }

    private GradientDrawable background(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(0,dp(8),0,dp(10));
        column.addView(t);
        return t;
    }

    private void code(String code) {
        TextView t = label(code,14,0xffe8ffe9,false);
        t.setBackground(background(0xff172631, 0xff325c5e));
        t.setPadding(dp(12),dp(11),dp(12),dp(11));
        t.setTextIsSelectable(true);
    }

    private void button(String name, Runnable callback, boolean primary) {
        Button b = new Button(this);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(primary ? 0xff061b15 : Color.WHITE);
        b.setBackground(background(primary ? 0xff62f5a7 : 0xff163b41,primary? 0xff80ffcb:0xff327779));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,dp(48));
        p.setMargins(0,dp(5),0,dp(9));
        column.addView(b,p);
        b.setOnClickListener(v -> callback.run());
    }

    private void copy(String text) {
        ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("PROXY FORGE",text));
        Toast.makeText(this,"Comando copiado",Toast.LENGTH_SHORT).show();
    }

    private void refresh() {
        if (status == null || stats == null || error == null) return;
        boolean on = ProxyService.active;
        status.setText(on ? "● PROXY LIGADO  •  127.0.0.1:8888" :
            "○ PROXY DESLIGADO");
        status.setTextColor(on ? 0xff7bffb6 : 0xffffc47e);
        stats.setText("Conexões abertas: "+ProxyService.connections.get()
            +"   •   Total: "+ProxyService.total.get()
            +"\nEnviado: "+ProxyService.uploadBytes.get()/1024+" KB"
            +"   •   Recebido: "+ProxyService.downloadBytes.get()/1024+" KB"
            +"\nÚltimo destino: "+ProxyService.lastHost
            +"\nLatência de conexão: "+ProxyService.lastLatencyMs+" ms");
        error.setText(ProxyService.lastError.isEmpty() ? "" :
            "Última falha: "+ProxyService.lastError);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(refreshTask);
        super.onPause();
    }
}
