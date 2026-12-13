param([string]$JavaHome = $env:JAVA_HOME, [string]$SdkRoot = $env:ANDROID_SDK_ROOT)
$ErrorActionPreference = 'Stop'
if (!$SdkRoot) { $SdkRoot = $env:ANDROID_HOME }
$jar = Join-Path $SdkRoot 'platforms\android-35\android.jar'
if (!(Test-Path -LiteralPath $jar)) { throw "Missing Android 35 SDK at $jar" }
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$source = Join-Path $PSScriptRoot '..\..\native-shell\src\main\java\dev\k770\nativeui\media\SessionEffects.java'
$output = Join-Path ([IO.Path]::GetTempPath()) ('sony-effects-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $output | Out-Null

# Compile the production class against the SDK alone. Run that same bytecode with host fakes.
& $javac --release 8 -encoding UTF-8 -Xlint:all -cp $jar -d $output $source
if ($LASTEXITCODE -ne 0) { throw 'Android SDK 35 SessionEffects compilation failed' }
$fakes = Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'fakes') -Filter '*.java' -File | Select-Object -ExpandProperty FullName
& $javac --release 8 -encoding UTF-8 -Xlint:all -cp $output -d $output $fakes (Join-Path $PSScriptRoot 'SessionEffectsTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Session effects host compilation failed' }
& $java -cp $output dev.k770.nativeui.media.SessionEffectsTest
if ($LASTEXITCODE -ne 0) { throw 'Session effects host tests failed' }
