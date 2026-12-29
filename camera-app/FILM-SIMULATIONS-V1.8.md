# GC Camera Films v1.8 — film proof and browse

Version code 11 / `0.1.0-films-v1.8`. App-only.

- Stocks: Find searches brand/name/stock key (case-insensitive, multiple
  words); it starts across all stocks. Category menu also has Favorites
  and Recently loaded. Tap the star next to a loaded stock to toggle.
  Favorites, last 12 unique loaded stocks and pinned A are persisted
  independently of the 40-slot personal recipe library.
- Info opens a stock detail / A/B proof screen. Both images are graded
  from exactly the same 320x240 camera preview frame, not stock photos.
  A defaults to a neutral software grade; B is the loaded stock.
  Pin A sets the current stock as reference for later comparisons.
  Reset A restores neutral. Resample takes another single proof;
  Customize opens a copy in the existing editor; Roll goes back.
- The stock box speed and all recipe controls are listed. These are
  GC2 artistic preview approximations, not calibrated emulsion scans.
  Both proofs share the current ISP exposure/WB; they compare software
  grade only. No proof frame is written to disk.
- Proofs are on-demand, with at most two new 320x240 pixel arrays for
  the request. The request waits for the expected applied stock identity,
  times out at 2.5 seconds, and is canceled on dismissal or pause.
  No per-frame thumbnail generation, new thread, network or image
  asset. Existing continuous preview and JPEG render stay unchanged.
- No firmware or HAL changes.

## Verify on GC2

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

1. Find "portra 400", mark a favorite, load several other stocks,
   and verify Favorites and Recently loaded. Restart and verify persistence.
2. Select Gold 200, tap Info: neutral A and Gold B should show the same
   scene. Pin as A; return to Roll, load Velvia 50, open Info. Confirm
   A is Gold and B is Velvia. Reset A and Resample. Try B&W.
3. Open Info and back out quickly, then take a JPEG. Compare preview
   and saved look. No proof image should appear in the gallery.
4. Try search with the landscape soft keyboard, orientation, low light,
   rapid Resample, back/home/pause and camera shutter/zoom keys.
5. Check `adb logcat -d -s GcFilm GcCamera AndroidRuntime` for regressions.

Static XML/token and Git whitespace checks were run, along with the
portable native film-core checks. New Kotlin browse tests are included
but cannot run here: the host has no Android SDK or Kotlin compiler.
Device APK build and actual UI/preview proof remain to be verified.
