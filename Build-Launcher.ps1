param([string[]]$Tasks = @(':native-shell:assembleDebug', ':native-shell:assembleDebugAndroidTest', ':native-shell:lintDebug'))
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (-not (Test-Path -LiteralPath (Join-Path $env:ANDROID_HOME 'platforms\android-35\android.jar'))) { throw 'Android SDK platform 35 is required. Set ANDROID_HOME to the installed SDK.' }
$gradleTool = Get-Command gradle -ErrorAction SilentlyContinue
if ($gradleTool) { $gradlePath = $gradleTool.Source }
else {
    $distributionRoot = Join-Path $env:USERPROFILE '.gradle\wrapper\dists\gradle-9.5.0-all'
    $distribution = Get-ChildItem -LiteralPath $distributionRoot -Recurse -Filter gradle.bat -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $distribution) { throw 'Gradle 9.5 is required. Install its official distribution or add gradle to PATH.' }
    $gradlePath = $distribution.FullName
}
$resolvedTasks = @($Tasks | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
& $gradlePath -p $PSScriptRoot --project-cache-dir (Join-Path $projectRoot 'artifacts\android-launcher\gradle-cache') --console=plain @resolvedTasks
if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
