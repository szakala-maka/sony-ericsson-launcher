param([string]$Sdk = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
$jar = Join-Path $Sdk 'platforms/android-35/android.jar'
if (!(Test-Path -LiteralPath $jar)) { throw "Missing $jar" }
$mms = (Resolve-Path "$PSScriptRoot/../../native-shell/src/main/java/dev/k770/nativeui/mms").Path
$build = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot ('build-' + [Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    javac @flags -cp $jar -d "$build/api" "$mms/VoiceCapture.java" "$mms/VoiceRecorder.java"
    if ($LASTEXITCODE) { throw 'Android API 35 compilation failed' }
    Write-Output 'PASS VoiceRecorder API 35 / Java 8'
    $doubles = (Get-ChildItem -LiteralPath "$PSScriptRoot/host" -File -Filter '*.java').FullName
    javac @flags -cp "$build/api;$jar" -d "$build/host" @doubles "$PSScriptRoot/VoiceRecorderTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$build/host;$build/api" dev.k770.nativeui.mms.VoiceRecorderTest "$build"
    if ($LASTEXITCODE) { throw 'Voice recorder checks failed' }
} finally {
    if ($build.Parent.FullName -eq $PSScriptRoot -and $build.Name -match '^build-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $build.FullName -Recurse -Force
    }
}
