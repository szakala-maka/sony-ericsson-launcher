$ErrorActionPreference = 'Stop'
$main = Join-Path $PSScriptRoot '../../native-shell/src/main'
$package = Join-Path $main 'java/dev/k770/nativeui/mms'
$templates = Join-Path $main 'assets/sony/fs/tpa/system/messaging/templates'
$sources = @('MmsMessage','MmsStore','MmsPdu','MmsBackendLock','MmsOperations','MmsLocation','MmsPicture') |
    ForEach-Object { Join-Path $package "$_.java" }
$sources += Join-Path $PSScriptRoot 'MmsSlideTest.java'
$sources += Join-Path $PSScriptRoot '../mms-native-tests/MmsNativeTest.java'
$work = New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot ([Guid]::NewGuid().ToString('N')))
try {
    & javac -encoding UTF-8 --release 8 -Xlint:all -d $work.FullName @sources
    if ($LASTEXITCODE -ne 0) { throw 'MMS test compilation failed' }
    foreach ($test in 'MmsSlideTest','MmsNativeTest') {
        & java "-Djava.io.tmpdir=$($work.FullName)" -cp $work.FullName "dev.k770.nativeui.mms.$test" $templates
        if ($LASTEXITCODE -ne 0) { throw "$test failed" }
    }
} finally {
    $target = (Resolve-Path -LiteralPath $work.FullName).Path
    if ((Split-Path -Parent $target) -eq $PSScriptRoot -and (Split-Path -Leaf $target) -match '^[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $target -Recurse -Force
    }
}
