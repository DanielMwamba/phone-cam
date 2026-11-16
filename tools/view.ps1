# Watch the phone stream on the PC with the lowest-latency ffplay settings.
# Usage: .\tools\view.ps1 192.168.1.42        (Wi-Fi)
#        .\tools\view.ps1 -Usb                 (USB, runs adb forward first)
param(
    [string]$PhoneIp = "",
    [switch]$Usb,
    [int]$Port = 5050
)

if ($Usb) {
    adb forward tcp:$Port tcp:$Port | Out-Null
    $PhoneIp = "127.0.0.1"
}
if (-not $PhoneIp) {
    Write-Error "Give the phone IP shown in the app, or use -Usb."
    exit 1
}

# nobuffer + low_delay: decode each frame as soon as it arrives.
# probesize/analyzeduration: do not wait to analyse the stream before showing it.
# -sync ext + framedrop: never slow down to "catch up" on timing, drop late frames instead.
ffplay -hide_banner -fflags nobuffer -flags low_delay -framedrop `
    -probesize 32 -analyzeduration 0 -sync ext `
    -window_title "Phone Cam" -f h264 "tcp://${PhoneIp}:${Port}"
