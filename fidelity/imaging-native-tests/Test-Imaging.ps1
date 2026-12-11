param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('sony-imaging-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$imaging = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\imaging'
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild (Join-Path $imaging 'ImagingAlgorithms.java') (Join-Path $PSScriptRoot 'ImagingAlgorithmsTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Java 8 imaging policy/pixel compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.imaging.ImagingAlgorithmsTest
if ($LASTEXITCODE -ne 0) { throw 'Imaging algorithm tests failed' }
Write-Output "Host-only class output: $testBuild"
