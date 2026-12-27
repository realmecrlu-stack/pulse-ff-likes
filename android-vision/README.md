# Proxy Vision FF - Android 16, no root

Real on-device screen-vision assisted aiming prototype. Not an HTTP proxy.

## Modules

* MediaProjection to capture the full display after Android consent.
* SSD MobileNet 300x300 quantized object detector (COCO, downloaded from Google official model storage in build).
* Person class detection, nearest-screen-center target filtering, approximate head location at bbox top + 16%.
* Visible detection box overlay, auto aim enable/disable, manual AIM AGORA.
* AccessibilityService.dispatchGesture for capped, smoothed corrective drags; doesn't shoot automatically.
* Gain/FOV/confidence/duration adjustable, error/gestures counters.

## Setup

Enable overlay and accessibility permissions, then grant full-screen capture consent. Android 16 requires a visible media-projection notification.

No root and no Shizuku required. Doesn't alter Free Fire files, hit registration, player list, memory, or server state. Detection of small game avatars isn't guaranteed by a generic COCO person detector. This is not a proven full headshot solution. Android may cancel finger gestures when dispatchGesture runs.

## Build

JDK17 + Gradle8.9 + Android SDK35; download model from Google into app/src/main/assets/detect.tflite; gradle assembleDebug.
