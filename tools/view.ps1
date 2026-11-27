# Watch the phone stream on the PC with the lowest-latency ffplay settings.
# Usage: .\tools\view.ps1 -Usb   (runs adb forward first)
# USB only: the raw port has no pairing code, so the phone serves it on localhost only.
param(
    [string]$PhoneIp = "",
    [switch]$Usb,
    [int]$Port = 5051 # raw H.264 port (5050 is PCAM for OBS)
)

if ($Usb) {
    $adb = Get-Command adb -ErrorAction SilentlyContinue
    $adbPath = if ($adb) { $adb.Source } else { Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe" }
    & $adbPath forward tcp:$Port tcp:$Port | Out-Null
    $PhoneIp = "127.0.0.1"
}
if (-not $PhoneIp) {
    Write-Error "Use -Usb: the raw debug port is not reachable over Wi-Fi."
    exit 1
}

# nobuffer + low_delay: decode each frame as soon as it arrives.
# probesize/analyzeduration: do not wait to analyse the stream before showing it.
# -sync ext + framedrop: never slow down to "catch up" on timing, drop late frames instead.
# setpts=0: raw H.264 has no timestamps, so ffplay would pace frames at a guessed 25 fps while
# the phone sends 30: its queue would grow forever. setpts=0 shows each frame as soon as it is decoded.
ffplay -hide_banner -loglevel warning -nostats -fflags nobuffer -flags low_delay -framedrop `
    -probesize 32 -analyzeduration 0 -sync ext -vf setpts=0 `
    -window_title "Phone Cam" -f h264 "tcp://${PhoneIp}:${Port}"
