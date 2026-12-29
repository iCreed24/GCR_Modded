# GC Camera Films v1.11.1 — bounded double-buffer preview trial

App-only update, versionCode 16 / 0.1.0-films-v1.11.1.
No changes to LUTs, JPEG rendering, RAW capture format, HAL, kernel or firmware.

## Why

The v1.11 GC200 logs measured ~7.1 rendered FPS, median idle callback
gap 137 ms, buffer residence 91 ms, callback work 29 ms and rearm 15 ms.
UI work was small in most windows. Frame delivery dominates the measured
pipeline, but buffer wait includes handler scheduling, not just the HAL.

The linked Android frameworks/base source implements a manual FIFO of
callback buffers: core/jni/android_hardware_Camera.cpp,
JNICameraContext::getCallbackBuffer, copyAndPost, addCallbackBuffer,
setCallbackMode. The FIFO is emptied one array per frame, and disabling
preview-frame callbacks when it runs empty can cause additional delivery
gaps. Camera.java's addCallbackBuffer API explicitly supports multiple
buffers and requires returning them only after processing. Its EventHandler
uses the current callback registration, so stale events must be rejected
by array identity after detach. These linked sources motivate the trial;
they do not prove the installed GC2 HAL's achievable FPS.

## Implementation

- CameraController / FilmPreviewBufferPool: at most two reusable
  960x720 NV21 arrays (1,036,800 bytes each). A second can be filled by
  Camera1 JNI while the camera thread reads the first. Requeue only
  after all histogram, proof and native rendering reads finish.
- No additional render thread, full-frame RGB allocation or unbounded
  queue. Outstanding includes JNI-owned and pending Java callback
  arrays. Only one bitmap can be posted to UI; if it is still pending,
  skip grading that callback to avoid accumulating stale previews.
- Default enabled for idle LUT preview only. While saving, RAW is
  enabled, or a legacy look is selected, drain to the existing single
  buffer policy without returning the extra buffer immediately.
- On takePicture, mark outstanding arrays discard-on-return and
  suspend rearm/watchdog. On preview restart, reinstall callback and
  top up free slots without double-submitting retained JNI arrays.
  Explicit pause/detach/release retires old identities so delayed
  callbacks from an older registration cannot corrupt fresh buffers.
- If idle double-buffered delivery stalls for 1.5 seconds, or allocation,
  buffer or queue errors occur, detach and retry single mode once per
  camera session. Autofocus is exempt from the timeout. If native
  detach fails, stop submitting arrays until reopen rather than guessing
  ownership. The exact timeout still needs hardware validation.
- Settings > Display > **Faster film preview** toggles double buffering
  (on by default). Off restores the v1.11 single-buffer pacing.
- Preview timing now associates queue-to-callback wait with each array
  identity; bufferMode, outstanding, allocated and stale counters
  expose scheduling and retired/capture-discarded events. In double
  mode a buffer can wait across two frame cycles, so avgBufferWaitMs
  is not a direct improvement measure. Compare callback gap, rendered
  FPS, UI drops and responsiveness instead.

## Testing

Added Kotlin tests for independent buffer identity, duplicate callback
rejection, draining from two to one, detached stale callbacks, capture
discard without losing ownership, mode policy, allocation failure and
per-buffer metric timestamps. Resource XML, preference references,
queue submission centralization and diff whitespace verified. Kotlin
unit tests and APK build cannot be run in this environment (no Android
SDK/Kotlin compiler); the GC2 driver-dependent behavior is unverified.
No native math/data changes in this release; rerunning the v1.11 scalar
regression against all 59 LUTs passed.

## On-device A/B

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
& $adb shell pm install -r /data/local/tmp/gccamera-films.apk
& $adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
& $adb logcat -c
```

With RAW disabled, select Velvia 100 and point at a fixed, well-lit scene.
Leave Faster film preview enabled, wait 20 seconds, take two photos,
test focus/zoom, switch LUTs, switch Standard, return to LUT, and test
pause/resume. Turn Faster film preview off in Display settings and
repeat in the same scene. Re-enable if stable. A small number of
discarded stale callbacks immediately after capture is expected;
persistent invalids, stale events or a frozen preview are not.
If double mode is unstable, turn off the setting and reopen the camera.

```powershell
& $adb logcat -d -s GcFilm GcCamera AndroidRuntime | Select-String "previewBufferMode|previewBufferFallback|preview frames=|JPEG style=|save name=|FATAL EXCEPTION|preview callback"
```

Watch for previewBufferMode=double target=2, temporarily single during
save, then double again; fallback events if any. Expect allocated=2
during double (the snapshot outstanding count is after the current
callback returned). Compare rendered frames/windowMs and
avgCallbackGapMs rather than raw buffer wait. Aim for 10–15 FPS if the
HAL permits it; if there is little improvement, investigate the
frame delivery path before additional complexity. JPEG output and
capture reliability must remain unchanged.
