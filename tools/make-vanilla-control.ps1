<#
make-vanilla-control.ps1 -- create/refresh a pure-vanilla CONTROL copy of the
26.3 deployment (the real C dir is never touched):

  target = "26.3-A 原版" : clean jar (.jar.bak), no mods, no flags.

Purpose: verify that "state A == vanilla" and that plain vanilla shows no
far-lands phenomena at extreme coordinates. Not part of the product - the
three states themselves are selected by the `mode` config key
(see docs/THREE-STATES.md).

Usage:  powershell -ExecutionPolicy Bypass -File tools\make-vanilla-control.ps1 [-Force]
#>
param(
    [string]$VersionsDir = "D:\Minecraft\.minecraft\versions",
    [string]$CSource = "26.3-Fabric 0.19.5",
    [string]$AName = "26.3-A 原版",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$src = Join-Path $VersionsDir $CSource
if (-not (Test-Path -LiteralPath $src)) { throw "source version dir not found: $src" }
$cleanJar = Join-Path $src "$CSource.jar.bak"
if (-not (Test-Path -LiteralPath $cleanJar)) { throw "clean jar not found: $cleanJar" }

function New-Control([string]$name) {
    $dst = Join-Path $VersionsDir $name
    if (Test-Path -LiteralPath $dst) {
        if ($Force) { Remove-Item -LiteralPath $dst -Recurse -Force }
        else { throw "target exists: $dst (use -Force to recreate)" }
    }
    robocopy $src $dst /E /XD "$src\saves" "$src\logs" "$src\crash-reports" "$src\mods" /NFL /NDL /NJH /NJS /NP | Out-Null
    if ($LASTEXITCODE -ge 8) { throw ("robocopy failed with code " + $LASTEXITCODE) }
    New-Item -ItemType Directory -Force -Path (Join-Path $dst "mods") | Out-Null
    Copy-Item -LiteralPath $cleanJar -Destination (Join-Path $dst "$name.jar") -Force
    Get-ChildItem -LiteralPath $dst -File | Where-Object { $_.Name -like "*.jar" -and $_.Name -ne "$name.jar" } | Remove-Item -Force
    Get-ChildItem -LiteralPath $dst -File | Where-Object { $_.Name -like "*.jar.bak" } | Remove-Item -Force
    if (Test-Path -LiteralPath (Join-Path $dst "$CSource-natives")) {
        Move-Item -LiteralPath (Join-Path $dst "$CSource-natives") -Destination (Join-Path $dst "$name-natives") -Force
    }
    $jsonPath = Join-Path $dst "$CSource.json"
    $jsonNew = Join-Path $dst "$name.json"
    $txt = [System.IO.File]::ReadAllText($jsonPath, [System.Text.Encoding]::UTF8)
    $txt = $txt.Replace('"id": "' + $CSource + '"', '"id": "' + $name + '"')
    [System.IO.File]::WriteAllText($jsonNew, $txt, (New-Object System.Text.UTF8Encoding($false)))
    Remove-Item -LiteralPath $jsonPath -Force
    $ini = Join-Path $dst "PCL\Setup.ini"
    if (Test-Path -LiteralPath $ini) {
        $it = [System.IO.File]::ReadAllText($ini, [System.Text.Encoding]::UTF8)
        $it = [regex]::Replace($it, "(?m)^Info:.*$", "Info:26.3, $name")
        [System.IO.File]::WriteAllText($ini, $it, (New-Object System.Text.UTF8Encoding($true)))
    }
    $note = "26.3 pure-vanilla CONTROL copy (clean jar, no mods, no flags).`r`nVerification only - see repo docs/THREE-STATES.md.`r`n"
    [System.IO.File]::WriteAllText((Join-Path $dst "状态说明.txt"), $note, (New-Object System.Text.UTF8Encoding($true)))
    Write-Host "[make-vanilla-control] created: $dst"
}

New-Control $AName
Write-Host "[make-vanilla-control] done. C stays untouched: $src"
