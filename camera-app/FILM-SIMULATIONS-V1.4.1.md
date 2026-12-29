# GC Camera Films v1.4.1 — parallel JPEG grading and fast thumbnails

## GC200 baseline after v1.4

Custom base=0, grain=2–4. Live preview typically 12–14.5 FPS,
native preview render 21–25 ms. Two completed JPEGs at grain=4:

| Stage | GC200_0013 | GC200_0014 |
|---|---:|---:|
| Decode | 1342 ms | 2190 ms |
| Grade | 2721 ms | 3768 ms |
| Encode | 1930 ms | 3382 ms |
| Total JPEG render | 6125 ms | 9468 ms |
| Thumbnail (within save) | 1047 ms | 1523 ms |
| Save / publish | 2104 ms | 2983 ms |
| Render + save | 8229 ms | 12451 ms |

Cause of the second shot's slower timing is unconfirmed; thermal state,
CPU scheduling, scene complexity and concurrent background work may matter.

## Changes

- `gccore/src/film_jpeg.cpp`: decode/encode in 32-row stripes; two grading
  workers total for a full-size custom recipe, using one persistent helper
  thread per JPEG. The helper processes independent rows only (no codec,
  JNI or Java access) and joins before JPEG memory is destroyed. Serial
  grading is the fallback if thread creation fails or for small images
  and fixed presets. Additional stripe memory is about 432 KiB at 4608
  pixels wide, capped at 768 KiB for the maximum accepted width. The
  worker's stack is additional. No full-frame RGB allocation.
- Same grading math, grain coordinates, JPEG encoding and dimensions.
- Optional thumbnail collects 4x4 stratified samples per thumbnail
  pixel from the graded RGB rows before encoding; longest edge <=320.
  Java encodes only this small bitmap for the EXIF thumbnail. This
  avoids the previous full JPEG scaled decode. Its small preview may look
  slightly different from a thumbnail generated after JPEG compression.
  If native sampling or compression cannot supply the thumbnail, decode
  the completed JPEG as before, or omit the thumbnail if that also fails.
- `CameraController.kt` and `ViewfinderActivity.kt`: only while a software
  JPEG is saving, reduce the live overlay from 480x360 to 320x240,
  56% fewer output pixels. Restore 480x360 when finished; keep the
  v1.2.1 hold-on-shutter logic. Preview appears temporarily softer,
  but output quality is unchanged.
- `PhotoWriter.kt`: log nativeThumbMs, workers, thumbSource and Android
  thermalBefore / thermalAfter status. -1 means unavailable; 0 is the
  platform's NONE state, not proof that CPU clocks are unchanged.
  No governor or thermal setting is modified.

## Verification

Full-resolution 4608x3456 color and grayscale JPEG regression passed.
Serial and parallel output compared **byte-for-byte** for custom
color and mono recipes. All five v1.4 custom benchmark preview and
JPEG hashes matched v1.4.1 (normal preview). Tests cover undersized
thumbnail buffers, chromatic/monochrome thumbnails, invalid adaptive
preview step/buffer size and truncated JPEG with the worker active.
C++ host test passed -Wall -Wextra -Werror, ASan and UBSan (leak checking
disabled due to ptrace environment limitation). Nine Kotlin logic tests
retained. Full Android SDK/NDK build and on-device performance pending.

In an alternating serial/parallel host benchmark (random 16 MP color
image, quality 95, Standard custom base, grain 4), one worker took
104–105 ms grading and two took 65–73 ms, a 30–38% improvement to the
grade stage. Total render 647–678 ms serial vs 631–674 ms parallel
because the codec remains serial. Thumbnail sampling took 1.8–4.8 ms
excluding Java thumbnail compression. These are host measurements,
not predicted GC2 times. The earlier v1.4 comparison did not include
the thumbnail and was run separately, so direct timing comparisons
between sessions are not reliable.

## Install and test

Version `0.1.0-films-v1.4.1` (version code 6).

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
adb logcat -c
```

Use the same Standard custom base, grain 4, other recipe settings,
resolution and JPEG quality as the v1.4 test. RAW off. Capture three
shots of the same scene, waiting for Developing photo to disappear.
Check normal preview returns to 480x360, the thumbnail matches the
saved film colors, and no ungraded shutter flash occurs. Then test
Classic B&W Custom and the existing fixed Classic B&W. Capture in
good light and avoid rapid zoom or scene changes during comparison.

```powershell
adb logcat -d -s GcFilm GcCamera AndroidRuntime | Select-Object -Last 70
adb shell dumpsys thermalservice
```

Expected: custom full-size log workers=2 (1 is valid fallback),
thumbSource=graded (decoded or none are fallbacks), preview=320x240
saving=true and preview=480x360 saving=false. Verify result=applied
and published=true. Check thermal status before and after successive
shots; an absent thermal HAL can make Android status uninformative.
No firmware or kernel flashing required.
