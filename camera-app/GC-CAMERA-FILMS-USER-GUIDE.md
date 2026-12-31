# GC Camera Films — EK-GC200 daily-use guide

GC Camera Films is an independent film-oriented fork of the GalaxyCameraRevived camera app. It runs alongside the original app on the supported LineageOS 21 GC2 firmware; it is an app, not a replacement ROM. The original physical shutter, half-press autofocus, optical zoom and PASM controls remain. The 79 original stocks, 14 GC Print variants, three GC Daylight variants and four GC Select variants are artistic simulations, not measured emulsion or sensor calibration.

## Identify your build

**v1.22-alpha2 · code 47** reserves space for the QR code and draws it directly. Tap **QR / URL** to show the full private link for manual entry in Safari. Keep this address and the QR code private. The GcSend log shows startup and draw status without the session link.

**v1.22-alpha1 · code 46** adds Send to phone inside developed rolls. Update the Films APK in place. No firmware, Gallery update or database migration is required. The app now requests network access for a temporary Wi-Fi listener.

**v1.21-alpha2 · code 45** changes the viewer and sheet decoder for a reported blank 12-frame roll. It uses Android's image decoder, with independent streams for the fallback. A changed MediaStore ID can be looked up again for preview using exact filename and embedded frame and roll identity. This lookup does not change the saved link used by backup and deletion. Keep all originals. This update has no database migration from codes 43–44.

### Check a blank strip

Reopen the existing roll from **Film lab / archive → Browse filmstrip**. Try frames 1 and 12, switch from Developed to Original, and try Contact sheet. No new roll or second development is needed. If the image fails, tap Retry. Afterward run these commands from camera-app in PowerShell. The filter keeps only viewer diagnostics.

```powershell
. .\tools\gc2-device.ps1
& (Resolve-Gc2Adb) logcat -d -s GcRoll | Select-String 'preview ' | Select-Object -Last 20
```

### Transfer to iPhone

For a roll, join the same private Wi-Fi on both devices. Guest networks may isolate devices.

1. In **GC Camera Films → Film lab / archive**, open a fully developed roll and tap **Send to phone**. The original developed files must still be available and verifiable. A preview recovered after a card rescan may still fail this check.
2. Scan the QR with the iPhone Camera and open Safari. Keep the QR private. It grants access to this roll for up to 15 minutes. The camera uses a self-signed certificate. Check that the address and port match the camera. Close the page if unsure or on an untrusted network.
3. Leave all frames checked or deselect individual numbers. Tap **Download selected JPEGs · ZIP**. The camera streams the developed JPEGs unchanged, including any GPS metadata. No private negatives or backup database are included.
4. Keep the transfer panel open until Safari finishes. Closing it, leaving the app or reaching 15 minutes stops the server and can interrupt the download. If interrupted, reopen Send, rescan and retry. Downloads do not resume.
5. In **Files → Downloads**, tap the ZIP. Open the extracted folder, choose **Select → Select All → Share → Save Images**. Check the count and open a photo before removing any copies. Tap **Stop transfer** on the camera.

For standalone photos, use **GC Gallery → Wi-Fi transfer** on a trusted network. Set a password before Start. On the iPhone join the same Wi-Fi or use the camera's own hotspot, then enter the exact displayed HTTPS address in Safari. The host uses a self-signed certificate. Verify the camera address and network. Download one JPEG first, then use Files → Downloads → Share → Save Image to add it to Photos. Stop the transfer afterward. iPhone does not list Bluetooth Object Push among its [supported profiles](https://support.apple.com/en-us/102842).

### Earlier builds

[Refined camera back](FILM-SIMULATIONS-V1.21-ALPHA1.md) combines v1.20 reliability work and v1.21 interface updates. Look for code 44. Controls stay on the right when the camera turns. Photos still use the shutter orientation. Tap any frame on a developed contact sheet to open it in the filmstrip. No additional schema migration is needed from code 43.

[Darkroom](FILM-SIMULATIONS-V1.19-ALPHA1.md) combines v1.18 roll handling and v1.19 printing. Look for code 43. This upgrade migrates the roll database to schema 3. Keep off-camera backups and avoid downgrading.

[GC Select](FILM-SIMULATIONS-V1.17-ALPHA2.md) combines new color response and texture in four optional stocks. Check for `0.1.0-films-v1.17-alpha2`, code `42`. Search **GC Select** and open **Info** to compare. Use this version or newer for Select roll backups.

[GC Daylight](FILM-SIMULATIONS-V1.17-ALPHA1.md) adds three optional grades. Search **GC Daylight** on the stock shelf. Prior versions lack these three grades.

[RC5](FILM-SIMULATIONS-V1.16-RC5.md) adds optional fine focus, economy preview and quick second shot. The cartridge shows the next exposure and remaining frames.

[RC4](FILM-SIMULATIONS-V1.16-RC4.md) requests 480×360 film preview during physical half-press, including focus lock.

