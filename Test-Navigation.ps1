$ErrorActionPreference='Stop'
$outputDirectory=Join-Path (Split-Path $PSScriptRoot -Parent) 'artifacts\android-launcher\host-tests'
New-Item -ItemType Directory -Force -Path $outputDirectory | Out-Null
& javac -encoding UTF-8 -source 8 -target 8 -d $outputDirectory (Join-Path $PSScriptRoot 'app\src\main\java\dev\k770\launcher\NavigationModel.java') (Join-Path $PSScriptRoot 'app\src\main\java\dev\k770\launcher\CalculatorEngine.java') (Join-Path $PSScriptRoot 'tests\NavigationModelTest.java') (Join-Path $PSScriptRoot 'tests\CalculatorEngineTest.java')
if($LASTEXITCODE -ne 0){throw 'Navigation test compilation failed'}
& java -cp $outputDirectory dev.k770.launcher.NavigationModelTest
if($LASTEXITCODE -ne 0){throw 'Navigation tests failed'}
& java -cp $outputDirectory dev.k770.launcher.CalculatorEngineTest
if($LASTEXITCODE -ne 0){throw 'Calculator tests failed'}
