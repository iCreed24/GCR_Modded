# GC Camera Films v1.9 — Quick Load and SLR customization

App-only version code 12 / `0.1.0-films-v1.9`.

- **Quick Load** replaces Looks and opens by default. Standard (neutral
  JPEG) is always first. The currently loaded film/recipe is available
  if not already listed, then catalog / personal recipe favorites and unique recent
  stocks. Standard is immediately visible; long-press Fn to open
  Quick Load from the shooting screen. No recipes or grades removed.
- Stocks category menu now includes **GC Originals**, the ten legacy
  artistic looks supported by the installed HAL. Find also matches their
  names. The 79 stock catalog, proof, favorites, history and Recipes
  remain. Existing original selection IDs and processing unchanged.
- Settings > Display > Viewfinder HUD: Classic honors individual grid,
  level and histogram settings; Minimal hides grid, level, histogram
  and secondary status text while retaining battery, storage, format,
  focus, framing and warnings; Technical adds the histogram.
- Virtual roll counter: Off, 24 or 36. When enabled, the film button
  displays ROLL nn/nn; counts successful JPEG saves (including each
  bracket frame), not failed captures, RAW sidecars or A/B proofs.
  END indicates a full virtual roll but does not block shooting or
  alter filenames. Start a new roll resets the count without touching
  photos. Length changes reset the counter; stale save callbacks do
  not count toward a new roll.
- Exposure wheel: Fast (12 degrees), Normal (18), Precise (30);
  optional tactile feedback. Direct swipe, arrow steps, physical
  shutter and optical zoom unchanged.
- Fn menu controls: choose which of its ten capability-gated controls
  appear; long-press Fn for Quick Load.

No native grade, JPEG processing, firmware or HAL modifications.
Virtual roll is a display counter, not a destructive storage workflow;
no forced development delay or simulated ISO coupling.

## Test

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

1. Open Film Roll; Standard is immediately accessible. Star a stock,
   select further stocks, restart and confirm favorites/recent order.
   Check GC Originals and Find, including Classic B&W and Golden Memory.
2. Toggle each HUD style and check rotation, histogram, focus and
   storage warnings.
3. Enable 24 frames, take two JPEGs, verify counter increments only on
   successful saves. Reset roll, try 36, turn Off; photos stay intact.
4. Test all dial sensitivities and disable tactile feedback. Restrict Fn
   rows, return and test long press. Verify normal physical controls.
5. Verify performance and capture JPEG look on GC2.

Resource XML/reference and whitespace checks were run. New host-side
Kotlin unit tests cover quick ordering and roll capacity/generation,
but cannot run on this workspace (no Android SDK/Kotlin compiler).
The APK build and device verification remain pending.
