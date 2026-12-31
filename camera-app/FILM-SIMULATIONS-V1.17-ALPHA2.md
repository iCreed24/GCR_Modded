# GC Select · v1.17 alpha 2

One opt-in trial for tone, color and film texture. Code 42, same app package.
Use the [Windows guide](GC-CAMERA-FILMS-USER-GUIDE.md) and finish saves before updating.
Keep backups off camera. Prior builds cannot interpret Select recipes or roll
backups containing bases 101–104. No existing roll or recipe is migrated.

## Compare on the camera

In digital mode, turn RAW off and open **Stocks → Find → GC Select**.
If a roll is loaded, keep it intact and try this after finishing the roll.
Select a stock and open **Info**. A and B use one camera frame. A defaults
to the earlier grade below, B to Select. An explicit pin takes precedence.
To restore the automatic reference, tap **Reset A**, go back and reopen Info.
For the previous rendering choose the earlier grade directly.

| Select stock | A / B | Intended use and texture |
|---|---|---|
| Kodak Gold 200 | Daylight 98 / 101 | Warm sunlight, more distinct blues, medium grain, mild red halation and bloom |
| Kodak Portra 400 | Daylight 99 / 102 | Open shade, restrained oranges, fine grain, slight diffusion and bloom |
| Fujifilm C200 | Daylight 100 / 103 | Foliage and clouds, stronger green separation, light grain and mild halation |
| Kodak Vision3 500T | GC Print 96 / 104 | Mixed light, lower shadow chroma, coarser grain and stronger halation around lamps |

The same native effects serve preview, immediate JPEG and deferred development.
Grain uses the dimensions of each output. Check a saved JPEG at full size to
judge texture. Spatial effects add processing and use a reduced-resolution
analysis pass during JPEG development. Expect possible extra time and power
use on the GC2. In **Customize**, turn grain, halation, bloom and softness
to zero to isolate the tone curve. Save separately to retain that version.

## Color checks

The [generator](tools/select_luts.py) bakes a smooth shadow lift, compressed
highlights and brightness-dependent saturation into RGB8 tables. A smooth
orange hue weight affects warm objects too. No face detection or sensor WB
changes. Near-white colors lose residual tint. Already clipped detail cannot
be reconstructed. The 96 prior tables retain their exact digest and IDs.
Select uses midtone-weighted luminance grain with offset coarse samples and
a smooth bright-source threshold for glow. Texture settings are included
in existing version 2 recipe serialization.

Run `python tools/pack_film_luts.py --existing --check` and
`python -m unittest discover -s tools -p "test_*.py"` from camera-app.
The native film test exercises the four presets at all three finder sizes
and compares single and parallel JPEG bytes at 4608×3456.
See the [table credits](app/src/main/assets/film_luts/NOTICE.txt).

For field calibration, compare the same subject with fixed exposure, white
balance and framing. Include neutral paper or a gray card, a face in open
shade, green leaves, a bright sky at sunset and lamps against darkness.
Check for waxy detail, orange casts, edge glow and blocked shadows. Use
[paired roll backups](GC2-COLOR-CALIBRATION-SAMPLES.md) for a same-exposure
comparison. Different shots with Auto WB can change independently of the
grade. No measured film accuracy or outdoor calibration is claimed.
