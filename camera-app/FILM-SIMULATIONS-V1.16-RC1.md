# GC Camera Films v1.16-rc1 — daily-use release candidate

Version code 36; application ID unchanged. Alpha14 design and alpha15 camera/film behavior are retained. User reports current stability is fine and wants to move forward. Alpha15 device diagnostics confirm five regular photographs and five negatives/developed JPEGs, camera release/reopen, and no observed crashes in supplied filtered logs. This is a personal daily-use candidate, not an exhaustive stable certification.

Release consolidation only: add the personal user guide, Windows build/in-place install helper with device/authorization checks, source/dependency inventory and a sample-driven GC2 color calibration protocol. No new image processing, app layout, storage schema or firmware changes. No APK distribution or GitHub Release.

Host: existing 114 host assertions rerun; Android SDK/PowerShell/camera not available in this environment. Build and installer script need execution on the owner's Windows PC; the alpha15 app code already ran on the device. Keep full 36-frame, interrupted development, backup/restore and comparative battery/memory acceptance open as normal-use follow-up; thermal HAL unavailable on current firmware. No forced downgrade, uninstall or data clear. Next: real GC2 Standard/film pairs under controlled lighting, then any opt-in calibration refinement.
