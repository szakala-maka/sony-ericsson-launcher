param([string]$Sdk = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
$jar = Join-Path $Sdk 'platforms/android-35/android.jar'
if (!(Test-Path -LiteralPath $jar)) { throw "Missing $jar" }
$src = (Resolve-Path "$PSScriptRoot/../../native-shell/src/main/java").Path
$reader = "$src/dev/k770/nativeui/files/VideoThumbnail.java"
$temp = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$build = New-Item -ItemType Directory -Path (Join-Path $temp ('k770-video-' + [Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    # Compile production code first. Only the test JVM sees the Android doubles.
    javac @flags -cp $jar -sourcepath $src -d "$build/api" $reader
    if ($LASTEXITCODE) { throw 'Android API 35 compilation failed' }
    Write-Output 'PASS VideoThumbnail and storage adapters compiled against Android API 35'
    $doubles = (Get-ChildItem -LiteralPath "$PSScriptRoot/host" -File -Filter '*.java').FullName
    javac @flags -cp "$build/api;$jar" -d "$build/host" @doubles "$PSScriptRoot/VideoThumbnailTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$build/host;$build/api;$jar" dev.k770.nativeui.files.VideoThumbnailTest
    if ($LASTEXITCODE) { throw 'Host thumbnail checks failed' }
} finally {
    if ($build.Parent.FullName -eq $temp.TrimEnd('\','/') -and $build.Name -match '^k770-video-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $build.FullName -Recurse -Force
    }
}
