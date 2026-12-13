param([switch]$Api35)
$ErrorActionPreference = 'Stop'
$source = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../native-shell/src/main/java'))
$ui = Join-Path $source 'dev/k770/nativeui'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$android = Join-Path $sdk 'platforms/android-35/android.jar'
$build = Join-Path $PSScriptRoot ([Guid]::NewGuid().ToString('N'))
$picker = Join-Path $ui 'messages/MmsRecipientPicker.java'
New-Item -ItemType Directory -Path $build | Out-Null
try {
    $hostFiles = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'host') -File -Filter '*.java' | ForEach-Object FullName)
    $real = @('SonyApp.java','messages/MessageContacts.java','messages/MessageRules.java','mms/MmsMessage.java') | ForEach-Object {Join-Path $ui $_}
    & javac --release 8 -encoding UTF-8 -Xlint:all -cp $android -d $build @hostFiles @real $picker (Join-Path $PSScriptRoot 'MmsRecipientTest.java')
    if ($LASTEXITCODE) { throw 'Picker host compilation failed' }
    & java -cp "$build;$android" dev.k770.nativeui.messages.MmsRecipientTest
    if ($LASTEXITCODE) { throw 'Picker tests failed' }
    if ($Api35) {
        & javac -source 8 -target 8 -encoding UTF-8 -cp $android -sourcepath $source -d (Join-Path $build 'production') $picker
        if ($LASTEXITCODE) { throw 'Picker SDK 35 compilation failed' }
        Write-Output 'PASS picker and production dependencies compile against Android 35, Java 8'
    }
} finally {
    $target = (Resolve-Path -LiteralPath $build).Path
    if ([IO.Path]::GetDirectoryName($target) -eq $PSScriptRoot) {
        Remove-Item -LiteralPath $target -Recurse -Force
    }
}
