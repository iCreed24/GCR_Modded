# GC2 color calibration — sample-driven next milestone

Do not adjust the 79 existing stock routes based on guesswork. Current JPEG grades work in display-referred ISP RGB; the preview receives NV21 and approximates the same look. These samples will let us separate the GC2's ISP/white balance from the film recipes. No RAW, special chart purchase, app update, or firmware changes required for this first pass.

## Start here: one finished Film Lab roll

The easiest first diagnostic is a v2 roll backup containing **both negatives and developed photographs from the same exposures**. Use **Film lab / archive → select a roll → Back up roll ZIP** on a finished, developed roll with negatives retained. A short existing roll of 3–5 representative frames is sufficient to start; there is no need to fill another 36-frame roll. Do not delete negatives. The backup may contain private photos and EXIF location data; share only a roll you are comfortable sharing. Upload the ZIP unchanged, not a contact sheet. This removes differences in exposure or auto-WB between separately taken photos. It measures the grade relative to the original ISP JPEG, not absolute sensor or film accuracy.

On a workstation (optional; the camera does not run this tool):

```powershell
cd camera-app
python -m pip install Pillow numpy
python tools/analyze_roll_color.py "C:\path\to\roll-backup.zip" --output roll-color-report.json
python -m unittest discover -s tools -p test_roll_color.py -v
```

The analysis verifies v2 per-image hashes and manifest membership, reads JPEGs without extracting the archive, accounts for EXIF orientation, and reports sampled display-RGB luma percentiles, near-neutral shifts, tone-bin changes and channel clipping. It skips frames missing either photo and rejects inconsistent dimensions or embedded ICC profiles rather than silently comparing incompatible pixel values. Date-imprinted frames exclude the lower 15% for statistics; this is a conservative crop, not restoration. The report does not include photo pixels or capture IDs. It never writes into the backup or overwrites an existing report. It is not a backup-restoration validator. Five indoor Gold 200 pairs have been analyzed. The [print prototype](GC2-PRINT-TONE-PROTOTYPE.md) is available for A/B testing in RC3. The analyzer still expects original Gold 200 for its default comparison. Daylight comparisons and direct preview measurements are still open. The general analyzer accepts other v2 rolls. The prototype’s optional `--gold-roll` mode requires the default Gold 200 recipe with grain 1 and no date imprint.

## Additional sample set (approximately 12 photos)

1. RAW off; ordinary digital mode; Standard, default neutral settings, full resolution. Use a fixed zoom and stable position; no date imprint or custom recipe. A gray card or plain neutral white paper alongside a few familiar colored objects is enough for an exploratory comparison; a known color chart is optional and needed for quantified color error.
2. In diffuse daylight, take a Standard photo, then the exact same scene with Kodak Gold 200 and a B&W stock. Use the same lighting, focus, exposure and white balance where the app allows it; record settings. Avoid clipping the white target.
3. Repeat indoors under a warm light (three photos). If possible use a fixed white balance or record Auto/kelvin; do not assume the indoor color difference is a sensor defect.
4. Repeat with outdoor foliage/sky and a scene containing a bright highlight and dark shadow (three photos per scene). A stationary scene is ideal. Include a skin-tone subject only if you have permission to share.
5. Optional: capture a photo of the live preview using another camera for a subjective comparison only. Screen photos include the other camera's exposure, gamut and white balance; they cannot establish pixel-level equivalence. Use the app's same-frame proof where available.

## Deliver
Upload the original full-resolution JPEGs, ideally grouped by lighting/scene; do not screenshot or export through a filter. Preserve EXIF if comfortable; turn geotag off before taking samples if location is private. Note which stock, scene, WB, exposure mode and any changed settings. If you already have a developed roll and its original ISP JPEGs, matching pairs are useful too. A ZIP of originals is fine; don't delete negatives to collect samples.

## Analysis and acceptance
Compare tonal separation, neutral-axis RGB, white balance, clipped channels and contrast using paired same-scene samples. A calibrated chart with known lighting/reference values is needed for quantitative colorimetric calibration; everyday photographs only support subjective/tone diagnostics. Distinguish display RGB and ISP behavior from sensor response. Preserve old recipe IDs and existing default grades; propose opt-in revisions with preview/final consistency checks and before/after images before changing any saved look. No claim of measured film accuracy or RAW sensor recovery.

## Source review and later measurements

- `app/src/main/java/com/simoneluconi/gccamera/storage/RollExport.kt`: v2 archive carries the same-exposure original and developed JPEGs, frame identity and hashes.
- `gccore/src/film.cpp`: preview conversion assumes limited-range BT.601 NV21. NV21 alone specifies chroma layout, not matrix/range; the current legacy HAL advertises NV21, but there is not yet direct hardware measurement proving the matrix or range. Do not change it speculatively.
- `gccore/src/film_jpeg.cpp`: JPEG decode requests RGB; this ISP-rendered path does not establish a reference for unprocessed sensor color.
- Same-exposure JPEG comparison measures grading; preview-to-JPEG agreement separately requires a controlled scene with captured preview pixels, stable settings and a corresponding original. A known target under controlled light is required to quantify actual color accuracy.

The first stage is host-only tooling. Existing camera app version, film catalog and renderer behavior are unchanged.
