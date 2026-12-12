param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('sony-media-order-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$model = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\media\PlaybackOrder.java'
$mediaDirectory = Split-Path $model
$models = @('PlaybackOrder.java', 'TrackRef.java', 'MediaStateCodec.java', 'PlaylistModel.java', 'PlaybackSnapshot.java') | ForEach-Object { Join-Path $mediaDirectory $_ }
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild $models (Join-Path $PSScriptRoot 'PlaybackOrderTest.java') (Join-Path $PSScriptRoot 'PlaylistModelTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Java 8 media queue compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.media.PlaybackOrderTest
if ($LASTEXITCODE -ne 0) { throw 'Media queue tests failed' }
& $java -cp $testBuild dev.k770.nativeui.media.PlaylistModelTest
if ($LASTEXITCODE -ne 0) { throw 'Media playlist/persistence tests failed' }
Write-Output "Host-only class output: $testBuild"
