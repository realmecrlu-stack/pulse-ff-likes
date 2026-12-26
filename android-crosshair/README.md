# PULSE AIM • Macro Android

Aplicativo independente para Android (não é um mod do jogo). Compilação: GitHub Actions > **Build Pulse Mira APK** > Artifact `Pulse-Mira-Android-APK`.

## Recursos
- Ponto de mira flutuante neon, transparente ao toque
- Botão flutuante manual **PULL+FIRE** acionando gesto multitoque
- Configurações para HUD de qualquer resolução e orientação: toque de disparo (% X/Y), gesto de mira (% X/Y), puxada vertical (% altura), duração em ms
- Gesto via AccessibilityService (Android 7+); permissão de sobreposição de outros apps.
- Não lê memória, não injeta no processo, não oferece ESP, não modifica APK do jogo, não oculta detecção.

## Instalação e uso
1. Instale o APK debug gerado pelo workflow. Habilite instalação de fontes externas no Android.
2. Abra PULSE AIM, conceda **Exibir sobre outros apps**.
3. Ative **PULSE AIM** nas configurações de Acessibilidade. Essa permissão permite a injeção de gestos na tela.
4. Ajuste coordenadas percentuais de **Fogo**, **Mira**, **Puxada vertical** e **Duração** para seu HUD.
5. Toque **Salvar** e **Iniciar**. Na partida, toque no botão flutuante **PULL + FIRE** quando quiser executar um disparo com puxada. Ele não é um aimbot e não localiza alvos automaticamente.
6. **Parar overlay** interrompe as janelas flutuantes.

O Android pode interromper gestos simultâneos se o jogo ou o sistema aplicar restrições. Teste em ambiente de treino antes de usar; não há garantia de compatibilidade com a versão do Free Fire.
