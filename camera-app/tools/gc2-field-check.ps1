# Read-only RC5, Daylight, Select and Darkroom check. No app launch, log clearing, photo access or file writes.
[CmdletBinding(DefaultParameterSetName='Camera')]
param(
    [Parameter(ParameterSetName='Camera')][string]$Adb,
    [Parameter(ParameterSetName='Camera')][string]$Serial,
    [Parameter(ParameterSetName='Test',Mandatory=$true)][switch]$SelfTest
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'gc2-device.ps1')

function Measure-Gc2Session([string[]]$Lines, [long]$StartSecond) {
    $stats = [ordered]@{
        Focus480 = 0; DetailAllocations = 0; DetailFallbacks = 0
        FollowRequests = 0; TwoPending = 0; Applied = 0; GradeFailures = 0
        Published = 0; PublishFailures = 0; Negatives = 0; RollErrors = 0
        NormalFrames = 0; NormalMs = 0; EcoFrames = 0; EcoMs = 0
    }
    foreach ($line in $Lines) {
        if ($line -notmatch '^\s*(\d+)\.\d+\s+\d+\s+\d+\s+[VDIWEF]\s+(GcFilm|GcRoll)\s*:\s*(.*)$') { continue }
        if ([long]$Matches[1] -lt $StartSecond) { continue }
        $tag = $Matches[2]
        $msg = $Matches[3]
        if ($tag -eq 'GcRoll') {
            if ($msg -match '^negative frame=\d+ bytes=\d+') { $stats.Negatives++ }
            if ($msg -match '^(negative save interrupted|lab operation failed|lab renderer unavailable|lab memory limit|development interrupted)') { $stats.RollErrors++ }
            continue
        }
        switch -Regex ($msg) {
            '^focusPreview=480x360\b' { $stats.Focus480++ }
            '^focusDetail=960x720\b' { $stats.DetailAllocations++ }
            '^detailFallback\b' { $stats.DetailFallbacks++ }
            '^followUp=requested\b' { $stats.FollowRequests++ }
            '^writerPending=2 singleJpeg=true\b' { $stats.TwoPending++ }
            '^JPEG .* result=applied\b' { $stats.Applied++ }
            '^JPEG .* result=failed_original_saved\b' { $stats.GradeFailures++ }
            '^save .* published=true\s*$' { $stats.Published++ }
            '^save .* published=false\s*$' { $stats.PublishFailures++ }
            '^preview frames=(\d+) windowMs=(\d+) .* saving=false halfHeld=false eco=(true|false)\b' {
                if ($Matches[3] -eq 'true') {
                    $stats.EcoFrames += [long]$Matches[1]
                    $stats.EcoMs += [long]$Matches[2]
                } else {
                    $stats.NormalFrames += [long]$Matches[1]
                    $stats.NormalMs += [long]$Matches[2]
                }
            }
        }
    }
    return [pscustomobject]$stats
}

function Format-Gc2Rate([long]$Frames, [long]$Milliseconds) {
    if ($Milliseconds -le 0) { return 'no complete windows' }
    return ('{0:N1} rendered fps over {1:N1} s' -f (1000.0*$Frames/$Milliseconds), ($Milliseconds/1000.0))
}

if ($SelfTest) {
    $sample = @(
        '100.012 123 456 I GcFilm : save name=old.jpg ms=123 published=true',
        '101.000 123 456 I GcFilm : preview frames=28 windowMs=2000 avgRenderMs=20 saving=false halfHeld=false eco=false style=5',
        '102.000 123 456 I GcFilm : preview frames=15 windowMs=2100 avgRenderMs=20 saving=false halfHeld=false eco=true style=5',
        '103.000 123 456 I GcFilm : preview frames=1 windowMs=2100 avgRenderMs=20 saving=true halfHeld=false eco=true style=5',
        '104.000 123 456 I GcFilm : preview frames=1 windowMs=2100 avgRenderMs=20 saving=false halfHeld=true eco=false style=5',
        '105.012 123 456 I GcFilm : focusPreview=480x360 adaptiveStep=3',
        '106.012 123 456 I GcFilm : writerPending=2 singleJpeg=true',
        '107.012 123 456 I GcFilm : JPEG style=5 ms=800 result=applied',
        '108.012 123 456 I GcFilm : save name=a.jpg ms=123 published=true',
        '109.012 123 456 I GcRoll : negative frame=1 bytes=6789',
        '110.012 123 456 I GcFilm : save name=b.jpg ms=100 published=false'
    )
    $s = Measure-Gc2Session -Lines $sample -StartSecond 101
    if ($s.NormalFrames -ne 28 -or $s.NormalMs -ne 2000 -or $s.EcoFrames -ne 15 -or
        $s.EcoMs -ne 2100 -or $s.Focus480 -ne 1 -or $s.TwoPending -ne 1 -or
        $s.Applied -ne 1 -or $s.Published -ne 1 -or $s.Negatives -ne 1 -or
        $s.PublishFailures -ne 1) { throw 'Session parser check failed.' }
    Write-Host 'Session parser check passed.'
    return
}

