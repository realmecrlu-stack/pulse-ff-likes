# Proxy Forge • No-root HTTP proxy menu

Android 8–16, standalone APK with HTTP/1.1 forward proxy on 127.0.0.1:8888. Supports HTTPS CONNECT blind tunneling without decrypting TLS, domain blocks, active/total TCP counters, tx/rx byte counters and latest destination.

## Install / operate
1. Install and open the APK; select INICIAR PROXY.
2. Enable Developer Options / Wireless debugging, pair Shizuku, use an ADB shell authorized via Shizuku (e.g. aShell) to run:
   settings put global http_proxy 127.0.0.1:8888
3. Apps honoring Android's system HTTP proxy will route through the local proxy. Some native apps, including games, may ignore this setting entirely. UDP traffic is not covered.
4. Before stopping server, execute:
   settings put global http_proxy :0
5. Then press PARAR SERVIDOR.

You can use the same commands from PC with adb shell prefix.

## Network implementation
- ServerSocket bound only to loopback; does not listen on Wi-Fi LAN.
- CONNECT builds a TCP tunnel with end-to-end TLS untouched.
- HTTP absolute-form requests forwarded as origin-form with Connection: close.
- No CA installs, TLS MITM, packet manipulation, game-memory access, intercepting other apps' UDP or changing server game hit registration.
- HTTPS contents are opaque. Counters and host only in memory.
- No root, accessibility, VPN or Shizuku dependency in the APK. Shizuku is an optional route for configuration via wireless debugging shell.

## Build
JDK 17 + Gradle 8.9 + Android SDK 35. In android-proxy run gradle assembleDebug. Signed debug APK at app/build/outputs/apk/debug/app-debug.apk.
