# GC Camera Films v1.2 — performance and reliability trial

v1.1 device reports: Classic B&W live preview was laggy, and the 3 successful
JPEG renders took 5266, 6873 and 7412 ms (mean 6517 ms). The first picture
looked like the original in the gallery; later pictures were monochrome.
The root cause of that first image is not established.

This update keeps the same eleven film simulations, original firmware,
package ID and photo folder. It focuses on performance before expanding
the film library.

## Changes

- Preview: one reusable 480 x 360 ARGB array shared safely between the
  camera and UI threads, with one frame in flight. The JNI preview fills
  that buffer directly rather than allocating a C++ vector and a Java
  array per frame. The existing bitmap is reused; histogram updates remain
  at about 4 Hz. The camera callback is rearmed after a target 40 ms frame
  period (v1.1 waited 100 ms after every frame), with at least 8 ms of
  yield. During software JPEG development the target period is 85 ms to
  leave CPU headroom. HAL callback and rendering times determine actual FPS.
- Native core: specialize inner loops by style, avoiding the per-pixel
  function call and recipe switch. Keep the v1.1 transform equations intact.
- Monochrome JPEG: one-channel grayscale output instead of a three-channel
  RGB input to the encoder. RGB decoding is retained to preserve weighted
  monochrome tones. Image dimensions and selected quality are unchanged.
- JPEG priority: temporarily move native software rendering from Android
  background priority to a slightly below-normal priority; restore it
  afterward. This may improve latency but is subject to device measurement.
- Reliability: capture requests carry the selected film; if the accepted
  Camera1 profile changes before shutter release, reject the capture with
  a toast rather than silently saving a photo with the wrong look. The
  "Developing photo…" indicator remains visible until the writer finishes;
  the last-photo button is blocked during development to avoid opening an
  older image. Failed processing still falls back to the original JPEG.
- The GC Camera Films trial build has a distinct gold-on-dark filmstrip
  adaptive launcher icon. The original app's icon is unchanged. Android
  may not add a new home-screen shortcut automatically; open the app drawer
  and long-press the icon to place it on Home.

The preview is still CPU-rendered over the existing SurfaceView; a full GPU
renderer/SurfaceTexture migration is not implemented because it changes
the tested camera preview lifecycle. The adjusted cadence can increase CPU
load. Watch preview responsiveness, thermals, autofocus, and battery drain.
If it regresses on the actual GC200, reduce cadence or revert. No 3D LUTs,
new film stocks or firmware modifications in this release.

## Host microbenchmark

Same x86_64 host, same vendored libjpeg-turbo (SIMD disabled for host),
same compiler flags, 960x720 synthetic NV21 sampled at 480x360,
4608x3456 synthetic noisy JPEG, quality 95; 100 preview iterations and
three renders per style. These are host measurements, NOT GC200 timings.

| Style | Preview v1.1 ms | Preview v1.2 ms | JPEG v1.1 ms | JPEG v1.2 ms |
|---|---:|---:|---:|---:|
| Classic B&W | 1.546 | 1.483 | 559.9 | 448.3 |
| Contrast B&W | 1.697 | 1.154 | 576.1 | 475.3 |
| Pastel Negative | 2.272 | 2.161 | 658.1 | 645.3 |
| Cinema Soft | 3.477 | 2.743 | 768.3 | 753.1 |

The host Classic B&W JPEG time decreased ~20%; Contrast B&W ~17%.
The smaller color changes should not be overstated given run variability.
Host tests passed: sampled RGB and complete NV21 preview comparison against
v1.1, dimensions and channel count for monochrome/color JPEGs, grayscale
pixels, buffer expansion, malformed/truncated inputs, six unchanged Kotlin unit
tests and XML parsing. Full Android build and GC200 testing pending.

## Install

Extract to a new folder, open PowerShell in camera-app, and copy the old
local.properties (or generate the default SDK path). Then:

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk".Replace('\','/')
Set-Content -Path local.properties -Value "sdk.dir=$sdk" -Encoding ASCII
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
adb shell am force-stop com.simoneluconi.gccamera.films
adb shell am start -n com.simoneluconi.gccamera.films/com.simoneluconi.gccamera.ui.ViewfinderActivity
```

Expected versionName: 0.1.0-films-v1.2. Version code is 2 (was 1).
Use the same Windows debug signing key as v1.1. No uninstall needed.
Do not use adb install (streaming fails on GC2 kernel 3.4). No firmware flash.

## Device benchmark protocol

Keep RAW off, JPEG quality unchanged, full resolution 4:3, single-shot mode.
Pick one scene in steady light. Use Classic B&W, pan gently for ~10 seconds,
then capture three frames, waiting for "Developing photo…" to disappear after
each. Check the saved JPEGs, then repeat with Contrast B&W and Cinema Soft.
Switch to Standard to verify original viewfinder speed and colors. Try
switching rapidly from Standard to Classic B&W and capturing, and check that
the actual newest image is monochrome.

```powershell
adb logcat -d -s GcFilm
```

New logs contain approx delivered frame count per window and average native
render time, JPEG-render time, write/publish time, file size and whether
the photo was published. Divide frames by windowMs and multiply by 1000
to estimate preview FPS. Compare the same scene and settings across versions.
The prior user-reported v1.1 mean is 6.5 s for JPEG rendering only.

## v1.2.1 preview continuity hotfix

The device measured Classic B&W render 2.95–3.66 seconds (3.37 seconds mean,
versus 6.24 seconds mean for four v1.1 shots); preview delivered up to
13.8 FPS. A new report identified a brief ungraded color flash at shutter
time. The software overlay was explicitly hidden at capture start. Keep
the last graded frame (or a black mask if none is available) until the
camera restarts preview and delivers the next graded frame. Cancel the
normal stale-frame timer during capture and use a 3.5 s restart watchdog
after it ends, which warns on genuine preview loss. Hardware profiles stay
on the native viewfinder. The JPEG algorithm and frame cadence are unchanged.

Expected versionName is now `0.1.0-films-v1.2.1`; version code 3.
Test Classic B&W through repeated shutter releases, including slow exposures,
then switch to Standard and verify the native preview returns. Also test
zoom and focus after capture. Android build/device verification pending.
