param([switch]$Api35)
$ErrorActionPreference='Stop'
$projectRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$source=Join-Path $projectRoot 'android-launcher/native-shell/src/main/java'
$package=Join-Path $source 'dev/k770/nativeui/mms'
$classes=Join-Path $projectRoot 'artifacts/android-launcher/mms-study/classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$pure=@('MmsMessage.java','MmsPicture.java','MmsLocation.java','MmsPdu.java','MmsStore.java','MmsBackendLock.java','MmsOperations.java') | ForEach-Object {Join-Path $package $_}
& javac -encoding UTF-8 --release 8 -Xlint:all -d $classes @pure (Join-Path $PSScriptRoot 'MmsNativeTest.java')
if($LASTEXITCODE -ne 0){throw 'MMS host compilation failed'}
& java -cp $classes dev.k770.nativeui.mms.MmsNativeTest
if($LASTEXITCODE -ne 0){throw 'MMS host tests failed'}
if($Api35){
    $sdkRoot=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android/Sdk'}
    $androidJar=Join-Path $sdkRoot 'platforms/android-35/android.jar'
    $all=@(Get-ChildItem -LiteralPath $package -Filter '*.java' -File | ForEach-Object FullName)
    $stubs=@(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'api-stubs') -Filter '*.java' -File -Recurse | ForEach-Object FullName)
    & javac -encoding UTF-8 -source 8 -target 8 -cp $androidJar -d $classes @all @stubs (Join-Path $source 'dev/k770/nativeui/SonyApp.java') (Join-Path $source 'dev/k770/nativeui/SonyEditor.java')
    if($LASTEXITCODE -ne 0){throw 'MMS focused API35 compilation failed'}
    Write-Output 'PASS all MMS production sources compile against API35 (Java8); shared UI represented by signature stubs'
}
