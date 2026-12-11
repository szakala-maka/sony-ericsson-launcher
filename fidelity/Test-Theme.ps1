$ErrorActionPreference='Stop'
$projectRoot=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$source=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\OriginalTheme.java'
$classes=Join-Path $projectRoot 'artifacts\android-launcher\native-theme-test'
$assets=Join-Path $projectRoot 'android-launcher\native-shell\src\main\assets\sony'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& javac -encoding UTF-8 -source 8 -target 8 -d $classes $source (Join-Path $PSScriptRoot 'ThemeFormatTest.java')
if($LASTEXITCODE -ne 0){throw 'Original theme parser compilation failed'}
& java -cp $classes dev.k770.nativeui.ThemeFormatTest $assets
if($LASTEXITCODE -ne 0){throw 'Original theme parser checks failed'}
