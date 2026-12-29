# GC Camera Films v1.16-alpha9 — reflective instrument

Version code 29, filmTrial application ID `com.simoneluconi.gccamera.films`.
Original instrument styling inspired by classic SLR top-panel displays. App-only update.

## Changes
- One right-hand LCD surface with film stock, real roll status/counter, shutter, aperture, ISO and exposure scale. No new exposure data or different meter behavior.
- Seven-segment drawing for numeric readouts, including fractions, aperture and seconds; text fallback for AUTO, localized nonnumeric values and narrow rotated exposure rows.
- Film heading is a touch target for the existing library. The selected exposure row is marked directly on the display; tap/drag and shared wheel mechanics remain.
- Hide the unneeded wheel when no exposure parameter can be adjusted; keep the manual advance lever and PASM/Fn/settings outside the LCD. Film preview, capture and lab are unchanged.
- Settings → Display → Instrument LCD offers Reflective olive (default) or Amber backlight. This changes rendered colors, not the physical LCD backlight.

## Verification
Host roll-schema and film-model tests (5 each), 16 roll-safety cases, and four layout/resource tests. Layout test models a nominal 360dp shooting screen; actual device measurement is still needed. Android SDK/build and physical tests are not available here.

Test on the existing filmTrial install: compare olive/amber in bright and dim conditions; select film from the right panel; verify Auto readouts and P/A/S/M row selection/wheel/EV adjustment, upright/rotated labels, manual roll advance/36-frame counter and correct lab capture/development. Check that the compact wheel remains usable with manual advance enabled and report any clipped text. No uninstall, data reset or firmware flashing required.
