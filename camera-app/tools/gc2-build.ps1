# Build by default; install only on explicit request. Never uninstalls or clears app data.
[CmdletBinding()]
param(
    [switch]$Install,
    [string]$Adb,
    [string]$Serial
)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$package = 'com.simoneluconi.gccamera.films'

function Resolve-Adb {
    if ($Adb) {
        if (-not (Test-Path -LiteralPath $Adb -PathType Leaf)) { throw "ADB not found: $Adb" }
        return (Resolve-Path -LiteralPath $Adb).Path
    }
    $sdkRoots = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)
    if ($env:LOCALAPPDATA) { $sdkRoots += (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }
    foreach ($root in $sdkRoots) {
        if ($root) {
            $candidate = Join-Path $root 'platform-tools\adb.exe'
            if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
        }
    }
    $command = Get-Command adb.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($command) { return $command.Source }
    throw 'ADB not found. Use -Adb with the actual platform-tools\adb.exe path.'
}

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
    & '.\gradlew.bat' ':app:assembleFilmTrial'
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed ($LASTEXITCODE); nothing installed." }
    $apk = Join-Path $project 'app\build\outputs\apk\filmTrial\app-filmTrial.apk'
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) { throw "Build returned no filmTrial APK: $apk" }
    Write-Host "APK: $apk"
    Write-Host "SHA256: $((Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash)"
    if (-not $Install) { return }

    $adbExe = Resolve-Adb
    $deviceLines = @(& $adbExe devices)
    if ($LASTEXITCODE -ne 0) { throw 'adb devices failed.' }
    $authorized = @($deviceLines | Where-Object { $_ -match '^\S+\s+device\s*$' } |
        ForEach-Object { ($_ -split '\s+')[0] })
    if ($Serial) {
        if ($authorized -notcontains $Serial) { throw 'Selected device is not authorized. Unlock the GC2 and approve USB debugging.' }
    } else {
        if ($authorized.Count -ne 1) { throw 'Connect exactly one authorized GC2 or pass -Serial explicitly.' }
        $Serial = $authorized[0]
    }
    $device = ((& $adbExe -s $Serial shell getprop ro.product.device) | Out-String).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read device identity.' }
    $model = ((& $adbExe -s $Serial shell getprop ro.product.model) | Out-String).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read device model.' }
    $sdk = ((& $adbExe -s $Serial shell getprop ro.build.version.sdk) | Out-String).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read device Android version.' }
    if ($device -ne 'sf2wifi' -or $model -ne 'EK-GC200' -or $sdk -notmatch '^\d+$' -or [int]$sdk -lt 34) {
        throw "Expected EK-GC200 (sf2wifi), Android API >= 34; got $model / $device / API $sdk. Nothing installed."
    }
    Write-Host "Target: $model ($device), API $sdk, $Serial"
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
