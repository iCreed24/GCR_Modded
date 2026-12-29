# GC Camera Films v1.5.1 — retro film shelf

App-only update, version code 8 / `0.1.0-films-v1.5.1`.

- Original color-coded film canister shelf, inspired by the interaction
  in M-Film for Canon, not its artwork or firmware. Tap the Film chip
  and swipe across the canisters. Looks and Recipes switch between
  available built-ins and saved recipes. Tap a canister to apply its
  grade immediately; the selected canister displays an extended leader.
  Tap Done or outside to dismiss. The upper live view remains visible
  without dimming; the dialog blocks shutter/zoom keys during selection.
- Favorite recipes still sort first and show a star. Tap a saved recipe
  and the three-dot button (or long-press its canister) to manage it.
  New and Import remain at the top.
- Canister colors are visual identifiers, not photographic samples.
- Retained right-hand controls, with engraved uppercase labels,
  monospaced exposure values, grip markings on manual rows, a mode
  index, square-edged controls and warmer graphite surfaces.
- No new background threads, sensor/HAL changes, or changes to the
  film renderer, grain, JPEG encoding, RAW, or preview resolution.
  Existing recipe persistence, names, and selection are unchanged.

## Test on GC2

From the existing camera-app directory:

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

1. Open the shelf; confirm it sits at the bottom-left and leaves the
   right-hand panel and upper live view visible. Check navigation bars.
2. Swipe across looks, choose Classic B&W and then a color look. Check
   that active canister, Film chip and upper preview update without
   dismissing, and JPEG after Done matches the selection.
3. Switch to Recipes; verify existing favorites, manage/edit, new and
   import. Also verify selection after restarting.
4. Test manual mode taps/drags, EV, rotation, Fn, settings, shutter,
   and zoom after closing the shelf. Ensure camera keys do not capture
   while the dialog is open.
5. Check the screen at default and light-theme settings.

Static XML and Git whitespace checks pass; this workspace lacks the
Android SDK and Kotlin compiler so no APK build or device UI test
was run here. Validate the exact on-device shelf height and alignment.
