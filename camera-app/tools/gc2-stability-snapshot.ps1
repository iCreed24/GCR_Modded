# Read-only device diagnostics. Run from camera-app in PowerShell.
param(
    [Parameter(Mandatory=$true)][ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Phase,
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
    [string]$OutputDirectory = "$env:USERPROFILE\Documents\GC2-stability"
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path -LiteralPath $Adb)) { throw "ADB not found: $Adb (pass -Adb with your actual path)." }
$devices = & $Adb devices
$authorized = @($devices | Where-Object { $_ -match '^\S+\s+device\s*$' })
if ($authorized.Count -ne 1) { throw "Connect exactly one authorized GC2. adb devices: $devices" }
$serial = ($authorized[0] -split '\s+')[0]
$dir = Join-Path $OutputDirectory ("{0}_{1}" -f (Get-Date -Format "yyyyMMdd_HHmmss"), $Phase)
New-Item -ItemType Directory -Path $dir -Force | Out-Null
function Capture([string]$Name, [string[]]$Arguments) {
    $lines = & $Adb -s $serial @Arguments 2>&1
    $code = $LASTEXITCODE
    $lines | Out-File -Encoding utf8 (Join-Path $dir "$Name.txt")
    if ($code -ne 0) { Write-Warning "$Name command returned $code; output retained." }
}
Capture "battery" @("shell","dumpsys","battery")
Capture "thermal" @("shell","dumpsys","thermalservice")
Capture "camera" @("shell","dumpsys","media.camera")
Capture "memory" @("shell","dumpsys","meminfo","com.simoneluconi.gccamera.films")
Capture "disk" @("shell","df","-h")
Capture "version" @("shell","dumpsys","package","com.simoneluconi.gccamera.films")
Capture "logcat" @("logcat","-d","-s","GcFilm","GcRoll","GcCamera","AndroidRuntime")
Write-Host "Snapshot saved to $dir"
Write-Host "Inspect files before sharing; logs may include local paths or filenames."
