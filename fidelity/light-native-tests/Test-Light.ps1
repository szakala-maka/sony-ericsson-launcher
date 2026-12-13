param([string]$AndroidHome = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$main = Join-Path $root 'native-shell\src\main'
$ui = Join-Path $main 'java\dev\k770\nativeui'
$light = Join-Path $ui 'light'
$output = Join-Path $PSScriptRoot ('classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $output | Out-Null
try {
    $hostFiles = 'OriginalLanguage.java','OriginalIcon.java','OriginalPng.java','light\LightBackend.java','light\LightSession.java' |
        ForEach-Object { Join-Path $ui $_ }
    & javac --release 8 -encoding UTF-8 -Xlint:all -d $output @hostFiles (Join-Path $PSScriptRoot 'LightTest.java')
    if ($LASTEXITCODE) { throw 'Light host compilation failed' }
    & java -cp $output dev.k770.nativeui.light.LightTest (Join-Path $main 'assets\sony')
    if ($LASTEXITCODE) { throw 'Light host tests failed' }

    $android = Join-Path $AndroidHome 'platforms\android-35\android.jar'
    $sources = (Get-ChildItem -LiteralPath $light -Filter '*.java').FullName
    & javac --release 8 -encoding UTF-8 -cp $android -sourcepath (Join-Path $main 'java') -d $output @sources
    if ($LASTEXITCODE) { throw 'Light API 35 compilation failed' }
    Write-Output 'PASS Light API 35 javac'
} finally {
    $resolved = (Resolve-Path -LiteralPath $output).Path
    if ((Split-Path -Parent $resolved) -eq $PSScriptRoot -and (Split-Path -Leaf $resolved) -match '^classes-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