[RC3](FILM-SIMULATIONS-V1.16-RC3.md) adds 14 optional GC Print variants. All 79 original tables retain their original IDs and bytes.

With no roll loaded, open **Stocks → Find** and search **Gold 200**. Select **Kodak Gold 200 GC Print → Info**. The original appears as A and the trial as B unless you have another stock pinned. To clear a pin, choose **Reset A** and reopen Info. **Resample** refreshes the pair. Selecting a stock changes the active digital look. Select the original again to switch back.

## Build or update on Windows

Open `camera-app` in Android Studio. Keep the working JDK and original debug signing key for updates. Java source and target are 17. See the [release inventory](GC-CAMERA-FILMS-RELEASE-INVENTORY.md) for SDK, Gradle, CMake and NDK versions. The build uses 32-bit ARM and requires API 34 or later. The device evidence covers the EK-GC200 on GalaxyCameraRevived LineageOS 21. The commands below assume a Git checkout of the fork.

**Before updating**, finish any capture, development, backup or restore and close the app. Save important finished rolls off-camera. Updating can stop the app. Keep the same Windows account and keystore. Uninstalling or clearing data can erase private negatives.

From PowerShell in `camera-app`, check the branch and any local changes.

```powershell
git branch --show-current
git status --short
```

Expect `gc2/film-simulations`. If the branch differs or you have edits, review them first. On a clean tracking branch, run `git pull --ff-only`. If it fails, stop and resolve the Git error. Then choose one command.

