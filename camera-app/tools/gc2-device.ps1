function Resolve-Gc2Adb([string]$Adb) {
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

function Get-Gc2Target([string]$AdbExe, [string]$Serial) {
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
    Write-Host "Target: $model ($device), API $sdk"
    return $Serial
}
