# TRICK LOCK V3 Android 16 sem root

APK independente (ID com.pulseff.tricklock) para usar com Realme C75 4G e outros Android 8+.

## Uso
1. Instale o app e abra "ATIVAR BOTÃO TRICK".
2. Ative o serviço de acessibilidade "Trick Lock V3".
3. Com o jogo em paisagem, arraste TRICK (laranja) para cobrir seu botão de tiro.
4. Segure TRICK por 0,6 segundo para fixar (verde). Segure novamente para destravar.
5. Cada toque rápido no botão fixado manda um único gesto de subida. Ele fica inativo durante 550ms entre toques por padrão.

## Ajustes
42px de subida, 180ms por movimento, 550ms de resfriamento. Editáveis no aplicativo. A trajetória só sobe, sem tremor lateral ou correção descendente.

## Limitações
Não identifica cabeça, inimigo ou posição da mira. Não pode garantir parada exata na cabeça, nem impedir recuo ou movimentos aplicados pelo próprio jogo. O Android pode cancelar outros gestos na tela ao despachar gesto de acessibilidade. Em alguns aparelhos o jogo pode não aceitar injeção de toque.

## Build
Gradle 8.9, JDK 17, Android SDK 35.
Abra a pasta android-crosshair no Android Studio ou execute:
gradle --no-daemon assembleDebug
APK: android-crosshair/app/build/outputs/apk/debug/app-debug.apk
