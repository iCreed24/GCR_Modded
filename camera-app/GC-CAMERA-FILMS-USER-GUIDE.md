# GC Camera Films — EK-GC200 daily-use guide

GC Camera Films is an independent film-oriented fork of the GalaxyCameraRevived camera app. It runs alongside the original app on the supported LineageOS 21 GC2 firmware; it is an app, not a replacement ROM. The original physical shutter, half-press autofocus, optical zoom and PASM controls remain. The 79 stock/base rendering routes are artistic simulations, not measured emulsion or sensor calibration.

## Install or update a local build

Use the project-tested Android Studio setup and the same Windows user/debug signing key used for the existing filmTrial APK. Open the Android Studio project at `camera-app`; configure the SDK if prompted. The pinned source toolchain is AGP 9.4.1, Gradle wrapper 9.8.1, compile SDK 37, NDK 30.0.16248370, CMake 4.1.2, Java source/target 17, armeabi-v7a, Android API 34 minimum. These version pins do not establish byte-for-byte reproducibility. Use the JDK supported by the installed Android Studio/Gradle setup; no new JDK upgrade is needed if alpha15 compiles.

From PowerShell in `camera-app`:
```powershell
git pull --ff-only
.\tools\gc2-build.ps1
.\tools\gc2-build.ps1 -Install
```
The first invocation builds only and prints the APK location and SHA-256; the second builds and installs. Normally use just the second when ready. Before installing, finish any capture, development, export or restore, back up important finished rolls and leave the camera app. Installing an update can stop its process. If PowerShell disallows local scripts, inspect the script first and use `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\tools\gc2-build.ps1 -Install` for that process only. The helper resolves ADB from the SDK environment or standard Android Studio path, requires one authorized EK-GC200/sf2wifi (or explicit `-Serial`), and uses push then `pm install -r`. Use `-Adb 'C:\actual\platform-tools\adb.exe'` for a nonstandard path. It refuses unknown devices. Do not uninstall or clear data to solve installation failure.

Package: `com.simoneluconi.gccamera.films`; artifact: `app/build/outputs/apk/filmTrial/app-filmTrial.apk`. It uses local debug signing for personal testing. Keep the known-good APK and debug keystore in private storage; do not commit the key. Different signing keys cannot update this installation normally. Old APKs are useful for reference but Android normally refuses downgrades; a safe rollback needs compatible source rebuilt with a higher versionCode and the same key, not a forced downgrade or data reset.

## Shoot digitally

Open GC Camera Films, tap the right-side film cartridge to choose a stock, or load a saved custom recipe. Preview and final JPEG apply the selected grade. Without an active roll the app behaves as an ordinary digital camera: the graded JPEG goes to the selected DCIM folder and can be reviewed immediately. RAW off is recommended on GC2; RAW is not required to get film effects.

## Shoot a film roll

1. Choose the film stock/recipe, open **Rolls** from the film shelf, then **Load 36-exposure film**.
2. Name the roll if desired. Select optional **Manual advance** and **Date imprint** before loading. The stock/recipe is locked for the roll; exposure, focus and optical zoom remain adjustable. No photo review until development.
3. Take photos using the physical shutter. Only successfully committed negatives count. A negative is a retained ISP JPEG, not RAW. With manual advance enabled, slide the right-hand **WIND** control right and release after completing the stroke, then shoot again.
4. At 36 exposures the roll is finished automatically. To finish earlier, open the loaded roll and confirm **Finish roll**. The unused exposures are closed. No artificial wait or automatic development is imposed.
5. In **Film lab / archive**, select the finished roll, then **Develop**. Development processes one photo at a time. The app requests camera release while developing and reopens when the lab finishes or pauses. Tap the film control during development to request **Pause after frame**; return to the roll and develop again to resume. Battery and thermal safeguards are best effort: device thermal HAL may be unavailable. Do not leave the camera running hot or deliberately drain it.

## Archive, backup and storage

- Finished, fully developed rolls support a filmstrip, full-screen image review and a contact sheet. Developed JPEGs are saved in normal MediaStore; original negatives remain in app-specific storage on the selected volume.
- Use **Back up roll ZIP** for each finished roll before replacing a card, resetting the app or changing software. Store the resulting ZIP separately/off-camera and verify its contents. Backup of an active roll is not implemented; finish it first if necessary. The in-app backup/restore is not a replacement for an independently verified backup.
- Use roll file/storage checks if a save is interrupted. Recover pending negatives on the original mounted volume. Do not remove the original storage while saving or developing.
- **Delete retained negatives** is optional and permanent. Only do this after independently confirming finished JPEGs and backup. The app preserves developed JPEGs and roll metadata. Uninstall, clear data and storage failure can destroy app-specific negatives regardless of development state.
- Android automatic backup is disabled. Keep recipes exported separately if important. Avoid sharing unreviewed diagnostic logs or original JPEGs containing optional location metadata.

## What has been verified

Alpha14 UI was approved by the GC2 owner. Alpha15 device evidence showed five ordinary JPEGs, five retained negatives, and all five developed JPEGs committed; camera disconnect/reconnect and preview restart observed. Development averaged 4.08 s/frame in that session, not a guarantee. The release candidate preserves alpha15 application behavior. A complete 36-frame test, interrupted/retried development, long-session battery/memory comparisons and backup/restore remain open. Thermal service returned 0 but HAL was not ready; thermal status cannot establish safe operating temperature. No firmware flash, ROM integration, security certification or public distribution implied.

For diagnostics run `.\tools\gc2-stability-snapshot.ps1 -Phase after_test` and review the output before sharing. See [alpha15 checklist](FILM-SIMULATIONS-V1.16-ALPHA15.md), [attribution and release inventory](GC-CAMERA-FILMS-RELEASE-INVENTORY.md), and [calibration sample guide](GC2-COLOR-CALIBRATION-SAMPLES.md).
