# GC Camera Films v1.16-rc5 · field trial

Code 40 for EK-GC200. Update in place using the [Windows guide](GC-CAMERA-FILMS-USER-GUIDE.md).
Back up important rolls off-camera and wait for all writes to finish first.
The three new switches default to off. Stock tables, recipes, JPEG grading,
roll schema and development are unchanged.

## Shooting controls

| Menu | Behavior | Check on GC2 |
|---|---|---|
| Display → Fine focus preview | After a successful physical half-press lock, try 960×720 for up to two seconds starting 300 ms after lock. Requires a software look, RAW off and no save. | Hold over fine print for three seconds. Compare sharpness and shutter delay with the switch off. |
| Image → Quick second shot | Allow one additional single digital film JPEG while one eligible save is pending. Processing stays serial. | Shoot two distinct scenes as soon as live preview returns. Check both files, order, grade and thumbnails. A further request while two are pending should be refused. |
| Display → Economy preview | Space software renders at least 125 ms apart outside AF and half-press. The camera feed continues running. | Compare five minutes unplugged at the same brightness, stock, lighting and zoom. Check responsiveness and battery use. |

Fine focus returns to 480×360 on slow renders (40 ms at 480 or 90 ms at 960),
failure, expiry or saving. Release restores adaptive sizing. A slow first
960 frame can delay key handling. The extra reusable pixel array and bitmap
use about 5.3 MiB combined, excluding JNI or graphics copies. Turn fine focus
off if the shutter feels slower. The default skips hidden histogram work
outside manual exposure. Verify that enabling a histogram and using the
manual exposure meter still work.

Quick second shot requires at least 48 MiB estimated Java heap headroom
and 64 MiB free on the destination. The preceding single software JPEG must
be at most 16 MiB on input. RAW, brackets, loaded rolls and lab work never
use this shortcut. Queued bytes are in memory until written. Wait for saves
to finish before powering off or ejecting the card. The camera can refuse
a press before preview restarts. This option cannot speed up JPEG encoding.

## Roll and regression checks

The cartridge shows the next frame and how many exposures remain, including
that frame. The finder counter counts committed negatives. During a write
look for Saving negative and WAIT on a manual lever. After commit, wind
right once or continue automatically. Check LAST FRAME after 35 and the
Film lab confirmation at 36 while the app stays open. Development remains
manual. Do not finish a valued roll early for this test.

Verify Standard, a color stock and B&W, zoom, touch focus and camera reopen.
Use a new test roll only if no roll is already loaded. Keep existing backups.
The thermal HAL was unavailable in prior diagnostics. Zero alone does not
establish a temperature or demonstrate power savings.

## Verification

From camera-app in PowerShell with SDK and JDK configured, run

```powershell
.\gradlew.bat :app:testFilmTrialUnitTest --tests "*FinderWorkTest" --tests "*FilmSaveQueueTest" --tests "*FilmPreviewQualityTest"
```

For optional diagnostics, use the SDK platform-tools adb executable and
`logcat -d -s GcFilm GcRoll`. The first detail bitmap allocation logs
`focusDetail=960x720`. Look for `detailFallback` on a slow render.
`followUp=requested` indicates admission, `writerPending=2` indicates overlap,
and two separate `published=true` entries should be checked against both files.
No target-device performance or battery improvement has been measured yet.

## Guided session

From `camera-app` in PowerShell, run `.\tools\gc2-build.ps1 -Verify -Install`
if RC5 is not installed. The optional `-Verify` switch adds the filmTrial
unit tests to the build. A failed Gradle invocation stops before installation.
Use `-Verify` alone to test and build without installing.

Open GC Camera Films and select a software film stock. For a loaded roll,
keep the locked selection and skip the digital pair. With USB connected run

```powershell
.\tools\gc2-field-check.ps1
```

Follow the prompts. Leave the app running until you press Enter. Both helpers
accept `-Adb` and `-Serial` and require the companion `gc2-device.ps1` file.
To check the parser offline use `.\tools\gc2-field-check.ps1 -SelfTest`.

The field check reads the installed version, clock, process ID and filtered
logs. It prints counts without saving log files, clearing logs or opening
photos. Only entries from the selected process starting at the next whole
camera-clock second are counted. Keep the session short and the clock steady.
A process restart requires a new run. No observations means inconclusive.

Normal and economy rates divide rendered frames by total reported window
time, excluding windows flagged as saving or half-held. These are software
render rates. Display cadence, battery savings, focus accuracy and image
quality require separate observation. A detail allocation can occur once
and be reused. Two pending entries can be transient. Neither a request
nor a publication log proves that a particular photo was preserved.
Check the two digital files visually after both writes complete.
