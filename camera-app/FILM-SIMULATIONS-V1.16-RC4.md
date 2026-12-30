# GC Camera Films v1.16-rc4 — focus check

Code 39. Use the [Windows update guide](GC-CAMERA-FILMS-USER-GUIDE.md).
Finish writes and back up important rolls off the device before updating.

Physical half-press requests 480×360 for newly rendered software film frames
through AF search and lock. Release restores the previous adaptive choice.
The 320×240 fallback still applies during saves and sustained load outside
the hold. Holding through a save can cost extra render time. Frame pacing,
hardware preview, lens control, JPEG processing and roll data are unchanged.
A paused ISP or moving lens can still leave a stale or soft image.

## GC2 check

1. Aim a film stock at fine print in good light. Half-press for three seconds,
   release and repeat. Check the text after focus locks and watch for lag.
2. In digital mode take one shot. Release and half-press again during saving.
   Check the normal fallback returns on release and the saved image is intact.
3. Try touch focus, zoom, a quick full press and reopening the app.
   Compare Standard if the softness persists.
4. Check GcFilm logs. The first successful software render in a hold reports
   `focusPreview=480x360`. An `adaptiveStep=3` means that frame would otherwise
   have rendered at 320×240. Step 2 means it was already at 480×360.
   A quick tap without a new frame may have no entry. A render log cannot
   confirm what the panel displayed.

Run `.\gradlew.bat :app:testFilmTrialUnitTest --tests "*FilmPreviewQualityTest"`
from camera-app with the Android SDK configured.
