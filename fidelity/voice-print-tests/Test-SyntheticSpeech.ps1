# Windows PowerShell, System.Speech and the optional English desktop voices.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech
$words = @("Answer", "Busy", "Amy Morgan", "Ben Taylor", "Call home", "Blue umbrella",
           "David", "Cancel", "Aaron", "Stop", "Hello", "Pick up")
$voices = @("Microsoft David Desktop", "Microsoft Zira Desktop")
$format = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
$work = Join-Path $PSScriptRoot ("synth-" + [Guid]::NewGuid().ToString("N"))
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $synth.SetOutputToNull()
    $installed = $synth.GetInstalledVoices() | Where-Object Enabled | ForEach-Object { $_.VoiceInfo.Name }
    foreach ($voice in $voices) {
        if ($installed -notcontains $voice) {
            Write-Output "SKIP missing $voice"
            return
        }
    }
    New-Item -ItemType Directory -Path $work | Out-Null
    $source = Join-Path $PSScriptRoot '../../native-shell/src/main/java/dev/k770/nativeui/phone/VoicePrint.java'
    javac --release 8 -encoding UTF-8 -d $work $source "$PSScriptRoot/SyntheticSpeechTest.java"
    if ($LASTEXITCODE) { throw 'Synthetic speech test compilation failed' }
    & {
        foreach ($voice in $voices) {
            $synth.SelectVoice($voice)
            foreach ($rate in @(0, -1, 1)) {
                $synth.Rate = $rate
                $count = if ($rate -eq 0) { 6 } else { 12 }
                for ($i = 0; $i -lt $count; $i++) {
                    $sink = New-Object System.IO.MemoryStream
                    try {
                        $synth.SetOutputToAudioStream($sink, $format)
                        $synth.Speak($words[$i])
                        [Convert]::ToBase64String($sink.ToArray())
                    } finally {
                        $synth.SetOutputToNull()
                        $sink.Dispose()
                    }
                }
            }
        }
    } | java -cp $work dev.k770.nativeui.phone.SyntheticSpeechTest
    if ($LASTEXITCODE) { throw 'Synthetic speech comparison failed' }
} finally {
    $synth.Dispose()
    if (Test-Path -LiteralPath $work) {
        $resolved = (Resolve-Path -LiteralPath $work).Path
        if ((Split-Path -Parent $resolved) -ne (Resolve-Path -LiteralPath $PSScriptRoot).Path -or
                (Split-Path -Leaf $resolved) -notmatch '^synth-[a-f0-9]{32}$') { throw 'Unexpected scratch path' }
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
