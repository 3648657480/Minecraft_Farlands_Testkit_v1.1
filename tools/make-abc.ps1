<#
make-abc.ps1 -- create/refresh the three isolated 26.3 states from the current
C deployment dir (C itself is never touched):

  A = 26.3-A 原版      : clean jar (.jar.bak), no mods, no flags
  B = 26.3-B 原生调试  : clean jar, no mods, 4 MC_DEBUG flags injected into
                         the version json "jvm" array (launch-time read)
  C = 26.3-Fabric 0.19.5 : fork jar + farlands-g1 mod (existing deployment)

Usage:  powershell -ExecutionPolicy Bypass -File tools\make-abc.ps1 [-Force]
Docs:   docs/THREE-STATES.md
#>
param(
    [string]$VersionsDir = "D:\Minecraft\.minecraft\versions",
    [string]$CSource = "26.3-Fabric 0.19.5",
    [string]$AName = "26.3-A 原版",
    [string]$BName = "26.3-B 原生调试",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$src = Join-Path $VersionsDir $CSource
if (-not (Test-Path -LiteralPath $src)) { throw "source version dir not found: $src" }
$cleanJar = Join-Path $src "$CSource.jar.bak"
if (-not (Test-Path -LiteralPath $cleanJar)) { throw "clean jar not found: $cleanJar" }

$flags = @(
    "-DMC_DEBUG_ENABLED=true",
    "-DMC_DEBUG_ENABLE_FARLANDS=true",
    "-DMC_DEBUG_DISABLE_LIQUID_SPREADING=true",
    "-DMC_DEBUG_DISABLE_FLUID_GENERATION=true"
)

function New-State([string]$name, [bool]$withFlags) {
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
    if ($withFlags) {
        $anchor = '"jvm": ['
        $idx = $txt.IndexOf($anchor)
        if ($idx -lt 0) { throw "json: 'jvm' anchor not found" }
        $list = ($flags | ForEach-Object { '"' + $_ + '"' }) -join ", "
        $txt = $txt.Substring(0, $idx + $anchor.Length) + ' { "value": [' + $list + '] },' + $txt.Substring($idx + $anchor.Length)
    }
    [System.IO.File]::WriteAllText($jsonNew, $txt, (New-Object System.Text.UTF8Encoding($false)))
    Remove-Item -LiteralPath $jsonPath -Force
    $ini = Join-Path $dst "PCL\Setup.ini"
    if (Test-Path -LiteralPath $ini) {
        $it = [System.IO.File]::ReadAllText($ini, [System.Text.Encoding]::UTF8)
        $it = [regex]::Replace($it, "(?m)^Info:.*$", "Info:26.3, $name")
        [System.IO.File]::WriteAllText($ini, $it, (New-Object System.Text.UTF8Encoding($true)))
    }
    $role = if ($withFlags) { "B (native debug far-lands-like mode; MC_DEBUG flags in json jvm args)" } else { "A (vanilla baseline; clean jar, no mods, no flags)" }
    $note = "26.3 three-state delivery - state $role.`r`nSee repo docs/THREE-STATES.md.`r`n"
    [System.IO.File]::WriteAllText((Join-Path $dst "状态说明.txt"), $note, (New-Object System.Text.UTF8Encoding($true)))
    Write-Host "[make-abc] created: $dst"
}

New-State $AName $false
New-State $BName $true
Write-Host "[make-abc] done. C stays untouched: $src"
