# GC Camera Films v1.6 — negative roll and exposure console

App-only release (version code 9 / 0.1.0-films-v1.6).

- The Film Roll control moves from the live image to the shooting panel.
  It displays the loaded film/recipe and perforated film edges.
- Film browsing is now a vertical negative strip on the panel side.
  Swipe the strip, tap a labelled frame to immediately apply the look,
  and tap Done or outside to return to the unchanged 4:3 viewfinder.
  The remaining viewfinder stays visible, with no dimming. The colored
  labels identify looks, not actual graded thumbnail images.
- Looks and Recipes, New, Import, favorites, and recipe management remain.
  Long-press a saved frame (or choose its three-dot menu after loading)
  to edit, rename, duplicate, export, share, favorite or delete.
- A compact exposure register replaces the three large value buttons.
  Tap an adjustable row to target the common thumb wheel, then rotate
  clockwise/anticlockwise or tap its right/left arrow. Direct horizontal
  swipes on a manual row also step it. On mode changes the wheel defaults
  to shutter, aperture or ISO in that order, according to availability.
  In Auto the wheel is inactive. EV still uses the existing sliding meter.
- Orientation retains the panel placement logic; the roll drawer opens
  on the panel's current side. The wheel/readouts rotate their text.
- Camera HAL, firmware, RAW, recipe persistence, native JPEG/preview
  processing and capture algorithms are untouched.

## Verify on-device

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

- Auto: wheel is inactive; live shutter, aperture, ISO and EV remain
  legible. Test P/A/S/M, row selection, wheel in both directions and
  direct row swipes; test EV in P/A/S. Verify physical zoom/shutter.
- Scroll the negatives, apply B&W and color while shelf remains open,
  close it, and capture JPEGs. Check stored recipes and long press.
- Check portrait rotation and light theme as well as the ordinary
  landscape layout; verify the drawer fits and the film label is legible.
- Confirm no unexpected preview or capture performance changes.

The host has no Android SDK or Kotlin compiler. Static XML/reference
checks and Git whitespace validation are the only checks run here.
The on-device build, rendering, gestures, and layout need testing.
