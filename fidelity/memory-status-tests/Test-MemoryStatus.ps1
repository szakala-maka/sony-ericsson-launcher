$ErrorActionPreference = 'Stop'
$source = Join-Path $PSScriptRoot '..\..\native-shell\src\main\java\dev\k770\nativeui\files\MemoryStatusScan.java'
$fixture = Join-Path $PSScriptRoot ('tmp-' + [Guid]::NewGuid().ToString('N'))
$outside = Join-Path $fixture 'Outside'
$mounted = Join-Path $fixture 'Mounted'
$link = Join-Path $mounted 'Alias'
New-Item -ItemType Directory -Path $fixture,$outside,$mounted | Out-Null
try {
    & javac --release 8 -Xlint:all -d $fixture $source (Join-Path $PSScriptRoot 'MemoryStatusScanTest.java')
    if ($LASTEXITCODE) { throw 'Scanner test compilation failed' }
    [IO.File]::WriteAllBytes((Join-Path $outside 'sample.jpg'),[byte[]](1,2,3))
    New-Item -ItemType Junction -Path $link -Target $outside | Out-Null
    try {
        & java -cp $fixture dev.k770.nativeui.files.MemoryStatusScanTest $fixture
        if ($LASTEXITCODE) { throw 'Scanner checks failed' }
    } finally { [IO.Directory]::Delete($link) }
} finally {
    $target = (Resolve-Path -LiteralPath $fixture).ProviderPath
    if ((Split-Path -Parent $target) -eq $PSScriptRoot -and (Split-Path -Leaf $target) -match '^tmp-[a-f0-9]{32}$' -and !(Test-Path -LiteralPath $link)) {
        Remove-Item -LiteralPath $target -Recurse -Force
    }
}
