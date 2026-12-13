param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$files = Join-Path $root 'native-shell\src\main\java\dev\k770\nativeui\files'
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$temp = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).ProviderPath
$testBuild = Join-Path $temp ('k770-files-batch-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
try {
    & $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild (Join-Path $files 'FilesTransfer.java') (Join-Path $files 'FilesBatch.java') (Join-Path $files 'LocalFiles.java') (Join-Path $PSScriptRoot 'FilesBatchTest.java')
    if ($LASTEXITCODE -ne 0) { throw 'Java 8 batch compilation failed' }
    & $java -cp $testBuild dev.k770.nativeui.files.FilesBatchTest $testBuild
    if ($LASTEXITCODE -ne 0) { throw 'File batch checks failed' }
} finally {
    if ((Resolve-Path -LiteralPath $testBuild).ProviderPath -eq $testBuild) {
        Remove-Item -LiteralPath $testBuild -Recurse -Force
    }
}
