# GC Camera Films v1.16-alpha10 — compact instrument / optical finder

Version code 30, filmTrial package `com.simoneluconi.gccamera.films`. App-only update.
User photographed alpha9 running on GC2 and liked the instrument appearance, but requested a smaller LCD, a less Android-like viewfinder and controls that fit the SLR design.

## Changes
* Exposure-only 122dp LCD for shutter/aperture/ISO/EV; separate loaded-film cartridge above it. Both LCD palettes remain available; film/roll label and advance state are unchanged.
* Individual recessed circular mode keys with active brass ring; existing mode mapping and touch targets. FN/MENU become bevelled push keys with pressed/focus feedback; existing click/long-click and rotation remain.
* Keep the adjustment wheel area stable as availability changes. Reserve at least 50dp at the nominal 360dp GC2 height even for a manual-advance roll; blank when no adjustment is available.
* Classic SLR HUD now uses edge-only composition marks for the configured thirds/golden grid, a quiet idle centre reticle, short levelling ticks and a thin monochrome status strip. Technical HUD retains full grid and clock/Wi-Fi; Minimal still hides grid/level. Battery, charge, format, storage, OIS/GPS status remain available as appropriate. No changes to actual AF or exposure metering.
* Focal-length text and a graduated zoom ruler replace the rounded pill. Thumbnail, flash, face and warning frames are square or low-profile. No change to photo framing, zoom, saving, processing or roll data.

## Verification and acceptance
Host roll/schema/model/safety tests and static XML/layout checks. Android SDK and hardware unavailable here: build and test on GC2. Verify both LCD palettes, all modes, touch/drag, manual advance, portrait rotation, bright scenes, full vs edge grid in Technical vs Classic, Minimal, focus confirmation, zoom, warnings, flash, and roll review rules. In particular confirm wheel size and small status text on device; compact layout is designed for 360dp landscape height. No uninstall or firmware flash.
