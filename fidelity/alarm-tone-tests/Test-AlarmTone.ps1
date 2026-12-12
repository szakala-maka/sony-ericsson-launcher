param([string]$JavaHome='')
$ErrorActionPreference='Stop'
$main=Join-Path $PSScriptRoot '..\..\native-shell\src\main'
$source=Join-Path $main 'java\dev\k770\nativeui\organizer\AlarmTone.java'
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{$env:ANDROID_SDK_ROOT}
$jar=Join-Path $sdk 'platforms\android-35\android.jar'
$javac=if($JavaHome){Join-Path $JavaHome 'bin\javac.exe'}else{'javac'}
$java=if($JavaHome){Join-Path $JavaHome 'bin\java.exe'}else{'java'}
$classes=Join-Path ([IO.Path]::GetTempPath()) ('sony-alarm-tone-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
& $javac --release 8 -encoding UTF-8 -Xlint:all -cp $jar -d $classes $source (Join-Path $PSScriptRoot 'AlarmToneTest.java')
if($LASTEXITCODE -ne 0){throw 'Alarm tone Java 8 compilation failed'}
& $java -cp $classes dev.k770.nativeui.organizer.AlarmToneTest $main
if($LASTEXITCODE -ne 0){throw 'Alarm tone checks failed'}
Write-Output "Host-only class output: $classes"
