param(
    [switch]$Decompile,
    [switch]$Compile,
    [string]$Jar = "",
    [string]$Classes = "net/minecraft/core/Vec3i net/minecraft/core/BlockPos net/minecraft/core/SectionPos net/minecraft/util/Mth net/minecraft/world/level/ChunkPos"
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$src = Join-Path $root 'widesrc\src'
$out = Join-Path $root 'widesrc\out\classes'
$pristine = 'D:\Minecraft\.minecraft\versions\26.3-A FarLands\26.3-A FarLands.jar.bak'
$jdk = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot\bin'
$vineflower = (Get-ChildItem "$env:USERPROFILE\.gradle\caches\forge_gradle\maven_downloader\org\vineflower\vineflower" -Recurse -Filter 'vineflower-*.jar' | Sort-Object FullName -Descending | Select-Object -First 1).FullName

if ($Decompile) {
    if (Test-Path $src) { Remove-Item $src -Recurse -Force }
    New-Item -ItemType Directory -Force $src | Out-Null
    $tmp = Join-Path $env:TEMP 'widesrc-extract'
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
    New-Item -ItemType Directory -Force $tmp | Out-Null
    $all = Join-Path $env:TEMP 'widesrc-all'
    if (Test-Path $all) { Remove-Item $all -Recurse -Force }
    New-Item -ItemType Directory -Force $all | Out-Null
    Push-Location $all
    & "$jdk\jar.exe" xf $pristine
    Pop-Location
    $stage = Join-Path $env:TEMP 'widesrc-stage'
    if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
    New-Item -ItemType Directory -Force $stage | Out-Null
    foreach ($c in $Classes.Split(' ')) {
        $dir = Split-Path $c -Parent
        $leaf = Split-Path $c -Leaf
        New-Item -ItemType Directory -Force (Join-Path $stage $dir) | Out-Null
        Get-ChildItem (Join-Path $all $dir) -Filter "$leaf*.class" | ForEach-Object {
            Copy-Item $_.FullName (Join-Path $stage $dir)
        }
    }
    & "$jdk\java.exe" -jar $vineflower $stage $src | Out-Null
}

if ($Compile) {
    # Stale classes from an older build would overwrite patched entries in the jar.
    if (Test-Path $out) { Remove-Item $out -Recurse -Force }
    New-Item -ItemType Directory -Force $out | Out-Null
    if (-not (Test-Path $src)) { throw "widesrc/src missing; run with -Decompile first" }
    New-Item -ItemType Directory -Force $out | Out-Null
    $libs = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1" -Recurse -Filter '*.jar' |
        ForEach-Object { $_.FullName.Replace('\', '/') }
    $cp = $pristine.Replace('\', '/') + ';' + ($libs -join ';')
    $sources = Get-ChildItem $src -Recurse -Filter '*.java' | ForEach-Object { $_.FullName.Replace('\', '/') }
    $argsFile = Join-Path $env:TEMP 'widesrc-javac.txt'
    $sb = New-Object System.Text.StringBuilder
    [void]$sb.AppendLine('-nowarn'); [void]$sb.AppendLine('-proc:none'); [void]$sb.AppendLine('-d')
    [void]$sb.AppendLine('"' + $out.Replace('\', '/') + '"')
    [void]$sb.AppendLine('-cp'); [void]$sb.AppendLine('"' + $cp + '"')
    foreach ($s in $sources) { [void]$sb.AppendLine('"' + $s + '"') }
    [System.IO.File]::WriteAllText($argsFile, $sb.ToString(), (New-Object System.Text.UTF8Encoding($false)))
    & "$jdk\javac.exe" "@$argsFile"
    if ($LASTEXITCODE -ne 0) { throw "javac failed" }
    if ($Jar -ne '') {
        Push-Location $out
        & "$jdk\jar.exe" uf $Jar (Get-ChildItem -Recurse -Filter '*.class' | ForEach-Object {
            $_.FullName.Substring($out.Length + 1).Replace('\', '/')
        })
        Pop-Location
        Write-Host "[widesrc] classes overlaid into $Jar"
    }
}