| Goal | PowerShell |
|---|---|
| Run unit tests and build before installing | `.\tools\gc2-build.ps1 -Verify -Install` |
| Check an already running RC5, Daylight, Select, Darkroom or Refined session | [Field check](FILM-SIMULATIONS-V1.16-RC5.md#guided-session) · `.\tools\gc2-field-check.ps1` |
| Build only | `.\tools\gc2-build.ps1` |
| Build and update the connected GC2 | `.\tools\gc2-build.ps1 -Install` |
| Target one authorized camera among several | `.\tools\gc2-build.ps1 -Install -Serial 'YOUR_SERIAL'` |

With `-Verify`, the helper runs `:app:test` for shared local tests and checks for passing `FinderWorkTest` and `FilmSaveQueueTest` XML reports, including cached results. The APK still comes from `:app:assembleFilmTrial`. Run `.\gradlew.bat :app:tasks --all` to see which tasks your Android plugin provides.

The [helper](tools/gc2-build.ps1) builds `:app:assembleFilmTrial`, prints the APK path and SHA-256, and installs only with `-Install`. It checks model, device and API level before using ADB push and `pm install -r`. It prints the installed version after success. Look for code 45 and the v1.21-alpha2 suffix. The package is `com.simoneluconi.gccamera.films`. The APK is `app/build/outputs/apk/filmTrial/app-filmTrial.apk`.

### Troubleshooting

| Symptom | Action |
|---|---|
| SDK location missing | Open the project in Android Studio and configure its SDK. Alternatively set `$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"` for this PowerShell session if the SDK is there. The helper also accepts `ANDROID_SDK_ROOT` or `camera-app/local.properties` with `sdk.dir`. Keep machine-specific paths out of Git. |
| PowerShell blocks the helper | Review the script and follow local execution policy. To build without it, run `.\gradlew.bat :app:assembleFilmTrial`. |
| ADB missing from PATH | The helper checks common SDK paths. To specify a different executable, append `-Adb 'D:\Android\Sdk\platform-tools\adb.exe'` using your actual path. This option locates ADB only. |
| Unauthorized or wrong camera | Unlock the GC2 and approve USB debugging for your own computer. Check the device list below. The expected model and device are EK-GC200 and sf2wifi. |
| Streamed install reports splice EINVAL | Use the helper’s push and package-manager method. |
| Signing mismatch or version downgrade | Stop. Check the original signing key and installed version. Rebuild compatible source with the matching key and a suitable version code. Keep the current installation intact. |

For a standard Android Studio SDK location, these read-only commands work even when ADB is missing from PATH. Replace the path or serial as needed.

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices -l
& $adb -s 'YOUR_SERIAL' shell dumpsys package com.simoneluconi.gccamera.films |
    Select-String 'versionCode=|versionName='
```

## Shoot digitally

Open GC Camera Films, tap the right-side film cartridge to choose a stock, or load a saved custom recipe. Preview and final JPEG apply the selected grade. Without an active roll the app behaves as an ordinary digital camera: the graded JPEG goes to the selected DCIM folder and can be reviewed immediately. RAW off is recommended on GC2; RAW is not required to get film effects.

## Shoot a film roll

1. Choose the film stock/recipe, open **Rolls** from the film shelf, then **Load film**. Choose 12, 24 or 36 frames (default 36).
2. Name the roll if desired. Select optional **Manual advance** and **Date imprint** before loading. The stock/recipe is locked for the roll; exposure, focus and optical zoom remain adjustable. No photo review until development.
3. Take photos using the physical shutter. Only successfully committed negatives count. A negative is a retained ISP JPEG, not RAW. With manual advance enabled, slide the right-hand **WIND** control right and release after completing the stroke, then shoot again.
4. At the selected limit the roll is finished automatically. To finish earlier, open the loaded roll and confirm **Finish roll**. The unused exposures are closed. No artificial wait or automatic development is imposed.
5. In **Film lab / archive**, select the finished roll, then **Develop**. Development processes one photo at a time. The app requests camera release while developing and reopens when the lab finishes or pauses. Tap the film control during development to request **Pause after frame**; return to the roll and develop again to resume. Battery and thermal safeguards are best effort: device thermal HAL may be unavailable. Do not leave the camera running hot or deliberately drain it.

## Make a print

Long-press the cartridge with no roll loaded for favorites and recent stocks. To apply optional effects to a whole roll, scroll down before loading. Effects are off by default and appear at development.

For another interpretation of a developed frame, open **Browse filmstrip → Print** and select a stock or saved recipe. **Save copy** keeps the first print and original. Look for the separate GC_PRINT file in Gallery. **Export developed JPEGs** and **Share developed roll** include first prints only. Keep your extra prints separately. See the [Darkroom field guide](FILM-SIMULATIONS-V1.19-ALPHA1.md) for controls and Wi-Fi transfer scope.

## Back up and restore a roll

Open the film cartridge. With no roll loaded, tap **Rolls**. With a roll loaded, the cartridge opens **Loaded roll** directly.

1. Select **Film lab / archive** and a finished roll with at least one exposure. Choose **Check roll files**, then **Back up roll ZIP**. Once the lab is idle, a finished roll can be backed up with zero, some or all frames developed. An active roll must be finished first. Finishing early closes unused slots.
2. Copy the ZIP off-camera. Check that it opens and contains `manifest.json` and the expected photos. For an original/developed comparison, back up again after development with negatives still retained. Check both `negatives/` and `developed/`. A contact sheet contains thumbnails only. Keep the previous copy until the new one is verified.
3. To restore a missing roll, select the intended storage volume in camera settings. Allow room for a temporary ZIP, the uncompressed media and an extra 32 MiB reserve. Open **Storage & backups → Restore roll backup → Choose ZIP**. Restore recognizes v2 backups and legacy v1 exports. The computer analysis tools require v2. New restored developed JPEGs go to `DCIM/GC2_Restored`.
4. After **Roll restored**, check the frame count and **Check roll files**. Fully developed rolls offer **Browse filmstrip** and **Contact sheet**. A partially developed roll can resume with **Develop**.

**If restore stops**, preserve the archive and existing files. The app rejects an existing roll ID, even if its negatives have been deleted. Restoring a ZIP cannot merge originals back into that roll. Conflicting JPEGs can also block restore. If a newer developed JPEG already exists, use a newer backup that includes it. Avoid deleting the existing roll or JPEGs to force a restore.

## Interrupted saves and negative cleanup

- Reconnect the original storage and try **Recover interrupted save** first. Use **Storage & backups → Check loaded roll** to inspect the roll. **Resolve blocked exposure** is a last resort when no complete copy survives. Keep the card mounted during writes.
- **Delete retained negatives** permanently removes originals from app storage for a fully developed roll. Verify the developed JPEGs and an off-camera backup containing the originals first. Cleanup keeps developed JPEGs and roll history. A subsequent backup cannot include discarded originals.
- Android automatic backup is disabled. Export important custom recipes separately. The ZIP may include original photos and location metadata. Review photos and diagnostics before sharing.

## What has been verified

Alpha14 UI was approved by the GC2 owner. Alpha15 device evidence showed five ordinary JPEGs, five retained negatives, and all five developed JPEGs committed; camera disconnect/reconnect and preview restart observed. Development averaged 4.08 s/frame in that session, not a guarantee. RC3 passed host core and asset checks. Android compilation, the Windows install helper and the launcher appearance on the GC2 still need confirmation. A five-frame backup passed offline integrity checks. A complete 36-frame test, interrupted/retried development, long-session battery/memory comparisons and a full on-device restore remain open. Thermal service returned 0 but HAL was not ready; thermal status cannot establish safe operating temperature. No firmware flash, ROM integration, security certification or public distribution implied.

With exactly one authorized camera connected, run `.\tools\gc2-stability-snapshot.ps1 -Phase after_test` and review the output before sharing. The snapshot script defaults to the standard SDK path and accepts `-Adb`. It checks the number of authorized devices only, so confirm the model yourself. See [alpha15 checklist](FILM-SIMULATIONS-V1.16-ALPHA15.md), [attribution and release inventory](GC-CAMERA-FILMS-RELEASE-INVENTORY.md), and [calibration sample guide](GC2-COLOR-CALIBRATION-SAMPLES.md).
