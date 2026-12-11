param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('k770-menu-model-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$model = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\OriginalMenu.java'
$tests = Join-Path $PSScriptRoot 'OriginalMenuTest.java'
$source = Join-Path $projectRoot 'research\offline-feature-inventory\menu-00.xml'
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild $model $tests
if ($LASTEXITCODE -ne 0) { throw 'OriginalMenu Java 8 compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.OriginalMenuTest $source
if ($LASTEXITCODE -ne 0) { throw 'OriginalMenu tests failed' }
Write-Output "Host-only class output: $testBuild"
