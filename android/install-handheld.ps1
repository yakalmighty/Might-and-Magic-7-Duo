[CmdletBinding()]
param(
    [string] $GamePath,
    [string] $Apk,
    [string] $DeviceSerial,
    [switch] $CheckOnly
)

$ErrorActionPreference = 'Stop'
if (-not $GamePath) {
    $GamePath = Join-Path $PSScriptRoot '..\..'
}
$GamePath = (Resolve-Path -LiteralPath $GamePath).Path
$required = @(
    'Anims\Magic7.vid', 'Anims\Might7.vid',
    'DATA\BITMAPS.LOD', 'DATA\Events.lod', 'DATA\GAMES.LOD', 'DATA\ICONS.LOD', 'DATA\SPRITES.LOD',
    'SOUNDS\Audio.snd'
)
foreach ($relative in $required) {
    $file = Get-Item -LiteralPath (Join-Path $GamePath $relative)
    if ($file.PSIsContainer -or $file.Length -eq 0) {
        throw "Unreadable game data: $($file.FullName)"
    }
}

$folders = @('Anims', 'DATA', 'Music', 'SOUNDS')
foreach ($name in $folders) {
    if (-not (Test-Path -LiteralPath (Join-Path $GamePath $name) -PathType Container)) {
        throw "Missing game folder: $name"
    }
}
if ($CheckOnly) {
    Write-Output "Game data verified: $GamePath"
    return
}

if (-not $Apk) {
    $Apk = Join-Path $PSScriptRoot '..\Might-and-Magic-7D-0.2.3-arm64.apk'
    if (-not (Test-Path -LiteralPath $Apk -PathType Leaf)) {
        $Apk = Join-Path $PSScriptRoot '..\MM7-Handheld-arm64.apk'
    }
    if (-not (Test-Path -LiteralPath $Apk -PathType Leaf)) {
        $Apk = Join-Path $PSScriptRoot 'openenroth\build\outputs\apk\debug\openenroth-debug.apk'
    }
}
$Apk = (Resolve-Path -LiteralPath $Apk).Path
$adb = (Get-Command adb -CommandType Application -ErrorAction SilentlyContinue).Source
if (-not $adb) {
    $adb = Join-Path $PSScriptRoot '..\.tooling\sdk\platform-tools\adb.exe'
    if (-not (Test-Path -LiteralPath $adb -PathType Leaf)) {
        throw 'ADB is required. Add Android SDK platform-tools to PATH.'
    }
}
$target = @()
if ($DeviceSerial) {
    if ($DeviceSerial -notmatch '^[A-Za-z0-9_.:\[\]-]+$') { throw 'Invalid ADB device serial.' }
    $target = @('-s', $DeviceSerial)
}
function Invoke-Adb {
    & $adb @target @args
    if ($LASTEXITCODE -ne 0) {
        throw "ADB failed: $($args -join ' ')"
    }
}

$package = 'org.openenroth.handheld'
try {
    $deviceState = Invoke-Adb get-state
} catch {
    throw 'Connect the handheld by USB and authorize USB debugging, then rerun the installer.'
}
if ($deviceState -ne 'device') {
    throw 'Connect the handheld by USB and authorize USB debugging.'
}
Invoke-Adb install -r $Apk
Invoke-Adb shell am force-stop $package
Invoke-Adb shell run-as $package mkdir -p files

$staging = (Invoke-Adb shell mktemp -d /data/local/tmp/mm7-handheld.XXXXXXXX).Trim()
if ($staging -notmatch '^/data/local/tmp/mm7-handheld\.[A-Za-z0-9]+$') {
    throw 'ADB did not return a valid temporary directory.'
}
try {
    foreach ($name in $folders) {
        $folder = Join-Path $GamePath $name
        foreach ($file in Get-ChildItem -LiteralPath $folder -File -Recurse) {
            $relative = $file.FullName.Substring($GamePath.Length).TrimStart('\', '/').Replace('\', '/').ToLowerInvariant()
            if ($relative -notmatch '^[a-z0-9_./-]+$') {
                throw "Unsupported game data filename: $relative"
            }
            $remote = "files/$relative"
            $parent = $remote.Substring(0, $remote.LastIndexOf('/'))
            Write-Host "Copying $relative"
            Invoke-Adb push $file.FullName "$staging/asset"
            # The ADB shell opens the staged file before run-as switches to the app user.
            Invoke-Adb shell "run-as $package mkdir -p $parent"
            Invoke-Adb shell "run-as $package tee $remote.partial < $staging/asset > /dev/null"
            $bytes = (Invoke-Adb shell "run-as $package wc -c $remote.partial" | Out-String).Trim()
            if ($bytes -notmatch '^([0-9]+)(?:\s|$)' -or [long]$Matches[1] -ne $file.Length) {
                throw "Size verification failed for $relative. Expected $($file.Length) bytes, got '$bytes'."
            }
            Invoke-Adb shell "run-as $package mv -f $remote.partial $remote"
        }
    }
} finally {
    Invoke-Adb shell rm -f "$staging/asset"
    Invoke-Adb shell rmdir $staging
}

Invoke-Adb shell am start -n "$package/org.openenroth.game.OpenEnroth"
