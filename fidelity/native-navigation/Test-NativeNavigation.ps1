param([string]$JavaHome = '')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$testBuild = Join-Path ([IO.Path]::GetTempPath()) ('k770-native-navigation-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testBuild | Out-Null
$javac = if ($JavaHome) { Join-Path $JavaHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JavaHome) { Join-Path $JavaHome 'bin\java.exe' } else { 'java' }
$model = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\OriginalMenu.java'
$navigation = Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\NativeNavigation.java'
$modelTests = Join-Path $projectRoot 'android-launcher\fidelity\ui-model\OriginalMenuTest.java'
$source = Join-Path $projectRoot 'android-launcher\native-shell\src\main\assets\sony\fs\tpa\preset\system\menu\menu.ml'
$recovered = Join-Path $projectRoot 'research\offline-feature-inventory\menu-00.xml'
$contractPath = Join-Path $projectRoot 'artifacts\android-launcher\fidelity-desktop\desktop-contract.json'
$contract = Get-Content -LiteralPath $contractPath -Raw | ConvertFrom-Json
if ($contract.initial_focus -ne 4 -or $contract.initial_focus_id -ne 'Messaging' -or $contract.cells.Count -ne 12) {
    throw 'Unexpected independent desktop contract'
}
$contractRows = foreach ($cell in $contract.cells) {
    @($cell.index, $cell.id, $cell.label.symbol, $cell.icons.unselected.symbol, $cell.icons.selected.symbol,
      $cell.up, $cell.down, $cell.left, $cell.right) -join "`t"
}
$contractTsv = Join-Path $testBuild 'desktop-contract.tsv'
[IO.File]::WriteAllLines($contractTsv, [string[]]$contractRows, (New-Object Text.UTF8Encoding($false)))
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $testBuild $model $navigation $modelTests (Join-Path $PSScriptRoot 'NativeNavigationTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Java 8 navigation compilation failed' }
& $java -cp $testBuild dev.k770.nativeui.OriginalMenuTest $source
if ($LASTEXITCODE -ne 0) { throw 'Original document tests failed' }
& $java -cp $testBuild dev.k770.nativeui.NativeNavigationTest $source $contractTsv $recovered
if ($LASTEXITCODE -ne 0) { throw 'Native navigation tests failed' }
Write-Output "Host-only class output: $testBuild"
