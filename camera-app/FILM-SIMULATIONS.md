# GC Camera Films v1 — EK-GC200 trial

This is an app-only experiment based on GalaxyCameraRevived commit
`1424aa396eedc318fb34b7c311f6ba7bcf98d04b`. No ROM, kernel, HAL or firmware
modification is included.

## Profiles

All are original starting points, not measured reproductions of film stocks.
The values below are M9MO ISP levels (-2 through +2); Kelvin is a fixed
white-balance temperature, not a relative tint adjustment.

| Profile | Style | Sharpness | Contrast | Saturation | WB when Auto selected |
|---|---|---:|---:|---:|---|
| Standard | Neutral/reset | 0 | 0 | 0 | Auto |
| Soft Portrait | Everyday color negative | -2 | -1 | -1 | Auto |
| Golden Memory | Warm vintage | -1 | 0 | +1 | 6500 K |
| Documentary | Muted street | -1 | +1 | -2 | Auto |
| Vivid Slide | Bold color | 0 | +2 | +2 | Auto |
| Cinema Night | Cool cinematic | -1 | +1 | -1 | 4300 K |
| Silver Fade | Faded muted color | -2 | -2 | -2 | Auto |

Open Fn > Image > Film simulation and pick a recipe. The app saves the
selection and sends only advertised values to the Camera1 HAL. A manual
white-balance selection overrides a recipe's fixed Kelvin. Choose Standard
to reset the supported image controls. The installed HAL may not expose all
these controls; unsupported profiles are hidden.

The ISP path is intended to apply the same settings to preview and JPEG,
with negligible additional app-side processing and no JPEG decode/re-encode.
Actual live preview behavior and matching still output must be verified on
the GC200. XMP stores the accepted Camera1 parameter request (not ISP
readback); a HAL can silently ignore a control. Capture-time settings are
snapshotted before the shutter operation. RAW, if explicitly enabled, is
not processed by this feature. For testing, keep RAW disabled.

Silver Fade is **not black-and-white**. True monochrome, grain, selective
color shifts, film tone curves, live 3D LUTs and adjustable recipes require
a subsequent renderer or more verified ISP support. None are claimed here.

## Build the side-by-side trial (Windows)

Open the `camera-app` folder (not the repository root) in Android Studio.
Use a JDK supported by the upstream Android Gradle plugin, and install the
SDK/API 37, NDK 30.0.16248370 and CMake 4.1.2 specified by upstream.
The existing Gradle wrapper requests 9.8.1 and AGP is 9.4.1. If the required
versions cannot be resolved, report that build error before changing the
upstream build configuration.

From PowerShell in camera-app:

```powershell
.\gradlew.bat :app:testFilmTrialUnitTest :app:assembleFilmTrial
Get-ChildItem app\build\outputs\apk\filmTrial\*.apk
```

The trial is signed with the local debug key, has package ID
`com.simoneluconi.gccamera.films`, label GC Camera Films, and separate preferences
and default photo folder (DCIM/GC200_FILM on the GC200). It will not replace the
existing app. Use the actual APK filename printed by the build:

```powershell
adb devices
adb push app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell am start -n com.simoneluconi.gccamera.films/com.simoneluconi.gccamera.ui.ViewfinderActivity
```

If the APK name differs, substitute it. Close the original camera app first;
grant the trial its requested camera permissions. No flashing or root needed
for an ordinary sideload on the supported ROM. The trial retains upstream's
Android 14 minimum SDK and armeabi-v7a target.

## Device acceptance tests

1. Check the current firmware build and camera app version; select RAW off.
2. Select Standard; photograph a color chart or daylight scene with fixed
   exposure/ISO, focal length, focus and lighting.
3. Cycle all displayed recipes. Observe the live view during selection,
   capture a JPEG per recipe, and compare with the Standard JPEG. Record
   which controls are visible in preview versus stills. Keep WB set to
   Auto when testing the warm/cool recipes.
4. Return to Standard and compare a new JPEG with the initial shot. Try
   explicit daylight WB to confirm it overrides recipe Kelvin.
5. Close/reopen the trial and confirm selection persists. Test 20-30
   consecutive single JPEGs, then zoom, touch focus, self timer and existing
   bracketing. Confirm photos remain accessible and metadata is correct.
6. If any capture or settings error occurs, preserve logcat:
   `adb logcat -d -v threadtime > gc2-films-log.txt`.
   No RAW changes are part of this trial.

## Validation status

Five standalone JUnit tests cover IDs, advertised parameter values, neutral
reset, WB priority, old/incomplete HAL handling and capture snapshot.
They passed when compiled with Kotlin 2.2.0 in isolation. The complete Android
app has not been compiled or tested on a GC200: Android SDK/NDK were absent
and the Gradle wrapper could not download in the development environment.
Do not treat this source snapshot as a verified APK.

## Next engineering milestone

First confirm the ISP controls appear both in preview and JPEG. Then
calibrate recipes on the actual GC200. For advanced film looks implement a
GPU preview pipeline and matching full-resolution JPEG processor, potentially
using tiled processing to bound memory; measure preview frame rate, shutter
latency, heat and output consistency before enabling by default.
