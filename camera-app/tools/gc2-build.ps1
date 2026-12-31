# Build by default; install only on explicit request. Never uninstalls or clears app data.
[CmdletBinding()]
param(
    [switch]$Install,
    [switch]$Verify,
    [string]$Adb,
    [string]$Serial
)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$package = 'com.simoneluconi.gccamera.films'

. (Join-Path $PSScriptRoot 'gc2-device.ps1')

Push-Location $project
try {
    # Avoid requiring a persistent Windows PATH change. Do not rewrite local.properties.
    if (-not $env:JAVA_HOME -and $env:ProgramFiles) {
        $jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
        if (Test-Path (Join-Path $jbr 'bin\java.exe')) { $env:JAVA_HOME = $jbr }
    }
    if (-not (Test-Path 'local.properties') -and -not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
        throw 'Android SDK location missing. Configure local.properties/sdk.dir in Android Studio, or ANDROID_HOME.'
    }
    $tasks = @(':app:assembleFilmTrial')
    if ($Verify) { $tasks = @(':app:test') + $tasks }
    & '.\gradlew.bat' @tasks
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed ($LASTEXITCODE); nothing installed." }
    if ($Verify) {
        # Android plugins can expose different per-variant test names. The tests
        # live in app/src/test. Require actual JUnit results, even on cache hits.
        $results = Join-Path $project 'app\build\test-results'
        foreach ($suite in @('FinderWorkTest', 'FilmSaveQueueTest')) {
            $reports = @(Get-ChildItem -LiteralPath $results -Recurse -File -Filter "TEST-*.$suite.xml" -ErrorAction SilentlyContinue)
            $passed = $false
            foreach ($report in $reports) {
                [xml]$xml = Get-Content -LiteralPath $report.FullName -Raw -Encoding UTF8
                $summary = $xml.testsuite
                if ($summary -and [int]$summary.tests -gt [int]$summary.skipped -and
                    [int]$summary.failures -eq 0 -and [int]$summary.errors -eq 0) {
                    $passed = $true
                    Write-Host "Verified $suite via $($report.Directory.Name)"
                    break
                }
            }
            if (-not $passed) {
                throw "No passing $suite report under $results. Nothing installed. Inspect .\gradlew.bat :app:tasks --all"
            }
        }
    }
    $apk = Join-Path $project 'app\build\outputs\apk\filmTrial\app-filmTrial.apk'
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) { throw "Build returned no filmTrial APK: $apk" }
    Write-Host "APK: $apk"
    Write-Host "SHA256: $((Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash)"
    if (-not $Install) { return }

    $adbExe = Resolve-Gc2Adb -Adb $Adb
    $Serial = Get-Gc2Target -AdbExe $adbExe -Serial $Serial
    # Legacy kernel does not support streamed install. Never uninstall on a signing mismatch.
    $remote = '/data/local/tmp/gccamera-films.apk'
    & $adbExe -s $Serial push $apk $remote
    if ($LASTEXITCODE -ne 0) { throw 'APK push failed; nothing installed.' }
    $result = @(& $adbExe -s $Serial shell pm install -r $remote)
    $result | ForEach-Object { Write-Host $_ }
    if ($LASTEXITCODE -ne 0 -or -not ($result -match '^Success\s*$')) {
        throw 'Package install failed. Existing app/data have not been intentionally removed. Do not uninstall to fix a signing mismatch.'
    }
    & $adbExe -s $Serial shell dumpsys package $package | Select-String 'versionName|versionCode'
    if ($LASTEXITCODE -ne 0) { Write-Warning 'Installed, but Android could not report the package version.' }
} finally {
    Pop-Location
}
