# GC Camera Films v1.16-rc3 — GC Print field trial

The filmTrial build uses code 38 and the same package and signing configuration.
Follow the [Windows update guide](GC-CAMERA-FILMS-USER-GUIDE.md). Finish
storage activity and keep important backups off-camera before installing.

## Daylight check

1. Start in digital mode without a loaded roll. Open the cartridge, select
   **Stocks → Find**, and search **Gold 200**. Choose **Kodak Gold 200 GC Print**.
2. Open **Info**. A shows ordinary Gold 200 unless a stock is pinned.
   B shows GC Print from the same preview frame. To clear an existing pin,
   tap **Reset A**, return to the shelf and reopen Info. Use **Resample**
   after moving the camera. The automatic reference only lasts for this dialog.
3. Photograph one stationary daylight scene with bright surfaces, foliage
   and shade. Take an original Gold 200 JPEG and a GC Print JPEG. Keep
   framing, exposure and white balance fixed if possible. Repeat indoors.
   Inspect whites, shadow texture and any color shifts. Separate captures
   can differ due to auto exposure. The proof is a preview comparison only.
4. Select ordinary Gold to revert. Search **GC Print** for all 14 trials.
   Optional follow-up: use a short new roll to check development. Previously
   loaded rolls keep their selection. Older builds lack IDs 84–97 and cannot
   be relied on to open new print recipes or restore print rolls.

## Engineering scope

The original 79 packed tables match the RC2 SHA-256. Print bases 84–97
use source bases 70–83 in order, with the same grain and box speed.
Original Gold is 74 and experimental Gold is 88. Each print table has
a distinct stable key, base ID and checked digest. The recipe format and
roll database are unchanged. These IDs preserve table selection across
preview, JPEG, Film Lab and backup. They do not freeze future engine code.

The trial applies the existing Gold prototype curve to each spectral table
offline. The 13 other variants are exploratory. No individual stock calibration,
preview color-matrix correction, automatic WB or sensor changes were made.
Equal RGB offsets at knots can change perceived saturation. Lift cannot
recover clipped detail. One LUT lookup remains per graded pixel. Added raw
table bytes total 92,274 plus packed lookup storage. Device timing, memory,
temperature, Android compilation and camera output still need validation.

Host checks cover table reproduction, recipe input bounds in native code,
preview interpolation, host JPEG output and the original table digest.
Android tests cover recipe serialization, category counts, pins and references
when run via `./gradlew :app:testFilmTrialUnitTest` in a configured checkout.
