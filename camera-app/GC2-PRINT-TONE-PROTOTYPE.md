> **RC3 update** — The following research describes the earlier offline stage. [RC3](FILM-SIMULATIONS-V1.16-RC3.md) now exposes the exact candidate as base 88 and 13 related trial variants. The audit script now includes all 93 tables. Original grades remain unchanged.

# GC2 print-tone research (host only)

This is an experimental, optional output-rendering study, not sensor or emulsion
calibration. The app, original stock IDs, existing roll recipes and asset bytes
are unchanged. Do not ship this variant until visual/device validation. The
source Gold 200 spectral table is derived from spektrafilm by Andrea Volpato
via M-Film (CC BY-SA 4.0); retain its attribution and license for any derived
table, as documented in the shipped film_luts notices.

## Reproduce

From camera-app:

```powershell
python -m pip install numpy Pillow
python tools/audit_print_luts.py --output catalog-audit.json
python tools/audit_print_luts.py --gold-roll "C:\path\to\gold-backup.zip" --output gold-evaluation.json
python -m unittest discover -s tools -p "test_*.py"
python tools/pack_film_luts.py --existing --check
```

The optional roll input accepts a verified v2 archive of unmodified Gold 200
(recipe base 74, grain 1, date imprint disabled); the paired analyzer verifies
hashes, membership, dimensions and orientation first. Reports contain numeric
statistics, catalog identifiers and table hashes, not photographs or capture
IDs. Output reports never overwrite an existing file. Do not commit private
rolls or their diagnostics to a public repository.

## Catalog findings

All 79 shipped LUTs (13^3 RGB8 knots) were verified against the existing packed
legacy digest or individual generated asset SHA-256 before analysis. The
neutral ramp is evaluated using the integer tetrahedral rule in
`gccore/src/film_lut.h`, not guessed from filenames or film stock metadata.

| Source | Count | Neutral black range | Neutral white range | Neutral white <=215 | LUTs with >=254 channel at any knot |
|---|---:|---:|---:|---:|---:|
| G'MIC | 59 | 2.00–25.87 | 233.43–255.00 | 0 | 36 |
| GC original models | 6 | 0.14–9.16 | 247.70–254.78 | 0 | 2 |
| Adapted spectral | 14 | 1.00–15.36 | 201.86–212.07 | 14 | 0 |

All tested neutral ramps have no luma decrease greater than one code value.
These are synthetic display RGB measurements, not scene exposure ranges.
Knot clipping percentages are not clipping probabilities in photos and
intentional low contrast, color casts or clipping are not identified as defects.

The source-group distinction suggests investigating the adaptation of Cineon
input and spectral output in `tools/adapt_spectral_luts.py`. It does not prove an
incorrect transfer function, and does not justify automatically normalizing
14 distinct stock profiles. No changes to the other 78 stocks proposed here.

## Gold 200 print candidate

An additive, bounded RGB code-value remap is baked into a copy of the 13^3
table in memory. This preserves exact channel differences at each knot (not
perceptual saturation or hue); interpolation rounding introduces small errors.
It adds at most 24 code values, leaves the neutral black unchanged, and limits
the gain by available channel headroom, reserving eight code values for grain.
The target is a brighter print, not a measured film response. If adopted,
generate a distinct immutable asset/recipe ID or another explicit opt-in
profile; never alter the meaning of base 74 or redevelop historic rolls
with new defaults. Do not ship it yet.

| Neutral input | Existing RGB | Candidate RGB |
|---:|---|---|
| 0 | 12,14,17 | 12,14,17 |
| 64 | 32,34,31 | 38,40,37 |
| 128 | 114,114,114 | 128,128,128 |
| 192 | 174,176,176 | 196,197,198 |
| 255 | 203,204,203 | 227,228,227 |

Gold candidate white luma 227.72 (existing 203.72); candidate all-node
channel maxima (235,230,234), no new near-clipped knots. On a 33^3 uniform
RGB test grid (35,937 samples), baking versus applying the test remap after
existing interpolation has mean absolute channel error 0.23, 99th percentile
1 and maximum 2 code values. The candidate digest is
`3d57f1425636d56e84a20f7add46ddbf89dc8ca8e9d30790cf4ba157c14294a8`.
No second LUT lookup or per-pixel work is needed if ultimately shipped as a
single baked LUT; runtime speed and memory still need hardware confirmation.

The optional roll analysis applies existing and experimental LUTs to original
ISP JPEG pixels directly, so it does not grade an already graded photo. It
does not simulate grain, new JPEG encoding, preview NV21 or sensor response.
Use paired daylight and indoor exposures, include whites and skin/foliage,
compare with existing Gold, and confirm visual character, preview/final
consistency and timing before integration. No other stock changes without
individual evidence. No new APK or firmware update for this host-only stage.
