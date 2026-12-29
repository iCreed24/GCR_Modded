# GC Camera Films v1.16-alpha12 — illuminated optical finder

Version code 32; same filmTrial package. Original optical-finder-inspired design, not a replica.
* Classic SLR replaces the top status bar with a 28dp illuminated bottom instrument strip. Green (default), amber and red illumination in Settings → Display, separate from olive/amber exposure LCD.
* Frame-fit the native SurfaceView, graded preview, review and AF overlay to one exact 4:3 rectangle. Preserve all scene pixels; small matte margins are deliberate. All four orientation quarter turns reserve the band at the user's bottom. Technical/Minimal retain the previous top status and zoom display.
* Real AF callbacks drive the in-focus dot, AF activity and failure. Actual focal length and recorded roll count (or estimated remaining digital exposures) use segmented digits. Zoom positions show a temporary scale; compensation, meter and actual shutter/aperture appear during relevant interaction if space permits. Storage and battery warnings retain priority; manual advance, pending recovery and end-of-roll states are shown. No fake optical distance/flash-ready indication.
* Optional centre metering guide appears only with centre metering selected; not an assertion of the exact ISP metering footprint. Blackout on actual shutter callback; no changes to capture, JPEG processing or roll review gates. Normal last-shot and raised-flash buttons move into the strip, not onto the image.
* Existing right-hand controls and instrument remain intact.

Host tests: roll safety/schema/model, nominal layout and resources, 36 actual pure-Java finder geometry cases (three sizes, three strip heights, four turns). Android SDK and GC2 unavailable. Verify preview alignment/AF touch mapping, all four orientations, actual surface continuity, colors, contextual focus and zoom, manual roll/normal last review, raised flash, low battery/space and Technical/Minimal. No firmware flash or uninstall.
