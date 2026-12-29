# GC Camera Films v1.3 — Custom recipe editor

Install alongside the existing GC Camera using the filmTrial build, version
`0.1.0-films-v1.3` (version code 4). No firmware or HAL update is needed.

## Use

Tap Film (or select Film in Q), then Custom recipe. The right-side editor
leaves part of the viewfinder visible and grades it as controls change.
Choose a neutral, Classic B&W, Contrast B&W, Pastel Negative, or Cinema Soft
base, then adjust:

- Contrast, saturation, warmth, green/magenta tint, shadows and highlights:
  -4 to +4.
- Grain: 0 (off) to 4; deterministic spatial noise. Grain is at output-pixel
  scale, so its appearance differs between the small preview and the JPEG.
- Recipe white balance: supported Kelvin settings in 100 K steps within
  3000–10000 K, or Follow camera WB. The recipe's Kelvin setting is only
  used when Q-menu WB is Auto; explicit Q-menu WB choices win. Warmth/tint
  are display-referred grading controls, not another sensor WB setting.
- Monochrome bases disable saturation, warmth and tint; tone, grain and
  real Kelvin remain available.

Apply stores one custom recipe across restarts and selects it. Cancel/Back
returns to the preceding look without saving the draft. Reset restores
neutral defaults within the editor (Apply to commit). Reopen Custom recipe
to edit it again; selecting any of the eleven existing presets leaves the
saved custom recipe intact. Multiple named slots/import/export are planned
for a later version.

## Implementation

FilmRecipe and FilmLook hold validated immutable state; FilmCapabilities
resolves supported ISP controls. CameraController snapshots the full look
on shutter, and rejects frames produced for a different recipe. Color-only
slider changes do not write HAL parameters; selecting a different actual
Kelvin uses the existing capability-gated Camera1 path. NativeFilm passes
the eight bounded grading controls to gccore, using the same fixed-point
transform in preview and JPEG scanlines. JPEGs from custom monochrome bases
retain the optimized single-component encoding. XMP includes the recipe
encoding, effective WB and rendering status. DNG pixels remain ungraded.
The original software and hardware preset paths are retained.

## Validation

Host C++ regression with vendored libjpeg-turbo: passed; covers bounded
settings, deterministic grain, neutral/monochrome output, saturation and
shadow/highlight adjustments, 4608x3456 color and grayscale JPEGs, and bad
input rejection. Kotlin FilmSimulationTest: 9 tests passed, including
serialization, HAL Kelvin capability checks and capture snapshots. XML
resource parsing and git diff --check passed. Full Android SDK/NDK build,
editor usability, and performance on the GC2 have not yet been verified.

Install in the existing Windows checkout:

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

## GC200 test checklist

Use RAW off initially. Clear logcat before testing.

1. Select Custom recipe, base Classic B&W, increase contrast and grain,
   Apply, then capture three full-size JPEGs. They must remain monochrome
   and the preview must not flash color during capture.
2. Choose a color base, change warmth and Kelvin (Q-menu WB Auto), compare
   a saved JPEG with a neutral recipe. Verify the Q-menu displays the
   recipe Kelvin, and an explicit daylight choice overrides it.
3. Cancel a draft, change to Standard, reopen Custom, restart the app.
   Previously applied custom values should be retained.
4. Reset then Apply; check neutral color and normal zoom/focus. Test
   the existing Classic B&W preset again (v1.2.1 performance baseline).
5. Report any preview stutter, render failure, or unwanted color flash.

```powershell
adb logcat -d -s GcFilm GcCamera AndroidRuntime
```

Custom color and grain use extra CPU; the GC2 preview and JPEG timings may
be slower than fixed profiles. A matching look does not imply pixel-exact
preview vs JPEG; the ISP has different preview/still processing and
the preview is lower resolution. If rendering fails, the original JPEG
is saved and the existing warning is shown rather than losing a shot.
