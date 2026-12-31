# GC Daylight · v1.17 alpha 1

Version code 41. Use the [Windows update guide](GC-CAMERA-FILMS-USER-GUIDE.md).
Wait for writes to finish and keep important backups off-camera. An in-place
update keeps the package and signing setup. Older builds lack bases 98–100.
Keep this version or newer for any recipes or roll backups using them.

## Try one scene

In digital mode with RAW off, open **Stocks → Find** and search **GC Daylight**.
Keep any already-loaded roll intact and test once it is finished. Select
a variant and open **Info**. A is its GC Print parent and B is GC Daylight
from the same camera frame. An explicit pin takes priority. To remove one,
tap **Reset A**, go back and reopen Info. Use **Resample** to see another scene.
Choose the previous stock again to return to its original rendering.

| Variant | Parent → new base | What to look for |
|---|---|---|
| Kodak Gold 200 GC Daylight | 88 → 98 | Lifted shade and brighter whites, with amber warmth and a deeper blue sky. Check white fabric and sunlit walls. |
| Kodak Portra 400 GC Daylight | 84 → 99 | Lighter low midtones and less orange saturation. Compare faces in open shade. |
| Fujifilm C200 GC Daylight | 90 → 100 | Cooler yellow-greens and quieter bright midtones. Look at grass, leaves and pale skies. |

For final JPEGs take the print and daylight pair without moving, using
the same exposure and white balance. Compare skin, foliage, shadows and
bright texture. The Daylight name does not force a white balance setting.
This is a creative trial. There is no measured outdoor or emulsion match.

## Reproducibility

The three grades are computed offline in [daylight_luts.py](tools/daylight_luts.py).
Each takes a GC Print table, computes tone offsets from encoded RGB luma
and adds hue-dependent changes to the 13³ knots. The common offset is
bounded to leave room for grain. The same lookup path serves live preview,
proof, digital JPEG and Film Lab. There is no new per-pixel processing stage.
The previous 93 tables are locked by SHA-256. The additional decoded tables
occupy 19,773 bytes before native packing. See [attribution](app/src/main/assets/film_luts/NOTICE.txt).

| Neutral input | Gold Print → Daylight | Portra Print → Daylight | C200 Print → Daylight |
|---|---|---|---|
| 0 | 13.79 → 13.79 | 14.00 → 14.00 | 13.23 → 13.23 |
| 128 | 128.00 → 128.00 | 123.72 → 128.72 | 141.07 → 135.07 |
| 255 | 227.72 → 234.72 | 225.86 → 230.86 | 231.36 → 230.36 |

Values are interpolated RGB8 luma proxies before grain and encoding.
Brighter whites cannot recover detail lost to ISP clipping.
Run `python tools/pack_film_luts.py --existing --check` and
`python -m unittest discover -s tools -p "test_*.py"` from camera-app.
