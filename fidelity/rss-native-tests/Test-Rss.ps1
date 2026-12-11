param([string]$JavaHome='', [switch]$Api35)
$ErrorActionPreference='Stop'
$projectRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$source=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java'
$appSource=Join-Path $projectRoot 'android-launcher\app\src\main\java'
$package=Join-Path $source 'dev\k770\nativeui\rss'
$classes=Join-Path ([IO.Path]::GetTempPath()) ('sony-rss-host-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
$javac=if($JavaHome){Join-Path $JavaHome 'bin\javac.exe'}else{'javac'}
$java=if($JavaHome){Join-Path $JavaHome 'bin\java.exe'}else{'java'}
$pure=@('RssData.java','RssUrls.java','RssParser.java','RssHttp.java','RssCodec.java') | ForEach-Object {Join-Path $package $_}
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $classes @pure (Join-Path $PSScriptRoot 'RssNativeTest.java')
if($LASTEXITCODE -ne 0){throw 'RSS host compilation failed'}
& $java -cp $classes dev.k770.nativeui.rss.RssNativeTest
if($LASTEXITCODE -ne 0){throw 'RSS host checks failed'}
if($Api35){
    $sdkRoot=if($env:ANDROID_HOME){$env:ANDROID_HOME}elseif($env:ANDROID_SDK_ROOT){$env:ANDROID_SDK_ROOT}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
    $androidJar=Join-Path $sdkRoot 'platforms\android-35\android.jar'
    if(!(Test-Path -LiteralPath $androidJar)){throw 'Android API 35 platform jar unavailable'}
    $allRss=@(Get-ChildItem -LiteralPath $package -Filter '*.java' -File | ForEach-Object FullName)
    & $javac -encoding UTF-8 -source 8 -target 8 -cp $androidJar -sourcepath "$source;$appSource" -d $classes @allRss
    if($LASTEXITCODE -ne 0){throw 'RSS API 35 compilation failed'}
    Write-Output 'PASS all RSS production sources compile against API 35 (Java 8)'
}
Write-Output "Host-only class output: $classes"
