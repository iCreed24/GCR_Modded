# GC Camera Films v1.10 — LUT color science, phase one

App-only release, version code 13 / 0.1.0-films-v1.10. EK-GC200
test target on GalaxyCameraRevived. No firmware, kernel or HAL changes.

Six catalog films now use 13³ RGB lookup tables from G'MIC's Pat David
collection (CC BY-SA 4.0); the other 73 retain their original recipes.

| Stock | Recipe base ID | Color |
| --- | ---: | --- |
| Kodak Portra 160 | 5 | RGB |
| Kodak Portra 800 | 6 | RGB |
| Fujifilm Velvia 100 | 7 | RGB |
| Kodak Kodachrome 64 | 8 | RGB |
| Kodak T-MAX 400 | 9 | Mono |
| Fujifilm Acros 100 | 10 | Mono |

LUT cards say LUT; Info includes attribution and its existing A/B proof.
Custom recipes can select these six new bases and save, copy or export
them with their own adjustments. The LUT replaces (not stacks with) the
old parametric base; initial color adjustments are neutral, and the
original stock's GC grain setting is retained. Existing saved recipes
with base IDs 0–4 are unchanged, as are the GC Originals. Catalog IDs,
stars, recent stocks and roll counting are unchanged.

The small asset (39,546 decoded bytes) is verified on app startup and
loaded once, avoiding per-frame asset IO. The same four-point fixed-point
tetrahedral interpolation is used for NV21 preview, A/B proof, JPEG and
thumbnail. Full-size JPEGs still use bounded stripes, two grade workers,
adaptive preview and the grayscale encoder for B&W. If assets cannot
load, catalog stocks retain their previous approximate grades; JPEG
render failure still reports an error and saves the original.

## Provenance and limits

See app/src/main/assets/film_luts/NOTICE.txt and accompanying licenses.
Original .cube file SHA-256 values match M-Film's manifest; the packaging
script tools/pack_film_luts.py checks them before 8-bit quantization.
These were made for finished photos, so they are applied to display RGB,
not RAW/log sensor samples. They are visual approximations, not measured
emulsions or a GC2-specific sensor profile. Four of these current
M-Film stocks use a different spectral model, so this is not an exact
port of M-Film's current output. Its remaining spectral-model tables
require separate input-space conversion and validation.

Recipe base IDs 5–10 are new. Exported/saved LUT recipes require v1.10
or newer. Back up the recipe library before downgrading; older versions
do not recognize the new bases.

## Validation

- Portable host C++ test: previous parametric parity, fixed-point
  identity/channel permutation (within one code value), all six data
  routes, endpoints, monochrome and preview parity, invalid table
  length/replacement checks.
- Host JPEG regression using bundled 3.0.4 API header and host libjpeg.so.62:
  full 4608×3456 output for all six, correct component count, graded
  monochrome thumbnails, existing serial/parallel and error tests.
- These are not benchmarks on ARM. The Android APK build, Kotlin unit
  tests and GC2 visual and thermal performance checks remain pending.

## On-device check

From the cloned branch's camera-app directory in PowerShell:
```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
& $adb shell pm install -r /data/local/tmp/gccamera-films.apk
& $adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

Disable RAW while testing. Use Stocks > Find for Portra 160, load it,
tap Info and compare A/B with Standard. Shoot a JPEG of skin tones,
foliage and a neutral surface. Repeat with Velvia 100, Kodachrome 64
and T-MAX 400; ensure the latter remains grayscale in preview and gallery.
Customize a LUT, save it as a Recipe, switch away and back, then restart.
Check that the recipe retains the LUT base. Repeat a previous GC Original.

```powershell
& $adb logcat -d -s GcFilm | Select-String "stockLutsReady|JPEG style=|preview frames=|save name="
```

Expect stockLutsReady=true and JPEG style=5 base=5–10 for LUT captures.
Compare gradeMs and frames/windowMs against v1.9. If grade latency is
unacceptable, profile interpolation on the GC2 before expanding the set.
