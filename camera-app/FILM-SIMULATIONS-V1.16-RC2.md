# GC Camera Films v1.16-rc2 — launcher identity

Icon-only daily-use release candidate. No changes to capture, development,
camera UI, film recipes, storage/schema, permissions, native pipeline or
firmware. All 79 original LUT assets remain unchanged. The experimental
print-tone research remains host-only.

The user approved the champagne-metal SLR concept. The filmTrial launcher
now uses an original simplified vector camera with a dark charcoal background,
champagne body, brass ring, amber index and olive glass. The filmTrial adaptive
icon also declares a monochrome layer for themed launchers. No change to the
main variant's launcher artwork or either package identity.

Files:
- app/src/filmTrial/res/drawable/film_launcher_foreground.xml
- app/src/filmTrial/res/drawable/film_launcher_monochrome.xml
- app/src/filmTrial/res/mipmap-anydpi/ic_launcher.xml
- app/src/filmTrial/res/values/film_launcher.xml

The 108dp layer/viewport preserves the central adaptive safe area. Host preview
rendering of the actual vector paths under a circular center-72 mask at
192px/48px and the monochrome layer was visually checked. Host XML parsing
and existing Python checks passed. Android package compilation and actual GC2
launcher rendering still require local verification (no Android SDK available
in the research environment).

The shared Gradle default version code is 37 for all app variants. The
filmTrial suffix is `-films-v1.16-rc2`. Same package and signing
configuration as RC1. No uninstall, clearing app data or firmware update.
Finish storage operations and close the app before an update. Follow the
[Windows update guide](GC-CAMERA-FILMS-USER-GUIDE.md). RC2 adds no
new film processing features.
