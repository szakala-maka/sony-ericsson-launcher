param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$files = Join-Path $root 'native-shell\src\main\java\dev\k770\nativeui\files'
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$build = Join-Path $PSScriptRoot ('classes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $build | Out-Null
try {
    & $javac -encoding UTF-8 --release 8 -Xlint:all -Werror -d $build `
        (Join-Path $files 'FilesTransfer.java') (Join-Path $files 'FileNameMatch.java') `
        (Join-Path $files 'FileTreeSearch.java') (Join-Path $PSScriptRoot 'FileTreeSearchTest.java')
    if ($LASTEXITCODE -ne 0) { throw 'Java 8 file search compilation failed' }
    & $java -Xmx48m -cp $build dev.k770.nativeui.files.FileTreeSearchTest
    if ($LASTEXITCODE -ne 0) { throw 'File tree search checks failed' }
} finally {
    if ((Resolve-Path -LiteralPath $build).ProviderPath -eq $build -and
        [IO.Path]::GetDirectoryName($build) -eq $PSScriptRoot) {
        Remove-Item -LiteralPath $build -Recurse -Force
    }
}
