# GC Camera Films v1.13 — analog film characteristics

App-only trial for EK-GC200, versionCode 19. The existing 79 stock color
profiles and old recipe rendering are unchanged. In the right-side film
shelf choose a stock, Info/Customize (or edit a saved recipe), then scroll
past Grain for the new controls. Save the recipe and load it to shoot.

- Grain character: Legacy or Organic; Organic uses the existing 0–4 Grain
  strength, with two scales of deterministic monochromatic noise and less
  noise in shadows/highlights than midtones.
- Halation 0–4: warm highlight spill around bright objects.
- Highlight bloom 0–4: wider neutral highlight glow.
- Diffusion softness 0–4: subtle low-frequency blend.
- Vignette 0–4: gradual corner shading.
- All new controls default off. Existing stock defaults are intentionally
  unchanged until GC2 image/performance tests; choose any combination.

## Implementation and compatibility

`gccore/src/film_effects.h` analyzes exposure-derived brightness and
optionally grade-derived RGB on an aspect-preserving grid up to 192².
The JPEG codec uses a 1/8-scale scanline prepass only for spatial effects,
then the existing stripe-based full-resolution grade. The shared immutable
mask prevents stripe-edge discontinuity; grayscale output stays grayscale.
Fixed effect workspace approximately 350 KiB per active render, with no
full-resolution RGB allocation. Grain and vignette need no JPEG prepass.
Effects use display-referred RGB, not sensor-linear or emulsion physics.
NV21 preview and scaled JPEG analysis differ; grain and highlight diffusion
are approximations, not exact preview pixel matches. Spatial glow strength
depends on scene and exposure; preview may use adaptive resolution.

`FilmRecipe.kt`, `RecipeStore.kt`, JNI and XMP support schema 2 with these
five settings. Legacy schema 1 imports and preferences default all new
settings to zero; effect-free recipes are still exported as schema 1.
Before downgrading to an older APK, export analog recipes; older versions
cannot import schema 2. Normal upgrade uses the same package and settings.

## Acceptance

Host native tests cover existing recipe/LUT parity, deterministic grain,
luminance weighting, monochrome, vignette, softness, glow and invalid
settings. JPEG regression includes combined effects on a 4608×3456 image,
thumbnail and serial/parallel equivalence. Run with the existing stock
asset binary. Android/Kotlin/RTE and real-device acceptance require user
testing; do not infer GC2 latency from host codec builds.

On the GC2 with RAW off:
1. Test Standard, an unchanged stock, and a prior saved recipe. Verify
   preview, JPEG, physical shutter, focus and zoom.
2. Customize CineStill 800T: halation 2, bloom 1, organic grain 2, softness
   1 and vignette 1. Take matched shots with effects disabled/enabled at
   fixed exposure, lighting and zoom; look for natural highlight spill.
3. Try HP5 with the same effects and verify no colored output. Test bright
   windows/night lamps, uniform gray, and fine detail. Inspect large JPEGs
   for clipping, halos at stripe boundaries and preview/JPEG agreement.
4. Reopen, switch, export/import and reload the recipe. Confirm all controls
   persist. Compare preview FPS, grade time/decode time, total save and
   thermal status with effects off versus on. Test at least five captures.
5. Capture v1.12 outstanding catalog validation as well; next release is
   v1.14 color science and calibration, after device acceptance.

No firmware, kernel, HAL, RAW workflow or stock LUT data changes.
