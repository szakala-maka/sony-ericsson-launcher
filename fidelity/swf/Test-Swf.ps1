$ErrorActionPreference='Stop'
$projectRoot=Split-Path (Split-Path (Split-Path $PSScriptRoot -Parent) -Parent) -Parent
$sources=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java\dev\k770\nativeui\swf'
$output=Join-Path $projectRoot 'artifacts\android-launcher\fidelity-swf'
$classes=Join-Path $output 'classes'
$resources=Join-Path $projectRoot 'artifacts\android-launcher\fidelity-resources\extracted-v3'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$androidSources=@('SwfCanvasRenderer.java','StandbyMovie.java','DesktopMovie.java','ThemeCanvas.java')
$javaSources=@(Get-ChildItem -LiteralPath $sources -Filter '*.java' | Where-Object { $_.Name -notin $androidSources } | ForEach-Object FullName)
$javaSources+=Join-Path $PSScriptRoot 'SwfInventory.java'
$javaSources+=Join-Path $PSScriptRoot 'SwfParserTest.java'
$javaSources+=Join-Path $PSScriptRoot 'ThemeAnimationTest.java'
& javac -encoding UTF-8 -source 8 -target 8 -d $classes @javaSources
if($LASTEXITCODE -ne 0){throw 'SWF host source compilation failed'}
& java -cp $classes dev.k770.nativeui.swf.SwfParserTest $resources
if($LASTEXITCODE -ne 0){throw 'SWF parser/path/timeline tests failed'}
& java '-Djava.awt.headless=true' -cp $classes dev.k770.nativeui.swf.ThemeAnimationTest $resources $output
if($LASTEXITCODE -ne 0){throw 'SWF native animation tests failed'}
& java '-Djava.awt.headless=true' -cp $classes dev.k770.nativeui.swf.SwfInventory $resources $output
if($LASTEXITCODE -ne 0){throw 'Original SWF inventory failed'}
& python (Join-Path $PSScriptRoot 'verify_inventory.py') $resources $output
if($LASTEXITCODE -ne 0){throw 'Independent original-byte SWF verification failed'}
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
$androidJar=Join-Path $sdk 'platforms\android-35\android.jar'
$canvasSources=@($androidSources | ForEach-Object { Join-Path $sources $_ })
& javac -encoding UTF-8 -source 8 -target 8 -cp "$classes;$androidJar" -d (Join-Path $output 'android-compile') @canvasSources
if($LASTEXITCODE -ne 0){throw 'SWF Android Canvas adapter compilation failed'}
