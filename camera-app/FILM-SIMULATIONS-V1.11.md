# GC Camera Films v1.11 — 59 LUT stocks and preview diagnostics

App-only release, versionCode 15 / 0.1.0-films-v1.11. EK-GC200 test
target. No firmware, HAL, kernel, RAW, JPEG resolution or quality changes.

## Film catalog

All 59 compatible G'MIC finished-photo tables referenced by M-Film's
filmluts.py are now included. 53 new LUTs join the six in v1.10.
The 79 catalog stock IDs and names remain unchanged. 59 are LUT-based,
20 keep their previous GC recipes, and the legacy GC Originals are
unchanged. Existing favorites, recent stocks and personal recipes
survive. Recipe base IDs 5–10 and their data are byte-identical to v1.10;
new bases append at 11–63. Exported recipes with new IDs require v1.11
or later; keep a recipe backup before downgrading.

The new LUTs include Portra 160NC/VC and 400NC/VC/UC, several Fuji Pro
and Superia negatives, Agfa Vista and Ultra, Provia/Astia/Sensia,
Kodachrome 25/200, Ektachrome E100GX/E100VS, other slides/cross-process
looks, and more monochrome stocks (Ilford Delta, FP4, Pan F, XP2,
Agfa APX, Rollei and others). Stock cards show LUT; Info and A/B proof
work on any stock. All 59 bases can be customized and saved as Recipes.

These are licensed visual approximations for finished photos, not
measured film response. The current M-Film project uses alternative
spectral-model tables for six of these names (Portra 160/800, Pro 400H,
Velvia 100, Provia 100F and Kodachrome 64); our G'MIC versions are not
exact matches to those. The remaining 20 GC catalog stocks need separate
spectral/other film-model work. See assets/film_luts/NOTICE.txt and
tools/film_luts.tsv for attribution, exact pinned source paths and SHA-256.

## Implementation

- tools/film_luts.tsv is the append-only stable-ID manifest.
  tools/pack_film_luts.py validates the original SHA-256, 13³ RGB
  geometry/range and grayscale equality before quantizing and generating
  chunk assets plus Kotlin/native catalog metadata. It accepts a local
  checkout of the pinned source and --check for reproducibility.
- app/src/main/assets/film_luts/stocks*.b64: 388,869 decoded bytes
  (59 x 6,591). First six are preserved in stocks.b64. GcApp verifies
  full ordered asset length/digest at startup; gccore also validates
  mono rows before publishing immutable native packed tables.
- No extra per-pixel work from catalog expansion. Native data is bounded
  to about 1.5 MiB (raw+packed), prepared once. Only the selected LUT
  is used in grading. Same NEON, grayscale and neutral recipe paths.

## Preview scheduling

The v1.10.1 GC2 logs confirmed the color grade fell from ~4 s to ~2 s,
but preview still hovered around 8 FPS. The idle LUT callback rearm now
uses a 25 ms callback budget (was 40 ms), with at least 4 ms yield (was
8 ms). Hardware-only, legacy software and save throttles are unchanged.
One NV21 callback buffer and one pending UI bitmap remain; rearm is
scheduled only after native reading finishes. Adaptive preview unchanged.

New rolling two-second diagnostics in CameraController / FilmPreviewMetrics:
- frames/windowMs, callbacks, avgCallbackGapMs: rendered/callback cadence.
- avgRenderMs, avgCallbackWorkMs, avgAnalysisMs: camera-thread workload.
- avgRearmMs, avgHandlerLateMs: actual post-processing rearm delay and
  excess handler scheduling latency over configured delay.
- avgBufferWaitMs: time from queueing the callback buffer until receiving
  its callback; includes HAL delivery and camera-handler scheduling, not
  an isolated sensor measurement.
- uiSkipped: callbacks skipped because the previous bitmap was pending.
  uiSamples, avgUiQueueMs, avgUiWorkMs: UI callback queue and work timing,
  not a guarantee of actual display refresh.
- avgPollMs/maxPollMs: existing status-poll cost (no extra HAL queries).
  liveTv/liveIso: most recent reported preview exposure, not still shutter.
- invalid: invalid input/render failures; -1 averages mean no samples.

Metrics reset on look/resolution/save transitions. No per-frame log
spam. UI timing uses a single latest sample, so rare overlaps may omit
one UI sample. Android device scheduling requires real-world measurement.

## Verification

All 59 source hashes matched the pinned M-Film manifest; data SHA-256
and Kotlin/native generated metadata cross-checked. First six table
bytes unchanged. Host regression: exhaustive original six lookup parity,
dense-grid interpolation parity and edited/neutral/grain recipe tests
for all 59, mono table rejection, preview routes, 59 small JPEG outputs
and nine 4608x3456 JPEGs with correct component counts. Native tests
passed using host libjpeg.so.62; the 32-bit scalar path was checked
separately. Kotlin tests are added for catalog/base stability, metrics
and pacing but cannot run without an Android SDK/Kotlin compiler here.
Android build, device visuals and new preview cadence are still pending.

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

Open GC Camera Films with RAW off. Verify startup lutCount=59 and
lutKernel=neon16. Test Velvia 100 and Kodachrome 64 in a bright scene;
leave each in live preview for 15 seconds and take two shots. Repeat in
a dimmer scene. Try Portra 400VC, Pro 400H, Provia 100F and Delta 400,
including copying a LUT to a custom Recipe and restarting. Confirm
the JPEG and selected look, not merely preview. Existing favorite/recipe
behavior should be unchanged. Compare an original non-LUT film.

```powershell
& $adb logcat -d -s GcFilm | Select-String "stockLutsReady|previewQuality|preview frames=|JPEG style=|save name="
```
