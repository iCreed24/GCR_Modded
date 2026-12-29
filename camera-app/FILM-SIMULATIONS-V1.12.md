# GC Camera Films v1.12 — complete dedicated film rendering catalog

App-only, versionCode 18 / 0.1.0-films-v1.12.
EK-GC200 test target. No firmware, HAL, kernel, RAW or capture algorithm changes.

## Coverage

79 selectable stocks as before, now all using dedicated 13³ tables:
59 unchanged credited G'MIC LUTs, six independent GC display-RGB
models, 14 adapted spectrally derived tables. No new stock menu entries.

| Base ID | Stock | Source |
|---|---|---|
| 64 | Fujicolor Superia 400 | Original GC model |
| 65 | Fujichrome Velvia 50 | Original GC model |
| 66 | Ilford HP5 Plus 400 | Original GC mono model |
| 67 | Kodak Tri-X 400 | Original GC mono model |
| 68 | CineStill 800T | Original GC model |
| 69 | CineStill 400T | Original GC model |
| 70 | Kodak Portra 400 | Adapted spectral table |
| 71 | Kodak Portra 800 Push 1 | Adapted spectral table |
| 72 | Kodak Portra 800 Push 2 | Adapted spectral table |
| 73 | Kodak Ektar 100 | Adapted spectral table |
| 74 | Kodak Gold 200 | Adapted spectral table |
| 75 | Kodak UltraMax 400 | Adapted spectral table |
| 76 | Fujifilm C200 | Adapted spectral table |
| 77 | Fujifilm X-TRA 400 | Adapted spectral table |
| 78 | Kodak Ektachrome E100 | Adapted spectral table |
| 79 | Kodak Vision3 50D | Adapted spectral table |
| 80 | Kodak Vision3 200T | Adapted spectral table |
| 81 | Kodak Vision3 250D | Adapted spectral table |
| 82 | Kodak Vision3 500T | Adapted spectral table |
| 83 | Kodak Verita 200D | Adapted spectral table |

The original six are independent artistic math/curve choices, not
measured film or copied M-Film RAW models. Grain and user's camera WB
remain independent. No halation/bloom or new grain algorithms yet
(v1.13). Box ISO is descriptive, not sensor ISO. New models appear
on the shelf as MODEL; adapted profiles as SPECTRAL; credited G'MIC
as LUT. Info proof identifies the grade provenance.

Saved personal recipes and base IDs 0–63 are unchanged; reselecting a
catalog stock uses its new dedicated base. The 79 stock IDs are stable.
Back up before downgrading: exported recipe bases 64–83 require v1.12
or newer. Legacy stock approximations remain as initialization fallbacks.
No policy change to adaptive preview, double buffering or JPEG workers.

## Spectral source and adaptation

The supplied M-Film archive contained all 14 needed 33³ RGB8 .tab
files. Sizes (107811 bytes per file) and SHA-256 all matched the pinned
M-Film commit a1bae2d4a498f07b3eb95ec861e177e3c18bdcef, manifest
ml-dev/films/spektra.sha256. Source is derived from spektrafilm by
Andrea Volpato at 3bb2c2d2801ff68b92019cf1dbcbb133d60832bc, CC BY-SA 4.0,
modified by the M-Film project and GC Camera Films. Unchanged upstream
license, M-Film changelog and GC modifications ship in film_luts assets.
No spektrafilm execution or GPL-3 program is embedded.

The source tables are Cineon-input, display-sRGB output. Applying them
directly to finished JPEG RGB would be incorrect. At packaging time
we approximate reverse display sRGB transfer (not a measured ISP
inverse), encode to Cineon code (black 95, linear white 685), trilinearly
evaluate the source table, resample onto a 13³ display-RGB grid and
round to 8-bit output. No scene exposure recovery or new EV is added.
The GC2 ISP has already clipped/tonemapped the input, and its true
transfer and white balance are not measured. These are *adapted* film
models, not identical to Canon's RAW development; the slides and
negatives retain their printed/scanned contrast, including lower white
points. Device testing and calibration are still required (v1.14).

Six other M-Film spectral models have pre-existing G'MIC alternatives
(Portra 160/800, Pro 400H, Velvia 100, Provia 100F and Kodachrome 64).
They are deliberately unchanged for compatibility. No replacement
or additional alternate IDs for these six in v1.12.

## Data and performance

79 × 6591 = 520689 decoded RGB8 bytes; +131820 bytes relative to v1.11.2.
Raw + packed LUT structures are bounded; approximately 2.0 MiB total.
The renderer still selects one 13³ table per grade, so no additional
per-pixel algorithmic work. Startup cost and GC2 performance must be
measured rather than inferred from host results.

## Verification

- All 14 source checksums verified against the pinned manifest. Prior
  59 installed data checksum and chunk names unchanged.
- Reproduction of compiled tables from verified inputs, packed-only
  check, five Python tests pass. Six independent models, two true mono.
- Sampled 2000 deterministic RGB points per spectral table and compared
  runtime-style 13³ fixed-point tetrahedral interpolation with direct
  33³ trilinear evaluation after the same approximate input transform.
  Mean absolute channel error 0.44–0.64 of 255; each table's 95th
  percentile 1.1–1.8; worst sampled channel error 7.4 (Portra 800 Push 2).
  This verifies resampling quality, not physical film accuracy.
- Native host regression covers all 79 LUTs, original and edited
  recipes, both preview steps. Android/Kotlin build and GC2 JPEG
  output remain to be verified; host native checks exclude JPEG codec
  integration here (matching host libjpeg development headers unavailable).

Regenerate from verified archive and existing immutable G'MIC assets:

```sh
python tools/pack_film_luts.py --existing --spectral /path/to/mfilm/ml-dev/films/spektra --check
python tools/pack_film_luts.py --existing --check
python -m unittest discover -s tools -p test_film_models.py
```

## GC2 acceptance

Normal side-by-side filmTrial install, RAW off. Verify startup
stockLutsReady=true lutCount=79; try Portra 400, Gold 200, Ektar 100,
Vision3 500T, Velvia 50, HP5, Tri-X, CineStill 800T plus Standard and
an existing LUT. Check the proof Info labels, live and final color,
B&W JPEG output, save success, switching, zoom/focus, favorites and
custom recipe persistence. Use fixed lighting for comparisons, and
share representative JPEGs (especially daylight and night) for color
calibration. No firmware flash.
