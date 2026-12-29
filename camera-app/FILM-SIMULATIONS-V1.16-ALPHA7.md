# GC Camera Films v1.16-alpha7 — camera-native menu redesign
Version 0.1.0-films-v1.16-alpha7 (versionCode 27).

## Changes
- Replace the Material3 settings tab bar with a right-side category rail, page title, compact ruled rows, squared physical-style switches and flat selection surfaces. Keep AndroidX preference persistence, six pages, list/multi-select/edit dialogs, permission gates and all existing preference keys/defaults. Respect the configured light/dark settings theme.
- Replace floating pill-shaped Fn selections with rectangular engraved controls and a visible amber selection outline.
- Introduce shared CameraMenu chrome: flat charcoal panels, ivory text, ruled list rows, amber header line and square actions. Film lab, archive, load film, recovery, backup/restore, contact sheet, recipe actions/rename/delete and confirmation dialogs use this chrome. Standard Android dialog controllers retain scrolling, accessibility, keyboard behavior, button callbacks, and dismissal.
- Stock category filters use the same choice panel rather than an Android popup. Recipe editor uses bordered fields, matching dropdown rows and rectangular stepped scale controls. Existing film shelf/negative screens retain their analog design.
- System file picker, permission UI, keyboard and Android settings are left to Android. Ordinary settings value dialogs retain the AndroidX controls with an AppCompat camera palette and square window frame.

## Validation
Host schema/model (10 tests) and Java storage safety (16 decisions) passed. All resource XML parses. Compared preference XML against the previous commit ignoring only layout/widget resource attributes; definitions, values, defaults, keys and dependencies are identical. No capture, render, LUT, roll schema or storage changes. The previous public-SDK directory sync hotfix remains. Android build and physical device visual/touch validation are pending.

## Device acceptance
Build/install without uninstalling. Exercise Settings across six categories, switches, dependent location age, theme changes, list and multi-select, editing and cancel/confirm. Verify Fn selected options, stock category/search, recipe slider/reset/save/cancel, load roll and manual advance, archive/details, confirmations (cancel first, use only disposable negatives for deletion), and contact sheet. Confirm physical camera keys cannot activate capture through camera menus; existing roll counts, recipes and photos survive an upgrade. Check at actual GC2 density: text wraps, long names, touch targets, button layout, scrolling and keyboard. Report screenshots of representative screens for refinement.
