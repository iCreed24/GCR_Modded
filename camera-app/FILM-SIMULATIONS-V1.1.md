# GC Camera Films v1.1 — advanced renderer trial (EK-GC200)

The v1 hardware profiles were verified on a real EK-GC200 running LineageOS
21.0-20261115-UNOFFICIAL-GalaxyCameraRevived-sf2wifi. This extension leaves the
firmware and existing seven profiles alone. It is an experimental first step
toward the broader M-Film-inspired catalogue, not a reproduction of its 79
film tables. No third-party film tables or images are included.

## New profiles

Open the new **Film** button below the status bar; the original Fn selector
also works. All four software profiles reset the supported ISP look controls
to neutral and use original display-referred RGB transforms:

- Classic B&W: monochrome with open shadows and red-weighted luminance.
- Contrast B&W: more contrast and a stronger red/yellow weighting.
- Pastel Negative: softened contrast and saturation, subtle warm highlights.
- Cinema Soft: cool shadows, warm highlights, a soft white point.

The preview uses the existing NV21 callback (960 x 720), samples at 480 x 360,
and draws a filtered image over the existing native SurfaceView, at most about
10 frames/sec before device overhead. A stale overlay expires after 700 ms;
normal hardware profiles bypass this rendering path. BT.601 limited-range
conversion is an assumption to verify on the camera. This is CPU native,
not a full-speed GPU LUT preview yet. The underlying live feed remains
available as a fallback. Exact preview/JPEG match is not established.

The JPEG is decoded and re-encoded using the already vendored libjpeg-turbo,
one RGB scanline at a time, at the original dimensions and requested JPEG
quality. No full 16 MP RGB bitmap is allocated; the compressed input/output
buffers still require memory. The encoder output is capped at 32 MiB. Native
processing is serialized on the existing writer thread. A further shutter
request while a software shot is saving is rejected with a toast to avoid
piling up full-size frames. JPEG re-encoding is lossy. If processing fails,
the original ISP JPEG is retained, the XMP gc:FilmRenderStatus records the
failure, and a toast notifies the photographer. The existing immediate
post-shot review is skipped for software profiles rather than showing the
unprocessed image; use the last-shot thumbnail after the file is saved.
The raw DNG, if enabled, is not graded; start with RAW off and single-shot
drive. RAW and bracketing with the software engine have not been tested.

## Build and install on the same computer as v1

Extract the source archive to a new directory. Copy the SDK setting from
v1's local.properties into the new camera-app directory, or generate it:

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk".Replace('\','/')
Set-Content -Path local.properties -Value "sdk.dir=$sdk" -Encoding ASCII
.\gradlew.bat :app:testFilmTrialUnitTest :app:assembleFilmTrial
adb devices
adb push .\app\build\outputs\apk\filmTrial\app-filmTrial.apk /data/local/tmp/gccamera-films.apk
adb shell pm install -r /data/local/tmp/gccamera-films.apk
adb shell am start -n com.simoneluconi.gccamera.films/com.simoneluconi.gccamera.ui.ViewfinderActivity
```

Run from the new camera-app directory. Use the old SDK path if it is not the
default. The package name and debug signing scheme remain unchanged so the
same Windows user/debug key can update v1. No adb install streaming; the
GC2's 3.4 kernel has the documented splice EINVAL problem. No ROM flashing.
Do not uninstall first; if a signature mismatch occurs, keep v1 and report
the error.

## Acceptance tests

1. Keep RAW off, single-shot mode and 4:3 aspect. Test Standard and Vivid Slide
   first to verify the original ISP profiles still behave as v1.
2. Select Classic B&W and then Contrast B&W. Verify that the live view and
   saved JPEG are both monochrome. Compare against Standard on the same scene.
3. Test Pastel Negative and Cinema Soft. Compare the live image and saved JPEG
   under steady lighting and focus.
4. Check that the saved JPEG retains original resolution (normally 4608x3456
   at full 4:3), EXIF orientation and quality. Turn the camera sideways and
   check preview alignment, focus taps and zoom.
5. Test 10 single JPEG captures, waiting until each save completes. Return
   to Standard; output should return to the ISP look with no additional encode.
6. Check latency for each software JPEG:
   `adb logcat -d -s GcFilm`
   The log contains style, render milliseconds and outcome. If the preview
   drops out, stalls badly, or the gallery shows a wrong result, collect
   `adb logcat -d -v threadtime > gc2-films-v11-log.txt`.

## Validation

Host C++ regression passes with the repository's vendored libjpeg-turbo:
color transforms, monochrome output, NV21 validation, 4608x3456 JPEG
round-trip, growing output buffer, truncated and invalid JPEG handling.
This validates the host core, not the device's performance or Android JNI.
XML parsing and git diff checks passed. Full Android build/device validation
is pending because the Android SDK/NDK are not installed here.

## Next milestone

Measure preview cadence, latency and matching on the GC2. Then build the
shared LUT renderer (prefer GPU for preview if supported), a searchable
categorized profile library and importable original/appropriately licensed
LUTs. M-Film's source describes 30 color negatives, 20 slide/cross-process,
22 monochrome and 7 cine looks. Its RAW/Cineon color data cannot simply be
used directly on an already-tonemapped GC2 JPEG. Review provenance and
attribution/ShareAlike requirements before adding those tables.
