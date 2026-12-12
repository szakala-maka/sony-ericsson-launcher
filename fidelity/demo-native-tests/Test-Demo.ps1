param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$ShellClasses
)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
if (-not $ShellClasses) {
    $ShellClasses = Join-Path $root 'artifacts\android-launcher\native-shell\intermediates\javac\debug\compileDebugJavaWithJavac\classes'
}
$android = Join-Path $Sdk 'platforms\android-35\android.jar'
$main = Join-Path $root 'android-launcher\native-shell\src\main'
$source = Join-Path $main 'java\dev\k770\nativeui\demo'
$asset = Join-Path $main 'assets\sony\fs\tpa\user\video\Demo tour.mp4'
$original = Join-Path $root 'artifacts\android-launcher\fidelity-resources\extracted-v3\original-fs\tpa\user\video\Demo tour.mp4'
$expected = 'BC6272E0AE805FA95FB6321B648C23AFD1778905AA1BD91A97371B44837A499D'
foreach ($file in @($original, $asset)) {
    if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $expected) {
        throw "Unexpected Demo tour bytes in $file"
    }
}
Write-Output "Original and asset SHA-256 match $expected"
$json = & ffprobe -v error -show_streams -show_format -of json $asset
if ($LASTEXITCODE -ne 0) { throw 'ffprobe failed' }
$media = ($json -join "`n") | ConvertFrom-Json
$v = $media.streams | Where-Object { $_.codec_type -eq 'video' }
$a = $media.streams | Where-Object { $_.codec_type -eq 'audio' }
if ($v.codec_name -ne 'mpeg4' -or $v.width -ne 320 -or $v.height -ne 240 -or
    $v.display_aspect_ratio -ne '4:3' -or $v.sample_aspect_ratio -ne '1:1' -or
    $a.codec_name -ne 'aac' -or $a.channels -ne 2 -or $media.format.duration -ne '31.713333') {
    throw 'Unexpected Demo tour streams'
}
Write-Output "Verified 320x240 4:3 MPEG-4 and stereo AAC, $($media.format.duration) s"
if (-not (Test-Path -LiteralPath (Join-Path $ShellClasses 'dev\k770\nativeui\SonyUi.class'))) {
    throw 'Supply -ShellClasses with existing native shell debug classes'
}
$build = Join-Path $PSScriptRoot ('classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $build | Out-Null
try {
    $files = (Get-ChildItem -LiteralPath $source -Filter '*.java').FullName
    & javac --release 8 -encoding UTF-8 -Xlint:all -cp "$android;$ShellClasses" -d $build $files (Join-Path $PSScriptRoot 'DemoSessionTest.java')
    if ($LASTEXITCODE -ne 0) { throw 'API 35 focused javac failed' }
    Write-Output 'API 35 focused javac passed'
    & java -cp $build dev.k770.nativeui.demo.DemoSessionTest
    if ($LASTEXITCODE -ne 0) { throw 'DemoSession checks failed' }
} finally {
    $resolved = (Resolve-Path -LiteralPath $build).Path
    if ((Split-Path -Parent $resolved) -eq $PSScriptRoot -and (Split-Path -Leaf $resolved) -match '^classes-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
