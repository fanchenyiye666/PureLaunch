# Read-only observation. Never print other services or write secure settings.
param(
    [Parameter(Mandatory)][string]$Serial,
    [ValidateRange(1,3600)][int]$Seconds = 30
)
$ErrorActionPreference = 'Stop'
$adb = (Get-Command adb.exe -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
function Read-AssistStatus([string]$Command) {
    $output = & $adb -s $Serial shell $Command
    if ($LASTEXITCODE -ne 0 -or "$output" -match 'Permission Denial|SecurityException|Error:') {
        throw 'Cannot verify service state on this device'
    }
    return "$output"
}
if ((Read-AssistStatus 'pm list packages --user current cn.purelaunch') -notmatch 'package:cn\.purelaunch(?:\s|$)') {
    throw 'PureLaunch is not installed for this user'
}
$timer = [Diagnostics.Stopwatch]::StartNew()
$previous = ''
do {
    $enabled = Read-AssistStatus 'settings --user current get secure enabled_accessibility_services'
    $records = Read-AssistStatus 'dumpsys activity services cn.purelaunch'
    $listed = $enabled -match '(?:^|:)cn\.purelaunch/(?:cn\.purelaunch)?\.SkipService(?=:|$)'
    $running = $records -match 'ServiceRecord\{[^}]*cn\.purelaunch/(?:cn\.purelaunch)?\.SkipService\b'
    $state = "listed=$listed serviceRecord=$running"
    if ($state -ne $previous) {
        "$(Get-Date -Format HH:mm:ss) $state"
        $previous = $state
    }
    if ($timer.Elapsed.TotalSeconds -ge $Seconds) { break }
    Start-Sleep -Seconds 1
} while ($true)
