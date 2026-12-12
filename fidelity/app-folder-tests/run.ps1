$ErrorActionPreference = 'Stop'
$tests = $PSScriptRoot
$root = (Resolve-Path "$tests/../../..").Path
$src = "$root/android-launcher/native-shell/src/main/java/dev/k770/nativeui"
$platform = "$env:ANDROID_HOME/platforms/android-35/android.jar"
if (!(Test-Path -LiteralPath $platform)) { throw "Missing $platform" }
$out = New-Item -ItemType Directory -Path (Join-Path $tests ([Guid]::NewGuid().ToString('N')))
try {
    $flags = @('--release', '8', '-encoding', 'UTF-8', '-Xlint:all', '-Werror')
    $sources = @("$src/SonyApp.java", "$src/SonyEditor.java", "$src/AppFolderStore.java", "$src/AppFolders.java")
    $stubs = (Get-ChildItem -LiteralPath "$tests/host-stubs" -Filter '*.java' -Recurse -File).FullName
    javac @flags -cp $platform -d "$out/host" @sources @stubs "$tests/AppFoldersTest.java"
    if ($LASTEXITCODE) { throw 'Host compilation failed' }
    java -cp "$out/host;$platform" dev.k770.nativeui.AppFoldersTest
    if ($LASTEXITCODE) { throw 'Host tests failed' }

    $classes = "$root/artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
    if (Test-Path -LiteralPath "$classes/dev/k770/nativeui/SonyUi.class") {
        javac @flags -cp "$platform;$classes" -d "$out/api" @sources
        if ($LASTEXITCODE) { throw 'API compilation failed' }
        Write-Output 'API 35 and cached launcher UI compilation passed'
    } else {
        Write-Output 'Cached launcher UI unavailable. Skipped API integration compilation.'
    }
} finally {
    if ($out.Parent.FullName -eq $tests -and $out.Name -match '^[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $out.FullName -Recurse -Force
    }
}
