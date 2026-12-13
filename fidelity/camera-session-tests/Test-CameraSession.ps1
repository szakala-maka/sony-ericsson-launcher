param(
    [string]$AndroidHome = $env:ANDROID_HOME,
    [string]$JavaHome = ''
)
$ErrorActionPreference = 'Stop'
if (-not $AndroidHome) { $AndroidHome = $env:ANDROID_SDK_ROOT }
$android = Join-Path $AndroidHome 'platforms\android-35\android.jar'
if (-not (Test-Path -LiteralPath $android)) { throw "Missing $android" }
$src = Join-Path $PSScriptRoot '..\..\native-shell\src\main\java\dev\k770\nativeui\imaging'
$build = Join-Path ([IO.Path]::GetTempPath()) ('sony-camera-session-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $build | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$sources = 'CameraSession.java','CameraConfig.java','CameraControls.java','CameraMovie.java','ImagingStore.java' |
    ForEach-Object { Join-Path $src $_ }
& $javac --release 8 -encoding UTF-8 -Xlint:all -cp $android -d $build $sources (Join-Path $PSScriptRoot 'CameraControlsTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Android 35 camera session compilation failed' }
# Replace the throwing SDK Size stub only at host-test runtime.
& $javac --release 8 -encoding UTF-8 -Xlint:all -d $build (Join-Path $PSScriptRoot 'host\Size.java')
if ($LASTEXITCODE -ne 0) { throw 'Host Size compilation failed' }
& $java -cp "$build;$android" dev.k770.nativeui.imaging.CameraControlsTest
if ($LASTEXITCODE -ne 0) { throw 'Camera controls tests failed' }
Write-Output "Host-only class output: $build"
