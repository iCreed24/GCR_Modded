# GC Camera

## GC Camera Films — EK-GC200

This branch includes the film-focused side-by-side app for the Galaxy Camera 2. Start with the [daily-use guide](GC-CAMERA-FILMS-USER-GUIDE.md), [release candidate notes](FILM-SIMULATIONS-V1.16-RC1.md) and [calibration sample guide](GC2-COLOR-CALIBRATION-SAMPLES.md). For the Films app, build **filmTrial** (not assembleRelease); the original upstream camera instructions below are retained.

A camera app for the Samsung Galaxy Camera EK-GC100 running LineageOS 21. It drives the M9MO ISP through the camera HAL in `device/samsung/gd1/camera`:
- the 21x optical zoom from the physical lever;
- half-press focus and full-press shutter;
- P/A/S/M exposure with an exposure meter;
- OIS and the pop-up flash.

The design brief and the HAL contract are in [`../docs/CAMERA-APP.md`](../docs/CAMERA-APP.md).

## Build

Builds with Android Studio's JDK:

```
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleRelease
```

## Install

`adb install` fails on the device's 3.4 kernel, so push the APK and install it from the shell:

```
adb -s <serial> push app\build\outputs\apk\release\app-release.apk /data/local/tmp/gccamera.apk
adb -s <serial> shell pm install -r /data/local/tmp/gccamera.apk
```

## Licence

GC Camera (`app/`), GC Gallery (`gallery/`), gccore (`gccore/`) and the shared theme module (`common/`) are licensed under the GNU General Public License, version 3 or (at your option) any later version: see [`../LICENSES/GPL-3.0-or-later.txt`](../LICENSES/GPL-3.0-or-later.txt). Files ported from other GPL projects keep their original copyright notice.

libjpeg-turbo (`third_party/libjpeg-turbo`) keeps its own licence (`LICENSE.md` there).
