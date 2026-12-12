param([string]$JavaHome='', [switch]$Api35)
$ErrorActionPreference='Stop'
$projectRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$source=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java'
$appSource=Join-Path $projectRoot 'android-launcher\app\src\main\java'
$classes=Join-Path ([IO.Path]::GetTempPath()) ('sony-organizer-host-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
$javac=if($JavaHome){Join-Path $JavaHome 'bin\javac.exe'}else{'javac'}
$java=if($JavaHome){Join-Path $JavaHome 'bin\java.exe'}else{'java'}
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $classes (Join-Path $source 'dev\k770\nativeui\organizer\OrganizerData.java') (Join-Path $source 'dev\k770\nativeui\organizer\OrganizerLogic.java') (Join-Path $source 'dev\k770\nativeui\organizer\PocketCalculator.java') (Join-Path $source 'dev\k770\nativeui\OriginalLanguage.java') (Join-Path $appSource 'dev\k770\launcher\CalculatorEngine.java') (Join-Path $PSScriptRoot 'OrganizerDataTest.java')
if($LASTEXITCODE -ne 0){throw 'Organizer host Java 8 compilation failed'}
& $java -cp $classes dev.k770.nativeui.organizer.OrganizerDataTest (Join-Path $source '..\assets\sony\fs\tpa\preset\system\language\en.lng')
if($LASTEXITCODE -ne 0){throw 'Organizer host checks failed'}
if($Api35){
    $sdkRoot=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{$env:ANDROID_SDK_ROOT}
    $androidJar=Join-Path $sdkRoot 'platforms\android-35\android.jar'
    if(!(Test-Path -LiteralPath $androidJar)){throw 'Android API 35 platform jar unavailable'}
    $allOrganizer=@(Get-ChildItem (Join-Path $source 'dev\k770\nativeui\organizer') -Filter '*.java' -File | ForEach-Object FullName)
    & $javac -encoding UTF-8 -source 8 -target 8 -cp $androidJar -sourcepath "$source;$appSource" -d $classes @allOrganizer
    if($LASTEXITCODE -ne 0){throw 'Organizer API 35 Java 8 compile failed'}
    Write-Output 'PASS all organizer production sources compile against API 35 with Java 8 syntax/bytecode'
}
Write-Output "Host-only class output: $classes"
