$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$DependencyRoot = Join-Path $ProjectRoot ".build"
$LibXrayDir = Join-Path $DependencyRoot "libXray"
$AarOutput = Join-Path $ProjectRoot "app\libs\libXray.aar"
$LibXrayCommit = "69def19be2028c4f7f2b638dc46c359808bae525"

if (-not (Get-Command go -ErrorAction SilentlyContinue)) {
    throw "Install Go 1.27.3 first, then reopen PowerShell."
}
if (-not $env:ANDROID_NDK_HOME) {
    throw "Set ANDROID_NDK_HOME to an installed Android NDK directory first."
}

New-Item -ItemType Directory -Force -Path $DependencyRoot, (Split-Path -Parent $AarOutput) | Out-Null
if (-not (Test-Path (Join-Path $LibXrayDir ".git"))) {
    git clone --filter=blob:none https://github.com/XTLS/libXray.git $LibXrayDir
}
git -C $LibXrayDir fetch --depth 1 origin $LibXrayCommit
git -C $LibXrayDir checkout --detach $LibXrayCommit
if ($LASTEXITCODE -ne 0) { throw "Could not check out the pinned libXray commit." }
$PingPatch = Join-Path $PSScriptRoot "real-ping.patch"
git -C $LibXrayDir apply --reverse --check $PingPatch 2>$null
if ($LASTEXITCODE -ne 0) {
    git -C $LibXrayDir apply $PingPatch
    if ($LASTEXITCODE -ne 0) { throw "Could not apply the real ping patch." }
}

$env:LIBXRAY_ANDROID_API = "28"
Push-Location $LibXrayDir
try {
    python build\main.py android
    if ($LASTEXITCODE -ne 0) { throw "libXray Android build failed." }
}
finally {
    Pop-Location
}

Copy-Item -LiteralPath (Join-Path $LibXrayDir "libXray.aar") -Destination $AarOutput -Force
Write-Output "Built app\libs\libXray.aar"
