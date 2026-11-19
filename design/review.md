# Design review (concept v1, 2026-11-19)

Reviews run on `concept.html` with the design plugin's critique, accessibility (WCAG 2.1 AA) and UX copy frameworks. Changes marked *fixed* are already in the files; *build* means it is a rule for the Compose implementation.

## Design critique

- First read is right: the picture while live, the address while waiting, the Start button when stopped. One main action per screen.
- Controls sit in the black letterbox around the 16:9 picture, so they never hide the framing the user is checking. Keep that.
- Waiting screen showed "Ready" on the video and "Waiting for OBS" in the panel: two names for one state. *Fixed*: no status on the video until it is live.
- Live panel has empty space between the stats and the Stop button. Acceptable (the eye stays on the picture); room for the latency summary later.
- Zoom stops (0.6x/1x/2x/4x) are an example. *Build*: derive them from the camera (`CONTROL_ZOOM_RATIO_RANGE`); the A05 has no ultra-wide, so 0.6x will not appear there.
- Settings column is centred at 600 dp on an 800 dp landscape screen, which keeps rows readable. *Build*: same max width in Compose.

## Accessibility

- Contrast: every `on-*` pair is >= 4.5:1 in the 3 directions x light/dark (checked by script from the hex values); `on-surface-variant` on `surface` is 8.9:1, the 12 sp hint text passes.
- Status is never colour alone: dot + words ("Live in OBS", "Waiting for OBS", "Stopped").
- On-video controls: white on a dark scrim over a moving picture. *Fixed*: scrim raised from 45 % to 60 % black so the latency text keeps >= 4.5:1 over a bright scene.
- Touch targets: on-video icon buttons and zoom chips are drawn at 40/32 dp. *Fixed* for icon buttons (48 dp); *build*: keep Material's minimum interactive size (48 dp) on chips.
- Screen reader. *Build*: the status pill is a polite live region (TalkBack announces "Live in OBS" when OBS connects); every icon button has a content description (Torch on/off, Switch camera, Copy address, Settings); the address is read as one string.
- Font scale 200 %: a 360 dp tall landscape panel will overflow. *Build*: the Home panel and First launch scroll vertically; the picture never shrinks below its 16:9 fit.

## UX copy

| Where | Before | After |
|---|---|---|
| Waiting, overline | In OBS, Wi-Fi address | Type this in OBS |
| Waiting, supporting | Port 5050 · same Wi-Fi as the PC | Port 5050 · PC on the same Wi-Fi |
| USB hint | On USB, tick USB in the Phone Cam source instead. | Using USB? Tick USB in the Phone Cam source. No address needed. |
| Live, overline | Viewer | Connected PC |
| First launch CTA | Continue | Allow access |
| Camera refused | Camera access is off | Camera access is off. Phone Cam can't film without it. + Open settings |
| Camera error pill | Camera in use by another app | Camera busy (detail: "Close the other app using the camera, then tap Start.") |

Terms used everywhere: "OBS" (never "viewer" or "client"), "Start streaming" / "Stop streaming", "Live in OBS", "Waiting for OBS", "Stopped". App copy is English; strings go in `strings.xml` so a French translation can be added later.
