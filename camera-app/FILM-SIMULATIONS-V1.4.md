# GC Camera Films v1.4 — CPU renderer optimization and profiling

## GC200 v1.3 reported baseline

Custom recipe with grain (exact base/settings unknown from the old logs):
steady preview approximately 10.3 FPS, native frame render 42–48 ms
(occasional 51 ms); steady saving preview about 7.7 FPS and 50–54 ms.
One successfully graded JPEG took 10,148 ms; subsequent write/publish
2,171 ms for 5,739,312 bytes (12,319 ms total from render start, not
including shutter/HAL time). RAW should be off for comparison.

## Changes

- Precompute exact integer base curves for Pastel Negative and Cinema Soft:
  192 KiB per used base, initialized once and shared safely across threads.
- Precompute small per-recipe grading and noise lookup tables; remove
  per-pixel base/grain dispatch, signed divisions, shifts/clamps.
- Keep the original v1.3 grade, grain pattern, preview dimensions, JPEG
  resolution/quality, capture continuity fix, recipe persistence and ISP
  parameter handling. No GPU, HAL or firmware changes.
- Break down native JPEG logs into decodeMs, gradeMs and encodeMs. They
  include codec setup/finish and recipe setup but exclude JNI transfer.
  Additional publication logs report insertMs, thumbMs, writeMs and
  publishMs. Preview windows reset when recipe or saving state changes,
  and log style/base/grain.

## Host benchmark (not an ARM/device performance claim)

960x720 NV21, output 480x360; random-noise 4608x3456 JPEG, quality 95.
Same settings for all five custom bases: contrast +2, saturation -2,
warmth +1, tint +1, shadows +2, highlights -1, grain 3. Single host
run of 100 preview frames and three JPEG renders for each base, GCC -O2,
vendored libjpeg-turbo. Times include one hash pass across a resulting
JPEG, same for both runs.

| Base | v1.3 preview ms | v1.4 preview ms | v1.3 JPEG ms | v1.4 JPEG ms |
|---|---:|---:|---:|---:|
| Standard | 2.363 | 1.756 | 744.8 | 678.4 |
| Classic B&W | 1.584 | 1.224 | 469.8 | 462.0 |
| Contrast B&W | 1.597 | 1.421 | 480.8 | 475.7 |
| Pastel Negative | 3.635 | 2.630 | 790.3 | 714.2 |
| Cinema Soft | 4.229 | 2.598 | 853.2 | 721.1 |

Preview and JPEG output hashes and output byte counts match for all
five benchmark recipes. CPU timings are noisy and do not predict GC2
performance. More than 1.1 million pixel comparisons against the v1.3
reference passed across all bases, grain and saturation settings,
including extreme RGB values. Full-resolution host JPEG regression
passed with -Wall -Wextra -Werror. Android build/hardware validation
still pending.

## Install and measure

Version `0.1.0-films-v1.4` (version code 5). Use the existing filmTrial
APK build installed beside stock GCR camera; no firmware flash.

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
adb logcat -c
```

Use the same custom recipe, quality, RAW off, aspect ratio and scene;
pan for 10 seconds, take three sequential photographs waiting for each
save to finish; compare output and preview continuity, and collect:

```powershell
adb logcat -d -s GcFilm GcCamera AndroidRuntime | Select-Object -Last 50
```

Next release direction depends on the stage breakdown: GPU preview only
after testing GLES compatibility, or codec/write-path optimization if
those stages dominate. Retain the CPU path as stable fallback.
