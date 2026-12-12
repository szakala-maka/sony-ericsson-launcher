param([string]$Sdk = $env:ANDROID_HOME, [string]$ShellClasses)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$main = Join-Path $root 'android-launcher\native-shell\src\main'
$android = Join-Path $Sdk 'platforms\android-35\android.jar'
if (!$ShellClasses) {
    $ShellClasses = Join-Path $root 'artifacts\android-launcher\native-shell\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
}
$build = Join-Path $root ('artifacts\android-launcher\tips-study\classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $build -Force | Out-Null
$files = (Get-ChildItem (Join-Path $main 'java\dev\k770\nativeui\tips') -Filter '*.java').FullName
& javac --release 8 -encoding UTF-8 -Xlint:all -cp "$android;$ShellClasses" -d $build $files (Join-Path $PSScriptRoot 'TipsTest.java')
if ($LASTEXITCODE) { throw 'Tips API 35 compilation failed' }
& java -cp "$build;$ShellClasses" dev.k770.nativeui.tips.TipsTest (Join-Path $main 'assets\sony') (Join-Path $root 'artifacts\native-offline-settings-followup\first')
if ($LASTEXITCODE) { throw 'Tips host tests failed' }
