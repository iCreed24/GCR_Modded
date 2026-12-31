# GC Camera Films · v1.20 and v1.21

Combined EK-GC200 source trial, version `0.1.0-films-v1.21-alpha1`, code 44. The existing Films package, 100 stock definitions, color tables and roll database version remain unchanged from code 43. Read the [update and backup guide](GC-CAMERA-FILMS-USER-GUIDE.md) before installing. Updating directly from code 42 or earlier includes the [Darkroom database migration](FILM-SIMULATIONS-V1.19-ALPHA1.md).

## v1.20 · Reliability and processing

Paths below are relative to `app/src/main/java/com/simoneluconi/gccamera` unless indicated otherwise.

| Finding | Change | Device check |
|---|---|---|
| Preview grading ran behind the full-screen viewer. A stale 320-pixel frame could arrive after half-press. | `ui/ViewfinderActivity.kt` turns Camera1 analysis callbacks off during filmstrip viewing, restores requested work on dismissal and ignores an economy-size delivery while focusing. The camera itself stays open. | Open the strip, swipe quickly and close. Check the selected look returns, AF works and no unexpected color flash occurs. |
| Software preview arrays and bitmaps survived camera release. | `camera/CameraController.kt` and `ui/ViewfinderActivity.kt` drop idle references. In-flight callbacks retain their own arrays. | Repeat settings, development and resume. Compare memory after successive cycles. |
| Filmstrip and contact sheet reopened the same file for EXIF, dimensions and image data. | `storage/RollImage.kt` uses one seekable descriptor per sampled decode. `ui/RollViewer.kt` limits the thumbnail cache to ten entries per dialog and shares original pixels with negative view. | Check internal and microSD storage. Test portrait and landscape images and missing files. |
| Recovery relied on frame ordering and first-print assignment could replace an existing link. | `storage/FilmLab.kt` checks sequence before recovery or development. `storage/RollStore.kt` guards first publication and reads individual capture records by ID. Verification checks the JPEG end marker and roll metadata on one file descriptor. | Use an expendable roll for interrupted-save tests. Verify previous output links, retained originals and the next frame number. |
| Borders and numbers performed full-image arithmetic. | `camera-app/gccore/src/print_finish.h` skips the unmarked interior for edge-only finishes. | Compare identical frames with and without edge effects. Full shot times and battery impact remain unmeasured. |

## v1.21 · Fixed landscape camera back

The control panel stays on the right. Turning the camera leaves the LCD, mode keys, finder band, Fn menu and manual wind direction in place. The level shows tilt relative to the nearest quarter-turn. `sensors/OrientationSensor.kt` continues to supply the photo orientation captured at shutter time. The filmstrip and contact sheets still honor each image's EXIF.

Stock colors connect the cartridge and shelf. The recipe editor uses anchored selection lists, amber scales and numeric labels. Roll controls use high-contrast selected positions. Tap an image on the enlarged contact sheet to open that frame. Returning from the print chooser keeps your place. The sheet includes the short roll ID used in transfer.

## Acceptance pass

1. Verify code 44, then hold the GC2 horizontally, both portrait directions and upside down. The controls should remain fixed. Check actual JPEG orientation separately in Gallery.
2. Try physical half-press, a normal shot, Fn, a recipe change and cancellation. Confirm the original look returns.
3. Load a disposable 12-frame roll with manual wind. Restart after one exposure. Confirm the counter and wind state. Finish and develop, then inspect the first and last frame from the sheet. Test an alternate print and backup.
4. Before stable release, repeat the 24/36 frame checks, independent restore and an unplugged session. Monitor warmth and timing. Do not interrupt a valuable roll for testing.

## Verification status

46 Python host tests, the transfer filter test, LUT validation, native film/JPEG tests and orientation/edge tests passed. An additional comparison with code 43 matched 720 combinations of dimensions, EXIF, output channels and effect flags on sampled rows. These results cover host behavior. Gradle could not fetch 9.8.1 here. Android compilation, rendering, power, thermal behavior, storage and camera integration await device checks.
