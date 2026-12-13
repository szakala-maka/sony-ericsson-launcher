param([string]$Sdk = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
$jar = Join-Path $Sdk 'platforms/android-35/android.jar'
if (!(Test-Path -LiteralPath $jar)) { throw "Missing $jar" }
$source = "$PSScriptRoot/../../native-shell/src/main/java/dev/k770/nativeui/media/SongMic.java"
$build = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot ('build-' + [Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    javac @flags -cp $jar -d "$build/api" $source
    if ($LASTEXITCODE) { throw 'Android API 35 compilation failed' }
    Write-Output 'PASS SongMic API 35 / Java 8'
    $shared = "$PSScriptRoot/../command-mic-tests/host"
    $doubles = @("$shared/Activity.java", "$shared/KeyguardManager.java", "$shared/Handler.java",
                 "$shared/Looper.java", "$PSScriptRoot/host/AudioRecord.java")
    javac @flags -cp "$build/api;$jar" -d "$build/host" @doubles "$PSScriptRoot/SongMicTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$build/host;$build/api" dev.k770.nativeui.media.SongMicTest
    if ($LASTEXITCODE) { throw 'SongMic checks failed' }
} finally {
    if ($build.Parent.FullName -eq $PSScriptRoot -and $build.Name -match '^build-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $build.FullName -Recurse -Force
    }
}
