# v1.16-alpha2 — functional roll controls and export

Continues alpha1 on the same filmTrial package and SQLite schema. Reported device test: three deferred negatives (approximately 4 MB each) saved in 0.98–1.29 s after the preview buffer transition; user reports film lab tested. Separate idle camera error was observed, not attributed to roll capture.

## Changes
- Manual-advance rolls have a dedicated right-panel tab underneath the film shelf. It is enabled only after a committed exposure needs advancing. Tap once to ready the next exposure, with haptic feedback. Automatic rolls and digital shooting do not show the tab. The menu action remains available.
- A fully developed roll now offers Contact sheet (preview, Export JPEG) and Export roll ZIP. Sheets use only verified developed JPEGs, EXIF-oriented sampled thumbnails, a bounded canvas, and frame numbers. ZIP includes developed JPEGs, retained original negatives (if still available), and a JSON manifest written last. The Android document picker chooses the destination.
- Exports do not modify source photographs or delete negatives. A missing or invalid source fails the export rather than silently omitting it. If an export fails, the destination document may be incomplete; discard that document and retry. ZIP is a portable photo backup, not a roll database restore function.
- Package version code 21, suffix films-v1.16-alpha2. No database schema changes.

## On-device checks
1. Update with the same signing key and package, never uninstall or clear app data.
2. Load a disposable manual roll, shoot once, verify shutter blocks another shot until the tab is tapped, tap twice (no extra exposure), shoot again. Restart while advance is required; verify tab is still available. Finish early, then load an automatic roll; check that the tab is hidden.
3. Develop a short roll, preview sheet and export it to a writable folder. Confirm frame order, stock name, date, portrait orientation, and JPEG readability.
4. Export ZIP; copy it to a PC, open it, verify each developed and negative JPEG opens and manifest contains matching entries. Test after disposing of negatives (only on expendable images); archive should include developed files and null negative entries. Keep your real negatives.
5. Cancel document picker, test a missing/unmounted source and low-space destination with disposable images. No source should change. Failed exports can leave partial documents.
6. Confirm normal shooting, live preview, recipe access and rotation behave as before.

Host checks: SQLite schema and film model regressions, XML parse and diff check. Android SDK/NDK and GC2 hardware not available in source environment; APK compilation and visual sizing still need user verification. UI redesign is intentionally deferred. Optional date imprint, more complete backup/restore, storage/recovery hardening and final stability/visual polish remain.
