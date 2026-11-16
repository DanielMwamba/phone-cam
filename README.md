# Phone Cam

Use an Android or iPhone camera as a low-latency 1080p camera in OBS, over the local network.

## Layout

- `android/`: Android app (Kotlin, Camera2 + MediaCodec hardware H.264, TCP server on port 5050)
- `tools/view.ps1`: watch the stream on the PC with ffplay (latency test, before the OBS plugin)
- Later: `obs-plugin/` (C/C++ OBS source), `ios/` (Swift)

## Stream format (v0)

The phone listens on TCP `5050`. A client connects and receives a raw H.264 Annex-B byte stream:
SPS/PPS first, then frames starting at a key frame. No extra framing yet.

## Step 1: latency test

1. Build and install the Android app (`android/`, `gradlew installDebug`), open it, hold the phone in landscape.
2. Phone and PC on the same Wi-Fi (5 GHz if possible). The app shows `tcp://<ip>:5050`.
3. On the PC: `.\tools\view.ps1 <ip>` (or `.\tools\view.ps1 -Usb` with the phone plugged in).
4. Measure: open an online stopwatch with milliseconds on the PC, film it with the phone, take a screenshot showing both the real stopwatch and the ffplay window: the difference is the glass-to-glass latency.