$package = 'com.simoneluconi.gccamera.films'
$adbExe = Resolve-Gc2Adb -Adb $Adb
$Serial = Get-Gc2Target -AdbExe $adbExe -Serial $Serial
function Read-Gc2Process {
    $value = ((& $adbExe -s $Serial shell pidof $package) | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or $value -notmatch '^\d+$') { throw 'Open GC Camera Films on the camera and retry.' }
    return $value
}
$version = @(& $adbExe -s $Serial shell dumpsys package $package)
if ($LASTEXITCODE -ne 0) { throw 'Cannot read the installed version.' }
$rc5 = ($version -match '^\s*versionCode=40\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.16-rc5\s*$')
$daylight = ($version -match '^\s*versionCode=41\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.17-alpha1\s*$')
$selectBuild = ($version -match '^\s*versionCode=42\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.17-alpha2\s*$')
$labBuild = ($version -match '^\s*versionCode=43\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.19-alpha1\s*$')
$refinedBuild = ($version -match '^\s*versionCode=44\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.21-alpha1\s*$')
$stripBuild = ($version -match '^\s*versionCode=45\b') -and ($version -match '^\s*versionName=0\.1\.0-films-v1\.21-alpha2\s*$')
if (-not ($rc5 -or $daylight -or $selectBuild -or $labBuild -or $refinedBuild -or $stripBuild)) {
    throw 'Expected GC Camera Films RC5 (40), Daylight (41), Select (42), Darkroom (43) or Refined (44 or 45).'
}
$appProcess = Read-Gc2Process
$stamp = ((& $adbExe -s $Serial shell date '+%s') | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $stamp -notmatch '^\d+$') { throw 'Cannot read the GC2 clock.' }
$start = [long]$stamp + 1
Start-Sleep -Milliseconds 1100
Write-Host 'Session started. Use one software stock, RAW off, with steady lighting.'
Write-Host '1. Hold half-press over print for 3 seconds with Fine focus preview enabled.'
Write-Host '2. Observe 10 seconds each with Economy preview off and on. Release the shutter.'
Write-Host '3. Digital only: enable Quick second shot, use Single and take two distinct shots as preview returns.'
Write-Host '4. Loaded roll instead? Keep it loaded. Check save and wind cues on your next intended shot.'
Write-Host 'Keep USB connected. Battery life must be compared separately unplugged.'
$null = Read-Host 'Once all saves finish, press Enter to summarize'
if ((Read-Gc2Process) -ne $appProcess) { throw 'App restarted. Repeat in one session.' }
$lines = @(& $adbExe -s $Serial logcat -d -v epoch "--pid=$appProcess" -s GcFilm GcRoll)
if ($LASTEXITCODE -ne 0) { throw 'Could not read camera logs.' }
$s = Measure-Gc2Session -Lines $lines -StartSecond $start
Write-Host "Normal: $(Format-Gc2Rate $s.NormalFrames $s.NormalMs)"
Write-Host "Economy: $(Format-Gc2Rate $s.EcoFrames $s.EcoMs)"
Write-Host "Half-press 480: $($s.Focus480) | New 960 bitmap allocations: $($s.DetailAllocations) | Detail fallbacks: $($s.DetailFallbacks)"
Write-Host "Follow-up requests: $($s.FollowRequests) | Two pending: $($s.TwoPending)"
Write-Host "Grades applied: $($s.Applied) | Reported published: $($s.Published) | Grade failures: $($s.GradeFailures) | Publish failures: $($s.PublishFailures)"
Write-Host "Negative commits: $($s.Negatives) | Roll error messages: $($s.RollErrors)"
if ($s.GradeFailures + $s.PublishFailures + $s.RollErrors -gt 0) { Write-Warning 'Check files and roll state before further testing.' }
if (!$s.DetailAllocations) { Write-Host '960 detail unconfirmed. An existing bitmap can be reused without a new allocation log.' }
if (!$s.FollowRequests -or !$s.TwoPending) { Write-Host 'Quick second shot overlap unconfirmed.' }
Write-Host 'Zero means no matching entries. Logs can expire. Check focus visually and verify each saved file.'
