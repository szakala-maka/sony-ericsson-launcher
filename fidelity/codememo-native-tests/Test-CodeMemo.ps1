param([string]$JavaHome='', [switch]$Api35)
$ErrorActionPreference='Stop'
$projectRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$source=Join-Path $projectRoot 'android-launcher\native-shell\src\main\java'
$classes=Join-Path ([IO.Path]::GetTempPath()) ('sony-codememo-host-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
$javac=if($JavaHome){Join-Path $JavaHome 'bin\javac.exe'}else{'javac'}
$java=if($JavaHome){Join-Path $JavaHome 'bin\java.exe'}else{'java'}
$domain=@('CodeMemoData.java','CodeMemoVault.java','AtomicCodeMemoFile.java') | ForEach-Object {Join-Path $source ('dev\k770\nativeui\codememo\'+$_)}
& $javac -encoding UTF-8 --release 8 -Xlint:all -d $classes @domain (Join-Path $source 'dev\k770\nativeui\OriginalLanguage.java') (Join-Path $PSScriptRoot 'CodeMemoVaultTest.java')
if($LASTEXITCODE -ne 0){throw 'Code memo host Java 8 compilation failed'}
& $java -cp $classes dev.k770.nativeui.codememo.CodeMemoVaultTest (Join-Path $source '..\assets\sony\fs\tpa\preset\system\language\en.lng')
if($LASTEXITCODE -ne 0){throw 'Code memo host checks failed'}
$controllerClasses=Join-Path $classes 'controller'
New-Item -ItemType Directory -Path $controllerClasses | Out-Null
$hostStubs=@(Get-ChildItem (Join-Path $PSScriptRoot 'host-stubs') -Recurse -Filter '*.java' -File | ForEach-Object FullName)
& $javac -encoding UTF-8 --release 8 -Xlint:all -cp $classes -d $controllerClasses @hostStubs (Join-Path $source 'dev\k770\nativeui\SonyApp.java') (Join-Path $source 'dev\k770\nativeui\SonyEditor.java') (Join-Path $source 'dev\k770\nativeui\codememo\SonyCodeMemoApp.java') (Join-Path $PSScriptRoot 'CodeMemoLifecycleTest.java')
if($LASTEXITCODE -ne 0){throw 'Code memo host controller compilation failed'}
& $java -cp "$controllerClasses;$classes" dev.k770.nativeui.codememo.CodeMemoLifecycleTest
if($LASTEXITCODE -ne 0){throw 'Code memo host controller lifecycle checks failed'}
if($Api35){
    $sdkRoot=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{$env:ANDROID_SDK_ROOT}
    $androidJar=Join-Path $sdkRoot 'platforms\android-35\android.jar'
    if(!(Test-Path -LiteralPath $androidJar)){throw 'Android API 35 platform jar unavailable'}
    $allCodeMemo=@(Get-ChildItem (Join-Path $source 'dev\k770\nativeui\codememo') -Filter '*.java' -File | ForEach-Object FullName)
    & $javac -encoding UTF-8 -source 8 -target 8 -Xlint:all -cp $androidJar -sourcepath $source -d $classes @allCodeMemo
    if($LASTEXITCODE -ne 0){throw 'Code memo API 35 Java 8 compile failed'}
    Write-Output 'PASS all Code memo production sources compile against API 35 with Java 8 syntax/bytecode'
}
Write-Output "Host-only class output: $classes"
