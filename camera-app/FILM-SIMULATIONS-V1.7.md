# GC Camera Films v1.7 — SLR polish and 79-stock catalog

Version code 10 / `0.1.0-films-v1.7`. App-only.

## Film roll

In the right-hand film roll drawer, choose **Stocks**. The group selector
filters Color negative (30), Slide (17), B&W (22), Cinema (7), or
Cross-process (3), or All stocks (79). Tap any frame for live preview
and final JPEG. Box ISO is stock metadata, not camera exposure ISO.
Long-press a stock or tap + next to the loaded name to customize a copy.
Saved copies use normal recipe slots; the stock catalog itself does not.
Stock selection is persisted by a stable stock ID and named in JPEG XMP.
Existing Looks and Recipes are retained (11 original built-in looks,
up to 40 personal recipes).

Catalog coverage is checked against the names/keys in M-Film for Canon:
- https://github.com/HNGSeries/mfilm-canon-film-simulation/blob/main/ml-dev/films/films.py
- https://github.com/HNGSeries/mfilm-canon-film-simulation/blob/main/ml-dev/films/filmluts.py
- https://github.com/HNGSeries/mfilm-canon-film-simulation/blob/main/ml-dev/films/spektra.py

All 79 stock IDs match the upstream catalog at the time of this update.
These are **original artistic GC2 RGB approximations** using the same
fast native recipe engine already in GC Camera. They do not import
M-Film's LUTs, spectral models, RAW exposure, channel mixing, or halation
algorithms. Infrared entries are ordinary visible-light B&W impressions,
not real IR. The actual stock color, grain scale, shadows and highlights
need calibration against paired photographs. No affiliation with film
manufacturers is implied. No new third-party LUT or artwork is included.

## UI polish

- Warmer amber negative rails, selected-frame dot and fine film borders.
- Machined wheel bevels, rotating knurl, pointer, amber LCD digits and
  system-respecting haptic feedback per adjustment gesture.
- Selected exposure row uses amber digits. Finer, lower-opacity grid
  guides; focus confirmation, framing and level remain unchanged.
- The UI retains the right-hand console, original 4:3 preview geometry,
  manual wheel, direct row swipes, EV meter, shutter and optical zoom.

## Verification

Checked every stock key against the reference catalog; 79/79, no extras.
Static recipe validation found 79 distinct legal tuples. Native C++ host
preview rendered all 79 with distinct output on a synthetic color frame;
every mono stock was neutral B&W. Existing portable film-core checks
(including randomized fast/reference parity) passed. Added Kotlin unit
tests for catalog IDs, groups, copies and renderer identity. Android SDK
and Kotlin compiler are unavailable on this host, so Android compilation,
Kotlin tests and physical camera tests have not been run. No firmware or
HAL changes; native algorithm unchanged and no new LUT assets.

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

Suggested calibration: shoot the same daylight scene with Portra 400,
Gold 200, Ektar 100, Velvia 50, Tri-X 400 and CineStill 800T;
verify preview vs JPEG, restart persistence and custom copy. Also test
wheel, category filtering, low-light grain, preview performance and the
saved recipe editor. Use logcat -d -s GcFilm GcCamera AndroidRuntime.
