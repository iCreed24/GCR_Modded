# v1.16-alpha4 — roll backup and restore

## Workflow
- Finish a roll (including early finish). Film lab / archive → roll → **Back up roll ZIP** works before development, after partial development, or after full development. It copies retained negatives, existing developed JPEGs, and the manifest. No active-roll export or automatic deletion.
- Film shelf → Rolls → **Restore roll backup** → Choose ZIP. Select available internal or SD storage in camera settings first. New developed JPEGs are published to DCIM/GC2_Restored; retained negatives stay in app-specific storage. Restored unfinished development remains in the lab queue. No photo review is unlocked until development finishes.
- Preserves roll/capture IDs, names, stock, recipe, timestamps, date-imprint choices and available source JPEGs. Date/EXIF and developed JPEG pixels are copied, not re-encoded.
- Refuses an existing roll ID (no merge, overwrite or repair-in-place). Accessible same-name public JPEGs are reused only when byte-identical; ambiguous or conflicting files are refused. Older backups lacking a developed JPEG conflict with accessible newer same-name JPEGs. Renamed or inaccessible copies cannot be reliably detected.
- Accepts earlier gc2-roll-export-1 ZIPs with CRC and JPEG identity checks; v2 adds per-file SHA-256 and original sizes. For legacy discarded negatives, original size was never exported, so a positive size placeholder uses the developed size. The missing negative stays discarded.
- Restore spools the ZIP on the selected volume, bounds entry count and byte sizes, refuses unexpected paths/entries and incomplete manifests, verifies CRC/hash and JPEG header identity/EOI, then checks available space and existing media. Checksums detect accidental corruption, not maliciously regenerated archives; JPEG payloads are not fully decoded during validation. Only import trusted backups.
- SQLite schema unchanged (v2). All roll/frame rows committed atomically after file verification. MediaStore and filesystem cannot be one transaction with SQLite: an interrupted restore may leave verified partial public JPEGs or private negatives; retry the same ZIP on the same volume to reuse those files. No published JPEG or existing negative is overwritten. Own incomplete unpublished restore temp may be cleaned up. Leave originals and ZIP alone until verified. Recovery and orphan management remain part of the next reliability pass.
- Spool requires extra free space (roughly archive size plus extracted images plus 32 MiB); each photo limited to 32 MiB, at most 36 frames/72 photos, JSON 128 KiB, ZIP approximately 2.3 GiB maximum. Do not use restore with nearly full or unreliable storage.

## Device acceptance
1. Update in place; no uninstall/clear app data, no schema downgrade. On a disposable finished three-frame roll, back up before development, develop, back up again. Inspect ZIPs on PC for expected entries and matching SHA-256s.
2. Try importing the same roll on the existing camera. It must say roll already exists and leave the existing roll unchanged. Cancel the picker; verify ordinary capture remains available.
3. To test creation of a restored roll, use a separate clean test app installation or a spare device with a supported storage setup, not deletion of your real camera's data. Restore queued and developed backups, verify frame count, negative view after development, date stamp, ZIP export, and photo bytes. A separate app may not have visibility of another app's files; keep its test photos on separate storage.
4. Test truncated/corrupted ZIP, duplicate ZIP entry, unexpected filename, duplicate capture ID, missing file, and insufficient space. Verify no existing roll/photo replaced. Interrupt a disposable restore and retry the same ZIP on the same destination.
5. Check manual advance, 36-frame limit, digital mode, date imprint and contact-sheet workflows remain available.

Host: four SQLite schema tests including additive migration and atomic finished-roll insert rollback, five model tests; diff check. Added JVM digest/length tests to app/src/test (not run here; Android SDK/Kotlin toolchain unavailable). Device MediaStore and picker behavior, full Kotlin build and restore integration still require testing.

Version 0.1.0-films-v1.16-alpha4, versionCode 23. Next: storage/recovery hardening, then UI polish.
