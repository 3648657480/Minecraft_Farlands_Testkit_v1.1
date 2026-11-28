param(
    [string[]]$Classes = @(),
    [switch]$CompileOnly,
    [string]$Jar = 'D:\Minecraft\.minecraft\versions\26.3-A FarLands\26.3-A FarLands.jar'
)

# Source-level consumer migration on top of the typed jar.
#   - decompile the named classes from the current (typed) jar into widesrc-typed/src
#   - compile every maintained source file against that jar + the Gradle library cache
#   - overlay the resulting classes into the jar
#
# The compiled sources must be kept in widesrc-typed/src; this script never
# discards files that already exist there (edit them in place).

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$root = Split-Path -Parent $PSScriptRoot
$jdk = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot'
$java = Join-Path $jdk 'bin\java.exe'
$javac = Join-Path $jdk 'bin\javac.exe'
$jarTool = Join-Path $jdk 'bin\jar.exe'
$vineflower = (Get-ChildItem "$env:USERPROFILE\.gradle\caches\forge_gradle\maven_downloader\org\vineflower\vineflower" -Recurse -Filter 'vineflower-*.jar' | Sort-Object FullName -Descending | Select-Object -First 1).FullName

$src = Join-Path $root 'widesrc-typed\src'
$work = Join-Path $root 'widesrc-typed\build'
$stage = Join-Path $work 'stage'
$classesOut = Join-Path $work 'classes'
$libs = Join-Path $work 'libs'

New-Item -ItemType Directory -Force $src, $stage, $classesOut, $libs | Out-Null

if (-not $CompileOnly -and $Classes.Count -gt 0) {
    Get-ChildItem $stage -Recurse -File -ErrorAction SilentlyContinue | Remove-Item -Force
    $entries = & $jarTool tf $Jar
    $wanted = foreach ($c in $Classes) {
        $base = $c.Replace('.', '/')
        $entries | Where-Object { $_ -eq ($base + '.class') -or $_.StartsWith($base + '$') }
    }
    if (-not $wanted) {
        throw "no classes found for: $($Classes -join ', ')"
    }
    Push-Location $stage
    & $jarTool xf $Jar @wanted
    Pop-Location
    & $java -jar $vineflower $stage $src | Out-Null
    Write-Host "decompiled: $($Classes -join ', ')"
}

# Hard-link every cached dependency once; javac gets a short wildcard classpath.
Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1" -Recurse -Filter '*.jar' | ForEach-Object {
    $target = Join-Path $libs $_.Name
    if (-not (Test-Path $target)) {
        try { New-Item -ItemType HardLink -Path $target -Target $_.FullName | Out-Null }
        catch { Copy-Item $_.FullName $target -Force }
    }
}
$gameJar = Join-Path $libs 'game.jar'
Copy-Item $Jar $gameJar -Force
$modJar = 'D:\Minecraft\.minecraft\versions\26.3-A FarLands\mods\farlands-g1-mod-1.0.3.jar'
if (Test-Path $modJar) { Copy-Item $modJar (Join-Path $libs 'farlands-mod.jar') -Force }

$sources = Get-ChildItem $src -Recurse -Filter '*.java'
if (-not $sources) { throw "no sources under $src" }

$argFile = Join-Path $work 'javac.txt'
$jarList = (Get-ChildItem $libs -Filter '*.jar' | ForEach-Object { $_.FullName.Replace('\', '/') }) -join ';'
$cpLine = '-cp "' + $jarList + '"'
$dLine = '-d "' + ($classesOut.Replace('\', '/')) + '"'
$sourceLines = $sources | ForEach-Object { '"' + $_.FullName.Replace('\', '/') + '"' }
$lines = @('-nowarn', '-proc:none', '-Xmaxerrs 200', $cpLine, $dLine) + $sourceLines
[System.IO.File]::WriteAllLines($argFile, $lines)
$log = Join-Path $work 'javac.log'
$ErrorActionPreference = 'Continue'
& $javac "@$argFile" 2>&1 | Out-File $log -Encoding utf8
$code = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($code -ne 0) {
    Get-Content $log | Select-Object -Last 20
    throw "javac failed"
}

Push-Location $classesOut
$overlay = Get-ChildItem -Recurse -Filter '*.class' | ForEach-Object { $_.FullName.Substring($classesOut.Length + 1).Replace('\', '/') }
& $jarTool uf $Jar @overlay
Pop-Location
Write-Host "overlaid $($overlay.Count) class file(s) into $Jar"
