param(
    [Parameter(Mandatory)][ValidateSet("status","enable","disable")][string]$Action,
    [Parameter(Mandatory)][string]$Serial
)
$ErrorActionPreference = 'Stop'
$adb = (Get-Command adb.exe -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
if ($Action -ne "status") {
    $op = if ($Action -eq "enable") { "+" } else { "-" }
    & $adb -s $Serial shell "cmd deviceidle whitelist ${op}cn.purelaunch"
    if ($LASTEXITCODE -ne 0) { throw 'Could not change deviceidle status' }
}
$result = & $adb -s $Serial shell "cmd deviceidle whitelist =cn.purelaunch"
if ($LASTEXITCODE -ne 0 -or "$result" -notin @("true","false")) { throw 'Unexpected response' }
"cn.purelaunch exempt = $result"
if ($Action -ne "status" -and (("$result" -eq "true") -ne ($Action -eq "enable"))) {
    throw 'Requested status not confirmed'
}
