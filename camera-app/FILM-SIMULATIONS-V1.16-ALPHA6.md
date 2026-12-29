# GC Camera Films v1.16-alpha6 — SLR visual pass
App version 0.1.0-films-v1.16-alpha6, versionCode 25, filmTrial package unchanged.

## Changes
- Loaded stock cartridge is the first control in the thumb-side panel, with current roll progress. Optional manual advance uses a separate mechanical lever graphic and its existing ready/pending state.
- Dedicated charcoal, ivory and amber shooting palette, independent of the settings theme; recessed exposure register, tactile dial, exposure scale and dark status bar.
- Existing 4:3 live image, mode selection, wheel, exposure rows, Fn, settings, zoom and physical shutter mappings remain. No native image pipeline, roll schema, negative storage, capture or development change.
- The right-side shelf uses a darker film frame with amber edge/perforations, stock badges and more compact rows. Quick Load, catalog filters, favorites, recipes and the existing selection flow remain.
- The lab archive shows roll name, stock, exposure count and development state without revealing pictures. Previous/More rolls retain bounded pagination. Developed filmstrip uses perforated frames; fullscreen and the five-thumbnail decode bound are unchanged.

## Validation
Host schema (5), film model (5), roll safety (16 decisions) and XML parse/required control ordering checks passed. Android compilation and physical GC2 layout validation are not available in the host environment.

## Device acceptance
Install over alpha5 (do not uninstall or clear the app's data). Check landscape first; rotate both ways and upside down, including manual advance with a long stock name and a pending save. Test all mode/EV/wheel controls in Auto and P/A/S/M, shelf filters/favorites and selection, load a short disposable roll in manual mode, finish/develop it, then open archive, strip and fullscreen. Confirm existing rolls remain intact, no review before development, no input or preview regressions. Compare screenshots in both settings themes. Verify archive pagination with >40 rolls when available. Actual display readability and touch spacing are pending. No firmware flashing required.

## Alpha6.1 build hotfix
Version code 26, suffix `films-v1.16-alpha6.1`. The user reported Kotlin compilation failing at FilmLab.kt:327 because the public SDK does not expose O_DIRECTORY. Use public Os.open(O_RDONLY), verify the opened descriptor with Os.fstat and OsConstants.S_ISDIR, then retain best-effort directory fsync with descriptor closure. No schema, UI, ABI or capture workflow changes. Host safety/schema/model checks pass; Android build retry and device verification pending. The 32-bit ABI warning is expected for this sideloaded GC2 trial.
