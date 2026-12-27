# AIM DARK | AIDE PRO | FF MAX 2.135.1

## Implementado
- iOS-like Dark UI em Java, bolha circular movível, menu flutuante.
- Somente Aim Core ON/OFF, FOV, smoothing e preferência de cabeça, sem ESP.
- Estados do menu persistentes e atualizados imediatamente no JNI ARM64.
- Motor C++17 testável: seleção de alvo, time, visibilidade, campo angular e suavização.
- Perfil único de versão ffmax_profile.json com importação no app, sem recompilar.

## Não implementado
Este APK é independente, NÃO é Free Fire MAX modificado.
Não contém leitura de jogadores do jogo, hook IL2CPP instalado, escrita na câmera ou anti-ban.
O botão ON modifica o motor local e NÃO faz Aimbot funcionar dentro do Free Fire MAX.

## Localização dos arquivos
UiTheme.java -> cores/títulos/tamanho da bolha e painel.
MainActivity.java -> primeira tela, permissões, importação e diagnóstico.
OverlayService.java -> painel, Switch, SeekBar e botão flutuante.
NativeBridge.java -> passagem de valores Java para JNI.
ProfileManager.java -> importa/valida único JSON de versão.
AimCore.h / AimCore.cpp -> matemática da seleção.
maxpanel.cpp -> JNI, snapshot do estado, teste sintético.
Android.mk / Application.mk -> C++17 e ABI arm64-v8a.

## Atualizar um só arquivo
Altere profiles/ffmax_profile.json e importe pelo botão 'Importar ffmax_profile.json'.
Os dados são copiados para o arquivo interno do app e enviados ao JNI imediatamente.
Offsets atualizados NÃO instalam hooks: atualização do jogo pode exigir
mudar assinaturas, estruturas e código. Não é garantido funcionar só mudando JSON.

## Compilação
AIDE: abra a pasta AIDE_CLASSIC; os fontes ficam em src, jni e assets.
Gradle: JDK 17, Gradle 8.9, SDK 35 e NDK 27.2, gradle assembleDebug.
Teste C++ local: bash tests/run.sh.
