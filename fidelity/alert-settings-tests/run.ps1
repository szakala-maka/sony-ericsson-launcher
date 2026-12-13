$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../../..").Path
$launcher = (Resolve-Path "$PSScriptRoot/../..").Path
$src = "$launcher/native-shell/src/main/java/dev/k770/nativeui"
$platform = "$env:ANDROID_HOME/platforms/android-35/android.jar"
$classes = "$root/artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
if (!(Test-Path -LiteralPath $platform)) { throw "Missing $platform" }
$out = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot ([Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    $sources = @("$src/SonyApp.java", "$src/activity/SonyEventsApp.java", "$src/activity/AlertSettings.java")
    $stubs = (Get-ChildItem -LiteralPath "$PSScriptRoot/host-stubs" -Filter '*.java' -Recurse -File).FullName
    javac @flags -cp $platform -d "$out/host" @sources @stubs "$PSScriptRoot/AlertSettingsTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$out/host;$platform" dev.k770.nativeui.activity.AlertSettingsTest
    if ($LASTEXITCODE) { throw 'Host tests failed' }

    if (Test-Path -LiteralPath "$classes/dev/k770/nativeui/SonyUi.class") {
        javac @flags -cp "$platform;$classes" -d "$out/api" @sources "$src/activity/AppAlertService.java"
        if ($LASTEXITCODE) { throw 'API compilation failed' }
        Write-Output 'API 35 with real service and cached launcher UI passed'
    } else {
        Write-Output 'No cached launcher classes. Skipped API integration compilation.'
    }
} finally {
    if ($out.Parent.FullName -eq $PSScriptRoot -and $out.Name -match '^[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $out.FullName -Recurse -Force
    }
}
