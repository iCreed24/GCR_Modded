# GC Camera Films v1.16-alpha14 — spring-return film wind

Version code 34; same filmTrial package. A focused follow-up to the approved alpha13 interface.

* The existing 42dp manual-advance control under the film cartridge is now a recessed rightward slider with an amber ridged thumb, visible travel and a short spring return. The stock selector remains a tap control.
* Complete the stroke and release to advance exactly once. A tap, leftward stroke, short stroke, reversal before release, cross-axis drag, multitouch, rotation during a stroke or cancelled touch does not advance. Direction follows the camera's rotated labels; accessibility and keyboard click actions remain available.
* Existing READY/WIND/WAIT states, guard checks, capture gating, persistence and successful-advance haptic are unchanged. The slider is hidden on automatic advance and disabled when no manual advance is due or while a negative is pending. Existing menu-based winding remains available.

Host checks: 30 gesture decisions, 16 roll safety decisions, 36 finder geometry cases, 9 layout/resources, 5 schema and 5 model checks (101 total). Android SDK and physical GC2 unavailable: verify build and thumb feel, partial/reversed gestures, manual versus automatic roll, and save/pending transitions. No firmware flash or app reinstall needed; update APK in place.
