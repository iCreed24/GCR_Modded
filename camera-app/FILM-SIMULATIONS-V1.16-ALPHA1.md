# GC Camera Films v1.16-alpha1 — deferred film lab trial

**Experimental, app-only, EK-GC200 physical-device validation required.**
Version code 20; same side-by-side filmTrial package. No firmware changes.

## Workflow

1. Select a film stock or custom recipe in the existing right-side shelf.
2. Tap Rolls → Load 36-exposure film. Name the roll; optionally require
   manual advance. The stock/recipe stays locked. RAW and brackets are
   temporarily suppressed for loaded rolls to avoid multiple exposures.
3. Shoot normally. The ISP JPEG's compressed scan is retained with capture
   EXIF/XMP in an app-specific, non-cache directory on the selected storage
   volume (SD or internal shared storage). There is no full-size software
   grading/re-encoding at capture. ISP looks already applied by hardware
   cannot be undone. Live preview still uses the existing renderer.
4. The roll counts durable negatives, not failed or pending saves. At 36
   it automatically enters the lab archive; finish early if desired.
5. Rolls → Film lab/archive → choose a roll → Develop. One frame at a
   time, using existing native JPEG renderer and captured recipe.
   Pause after current frame by tapping the film control while developing;
   choose Develop again to resume. Progress reports completed frames.
6. Developed rolls offer a filmstrip, swipe/previous/next, tap image to
   hide/show strip, toggle Negatives/Developed, and confirmed Delete retained
   negatives. Cleanup verifies all developed files first. Final JPEGs are
   published normally under DCIM, with stable roll-specific names.

## Safety, limitations and validation

- Stored negatives are private app-specific files, **not RAW or backups**.
  Uninstalling/clearing app data can lose negatives/index. Do not do that.
  SD removal/missing volume blocks recovery/development; reinsert same card.
  Backup/export workflow is still pending. Do not rely on this trial for
  irreplaceable photographs.
- Pending negative row and sync/rename enable recovery of complete files.
  Interrupted/corrupt save is fail-closed; UI reports failure. Development
  uses stable output name and capture XMP to recover after a publish/index
  interruption, verifies file identity, length and JPEG end marker, does
  not overwrite existing unrelated media. Not a cryptographic verification
  of every output pixel. Developed outputs can be visible in external
  galleries during development; camera roll viewer unlocks only when all
  frames are developed. Normal digital thumbnail excludes lab JPEGs so
  partially developed rolls aren't revealed through that button.
- Deletion is irreversible and only removes retained negatives, not
  developed JPEGs. Test cleanup with disposable samples, after backing up.
  If anything is missing or mismatched, cleanup fails closed.
- Date imprint and contact-sheet export are not implemented in alpha1.
  Browser uses five adjacent thumbnails, not a full 36-image grid.
  Renderer version recorded in original metadata; future engine changes
  may alter redevelopment; no pinning of older native binaries yet.
- Host SQL schema tests cover capacity, duplicate frame, single active
  roll, pending counts, foreign key and output retention. Native preview
  regression unchanged. Android SDK/NDK and Kotlin compile/device tests
  unavailable in workspace, so this is source trial, not validated APK.

## GC2 test

Use disposable roll and RAW off. First verify normal digital mode still
captures. Load Gold 200, photograph 3 scenes, confirm no in-app review,
manual advance on/off, finish early, restart, develop and verify output
matches preview. Compare save times with v1.13 logs. Test pause/resume,
app restart and SD removal only with backed-up test data. Check actual
output and EXIF before testing deletion. Test 35/36 and rapid shutter
only after shorter trial passes. Do not clear app data or uninstall.

`adb logcat -d -s GcRoll GcFilm GcCamera AndroidRuntime`

Do not label the full v1.16 complete: date imprint, contact sheets,
backup/export, further visual polish and real-device acceptance remain.
