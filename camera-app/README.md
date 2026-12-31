# GC Camera Films for the Galaxy Camera 2

This branch targets the **EK-GC200** running GalaxyCameraRevived LineageOS 21. The Films app installs alongside the original camera. Its Android package is `com.simoneluconi.gccamera.films`.

- [Build, update and use Film Lab](GC-CAMERA-FILMS-USER-GUIDE.md)
- [Current source trial · v1.21-alpha2](GC-CAMERA-FILMS-USER-GUIDE.md#check-a-blank-strip) · [Dependencies and attribution](GC-CAMERA-FILMS-RELEASE-INVENTORY.md)
- [Color sample protocol](GC2-COLOR-CALIBRATION-SAMPLES.md) · [Experimental print rendering](GC2-PRINT-TONE-PROTOTYPE.md)

## Build Films on Windows

In PowerShell, from this `camera-app` directory on branch `gc2/film-simulations`, build without installing using the configured Android SDK and JDK.

```powershell
.\gradlew.bat :app:assembleFilmTrial
```

The APK is `app/build/outputs/apk/filmTrial/app-filmTrial.apk`. For an in-place update, follow the [daily-use guide](GC-CAMERA-FILMS-USER-GUIDE.md). Earlier `FILM-SIMULATIONS*.md` notes describe their respective releases. Upgrading from code 42 or earlier includes the Darkroom roll database migration. Back up finished rolls before updating.

## Upstream GC Camera for EK-GC100

The rest of this page describes the original camera project. Its release APK has a different package ID and will not update Films.

A camera app for the Samsung Galaxy Camera EK-GC100 running LineageOS 21. It drives the M9MO ISP through the camera HAL in `device/samsung/gd1/camera`:
- the 21x optical zoom from the physical lever;
- half-press focus and full-press shutter;
- P/A/S/M exposure with an exposure meter;
- OIS and the pop-up flash.

The design brief and the HAL contract are in [`../docs/CAMERA-APP.md`](../docs/CAMERA-APP.md).

### Build upstream GC Camera

Builds with Android Studio's JDK:

```
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleRelease
```

### Install upstream GC Camera

Streamed installation can fail on the 3.4 kernel, so push the APK and install it from the shell:

```
adb -s <serial> push app\build\outputs\apk\release\app-release.apk /data/local/tmp/gccamera.apk
adb -s <serial> shell pm install -r /data/local/tmp/gccamera.apk
```

## Licence

GC Camera (`app/`), GC Gallery (`gallery/`), gccore (`gccore/`) and the shared theme module (`common/`) are licensed under the GNU General Public License, version 3 or (at your option) any later version: see [`../LICENSES/GPL-3.0-or-later.txt`](../LICENSES/GPL-3.0-or-later.txt). Files ported from other GPL projects keep their original copyright notice.

libjpeg-turbo (`third_party/libjpeg-turbo`) keeps its own licence (`LICENSE.md` there).
