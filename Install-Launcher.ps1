param([Parameter(Mandatory=$true)][string]$Serial,[switch]$Tests)
$ErrorActionPreference='Stop'
if(-not $env:ANDROID_HOME){$env:ANDROID_HOME=Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
$adbTool=Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$outputDirectory=Join-Path (Split-Path $PSScriptRoot -Parent) 'artifacts\android-launcher\native-shell\outputs\apk'
& $adbTool -s $Serial install -r (Join-Path $outputDirectory 'debug\native-shell-debug.apk')
if($LASTEXITCODE -ne 0){throw 'Launcher installation failed'}
if($Tests){
    & $adbTool -s $Serial install -r -t (Join-Path $outputDirectory 'androidTest\debug\native-shell-debug-androidTest.apk')
    if($LASTEXITCODE -ne 0){throw 'Test runner installation failed'}
    $instrumentationOutput = & $adbTool -s $Serial shell am instrument -w dev.k770.launcher.test/dev.k770.nativeui.NativeLauncherDeviceTest
    $instrumentationOutput | Write-Output
    if($LASTEXITCODE -ne 0 -or ($instrumentationOutput -join "`n") -notmatch 'PASS \d+ native launcher checks'){throw 'Instrumentation regression checks did not pass'}
}
