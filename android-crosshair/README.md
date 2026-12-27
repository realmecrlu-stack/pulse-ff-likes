# TRICK V4 — Realme C75 4G / Android 16 / sem root

## Diferenças da V3
- Círculo flutuante real de 62dp (GradientDrawable.OVAL), arrastável quando solto.
- Trava e destrava exclusivamente pela tela do aplicativo. Segurar o círculo nunca destrava.
- Gesto começa em ACTION_DOWN, e não ACTION_UP.
- Modo padrão usa StrokeDescription continuado em três fases:
  1. segurar sobre o ponto do botão de tiro (65ms),
  2. arrastar verticalmente em curva cúbica desacelerada (185ms),
  3. segurar no ponto final (280ms).
- Não há trajetória para baixo; trava de distância (8-160px) configurável.
- Modo simples: uma única subida, compatibilidade para aparelhos que cancelam gestos continuados.
- Diagnóstico no aplicativo: gestos tentados, concluídos e cancelados.
- usa AccessibilityService.TYPE_ACCESSIBILITY_OVERLAY; sem SYSTEM_ALERT_WINDOW e sem Shizuku.

## Uso
1. Instale o APK. Se veio da V3, desative e reative o serviço de acessibilidade após instalar.
2. Abra Free Fire no treino.
3. Arraste o TRICK laranja até o centro do botão de tiro.
4. Abra TRICK V4 e use TRAVAR / DESTRAVAR POSIÇÃO. Volte ao jogo.
5. Toque no TRICK verde e calibre distância no app.

## Limites
Não há reconhecimento do alvo/da cabeça. O deslocamento é sempre fixo e não pode compensar todos os recuos de armas, movimento de adversários ou ângulos de câmera. Shizuku não resolve reconhecimento visual. Em Android, dispatchGesture pode cancelar outros gestos ativos (conforme documentação do SDK).

## Build
JDK 17, Gradle 8.9, SDK 35.
Na pasta android-crosshair: gradle --no-daemon assembleDebug
Saída: android-crosshair/app/build/outputs/apk/debug/app-debug.apk
