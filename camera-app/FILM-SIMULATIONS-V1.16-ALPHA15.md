# GC Camera Films v1.16-alpha15 — stabilization trial

Version code 35. The user approved alpha14's visual design; no layout, film profile, capture format, database, or firmware changes. This is an acceptance candidate, not a stable certification.

## Changes
- During roll development the camera is requested to stop preview and release the lens, rather than running the ISP and graded preview in parallel with JPEG processing. The writer waits up to three seconds for the camera's pause acknowledgement, otherwise stops safely. Reopen only for a resumed, permitted Activity with a valid surface and sufficient battery. Development status and pause request are process-wide, so leaving/reopening the app does not lose the ability to see progress or pause.
- Before every frame, pause if requested by the user, battery is reported at 10% or lower (including weak charging), or Android reports severe or worse thermal status. Unsupported metrics are logged as unknown, not treated as errors. Finish the current frame's existing durable publication/DB commit before checking the next boundary. No negative deletion, artificial development delay, or auto-restart.
- Log actual frame verification/recovery/commit duration and boundary battery/thermal readings under GcRoll; separate planned pause from failed work. Rechecking prior frames on resume preserves monotonic UI progress. Development may continue in the background while the process/CPU is running; no new wake lock.
- Read-only PowerShell snapshot helper: tools/gc2-stability-snapshot.ps1. No root, no log clearing, no simulated battery, no storage deletion.

## GC2 acceptance checklist (use disposable, backed-up rolls)
1. Build and in-place install; record version. RAW off. Take five ordinary digital shots across Standard, B&W and a grain-heavy recipe. Include zoom, focus and app pause/resume; JPEGs and preview must agree. Confirm no capture failures.
2. Load a manual roll with date imprint, capture 36 frames over a normal session (include a restart between shots, and a partial swipe). Verify count increases only for a successful negative, shutter held before winding does not expose, film remains locked, no review, frame 36 automatically queues. Check no orphan files via roll diagnostics.
3. Load another automatic roll, take three frames, finish early, confirm no required swipe. Develop that small roll; verify no live preview or lens activity while developing, and preview returns after success. Develop the long roll, pause after a frame, exit/reopen app mid-development, resume. Confirm previously published frames are verified, not duplicated; final gallery count, EXIF/date, filmstrip and negatives all correct.
4. Export backup and check storage; confirm JPEGs exist before trying negative deletion on a separate disposable developed roll. Test restoration only from a backup on available storage, not on the only copy. Do not deliberately exhaust the battery or pull an SD card mid-write.
5. Capture baseline and post-session snapshots using the helper. For power, charge to a reasonable level, use fixed brightness/stock/scene and compare 10-minute unplugged sessions with comparable usage; briefly reconnect for the snapshots. Do not infer a percentage improvement from USB-charging readings or a single coarse battery percentage. Check memory, thermal, camera state and browsing after repeated shooting. Stop on overheating, low battery, or repeated errors.

## Host evidence
114 checks: 13 power/pause decisions and 101 previous roll safety, geometry, gesture, layout, schema and model checks. Android SDK, PowerShell and actual camera not available here. Need Android build, script execution and device test; native renderer unchanged. Do not mark stable until acceptance passes and open issues are triaged.
