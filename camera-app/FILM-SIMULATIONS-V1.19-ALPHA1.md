# Darkroom · combined v1.18 and v1.19 trial

EK-GC200 · GC Camera Films · `0.1.0-films-v1.19-alpha1` · versionCode 43

One app update carries both milestones. No firmware or HAL change. The 100 existing film stocks and their look-up tables are unchanged.

## Before updating

Use the [in-place update guide](GC-CAMERA-FILMS-USER-GUIDE.md). Keep the signing key and package. Let work finish and copy important finished roll backups off the camera. Wait to update if you have irreplaceable exposures on an unfinished roll. Installing the APK and opening the app upgrades the roll database to schema 3. Existing v1/v2 rolls default to 36 slots with print effects off. Avoid downgrades, clearing data and uninstalling.

## v1.18 · Handling

- Long-press the cartridge for favorites and recent stocks. With film loaded it opens the locked roll. A normal tap still opens the shelf or loaded roll.
- Choose **Rolls → Load film**. Select 12, 24 or 36 exposures. The default is 36. The separate digital counter still has its own settings.
- Choose manual slide-to-wind or automatic advance. The cartridge and counter animate on loading and successful exposures. The last saved exposure or early finish triggers rewind. Development is always manual.
- **Display** controls transport animation and the shutter indication. Classic SLR gives a brief blackout. Minimal hides normal format, storage estimates and histogram while retaining storage errors and the roll counter. **Sound** controls transport sound (off by default) and haptics.
- Below the loading switches are optional light leaks, exposure variation, dust, occasional scratches, an inset border and frame numbers. These are print treatments. They stay out of the preview and retained JPEG. The same frame and settings give repeatable results on retry. A scratch can be absent on a given frame even at high strength. The border covers the outside of the picture without changing pixel dimensions. All treatments default off.
- The v2 backup manifest gains optional capacity and printOptions fields. Use this build or later to restore short rolls and preserve print effects. Older builds can ignore these fields.

## v1.19 · Darkroom

After **Develop** completes, open **Browse filmstrip**. Tap the mode label to cycle through Developed, Original and Negative. Negative is a simulated inversion of the retained camera JPEG. Swipe to move between frames and tap the picture to hide or show the strip.

Select **Print** on a frame with its negative retained. Choose a stock family, favorite, saved recipe or neutral starting point. Adjust contrast, warmth, grain and print effects. **Save copy** writes a separate full-resolution `GC_PRINT_*.jpg` to the frame's DCIM folder. Look in Gallery. Copies retain orientation and any date imprint. Their EXIF records the recipe and finish code without copying GPS or the roll identity. Camera white balance and ISP adjustments in the original are permanent. The lab pauses the camera for a print. The effects use scanlines in the existing JPEG pass.

| Command | Contents |
|---|---|
| Contact sheet | Numbered miniature prints with roll and stock details |
| Export developed JPEGs | Flat ZIP of first prints only |
| Share developed roll | Read access to first prints via the Android chooser, including embedded metadata such as GPS |
| Back up roll ZIP | Restore manifest, retained negatives and available first prints |

Save extra prints separately. Deleting retained negatives prevents future reprints. A delivery ZIP cannot restore a roll.

The separate GC Gallery transfer web page adds a film roll filter for recognizable GC_ROLL filenames on each volume. It needs an updated Gallery host. Installing Films alone leaves the existing Gallery unchanged. The filter scopes browsing and copying, and does not restrict network access. Use a trusted network and set a transfer password before enabling the host. No server starts from the Films app.

## Acceptance checks for later

1. Verify code 43 and check the existing archive and stock selection. Take a normal digital photo.
2. Load a disposable 12-frame roll. Try a manual wind, restart the app, confirm stock and count, then check the final frame closes exactly once with no review or automatic development.
3. Develop, check rotation, compare all three views and save a monochrome copy. Verify the first print and negative are unchanged. Repeat a print to check the same edge marks.
4. Check a 24-frame early finish and a default 36-frame roll. Pause/resume development. Verify ZIP contents, restore only to an independent test installation and compare length, options and photos.
5. Check the share chooser and cancellation. Separately test the Gallery filter on two volumes. Watch power, temperature and storage during development.

Host coverage includes SQLite migration and limits, native JPEG serial/parallel parity, catalog checks and transfer filtering. Android build, on-camera behavior and Gallery integration remain unverified.
