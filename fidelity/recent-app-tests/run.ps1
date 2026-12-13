$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../../..").Path
$launcher = (Resolve-Path "$PSScriptRoot/../..").Path
$src = "$launcher/native-shell/src/main/java/dev/k770/nativeui"
$platform = "$env:ANDROID_HOME/platforms/android-35/android.jar"
if (!(Test-Path -LiteralPath $platform)) { throw "Missing $platform" }
$out = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot ([Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    $sources = @("$src/SonyApp.java", "$src/activity/RecentApps.java")
    $stubs = (Get-ChildItem -LiteralPath "$PSScriptRoot/host" -File -Filter '*.java').FullName
    javac @flags -cp $platform -d "$out/host" @sources @stubs "$PSScriptRoot/RecentAppsTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$out/host;$platform" dev.k770.nativeui.RecentAppsTest
    if ($LASTEXITCODE) { throw 'Host checks failed' }

    $artifacts = "$root/artifacts/android-launcher"
    $path = 'native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes'
    $classes = @("$artifacts/artifacts/android-launcher/$path", "$artifacts/$path") |
        Where-Object { Test-Path -LiteralPath "$_/dev/k770/nativeui/SonyUi.class" } |
        Sort-Object { (Get-Item "$_/dev/k770/nativeui/SonyUi.class").LastWriteTime } -Descending |
        Select-Object -First 1
    if ($classes) {
        javac @flags -cp "$platform;$classes" -d "$out/api" @sources "$src/SonyUi.java"
        if ($LASTEXITCODE) { throw 'API 35 compilation failed' }
        Write-Output 'API 35 and launcher UI compilation passed'
    } else {
        Write-Output 'No cached launcher classes. Skipped launcher integration compile.'
    }
} finally {
    if ($out.Parent.FullName -eq $PSScriptRoot -and $out.Name -match '^[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $out.FullName -Recurse -Force
    }
}
