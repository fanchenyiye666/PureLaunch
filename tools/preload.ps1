param(
    [Parameter(Mandatory)][ValidateSet("status","limit","restore")][string]$Action,
    [Parameter(Mandatory)][string]$Serial,
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$')][string]$Package
)
$ErrorActionPreference = "Stop"
$adb = (Get-Command adb.exe -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
function Invoke-PolicyCommand([string]$Command) {
    $out = & $adb -s $Serial shell $Command
    if ($LASTEXITCODE -ne 0 -or "$out" -match 'Exception|Error:') { throw "Command failed" }
    return $out
}
function Get-VerifiedUid {
    $apps = @(Invoke-PolicyCommand "pm list packages -U --user 0")
    $entry = @($apps | Where-Object { $_.StartsWith("package:$Package uid:") })
    if ($entry.Count -ne 1 -or $entry[0] -notmatch ' uid:(1[0-9]{4})$') { throw "Not an owner-profile app" }
    $id = [int]$Matches[1]
    if (@($apps | Where-Object { $_ -match " uid:${id}$" }).Count -ne 1) { throw "Shared UID" }
    if ("package:$Package" -notin @(Invoke-PolicyCommand "pm list packages -3 --user 0 $Package")) { throw "Not a third-party app" }
    if ($Package -eq "cn.purelaunch") { throw "Do not restrict PureLaunch" }
    return $id
}
function Test-PolicyEntry([string]$List,[int]$Id) {
    $value = "$(Invoke-PolicyCommand "cmd netpolicy list restrict-background-$List")"
    if ($value -notmatch 'UIDs:') { throw "Unsupported netpolicy output" }
    return ($value -split '[\s,]+') -contains "$Id"
}
$uid = Get-VerifiedUid
$before = Test-PolicyEntry blacklist $uid
if ($Action -ne 'status') {
    if (Test-PolicyEntry whitelist $uid) { throw "Preserving an existing explicit allowance" }
    $want = $Action -eq 'limit'
    if ($before -ne $want) {
        if ((Get-VerifiedUid) -ne $uid) { throw "App changed during check" }
        $verb = if ($want) { 'add' } else { 'remove' }
        Invoke-PolicyCommand "cmd netpolicy $verb restrict-background-blacklist $uid"
    }
}
$after = Test-PolicyEntry blacklist $uid
"$Package uid=$uid metered-background-restricted=$after (before=$before)"
if ($Action -ne 'status' -and $after -ne $want) { throw "Change not confirmed" }
