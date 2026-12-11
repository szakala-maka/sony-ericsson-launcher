param([string]$JavaHome = '', [string]$AndroidJar = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('k770-layout-model-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$model = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\OriginalLayout.java'
$tests = Join-Path $PSScriptRoot 'OriginalLayoutTest.java'
$source = Join-Path $projectRoot 'artifacts\android-launcher\fidelity-resources\extracted-v3\original-fs\tpa\system\layout'
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild $model $tests
if ($LASTEXITCODE -ne 0) { throw 'OriginalLayout Java 8 compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.OriginalLayoutTest $source
if ($LASTEXITCODE -ne 0) { throw 'OriginalLayout tests failed' }
if ($AndroidJar) {
    $androidBuild = Join-Path $testBuild 'android-api'
    New-Item -ItemType Directory -Path $androidBuild | Out-Null
    & $javac -encoding UTF-8 -source 8 -target 8 -Xlint:all -bootclasspath $AndroidJar -d $androidBuild $model
    if ($LASTEXITCODE -ne 0) { throw 'OriginalLayout Android API compilation failed' }
    Write-Output "Android API compile passed: $AndroidJar"
}
Write-Output "Host-only class output: $testBuild"
