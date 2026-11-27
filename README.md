# Phone Cam

Use your Android phone as a low-latency 1080p camera (with its microphone) in OBS Studio, over Wi-Fi or USB.

This repository is the **phone side**: the Android app that films, encodes and streams. The OBS side is the [Phone Cam OBS plugin](https://github.com/DanielMwamba/phone-cam-obs), required to receive the stream.

## Features

- **1080p30 H.264** from the phone's hardware encoder (720p and other frame rates in Settings), 2 to 20 Mbps.
- **Microphone** sent with the video and lined up with the picture in OBS.
- **Low latency**: no buffering on the phone, frames dropped to the next key frame rather than queued. About 190 ms glass-to-glass on an entry-level phone, most of it in the phone's camera pipeline.
- **Wi-Fi or USB**: over Wi-Fi the app shows the address and a 6-digit **pairing code** to type once in OBS; over USB the OBS plugin runs `adb forward` itself and no code is needed.
- **Keeps streaming** with the screen off or the app in the background (foreground service, Stop from the notification).
- Camera controls: lens switch, zoom (presets and pinch), tap to focus, torch, full-screen preview.

## Install

1. Download `phone-cam-<version>.apk` from [Releases](https://github.com/DanielMwamba/phone-cam/releases) and open it on the phone (allow installs from your browser or file manager when Android asks).
2. Install the [OBS plugin](https://github.com/DanielMwamba/phone-cam-obs/releases) on the PC.

Requirements: Android 8.0 or later, landscape use (a tripod or phone holder helps).

## Use

1. Open Phone Cam and tap **Start streaming**.
2. In OBS: **Sources → + → Phone Cam**.
   - **Wi-Fi**: untick USB, type the address and the pairing code shown in the app. Phone and PC must be on the same network, one that lets devices talk to each other (some public or office Wi-Fi isolate clients; a Windows mobile hotspot works).
   - **USB**: enable USB debugging on the phone, plug it in, tick USB in the source.

## Privacy

Phone Cam has no account, no analytics and no server. The camera and microphone go only to the PC you connect, over your local network or USB cable. The video is not encrypted on the network; the pairing code keeps other devices from connecting.

## Build

Android Studio (or JDK 17+ and the Android SDK), then from `android/`:

```
./gradlew assembleDebug      # app/build/outputs/apk/debug
./gradlew assembleRelease    # app/build/outputs/apk/release (signed if a key is set up, below)
```

Release signing: the key stays outside the repository. Create `~/.keystores/phone-cam.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`; without it, release builds come out unsigned.

## Layout

- `android/`: the app (Kotlin, Jetpack Compose + Material 3, MVVM). A foreground `StreamingService` owns Camera2 → MediaCodec H.264 and the microphone → TCP servers. Packages: `stream/` (pipeline, protocol, pairing, service), `settings/` (DataStore), `ui/` (home, settings, permission, theme).
- `docs/protocol.md`: the PCAM v2 stream format spoken with the OBS plugin (port 5050). Port 5051 serves raw H.264 on localhost for debugging.
- `design/`: the Material 3 design system and screen concepts the UI was built from (open `design/index.html` and `design/concept.html` in a browser).
- `tools/view.ps1`: watch the raw stream over USB with ffplay.

## License

[GPL-3.0](LICENSE). Copyright (C) 2026 Daniel Mwamba.
