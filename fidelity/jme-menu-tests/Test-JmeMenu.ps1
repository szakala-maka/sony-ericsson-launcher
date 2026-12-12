param([string]$Sdk = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$android = Join-Path $Sdk 'platforms\android-35\android.jar'
$source = Join-Path $root 'android-launcher\native-shell\src\main\java\dev\k770\nativeui'
$jars = Join-Path $root 'artifacts\android-launcher\jme-study\prepared-assets\jme'
$build = Join-Path $PSScriptRoot ('classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $build | Out-Null
try {
    $java = Join-Path $root 'android-launcher\native-shell\src\main\java'
    & javac --release 8 -encoding UTF-8 -Xlint:all -cp "$android" -sourcepath $java -d "$build\api" `
        "$source\SonyApp.java" "$source\jme\SuiteListing.java" "$source\jme\SonyJmeApp.java"
    if ($LASTEXITCODE -ne 0) { throw 'Java 8 / API 35 compilation failed' }
    Write-Output 'Java 8 / API 35 menu compilation passed'
    $files = (Get-ChildItem -LiteralPath "$PSScriptRoot\host" -Filter '*.java').FullName
    & javac --release 8 -encoding UTF-8 -Xlint:all -cp "$build\api;$android" -d "$build\host" $files
    if ($LASTEXITCODE -ne 0) { throw 'Host fixtures failed to compile' }
    & java -cp "$build\host;$build\api;$android" dev.k770.nativeui.jme.MenuTest $jars "$root\artifacts"
    if ($LASTEXITCODE -ne 0) { throw 'JME menu checks failed' }
} finally {
    $resolved = (Resolve-Path -LiteralPath $build).Path
    if ((Split-Path -Parent $resolved) -eq $PSScriptRoot -and (Split-Path -Leaf $resolved) -match '^classes-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
