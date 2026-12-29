# v1.16-alpha3 — optional analog date imprint

- Load a new 36-exposure roll and enable **Date imprint on developed photos (YY.MM.DD)**. Default is unchecked; the option stays fixed for that roll.
- The captured local calendar date is stored per exposure, so a roll spanning multiple days can show different dates. Developing on a different day or changing time zones after saving the negatives does not change the recorded date.
- The native JPEG renderer writes a small retro dot-style stamp at the displayed bottom-right, after grading, before the existing JPEG encode. Amber with dark shadow for color; light gray for monochrome, preserving grayscale JPEGs. All eight EXIF orientations are addressed; no additional full-resolution bitmap or second re-encode.
- The negative JPEG pixels, EXIF and live preview are not changed by the stamp; capture does not invoke rendering. Standard/neutral JPEGs are re-encoded only for stamped rolls (because they otherwise bypass software grading).
- Developed XMP records the exact imprint date, and verification expects it. Roll ZIP manifests include the option and per-frame date. Existing unstamped outputs retain their previous verification behavior.
- SQLite schema 1 -> 2 is additive and transactional through SQLiteOpenHelper: existing rolls have date_imprint=0 and frames have imprint_date=NULL. No existing photos are rewritten. Stay on the upgraded version; downgrading to schema 1 is unsupported.

## Test on GC2
Use the same filmTrial signing key and package, update in place; never uninstall/clear app data. Before testing, export irreplaceable finished rolls and save copies of valuable negatives separately.
1. Check existing rolls remain intact and view/develop an old unstamped roll.
2. Load a new roll with date enabled. Shoot landscape and portrait, finish early and develop. Check the date, lower-right placement, full-resolution output, negative view (no stamp), and contact sheet.
3. Repeat with a monochrome stock; stamp should be light gray, not a colored patch. Test Standard with date enabled and a roll with date disabled.
4. Check manual advance, normal digital capture, ZIP export and resume/retry after development interruption. No extra dates on pre-existing rolls.
5. Send GcRoll/GcFilm/GcCamera/AndroidRuntime logs if an error occurs.

Host checks: date renderer pixel-level RGB/grayscale on all eight EXIF orientations; full JPEG pipeline and 79 LUT regression, including full-resolution Standard and mono stamped output header checks; SQLite schema migration/defaults; film model suite. Host uses desktop libjpeg ABI compatibility, not an Android ARM build. Android SDK/NDK and GC2 hardware not available here; visual sizing and performance require device validation.

Version 0.1.0-films-v1.16-alpha3, versionCode 22. Next: backup/recovery, storage resilience and final UI polish per master roadmap.
