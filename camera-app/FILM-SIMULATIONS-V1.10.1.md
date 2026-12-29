# GC Camera Films v1.10.1 — LUT performance

App-only update: versionCode 14 / 0.1.0-films-v1.10.1. No firmware,
HAL, stock data, catalog IDs, recipes, grain algorithm or JPEG quality
changes. Test target EK-GC200.

## Rendering

- Precompute axis offsets and packed 16-bit RGB lanes once when the six
  verified LUTs load. Interpolate exactly the same four knots with the
  same fractions and rounding as v1.10.
- Branchless tetrahedron identification for preview, conditional
  identification for JPEG scanlines, based on host benchmarks.
- Packed integer arithmetic: NEON unsigned 16-bit multiply-accumulate
  on ARM when available at compile time; portable packed32 and packed64
  fallbacks. The ARM implementation uses four lanes, with weights totaling
  256 and max accumulated value 65,280 (65,408 including rounding).
  No overflow into an adjoining lane. NEON has not been compiled or run
  on the GC2 in this workspace; GC_LUT_FORCE_SCALAR is a CMake diagnostic.
- A contiguous, single-channel table for monochrome stocks. The existing
  one-component JPEG encoder and grayscale thumbnail path are retained.
- Neutral LUT recipes skip adjustment tables and apply only unchanged
  coordinate-seeded grain. Edited recipes keep their full adjustment path.
- Adaptive preview: 480x360 initially; three consecutive render samples
  of at least 45 ms switch to 320x240; 20 consecutive samples at or below
  17 ms and a minimum 3-second dwell allow detail to recover.
  During saving, 320x240 remains forced and does not train the controller.
  Legacy looks keep their existing resolution policy. JPEGs and A/B
  proofs retain their existing resolution and full color accuracy.

## Verification

On portable x86-64, exhaustive comparison over every one of the 16,777,216
possible 8-bit RGB inputs, all six LUTs, both interpolation selectors,
against the v1.10 reference was bit-exact. The 32-bit scalar arithmetic
was also tested using a forced code path on the host. Random edited
recipe and neutral/grain output parity passed, as did the existing
parametric and full-resolution JPEG regression tests.

Three paired host microbenchmarks, median (milliseconds, lower is better):

| Base | v1.10 preview | v1.10.1 preview | v1.10 grade | v1.10.1 grade |
|---|---:|---:|---:|---:|
| Velvia 100 | 5.99 | 4.26 | 282.2 | 189.4 |
| Kodachrome 64 | 5.68 | 3.62 | 351.7 | 182.7 |
| T-MAX 400 | 4.60 | 3.06 | 203.6 | 140.7 |

Preview input is synthetic NV21 at 480x360 rendered size; grade is a
single-worker synthetic 4608x3456 RGB pixel loop, excluding codec/IO.
These are not GC2 timings. Hashes match across versions in each run.
Reproduce with a host compiler:

```sh
base64 -d app/src/main/assets/film_luts/stocks.b64 > /tmp/stocks.rgb
g++ -std=c++17 -O2 -pthread -Igccore/include gccore/src/film.cpp gccore/tests/lut_bench.cpp -o /tmp/lut-bench
/tmp/lut-bench /tmp/stocks.rgb
```

Kotlin adaptive-quality unit tests are included but Android SDK/Kotlin,
ARM build, real UI and actual device performance testing are pending.

## Device test

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
& $adb shell pm install -r /data/local/tmp/gccamera-films.apk
& $adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
& $adb logcat -c
```

Close/reopen GC Camera Films, disable RAW, use the same scene and JPEG
quality as v1.10. Load Velvia 100, Kodachrome 64, T-MAX 400, each with
default grain. Wait at least 15 seconds per look, shoot two JPEGs each.
A/B should retain the same color; T-MAX should stay gray. Try a custom
edited LUT recipe and original non-LUT look. Compare the logs:

```powershell
& $adb logcat -d -s GcFilm | Select-String "stockLutsReady|previewQuality|preview frames=|JPEG style=|save name="
```

Startup reports lutKernel (neon16 or packed32 on the 32-bit camera).
Measure frames/windowMs, gradeMs and total JPEG ms. Goal 12–15 FPS
and 3–4 s color JPEG processing, not a guarantee. If preview is sharp
but slow, observe adaptive downshift; if it is soft, check the quality
change logs. Final JPEGs must remain full-size. No RAW testing required.
