# Phone Cam

Use an Android or iPhone camera as a low-latency 1080p camera in OBS, over the local network.

## Layout

- `android/`: Android app (Kotlin, Jetpack Compose + Material 3, MVVM). A foreground `StreamingService` owns Camera2 -> MediaCodec hardware H.264 -> TCP servers (5050 PCAM for OBS, 5051 raw H.264), so the stream survives screen off and lock. Packages: `stream/` (pipeline, service, controller), `settings/` (DataStore), `ui/` (home, settings, permission, theme)
- `design/`: Material 3 design system and screen concepts (open `design/index.html` and `design/concept.html` in a browser)
- `docs/protocol.md`: the PCAM v1 stream format
- `tools/view.ps1`: watch the stream on the PC with ffplay (latency test, before the OBS plugin)
- OBS plugin: moved to its own public repository, [DanielMwamba/phone-cam-obs](https://github.com/DanielMwamba/phone-cam-obs) (history kept). It speaks the protocol in `docs/protocol.md`.
- Later: `ios/` (Swift)

## Stream format

See [docs/protocol.md](docs/protocol.md): port 5050 speaks PCAM v1 (framed, for the OBS plugin), port 5051 sends raw H.264 Annex-B for ffplay.

## Step 1: latency test

1. Build and install the Android app (`android/`, `gradlew installDebug`), open it, tap Start streaming.
2. Phone and PC on the same Wi-Fi (5 GHz if possible). The app shows the address to type in OBS; ports are in Settings > About.
3. On the PC: `.\tools\view.ps1 <ip>` (or `.\tools\view.ps1 -Usb` with the phone plugged in).
4. Measure: open an online stopwatch with milliseconds on the PC, film it with the phone, take a screenshot showing both the real stopwatch and the ffplay window: the difference is the glass-to-glass latency.
