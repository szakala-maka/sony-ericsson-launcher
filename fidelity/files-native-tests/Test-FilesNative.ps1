param([string]$JavaHome = '', [switch]$CompileAndroid)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('k770-files-native-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$sources = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java'
$files = Join-Path $sources 'dev\k770\nativeui\files'
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild (Join-Path $files 'FilesTransfer.java') (Join-Path $files 'LocalFiles.java') (Join-Path $PSScriptRoot 'LocalFilesTest.java') (Join-Path $PSScriptRoot 'FilesTransferTest.java') (Join-Path $sources 'dev\k770\nativeui\OriginalLanguage.java') (Join-Path $PSScriptRoot 'FilesLabelsTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Java 8 file helper compilation failed' }
& $javac -encoding UTF-8 --release 8 -Xlint:all -cp $testBuild -d $testBuild (Join-Path $files 'PictureBrowser.java') (Join-Path $files 'StorageLocations.java') (Join-Path $PSScriptRoot 'StorageLocationsTest.java') (Join-Path $PSScriptRoot 'PictureBrowserTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Picture browser compilation failed' }
& $javac -encoding UTF-8 --release 8 -Xlint:all -cp $testBuild -d $testBuild (Join-Path $files 'FolderView.java') (Join-Path $PSScriptRoot 'FolderViewTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Folder view compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.files.FolderViewTest
if ($LASTEXITCODE -ne 0) { throw 'Folder view checks failed' }
& $java -cp $testBuild dev.k770.nativeui.files.StorageLocationsTest
if ($LASTEXITCODE -ne 0) { throw 'Storage location checks failed' }
& $java -cp $testBuild dev.k770.nativeui.files.PictureBrowserTest
if ($LASTEXITCODE -ne 0) { throw 'Picture browser checks failed' }
& $java -cp $testBuild dev.k770.nativeui.files.FilesTransferTest
if ($LASTEXITCODE -ne 0) { throw 'Transfer integrity checks failed' }
# A Windows junction exercises linked ancestors without requiring symlink privileges.
$fixture = @()
if ($env:OS -eq 'Windows_NT') {
    $root = Join-Path $testBuild 'Mounted'
    $outside = Join-Path $testBuild 'Outside'
    $link = Join-Path $root 'Alias'
    New-Item -ItemType Directory -Path $root,$outside | Out-Null
    New-Item -ItemType File -Path (Join-Path $outside 'private.txt') | Out-Null
    New-Item -ItemType Junction -Path $link -Target $outside | Out-Null
    $fixture = @($root)
}
try {
    & $java -cp $testBuild dev.k770.nativeui.files.LocalFilesTest @fixture
    if ($LASTEXITCODE -ne 0) { throw 'Direct storage checks failed' }
} finally {
    if ($fixture.Count) { [IO.Directory]::Delete($link) }
}
& $java -cp $testBuild dev.k770.nativeui.files.FilesLabelsTest (Join-Path $projectRoot 'android-launcher\native-shell\src\main\assets\sony\fs\tpa\preset\system\language\en.lng')
if ($LASTEXITCODE -ne 0) { throw 'Original file-label provenance checks failed' }
if ($CompileAndroid) {
    $androidJar = Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'
    if (-not (Test-Path -LiteralPath $androidJar)) { throw 'Android API 35 SDK jar is unavailable' }
    $androidSources = @(Get-ChildItem -LiteralPath $files -Filter '*.java' | ForEach-Object FullName)
    & $javac -encoding UTF-8 -source 8 -target 8 -Xlint:deprecation -classpath $androidJar -sourcepath $sources -d $testBuild $androidSources
    if ($LASTEXITCODE -ne 0) { throw 'Native Files Android source compilation failed' }
    Write-Output 'PASS native Files sources compiled against Android API 35 with Java 8 source/target'
}
Write-Output "Host-only class output: $testBuild"
