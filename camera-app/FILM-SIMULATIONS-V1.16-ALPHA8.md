# GC Camera Films v1.16-alpha8 — on-camera visual refinement
Version 0.1.0-films-v1.16-alpha8, versionCode 28.

Based on the user's four alpha7 on-camera photos (shooting, Storage settings, Fn and custom recipe). The prior layout was rendering, but heavy borders, oversized inactive dial, clipped horizontal choices, and setup fields occupying most of the recipe editor reduced visual clarity. The photos do not establish exact display colors or complete functional acceptance.

- Remove the individual exposure readout borders; retain a ruled register and amber active value/index. Active PASM mode uses an amber underline instead of a solid tile; inactive wheel uses a subtle Auto readout. All exposure input and active-wheel geometry retained.
- Fn becomes a compact right-aligned list of current values: tap a row to expand all choices vertically, tap a choice to select and collapse. Only one row expands at a time. No horizontally clipped options. Same available choices, callbacks and capability gates. Portrait retains centered rotated menu.
- Recipe editor starts on Tone, with persistent Setup, Tone, Color and Texture pages. Setup retains name, base look, WB and limitations; Tone contains contrast/shadows/highlights; Color contains saturation/warmth/tint; Texture contains grain, organic mode, halation, bloom, softness and vignette. All twelve existing controls, original value indexes, ranges, live draft and reset/save/cancel remain.
- Settings keeps right-side navigation, but hides Android status/navigation bars when focused and reduces idle borders. Android system dialogs remain system-owned.
- No renderer, capture, storage, schema, stock or preference changes.

Host checks: five schema, five model, 16 storage decisions passed; XML parses; compared recipe index mapping and Fn option/callback source with alpha7. Android build and physical layout/touch validation still pending.

Test: build and install over existing filmTrial (do not uninstall/clear data). Verify Fn opening and expansion for all options, drive rebuild and stock selection; recipe page switches, every adjustment, save/reset/cancel and WB/base selection even after switching tabs; settings categories, system back/keyboard and theme; all shooting modes, manual advance, orientation and persisted rolls. Screenshots of revised Fn and recipe pages are most useful.
