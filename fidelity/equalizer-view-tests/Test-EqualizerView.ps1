$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$src = Join-Path $root 'android-launcher\native-shell\src\main\java'
$app = Join-Path $root 'android-launcher\app\src\main\java'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
$jar = Join-Path $sdk 'platforms\android-35\android.jar'
if (!(Test-Path -LiteralPath $jar)) { throw 'Android API 35 platform jar unavailable' }
$classes = Join-Path $PSScriptRoot ('build-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
try {
    $view = Join-Path $src 'dev\k770\nativeui\media\EqualizerView.java'
    $test = Join-Path $PSScriptRoot 'EqualizerViewTest.java'
    & javac -encoding UTF-8 --release 8 -cp $jar -sourcepath "$src;$app" -d $classes $view $test
    if ($LASTEXITCODE -ne 0) { throw 'API 35 Java 8 compilation failed' }
    & java '-Djava.awt.headless=true' -cp "$classes;$jar" dev.k770.nativeui.media.EqualizerViewTest $root
    if ($LASTEXITCODE -ne 0) { throw 'Equalizer host checks failed' }
} finally {
    $output = (Resolve-Path -LiteralPath $classes).Path
    if ((Split-Path -Parent $output) -eq $PSScriptRoot -and (Split-Path -Leaf $output) -match '^build-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $output -Recurse -Force
    }
}
