# GC Camera Films v1.11.2 — steadier high-detail preview

App-only update, versionCode 17 / 0.1.0-films-v1.11.2.

## Why

The GC200 v1.11.1 Velvia test averaged 17.5 rendered FPS in double mode
(320x240) and 11.1 FPS in single mode (mostly 480x360). Mean callback
gap was 58.5 versus 93.4 ms. All four captures succeeded and no fallback
occurred. The resolution mismatch prevents an isolated buffer-mode
comparison. Two stale events were discarded at capture transitions.
JPEG grading and publication still took several seconds.

## Changes

- Keep the default bounded two-buffer policy, existing fallback and
  conservative save/RAW policy. No changes to buffer ownership.
- Start LUT previews at 480x360. Use complete 16-successful-render
  windows, clipping individual samples at 100 ms. Reduce to 320x240
  after two windows averaging >=45 ms with at least eight slow renders,
  or one severe window averaging >=65 ms with at least eight slow
  renders. Probe 480x360 after two low-resolution windows averaging
  <=24 ms with at most four >=30 ms renders and at least six seconds
  since downgrade. This is a heuristic, not a frame-rate guarantee.
- Discard partial training at save transitions; leave capture at
  320x240. Changing buffer preference starts a fresh quality trial.
- Poll ordinary live camera status every 750 ms instead of 500 ms
  in idle double-buffer mode only, reducing parameter queries. The
  next scheduled poll may still use its previously scheduled delay.
  Other modes use the old interval; focus/zoom/capture paths unchanged.
- Native preview-only NV21 conversion hoists row pointers and uses
  nonnegative fixed-point shifts with exactly the prior RGB rounding.
  JPEG/RAW processing and all 59 stock LUTs are unchanged.
- Quality transitions retain the existing log prefix, with
  policy=window16 indicating the new implementation.

## Verification

Native host regression covers the 59 installed LUTs, scalar LUT/recipe
parity and both preview steps against the old NV21 formula. The host
microbenchmark on bases 7, 8 and 9 returned identical hashes, with
faster rendering in this run. Host CPU results are not ARMv7 timings.
Kotlin tests cover brief spikes, severe/sustained load, hysteresis,
save/mode transitions and reset; Kotlin/Android SDK are not installed
in the editing environment, so the APK and JVM tests need a local build.
No firmware was flashed.

## On-device test

Build/install from the existing branch in PowerShell:

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
& $adb shell pm install -r /data/local/tmp/gccamera-films.apk
& $adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
& $adb logcat -c
```

With RAW off and Faster film preview on, select Velvia 100 and leave
the camera on the same well-lit fixed scene for 30 seconds. Take three
photos, wait 20 seconds, check autofocus/zoom/exposure display and
switch to a monochrome stock. Repeat the initial fixed scene with
Faster film preview off if possible; re-enable afterward.

```powershell
& $adb logcat -d -s GcFilm GcCamera AndroidRuntime | Select-String "previewQuality|previewBufferMode|previewBufferFallback|preview frames=|JPEG style=|save name=|FATAL EXCEPTION"
```

Compare frames/windowMs separately for 480x360 and 320x240, callback
gap, avgRenderMs, poll samples, quality transitions and save success.
Watch for slower exposure readout, freezing, invalid/stale frames
outside transitions, or repeated down/up oscillation. The goal is
more time at 480x360 with fluid motion, not forcing that resolution at
the cost of an unusably slow preview. Turn off Faster film preview
and reopen the app if the device has a double-buffer issue.
