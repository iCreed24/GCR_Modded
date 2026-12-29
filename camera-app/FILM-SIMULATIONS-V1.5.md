# GC Camera Films v1.5 — viewfinder refresh and film recipe library

Version `0.1.0-films-v1.5` (version code 7). This is an app-only update:
no firmware, camera HAL, native JPEG renderer, preview resolution, or
capture algorithm changes.

## What's new

- Charcoal surfaces, warm amber selection accents, and a matching warm
  light theme; dark is the default if no explicit theme choice exists.
- Larger centered exposure readouts on the shooting panel, a refined
  exposure-mode selector, and a dedicated Film chip that shows the
  selected recipe name. Existing physical keys and viewfinder geometry
  are unchanged.
- Tap Film for a two-column library: saved recipes on the left, built-in
  looks on the right. Tap a recipe/stock look to apply it. Favorites sort
  first. Tap the three-dot button to edit, rename, duplicate, favorite,
  share, export, or delete. Deletion requires confirmation.
- New recipe opens the live editor and accepts a name. Save & apply
  commits the named recipe; Cancel restores the previous look. Reset
  resets controls, not the name.
- Up to 40 saved recipes with unique names (1–40 characters). The old
  v1.3–v1.4.1 custom slot migrates to My recipe (localized), preserving
  its settings and the previously active built-in/custom selection.
  Existing recipes and selection survive restart. The JPEG's XMP
  contains both the grade settings and recipe name at shutter time.
- Export/import a single recipe using Android's document picker. Share
  sends JSON text via the Android share sheet, no network permission or
  cloud service needed. Duplicate imported names get a unique suffix.
  Imported settings are validated; unsupported recipe Kelvin is stored
  but not sent to the HAL. Explicit Q-menu WB still wins.

Example exchange file (schema 1):

```json
{
  "schema": 1,
  "name": "Golden street",
  "recipe": {
    "base": 3, "contrast": 1, "saturation": -1, "warmth": 2,
    "tint": 0, "shadows": 1, "highlights": -2, "grain": 2,
    "kelvin": 6000
  }
}
```

Base IDs: 0 Standard, 1 Classic B&W, 2 Contrast B&W, 3 Pastel
Negative, 4 Cinema Soft. Signed controls -4..4; grain 0..4; Kelvin
0 (follow camera) or 3000..10000 (capability-gated). Import rejects
bad names/types/out-of-range controls and documents over 16 KiB.

## Verification and device test

Resource XML, resource IDs and Git whitespace checks passed. New
RecipeLibraryTest covers independent named settings, rename, duplicate
name rules, favorites, deletion, limits and immutable capture metadata.
This environment does not have the Android SDK/Kotlin compiler after
restart, so the new Kotlin tests and full app build have **not** run.
Physical device UI layout and file picker compatibility remain to be
tested. v1.4.1's native image processing is unchanged.

```powershell
git pull --ff-only
.\gradlew.bat :app:assembleFilmTrial
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell dumpsys package com.simoneluconi.gccamera.films | Select-String "versionName"
```

1. Verify the original custom values in My recipe and captured JPEG.
2. Create two named recipes, edit one, cancel a second draft, favorite
   and duplicate; restart the camera and inspect the library.
3. Export JSON, import the same file; the new copy should get a unique
   name and retain exact settings. Try an invalid/out-of-range JSON.
4. Delete a duplicate, check confirmation, and verify the active film.
5. Test shutter/zoom, orientation changes, Q menu, settings theme,
   full-resolution JPEG, grain, capture hold and thumbnail.
6. Provide screenshots of the new viewfinder, library and editor for
   on-device spacing refinements.

Optional host unit tests on a working Android build installation:
```powershell
.\gradlew.bat :app:testFilmTrialUnitTest
```
